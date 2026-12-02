package br.com.cpessencial.modulos.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A conexão em tempo real com o Discord (o "gateway"): recebe mensagens, comandos e mudanças do servidor do Discord.
 * <p>
 * Usa o WebSocket do próprio Java (sem bibliotecas extras) e roda inteira fora do tick do servidor. Cuida sozinha
 * do batimento (heartbeat), de retomar a sessão quando a conexão cai e de reconectar com espera crescente
 * (1 s, 2 s, 4 s... até 60 s). Erros que não se resolvem tentando de novo (token errado, permissões do bot)
 * param a conexão e avisam no console com o que fazer.
 */
final class Gateway implements WebSocket.Listener {

    static final String URL_PADRAO = "wss://gateway.discord.gg";

    /** Intents: servidores, mensagens dos servidores e o conteúdo das mensagens (este precisa ser ligado no portal). */
    static final int INTENT_GUILDS = 1, INTENT_MENSAGENS = 1 << 9, INTENT_CONTEUDO = 1 << 15;

    interface Ouvinte {
        /** Um evento do Discord (MESSAGE_CREATE, INTERACTION_CREATE...), na thread do gateway. */
        void evento(String tipo, JsonObject d);

        /** Conexão pronta (READY ou sessão retomada). */
        void pronto(boolean retomada);

        /** Problema que precisa de ação do dono do servidor (a conexão para ou continua sem algum recurso). */
        void problema(String motivo, boolean parou);
    }

    private final HttpClient http;
    private final String urlPadrao;
    private final String token;
    private final Ouvinte ouvinte;
    private final ScheduledExecutorService agenda;
    private final Logger log;
    private volatile int intents;
    private volatile JsonObject presenca;

    private volatile WebSocket ws;
    private CompletableFuture<?> envio = CompletableFuture.completedFuture(null);
    private final StringBuilder recebendo = new StringBuilder();
    private volatile Integer seq;
    private volatile String sessao, urlRetomar;
    private volatile ScheduledFuture<?> batida;
    private volatile boolean ack = true, ligado = true;
    private int tentativas;
    private final AtomicBoolean reconectando = new AtomicBoolean();
    /** Conexões que fechamos de propósito: o aviso de fechamento delas chega depois e não pode reconectar de novo. */
    private final java.util.Set<WebSocket> descartadas = java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    Gateway(HttpClient http, String urlPadrao, String token, int intents, Ouvinte ouvinte, ScheduledExecutorService agenda, Logger log) {
        this.http = http;
        this.urlPadrao = urlPadrao;
        this.token = token;
        this.intents = intents;
        this.ouvinte = ouvinte;
        this.agenda = agenda;
        this.log = log;
    }

    /** O status do bot enviado ao conectar (e trocado depois com {@link #presenca}). */
    void presencaInicial(JsonObject p) {
        presenca = p;
    }

