package br.com.cpessencial.modulos.discord;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Invisivel;
import br.com.cpessencial.core.LuckPermsPonte;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import br.com.cpessencial.modulos.gestao.GestaoModulo;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discord: liga o servidor do Minecraft a um servidor do Discord.
 * <ul>
 *   <li>Do jogo para o Discord: chat (com o nome e a cabeça do jogador, por webhook), entradas, saídas, primeira
 *       entrada, mortes, conquistas, servidor ligou/desligou e os anúncios do plugin (punições, cadeia...).</li>
 *   <li>Do Discord para o jogo: as mensagens dos canais escolhidos, com o nome e a cor do cargo.</li>
 *   <li>Status do bot com os jogadores online; comandos no Discord: /lista, /vincular, /desvincular e /executar.</li>
 *   <li>Cópia do console num canal (e comandos por ele, só para cargos liberados).</li>
 *   <li>Vínculo de contas (código de 6 dígitos), exigir vínculo para entrar, cargo de vinculado, apelido no Discord
 *       e cargos nos dois sentidos (permissão → cargo; cargo → grupo).</li>
 * </ul>
 * Tudo o que fala com o Discord roda fora do tick do servidor (WebSocket e HTTP do Java, sem bibliotecas extras).
 * Nos eventos do jogo só se monta o texto e se põe numa fila. Segurança: nenhuma mensagem enviada consegue marcar
 * @everyone, @here ou cargos; o texto que vem do Discord nunca vira formatação ou clique no jogo; o token nunca é
 * mostrado.
 */
public final class DiscordModulo extends Modulo {

    /** O que acontece no jogo e pode ir para o Discord (as chaves de "enviar"). */
    static final List<String> TIPOS = List.of("chat", "entrada", "saida", "primeira-entrada", "morte", "conquista",
            "servidor-ligou", "servidor-desligou", "anuncios", "anuncios-da-equipe");
    private static final Pattern ID = Pattern.compile("\\d{15,25}");
    private static final Pattern SETA = Pattern.compile("\\s*->\\s*");
    private static final Pattern ICONE_NO_COMECO = Pattern.compile("^[^\\p{L}\\p{N}_\\s]{1,3}\\s+");
    private static final String MARCA = "mensagem";

    private ConfigArquivo dados;
    private Vinculos vinculos;
    private volatile Conf conf;

    private HttpClient http;
    private ExecutorService rede;
    private ScheduledExecutorService agenda;
    private volatile Rest rest;
    private volatile Gateway gateway;
    private ConsoleDiscord console;
    private ScheduledFuture<?> tarefaConsole;
    private volatile String botId, appId;
    private volatile boolean avisouLigou;

    private record Cargo(String nome, int cor, int posicao) {}

    private final Map<String, Cargo> cargos = new ConcurrentHashMap<>();
    private final Map<String, String> nomesCanais = new ConcurrentHashMap<>();
    private volatile String webhookId, webhookToken;
    private final AtomicInteger online = new AtomicInteger();
    private final AtomicBoolean statusAgendado = new AtomicBoolean();
    private final BiConsumer<Component, Boolean> gancho = this::anuncio;
    private final BiConsumer<Player, Component> ganchoMorte = this::morteDoPlugin;

    /** As opções lidas do discord.yml (lidas no tick, usadas em qualquer thread: nada aqui muda depois). */
    record Conf(String token, String servidorId, String convite, Map<String, String> enviar, Map<String, String> formatos,
                boolean webhook, String webhookNome, String webhookAvatar, String webhookFormato, boolean incluirCancelado,
                Set<String> canaisDoDiscord, String formatoDoDiscord, String corPadrao, boolean converter, int tamanhoMaximo,
                boolean anexos, boolean ignorarBots, boolean soVinculados, Set<String> cargosPermitidos,
                boolean status, int tipoStatus, String textoStatus,
                boolean cmdLista, boolean cmdVincular, boolean cmdExecutar, Set<String> cargosExecutar,
                String consoleCanal, boolean esconderIps, boolean consoleComandos, Set<String> cargosConsole, Set<String> bloqueados,
                boolean vinculo, int expiraMinutos, boolean exigir, String cargoVinculado, boolean apelidoNoDiscord,
                List<String[]> cargosDoMinecraft, Map<String, String> cargosDoDiscord, String darGrupo, String tirarGrupo) {

        boolean configurado() {
            return !token.isBlank() && ID.matcher(servidorId).matches();
        }
    }

    public DiscordModulo(CpEssencial plugin) {
        super(plugin, "discord", "Discord");
    }

    /** /comandosdiscord ? (o /discord já é o link do convite). */
    @Override
    protected String nomeDaAjuda() {
        return "comandosdiscord";
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/discord.yml", false);
        vinculos = new Vinculos(dados);
        conf = lerConf();
        online.set(visiveis());
        ligarConexao();
        Modulo.aoAnunciar = gancho;
        Modulo.aoMorrer = ganchoMorte;
    }

    @Override
    protected void aoDesativar() {
        if (Modulo.aoAnunciar == gancho) Modulo.aoAnunciar = null;
        if (Modulo.aoMorrer == ganchoMorte) Modulo.aoMorrer = null;
        desligarConexao(true);
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // desligado
        conf = lerConf();
        desligarConexao(false); // reconecta com as opções novas (o "servidor ligou" não é enviado de novo)
        ligarConexao();
    }

