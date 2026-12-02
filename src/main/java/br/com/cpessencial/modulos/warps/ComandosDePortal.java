package br.com.cpessencial.modulos.warps;

import br.com.cpessencial.CpEssencial;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Portais que executam um COMANDO DE TELEPORTE (ex.: o /rtp de outro plugin) em vez de levar a uma warp.
 * <p>
 * Segurança, em camadas:
 * <ol>
 *   <li>A primeira palavra do comando precisa estar em portal.comandos.liberados (só comandos de teleporte).</li>
 *   <li>Alguns comandos NUNCA são aceitos, mesmo se alguém os colocar na lista (op, give, ban, stop...).</li>
 *   <li>O comando é executado PELO JOGADOR, com as permissões dele — nunca pelo console.</li>
 *   <li>Se o comando não teleportar o jogador em alguns segundos, o console avisa (não é de teleporte?).</li>
 * </ol>
 */
final class ComandosDePortal {

    /** Nunca podem ser executados por um portal, mesmo que estejam na lista de liberados. */
    static final Set<String> PROIBIDOS = Set.of(
            "op", "deop", "stop", "restart", "reload", "rl", "plugins", "pl", "whitelist",
            "give", "item", "i", "dar", "clear", "limpar", "ci", "kill", "gamemode", "gm", "effect", "enchant", "encantar",
            "ban", "ban-ip", "banip", "tempban", "kick", "pardon", "unban", "prender", "jail", "mute",
            "execute", "sudo", "lp", "luckperms", "perm", "perms", "permissions", "pex", "manuadd",
            "cpessencial", "cpe", "eco", "money", "pay", "pagar", "setblock", "fill", "summon", "data",
            "attribute", "experience", "xp", "difficulty", "gamerule", "time", "weather", "worldborder",
            "function", "schedule", "trigger", "say", "tellraw", "msg", "tell", "me", "nick");

    private final WarpsModulo mod;
    private final CpEssencial plugin;
    /** Quem entrou num portal de comando e ainda não foi teleportado: uuid -> (prazo, comando). */
    private final Map<UUID, Object[]> pendentes = new HashMap<>();

    ComandosDePortal(WarpsModulo mod, CpEssencial plugin) {
        this.mod = mod;
        this.plugin = plugin;
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("portal.comandos");
        return s != null ? s : mod.conf().createSection("portal.comandos");
    }

    /** Nomes dos destinos com nome (portal.comandos.destinos), para sugestões. */
    List<String> destinos() {
        ConfigurationSection d = conf().getConfigurationSection("destinos");
        return d == null ? List.of() : List.copyOf(d.getKeys(false));
    }

    /** Comandos liberados (portal.comandos.liberados), para sugestões. */
    List<String> liberados() {
        return conf().getStringList("liberados");
    }

    /** O comando completo de um destino: o de portal.comandos.destinos, ou o próprio texto (ex.: "rtp"). */
    String comandoDe(String destino) {
        String d = conf().getString("destinos." + destino);
        String c = d != null && !d.isBlank() ? d : destino;
        return c.trim().replaceFirst("^/+", "");
    }

    /** Primeira palavra do comando, sem barra e sem "plugin:" (ex.: "/betterrtp:rtp world" -> "rtp"). */
    static String raiz(String comando) {
        String r = comando.trim().replaceFirst("^/+", "").split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        int i = r.indexOf(':');
        return i >= 0 ? r.substring(i + 1) : r;
    }

    /**
     * Confere se o destino pode virar portal. Retorna null se pode, ou {chave da mensagem de erro, comando}.
     * existir = também exige que o comando exista no servidor agora (ao criar o portal).
     */
    Object[] problema(String destino, boolean existir) {
        String cmd = comandoDe(destino);
        String raiz = raiz(cmd);
        if (raiz.isEmpty()) return new Object[]{"portal-comando-nao-liberado", cmd};
        if (PROIBIDOS.contains(raiz)) return new Object[]{"portal-comando-proibido", cmd};
        boolean liberado = false;
        for (String l : liberados()) if (raiz(l).equals(raiz)) liberado = true;
        if (!liberado) return new Object[]{"portal-comando-nao-liberado", cmd};
        if (existir && Bukkit.getCommandMap().getCommand(cmd.split("\\s+", 2)[0]) == null) {
            return new Object[]{"portal-comando-nao-existe", cmd};
        }
        return null;
    }

    /** Executa o comando do portal como o jogador (com as permissões dele). */
    void executar(Player p, Portal portal) {
        Object[] erro = problema(portal.comando, false);
        if (erro != null) {
            // a lista de liberados mudou depois que o portal foi criado
            mod.msg(p, "portal-comando-desativado");
            plugin.getLogger().warning("Portal " + portal.id + " não executou /" + erro[1] + ": o comando não está (mais) em portal.comandos.liberados.");
            return;
        }
        String cmd = comandoDe(portal.comando).replace("{jogador}", p.getName());
        int segundos = conf().getInt("conferir-teleporte-segundos", 15);
        if (segundos > 0) pendentes.put(p.getUniqueId(), new Object[]{System.currentTimeMillis() + segundos * 1000L, cmd});
        p.performCommand(cmd);
        if (segundos > 0) {
            br.com.cpessencial.core.Agenda.depois(plugin, () -> {
                Object[] pend = pendentes.get(p.getUniqueId());
                if (pend == null || pend[1] != cmd) return;
                pendentes.remove(p.getUniqueId());
                plugin.getLogger().warning("O portal " + portal.id + " executou /" + cmd + " para " + p.getName()
                        + ", mas o jogador não foi teleportado em " + segundos + "s. Confira se é mesmo um comando de teleporte"
                        + " e se o jogador tem permissão para usá-lo.");
            }, segundos * 20L);
        }
    }

    /** Chamado a cada teleporte de jogador: o comando do portal funcionou. */
    void teleportou(UUID jogador) {
        if (!pendentes.isEmpty()) pendentes.remove(jogador);
    }

    void saiu(UUID jogador) {
        pendentes.remove(jogador);
    }
}
