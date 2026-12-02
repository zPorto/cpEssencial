package br.com.cpessencial.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Banco de dados para os dados do plugin (config.yml > banco-de-dados). Vem desligado: os dados ficam nos arquivos de
 * plugins/cpEssencial/dados/, como sempre.
 * <p>
 * Ligado, cada arquivo de dados (warps, casas, kits, contas, tempo de jogo...) vira um registro no banco, com o mesmo
 * conteúdo do arquivo. Assim todos os módulos passam a usar o banco sem mudar nada neles:
 * <ul>
 *   <li>ao ligar o servidor, tudo é lido de uma vez para a memória (ler nunca espera o banco);</li>
 *   <li>cada gravação vai para o banco fora do tick do servidor (na mesma fila das gravações de arquivo), e a cópia
 *       local continua sendo gravada (se o banco cair, nada se perde);</li>
 *   <li>o que existir só nos arquivos locais é enviado para o banco na primeira vez.</li>
 * </ul>
 * Tipos: sqlite e mysql usam o driver que já vem no Paper; mariadb, postgresql, h2 e mongodb baixam o driver oficial do
 * Maven Central na primeira vez (versão fixa, conferido pelo SHA-256) para plugins/cpEssencial/bibliotecas/.
 */
public final class Banco {

    public enum Tipo { SQLITE, H2, MYSQL, MARIADB, POSTGRESQL, MONGODB }

    /** Um driver do Maven Central: caminho, tamanho e SHA-256 conferidos antes de usar. */
    private record Biblioteca(String caminho, long tamanho, String sha256) {
        String arquivo() {
            return caminho.substring(caminho.lastIndexOf('/') + 1);
        }
    }

    private static final Map<Tipo, List<Biblioteca>> BIBLIOTECAS = Map.of(
            Tipo.SQLITE, List.of(new Biblioteca("org/xerial/sqlite-jdbc/3.46.0.0/sqlite-jdbc-3.46.0.0.jar", 13615436,
                    "e697df15be3f95219d80773c5f1002030e33e932adda186c1c86fd51df6691a9")),
            Tipo.MYSQL, List.of(new Biblioteca("com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar", 2533399,
                    "d77962877d010777cff997015da90ee689f0f4bb76848340e1488f2b83332af5")),
            Tipo.MARIADB, List.of(new Biblioteca("org/mariadb/jdbc/mariadb-java-client/3.5.1/mariadb-java-client-3.5.1.jar", 735261,
                    "50a50c4a3c13c30dfbd40587f7ad9a496197d285ede0948641d9eee68fdf2106")),
            Tipo.POSTGRESQL, List.of(new Biblioteca("org/postgresql/postgresql/42.7.4/postgresql-42.7.4.jar", 1086687,
                    "188976721ead8e8627eb6d8389d500dccc0c9bebd885268a3047180274a6031e")),
            Tipo.H2, List.of(new Biblioteca("com/h2database/h2/2.3.232/h2-2.3.232.jar", 2651157,
                    "8dae62d22db8982c3dcb3826edb9c727c5d302063a67eef7d63d82de401f07d3")),
            Tipo.MONGODB, List.of(
                    new Biblioteca("org/mongodb/bson/5.2.1/bson-5.2.1.jar", 508591,
                            "5bca0022f4a933795788244b0ba3d7d92d6969730cf3b279bb37f9f7ffba5f35"),
                    new Biblioteca("org/mongodb/bson-record-codec/5.2.1/bson-record-codec-5.2.1.jar", 11795,
                            "556f3c2b612796eaba054a51c81c5548488ce239bb18439fa1ea927a53fc6409"),
                    new Biblioteca("org/mongodb/mongodb-driver-core/5.2.1/mongodb-driver-core-5.2.1.jar", 1753212,
                            "5ae1d49fc6b1b42046cb16c1ce9f6952e36d0203f085d9fe045266460c51da19"),
                    new Biblioteca("org/mongodb/mongodb-driver-sync/5.2.1/mongodb-driver-sync-5.2.1.jar", 168633,
                            "c10ad97ab8a148c53ab8377a3fa89e49c2f9be277f1216c7f69967b7cc1e1699")));

