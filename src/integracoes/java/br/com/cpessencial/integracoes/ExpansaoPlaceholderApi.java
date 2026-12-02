package br.com.cpessencial.integracoes;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.Locale;
import java.util.function.BiFunction;

/**
 * Placeholders do cpEssencial no PlaceholderAPI (%cpessencial_...%), para plugins de TAB, chat, scoreboard e
 * outros mostrarem o apelido do /nick e mais. Fica em src/integracoes/java: é compilada contra uma casca da API
 * do PlaceholderAPI e só é carregada (por reflexão) quando ele está instalado.
 */
public final class ExpansaoPlaceholderApi extends PlaceholderExpansion {

    private final String versao;
    /** (jogador, nome do placeholder sem o "cpessencial_") -> valor, ou null se não existir. */
    private final BiFunction<OfflinePlayer, String, String> valores;

    public ExpansaoPlaceholderApi(String versao, BiFunction<OfflinePlayer, String, String> valores) {
        this.versao = versao;
        this.valores = valores;
    }

    @Override
    public String getIdentifier() {
        return "cpessencial";
    }

    @Override
    public String getAuthor() {
        return "zPorto";
    }

    @Override
    public String getVersion() {
        return versao;
    }

    /** Continua registrada depois de um /papi reload. */
    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer jogador, String params) {
        if (params == null) return null;
        return valores.apply(jogador, params.toLowerCase(Locale.ROOT));
    }

    /** Registra no PlaceholderAPI (a classe de verdade dele faz o trabalho). */
    public boolean registrar() {
        return register();
    }

    public boolean desregistrar() {
        return unregister();
    }
}
