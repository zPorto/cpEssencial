package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;

import java.util.List;
import java.util.Locale;

/**
 * Parte do módulo de Inventário: /reparar (item da mão) e /reparar todos (inventário inteiro,
 * inclusive a armadura vestida e a mão secundária).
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
                int n = repararInventario(p.getInventory());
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
            p.getInventory().setItemInMainHand(mao);
            c.marcarCooldown("reparar-mao");
            c.msg("reparado", "item", nomeItem(mao.getType()));
        }, "reparar", "repair", "fix").descricao("Repara o item da mão (ou todos)")
                .parte(null, "", "Repara o item da sua mão")
                .parte(Permissoes.REPARAR_TODOS, "todos", "Repara todos os itens do inventário e a armadura vestida")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.REPARAR_TODOS) ? List.of("todos") : List.of());
    }

    /**
     * Repara a mochila, a barra, a armadura vestida e a mão secundária. Cada parte é lida e gravada de volta
     * (as listas do Bukkit podem ser cópias, e alterar a cópia não mudaria o item vestido).
     */
    private int repararInventario(PlayerInventory inv) {
        int n = 0;
        ItemStack[] guardados = inv.getStorageContents();
        int mudou = 0;
        for (ItemStack it : guardados) if (reparar(it)) mudou++;
        if (mudou > 0) inv.setStorageContents(guardados);
        n += mudou;

        ItemStack[] armadura = inv.getArmorContents();
        mudou = 0;
        for (ItemStack it : armadura) if (reparar(it)) mudou++;
        if (mudou > 0) inv.setArmorContents(armadura);
        n += mudou;

        ItemStack[] extras = inv.getExtraContents(); // mão secundária
        mudou = 0;
        for (ItemStack it : extras) if (reparar(it)) mudou++;
        if (mudou > 0) inv.setExtraContents(extras);
        return n + mudou;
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