    private static final Map<Tipo, String> DRIVERS = Map.of(Tipo.SQLITE, "org.sqlite.JDBC", Tipo.MYSQL, "com.mysql.cj.jdbc.Driver",
            Tipo.MARIADB, "org.mariadb.jdbc.Driver", Tipo.POSTGRESQL, "org.postgresql.Driver", Tipo.H2, "org.h2.Driver");

    private static volatile Banco atual;

    /** O banco em uso, ou null (dados nos arquivos locais). */
    public static Banco atual() {
        return atual;
    }

    private final JavaPlugin plugin;
    private final Tipo tipo;
    private final ConfigurationSection conf;
    private final String tabela;
    private final Map<String, String> cache = new ConcurrentHashMap<>();
    private URLClassLoader bibliotecas;
    // SQL
    private Driver driver;
    private String url;
    private Properties propriedades;
    private Connection conexao;
    // MongoDB (pela reflexão: as classes vêm do driver baixado)
    private Object mongoCliente;
    private Object mongoColecao;
    private long ultimoErro;

    private Banco(JavaPlugin plugin, Tipo tipo, ConfigurationSection conf, String tabela) {
        this.plugin = plugin;
        this.tipo = tipo;
        this.conf = conf;
        this.tabela = tabela;
    }

    public Tipo tipo() {
        return tipo;
    }

    /** Quantos arquivos de dados estão no banco. */
    public int quantidade() {
        return cache.size();
    }

    // ------------------------------------------------------------------ ligar e desligar

