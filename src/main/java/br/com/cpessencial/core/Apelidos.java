package br.com.cpessencial.core;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Function;

/**
 * Ponte entre o módulo Nick e os outros comandos: com o Nick ligado, os comandos que pedem
 * um jogador também o encontram pelo apelido (/tp Pedrinho) e, se o dono quiser, o Tab sugere os apelidos.
 */
public final class Apelidos {

    private Apelidos() {}

    /** Apelido (sem cores, maiúsculas tanto faz) -> jogador online; null = Nick desligado ou opção desligada. */
    private static volatile Function<String, Player> buscador;
    /** Apelidos (sem cores) de quem está online, para as sugestões do Tab; null = não sugerir. */
    private static volatile java.util.function.Supplier<List<String>> sugestoes;

    public static void definir(Function<String, Player> b, java.util.function.Supplier<List<String>> s) {
        buscador = b;
        sugestoes = s;
    }

    /** O jogador online com esse apelido, ou null. */
    public static Player jogador(String apelido) {
        Function<String, Player> b = buscador;
        return b == null || apelido == null ? null : b.apply(apelido);
    }

    /** Apelidos para sugerir no Tab (vazio se a opção estiver desligada). */
    public static List<String> sugestoes() {
        var s = sugestoes;
        return s == null ? List.of() : s.get();
    }
}
