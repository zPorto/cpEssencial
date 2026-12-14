package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Parte do módulo de Inventário: /lixeira abre um baú vazio; o que o jogador puser nele é apagado quando ele fecha.
 * Cada jogador ganha uma tela só dele (nada fica guardado entre aberturas). Opções em
 * modulos/inventario.yml > configuracoes.lixeira; o título vem de idiomas/&lt;idioma&gt;.yml > opcoes.inventario.lixeira.
 */
final class Lixeira implements InventoryHolder {

    private final InventarioModulo mod;
    private Inventory inventario;

    Lixeira(InventarioModulo mod) {
        this.mod = mod;
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("lixeira");
        return s != null ? s : mod.conf().createSection("lixeira");
    }

    void registrarComandos() {
        mod.cmd("lixeira", Permissoes.INV_LIXEIRA, "", c -> abrir(c.jogador()),
                "lixeira", "lixo", "disposal", "trash").descricao("Abre uma lixeira: os itens colocados nela são apagados");
    }

    private void abrir(Player p) {
        Lixeira tela = new Lixeira(mod);
        int linhas = Math.clamp(conf().getInt("linhas", 4), 1, 6);
        tela.inventario = Bukkit.createInventory(tela, linhas * 9,
                Texto.componente(conf().getString("titulo", "Lixeira"), "jogador", p.getName()));
        p.openInventory(tela.inventario);
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }

    /** Ao fechar (também ao sair do servidor): apaga tudo o que ficou na lixeira. Chamado pelo módulo. */
    void aoFechar(InventoryCloseEvent e) {
        int n = 0;
        for (ItemStack it : e.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) n += it.getAmount();
        }
        e.getInventory().clear();
        if (n > 0 && e.getPlayer() instanceof Player p && p.isOnline()) mod.msg(p, "lixeira-apagou", "quantidade", n);
    }
}
