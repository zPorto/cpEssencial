import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.FieldModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.InterfaceMethodRefEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Confere se o bytecode do plugin "liga" com a API de uma versão do Paper, como a JVM faz ao rodar:
 * cada classe, campo e método do Paper/Bukkit/Adventure usado pelo plugin precisa existir naquela
 * versão, e com o mesmo tipo (um método chamado numa classe não pode ter virado método de interface,
 * como acontece quando um enum vira interface). Assim aparecem os erros que só dariam no jogo
 * (NoSuchMethodError, NoSuchFieldError, NoClassDefFoundError, IncompatibleClassChangeError).
 *
 * Uso (JDK 24+):  java VerificarLigacoes.java <pasta-libs-do-paper> <pasta-classes-do-plugin> [lista-para-ignorar.txt]
 * A lista opcional tem nomes internos de classes do plugin (ex.: br/com/x/Classe) que não devem ser
 * conferidas nesta versão (código que só é carregado em versões mais novas).
 * Sai com código 1 se encontrar problemas.
 */
public class VerificarLigacoes {

    record Info(String nome, String superNome, List<String> interfaces, boolean ehInterface,
                Set<String> metodos, Set<String> campos) {}

    private static final Map<String, ZipFile> API = new HashMap<>();
    private static final Map<String, Path> PLUGIN = new HashMap<>();
    private static final Map<String, Info> CACHE = new HashMap<>();
    private static final Set<String> AUSENTES = new HashSet<>();
    private static FileSystem jrt;

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Uso: java VerificarLigacoes.java <pasta-libs> <pasta-classes> [ignorar.txt]");
            System.exit(2);
        }
        Path libs = Path.of(args[0]);
        Path classes = Path.of(args[1]);
        Set<String> ignorar = new HashSet<>();
        if (args.length > 2 && Files.exists(Path.of(args[2]))) {
            for (String l : Files.readAllLines(Path.of(args[2]))) if (!l.isBlank()) ignorar.add(l.trim());
        }
        jrt = FileSystems.getFileSystem(URI.create("jrt:/"));

        try (Stream<Path> s = Files.list(libs)) {
            for (Path jar : s.filter(p -> p.toString().endsWith(".jar")).toList()) {
                ZipFile z = new ZipFile(jar.toFile());
                z.stream().map(ZipEntry::getName)
                        .filter(n -> n.endsWith(".class") && !n.startsWith("META-INF/"))
                        .forEach(n -> API.putIfAbsent(n.substring(0, n.length() - 6), z));
            }
        }
        try (Stream<Path> s = Files.walk(classes)) {
            s.filter(p -> p.toString().endsWith(".class")).forEach(p -> {
                String n = classes.relativize(p).toString().replace('\\', '/');
                PLUGIN.put(n.substring(0, n.length() - 6), p);
            });
        }

        Set<String> problemas = new TreeSet<>();
        for (Map.Entry<String, Path> e : PLUGIN.entrySet()) {
            String dono = e.getKey();
            if (ignorar.contains(dono) || ignorar.contains(dono.replaceAll("\\$.*$", ""))) continue;
            ClassModel cm = ClassFile.of().parse(Files.readAllBytes(e.getValue()));
            String onde = dono.replace('/', '.');
            // tipos usados nas assinaturas dos próprios métodos/campos (ex.: parâmetro de um @EventHandler)
            for (MethodModel m : cm.methods()) {
                MethodTypeDesc d = m.methodTypeSymbol();
                List<ClassDesc> tipos = new ArrayList<>(d.parameterList());
                tipos.add(d.returnType());
                for (ClassDesc t : tipos) conferirTipo(t, onde + "." + m.methodName().stringValue() + "()", problemas);
            }
            for (FieldModel f : cm.fields()) conferirTipo(f.fieldTypeSymbol(), onde + "." + f.fieldName().stringValue(), problemas);

            for (PoolEntry pe : cm.constantPool()) {
                if (pe instanceof ClassEntry ce) {
                    String n = semArray(ce.asInternalName());
                    if (n != null && verificavel(n) && info(n) == null) problemas.add("classe ausente: " + n.replace('/', '.') + "   (usada em " + onde + ")");
                } else if (pe instanceof MemberRefEntry mr) {
                    String n = semArray(mr.owner().asInternalName());
                    if (n == null || jdk(n)) continue;
                    String nome = mr.nameAndType().name().stringValue();
                    String tipo = mr.nameAndType().type().stringValue();
                    Info i = info(n);
                    if (i == null) continue; // já contado como classe ausente
                    String alvo = n.replace('/', '.') + "." + nome + (pe instanceof FieldRefEntry ? "" : tipo);
                    if (pe instanceof FieldRefEntry) {
                        if (!acharCampo(n, nome + ":" + tipo, new HashSet<>())) problemas.add("campo ausente: " + alvo + "   (usado em " + onde + ")");
                        continue;
                    }
                    if (pe instanceof MethodRefEntry && i.ehInterface()) {
                        problemas.add("virou interface (chamada como classe): " + alvo + "   (usado em " + onde + ")");
                    } else if (pe instanceof InterfaceMethodRefEntry && !i.ehInterface()) {
                        problemas.add("virou classe (chamada como interface): " + alvo + "   (usado em " + onde + ")");
                    }
                    if (!acharMetodo(n, nome + tipo)) problemas.add("método ausente: " + alvo + "   (usado em " + onde + ")");
                }
            }
        }
        for (String p : problemas) System.out.println("  " + p);
        System.out.println(problemas.isEmpty() ? "  OK: nenhuma ligação quebrada." : "  " + problemas.size() + " problema(s).");
        System.exit(problemas.isEmpty() ? 0 : 1);
    }

    private static void conferirTipo(ClassDesc t, String onde, Set<String> problemas) {
        while (t.isArray()) t = t.componentType();
        if (t.isPrimitive()) return;
        String n = t.descriptorString();
        n = n.substring(1, n.length() - 1);
        if (verificavel(n) && info(n) == null) problemas.add("classe ausente: " + n.replace('/', '.') + "   (na assinatura de " + onde + ")");
    }

    private static String semArray(String n) {
        if (!n.startsWith("[")) return n;
        int i = n.lastIndexOf('[') + 1;
        return n.charAt(i) == 'L' ? n.substring(i + 1, n.length() - 1) : null;
    }

    private static boolean jdk(String n) {
        return n.startsWith("java/") || n.startsWith("javax/") || n.startsWith("jdk/") || n.startsWith("sun/") || n.startsWith("com/sun/");
    }

    /** Classes que precisam existir no servidor: tudo que não é do JDK nem do próprio plugin. */
    private static boolean verificavel(String n) {
        return !jdk(n) && !PLUGIN.containsKey(n);
    }

    private static Info info(String n) {
        if (CACHE.containsKey(n)) return CACHE.get(n);
        if (AUSENTES.contains(n)) return null;
        byte[] b = null;
        try {
            if (PLUGIN.containsKey(n)) b = Files.readAllBytes(PLUGIN.get(n));
            else if (jdk(n)) b = doJdk(n);
            else if (API.containsKey(n)) {
                ZipFile z = API.get(n);
                try (InputStream in = z.getInputStream(z.getEntry(n + ".class"))) {
                    b = in.readAllBytes();
                }
            }
        } catch (IOException e) {
            b = null;
        }
        if (b == null) {
            AUSENTES.add(n);
            return null;
        }
        ClassModel cm = ClassFile.of().parse(b);
        Set<String> metodos = new HashSet<>();
        for (MethodModel m : cm.methods()) metodos.add(m.methodName().stringValue() + m.methodType().stringValue());
        Set<String> campos = new HashSet<>();
        for (FieldModel f : cm.fields()) campos.add(f.fieldName().stringValue() + ":" + f.fieldType().stringValue());
        List<String> ints = cm.interfaces().stream().map(ClassEntry::asInternalName).toList();
        Info i = new Info(n, cm.superclass().map(ClassEntry::asInternalName).orElse(null), ints,
                (cm.flags().flagsMask() & ClassFile.ACC_INTERFACE) != 0, metodos, campos);
        CACHE.put(n, i);
        return i;
    }

    private static byte[] doJdk(String n) throws IOException {
        int k = n.lastIndexOf('/');
        Path pkg = jrt.getPath("/packages", n.substring(0, k).replace('/', '.'));
        if (!Files.isDirectory(pkg)) return null;
        try (Stream<Path> mods = Files.list(pkg)) {
            for (Path m : mods.toList()) {
                Path c = jrt.getPath("/modules", m.getFileName().toString(), n + ".class");
                if (Files.exists(c)) return Files.readAllBytes(c);
            }
        }
        return null;
    }

    /** Resolução de método como a JVM: a classe e as superclasses, depois as interfaces. */
    private static boolean acharMetodo(String n, String chave) {
        // métodos "polimórficos" do MethodHandle/VarHandle aceitam qualquer descritor
        for (String c = n; c != null; ) {
            Info i = info(c);
            if (i == null) return false;
            if (i.metodos().contains(chave)) return true;
            c = i.superNome();
        }
        Set<String> vistos = new HashSet<>();
        for (String c = n; c != null; ) {
            Info i = info(c);
            if (i == null) return false;
            for (String it : i.interfaces()) if (naInterface(it, chave, vistos)) return true;
            c = i.superNome();
        }
        return false;
    }

    private static boolean naInterface(String n, String chave, Set<String> vistos) {
        if (!vistos.add(n)) return false;
        Info i = info(n);
        if (i == null) return false;
        if (i.metodos().contains(chave)) return true;
        for (String it : i.interfaces()) if (naInterface(it, chave, vistos)) return true;
        // métodos de Object valem para interfaces
        return info("java/lang/Object").metodos().contains(chave);
    }

    private static boolean acharCampo(String n, String chave, Set<String> vistos) {
        if (n == null || !vistos.add(n)) return false;
        Info i = info(n);
        if (i == null) return false;
        if (i.campos().contains(chave)) return true;
        for (String it : i.interfaces()) if (acharCampo(it, chave, vistos)) return true;
        return acharCampo(i.superNome(), chave, vistos);
    }
}
