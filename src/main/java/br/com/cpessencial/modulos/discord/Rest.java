package br.com.cpessencial.modulos.discord;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A API REST do Discord (mensagens, webhooks, cargos, comandos): tudo fora do tick do servidor.
 * <p>
 * Os pedidos comuns vão para uma fila e saem um de cada vez, respeitando os limites do Discord (resposta 429 e os
 * cabeçalhos X-RateLimit). Mensagens de chat são "descartáveis": se o Discord estiver lento e a fila passar de
 * {@link #LIMITE_DESCARTAVEIS}, as novas são deixadas de lado em vez de acumular memória. Respostas aos comandos do
 * Discord não entram na fila: precisam sair em menos de 3 segundos ({@link #agora}).
 * <p>
 * O token nunca aparece em mensagens de erro nem no console.
 */
final class Rest {

    static final String API_PADRAO = "https://discord.com/api/v10";
    private static final int LIMITE_DESCARTAVEIS = 200;
    private static final Duration TEMPO_LIMITE = Duration.ofSeconds(15);

    private final String api;
    private final String token;
    private final HttpClient http;
    private final BlockingQueue<Pedido> fila = new LinkedBlockingQueue<>();
    private final Thread trabalhador;
    private volatile boolean ligado = true;

    private record Pedido(String metodo, String caminho, JsonElement corpo, boolean descartavel, CompletableFuture<JsonElement> resultado) {}

    /** Erro devolvido pelo Discord (status HTTP e a mensagem dele, nunca o token). */
    static final class ErroDiscord extends IOException {
        final int status;

        ErroDiscord(int status, String corpo) {
            super("Discord respondeu " + status + (corpo == null || corpo.isBlank() ? "" : ": " + (corpo.length() > 300 ? corpo.substring(0, 300) : corpo)));
            this.status = status;
        }
    }

    Rest(String api, String token, HttpClient http) {
        this.api = api;
        this.token = token;
        this.http = http;
        trabalhador = new Thread(this::trabalhar, "cpEssencial-discord-rest");
        trabalhador.setDaemon(true);
        trabalhador.start();
    }

    /** Põe um pedido na fila. descartavel = pode ser deixado de lado se a fila estiver cheia (ex.: chat). */
    CompletableFuture<JsonElement> pedir(String metodo, String caminho, JsonElement corpo, boolean descartavel) {
        CompletableFuture<JsonElement> f = new CompletableFuture<>();
        if (!ligado) {
            f.completeExceptionally(new IOException("Discord desligado"));
            return f;
        }
        if (descartavel && fila.size() >= LIMITE_DESCARTAVEIS) {
            f.complete(null); // o Discord está lento: não acumula chat na memória
            return f;
        }
        fila.add(new Pedido(metodo, caminho, corpo, descartavel, f));
        return f;
    }

    /** Fora da fila, na hora (respostas aos comandos do Discord). Uma nova tentativa se o Discord pedir para esperar. */
    CompletableFuture<JsonElement> agora(String metodo, String caminho, JsonElement corpo) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return executar(metodo, caminho, corpo, 2);
            } catch (IOException e) {
                throw new java.util.concurrent.CompletionException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new java.util.concurrent.CompletionException(e);
            }
        }, http.executor().orElse(Runnable::run));
    }

    /** Na hora, esperando a resposta (ao desligar o servidor), com tempo limite. */
    void agoraEsperando(String metodo, String caminho, JsonElement corpo, long ms) {
        try {
            agora(metodo, caminho, corpo).get(ms, TimeUnit.MILLISECONDS);
        } catch (Exception ignorado) {
            // desligando: se não deu a tempo, segue
        }
    }

    private void trabalhar() {
        while (ligado) {
            Pedido p;
            try {
                p = fila.poll(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                return;
            }
            if (p == null) continue;
            try {
                p.resultado().complete(executar(p.metodo(), p.caminho(), p.corpo(), 5));
            } catch (InterruptedException e) {
                p.resultado().completeExceptionally(e);
                return;
            } catch (Exception e) {
                p.resultado().completeExceptionally(e);
            }
        }
    }

    private JsonElement executar(String metodo, String caminho, JsonElement corpo, int tentativas) throws IOException, InterruptedException {
        IOException ultimo = null;
        for (int t = 0; t < tentativas; t++) {
            HttpResponse<String> r;
            try {
                r = http.send(requisicao(metodo, caminho, corpo), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                ultimo = e;
                Thread.sleep(Math.min(8000, 1000L << t));
                continue;
            }
            int s = r.statusCode();
            if (s == 429) { // limite: espera o que o Discord pedir
                Thread.sleep(esperaPedida(r));
                continue;
            }
            if (s >= 500) {
                ultimo = new ErroDiscord(s, r.body());
                Thread.sleep(Math.min(8000, 1000L << t));
                continue;
            }
            // limite do caminho esgotado: o próximo pedido espera o tempo que falta
            if ("0".equals(r.headers().firstValue("X-RateLimit-Remaining").orElse(null))) {
                double reset = r.headers().firstValue("X-RateLimit-Reset-After").map(Rest::numero).orElse(0.0);
                if (reset > 0) Thread.sleep((long) Math.min(60_000, reset * 1000) + 20);
            }
            if (s >= 400) throw new ErroDiscord(s, r.body());
            String b = r.body();
            return b == null || b.isBlank() ? JsonNull.INSTANCE : JsonParser.parseString(b);
        }
        throw ultimo != null ? ultimo : new IOException("Discord não respondeu");
    }

    private static long esperaPedida(HttpResponse<String> r) {
        double seg = r.headers().firstValue("Retry-After").map(Rest::numero).orElse(0.0);
        if (seg <= 0) {
            try {
                var j = JsonParser.parseString(r.body()).getAsJsonObject();
                if (j.has("retry_after")) seg = j.get("retry_after").getAsDouble();
            } catch (RuntimeException ignorado) {
                seg = 1;
            }
        }
        return (long) Math.min(60_000, Math.max(250, seg * 1000)) + 50;
    }

    private static double numero(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private HttpRequest requisicao(String metodo, String caminho, JsonElement corpo) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(caminho.startsWith("http") ? caminho : api + caminho))
                .timeout(TEMPO_LIMITE)
                .header("User-Agent", "DiscordBot (https://github.com/zPorto/cpEssencial, 1.0)");
        if (!caminho.startsWith("/webhooks/") && !caminho.startsWith("/interactions/")) b.header("Authorization", "Bot " + token);
        if (corpo != null) {
            b.header("Content-Type", "application/json");
            b.method(metodo, HttpRequest.BodyPublishers.ofString(corpo.toString()));
        } else {
            b.method(metodo, HttpRequest.BodyPublishers.noBody());
        }
        return b.build();
    }

    /** Para de enviar (os pedidos que sobraram na fila são descartados). */
    void desligar() {
        ligado = false;
        trabalhador.interrupt();
        Pedido p;
        while ((p = fila.poll()) != null) p.resultado().complete(null);
    }
}
