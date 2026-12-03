package br.com.cpessencial.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Procura versões novas do cpEssencial nas versões públicas (releases) do GitHub e, se o dono do servidor quiser,
 * instala sozinho (config.yml > atualizacoes).
 * <ul>
 *   <li>Só lê a lista pública de versões: nada do servidor é enviado (nem IP do servidor, nem nomes, nem configurações).</li>
 *   <li>Tudo de rede roda fora do tick (assíncrono). Procura ao ligar e a cada 6 horas (o GitHub aceita 60 consultas
 *       por hora sem login: isto usa 4 por dia).</li>
 *   <li>Aviso no console e, para quem tem cpessencial.atualizacoes, no chat ao entrar.</li>
 *   <li>Instalar sozinho: baixa o .jar novo (só de endereços do GitHub, no máximo 50 MB), confere o SHA-256 que o
 *       GitHub publica e se o arquivo é mesmo o cpEssencial na versão anunciada. Quando o servidor desliga (o
 *       plugin descarrega e o Java solta o arquivo), o .jar antigo é apagado e o novo entra no lugar: a versão nova
 *       vale a partir do próximo início. Trocar o .jar com o servidor ligado não é seguro (o Paper não recarrega
 *       plugins com segurança), por isso a troca é feita no desligamento.</li>
 * </ul>
 */
public final class Atualizador implements Listener {

    private static final String REPOSITORIO = "zPorto/cpEssencial";
    private static final String API = "https://api.github.com/repos/" + REPOSITORIO + "/releases?per_page=30";
    public static final String PAGINA = "https://github.com/" + REPOSITORIO + "/releases";
    private static final long PERIODO_TICKS = 6L * 60 * 60 * 20;
    private static final long TAMANHO_MAXIMO = 50L * 1024 * 1024;
    /** Final dos .jar baixados que esperam o servidor desligar (não terminam em .jar: o Paper não os carrega). */
    private static final String FINAL_PENDENTE = ".atualizacao";

    /** Uma versão do plugin: números (1.0, 1.2.3) e, nas de teste, o número da build (1.0-SNAPSHOT-b8 = 8). */
    record Versao(int[] numeros, Integer build, String texto) implements Comparable<Versao> {
        private static final Pattern FORMATO = Pattern.compile("(?i)^v?(\\d+(?:\\.\\d+)*)(?:-SNAPSHOT(?:-b(\\d+))?)?$");

        static Versao ler(String s) {
            if (s == null) return null;
            Matcher m = FORMATO.matcher(s.trim());
            if (!m.matches()) return null;
            String[] partes = m.group(1).split("\\.");
            int[] n = new int[partes.length];
            for (int i = 0; i < partes.length; i++) n[i] = Integer.parseInt(partes[i]);
            boolean teste = s.toUpperCase(Locale.ROOT).contains("SNAPSHOT");
            Integer b = teste ? (m.group(2) == null ? 0 : Integer.parseInt(m.group(2))) : null;
            return new Versao(n, b, s.trim().replaceFirst("^[vV]", ""));
        }

        boolean teste() {
            return build != null;
        }

        @Override
        public int compareTo(Versao o) {
            for (int i = 0; i < Math.max(numeros.length, o.numeros.length); i++) {
                int a = i < numeros.length ? numeros[i] : 0, b = i < o.numeros.length ? o.numeros[i] : 0;
                if (a != b) return Integer.compare(a, b);
            }
            // mesma versão: a estável (lançamento) vem depois de todas as de teste dela (1.0 > 1.0-SNAPSHOT-b9)
            if (build == null || o.build == null) return build == null ? (o.build == null ? 0 : 1) : -1;
            return Integer.compare(build, o.build);
        }
    }

    /** Uma versão publicada no GitHub. */
    record Lancamento(Versao versao, boolean teste, String pagina, String jarUrl, String jarNome, long tamanho, String sha256) {}

    private static Atualizador instancia;

