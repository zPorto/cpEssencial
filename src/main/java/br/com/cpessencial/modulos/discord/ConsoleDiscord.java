package br.com.cpessencial.modulos.discord;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Copia o console do servidor para um canal do Discord.
 * <p>
 * Quem escreve no console só põe a linha numa fila (custo mínimo, em qualquer thread). A cada 2 segundos as linhas
 * juntadas saem num bloco de código de até 2000 letras ({@link #juntar}). IPs podem ser escondidos, e as linhas do
 * próprio módulo Discord não são copiadas (senão um erro de envio viraria outro envio, em ciclo).
 */
final class ConsoleDiscord extends AbstractAppender {

    private static final int MAX_LINHAS_NA_FILA = 1000;
    private static final Pattern IPV4 = Pattern.compile("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?\\b");
    private static final Pattern CODIGOS = Pattern.compile("\u001B\\[[;\\d]*[ -/]*[@-~]|§[0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);

    /** Quanto tempo depois do comando as linhas dele ainda contam (3 ticks). */
    private static final long FOLGA_MS = 150;
    private static final AtomicInteger CAPTURAS = new AtomicInteger();

    /** Uma linha do console como chegou: o texto é montado só na hora de enviar (fora da thread de quem escreveu). */
    private record Linha(long quando, Level nivel, String texto) {}

    private static final java.time.format.DateTimeFormatter HORA = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(java.time.ZoneId.systemDefault());

    private final Queue<Linha> linhas = new ConcurrentLinkedQueue<>();
    private final AtomicInteger tamanho = new AtomicInteger();
    private final boolean esconderIps;

    ConsoleDiscord(boolean esconderIps) {
        super("cpEssencial-Discord", null, null, false, Property.EMPTY_ARRAY);
        this.esconderIps = esconderIps;
    }

    @Override
    public void append(LogEvent e) {
        if (e.getLevel().isLessSpecificThan(Level.DEBUG)) return;
        String msg = e.getMessage() == null ? "" : e.getMessage().getFormattedMessage();
        if (msg == null || msg.isEmpty() || msg.startsWith("Discord:") || msg.contains("[cpEssencial] Discord:")) return;
        if (tamanho.get() >= MAX_LINHAS_NA_FILA) return; // o Discord está lento: não acumula memória
        linhas.add(new Linha(e.getTimeMillis(), e.getLevel(), msg));
        tamanho.incrementAndGet();
    }

    /** Junta as linhas da fila em blocos prontos para o Discord e entrega cada bloco. */
    void juntar(Consumer<String> enviar) {
        StringBuilder bloco = new StringBuilder();
        Linha bruta;
        while ((bruta = linhas.poll()) != null) {
            tamanho.decrementAndGet();
            String l = "[" + HORA.format(java.time.Instant.ofEpochMilli(bruta.quando()))
                    + (bruta.nivel() == Level.INFO ? "" : " " + bruta.nivel().name()) + "] " + bruta.texto();
            l = CODIGOS.matcher(l).replaceAll("").replace("```", "`​``");
            if (esconderIps) l = IPV4.matcher(l).replaceAll("x.x.x.x");
            if (l.length() > 1900) l = l.substring(0, 1900) + "…";
            if (bloco.length() + l.length() + 1 > 1900) {
                enviar.accept("```\n" + bloco + "```");
                bloco.setLength(0);
            }
            bloco.append(l).append('\n');
        }
        if (bloco.length() > 0) enviar.accept("```\n" + bloco + "```");
    }

    /**
     * Roda a ação e entrega o que ela escreveu no console (até 50 linhas, sem cores). Só guarda as linhas escritas
     * pela própria thread, então o que outros plugins escrevem em outras threads não se mistura. Alguns comandos
     * (como o /say) só escrevem um instante depois, e o Paper grava o console de forma assíncrona: por isso a janela
     * vai até {@link #FOLGA_MS} depois da ação, e o coletor fica ligado mais um pouco (fora da thread principal)
     * para as últimas linhas chegarem. Só então {@code pronto} é chamado (também fora da thread principal).
     */
    static void capturar(Runnable acao, Consumer<List<String>> pronto) {
        List<String> saida = new ArrayList<>();
        String thread = Thread.currentThread().getName();
        long inicio = System.currentTimeMillis();
        AtomicLong fim = new AtomicLong(Long.MAX_VALUE);
        AbstractAppender coletor = new AbstractAppender("cpEssencial-Discord-Comando-" + CAPTURAS.incrementAndGet(),
                null, null, false, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent e) {
                long t = e.getTimeMillis();
                if (t < inicio || t > fim.get() || !thread.equals(e.getThreadName()) || e.getMessage() == null) return;
                String msg = e.getMessage().getFormattedMessage();
                if (msg == null || msg.isEmpty() || msg.startsWith("Discord:") || msg.contains("[cpEssencial] Discord:")) return;
                synchronized (saida) {
                    // o console das versões novas põe "System chat: " antes da resposta dos comandos
                    if (saida.size() < 50) saida.add(CODIGOS.matcher(msg).replaceAll("").replaceFirst("^System chat: ", ""));
                }
            }
        };
        Logger raiz = (Logger) LogManager.getRootLogger();
        coletor.start();
        raiz.addAppender(coletor);
        try {
            acao.run();
        } finally {
            fim.set(System.currentTimeMillis() + FOLGA_MS);
            CompletableFuture.runAsync(() -> {
                raiz.removeAppender(coletor);
                coletor.stop();
                List<String> copia;
                synchronized (saida) {
                    copia = new ArrayList<>(saida);
                }
                pronto.accept(copia);
            }, CompletableFuture.delayedExecutor(400, TimeUnit.MILLISECONDS));
        }
    }

    /** Passa a receber as linhas do console. */
    void ligar() {
        start();
        ((Logger) LogManager.getRootLogger()).addAppender(this);
    }

    void desligar() {
        ((Logger) LogManager.getRootLogger()).removeAppender(this);
        stop();
        linhas.clear();
        tamanho.set(0);
    }
}
