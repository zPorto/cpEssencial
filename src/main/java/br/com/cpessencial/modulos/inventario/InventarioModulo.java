package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ver/editar inventário e baú do fim de outros jogadores, abrir o próprio baú do fim e limpar inventário.
 * Também o /reparar ({@link ReparoComandos}), a /lixeira ({@link Lixeira}) e as ferramentas de itens para admins (/dar, /item,
 * /encantar, /renomear, /lore, /editaritem, /tiraritem), em {@link ItensComandos}.
 */
public final class InventarioModulo extends Modulo {

    private final ItensComandos itens = new ItensComandos(this);
    private final ReparoComandos reparo = new ReparoComandos(this);
    private final Lixeira lixeira = new Lixeira(this);

    CpEssencial plugin() {
        return plugin;
    }

    /** Para as partes do módulo (ReparoComandos, ItensComandos) registrarem os seus comandos. */
    br.com.cpessencial.core.Comando cmd(String id, String permissao, String uso, br.com.cpessencial.core.Comando.Executor executor, String... apelidos) {
        return comando(id, permissao, uso, executor, apelidos);
    }

    /** Inventário que um admin está olhando em modo somente leitura. */
    private final Map<UUID, Inventory> somenteLeitura = new HashMap<>();
    /** Confirmação do /limpar: quem executou -> (alvo, expira em). */
    private record Confirmacao(UUID alvo, long expira) {}
    private final Map<UUID, Confirmacao> confirmacoes = new HashMap<>();

    public InventarioModulo(CpEssencial plugin) {
        super(plugin, "inventario", "Inventário");
    }

