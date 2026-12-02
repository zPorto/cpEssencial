package br.com.cpessencial.core;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Diagnóstico de desempenho (só para testes): ligado com {@code -Dcpessencial.medir=true} na linha de comando do
 * servidor. Mede o tempo de cada comando do plugin e, nos ticks com mais de 10 ms, diz quanto desse tick foi do
 * cpEssencial e o que rodou. Desligado (o normal), não registra nada e o custo é uma comparação.
 */
public final class Medidor implements Listener {

    public static final boolean LIGADO = Boolean.getBoolean("cpessencial.medir");

    private static JavaPlugin plugin;
    private static long nanosNoTick;
    private static String noTick = "";

    private Medidor() {}

    public static void ligar(JavaPlugin p) {
        if (!LIGADO) return;
        plugin = p;
        Bukkit.getPluginManager().registerEvents(new Medidor(), p);
        p.getLogger().warning("Medidor de desempenho ligado (-Dcpessencial.medir): só para testes.");
    }

    /** Um trecho do plugin terminou na thread principal (comando, tarefa...). */
    public static void registrar(String oQue, long nanos) {
        if (!LIGADO || !Bukkit.isPrimaryThread()) return;
        nanosNoTick += nanos;
        if (noTick.length() < 300) noTick += (noTick.isEmpty() ? "" : " | ") + oQue + " " + String.format("%.2f", nanos / 1e6) + "ms";
        if (nanos >= 1_000_000L && plugin != null) plugin.getLogger().info("[medir] " + oQue + ": " + String.format("%.2f", nanos / 1e6) + " ms @" + java.time.LocalTime.now());
    }

    /** Diagnóstico das permissões de quem entra (pacote padrão e um comando dele). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void aoEntrar(org.bukkit.event.player.PlayerJoinEvent e) {
        var p = e.getPlayer();
        var pm = Bukkit.getPluginManager();
        var pac = pm.getPermission("cpessencial.pacote.jogador");
        plugin.getLogger().info("[medir] " + p.getName() + ": op=" + p.isOp() + " pacote.jogador=" + p.hasPermission("cpessencial.pacote.jogador")
                + " (registrada=" + (pac != null) + ", padrao=" + (pac == null ? "-" : pac.getDefault()) + ", filhos=" + (pac == null ? 0 : pac.getChildren().size())
                + ") playtime.ver=" + p.hasPermission("cpessencial.playtime.ver") + " defaults=" + pm.getDefaultPermissions(false).size()
                + " efetivas=" + p.getEffectivePermissions().size());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoFimDoTick(ServerTickEndEvent e) {
        if (e.getTickDuration() > 10 && plugin != null) {
            plugin.getLogger().info("[medir] tick " + e.getTickNumber() + " durou " + String.format("%.1f", e.getTickDuration())
                    + " ms; cpEssencial: " + String.format("%.2f", nanosNoTick / 1e6) + " ms" + (noTick.isEmpty() ? "" : " (" + noTick + ")"));
        }
        nanosNoTick = 0;
        noTick = "";
    }
}