    private Conf lerConf() {
        ConfigurationSection c = conf();
        Map<String, String> canais = new HashMap<>();
        ConfigurationSection sc = c.getConfigurationSection("canais");
        if (sc != null) for (String k : sc.getKeys(false)) {
            String id = sc.getString(k, "").trim();
            if (ID.matcher(id).matches()) canais.put(k.toLowerCase(Locale.ROOT), id);
        }
        java.util.function.Function<String, String> canal = n -> n == null || n.isBlank() ? null : canais.get(n.trim().toLowerCase(Locale.ROOT));
        Map<String, String> enviar = new HashMap<>();
        for (String t : TIPOS) {
            String id = canal.apply(c.getString("enviar." + t, ""));
            if (id != null) enviar.put(t, id);
        }
        Map<String, String> formatos = new HashMap<>();
        ConfigurationSection sf = c.getConfigurationSection("formatos");
        if (sf != null) for (String k : sf.getKeys(false)) formatos.put(k, sf.getString(k, ""));
        Set<String> doDiscord = new HashSet<>();
        for (String n : c.getStringList("do-discord.canais")) {
            String id = canal.apply(n);
            if (id != null) doDiscord.add(id);
        }
        List<String[]> mc = new ArrayList<>();
        for (String l : c.getStringList("vinculo.cargos-do-minecraft")) {
            String[] p = SETA.split(l.trim(), 2);
            if (p.length == 2 && !p[0].isBlank() && ID.matcher(p[1].trim()).matches()) mc.add(new String[]{p[0].trim(), p[1].trim()});
        }
        Map<String, String> dc = new LinkedHashMap<>();
        for (String l : c.getStringList("vinculo.cargos-do-discord")) {
            String[] p = SETA.split(l.trim(), 2);
            if (p.length == 2 && ID.matcher(p[0].trim()).matches() && p[1].trim().matches("[A-Za-z0-9_.-]{1,64}")) dc.put(p[0].trim(), p[1].trim());
        }
        Set<String> bloqueados = new HashSet<>();
        for (String b : c.getStringList("comandos-bloqueados")) bloqueados.add(b.trim().toLowerCase(Locale.ROOT).replaceFirst("^/", ""));
        String tipo = c.getString("status.tipo", "jogando").toLowerCase(Locale.ROOT);
        int tipoStatus = switch (tipo) {
            case "ouvindo" -> 2;
            case "assistindo" -> 3;
            case "competindo" -> 5;
            case "personalizado" -> 4;
            default -> 0;
        };
        String cargoVinculado = c.getString("vinculo.cargo-de-vinculado", "").trim();
        return new Conf(c.getString("token", "").trim(), c.getString("servidor-id", "").trim(), c.getString("convite", "").trim(),
                Map.copyOf(enviar), Map.copyOf(formatos),
                c.getBoolean("webhook.usar", true), c.getString("webhook.nome", "{jogador}"),
                c.getString("webhook.avatar", "https://mc-heads.net/avatar/{jogador}/128"), c.getString("webhook.formato", "{mensagem}"),
                c.getBoolean("incluir-chat-cancelado", true),
                Set.copyOf(doDiscord), c.getString("do-discord.formato", "<#5865F2>[Discord]</#5865F2> {nome}: {mensagem}"),
                c.getString("do-discord.cor-padrao", "#FFFFFF"), c.getBoolean("do-discord.converter-formatacao", true),
                Math.max(16, c.getInt("do-discord.tamanho-maximo", 256)), c.getBoolean("do-discord.anexos", true),
                c.getBoolean("do-discord.ignorar-bots", true), c.getBoolean("do-discord.so-vinculados", false),
                ids(c.getStringList("do-discord.cargos-permitidos")),
                c.getBoolean("status.ligado", true), tipoStatus, c.getString("status.texto", "{online}/{max}"),
                c.getBoolean("comandos-do-discord.lista", true), c.getBoolean("comandos-do-discord.vincular", true),
                c.getBoolean("comandos-do-discord.executar", false), ids(c.getStringList("comandos-do-discord.cargos-do-executar")),
                canal.apply(c.getString("console.canal", "")), c.getBoolean("console.esconder-ips", true),
                c.getBoolean("console.executar-comandos", false), ids(c.getStringList("console.cargos")), Set.copyOf(bloqueados),
                c.getBoolean("vinculo.ligado", true), Math.max(1, c.getInt("vinculo.codigo-expira-minutos", 10)),
                c.getBoolean("vinculo.exigir-para-entrar", false), ID.matcher(cargoVinculado).matches() ? cargoVinculado : "",
                c.getBoolean("vinculo.apelido-no-discord", false), List.copyOf(mc), Map.copyOf(dc),
                c.getString("vinculo.dar-grupo", "lp user {jogador} parent add {grupo}"),
                c.getString("vinculo.tirar-grupo", "lp user {jogador} parent remove {grupo}"));
    }

    private static Set<String> ids(List<String> l) {
        Set<String> s = new HashSet<>();
        for (String x : l) if (x != null && ID.matcher(x.trim()).matches()) s.add(x.trim());
        return Set.copyOf(s);
    }

    private static ThreadFactory fabrica(String nome) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, nome + "-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }

