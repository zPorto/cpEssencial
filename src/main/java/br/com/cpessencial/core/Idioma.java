package br.com.cpessencial.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Mensagens do plugin: um arquivo por idioma em idiomas/&lt;codigo&gt;.yml (pt_BR, en_US...), com uma
 * seção por módulo (geral, teleporte, warps...). O idioma é escolhido em config.yml > idioma.
 * O que faltar no arquivo usa o texto do mesmo idioma no .jar e, por fim, o português.
 */
public final class Idioma {

    public static final String PASTA = "idiomas";
    public static final String PADRAO = "pt_BR";
    /** Idiomas que vêm dentro do .jar (são copiados para a pasta idiomas/ na primeira vez). */
    public static final List<String> DO_JAR = List.of("pt_BR", "en_US");

    /** Um idioma encontrado na pasta: completo = tem todas as mensagens do português. */
    public record Info(String codigo, String nome, boolean completo, int faltando) {}

    /** O idioma carregado agora (para quem não tem acesso ao plugin, como comandos e categorias). */
    private static Idioma atual;

    private final JavaPlugin plugin;
    private String codigo = PADRAO;
    private YamlConfiguration yaml = new YamlConfiguration();
    private YamlConfiguration base = new YamlConfiguration();

    public Idioma(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Copia os idiomas padrão (se faltarem) e carrega o idioma escolhido. */
    public void carregar(String escolhido) {
        for (String c : DO_JAR) {
            String r = PASTA + "/" + c + ".yml";
            if (!new File(plugin.getDataFolder(), r).exists() && plugin.getResource(r) != null) plugin.saveResource(r, false);
        }
        base = doJar(PADRAO);
        File[] existentes = new File(plugin.getDataFolder(), PASTA).listFiles((d, n) -> n.endsWith(".yml"));
        if (existentes != null) {
            for (File e : existentes) {
                // as arrumações de versões antigas só olham de novo um arquivo que mudou desde a última vez
                String marca = marca(e);
                if (marca.equals(conferidos.get(e.getName()))) continue;
                String c = e.getName().substring(0, e.getName().length() - 4);
                reorganizar(e, c);
                atualizarTextosAntigos(e, c);
                conferidos.put(e.getName(), marca(e));
            }
        }
        String anteriorCodigo = codigo;
        codigo =escolhido == null || escolhido.isBlank() ? PADRAO : escolhido.trim();
        File f = arquivo(codigo);
        if (!f.isFile()) {
            plugin.getLogger().warning("Idioma '" + codigo + "' não encontrado em " + PASTA + "/. Usando " + PADRAO + ".");
            codigo = PADRAO;
            f = arquivo(codigo);
        }
        levarPersonalizadas(codigo);
        // o mesmo idioma, com o arquivo sem mudanças: aproveita o que já foi lido (recarregar fica leve)
        String marcaAtual = marca(f);
        if (yaml != null && codigo.equals(anteriorCodigo) && marcaAtual.equals(marcaDoLido)) {
            atual = this;
            return;
        }
        yaml = YamlConfiguration.loadConfiguration(f);
        marcaDoLido = marcaAtual;
        // o que faltar: primeiro o mesmo idioma do .jar, depois o português
        YamlConfiguration padroes = DO_JAR.contains(codigo) ? doJar(codigo) : new YamlConfiguration();
        if (padroes != base) padroes.setDefaults(base);
        yaml.setDefaults(padroes);
        atual = this;
        geracao++;
    }

    /** Muda a cada idioma lido de novo: quem guarda textos traduzidos (ex.: os comandos) sabe quando refazer. */
    private static volatile int geracao;

    public static int geracao() {
        return geracao;
    }

    /** Texto do idioma atual no caminho (ex.: "categorias.jogador.nome"), ou o padrão se não houver. */
    public static String t(String caminho, String padrao) {
        if (atual == null) return padrao;
        String v = ler(atual.yaml, caminho);
        if (v == null) v = ler(atual.yaml, INTERFACE + "." + caminho); // ex.: geral.texto-todos -> interface.geral.texto-todos
        return v == null ? padrao : v;
    }

    /** Lista de mapas do idioma atual (ex.: as partes de um comando). Vazia se não houver. */
    public static List<Map<?, ?>> mapas(String caminho) {
        return atual == null ? List.of() : atual.yaml.getMapList(caminho);
    }

    /** Seção do idioma atual (com os padrões), ou null. */
    public static ConfigurationSection secaoAtual(String caminho) {
        return atual == null ? null : atual.yaml.getConfigurationSection(caminho);
    }

    /**
     * Ao trocar de idioma, as mensagens que o dono do servidor personalizou no idioma anterior vão junto
     * para o novo (só onde o novo ainda está com o texto padrão dele). O último idioma usado fica em
     * dados/idioma.yml.
     */
    private void levarPersonalizadas(String novo) {
        File marca = new File(plugin.getDataFolder(), "dados/idioma.yml");
        YamlConfiguration m = YamlConfiguration.loadConfiguration(marca);
        String anterior = m.getString("ultimo");
        if (anterior != null && !anterior.equals(novo) && arquivo(anterior).isFile()) {
            YamlConfiguration velho = YamlConfiguration.loadConfiguration(arquivo(anterior));
            YamlConfiguration velhoPadrao = DO_JAR.contains(anterior) ? doJar(anterior) : new YamlConfiguration();
            File fNovo = arquivo(novo);
            YamlConfiguration alvo = YamlConfiguration.loadConfiguration(fNovo);
            YamlConfiguration novoPadrao = DO_JAR.contains(novo) ? doJar(novo) : new YamlConfiguration();
            int levadas = 0;
            for (String k : velho.getKeys(true)) {
                if (k.startsWith("idioma") || velho.isConfigurationSection(k)) continue;
                Object v = velho.get(k), vp = velhoPadrao.get(k);
                if (vp == null || java.util.Objects.equals(v, vp)) continue; // não foi personalizada
                Object atual = alvo.get(k), np = novoPadrao.get(k);
                if (atual != null && !java.util.Objects.equals(atual, np)) continue; // o novo idioma já tem a sua
                alvo.set(k, v);
                levadas++;
            }
            if (levadas > 0) {
                try {
                    alvo.options().width(4096);
                    alvo.save(fNovo);
                    plugin.getLogger().info(levadas + " mensagem(ns) personalizada(s) em " + anterior + " foram mantidas no idioma " + novo + ".");
                } catch (IOException e) {
                    plugin.getLogger().log(Level.WARNING, "Não consegui levar as mensagens personalizadas para " + novo, e);
                }
            }
        }
        if (!novo.equals(anterior)) {
            m.set("ultimo", novo);
            try {
                marca.getParentFile().mkdirs();
                m.save(marca);
            } catch (IOException ignorado) {
                // sem a marca: só não leva as personalizadas numa próxima troca
            }
        }
    }

    public String codigo() {
        return codigo;
    }

    /** Caminho relativo do arquivo do idioma atual (ex.: idiomas/pt_BR.yml). */
    public String caminho() {
        return PASTA + "/" + codigo + ".yml";
    }

    /** O idioma atual, com o que falta preenchido pelos padrões. */
    public YamlConfiguration yaml() {
        return yaml;
    }

    /**
     * Texto de uma mensagem: seção do módulo, depois "geral"; se não for uma mensagem personalizável,
     * a seção "interface" (textos só de tradução: menus, botões, erros, respostas de administração).
     * null se não existir.
     */
    public String texto(String modulo, String chave) {
        String t = ler(yaml, modulo + "." + chave);
        if (t == null) t = ler(yaml, "geral." + chave);
        if (t == null) t = ler(yaml, INTERFACE + "." + modulo + "." + chave);
        if (t == null) t = ler(yaml, INTERFACE + ".geral." + chave);
        return t;
    }

    /**
     * Mensagens cujo texto padrão mudou numa versão nova (idiomas/antigos.yml > mensagens.&lt;idioma&gt;): o arquivo
     * do servidor ainda tem o texto antigo, copiado quando o plugin foi instalado. Se ele for EXATAMENTE o padrão
     * antigo, sai do arquivo e passa a valer o novo; se o dono do servidor mudou o texto, fica o dele.
     */
    private void atualizarTextosAntigos(File f, String c) {
        ConfigurationSection antigos = doJar("antigos").getConfigurationSection("mensagens." + c);
        if (antigos == null || !f.isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        int n = 0;
        for (String k : antigos.getKeys(true)) {
            if (antigos.isConfigurationSection(k) || !y.isSet(k)) continue;
            if (mesmoTexto(y.get(k), antigos.get(k))) {
                y.set(k, null);
                n++;
            }
        }
        if (n == 0) return;
        try {
            y.options().width(4096);
            y.save(f);
            plugin.getLogger().info(f.getName() + ": " + n + " texto(s) padrão atualizado(s) para a versão nova.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui atualizar os textos de " + f.getName(), e);
        }
    }

    /** Seção dos textos que não aparecem no configurador nem na documentação (só tradução). */
    public static final String INTERFACE = "interface";

    /**
     * Arquivos de idioma de versões anteriores tinham todos os textos na seção de cada módulo. Os que agora
     * ficam em "interface:" saem de lá: iguais ao padrão são só apagados (o padrão novo vale); personalizados
     * vão junto para "interface:" (continuam valendo). As mensagens que ficaram ganham a descrição nova.
     */
    private void reorganizar(File f, String c) {
        YamlConfiguration jar = DO_JAR.contains(c) ? doJar(c) : base;
        ConfigurationSection inter = jar.getConfigurationSection(INTERFACE);
        if (inter == null || !f.isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        boolean mudou = false;
        int movidas = 0;
        for (String sec : inter.getKeys(false)) {
            ConfigurationSection is = inter.getConfigurationSection(sec);
            if (is == null) continue;
            for (String k : is.getKeys(false)) {
                String velho = sec + "." + k;
                if (!y.isSet(velho) || jar.isSet(velho)) continue;
                Object v = y.get(velho);
                y.set(velho, null);
                mudou = true;
                String novo = INTERFACE + "." + velho;
                if (!y.isSet(novo) && !mesmoTexto(v, jar.get(novo)) && !mesmoTexto(v, base.get(novo))) {
                    y.set(novo, v);
                    movidas++;
                }
            }
        }
        if (!mudou) return;
        // módulos que ficaram sem nenhuma mensagem personalizável (ex.: um módulo sem mensagens: {})
        for (String sec : inter.getKeys(false)) {
            ConfigurationSection ys = y.getConfigurationSection(sec);
            if (ys != null && ys.getKeys(false).isEmpty() && !jar.isConfigurationSection(sec)) y.set(sec, null);
        }
        // descrições novas das mensagens que continuam personalizáveis
        for (String sec : jar.getKeys(false)) {
            if (sec.equals(INTERFACE) || !jar.isConfigurationSection(sec)) continue;
            ConfigurationSection js = jar.getConfigurationSection(sec), ys = y.getConfigurationSection(sec);
            if (ys == null) continue;
            for (String k : js.getKeys(false)) {
                if (ys.isSet(k) && !js.getComments(k).isEmpty()) ys.setComments(k, js.getComments(k));
            }
        }
        try {
            y.options().width(4096);
            y.save(f);
            plugin.getLogger().info(f.getName() + ": textos de menus, botões e erros foram para a seção \"interface\" (só tradução)"
                    + (movidas > 0 ? "; " + movidas + " personalizado(s) mantido(s) lá." : "."));
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui reorganizar " + f.getName(), e);
        }
    }

    /** Texto padrão (do .jar, em português) de uma mensagem: usado para descobrir as variáveis que ela aceita. */
    public String padrao(String secao, String chave) {
        return ler(base, secao + "." + chave);
    }

    public YamlConfiguration base() {
        return base;
    }

    private static String ler(ConfigurationSection y, String caminho) {
        if (y.isList(caminho)) return String.join("\n", y.getStringList(caminho));
        return y.isString(caminho) ? y.getString(caminho) : null;
    }

    private File arquivo(String c) {
        return new File(new File(plugin.getDataFolder(), PASTA), c + ".yml");
    }

    /**
     * Um idioma de dentro do .jar (só leitura). Lido uma vez e guardado: o .jar não muda com o servidor ligado, e
     * ler esses arquivos grandes a cada /cpe recarregar pesava.
     */
    private YamlConfiguration doJar(String c) {
        return DO_JAR_LIDOS.computeIfAbsent(c, k -> {
            InputStream in = plugin.getResource(PASTA + "/" + k + ".yml");
            if (in == null) return new YamlConfiguration();
            try (InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(r);
            } catch (IOException e) {
                return new YamlConfiguration();
            }
        });
    }

    private final Map<String, YamlConfiguration> DO_JAR_LIDOS = new java.util.concurrent.ConcurrentHashMap<>();
    /** Arquivos da pasta idiomas/ já conferidos (nome -> data e tamanho de quando foram conferidos). */
    private final Map<String, String> conferidos = new java.util.HashMap<>();
    private String marcaDoLido;

    private static String marca(File f) {
        return f.lastModified() + ":" + f.length();
    }

    // ------------------------------------------------------------------ idiomas disponíveis

    /** Todos os arquivos .yml da pasta idiomas/, dizendo se estão completos (têm todas as mensagens). */
    public List<Info> disponiveis() {
        Set<String> chaves = folhas(base);
        List<Info> l = new ArrayList<>();
        File[] fs = new File(plugin.getDataFolder(), PASTA).listFiles((d, n) -> n.endsWith(".yml"));
        if (fs == null) return l;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            String c = f.getName().substring(0, f.getName().length() - 4);
            // ler e conferir um idioma inteiro pesa: só refaz quando o arquivo (ou o idioma base) mudou
            String marca = f.lastModified() + ":" + f.length() + ":" + chaves.size();
            Info pronto = lidos.get(f.getName());
            if (pronto != null && marca.equals(marcas.get(f.getName()))) {
                l.add(pronto);
                continue;
            }
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            Set<String> tem = folhas(y);
            int faltando = 0;
            for (String k : chaves) if (!tem.contains(k)) faltando++;
            Info info = new Info(c, y.getString("idioma.nome", c), faltando == 0, faltando);
            lidos.put(f.getName(), info);
            marcas.put(f.getName(), marca);
            l.add(info);
        }
        return l;
    }

    /** Resultado de {@link #disponiveis} por arquivo, com a marca (data e tamanho) do arquivo lido. */
    private final Map<String, Info> lidos = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, String> marcas = new java.util.concurrent.ConcurrentHashMap<>();

    private static Set<String> folhas(ConfigurationSection y) {
        Set<String> r = new LinkedHashSet<>();
        for (String k : y.getKeys(true)) {
            if (k.startsWith("idioma") || y.isConfigurationSection(k)) continue;
            r.add(k);
        }
        return r;
    }

    // ------------------------------------------------------------------ cores antigas -> identidade visual

    private static final Pattern COR_FIXA = Pattern.compile("<(/?)(gold|yellow|gray|dark_gray|white|green|red|aqua)>");
    /** Cor do Minecraft -> papel da identidade visual (as cores padrão dos papéis são exatamente essas). */
    public static final Map<String, String> PAPEL_DA_COR = Map.of("gold", "primaria", "yellow", "secundaria", "gray", "normal",
            "dark_gray", "suave", "white", "destaque", "green", "sucesso", "red", "erro", "aqua", "info");

    /** Troca &lt;gold&gt;, &lt;gray&gt;... pelas cores da identidade (&lt;primaria&gt;, &lt;normal&gt;...). */
    public static String paraIdentidade(String s) {
        if (s == null) return null;
        return COR_FIXA.matcher(s).replaceAll(m -> "<" + m.group(1) + PAPEL_DA_COR.get(m.group(2)) + ">");
    }

    // ------------------------------------------------------------------ migração (versões antigas)

    /**
     * Versões antigas guardavam as mensagens em "mensagens:" no config.yml e em cada modulos/*.yml.
     * Move as mensagens PERSONALIZADAS para idiomas/pt_BR.yml (as que estavam iguais ao padrão passam a
     * usar o padrão novo, com as cores da identidade visual) e tira a seção "mensagens" dos arquivos antigos.
     */
    public void migrar() {
        File pasta = plugin.getDataFolder();
        List<File> antigos = new ArrayList<>();
        File cfg = new File(pasta, "config.yml");
        if (cfg.isFile()) antigos.add(cfg);
        File[] mods = new File(pasta, "modulos").listFiles((d, n) -> n.endsWith(".yml"));
        if (mods != null) antigos.addAll(List.of(mods));

        YamlConfiguration padrao = doJar(PADRAO);
        File destino = arquivo(PADRAO);
        YamlConfiguration alvo = null;
        int mantidas = 0;
        for (File f : antigos) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            ConfigurationSection msgs = y.getConfigurationSection("mensagens");
            if (msgs == null) continue;
            if (alvo == null) {
                if (!destino.exists() && plugin.getResource(PASTA + "/" + PADRAO + ".yml") != null) {
                    plugin.saveResource(PASTA + "/" + PADRAO + ".yml", false);
                }
                alvo = YamlConfiguration.loadConfiguration(destino);
            }
            String secao = f.getName().equals("config.yml") ? "geral" : f.getName().substring(0, f.getName().length() - 4);
            for (String k : msgs.getKeys(true)) {
                if (msgs.isConfigurationSection(k)) continue;
                Object antigo = msgs.get(k);
                Object novo = padrao.get(secao + "." + k);
                if (novo == null) continue; // mensagem que não existe mais
                if (MUDARAM.contains(secao + "." + k)) continue; // o formato mudou: vale o padrão novo
                if (!igualAoPadrao(antigo, novo)) {
                    alvo.set(secao + "." + k, antigo);
                    mantidas++;
                }
            }
            y.set("mensagens", null);
            try {
                y.options().width(4096);
                y.save(f);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Não consegui tirar as mensagens de " + f.getName(), e);
            }
        }
        if (alvo == null) return;
        try {
            alvo.options().width(4096); // não quebra mensagens longas em várias linhas
            alvo.save(destino);
            plugin.getLogger().info("As mensagens agora ficam em " + PASTA + "/" + PADRAO + ".yml (" + mantidas
                    + " personalizada(s) mantida(s)). Escolha o idioma em config.yml > idioma.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Não consegui salvar " + PASTA + "/" + PADRAO + ".yml", e);
        }
    }

    /**
     * Textos que saíram das opções dos módulos e foram para o idioma (opcoes.&lt;modulo&gt;): quem atualiza ainda
     * tem os textos padrão antigos no modulos/*.yml, e eles valeriam no lugar do idioma escolhido. Apaga do
     * disco só os que estão IGUAIS ao padrão antigo (idiomas/antigos.yml no .jar); personalizados ficam.
     */
    public void migrarOpcoes() {
        YamlConfiguration antigos = doJar("antigos");
        ConfigurationSection op = antigos.getConfigurationSection("opcoes");
        if (op == null) return;
        int removidos = 0;
        for (String mod : op.getKeys(false)) {
            File f = new File(plugin.getDataFolder(), "modulos/" + mod + ".yml");
            if (!f.isFile()) continue;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            ConfigurationSection textos = op.getConfigurationSection(mod);
            boolean mudou = false;
            for (String k : textos.getKeys(true)) {
                if (textos.isConfigurationSection(k)) continue;
                String caminho = "configuracoes." + k;
                if (!y.isSet(caminho)) continue;
                List<Object> velhos = new ArrayList<>();
                velhos.add(textos.get(k));
                List<?> outros = antigos.getList("variantes." + mod + "." + k);
                if (outros != null) velhos.addAll(outros);
                Object atual = y.get(caminho);
                if (velhos.stream().noneMatch(v -> mesmoTexto(atual, v))) continue;
                y.set(caminho, null);
                apagarVazios(y, caminho);
                mudou = true;
                removidos++;
            }
            if (!mudou) continue;
            try {
                y.options().width(4096);
                y.save(f);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Não consegui atualizar " + f.getName(), e);
            }
        }
        if (removidos > 0) {
            plugin.getLogger().info(removidos + " texto(s) padrão saíram dos modulos/*.yml: agora vêm de idiomas/<idioma>.yml (opcoes).");
        }
    }

    /** Tira as seções que ficaram vazias depois de apagar um texto (ex.: telas: sem nada dentro). */
    private static void apagarVazios(YamlConfiguration y, String caminho) {
        int i = caminho.lastIndexOf('.');
        while (i > 0) {
            String pai = caminho.substring(0, i);
            ConfigurationSection s = y.getConfigurationSection(pai);
            if (s == null || !s.getKeys(false).isEmpty() || pai.equals("configuracoes")) return;
            y.set(pai, null);
            i = pai.lastIndexOf('.');
        }
    }

    /** Mesmo texto, ignorando a diferença entre cores fixas e cores da identidade (versões antigas usavam &lt;gold&gt;...). */
    private static boolean mesmoTexto(Object a, Object b) {
        if (a instanceof List<?> la && b instanceof List<?> lb) {
            if (la.size() != lb.size()) return false;
            for (int i = 0; i < la.size(); i++) {
                if (!paraIdentidade(String.valueOf(la.get(i))).equals(paraIdentidade(String.valueOf(lb.get(i))))) return false;
            }
            return true;
        }
        if (a instanceof List<?> || b instanceof List<?>) return false;
        return paraIdentidade(String.valueOf(a)).equals(paraIdentidade(String.valueOf(b)));
    }

    /** Mensagens cujo formato mudou nesta versão (a antiga não serve mais). */
    private static final Set<String> MUDARAM = Set.of("geral.sobre-cabecalho");

    /** O texto antigo era o padrão antigo? (comparando depois de trocar as cores fixas pelas da identidade) */
    private static boolean igualAoPadrao(Object antigo, Object novo) {
        if (antigo instanceof List<?> la && novo instanceof List<?> ln) {
            if (la.size() != ln.size()) return false;
            for (int i = 0; i < la.size(); i++) {
                if (!paraIdentidade(String.valueOf(la.get(i))).equals(String.valueOf(ln.get(i)))) return false;
            }
            return true;
        }
        return paraIdentidade(String.valueOf(antigo)).equals(String.valueOf(novo));
    }
}
