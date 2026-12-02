package br.com.cpessencial.modulos.cluster;

import java.util.List;
import java.util.Locale;

/** Como o Cluster ativa: em-pe (agachado quebra um bloco só), agachado (só agachado) ou sempre. */
final class Ativacao {

    private Ativacao() {}

    static final List<String> MODOS = List.of("em-pe", "agachado", "sempre");

    /** Lê o modo (aceita "em pé", "em_pe", "shift"...); desconhecido = padrao. */
    static String normalizar(String valor, String padrao) {
        if (valor == null) return padrao;
        String v = valor.trim().toLowerCase(Locale.ROOT).replace('_', '-').replace(' ', '-').replace("é", "e");
        return switch (v) {
            case "em-pe", "empe", "de-pe", "pe", "normal" -> "em-pe";
            case "agachado", "shift", "agachar" -> "agachado";
            case "sempre" -> "sempre";
            default -> padrao;
        };
    }

    static boolean ativa(String modo, boolean agachado) {
        return switch (modo) {
            case "agachado" -> agachado;
            case "sempre" -> true;
            default -> !agachado;
        };
    }

    /** O próximo modo (para o botão do menu). */
    static String proximo(String modo) {
        int i = MODOS.indexOf(modo);
        return MODOS.get((i + 1) % MODOS.size());
    }
}
