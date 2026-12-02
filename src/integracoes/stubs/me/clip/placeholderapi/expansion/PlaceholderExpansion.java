package me.clip.placeholderapi.expansion;

import org.bukkit.OfflinePlayer;

/**
 * Casca da classe do PlaceholderAPI, só para COMPILAR a integração (src/integracoes/java). Não entra no .jar:
 * no servidor vale a classe de verdade do PlaceholderAPI (quando ele está instalado).
 */
public abstract class PlaceholderExpansion {

    public abstract String getIdentifier();

    public abstract String getAuthor();

    public abstract String getVersion();

    public boolean persist() {
        return false;
    }

    public String onRequest(OfflinePlayer player, String params) {
        return null;
    }

    public final boolean register() {
        return false;
    }

    public final boolean unregister() {
        return false;
    }
}