    private void ligarConexao() {
        Conf c = conf;
        if (!c.configurado()) {
            plugin.getLogger().info("Discord: coloque o token do bot e o servidor-id em modulos/discord.yml (o passo a passo está no começo do arquivo).");
            return;
        }
        rede = Executors.newFixedThreadPool(2, fabrica("cpEssencial-discord"));
        agenda = Executors.newSingleThreadScheduledExecutor(fabrica("cpEssencial-discord-agenda"));
        // HTTP/1.1: funciona igual atrás de qualquer proxy/firewall (o volume de pedidos é pequeno)
        http = HttpClient.newBuilder().executor(rede).version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(15)).build();
        rest = new Rest(System.getProperty("cpessencial.discord.api", Rest.API_PADRAO), c.token(), http);
        boolean conteudo = !c.canaisDoDiscord().isEmpty() || (c.consoleCanal() != null && c.consoleComandos());
        int intents = Gateway.INTENT_GUILDS | Gateway.INTENT_MENSAGENS | (conteudo ? Gateway.INTENT_CONTEUDO : 0);
        Gateway g = new Gateway(http, System.getProperty("cpessencial.discord.gateway", Gateway.URL_PADRAO), c.token(), intents,
                ouvinte, agenda, plugin.getLogger());
        g.presencaInicial(presenca());
        gateway = g;
        g.conectar();
        if (c.consoleCanal() != null) {
            ConsoleDiscord cd = new ConsoleDiscord(c.esconderIps());
            console = cd;
            cd.ligar();
            String canal = c.consoleCanal();
            tarefaConsole = agenda.scheduleWithFixedDelay(() -> cd.juntar(t -> enviarTexto(canal, t, true)), 2, 2, TimeUnit.SECONDS);
        }
    }

    private void desligarConexao(boolean avisar) {
        Rest r = rest;
        Conf c = conf;
        if (avisar && r != null && avisouLigou) {
            String canal = c.enviar().get("servidor-desligou");
            if (canal != null) r.agoraEsperando("POST", "/channels/" + canal + "/messages", mensagem(formatar("servidor-desligou", Map.of())), 3000);
        }
        if (tarefaConsole != null) tarefaConsole.cancel(false);
        tarefaConsole = null;
        if (console != null) console.desligar();
        console = null;
        if (gateway != null) gateway.fechar();
        gateway = null;
        if (r != null) r.desligar();
        rest = null;
        if (agenda != null) agenda.shutdownNow();
        agenda = null;
        if (rede != null) rede.shutdown();
        rede = null;
        http = null;
        botId = null;
        appId = null;
        webhookId = null;
        webhookToken = null;
        cargos.clear();
        nomesCanais.clear();
    }

    // ------------------------------------------------------------------ eventos do Discord (thread do gateway)

    private volatile long ultimoErroEvento;

    private final Gateway.Ouvinte ouvinte = new Gateway.Ouvinte() {
        @Override
        public void evento(String tipo, JsonObject d) {
            try {
                switch (tipo) {
                    case "READY" -> {
                        botId = texto(d.getAsJsonObject("user"), "id");
                        JsonObject app = d.getAsJsonObject("application");
                        appId = app != null ? texto(app, "id") : botId;
                        plugin.getLogger().info("Discord: conectado como " + texto(d.getAsJsonObject("user"), "username") + ".");
                    }
                    case "GUILD_CREATE" -> guilda(d);
                    case "GUILD_ROLE_CREATE", "GUILD_ROLE_UPDATE" -> {
                        if (daGuilda(d) && d.has("role")) cargo(d.getAsJsonObject("role"));
                    }
                    case "GUILD_ROLE_DELETE" -> {
                        if (daGuilda(d)) cargos.remove(texto(d, "role_id"));
                    }
                    case "CHANNEL_CREATE", "CHANNEL_UPDATE" -> {
                        if (daGuilda(d)) nomesCanais.put(texto(d, "id"), texto(d, "name"));
                    }
                    case "CHANNEL_DELETE" -> nomesCanais.remove(texto(d, "id"));
                    case "MESSAGE_CREATE" -> mensagemDoDiscord(d);
                    case "INTERACTION_CREATE" -> interacao(d);
                    default -> { }
                }
            } catch (RuntimeException e) {
                long agora = System.currentTimeMillis();
                if (agora - ultimoErroEvento >= 300_000) { // no máximo um aviso a cada 5 minutos
                    ultimoErroEvento = agora;
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "Discord: falha ao tratar o evento " + tipo, e);
                }
            }
        }

        @Override
        public void pronto(boolean retomada) {
            if (!retomada) {
                registrarComandosDoDiscord();
                prepararWebhook();
            }
            if (!avisouLigou) {
                avisouLigou = true;
                enviar("servidor-ligou", Map.of(), null);
            }
            atualizarStatus();
        }

        @Override
        public void problema(String motivo, boolean parou) {
            plugin.getLogger().warning("Discord: " + motivo + (parou ? " A conexão com o Discord foi parada (corrija e use /cpessencial recarregar)." : ""));
        }
    };

    private boolean daGuilda(JsonObject d) {
        return conf.servidorId().equals(texto(d, "guild_id"));
    }

    private void guilda(JsonObject d) {
        if (!conf.servidorId().equals(texto(d, "id"))) return;
        if (d.has("roles")) for (JsonElement r : d.getAsJsonArray("roles")) cargo(r.getAsJsonObject());
        if (d.has("channels")) for (JsonElement c : d.getAsJsonArray("channels")) {
            JsonObject o = c.getAsJsonObject();
            nomesCanais.put(texto(o, "id"), texto(o, "name"));
        }
    }

    private void cargo(JsonObject r) {
        cargos.put(texto(r, "id"), new Cargo(texto(r, "name"), r.has("color") ? r.get("color").getAsInt() : 0,
                r.has("position") ? r.get("position").getAsInt() : 0));
    }

    // ------------------------------------------------------------------ Discord -> Minecraft

    private static final Pattern MENCAO = Pattern.compile("<@!?(\\d+)>"), MENCAO_CARGO = Pattern.compile("<@&(\\d+)>"),
            MENCAO_CANAL = Pattern.compile("<#(\\d+)>"), EMOJI = Pattern.compile("<a?:(\\w{1,32}):\\d+>"),
            CONTROLE = Pattern.compile("[\\p{Cntrl}&&[^\\n]]|§");

    private void mensagemDoDiscord(JsonObject d) {
        Conf c = conf;
        if (!c.servidorId().equals(texto(d, "guild_id"))) return;
        JsonObject autor = d.getAsJsonObject("author");
        if (autor == null || d.has("webhook_id") && !d.get("webhook_id").isJsonNull()) return; // webhooks (inclusive o nosso): sem eco
        String autorId = texto(autor, "id");
        if (autorId.equals(botId)) return;
        boolean bot = autor.has("bot") && autor.get("bot").getAsBoolean();
        String canal = texto(d, "channel_id");
        JsonObject membro = d.has("member") && d.get("member").isJsonObject() ? d.getAsJsonObject("member") : new JsonObject();
        Set<String> cargosDoMembro = cargosDe(membro);
        String conteudo = d.has("content") ? d.get("content").getAsString() : "";
        if (canal.equals(c.consoleCanal())) {
            if (!bot && c.consoleComandos()) comandoPeloConsole(autorId, nomeDe(autor, membro), cargosDoMembro, conteudo);
            return;
        }
        if (!c.canaisDoDiscord().contains(canal) || (bot && c.ignorarBots())) return;
        if (!c.cargosPermitidos().isEmpty() && java.util.Collections.disjoint(c.cargosPermitidos(), cargosDoMembro)) return;
        if (c.soVinculados() && vinculos.jogadorDe(autorId) == null) return;

        String texto = limparConteudo(conteudo, d);
        if (texto.codePointCount(0, texto.length()) > c.tamanhoMaximo()) {
            texto = texto.substring(0, texto.offsetByCodePoints(0, c.tamanhoMaximo())) + "…";
        }
        Component msg = componenteDoDiscord(texto, c.converter());
        if (c.anexos() && d.has("attachments")) {
            for (JsonElement a : d.getAsJsonArray("attachments")) {
                String url = texto(a.getAsJsonObject(), "url");
                // só links do próprio Discord viram clique (nada de link escondido para outro lugar)
                if (url.startsWith("https://cdn.discordapp.com/") || url.startsWith("https://media.discordapp.net/")) {
                    msg = msg.append(Component.text(texto.isEmpty() ? "" : " ")).append(Texto.componente(bruto("anexo"))
                            .clickEvent(ClickEvent.openUrl(url)));
                    texto = "x";
                }
            }
        }
        if (texto.isBlank()) return;
        Cargo topo = null;
        for (String id : cargosDoMembro) {
            Cargo cg = cargos.get(id);
            if (cg != null && (topo == null || cg.posicao() > topo.posicao())) topo = cg;
        }
        Cargo colorido = null;
        for (String id : cargosDoMembro) {
            Cargo cg = cargos.get(id);
            if (cg != null && cg.cor() != 0 && (colorido == null || cg.posicao() > colorido.posicao())) colorido = cg;
        }
        String cor = colorido != null ? String.format("#%06X", colorido.cor() & 0xFFFFFF) : c.corPadrao();
        Component finalMsg = msg;
        Component linha = Texto.componente(c.formatoDoDiscord(), "nome", nomeDe(autor, membro), "cargo", topo == null ? "" : topo.nome(),
                "cor", cor, "mensagem", Texto.fmt(MARCA))
                .replaceText(TextReplacementConfig.builder().matchLiteral(MARCA).replacement(b -> finalMsg).build());
        br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(linha);
            Bukkit.getConsoleSender().sendMessage(linha);
        });
    }

    /** Menções, canais e emojis do Discord em texto simples; sem caracteres de controle nem códigos de cor. */
    private String limparConteudo(String s, JsonObject d) {
        Map<String, String> pessoas = new HashMap<>();
        if (d.has("mentions")) for (JsonElement m : d.getAsJsonArray("mentions")) {
            JsonObject u = m.getAsJsonObject();
            JsonObject mm = u.has("member") && u.get("member").isJsonObject() ? u.getAsJsonObject("member") : new JsonObject();
            pessoas.put(texto(u, "id"), nomeDe(u, mm));
        }
        s = substituir(MENCAO, s, id -> "@" + pessoas.getOrDefault(id, "?"));
        s = substituir(MENCAO_CARGO, s, id -> "@" + (cargos.containsKey(id) ? cargos.get(id).nome() : "?"));
        s = substituir(MENCAO_CANAL, s, id -> "#" + nomesCanais.getOrDefault(id, "?"));
        s = EMOJI.matcher(s).replaceAll(":$1:");
        return CONTROLE.matcher(s).replaceAll("").strip();
    }

    private static String substituir(Pattern p, String s, java.util.function.Function<String, String> f) {
        Matcher m = p.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(f.apply(m.group(1))));
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * O texto do Discord como componente do jogo. Tudo é escapado antes (ninguém consegue usar cores, cliques ou
     * outras tags pelo Discord); depois, se ligado, só **negrito**, *itálico*, __sublinhado__ e ~~riscado~~ viram estilo.
     */
    static Component componenteDoDiscord(String texto, boolean converter) {
        String s = MiniMessage.miniMessage().escapeTags(texto);
        if (converter) {
            s = s.replaceAll("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*", "<bold>$1</bold>")
                    .replaceAll("__(?=\\S)(.+?)(?<=\\S)__", "<underlined>$1</underlined>")
                    .replaceAll("~~(?=\\S)(.+?)(?<=\\S)~~", "<strikethrough>$1</strikethrough>")
                    .replaceAll("(?<![\\w*])\\*(?=\\S)(.+?)(?<=\\S)\\*(?![\\w*])", "<italic>$1</italic>")
                    .replaceAll("(?<![\\w\\\\])_(?=\\S)(.+?)(?<=\\S)_(?!\\w)", "<italic>$1</italic>");
        }
        return MiniMessage.miniMessage().deserialize(s);
    }

    private static Set<String> cargosDe(JsonObject membro) {
        Set<String> s = new HashSet<>();
        if (membro.has("roles")) for (JsonElement r : membro.getAsJsonArray("roles")) s.add(r.getAsString());
        return s;
    }

    private static String nomeDe(JsonObject usuario, JsonObject membro) {
        String n = texto(membro, "nick");
        if (n.isBlank()) n = texto(usuario, "global_name");
        if (n.isBlank()) n = texto(usuario, "username");
        return n.isBlank() ? "?" : n;
    }

    // ------------------------------------------------------------------ comandos do Discord

    private String nomeComando(String id) {
        String n = bruto("dc-nome-" + id).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]", "");
        return n.isEmpty() || n.length() > 32 ? id : n;
    }

    private void registrarComandosDoDiscord() {
        Rest r = rest;
        Conf c = conf;
        if (r == null || appId == null) return;
        JsonArray lista = new JsonArray();
        if (c.cmdLista()) lista.add(comandoDiscord(nomeComando("lista"), bruto("dc-desc-lista"), null, null));
        if (c.cmdVincular() && c.vinculo()) {
            lista.add(comandoDiscord(nomeComando("vincular"), bruto("dc-desc-vincular"), nomeComando("codigo"), bruto("dc-desc-codigo")));
            lista.add(comandoDiscord(nomeComando("desvincular"), bruto("dc-desc-desvincular"), null, null));
        }
        if (c.cmdExecutar()) lista.add(comandoDiscord(nomeComando("executar"), bruto("dc-desc-executar"), nomeComando("comando"), bruto("dc-desc-comando")));
        r.pedir("PUT", "/applications/" + appId + "/guilds/" + c.servidorId() + "/commands", lista, false)
                .exceptionally(e -> {
                    plugin.getLogger().warning("Discord: não consegui criar os comandos no Discord (" + causa(e) + "). Adicione o bot de novo com "
                            + "\"applications.commands\" marcado (passo 4 do discord.yml).");
                    return null;
                });
    }

    private static JsonObject comandoDiscord(String nome, String descricao, String opcao, String descOpcao) {
        JsonObject o = new JsonObject();
        o.addProperty("name", nome);
        o.addProperty("type", 1);
        o.addProperty("description", cortar(descricao, 100));
        if (opcao != null) {
            JsonObject op = new JsonObject();
            op.addProperty("type", 3);
            op.addProperty("name", opcao);
            op.addProperty("description", cortar(descOpcao, 100));
            op.addProperty("required", true);
            JsonArray ops = new JsonArray();
            ops.add(op);
            o.add("options", ops);
        }
        return o;
    }

    private void interacao(JsonObject d) {
        if (d.get("type").getAsInt() != 2) return; // só comandos
        Conf c = conf;
        if (!c.servidorId().equals(texto(d, "guild_id"))) return;
        String id = texto(d, "id"), token = texto(d, "token");
        JsonObject dados = d.getAsJsonObject("data");
        String nome = texto(dados, "name");
        JsonObject membro = d.has("member") ? d.getAsJsonObject("member") : new JsonObject();
        JsonObject usuario = membro.has("user") ? membro.getAsJsonObject("user") : new JsonObject();
        String usuarioId = texto(usuario, "id");
        Set<String> cargosDoMembro = cargosDe(membro);
        String opcao = "";
        if (dados.has("options")) for (JsonElement e : dados.getAsJsonArray("options")) opcao = texto(e.getAsJsonObject(), "value");

        if (nome.equals(nomeComando("lista")) && c.cmdLista()) {
            adiar(id, token, false);
            br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
                List<String> nomes = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) if (!Invisivel.esta(p)) nomes.add(escaparMd(p.getName()));
                nomes.sort(String.CASE_INSENSITIVE_ORDER);
                editar(token, nomes.isEmpty() ? bruto("dc-lista-vazia")
                        : discord(bruto("dc-lista"), "online", String.valueOf(nomes.size()), "max", String.valueOf(Bukkit.getMaxPlayers()), "jogadores", String.join(", ", nomes)));
            });
        } else if (nome.equals(nomeComando("vincular")) && c.cmdVincular()) {
            if (!c.vinculo()) {
                responder(id, token, bruto("dc-desligado"), true);
                return;
            }
            Vinculos.Uso u = vinculos.usar(usuarioId, texto(usuario, "username"), opcao);
            switch (u.resultado()) {
                case VINCULADO -> {
                    responder(id, token, discord(bruto("dc-vinculado"), "jogador", escaparMd(u.nome())), true);
                    String conta = texto(usuario, "username");
                    br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
                        vinculos.gravar();
                        Player p = Bukkit.getPlayer(u.jogador());
                        if (p != null) {
                            msg(p, "vinculado", "conta", conta);
                            sincronizar(p);
                        }
                    });
                }
                case DISCORD_JA_VINCULADO -> responder(id, token, discord(bruto("dc-ja-vinculado"), "jogador", escaparMd(vinculos.nomeDe(u.jogador())),
                        "comando", nomeComando("desvincular")), true);
                case BLOQUEADO -> responder(id, token, bruto("dc-bloqueado"), true);
                default -> responder(id, token, discord(bruto("dc-codigo-invalido"), "comando", primeiroNome("vincular")), true);
            }
        } else if (nome.equals(nomeComando("desvincular")) && c.cmdVincular()) {
            UUID j = vinculos.jogadorDe(usuarioId);
            if (j == null) {
                responder(id, token, bruto("dc-nao-vinculado"), true);
                return;
            }
            String jogador = vinculos.nomeDe(j);
            responder(id, token, discord(bruto("dc-desvinculado"), "jogador", escaparMd(jogador)), true);
            br.com.cpessencial.core.Agenda.tarefa(plugin, () -> desfazerVinculo(j, jogador));
        } else if (nome.equals(nomeComando("executar")) && c.cmdExecutar()) {
            if (java.util.Collections.disjoint(c.cargosExecutar(), cargosDoMembro)) {
                responder(id, token, bruto("dc-sem-permissao"), true);
                return;
            }
            String comando = opcao.strip().replaceFirst("^/", "");
            if (comando.isEmpty() || bloqueado(comando)) {
                responder(id, token, bruto("dc-comando-bloqueado"), true);
                return;
            }
            adiar(id, token, true);
            String quem = nomeDe(usuario, membro);
            br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
                plugin.getLogger().info("Discord: " + quem + " (" + usuarioId + ") executou pelo Discord: /" + comando);
                // roda como o console (aparece como [Server]) e devolve o que o comando escreveu no console
                String titulo = discord(bruto("dc-executado"), "comando", "/" + comando);
                String semResposta = bruto("dc-sem-resposta");
                ConsoleDiscord.capturar(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), comando), saida -> {
                    String resposta = saida.isEmpty() ? semResposta : String.join("\n", saida).replace("```", "`​``");
                    editar(token, titulo + "\n```\n" + cortar(resposta, 1800) + "\n```");
                });
            });
        }
    }

    private void comandoPeloConsole(String autorId, String quem, Set<String> cargosDoMembro, String conteudo) {
        Conf c = conf;
        if (java.util.Collections.disjoint(c.cargosConsole(), cargosDoMembro)) return;
        String comando = conteudo.strip().replaceFirst("^/", "");
        if (comando.isEmpty() || comando.contains("\n")) return;
        if (bloqueado(comando)) {
            enviarTexto(c.consoleCanal(), bruto("dc-comando-bloqueado"), false);
            return;
        }
        br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
            plugin.getLogger().info("Discord: " + quem + " (" + autorId + ") executou pelo canal do console: /" + comando);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), comando);
        });
    }

    /** O comando está na lista dos que nunca rodam pelo Discord? (vale também "minecraft:stop" etc.) */
    private boolean bloqueado(String comando) {
        String base = comando.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (base.contains(":")) base = base.substring(base.indexOf(':') + 1);
        return conf.bloqueados().contains(base);
    }

    private void responder(String id, String token, String texto, boolean privado) {
        Rest r = rest;
        if (r == null) return;
        JsonObject d = mensagem(texto);
        if (privado) d.addProperty("flags", 64);
        JsonObject b = new JsonObject();
        b.addProperty("type", 4);
        b.add("data", d);
        r.agora("POST", "/interactions/" + id + "/" + token + "/callback", b);
    }

    /** "Pensando..." no Discord: a resposta vem depois ({@link #editar}). */
    private void adiar(String id, String token, boolean privado) {
        Rest r = rest;
        if (r == null) return;
        JsonObject b = new JsonObject();
        b.addProperty("type", 5);
        if (privado) {
            JsonObject d = new JsonObject();
            d.addProperty("flags", 64);
            b.add("data", d);
        }
        r.agora("POST", "/interactions/" + id + "/" + token + "/callback", b);
    }

    private void editar(String token, String texto) {
        Rest r = rest;
        if (r == null || appId == null) return;
        r.agora("PATCH", "/webhooks/" + appId + "/" + token + "/messages/@original", mensagem(texto));
    }

    // ------------------------------------------------------------------ Minecraft -> Discord

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoFalar(AsyncChatEvent e) {
        Conf c = conf;
        if (rest == null || !c.enviar().containsKey("chat") || (e.isCancelled() && !c.incluirCancelado())) return;
        if (br.com.cpessencial.core.BloqueioChat.bloqueada(e)) return; // silenciado, chat travado, sem login...: nunca vai para o Discord
        Player p = e.getPlayer();
        GestaoModulo g = plugin.modulo(GestaoModulo.class);
        if (g != null && g.ativo() && g.silenciado(p.getUniqueId())) return; // silenciado: não vai para o Discord
        String msg = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (msg.isBlank()) return;
        String apelido = PlainTextComponentSerializer.plainText().serialize(p.displayName());
        Map<String, String> v = Map.of("jogador", p.getName(), "apelido", apelido, "uuid", p.getUniqueId().toString(), "mensagem", msg);
        String wid = webhookId, wtoken = webhookToken;
        if (c.webhook() && wid != null) {
            JsonObject o = mensagem(substituirVars(c.webhookFormato(), v, true));
            o.addProperty("username", nomeDeWebhook(substituirVars(c.webhookNome(), v, false)));
            o.addProperty("avatar_url", substituirVars(c.webhookAvatar(), Map.of("jogador", p.getName(), "uuid", p.getUniqueId().toString()), false));
            rest.pedir("POST", "/webhooks/" + wid + "/" + wtoken, o, true);
        } else {
            enviar("chat", v, null);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        online.set(visiveis());
        if (rest == null) return;
        agendarStatus();
        if (!Invisivel.esta(p)) {
            String tipo = p.hasPlayedBefore() ? "entrada" : "primeira-entrada";
            enviar(tipo, vars(p), null);
        }
        sincronizar(p);
    }

    /** HIGHEST (não MONITOR): o módulo Gestão tira a marca de invisível no MONITOR, e aqui ela ainda precisa estar. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void aoSair(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        online.set(Math.max(0, visiveis() - (Invisivel.esta(p) ? 0 : 1)));
        if (rest == null) return;
        agendarStatus();
        if (!Invisivel.esta(p)) enviar("saida", vars(p), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoMorrer(PlayerDeathEvent e) {
        if (rest == null || !conf.enviar().containsKey("morte") || e.deathMessage() == null || Invisivel.esta(e.getPlayer())) return;
        Map<String, String> v = new HashMap<>(vars(e.getPlayer()));
        v.put("mensagem", PlainTextComponentSerializer.plainText().serialize(e.deathMessage()));
        enviar("morte", v, null);
    }

    /** Mensagem de morte própria do plugin (módulo Eventos): ela tira a do Minecraft, então chega por aqui. */
    private void morteDoPlugin(Player vitima, Component msg) {
        if (rest == null || !conf.enviar().containsKey("morte") || Invisivel.esta(vitima)) return;
        Map<String, String> v = new HashMap<>(vars(vitima));
        // tira o ícone do começo (ex.: "☠ "): o modelo do Discord já tem o seu
        v.put("mensagem", ICONE_NO_COMECO.matcher(PlainTextComponentSerializer.plainText().serialize(msg).strip()).replaceFirst(""));
        enviar("morte", v, null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoConquistar(PlayerAdvancementDoneEvent e) {
        if (rest == null || !conf.enviar().containsKey("conquista") || e.message() == null) return;
        var d = e.getAdvancement().getDisplay();
        if (d == null || !d.doesAnnounceToChat() || Invisivel.esta(e.getPlayer())) return;
        Map<String, String> v = new HashMap<>(vars(e.getPlayer()));
        v.put("conquista", PlainTextComponentSerializer.plainText().serialize(d.title()));
        enviar("conquista", v, null);
    }

    /** Anúncios do plugin (Modulo.anunciar), em qualquer thread. */
    private void anuncio(Component texto, Boolean equipe) {
        if (rest == null) return;
        Map<String, String> v = Map.of("mensagem", PlainTextComponentSerializer.plainText().serialize(texto).strip());
        enviar(Boolean.TRUE.equals(equipe) ? "anuncios-da-equipe" : "anuncios", v, null);
    }

    /** Exigir vínculo para entrar: quem não vinculou vê o código na tela (antes de entrar no mundo). */
    @EventHandler(priority = EventPriority.HIGH)
    public void aoTentarEntrar(AsyncPlayerPreLoginEvent e) {
        Conf c = conf;
        if (!c.exigir() || !c.vinculo() || rest == null || e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        UUID id = e.getUniqueId();
        if (vinculos.discordDe(id) != null) return;
        if (Boolean.TRUE.equals(LuckPermsPonte.temPermissao(id, Permissoes.DISCORD_SEM_VINCULO)) || Bukkit.getOfflinePlayer(id).isOp()) return;
        String codigo = vinculos.codigoDe(id);
        if (codigo == null) codigo = vinculos.gerarCodigo(id, e.getName(), c.expiraMinutos() * 60_000L);
        e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_WHITELIST, Texto.componente(String.join("\n", linhas("exigir-vinculo")),
                "codigo", codigo, "minutos", c.expiraMinutos(), "comando", nomeComando("vincular"), "convite", c.convite()));
    }

    private Map<String, String> vars(Player p) {
        return Map.of("jogador", p.getName(), "apelido", PlainTextComponentSerializer.plainText().serialize(p.displayName()),
                "uuid", p.getUniqueId().toString(), "online", String.valueOf(online.get()), "max", String.valueOf(Bukkit.getMaxPlayers()));
    }

    /** Monta o texto de um tipo (formatos do discord.yml) e põe na fila do canal escolhido para ele. */
    private void enviar(String tipo, Map<String, String> vars, String canalForcado) {
        Conf c = conf;
        String canal = canalForcado != null ? canalForcado : c.enviar().get(tipo);
        if (canal == null) return;
        String texto = formatar(tipo, vars);
        if (!texto.isBlank()) enviarTexto(canal, texto, tipo.equals("chat"));
    }

    private String formatar(String tipo, Map<String, String> vars) {
        String chave = tipo.startsWith("anuncios") ? "anuncio" : tipo;
        return substituirVars(conf.formatos().getOrDefault(chave, ""), vars, true);
    }

    private void enviarTexto(String canal, String texto, boolean descartavel) {
        Rest r = rest;
        if (r == null || canal == null || texto.isBlank()) return;
        r.pedir("POST", "/channels/" + canal + "/messages", mensagem(texto), descartavel).exceptionally(e -> {
            avisarErro(e);
            return null;
        });
    }

    private volatile long ultimoAviso;

    /** Um aviso no console (no máximo a cada 5 minutos), com o que provavelmente falta. */
    private void avisarErro(Throwable e) {
        long agora = System.currentTimeMillis();
        if (agora - ultimoAviso < 300_000) return;
        ultimoAviso = agora;
        String c = causa(e);
        plugin.getLogger().warning("Discord: não consegui enviar ao Discord (" + c + ")."
                + (c.contains("403") || c.contains("50013") || c.contains("50001") ? " Confira se o bot pode ver e escrever no canal (permissões do canal)." : "")
                + (c.contains("404") || c.contains("10003") ? " Confira o ID do canal em discord.yml > canais." : ""));
    }

    private static String causa(Throwable e) {
        Throwable t = e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    /** Uma mensagem para o Discord que não marca ninguém (@everyone, @here, cargos e pessoas ficam só como texto). */
    private static JsonObject mensagem(String texto) {
        JsonObject o = new JsonObject();
        o.addProperty("content", cortar(texto, 2000));
        JsonObject m = new JsonObject();
        m.add("parse", new JsonArray());
        o.add("allowed_mentions", m);
        return o;
    }

    private static String cortar(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    /** Troca {variavel} pelos valores; com escapar, os valores não mexem na formatação do Discord. */
    private static String substituirVars(String formato, Map<String, String> vars, boolean escapar) {
        String s = formato == null ? "" : formato;
        for (var e : vars.entrySet()) s = s.replace("{" + e.getKey() + "}", escapar ? escaparMd(e.getValue()) : e.getValue());
        return s;
    }

    /** Escapa a formatação do Discord (negrito, links escondidos, citações...) num texto vindo do jogo. */
    static String escaparMd(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (char ch : s.toCharArray()) {
            if ("\\*_~`|>[]()#-".indexOf(ch) >= 0) sb.append('\\');
            sb.append(ch);
        }
        return sb.toString();
    }

    /** Nome aceito pelo Discord para o webhook (1 a 80 letras, sem "discord" nem "clyde"). */
    private static String nomeDeWebhook(String n) {
        String s = n.replaceAll("(?i)discord|clyde", "").replaceAll("[@#:`]", "").strip();
        if (s.isEmpty()) s = "Minecraft";
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    /** Texto do idioma para o Discord: troca {variavel} (sem MiniMessage). */
    private static String discord(String texto, String... kv) {
        String s = texto;
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return s;
    }

    private void prepararWebhook() {
        Rest r = rest;
        Conf c = conf;
        String canal = c.enviar().get("chat");
        if (r == null || !c.webhook() || canal == null) return;
        r.pedir("GET", "/channels/" + canal + "/webhooks", null, false).thenAccept(lista -> {
            if (lista != null && lista.isJsonArray()) for (JsonElement e : lista.getAsJsonArray()) {
                JsonObject w = e.getAsJsonObject();
                JsonObject dono = w.has("user") && w.get("user").isJsonObject() ? w.getAsJsonObject("user") : new JsonObject();
                if ("cpEssencial".equals(texto(w, "name")) && w.has("token") && texto(dono, "id").equals(botId)) {
                    webhookToken = texto(w, "token");
                    webhookId = texto(w, "id");
                    return;
                }
            }
            JsonObject novo = new JsonObject();
            novo.addProperty("name", "cpEssencial");
            r.pedir("POST", "/channels/" + canal + "/webhooks", novo, false).thenAccept(w -> {
                if (w != null && w.isJsonObject() && w.getAsJsonObject().has("token")) {
                    webhookToken = texto(w.getAsJsonObject(), "token");
                    webhookId = texto(w.getAsJsonObject(), "id");
                }
            });
        }).exceptionally(e -> {
            plugin.getLogger().warning("Discord: sem a permissão Manage Webhooks no canal do chat; o chat vai como mensagem do bot.");
            return null;
        });
    }

    // ------------------------------------------------------------------ status do bot

    private JsonObject presenca() {
        Conf c = conf;
        JsonObject p = new JsonObject();
        p.add("since", com.google.gson.JsonNull.INSTANCE);
        p.addProperty("status", "online");
        p.addProperty("afk", false);
        JsonArray atividades = new JsonArray();
        if (c.status()) {
            String texto = cortar(c.textoStatus().replace("{online}", String.valueOf(online.get())).replace("{max}", String.valueOf(Bukkit.getMaxPlayers())), 120);
            JsonObject a = new JsonObject();
            a.addProperty("type", c.tipoStatus());
            if (c.tipoStatus() == 4) {
                a.addProperty("name", "Custom Status");
                a.addProperty("state", texto);
            } else {
                a.addProperty("name", texto);
            }
            atividades.add(a);
        }
        p.add("activities", atividades);
        return p;
    }

    private void atualizarStatus() {
        Gateway g = gateway;
        if (g != null) g.presenca(presenca());
    }

    /** Troca o status no máximo a cada 20 s (o Discord limita as trocas), juntando várias entradas e saídas. */
    private void agendarStatus() {
        ScheduledExecutorService a = agenda;
        if (a == null || !conf.status() || !statusAgendado.compareAndSet(false, true)) return;
        a.schedule(() -> {
            statusAgendado.set(false);
            atualizarStatus();
        }, 20, TimeUnit.SECONDS);
    }

    private static int visiveis() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (!Invisivel.esta(p)) n++;
        return n;
    }

    // ------------------------------------------------------------------ vínculo de contas e cargos

    /**
     * Confere cargos e grupos de um jogador vinculado (no tick: lê as permissões; o resto vai para a fila do Discord).
     * Permissão -> cargo, o cargo de vinculado e o apelido saem para o Discord; cargo -> grupo volta para o tick.
     */
    private void sincronizar(Player p) {
        Conf c = conf;
        Rest r = rest;
        String discord = vinculos.discordDe(p.getUniqueId());
        if (r == null || !c.vinculo() || discord == null) return;
        Map<String, Boolean> querCargos = new HashMap<>();
        for (String[] m : c.cargosDoMinecraft()) querCargos.merge(m[1], p.hasPermission(m[0]), Boolean::logicalOr);
        if (!c.cargoVinculado().isEmpty()) querCargos.put(c.cargoVinculado(), true);
        if (querCargos.isEmpty() && c.cargosDoDiscord().isEmpty() && !c.apelidoNoDiscord()) return;
        UUID id = p.getUniqueId();
        String nome = p.getName();
        String base = "/guilds/" + c.servidorId() + "/members/" + discord;
        r.pedir("GET", base, null, false).thenAccept(m -> {
            if (m == null || !m.isJsonObject()) return;
            Set<String> tem = cargosDe(m.getAsJsonObject());
            for (var e : querCargos.entrySet()) {
                if (e.getValue() && !tem.contains(e.getKey())) r.pedir("PUT", base + "/roles/" + e.getKey(), null, false).exceptionally(this::erroCargo);
                else if (!e.getValue() && tem.contains(e.getKey())) r.pedir("DELETE", base + "/roles/" + e.getKey(), null, false).exceptionally(this::erroCargo);
            }
            if (c.apelidoNoDiscord() && !nome.equals(texto(m.getAsJsonObject(), "nick"))) {
                JsonObject n = new JsonObject();
                n.addProperty("nick", nome);
                r.pedir("PATCH", base, n, false).exceptionally(e -> null); // o dono do Discord não pode ter o apelido trocado
            }
            Set<String> grupos = new HashSet<>();
            for (var e : c.cargosDoDiscord().entrySet()) if (tem.contains(e.getKey())) grupos.add(e.getValue());
            if (!c.cargosDoDiscord().isEmpty()) br.com.cpessencial.core.Agenda.tarefa(plugin, () -> aplicarGrupos(id, nome, grupos));
        }).exceptionally(e -> null); // 404: a pessoa saiu do Discord
    }

    private JsonElement erroCargo(Throwable e) {
        long agora = System.currentTimeMillis();
        if (agora - ultimoAviso >= 300_000) {
            ultimoAviso = agora;
            plugin.getLogger().warning("Discord: não consegui dar/tirar um cargo (" + causa(e) + "). O bot precisa da permissão Manage Roles e "
                    + "o cargo dele precisa estar ACIMA dos cargos que ele dá (Configurações do servidor > Cargos).");
        }
        return null;
    }

    /** Dá os grupos dos cargos que a pessoa tem e tira os que o vínculo deu e ela não tem mais (no tick). */
    private void aplicarGrupos(UUID id, String nome, Set<String> querGrupos) {
        Conf c = conf;
        if (!nome.matches("[A-Za-z0-9_.-]{1,32}")) return; // nome estranho não entra num comando do console
        Set<String> mapeados = new HashSet<>(c.cargosDoDiscord().values());
        List<String> dados = new ArrayList<>(vinculos.gruposDados(id));
        boolean mudou = false;
        for (String g : querGrupos) {
            if (dados.contains(g)) continue;
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.darGrupo().replace("{jogador}", nome).replace("{grupo}", g));
            dados.add(g);
            mudou = true;
        }
        for (String g : new ArrayList<>(dados)) {
            if (querGrupos.contains(g) || !mapeados.contains(g)) continue;
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.tirarGrupo().replace("{jogador}", nome).replace("{grupo}", g));
            dados.remove(g);
            mudou = true;
        }
        if (mudou) {
            vinculos.gruposDados(id, dados);
            vinculos.gravar();
        }
    }

    /** Desfaz o vínculo (no tick): tira o cargo de vinculado e os grupos que o vínculo deu. */
    private void desfazerVinculo(UUID id, String nome) {
        String discord = vinculos.desvincular(id);
        Conf c = conf;
        Rest r = rest;
        if (discord != null && r != null && !c.cargoVinculado().isEmpty()) {
            r.pedir("DELETE", "/guilds/" + c.servidorId() + "/members/" + discord + "/roles/" + c.cargoVinculado(), null, false).exceptionally(e -> null);
        }
        aplicarGrupos(id, nome, Set.of());
        vinculos.gravar();
        Player p = Bukkit.getPlayer(id);
        if (p != null) msg(p, "desvinculado");
    }

    // ------------------------------------------------------------------ comandos no jogo

    @Override
    protected void registrarComandos() {
        comando("discord", Permissoes.DISCORD_VER, "", c -> {
            String link = conf.convite();
            if (link.isBlank() || !link.startsWith("http")) throw Falha.msg("sem-convite");
            c.msg("convite", "link", link);
        }, "discord").descricao("Mostra o link do Discord do servidor");
        comando("vincular", Permissoes.DISCORD_VINCULAR, "", this::vincular, "vincular", "link")
                .descricao("Mostra o código para vincular sua conta ao Discord");
        comando("desvincular", Permissoes.DISCORD_VINCULAR, "[jogador]", this::desvincular, "desvincular", "unlink")
                .descricao("Desfaz o vínculo da sua conta com o Discord")
                .parte(null, "", "Desfaz o vínculo da sua conta com o Discord")
                .parte(Permissoes.DISCORD_DESVINCULAR_OUTROS, "<jogador>", "Desfaz o vínculo de outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.DISCORD_DESVINCULAR_OUTROS) ? c.jogadores() : List.of());
    }

    private void vincular(Ctx c) {
        Player p = c.jogador();
        Conf cf = conf;
        if (rest == null || !cf.vinculo() || !cf.cmdVincular()) throw Falha.msg("desligado");
        if (vinculos.discordDe(p.getUniqueId()) != null) {
            String conta = vinculos.contaDe(p.getUniqueId());
            throw Falha.msg("ja-vinculado", "conta", conta.isEmpty() ? "?" : conta, "comando", primeiroNome("desvincular"));
        }
        String codigo = vinculos.gerarCodigo(p.getUniqueId(), p.getName(), cf.expiraMinutos() * 60_000L);
        c.msg("codigo", "codigo", codigo, "minutos", cf.expiraMinutos(), "comando", nomeComando("vincular"));
    }

    private void desvincular(Ctx c) {
        if (c.arg(0) != null) {
            c.permissao(Permissoes.DISCORD_DESVINCULAR_OUTROS);
            String nome = c.arg(0);
            Player online = Bukkit.getPlayerExact(nome);
            OfflinePlayer op = online != null ? online : Bukkit.getOfflinePlayerIfCached(nome);
            if (op == null || vinculos.discordDe(op.getUniqueId()) == null) throw Falha.msg("nao-vinculado-outro", "jogador", nome);
            desfazerVinculo(op.getUniqueId(), op.getName() == null ? nome : op.getName());
            c.msg("desvinculado-outro", "jogador", op.getName() == null ? nome : op.getName());
            return;
        }
        Player p = c.jogador();
        if (vinculos.discordDe(p.getUniqueId()) == null) throw Falha.msg("nao-vinculado");
        desfazerVinculo(p.getUniqueId(), p.getName());
    }

    /** O nome principal de um comando deste módulo no jogo (como está no discord.yml). */
    private String primeiroNome(String id) {
        for (var cmd : comandos()) if (cmd.id().equals(id)) return cmd.rotulo();
        return id;
    }

    // ------------------------------------------------------------------ utilidades

    private static String texto(JsonObject o, String k) {
        if (o == null) return "";
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
