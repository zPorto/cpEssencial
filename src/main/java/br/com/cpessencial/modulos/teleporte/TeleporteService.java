package br.com.cpessencial.modulos.teleporte;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Serviço de teleporte usado por todos os módulos (teleporte, TPA, warps...).
 * Cuida do tempo de espera ("não se mova por 3 segundos") e do local para o /voltar.
 * As opções e mensagens ficam em modulos/teleporte.yml.
 */
public final class TeleporteService implements Listener {

    public record Volta(Location local, boolean morte) {}

    private record Espera(br.com.cpessencial.core.Agenda.Tarefa tarefa, Location inicio) {}

    private final CpEssencial plugin;
    private final Modulo mod;
    private final Map<UUID, Espera> esperas = new HashMap<>();
    private final Map<UUID, Volta> voltas = new HashMap<>();

    public TeleporteService(CpEssencial plugin, Modulo modTeleporte) {
        this.plugin = plugin;
        this.mod = modTeleporte;
    }

    /**
     * Teleporta o jogador. Se usarEspera for true, aplica o tempo de espera configurado.
     * O destino é calculado na hora do teleporte (útil para TPA, já que o alvo pode se mover).
     */
    public void teleportar(Player p, Supplier<Location> destino, boolean usarEspera, Runnable aoChegar) {
        cancelarEspera(p.getUniqueId());
        int segundos = usarEspera && !p.hasPermission(Permissoes.BYPASS_ESPERA)
                ? mod.conf().getInt("espera.segundos", 3) : 0;
        if (segundos <= 0) {
            executar(p, destino.get(), aoChegar);
            return;
        }
        mod.msg(p, "aguarde-teleporte", "segundos", segundos);
        br.com.cpessencial.core.Agenda.Tarefa tarefa = br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
            esperas.remove(p.getUniqueId());
            if (p.isOnline()) executar(p, destino.get(), aoChegar);
        }, segundos * 20L);
        esperas.put(p.getUniqueId(), new Espera(tarefa, p.getLocation()));
    }

    public void teleportar(Player p, Location destino, boolean usarEspera, Runnable aoChegar) {
        Location copia = destino.clone();
        teleportar(p, () -> copia, usarEspera, aoChegar);
    }

    private void executar(Player p, Location destino, Runnable aoChegar) {
        if (destino == null || destino.getWorld() == null) return;
        br.com.cpessencial.core.Agenda.teleportarAssincrono(plugin, p, destino, PlayerTeleportEvent.TeleportCause.PLUGIN).thenAccept(ok -> {
            if (!ok) return;
            String som = mod.conf().getString("som", "");
            if (som != null && !som.isBlank()) p.playSound(p.getLocation(), som, 1f, 1f);
            if (aoChegar != null) aoChegar.run();
        });
    }

    public boolean cancelarEspera(UUID id) {
        Espera e = esperas.remove(id);
        if (e == null) return false;
        e.tarefa().cancel();
        return true;
    }

    public Volta volta(UUID id) {
        return voltas.get(id);
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoTeleportar(PlayerTeleportEvent e) {
        switch (e.getCause()) {
            case COMMAND, PLUGIN, UNKNOWN -> voltas.put(e.getPlayer().getUniqueId(), new Volta(e.getFrom().clone(), false));
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoMorrer(PlayerDeathEvent e) {
        voltas.put(e.getPlayer().getUniqueId(), new Volta(e.getPlayer().getLocation().clone(), true));
    }

    @EventHandler(ignoreCancelled = true)
    public void aoMover(PlayerMoveEvent e) {
        if (esperas.isEmpty() || !e.hasChangedBlock()) return; // quase sempre: ninguém esperando teleporte
        Espera esp = esperas.get(e.getPlayer().getUniqueId());
        if (esp == null || !mod.conf().getBoolean("espera.cancelar-ao-mover", true)) return;
        Location a = esp.inicio(), b = e.getTo();
        if (a.getWorld() != b.getWorld() || a.getBlockX() != b.getBlockX() || a.getBlockY() != b.getBlockY() || a.getBlockZ() != b.getBlockZ()) {
            cancelarEspera(e.getPlayer().getUniqueId());
            mod.msg(e.getPlayer(), "teleporte-cancelado-movimento");
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void aoTomarDano(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!esperas.containsKey(p.getUniqueId()) || !mod.conf().getBoolean("espera.cancelar-ao-tomar-dano", true)) return;
        cancelarEspera(p.getUniqueId());
        mod.msg(p, "teleporte-cancelado-dano");
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        cancelarEspera(e.getPlayer().getUniqueId());
        voltas.remove(e.getPlayer().getUniqueId()); // o /voltar é da sessão: não acumula quem já saiu
    }
}
