package br.com.cpessencial.modulos.cura;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Compat;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;

/** /curar e /alimentar. */
public final class CuraModulo extends Modulo {

    public CuraModulo(CpEssencial plugin) {
        super(plugin, "cura", "Cura e Fome");
    }

    @Override
    protected void registrarComandos() {
        comando("curar", Permissoes.CURAR, "[jogador]", c -> {
            Player alvo = c.alvoOuEu(0, Permissoes.CURAR_OUTROS);
            if (alvo.isDead()) throw Falha.msg("cura-alvo-morto", "jogador", alvo.getName());
            c.cooldown("curar");
            curar(alvo);
            c.marcarCooldown("curar");
            if (alvo == c.sender) {
                c.msg("curado");
            } else {
                c.msg("curou-outro", "jogador", alvo.getName());
                c.msg(alvo, "curado-por", "jogador", c.sender.getName());
            }
        }, "curar", "heal").descricao("Recupera vida, fome e remove efeitos ruins")
                .parte(null, "", "Recupera sua vida, fome e remove efeitos ruins")
                .parte(Permissoes.CURAR_OUTROS, "<jogador>", "Cura outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.CURAR_OUTROS) ? c.jogadores() : List.of());

        comando("alimentar", Permissoes.ALIMENTAR, "[jogador]", c -> {
            Player alvo = c.alvoOuEu(0, Permissoes.ALIMENTAR_OUTROS);
            c.cooldown("alimentar");
            alimentar(alvo);
            c.marcarCooldown("alimentar");
            if (alvo == c.sender) {
                c.msg("alimentado");
            } else {
                c.msg("alimentou-outro", "jogador", alvo.getName());
                c.msg(alvo, "alimentado-por", "jogador", c.sender.getName());
            }
        }, "alimentar", "comer", "feed").descricao("Enche a barra de fome")
                .parte(null, "", "Enche a sua barra de fome")
                .parte(Permissoes.ALIMENTAR_OUTROS, "<jogador>", "Enche a fome de outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.ALIMENTAR_OUTROS) ? c.jogadores() : List.of());
    }

    private void curar(Player p) {
        Attribute vida = Compat.vidaMaxima();
        AttributeInstance max = vida == null ? null : p.getAttribute(vida);
        p.setHealth(max != null ? max.getValue() : 20.0);
        if (conf().getBoolean("curar.tambem-alimentar", true)) alimentar(p);
        if (conf().getBoolean("curar.apagar-fogo", true)) p.setFireTicks(0);
        if (conf().getBoolean("curar.remover-efeitos-negativos", true)) {
            for (PotionEffect ef : p.getActivePotionEffects()) {
                if (ef.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) p.removePotionEffect(ef.getType());
            }
        }
    }

    private static void alimentar(Player p) {
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setExhaustion(0f);
    }
}