    void conectar() {
        reconectando.set(false);
        if (!ligado) return;
        String base = sessao != null && urlRetomar != null ? urlRetomar : urlPadrao;
        String url = base + (base.contains("?") ? "&" : "?") + "v=10&encoding=json";
        http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(20)).buildAsync(URI.create(url), this)
                .whenComplete((w, e) -> {
                    if (e != null) {
                        log.fine("Discord: não conectou (" + e.getMessage() + ")");
                        reconectar();
                    }
                });
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        ws = webSocket;
        webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        recebendo.append(data);
        if (last) {
            String s = recebendo.toString();
            recebendo.setLength(0);
            try {
                processar(JsonParser.parseString(s).getAsJsonObject());
            } catch (RuntimeException e) {
                log.log(Level.WARNING, "Discord: falha ao tratar um evento", e);
            }
        }
        webSocket.request(1);
        return null;
    }

    private void processar(JsonObject m) {
        int op = m.get("op").getAsInt();
        JsonElement s = m.get("s");
        if (s != null && !s.isJsonNull()) seq = s.getAsInt();
        JsonElement d = m.get("d");
        switch (op) {
            case 10 -> { // Hello: começa o batimento e se identifica (ou retoma)
                iniciarBatidas(d.getAsJsonObject().get("heartbeat_interval").getAsLong());
                if (sessao != null && seq != null) retomar();
                else identificar();
            }
            case 11 -> ack = true;
            case 1 -> enviarBatida();
            case 7 -> fecharParaReconectar(); // o Discord pediu: reconecta e retoma
            case 9 -> { // sessão inválida: d = true pode retomar; false = identificar de novo
                if (d == null || !d.isJsonPrimitive() || !d.getAsBoolean()) {
                    sessao = null;
                    seq = null;
                }
                agenda.schedule(this::fecharParaReconectar, 1 + (long) (Math.random() * 4), TimeUnit.SECONDS);
            }
            case 0 -> {
                String t = m.get("t").getAsString();
                JsonObject dados = d != null && d.isJsonObject() ? d.getAsJsonObject() : new JsonObject();
                if (t.equals("READY")) {
                    sessao = dados.get("session_id").getAsString();
                    if (dados.has("resume_gateway_url")) urlRetomar = dados.get("resume_gateway_url").getAsString();
                    tentativas = 0;
                    ouvinte.evento(t, dados);
                    ouvinte.pronto(false);
                } else if (t.equals("RESUMED")) {
                    tentativas = 0;
                    ouvinte.pronto(true);
                } else {
                    ouvinte.evento(t, dados);
                }
            }
            default -> { }
        }
    }

    private void identificar() {
        JsonObject p = new JsonObject();
        p.addProperty("os", System.getProperty("os.name", "linux"));
        p.addProperty("browser", "cpEssencial");
        p.addProperty("device", "cpEssencial");
        JsonObject d = new JsonObject();
        d.addProperty("token", token);
        d.addProperty("intents", intents);
        d.add("properties", p);
        if (presenca != null) d.add("presence", presenca);
        enviar(2, d);
    }

    private void retomar() {
        JsonObject d = new JsonObject();
        d.addProperty("token", token);
        d.addProperty("session_id", sessao);
        d.addProperty("seq", seq);
        enviar(6, d);
    }

    private void iniciarBatidas(long intervalo) {
        pararBatidas();
        ack = true;
        batida = agenda.scheduleAtFixedRate(() -> {
            if (!ack) { // o Discord não respondeu a última batida: conexão "zumbi", reconecta
                fecharParaReconectar();
                return;
            }
            ack = false;
            enviarBatida();
        }, (long) (intervalo * Math.random()), intervalo, TimeUnit.MILLISECONDS);
    }

    private void pararBatidas() {
        ScheduledFuture<?> b = batida;
        if (b != null) b.cancel(false);
        batida = null;
    }

    private void enviarBatida() {
        JsonObject m = new JsonObject();
        m.addProperty("op", 1);
        Integer s = seq;
        if (s == null) m.add("d", com.google.gson.JsonNull.INSTANCE);
        else m.addProperty("d", s);
        enviarTexto(m.toString());
    }

    /** Troca o status do bot (jogando, assistindo...). */
    void presenca(JsonObject p) {
        presenca = p;
        if (ws != null) enviar(3, p);
    }

    private void enviar(int op, JsonObject d) {
        JsonObject m = new JsonObject();
        m.addProperty("op", op);
        m.add("d", d);
        enviarTexto(m.toString());
    }

    /** Um envio de cada vez (o WebSocket do Java não aceita dois ao mesmo tempo). */
    private synchronized void enviarTexto(String json) {
        WebSocket w = ws;
        if (w == null) return;
        envio = envio.handle((x, e) -> null).thenCompose(x -> w.sendText(json, true));
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int codigo, String motivo) {
        if (descartadas.remove(webSocket)) return null; // já tratada (fechada por nós)
        pararBatidas();
        if (ws == webSocket) ws = null;
        recebendo.setLength(0);
        if (!ligado) return null;
        switch (codigo) {
            case 4004 -> parar("o token do bot está errado. Copie de novo em discord.com/developers/applications > seu aplicativo > Bot > Reset Token e coloque em discord.yml > token.");
            case 4010, 4011, 4012 -> parar("o Discord recusou a conexão (código " + codigo + ").");
            case 4013 -> parar("intents inválidas (código 4013).");
            case 4014 -> {
                // o "Message Content Intent" não está ligado no portal: continua sem ler o chat do Discord
                if ((intents & INTENT_CONTEUDO) != 0) {
                    intents &= ~INTENT_CONTEUDO;
                    sessao = null;
                    seq = null;
                    ouvinte.problema("ligue o \"MESSAGE CONTENT INTENT\" em discord.com/developers/applications > seu aplicativo > Bot. Sem ele, "
                            + "o chat do Discord não chega ao jogo (o resto funciona).", false);
                    reconectar();
                } else {
                    parar("o Discord recusou as intents do bot (código 4014).");
                }
            }
            default -> {
                if (codigo == 4007 || codigo == 4009) { // sequência inválida ou sessão expirada: identifica de novo
                    sessao = null;
                    seq = null;
                }
                reconectar();
            }
        }
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable erro) {
        if (descartadas.remove(webSocket)) return; // já tratada (fechada por nós)
        pararBatidas();
        if (ws == webSocket) ws = null;
        recebendo.setLength(0);
        if (ligado) reconectar();
    }

    private void parar(String motivo) {
        ligado = false;
        pararBatidas();
        ouvinte.problema(motivo, true);
    }

    private void fecharParaReconectar() {
        WebSocket w = ws;
        pararBatidas();
        if (w != null) {
            ws = null;
            descartadas.add(w);
            w.abort();
        }
        reconectar();
    }

    private void reconectar() {
        if (!ligado || !reconectando.compareAndSet(false, true)) return;
        long espera = Math.min(60, 1L << Math.min(tentativas, 6));
        tentativas++;
        agenda.schedule(this::conectar, espera, TimeUnit.SECONDS);
    }

    /** Fecha a conexão de vez (ao desligar o módulo). */
    void fechar() {
        ligado = false;
        pararBatidas();
        WebSocket w = ws;
        ws = null;
        if (w != null) {
            descartadas.add(w);
            try {
                w.sendClose(WebSocket.NORMAL_CLOSURE, "desligando").orTimeout(2, TimeUnit.SECONDS).exceptionally(e -> null);
            } catch (RuntimeException e) {
                w.abort();
            }
        }
    }

    /** Uma lista JSON de um elemento (atalho para montar a presença). */
    static JsonArray lista(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }
}
