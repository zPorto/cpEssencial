package br.com.cpessencial.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Menu (baú) simples: cada slot pode ter uma ação ao clicar. Ninguém consegue tirar itens dele.
 * Os cliques são tratados pelo {@link Ouvinte}, registrado uma vez pelo plugin.
 */
public class Menu implements InventoryHolder {

    private final Inventory inventario;
    private final Map<Integer, Consumer<InventoryClickEvent>> acoes = new HashMap<>();

    public Menu(int linhas, String tituloMiniMessage, Object... kv) {
        inventario = Bukkit.createInventory(this, Math.clamp(linhas, 1, 6) * 9, Texto.componente(tituloMiniMessage, kv));
    }

    public int tamanho() {
        return inventario.getSize();
    }

    public void item(int slot, ItemStack it, Consumer<InventoryClickEvent> acao) {
        if (slot < 0 || slot >= inventario.getSize()) return;
        inventario.setItem(slot, it);
        if (acao != null) acoes.put(slot, acao);
        else acoes.remove(slot);
    }

    public void item(int slot, ItemStack it) {
        item(slot, it, null);
    }

    /** Moldura de vidro na primeira e na última linha e nas laterais. */
    public void moldura(Material vidro) {
        ItemStack v = criar(vidro, " ");
        int linhas = inventario.getSize() / 9;
        for (int i = 0; i < inventario.getSize(); i++) {
            int r = i / 9, c = i % 9;
            if ((r == 0 || r == linhas - 1 || c == 0 || c == 8) && inventario.getItem(i) == null) inventario.setItem(i, v);
        }
    }

    public void abrir(Player p) {
        p.openInventory(inventario);
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }

    // ------------------------------------------------------------------ itens

    /** Item com nome e lore em MiniMessage (sem o itálico padrão). kv = placeholders. */
    public static ItemStack criar(Material mat, String nome, List<String> lore, Object... kv) {
        ItemStack it = new ItemStack(mat == null || !mat.isItem() ? Material.PAPER : mat);
        it.editMeta(meta -> {
            meta.displayName(Texto.item(nome, kv));
            if (lore != null && !lore.isEmpty()) {
                List<Component> l = new ArrayList<>();
                for (String s : lore) l.add(Texto.item(s, kv));
                meta.lore(l);
            }
        });
        return it;
    }

    public static ItemStack criar(Material mat, String nome) {
        return criar(mat, nome, List.of());
    }

    /** Cabeça do jogador. */
    public static ItemStack cabeca(OfflinePlayer dono, String nome, List<String> lore, Object... kv) {
        ItemStack it = criar(Material.PLAYER_HEAD, nome, lore, kv);
        it.editMeta(SkullMeta.class, m -> m.setOwningPlayer(dono));
        return it;
    }

    /** Lê um material pelo nome (ex.: "RED_BED"); usa o padrão se não existir. */
    public static Material material(String nome, Material padrao) {
        if (nome == null || nome.isBlank()) return padrao;
        Material m = Material.matchMaterial(nome.trim());
        return m != null && m.isItem() && !m.isAir() ? m : padrao;
    }

    /** Linhas necessárias para n itens dentro da moldura (7 por linha), entre 3 e 6. */
    public static int linhasPara(int n) {
        return Math.clamp((Math.max(n, 1) + 6) / 7 + 2, 3, 6);
    }

    /**
     * Slots para n itens dentro da moldura (7 por linha), com cada linha centralizada: a última, se tiver menos
     * itens, fica no meio. Até (linhas - 2) * 7 itens; o build confere (ferramentas/VerificarMenus.java).
     */
    public static List<Integer> posicoes(int n, int linhas) {
        List<Integer> l = new ArrayList<>();
        int cabem = Math.min(Math.max(0, n), Math.max(0, linhas - 2) * 7);
        for (int r = 0; r * 7 < cabem; r++) {
            int nesta = Math.min(7, cabem - r * 7);
            int inicio = 1 + (7 - nesta) / 2;
            for (int c = 0; c < nesta; c++) l.add((r + 1) * 9 + inicio + c);
        }
        return l;
    }

    /** Slots de dentro da moldura (colunas 1 a 7). */
    public static List<Integer> internos(int linhas) {
        List<Integer> l = new ArrayList<>();
        for (int r = 1; r < linhas - 1; r++) for (int c = 1; c <= 7; c++) l.add(r * 9 + c);
        return l;
    }

    // ------------------------------------------------------------------ eventos

    /** Trata os cliques de todos os menus do plugin. */
    public static final class Ouvinte implements Listener {
        @EventHandler
        public void aoClicar(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
            e.setCancelled(true);
            if (e.getClickedInventory() != e.getView().getTopInventory()) return;
            Consumer<InventoryClickEvent> acao = menu.acoes.get(e.getSlot());
            if (acao != null) acao.accept(e);
        }

        @EventHandler
        public void aoArrastar(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
        }
    }
}
