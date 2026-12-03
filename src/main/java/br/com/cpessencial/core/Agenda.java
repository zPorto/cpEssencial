package br.com.cpessencial.core;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Agendamento de tarefas que funciona no Paper, no Purpur e no Folia.
 * <p>
 * Usa os agendadores "por região" do Paper (existem desde o 1.20). No Paper e no Purpur eles rodam na thread do
 * servidor, como o agendador antigo do Bukkit; no Folia, cada região do mundo tem a sua thread, e:
 * <ul>
 *   <li>{@link #tarefa}, {@link #depois}, {@link #repetir}: a "região global" (dados do plugin, mundo, horário...);</li>
 *   <li>{@link #noJogador}: a thread de quem é dono daquela entidade (inventário, vida, teletransporte...);</li>
 *   <li>{@link #assincrono}: fora do tick (arquivos, rede).</li>
 * </ul>
 * Tempos em ticks (20 = 1 segundo), como no Bukkit. O Folia não aceita atraso 0: vira 1.
 */
public final class Agenda {

    private Agenda() {}

    /** Rodando no Folia (cada região do mundo numa thread)? */
    public static final boolean FOLIA = existe("io.papermc.paper.threadedregions.RegionizedServer");

    private static boolean existe(String classe) {
        try {
            Class.forName(classe);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** Uma tarefa agendada (para cancelar). */
    public interface Tarefa {
        void cancel();

        boolean isCancelled();
    }

    private record Agendada(ScheduledTask t) implements Tarefa {
        public void cancel() {
            t.cancel();
        }

        public boolean isCancelled() {
            return t.isCancelled();
        }
    }

    /** Tarefa que já rodou na hora (nada a cancelar). */
    private static final Tarefa FEITA = new Tarefa() {
        public void cancel() {}

        public boolean isCancelled() {
            return true;
        }
    };

    private static long atraso(long ticks) {
        return Math.max(1L, ticks);
    }

    // ------------------------------------------------------------------ região global (thread do servidor no Paper)

    public static Tarefa tarefa(Plugin p, Runnable r) {
        return new Agendada(Bukkit.getGlobalRegionScheduler().run(p, t -> r.run()));
    }

    public static Tarefa depois(Plugin p, Runnable r, long ticks) {
        return new Agendada(Bukkit.getGlobalRegionScheduler().runDelayed(p, t -> r.run(), atraso(ticks)));
    }

    public static Tarefa repetir(Plugin p, Runnable r, long atrasoTicks, long periodoTicks) {
        return new Agendada(Bukkit.getGlobalRegionScheduler().runAtFixedRate(p, t -> r.run(), atraso(atrasoTicks), Math.max(1L, periodoTicks)));
    }

    // ------------------------------------------------------------------ fora do tick

    public static Tarefa assincrono(Plugin p, Runnable r) {
        return new Agendada(Bukkit.getAsyncScheduler().runNow(p, t -> r.run()));
    }

    public static Tarefa assincronoDepois(Plugin p, Runnable r, long ticks) {
        return new Agendada(Bukkit.getAsyncScheduler().runDelayed(p, t -> r.run(), atraso(ticks) * 50L, TimeUnit.MILLISECONDS));
    }

    public static Tarefa assincronoRepetir(Plugin p, Runnable r, long atrasoTicks, long periodoTicks) {
        return new Agendada(Bukkit.getAsyncScheduler().runAtFixedRate(p, t -> r.run(), atraso(atrasoTicks) * 50L,
                Math.max(1L, periodoTicks) * 50L, TimeUnit.MILLISECONDS));
    }

    // ------------------------------------------------------------------ uma entidade (jogador)

    /**
     * Roda na thread dona da entidade. Se já estiver nela (o normal no Paper, na thread do servidor), roda na hora.
     * Se a entidade sumiu (saiu do servidor), não roda.
     */
    public static Tarefa noJogador(Plugin p, Entity e, Runnable r) {
        if (Bukkit.isOwnedByCurrentRegion(e)) {
            r.run();
            return FEITA;
        }
        ScheduledTask t = e.getScheduler().run(p, x -> r.run(), null);
        return t == null ? FEITA : new Agendada(t);
    }

    /** Roda na thread dona da entidade, depois de alguns ticks (null se a entidade já sumiu). */
    public static Tarefa noJogadorDepois(Plugin p, Entity e, Runnable r, long ticks) {
        ScheduledTask t = e.getScheduler().runDelayed(p, x -> r.run(), null, atraso(ticks));
        return t == null ? FEITA : new Agendada(t);
    }

    /** Repete na thread dona da entidade enquanto ela existir. */
    public static Tarefa noJogadorRepetir(Plugin p, Entity e, Runnable r, long atrasoTicks, long periodoTicks) {
        ScheduledTask t = e.getScheduler().runAtFixedRate(p, x -> r.run(), null, atraso(atrasoTicks), Math.max(1L, periodoTicks));
        return t == null ? FEITA : new Agendada(t);
    }

    /** Roda na thread da região de um lugar do mundo (blocos daquele lugar). */
    public static Tarefa noLocal(Plugin p, Location l, Runnable r) {
        if (Bukkit.isOwnedByCurrentRegion(l)) {
            r.run();
            return FEITA;
        }
        return new Agendada(Bukkit.getRegionScheduler().run(p, l, t -> r.run()));
    }

    /** Repete na thread da região de um lugar do mundo (blocos daquele lugar). */
    public static Tarefa noLocalRepetir(Plugin p, Location l, Runnable r, long atrasoTicks, long periodoTicks) {
        return new Agendada(Bukkit.getRegionScheduler().runAtFixedRate(p, l, t -> r.run(), atraso(atrasoTicks), Math.max(1L, periodoTicks)));
    }

    // ------------------------------------------------------------------ teletransporte

    /**
     * Teletransporta. No Paper/Purpur é na hora (como sempre foi); no Folia, o único jeito permitido é o assíncrono
     * (o mundo de destino pode estar em outra região). Devolve quando terminar (true = deu certo).
     */
    public static CompletableFuture<Boolean> teleportar(Entity e, Location destino, PlayerTeleportEvent.TeleportCause causa) {
        if (FOLIA) return teleportarAssincrono(org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(Agenda.class), e, destino, causa);
        return CompletableFuture.completedFuture(e.teleport(destino, causa));
    }

    public static CompletableFuture<Boolean> teleportar(Entity e, Location destino) {
        return teleportar(e, destino, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    /**
     * Teletransporte assíncrono (carrega o destino sem travar o servidor), como o teleportAsync do Paper. No Folia ele é
     * pedido na thread dona da entidade (quem chama pode estar em outra região).
     */
    public static CompletableFuture<Boolean> teleportarAssincrono(Plugin p, Entity e, Location destino, PlayerTeleportEvent.TeleportCause causa) {
        if (!FOLIA || Bukkit.isOwnedByCurrentRegion(e)) return e.teleportAsync(destino, causa);
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        ScheduledTask t = e.getScheduler().run(p, x -> e.teleportAsync(destino, causa).whenComplete((ok, erro) -> {
            if (erro != null) f.completeExceptionally(erro);
            else f.complete(ok);
        }), () -> f.complete(false));
        if (t == null) f.complete(false);
        return f;
    }

    public static CompletableFuture<Boolean> teleportarAssincrono(Plugin p, Entity e, Location destino) {
        return teleportarAssincrono(p, e, destino, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }
}