    /**
     * Liga o banco (ao ligar o plugin). Se não conseguir conectar, avisa no console e continua com os arquivos locais:
     * o servidor nunca fica sem os dados.
     */
    public static void iniciar(JavaPlugin plugin, ConfigurationSection c) {
        fechar();
        if (c == null || !c.getBoolean("ligado", false)) return;
        Tipo tipo;
        try {
            tipo = Tipo.valueOf(c.getString("tipo", "sqlite").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe("Banco de dados: tipo \"" + c.getString("tipo") + "\" desconhecido (use sqlite, h2, mysql, mariadb, "
                    + "postgresql ou mongodb). Usando os arquivos locais.");
            return;
        }
        String prefixo = c.getString("prefixo-das-tabelas", "cpe_").trim();
        if (!prefixo.matches("[A-Za-z0-9_]{0,32}")) {
            plugin.getLogger().severe("Banco de dados: prefixo-das-tabelas só aceita letras, números e _ (até 32). Usando os arquivos locais.");
            return;
        }
        Banco b = new Banco(plugin, tipo, c, prefixo + "dados");
        long inicio = System.currentTimeMillis();
        try {
            b.conectar();
            b.lerTudo();
            atual = b;
            plugin.getLogger().info("Banco de dados (" + tipo.name().toLowerCase(Locale.ROOT) + ") conectado: " + b.cache.size()
                    + " arquivo(s) de dados lido(s) em " + (System.currentTimeMillis() - inicio) + " ms.");
        } catch (Exception e) {
            b.desligar();
            plugin.getLogger().log(Level.SEVERE, "Banco de dados (" + tipo.name().toLowerCase(Locale.ROOT) + "): não foi possível conectar ("
                    + e.getMessage() + "). Usando os arquivos locais até o próximo reinício.", Boolean.getBoolean("cpessencial.debug") ? e : null);
        }
    }

    /** Desliga o banco (ao desligar o plugin, depois das gravações pendentes). */
    public static void fechar() {
        Banco b = atual;
        atual = null;
        if (b != null) b.desligar();
    }

    private synchronized void desligar() {
        try {
            if (conexao != null) conexao.close();
        } catch (SQLException ignorado) {
            // já fechada
        }
        conexao = null;
        if (mongoCliente != null) {
            try {
                mongoCliente.getClass().getMethod("close").invoke(mongoCliente);
            } catch (ReflectiveOperationException ignorado) {
                // já fechado
            }
            mongoCliente = null;
        }
        if (bibliotecas != null) {
            try {
                bibliotecas.close();
            } catch (IOException ignorado) {
                // nada a fazer
            }
            bibliotecas = null;
        }
    }

    // ------------------------------------------------------------------ ler e gravar

    /** O conteúdo de um arquivo de dados no banco (ex.: "dados/warps.yml"), ou null se ainda não estiver lá. */
    public String ler(String arquivo) {
        return cache.get(arquivo);
    }

    /**
     * Grava um arquivo de dados no banco. Roda fora do tick do servidor (fila de gravações). Se falhar, a cópia local já
     * foi gravada e o erro aparece no console (no máximo um aviso por minuto).
     */
    public synchronized void gravar(String arquivo, String conteudo) {
        cache.put(arquivo, conteudo);
        try {
            if (tipo == Tipo.MONGODB) gravarMongo(arquivo, conteudo);
            else gravarSql(arquivo, conteudo, true);
        } catch (Exception e) {
            long agora = System.currentTimeMillis();
            if (agora - ultimoErro > 60_000L) {
                ultimoErro = agora;
                plugin.getLogger().warning("Banco de dados: não foi possível gravar " + arquivo + " (" + e.getMessage()
                        + "). A cópia local foi gravada; o plugin tenta de novo na próxima gravação.");
            }
        }
    }

    /** Lê tudo de novo do banco (no /cpessencial recarregar, fora do tick). */
    public synchronized void atualizar() {
        try {
            lerTudo();
        } catch (Exception e) {
            plugin.getLogger().warning("Banco de dados: não foi possível ler os dados de novo (" + e.getMessage() + "). Usando o que já estava na memória.");
        }
    }

    // ------------------------------------------------------------------ SQL

    private void conectar() throws Exception {
        if (tipo == Tipo.MONGODB) {
            conectarMongo();
            return;
        }
        driver = carregarDriver();
        String uri = conf.getString("uri", "").trim();
        url = !uri.isEmpty() ? uri : switch (tipo) {
            case SQLITE -> "jdbc:sqlite:" + arquivoLocal(".db").getAbsolutePath();
            case H2 -> "jdbc:h2:file:" + arquivoLocal("").getAbsolutePath();
            case MYSQL -> "jdbc:mysql://" + endereco(3306) + "/" + nome() + "?useSSL=" + ssl() + "&allowPublicKeyRetrieval=true&characterEncoding=utf8";
            case MARIADB -> "jdbc:mariadb://" + endereco(3306) + "/" + nome() + "?useSsl=" + ssl();
            case POSTGRESQL -> "jdbc:postgresql://" + endereco(5432) + "/" + nome() + "?ssl=" + ssl();
            default -> throw new IllegalStateException();
        };
        propriedades = new Properties();
        if (tipo != Tipo.SQLITE) {
            propriedades.setProperty("user", conf.getString("usuario", ""));
            propriedades.setProperty("password", conf.getString("senha", ""));
        }
        abrir();
        try (Statement st = conexao.createStatement()) {
            String texto = switch (tipo) {
                case MYSQL, MARIADB -> "LONGTEXT";
                case H2 -> "CLOB";
                default -> "TEXT";
            };
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + tabela + " (arquivo VARCHAR(191) NOT NULL PRIMARY KEY, conteudo "
                    + texto + " NOT NULL, atualizado BIGINT NOT NULL)");
        }
    }

    private void abrir() throws SQLException {
        conexao = driver.connect(url, propriedades);
        if (conexao == null) throw new SQLException("endereço não aceito pelo driver: " + url.replaceAll("password=[^&;]*", "password=***"));
    }

    /** A conexão aberta (reconecta se o banco fechou: servidores MySQL fecham conexões paradas há muito tempo). */
    private Connection conexao() throws SQLException {
        if (conexao == null || !conexao.isValid(5)) {
            try {
                if (conexao != null) conexao.close();
            } catch (SQLException ignorado) {
                // já fechada
            }
            abrir();
        }
        return conexao;
    }

    private void lerTudo() throws Exception {
        if (tipo == Tipo.MONGODB) {
            lerMongo();
            return;
        }
        Map<String, String> lido = new ConcurrentHashMap<>();
        try (Statement st = conexao().createStatement(); ResultSet rs = st.executeQuery("SELECT arquivo, conteudo FROM " + tabela)) {
            while (rs.next()) lido.put(rs.getString(1), rs.getString(2));
        }
        cache.clear();
        cache.putAll(lido);
    }

