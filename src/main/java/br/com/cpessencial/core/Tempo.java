package br.com.cpessencial.core;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conversões de tempo: "1d2h30m" -> Duration e segundos -> "1d 2h 30m". */
public final class Tempo {

    private static final Pattern PARTE = Pattern.compile("(\\d+)\\s*(sem|mes|s|m|h|d|w)", Pattern.CASE_INSENSITIVE);

    private Tempo() {}

    /**
     * Aceita: 30s, 10m, 2h, 7d, 2sem (ou 2w), 1mes e combinações como 1d12h.
     * Retorna null se o texto não for um tempo válido.
     */
    public static Duration ler(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.toLowerCase().trim();
        Matcher m = PARTE.matcher(t);
        long segundos = 0;
        int fim = 0;
        while (m.find()) {
            if (m.start() != fim) return null;
            fim = m.end();
            long n = Long.parseLong(m.group(1));
            segundos += switch (m.group(2).toLowerCase()) {
                case "s" -> n;
                case "m" -> n * 60;
                case "h" -> n * 3600;
                case "d" -> n * 86400;
                case "w", "sem" -> n * 604800;
                case "mes" -> n * 2592000;
                default -> 0;
            };
        }
        if (fim != t.length() || segundos <= 0) return null;
        return Duration.ofSeconds(segundos);
    }

    /** 93784 -> "1d 2h 3m 4s" (omite unidades zeradas). */
    public static String formatar(long segundosTotais) {
        if (segundosTotais <= 0) return "0s";
        long d = segundosTotais / 86400;
        long h = (segundosTotais % 86400) / 3600;
        long m = (segundosTotais % 3600) / 60;
        long s = segundosTotais % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 && d == 0) sb.append(s).append("s");
        return sb.toString().trim();
    }
}
