package br.com.cpessencial.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Controle simples de tempo de recarga (cooldown) por jogador e por chave. */
public final class Cooldowns {

    private final Map<String, Map<UUID, Long>> mapa = new HashMap<>();

    /** Segundos restantes (0 = liberado). */
    public long restante(String chave, UUID id) {
        Long fim = mapa.getOrDefault(chave, Map.of()).get(id);
        if (fim == null) return 0;
        long r = (fim - System.currentTimeMillis() + 999) / 1000;
        return Math.max(0, r);
    }

    public void marcar(String chave, UUID id, long segundos) {
        if (segundos <= 0) return;
        mapa.computeIfAbsent(chave, k -> new HashMap<>()).put(id, System.currentTimeMillis() + segundos * 1000);
    }

    public void limpar(UUID id) {
        mapa.values().forEach(m -> m.remove(id));
    }
}