    private void gravarSql(String arquivo, String conteudo, boolean tentarDeNovo) throws SQLException {
        String sql = switch (tipo) {
            case MYSQL, MARIADB -> "INSERT INTO " + tabela + " (arquivo, conteudo, atualizado) VALUES (?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE conteudo = VALUES(conteudo), atualizado = VALUES(atualizado)";
            case H2 -> "MERGE INTO " + tabela + " (arquivo, conteudo, atualizado) KEY (arquivo) VALUES (?, ?, ?)";
            default -> "INSERT INTO " + tabela + " (arquivo, conteudo, atualizado) VALUES (?, ?, ?) "
                    + "ON CONFLICT (arquivo) DO UPDATE SET conteudo = excluded.conteudo, atualizado = excluded.atualizado";
        };
        try (PreparedStatement ps = conexao().prepareStatement(sql)) {
            ps.setString(1, arquivo);
            ps.setString(2, conteudo);
            ps.setLong(3, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            if (!tentarDeNovo) throw e;
            conexao = null; // conexão caiu no meio: abre outra e tenta uma vez mais
            gravarSql(arquivo, conteudo, false);
        }
    }

    // ------------------------------------------------------------------ MongoDB (pela reflexão)

    private void conectarMongo() throws Exception {
        ClassLoader cl = carregarBibliotecas();
        String uri = conf.getString("uri", "").trim();
        if (uri.isEmpty()) {
            String usuario = conf.getString("usuario", ""), senha = conf.getString("senha", "");
            String login = usuario.isEmpty() ? "" : URLEncoder.encode(usuario, StandardCharsets.UTF_8) + ":"
                    + URLEncoder.encode(senha, StandardCharsets.UTF_8) + "@";
            uri = "mongodb://" + login + endereco(27017) + "/?authSource=admin" + (ssl() ? "&tls=true" : "");
        }
        if (!uri.contains("serverSelectionTimeoutMS")) uri += (uri.contains("?") ? "&" : "/?") + "serverSelectionTimeoutMS=8000";
        Class<?> clientes = cl.loadClass("com.mongodb.client.MongoClients");
        Class<?> cliente = cl.loadClass("com.mongodb.client.MongoClient");
        Class<?> banco = cl.loadClass("com.mongodb.client.MongoDatabase");
        mongoCliente = clientes.getMethod("create", String.class).invoke(null, uri);
        Object db = cliente.getMethod("getDatabase", String.class).invoke(mongoCliente, nome());
        mongoColecao = banco.getMethod("getCollection", String.class).invoke(db, tabela);
    }

    private void lerMongo() throws Exception {
        ClassLoader cl = bibliotecas;
        Class<?> colecao = cl.loadClass("com.mongodb.client.MongoCollection");
        Class<?> documento = cl.loadClass("org.bson.Document");
        Object cursor = colecao.getMethod("find").invoke(mongoColecao);
        Map<String, String> lido = new ConcurrentHashMap<>();
        for (Object d : (Iterable<?>) cursor) {
            Object id = documento.getMethod("get", Object.class).invoke(d, "_id");
            Object conteudo = documento.getMethod("get", Object.class).invoke(d, "conteudo");
            if (id != null && conteudo != null) lido.put(String.valueOf(id), String.valueOf(conteudo));
        }
        cache.clear();
        cache.putAll(lido);
    }

    private void gravarMongo(String arquivo, String conteudo) throws Exception {
        ClassLoader cl = bibliotecas;
        Class<?> documento = cl.loadClass("org.bson.Document");
        Class<?> bson = cl.loadClass("org.bson.conversions.Bson");
        Class<?> filtros = cl.loadClass("com.mongodb.client.model.Filters");
        Class<?> opcoes = cl.loadClass("com.mongodb.client.model.ReplaceOptions");
        Class<?> colecao = cl.loadClass("com.mongodb.client.MongoCollection");
        Object filtro = filtros.getMethod("eq", String.class, Object.class).invoke(null, "_id", arquivo);
        Object doc = documento.getConstructor(String.class, Object.class).newInstance("_id", arquivo);
        documento.getMethod("append", String.class, Object.class).invoke(doc, "conteudo", conteudo);
        documento.getMethod("append", String.class, Object.class).invoke(doc, "atualizado", System.currentTimeMillis());
        Object op = opcoes.getConstructor().newInstance();
        opcoes.getMethod("upsert", boolean.class).invoke(op, true);
        colecao.getMethod("replaceOne", bson, Object.class, opcoes).invoke(mongoColecao, filtro, doc, op);
    }

    // ------------------------------------------------------------------ drivers

    private Driver carregarDriver() throws Exception {
        String classe = DRIVERS.get(tipo);
        try {
            // sqlite e mysql vêm no Paper: usa o do servidor
            return (Driver) Class.forName(classe, true, plugin.getClass().getClassLoader()).getDeclaredConstructor().newInstance();
        } catch (ClassNotFoundException e) {
            return (Driver) Class.forName(classe, true, carregarBibliotecas()).getDeclaredConstructor().newInstance();
        }
    }

    /** Baixa (na primeira vez) e carrega os jars do driver. Cada um é conferido pelo tamanho e pelo SHA-256. */
    private ClassLoader carregarBibliotecas() throws Exception {
        File pasta = new File(plugin.getDataFolder(), "bibliotecas");
        if (!pasta.isDirectory() && !pasta.mkdirs()) throw new IOException("não foi possível criar " + pasta);
        List<URL> urls = new ArrayList<>();
        for (Biblioteca b : BIBLIOTECAS.get(tipo)) {
            File f = new File(pasta, b.arquivo());
            if (!f.isFile() || f.length() != b.tamanho() || !sha256(f).equals(b.sha256())) baixar(b, f);
            urls.add(f.toURI().toURL());
        }
        bibliotecas = new URLClassLoader(urls.toArray(URL[]::new), plugin.getClass().getClassLoader());
        return bibliotecas;
    }

    private void baixar(Biblioteca b, File destino) throws Exception {
        plugin.getLogger().info("Banco de dados: baixando o driver " + b.arquivo() + " do Maven Central (só na primeira vez)...");
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://repo1.maven.org/maven2/" + b.caminho()))
                .timeout(Duration.ofSeconds(120)).header("User-Agent", "cpEssencial").GET().build();
        File tmp = new File(destino.getPath() + ".baixando");
        HttpResponse<InputStream> r = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (r.statusCode() != 200) throw new IOException("Maven Central respondeu " + r.statusCode() + " para " + b.arquivo());
        try (InputStream in = r.body()) {
            Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        if (tmp.length() != b.tamanho() || !sha256(tmp).equals(b.sha256())) {
            Files.deleteIfExists(tmp.toPath());
            throw new IOException("o arquivo baixado de " + b.arquivo() + " não confere (SHA-256): não foi usado");
        }
        Files.move(tmp.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(f.toPath())) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    // ------------------------------------------------------------------ opções

    private String endereco(int portaPadrao) {
        int porta = conf.getInt("porta", 0);
        return conf.getString("endereco", "localhost").trim() + ":" + (porta > 0 ? porta : portaPadrao);
    }

    private String nome() {
        String n = conf.getString("nome-do-banco", "cpessencial").trim();
        if (!n.matches("[A-Za-z0-9_.-]{1,64}")) throw new IllegalArgumentException("nome-do-banco inválido (letras, números, _ . -)");
        return n;
    }

    private boolean ssl() {
        return conf.getBoolean("ssl", false);
    }

    /** O arquivo do sqlite/h2, dentro da pasta do plugin (nunca fora dela). */
    private File arquivoLocal(String extensao) throws IOException {
        String nome = conf.getString("arquivo", "dados/banco").trim().replace('\\', '/');
        if (nome.isEmpty() || nome.contains("..") || nome.startsWith("/") || nome.contains(":")) nome = "dados/banco";
        File f = new File(plugin.getDataFolder(), nome + extensao);
        File pasta = f.getParentFile();
        if (pasta != null && !pasta.isDirectory() && !pasta.mkdirs()) throw new IOException("não foi possível criar " + pasta);
        return f;
    }
}
