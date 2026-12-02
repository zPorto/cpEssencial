package br.com.cpessencial.modulos.nick;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Plugin TAB (se instalado): ele monta a lista do TAB por conta própria e ignora o nome que o Minecraft guarda, então
 * o apelido é passado pela API dele (o "customtabname"; o prefixo e o sufixo que o TAB põe continuam). Por reflexão:
 * o cpEssencial não depende do TAB.
 */
final class IntegracaoTab {

    private final Plugin plugin;
    private Object api;
    private Method getPlayer, getFormatManager, setName;
    private boolean falhou;

    IntegracaoTab(Plugin plugin) {
        this.plugin = plugin;
    }

    /** O TAB está instalado e ligado? */
    static boolean presente() {
        Plugin tab = Bukkit.getPluginManager().getPlugin("TAB");
        return tab != null && tab.isEnabled();
    }

    private boolean preparar() {
        if (api != null) return true;
        if (falhou || !presente()) return false;
        try {
            Class<?> c = Class.forName("me.neznamy.tab.api.TabAPI", true, Bukkit.getPluginManager().getPlugin("TAB").getClass().getClassLoader());
            api = c.getMethod("getInstance").invoke(null);
            getPlayer = c.getMethod("getPlayer", UUID.class);
            getFormatManager = c.getMethod("getTabListFormatManager");
            Class<?> tabPlayer = getPlayer.getReturnType();
            setName = getFormatManager.getReturnType().getMethod("setName", tabPlayer, String.class);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            falhou = true;
            plugin.getLogger().log(Level.INFO, "Nick: não consegui falar com o TAB (versão diferente?). Use %cpessencial_nick% na configuração do TAB.", e);
            return false;
        }
    }

    /**
     * Troca o nome do jogador na lista do TAB (null = volta ao normal do TAB). O TAB carrega o jogador alguns ticks
     * depois de ele entrar: se ainda não carregou, tenta de novo mais tarde.
     */
    void definir(Player p, String nome) {
        definir(p, nome, 0);
    }

    private void definir(Player p, String nome, int tentativa) {
        if (!preparar()) return;
        try {
            Object tp = getPlayer.invoke(api, p.getUniqueId());
            Object gerente = getFormatManager.invoke(api);
            if (gerente == null) return; // lista do TAB desligada na config dele
            if (tp == null) {
                if (tentativa < 5 && p.isOnline()) {
                    br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> definir(p, nome, tentativa + 1), 20L);
                }
                return;
            }
            setName.invoke(gerente, tp, nome);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            if (!falhou) plugin.getLogger().log(Level.INFO, "Nick: o TAB recusou o apelido de " + p.getName(), e);
            falhou = true;
        }
    }
}