    @Override
    protected void registrarComandos() {
        comando("invsee", Permissoes.INV_VER, "<jogador>", c -> {
            Player eu = c.jogador();
            Player alvo = c.online(0);
            if (alvo == eu) throw Falha.msg("inv-proprio");
            boolean editar = podeEditar(eu, alvo, Permissoes.INV_EDITAR);
            abrir(eu, alvo.getInventory(), editar);
            c.msg(editar ? "inv-abrindo-edicao" : "inv-abrindo-leitura", "jogador", alvo.getName());
        }, "invsee", "verinv").descricao("Vê (e edita) o inventário de um jogador")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("endersee", Permissoes.INV_ENDER, "<jogador>", c -> {
            Player eu = c.jogador();
            Player alvo = c.online(0);
            boolean editar = alvo == eu || podeEditar(eu, alvo, Permissoes.INV_ENDER_EDITAR);
            abrir(eu, alvo.getEnderChest(), editar);
            c.msg(editar ? "ender-abrindo-edicao" : "ender-abrindo-leitura", "jogador", alvo.getName());
        }, "endersee", "verender").descricao("Vê (e edita) o baú do fim de um jogador")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("enderchest", Permissoes.INV_ENDERCHEST, "", c -> {
            Player eu = c.jogador();
            eu.openInventory(eu.getEnderChest());
        }, "enderchest", "ec", "bau").descricao("Abre o seu baú do fim");

        // containers virtuais: abrem sem o bloco por perto (o "true" do Paper dispensa o bloco)
        virtual("bancada", Permissoes.INV_BANCADA, "Abre uma mesa de trabalho", p -> p.openWorkbench(null, true),
                "bancada", "workbench", "wb", "craft");
        virtual("bigorna", Permissoes.INV_BIGORNA, "Abre uma bigorna", p -> p.openAnvil(null, true), "bigorna", "anvil");
        virtual("encantamento", Permissoes.INV_ENCANTAMENTO, "Abre uma mesa de encantamento (sem estantes por perto, os níveis são os mais baixos)",
                p -> p.openEnchanting(null, true), "encantamento", "mesadeencantamento", "enchantingtable");
        virtual("rebolo", Permissoes.INV_REBOLO, "Abre um rebolo (tira encantamentos e conserta)", p -> p.openGrindstone(null, true),
                "rebolo", "grindstone");
        virtual("cortador", Permissoes.INV_CORTADOR, "Abre um cortador de pedras", p -> p.openStonecutter(null, true),
                "cortador", "stonecutter");
        virtual("tear", Permissoes.INV_TEAR, "Abre um tear (estandartes)", p -> p.openLoom(null, true), "tear", "loom");
        virtual("cartografia", Permissoes.INV_CARTOGRAFIA, "Abre uma mesa de cartografia", p -> p.openCartographyTable(null, true),
                "cartografia", "cartographytable");
        virtual("ferraria", Permissoes.INV_FERRARIA, "Abre uma mesa de ferraria (melhorias e acabamentos)", p -> p.openSmithingTable(null, true),
                "ferraria", "smithingtable");

        comando("limpar", Permissoes.INV_LIMPAR, "[jogador]", this::limpar, "limpar", "clear", "ci")
                .descricao("Limpa o inventário")
                .parte(null, "", "Limpa o seu inventário")
                .parte(Permissoes.INV_LIMPAR_OUTROS, "<jogador>", "Limpa o inventário de outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.INV_LIMPAR_OUTROS) ? c.jogadores() : List.of());

        // /reparar
        reparo.registrarComandos();

        // /lixeira
        lixeira.registrarComandos();

        // ferramentas de itens para admins
        itens.registrarComandos();
    }

    private static boolean podeEditar(Player eu, Player alvo, String permEditar) {
        if (!eu.hasPermission(permEditar)) return false;
        // jogadores imunes só podem ser editados por quem também é imune (ex.: admins)
        return !alvo.hasPermission(Permissoes.INV_IMUNE) || eu.hasPermission(Permissoes.INV_IMUNE);
    }

    private void abrir(Player eu, Inventory inv, boolean editar) {
        eu.openInventory(inv);
        if (editar) somenteLeitura.remove(eu.getUniqueId());
        else somenteLeitura.put(eu.getUniqueId(), inv);
    }

    /**
     * Um container virtual: /&lt;nome&gt; abre para você; /&lt;nome&gt; &lt;jogador&gt; abre para outro (cpessencial.inventario.virtual.outros).
     * Abre na thread do jogador que vai receber a tela (no Folia, cada jogador tem a sua).
     */
    private void virtual(String id, String permissao, String descricao, java.util.function.Consumer<Player> abrir, String... apelidos) {
        comando(id, permissao, "[jogador]", c -> {
            Player alvo = c.alvoOuEu(0, Permissoes.INV_VIRTUAL_OUTROS);
            br.com.cpessencial.core.Agenda.noJogador(plugin, alvo, () -> abrir.accept(alvo));
            if (alvo != c.sender) {
                c.msg("container-aberto-outro", "jogador", alvo.getName(), "container", id);
            }
        }, apelidos).descricao(descricao)
                .parte(null, "", descricao)
                .parte(Permissoes.INV_VIRTUAL_OUTROS, "<jogador>", "Abre para outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.INV_VIRTUAL_OUTROS) ? c.jogadores() : List.of());
    }

    private void limpar(Ctx c) {
        Player alvo = c.alvoOuEu(0, Permissoes.INV_LIMPAR_OUTROS);
        if (alvo != c.sender && c.ehJogador() && alvo.hasPermission(Permissoes.INV_IMUNE) && !c.tem(Permissoes.INV_IMUNE)) {
            throw Falha.msg("inv-imune", "jogador", alvo.getName());
        }
        if (c.sender instanceof Player eu && conf().getBoolean("limpar.pedir-confirmacao", true)) {
            Confirmacao conf = confirmacoes.get(eu.getUniqueId());
            long agora = System.currentTimeMillis();
            if (conf == null || conf.expira() < agora || !conf.alvo().equals(alvo.getUniqueId())) {
                int seg = conf().getInt("limpar.segundos-para-confirmar", 10);
                confirmacoes.put(eu.getUniqueId(), new Confirmacao(alvo.getUniqueId(), agora + seg * 1000L));
                c.msg("limpar-confirmar", "comando", c.cmd.rotulo() + (c.arg(0) != null ? " " + c.arg(0) : ""), "segundos", seg);
                return;
            }
            confirmacoes.remove(eu.getUniqueId());
        }
        int n = limparInventario(alvo.getInventory(), conf().getBoolean("limpar.manter-armadura", false));
        if (alvo == c.sender) {
            c.msg("limpou", "quantidade", n);
        } else {
            c.msg("limpou-outro", "jogador", alvo.getName(), "quantidade", n);
            c.msg(alvo, "limpo-por", "jogador", c.sender.getName());
        }
    }

    private static int limparInventario(PlayerInventory inv, boolean manterArmadura) {
        int n = 0;
        ItemStack[] armadura = inv.getArmorContents();
        for (ItemStack it : inv.getContents()) if (it != null && !it.getType().isAir()) n += it.getAmount();
        if (manterArmadura) {
            for (ItemStack it : armadura) if (it != null && !it.getType().isAir()) n -= it.getAmount();
        }
        inv.clear();
        if (manterArmadura) inv.setArmorContents(armadura);
        return n;
    }

    // ------------------------------------------------------------------ somente leitura

    @EventHandler(ignoreCancelled = true)
    public void aoClicar(InventoryClickEvent e) {
        Inventory inv = somenteLeitura.get(e.getWhoClicked().getUniqueId());
        if (inv != null && e.getView().getTopInventory().equals(inv)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoArrastar(InventoryDragEvent e) {
        Inventory inv = somenteLeitura.get(e.getWhoClicked().getUniqueId());
        if (inv != null && e.getView().getTopInventory().equals(inv)) e.setCancelled(true);
    }

    @EventHandler
    public void aoFechar(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof Lixeira l) {
            l.aoFechar(e);
            return;
        }
        Inventory inv = somenteLeitura.get(e.getPlayer().getUniqueId());
        if (inv != null && e.getInventory().equals(inv)) somenteLeitura.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        somenteLeitura.remove(e.getPlayer().getUniqueId());
        confirmacoes.remove(e.getPlayer().getUniqueId());
    }
}
