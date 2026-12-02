package br.com.cpessencial.core;

import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

/**
 * Jogador invisível (vanish): o /vanish do módulo Gestão e os plugins de vanish marcam o jogador com o metadado
 * "vanished". Todo o plugin usa isto para não denunciar quem está escondido (apelido, entrada/saída, popup...).
 */
public final class Invisivel {

    private Invisivel() {}

    public static final String METADADO = "vanished";

    public static boolean esta(Player p) {
        if (p == null) return false;
        for (MetadataValue v : p.getMetadata(METADADO)) if (v.asBoolean()) return true;
        return false;
    }
}
