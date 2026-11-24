package br.com.cpessencial.modulos.reparar;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.List;
import java.util.Locale;

/** /reparar (item da mão) e /reparar todos (inventário inteiro). */
public final class ReparoModulo extends Modulo {

    public ReparoModulo(CpEssencial plugin) {
        super(plugin, "reparar", "Reparar");
    }

    @Override
    protected void registrarComandos() {
        comando("reparar", Permissoes.REPARAR_MAO, "[todos]", c -> {
            Player p = c.jogador();
            if (c.arg(0) != null && (c.arg(0).equalsIgnoreCase("todos") || c.arg(0).equalsIgnoreCase("all"))) {
                c.permissao(Permissoes.REPARAR_TODOS);
                c.cooldown("todos");
                int n = 0;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (reparar(it)) n++;
                }
                if (n == 0) throw Falha.msg("reparar-nada");
                c.marcarCooldown("todos");
                c.msg("reparado-todos", "quantidade", n);
                return;
            }
            ItemStack mao = p.getInventory().getItemInMainHand();
            if (mao.getType().isAir()) throw Falha.msg("reparar-mao-vazia");
            if (bloqueado(mao.getType())) throw Falha.msg("reparar-bloqueado", "item", nomeItem(mao.getType()));
            if (!(mao.getItemMeta() instanceof Damageable d) || !d.hasDamage() || d.getDamage() <= 0) {
                throw Falha.msg("reparar-nao-precisa");
            }
            c.cooldown("mao");
            reparar(mao);
            c.marcarCooldown("mao");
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