    private final JavaPlugin plugin;
    /** O arquivo que o Paper carregou (pode ser a cópia remapeada) e o .jar de verdade na pasta plugins (achado no 1º uso). */
    private final File jarCarregado;
    private volatile File jarAtual;
    private volatile boolean procurouJar;
    private volatile boolean avisouSemJar;
    private final Versao atual;
    private final HttpClient http;
    private final AtomicBoolean procurando = new AtomicBoolean();
    private volatile Lancamento nova;
    /** A última consulta ao GitHub deu certo (dá para dizer "você está na versão mais recente"). */
    private volatile boolean verificado;
    /** Avisar "está na versão mais recente" na próxima consulta (ao ligar e quando a opção versoes muda). */
    private volatile boolean avisarEmDia = true;
    private String versoesLidas;
    /** .jar novo já baixado e conferido, esperando o servidor desligar. */
    private volatile Path pendente;
    private volatile Versao versaoPendente;
    private volatile boolean ganchoRegistrado;
    /** O plugin já descarregou (o Java soltou o .jar antigo): o gancho de desligamento pode trocar os arquivos. */
    private static volatile boolean descarregado;
    private Agenda.Tarefa tarefa;

    private Atualizador(JavaPlugin plugin, File jarCarregado) {
        this.plugin = plugin;
        this.atual = Versao.ler(plugin.getPluginMeta().getVersion());
        this.jarCarregado = jarCarregado;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    /**
     * O .jar do cpEssencial na pasta plugins. O Paper pode carregar uma cópia "remapeada" do plugin (em
     * plugins/.paper-remapped), então o arquivo que está rodando não é necessariamente o da pasta plugins: procura lá
     * o .jar com o nome cpEssencial e a mesma versão. null = não achou (aí não instala sozinho, só avisa).
     */
    private static File acharJarNaPasta(JavaPlugin plugin, File carregado, Versao atual) {
        File pasta = plugin.getDataFolder().getParentFile();
        if (carregado != null && pasta.equals(carregado.getParentFile())) return carregado;
        File[] l = pasta.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (l == null || atual == null) return null;
        for (File f : l) {
            Versao v = versaoDoJar(f);
            if (v != null && v.compareTo(atual) == 0) return f;
        }
        return null;
    }

    private File pastaPlugins() {
        return plugin.getDataFolder().getParentFile();
    }

    private File jarAtual() {
        if (!procurouJar) {
            jarAtual = acharJarNaPasta(plugin, jarCarregado, atual);
            procurouJar = true;
        }
        return jarAtual;
    }

    // ------------------------------------------------------------------ ligar / desligar

    /** Liga ao iniciar o plugin. jar = o arquivo .jar do plugin que está rodando. */
    public static void ligar(JavaPlugin plugin, File jar) {
        if (instancia != null) instancia.parar();
        descarregado = false;
        instancia = new Atualizador(plugin, jar);
        instancia.iniciar();
    }

    /** No onDisable: para de procurar e libera a troca do .jar (se houver uma versão baixada). */
    public static void desligar() {
        if (instancia != null) instancia.parar();
        instancia = null;
        descarregado = true;
    }

    /** Aplica as opções de novo (/cpessencial recarregar). */
    public static void recarregar() {
        if (instancia != null) instancia.agendar();
    }

    private ConfigurationSection conf() {
        YamlConfiguration y = ((br.com.cpessencial.CpEssencial) plugin).configPrincipal().yaml();
        ConfigurationSection s = y.getConfigurationSection("atualizacoes");
        return s != null ? s : new YamlConfiguration();
    }

    private void iniciar() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        verPendenteNoDisco();
        agendar();
    }

    private void agendar() {
        if (tarefa != null) tarefa.cancel();
        tarefa = null;
        if (atual == null || !conf().getBoolean("procurar", true)) { // versão de desenvolvimento ou desligado
            verificado = false;
            if (nova != null) {
                nova = null;
                regerarPaginas(); // o aviso some das páginas
            }
            return;
        }
        String versoes = conf().getString("versoes", "estaveis");
        if (!versoes.equalsIgnoreCase(versoesLidas == null ? "" : versoesLidas)) {
            versoesLidas = versoes;
            avisarEmDia = true; // ao ligar, ou mudou entre estaveis e todas: o resultado vale a pena ser dito de novo
        }
        tarefa = Agenda.assincronoRepetir(plugin, this::procurar, 100L, PERIODO_TICKS);
    }

    private void parar() {
        if (tarefa != null) tarefa.cancel();
        tarefa = null;
        HandlerList.unregisterAll(this);
    }

    // ------------------------------------------------------------------ procurar

