package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.List;
import java.util.Locale;

/**
 * Parte do módulo de Inventário: /reparar (item da mão) e /reparar todos (inventário inteiro).
 * Opções em modulos/inventario.yml > configuracoes.reparar; tempos de recarga em
 * configuracoes.cooldowns.reparar-mao e reparar-todos.
 */
final class ReparoComandos {

    private final InventarioModulo mod;

    ReparoComandos(InventarioModulo mod) {
        this.mod = mod;
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("reparar");
        return s != null ? s : mod.conf().createSection("reparar");
    }

    void registrarComandos() {
        mod.cmd("reparar", Permissoes.REPARAR_MAO, "[todos]", c -> {
            Player p = c.jogador();
            if (c.arg(0) != null && (c.arg(0).equalsIgnoreCase("todos") || c.arg(0).equalsIgnoreCase("all"))) {
                c.permissao(Permissoes.REPARAR_TODOS);
                c.cooldown("reparar-todos");
                int n = 0;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (reparar(it)) n++;
                }
                if (n == 0) throw Falha.msg("reparar-nada");
                c.marcarCooldown("reparar-todos");
                c.msg("reparado-todos", "quantidade", n);
                return;
            }
            ItemStack mao = p.getInventory().getItemInMainHand();
            if (mao.getType().isAir()) throw Falha.msg("reparar-mao-vazia");
            if (bloqueado(mao.getType())) throw Falha.msg("reparar-bloqueado", "item", nomeItem(mao.getType()));
            if (!(mao.getItemMeta() instanceof Damageable d) || !d.hasDamage() || d.getDamage() <= 0) {
                throw Falha.msg("reparar-nao-precisa");
            }
            c.cooldown("reparar-mao");
            reparar(mao);
            c.marcarCooldown("reparar-mao");
            c.msg("reparado", "item", nomeItem(mao.getType()));
        }, "reparar", "repair", "fix").descricao("Repara o item da mão (ou todos)")
                .parte(null, "", "Repara o item da sua mão")
                .parte(Permissoes.REPARAR_TODOS, "todos", "Repara todos os itens do inventário")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.REPARAR_TODOS) ? List.of("todos") : List.of());
    }

    /** Repara o item; retorna true se havia algo para reparar. */
    private boolean reparar(ItemStack it) {
        if (it == null || it.getType().isAir() || bloqueado(it.getType())) return false;
        if (!(it.getItemMeta() instanceof Damageable d) || !d.hasDamage() || d.getDamage() <= 0) return false;
        it.editMeta(Damageable.class, m -> m.setDamage(0));
        return true;
    }

    private boolean bloqueado(Material m) {
        for (String s : conf().getStringList("itens-bloqueados")) {
            if (s.equalsIgnoreCase(m.name())) return true;
        }
        return false;
    }

    private static String nomeItem(Material m) {
        return m.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