    /** Consulta a lista de versões do GitHub (fora do tick). */
    private void procurar() {
        if (!procurando.compareAndSet(false, true)) return;
        try {
            // -Dcpessencial.atualizacoes.api=<endereço>: só para testes (uma lista de versões falsa); quem liga o servidor decide
            HttpRequest req = HttpRequest.newBuilder(URI.create(System.getProperty("cpessencial.atualizacoes.api", API))).timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json").header("User-Agent", "cpEssencial-atualizador").GET().build();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() != 200) {
                plugin.getLogger().fine("Atualizações: o GitHub respondeu " + r.statusCode() + " (tenta de novo mais tarde).");
                return;
            }
            Lancamento melhor = escolher(JsonParser.parseString(r.body()), conf().getString("versoes", "estaveis"));
            Lancamento antes = nova;
            verificado = true;
            nova = melhor;
            boolean emDia = avisarEmDia;
            avisarEmDia = false;
            if (melhor == null) {
                if (emDia) Agenda.tarefa(plugin, this::avisarEmDia);
                if (antes != null) regerarPaginas(); // não há mais versão nova (ex.: mudou de "todas" para "estaveis")
                return;
            }
            boolean primeiraVez = antes == null || melhor.versao().compareTo(antes.versao()) > 0;
            if (primeiraVez) Agenda.tarefa(plugin, () -> avisarEncontrada(melhor));
            if (antes == null || melhor.versao().compareTo(antes.versao()) != 0) regerarPaginas(); // aviso nas páginas
            if (conf().getBoolean("instalar-sozinho", false) && melhor.jarUrl() != null
                    && (versaoPendente == null || melhor.versao().compareTo(versaoPendente) > 0)) {
                baixar(melhor);
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Atualizações: não consegui consultar o GitHub agora (tenta de novo mais tarde).", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            procurando.set(false);
        }
    }

    /** A maior versão publicada (não rascunho) acima da atual, do tipo escolhido (estaveis ou todas). */
    private Lancamento escolher(JsonElement json, String quais) {
        if (!json.isJsonArray()) return null;
        boolean aceitaTeste = "todas".equalsIgnoreCase(quais == null ? "" : quais.trim());
        Lancamento melhor = null;
        for (JsonElement e : json.getAsJsonArray()) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            if (bool(o, "draft")) continue;
            Versao v = Versao.ler(texto(o, "tag_name"));
            if (v == null) continue;
            boolean teste = bool(o, "prerelease") || v.teste();
            if (teste && !aceitaTeste) continue;
            if (v.compareTo(atual) <= 0 || melhor != null && v.compareTo(melhor.versao()) <= 0) continue;
            String jarUrl = null, jarNome = null, sha = null;
            long tamanho = 0;
            JsonArray assets = o.has("assets") && o.get("assets").isJsonArray() ? o.getAsJsonArray("assets") : new JsonArray();
            for (JsonElement a : assets) {
                if (!a.isJsonObject()) continue;
                JsonObject ao = a.getAsJsonObject();
                String nome = texto(ao, "name");
                if (nome == null || !nome.toLowerCase(Locale.ROOT).endsWith(".jar") || !nome.toLowerCase(Locale.ROOT).startsWith("cpessencial")) continue;
                jarNome = nome;
                jarUrl = texto(ao, "browser_download_url");
                tamanho = ao.has("size") ? ao.get("size").getAsLong() : 0;
                String digest = texto(ao, "digest");
                if (digest != null && digest.startsWith("sha256:")) sha = digest.substring(7).toLowerCase(Locale.ROOT);
                break;
            }
            String pagina = texto(o, "html_url");
            melhor = new Lancamento(v, teste, pagina != null && pagina.startsWith("https://github.com/") ? pagina : PAGINA,
                    jarUrl, jarNome, tamanho, sha);
        }
        return melhor;
    }

    private static String texto(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }

    // ------------------------------------------------------------------ avisos

    /** "Você está na versão mais recente", no console e no chat de quem tem a permissão (depois que o plugin liga). */
    private void avisarEmDia() {
        String chave = chaveEmDia();
        Object[] kv = {"atual", atual.texto()};
        enviar(Bukkit.getConsoleSender(), chave, kv);
        if (!conf().getBoolean("avisar-no-chat", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) if (p.hasPermission(Permissoes.ATUALIZACOES)) enviar(p, chave, kv);
    }

    private String chaveEmDia() {
        return "todas".equalsIgnoreCase(conf().getString("versoes", "estaveis").trim()) ? "atualizacao-em-dia-teste" : "atualizacao-em-dia";
    }

    /** Refaz a DOCUMENTACAO.html e o CONFIGURADOR.html (o aviso de versão nova aparece ou some neles). */
    private void regerarPaginas() {
        if (plugin instanceof br.com.cpessencial.CpEssencial c) Agenda.tarefa(plugin, c::regerarPaginas);
    }

    /**
     * Para as páginas (DOCUMENTACAO.html e CONFIGURADOR.html): a versão nova encontrada, com o link da página dela no
     * GitHub (estável ou de teste, conforme config.yml > atualizacoes.versoes). null = nenhuma versão nova.
     */
    public static java.util.Map<String, Object> paraPaginas() {
        Atualizador a = instancia;
        Lancamento l = a == null ? null : a.nova;
        if (l == null) return null;
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("nova", l.versao().texto());
        m.put("atual", a.atual.texto());
        m.put("teste", l.teste());
        m.put("link", l.pagina());
        Versao pend = a.versaoPendente;
        m.put("baixada", pend != null && pend.compareTo(l.versao()) >= 0);
        return m;
    }

    private void avisarEncontrada(Lancamento l) {
        String chave = l.teste() ? "atualizacao-disponivel-teste" : "atualizacao-disponivel";
        Object[] kv = {"atual", atual.texto(), "nova", l.versao().texto(), "link", l.pagina()};
        enviar(Bukkit.getConsoleSender(), chave, kv);
        if (!conf().getBoolean("avisar-no-chat", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) if (p.hasPermission(Permissoes.ATUALIZACOES)) enviar(p, chave, kv);
    }

    private void enviar(CommandSender para, String chave, Object... kv) {
        String padrao = switch (chave) {
            case "atualizacao-disponivel-teste" -> "{prefixo}<normal>Versão de teste nova do cpEssencial: <destaque>{nova}</destaque> <suave>(você usa {atual})</suave>. <info><click:open_url:'{link}'>[ver no GitHub]</click>";
            case "atualizacao-baixada" -> "{prefixo}<sucesso>A versão <destaque>{nova}</destaque> do cpEssencial foi baixada e conferida. <normal>Ela entra no lugar da atual quando o servidor reiniciar.";
            case "atualizacao-falhou" -> "{prefixo}<erro>Não consegui baixar a versão {nova} do cpEssencial ({motivo}). <normal>Baixe à mão: <info><click:open_url:'{link}'>[GitHub]</click>";
            case "atualizacao-em-dia" -> "{prefixo}<sucesso>Você está na versão mais recente do cpEssencial.</sucesso> <suave>({atual} · procurando só versões estáveis)";
            case "atualizacao-em-dia-teste" -> "{prefixo}<sucesso>Você está na versão mais recente do cpEssencial.</sucesso> <suave>({atual} · procurando versões estáveis e de teste)";
            case "atualizacao-esperando" -> "{prefixo}<normal>A versão <destaque>{nova}</destaque> do cpEssencial já está baixada: ela entra no lugar da atual quando o servidor reiniciar.";
            default -> "{prefixo}<normal>Versão nova do cpEssencial: <destaque>{nova}</destaque> <suave>(você usa {atual})</suave>. <info><click:open_url:'{link}'>[baixar no GitHub]</click>";
        };
        para.sendMessage(Texto.componente(Idioma.t("geral." + chave, padrao), kv));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if ((nova == null && !verificado) || !p.hasPermission(Permissoes.ATUALIZACOES) || !conf().getBoolean("avisar-no-chat", true)) return;
        Agenda.noJogadorDepois(plugin, p, () -> {
            if (p.isOnline()) situacao(p);
        }, 60L);
    }

    /** A versão nova encontrada, que ela já está baixada esperando o servidor reiniciar, ou que está em dia. */
    private void situacao(CommandSender s) {
        Lancamento l = nova;
        if (l == null) {
            if (verificado && atual != null) enviar(s, chaveEmDia(), "atual", atual.texto());
            return;
        }
        Versao pend = versaoPendente;
        if (pend != null && pend.compareTo(l.versao()) >= 0) enviar(s, "atualizacao-esperando", "nova", pend.texto());
        else enviar(s, l.teste() ? "atualizacao-disponivel-teste" : "atualizacao-disponivel",
                "atual", atual.texto(), "nova", l.versao().texto(), "link", l.pagina());
    }

    // ------------------------------------------------------------------ instalar sozinho

    /** Baixa e confere o .jar novo (fora do tick). Se der certo, ele espera o servidor desligar para entrar no lugar. */
    private void baixar(Lancamento l) {
        if (jarAtual() == null) { // não achou o .jar na pasta plugins: só avisa
            if (!avisouSemJar) {
                avisouSemJar = true;
                Agenda.tarefa(plugin, () -> enviar(Bukkit.getConsoleSender(), "atualizacao-falhou", "nova", l.versao().texto(),
                        "motivo", "não achei o .jar do cpEssencial na pasta plugins", "link", l.pagina()));
            }
            return;
        }
        Path pasta = pastaPlugins().toPath();
        String nomeFinal = l.jarNome();
        if (nomeFinal.contains("/") || nomeFinal.contains("\\") || nomeFinal.contains("..")) return; // nome estranho: não baixa
        Path parcial = pasta.resolve(nomeFinal + ".baixando");
        Path pronto = pasta.resolve(nomeFinal + FINAL_PENDENTE);
        try {
            if (l.tamanho() > TAMANHO_MAXIMO) throw new IOException("arquivo grande demais");
            URI uri = URI.create(l.jarUrl());
            if (!doGithub(uri)) throw new IOException("endereço fora do GitHub");
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(2))
                    .header("User-Agent", "cpEssencial-atualizador").header("Accept", "application/octet-stream").GET().build();
            HttpResponse<InputStream> r = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200 || !doGithub(r.uri())) {
                r.body().close();
                throw new IOException("o GitHub respondeu " + r.statusCode());
            }
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long total = 0;
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(parcial)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > TAMANHO_MAXIMO) throw new IOException("arquivo grande demais");
                    sha.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            String hash = HexFormat.of().formatHex(sha.digest());
            if (l.sha256() != null && !l.sha256().equals(hash)) throw new IOException("o arquivo baixado não confere com o do GitHub (SHA-256)");
            Versao doArquivo = versaoDoJar(parcial.toFile());
            if (doArquivo == null || doArquivo.compareTo(l.versao()) != 0) throw new IOException("o arquivo não é o cpEssencial " + l.versao().texto());
            limparPendentes(pasta, parcial); // downloads antigos (menos este, que acabou de chegar)
            ConfigArquivo.trocar(parcial, pronto); // repete se o antivírus estiver lendo o .jar recém-baixado
            pendente = pronto;
            versaoPendente = l.versao();
            registrarGancho();
            regerarPaginas(); // as páginas passam a dizer que ela já foi baixada
            Agenda.tarefa(plugin, () -> {
                enviar(Bukkit.getConsoleSender(), "atualizacao-baixada", "nova", l.versao().texto());
                if (conf().getBoolean("avisar-no-chat", true)) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (p.hasPermission(Permissoes.ATUALIZACOES)) enviar(p, "atualizacao-baixada", "nova", l.versao().texto());
                    }
                }
            });
        } catch (IOException | RuntimeException | java.security.NoSuchAlgorithmException e) {
            try {
                Files.deleteIfExists(parcial);
            } catch (IOException ignorado) {
                // fica para a próxima tentativa (é sobrescrito)
            }
            String motivo = e instanceof java.nio.file.FileSystemException f
                    ? "não consegui mexer no arquivo " + (f.getFile() == null ? "?" : Path.of(f.getFile()).getFileName())
                            + " (" + e.getClass().getSimpleName() + (f.getReason() == null ? "" : ": " + f.getReason()) + ")"
                    : e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            Agenda.tarefa(plugin, () -> enviar(Bukkit.getConsoleSender(), "atualizacao-falhou", "nova", l.versao().texto(),
                    "motivo", motivo, "link", l.pagina()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean doGithub(URI u) {
        String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        return "https".equalsIgnoreCase(u.getScheme())
                && (h.equals("github.com") || h.endsWith(".github.com") || h.endsWith(".githubusercontent.com"));
    }

    /** Versão do plugin.yml de um .jar, se ele for o cpEssencial (null = não é). */
    private static Versao versaoDoJar(File f) {
        try (ZipFile z = new ZipFile(f)) {
            ZipEntry e = z.getEntry("plugin.yml");
            if (e == null) return null;
            try (InputStream in = z.getInputStream(e)) {
                YamlConfiguration y = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
                if (!"cpEssencial".equals(y.getString("name"))) return null;
                return Versao.ler(y.getString("version"));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Apaga downloads antigos que ficaram pela metade ou que já não são a versão mais nova (menos o arquivo manter). */
    private void limparPendentes(Path pasta, Path manter) {
        File[] l = pasta.toFile().listFiles((d, n) -> n.startsWith("cpEssencial") && (n.endsWith(FINAL_PENDENTE) || n.endsWith(".jar.baixando")));
        if (l == null) return;
        for (File f : l) {
            if (manter != null && f.toPath().toAbsolutePath().normalize().equals(manter.toAbsolutePath().normalize())) continue;
            if (!f.delete()) f.deleteOnExit();
        }
    }

    /** Ao ligar: um .jar baixado antes (o servidor não chegou a desligar direito) continua esperando. */
    private void verPendenteNoDisco() {
        File pasta = pastaPlugins();
        File[] l = pasta.listFiles((d, n) -> n.startsWith("cpEssencial") && n.endsWith(FINAL_PENDENTE));
        if (l == null) return;
        for (File f : l) {
            Versao v = versaoDoJar(f);
            if (v == null || atual == null || v.compareTo(atual) <= 0) {
                if (!f.delete()) f.deleteOnExit(); // já instalada (ou inválida): não serve mais
                continue;
            }
            if (versaoPendente == null || v.compareTo(versaoPendente) > 0) {
                pendente = f.toPath();
                versaoPendente = v;
            }
        }
        if (pendente != null && jarAtual() != null) {
            registrarGancho();
            enviar(Bukkit.getConsoleSender(), "atualizacao-esperando", "nova", versaoPendente.texto());
        }
    }

    /**
     * Quando o Java for encerrar (servidor desligando ou reiniciando): espera o plugin descarregar (o Paper fecha o
     * .jar dele), apaga o .jar antigo e põe o novo no lugar. Se o antigo não puder ser apagado (o Windows às vezes
     * segura o arquivo), não troca nada: tenta de novo no próximo desligamento (dois cpEssencial na pasta plugins
     * seriam um problema maior).
     */
    private void registrarGancho() {
        if (ganchoRegistrado) return;
        ganchoRegistrado = true;
        Path antigo = jarAtual().toPath();
        Thread t = new Thread(() -> trocarArquivos(this, antigo), "cpEssencial-atualizacao");
        try {
            Runtime.getRuntime().addShutdownHook(t);
        } catch (IllegalStateException jaDesligando) {
            ganchoRegistrado = false;
        }
    }

    /** Roda no desligamento do Java: só usa classes do próprio Java (o .jar do plugin já pode estar fechado). */
    private static void trocarArquivos(Atualizador a, Path antigo) {
        try {
            for (int i = 0; i < 600 && !descarregado; i++) Thread.sleep(100); // até 60 s esperando o plugin descarregar
            if (!descarregado) return;
            Path novo = a.pendente;
            if (novo == null || !Files.isRegularFile(novo)) return;
            String nome = novo.getFileName().toString();
            Path destino = novo.resolveSibling(nome.substring(0, nome.length() - FINAL_PENDENTE.length()));
            boolean apagou = false;
            for (int i = 0; i < 50 && !apagou; i++) {
                try {
                    Files.deleteIfExists(antigo);
                    apagou = true;
                } catch (IOException ocupado) {
                    Thread.sleep(200); // o Windows ainda segura o arquivo: espera um pouco
                }
            }
            if (!apagou) return;
            // o .jar antigo já saiu: o novo PRECISA entrar (sem ele o servidor liga sem o cpEssencial)
            boolean moveu = false;
            for (int i = 0; i < 50 && !moveu; i++) {
                try {
                    Files.move(novo, destino, StandardCopyOption.REPLACE_EXISTING);
                    moveu = true;
                } catch (IOException ocupado) {
                    Thread.sleep(200); // antivírus ou indexador lendo o arquivo: espera um pouco
                }
            }
            if (!moveu) Files.copy(novo, destino, StandardCopyOption.REPLACE_EXISTING); // último recurso: copia
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignorado) {
            // fica para o próximo desligamento (o .atualizacao continua na pasta)
        }
    }

    // ------------------------------------------------------------------ para outras partes do plugin

    /** /cpessencial: mostra a versão nova (se houver) para quem recebe os avisos de atualização. */
    public static void mostrar(CommandSender s) {
        Atualizador a = instancia;
        if (a != null && s.hasPermission(Permissoes.ATUALIZACOES)) a.situacao(s);
    }
}
