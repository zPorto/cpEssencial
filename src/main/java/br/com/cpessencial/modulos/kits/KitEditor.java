package br.com.cpessencial.modulos.kits;

import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Editor de itens de um kit (6 linhas). As 5 primeiras linhas são livres: o que estiver nelas ao
 * salvar vira o kit. A última linha tem os botões (Salvar, Ícone, Info, Cancelar) e é protegida.
 *
 * Regra contra duplicação/perda:
 * - O editor abre com CÓPIAS dos itens do kit. Itens que o admin põe saem do inventário dele e viram do kit.
 * - Salvar (botão ou fechar o menu): o kit passa a ser exatamente o que está no editor; nada volta para o admin.
 * - Cancelar: o kit não muda e o admin recebe de volta só o que ELE colocou nesta edição
 *   (o que está no editor e não estava no kit). Itens do kit que ele tirou continuam com ele
 *   (quem edita kits é admin e já pode criar itens).
 */
final class KitEditor implements InventoryHolder {

    /** Slots livres (0..44); 45..53 são os botões. */
    static final int ITENS = 45;
    static final int SALVAR = 45, ICONE = 47, INFO = 49, CANCELAR = 53;

    final Kit kit;
    final UUID admin;
    final List<ItemStack> original;
    final Inventory inventario;
    /** true quando o admin clicou em Cancelar: fechar não salva. */
    boolean cancelado;

    KitEditor(Kit kit, UUID admin, String titulo) {
        this.kit = kit;
        this.admin = admin;
        this.original = kit.copias();
        this.inventario = Bukkit.createInventory(this, 54, Texto.componente(titulo, "kit", Texto.fmt(kit.exibicao), "nome", kit.nome));
        List<ItemStack> copias = kit.copias();
        for (int i = 0; i < copias.size() && i < ITENS; i++) inventario.setItem(i, copias.get(i));
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }

    /** Itens que estão agora no editor (slots livres). */
    List<ItemStack> conteudo() {
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < ITENS; i++) {
            ItemStack it = inventario.getItem(i);
            if (it != null && !it.getType().isAir()) l.add(it.clone());
        }
        return l;
    }

    /** O que está no editor e não estava no kit quando ele abriu (o que o admin colocou). */
    List<ItemStack> colocadosPeloAdmin() {
        List<ItemStack> sobra = new ArrayList<>();
        for (ItemStack o : original) sobra.add(o.clone());
        List<ItemStack> devolver = new ArrayList<>();
        for (ItemStack atual : conteudo()) {
            int falta = atual.getAmount();
            for (ItemStack o : sobra) {
                if (falta <= 0) break;
                if (o.getAmount() <= 0 || !o.isSimilar(atual)) continue;
                int tirar = Math.min(falta, o.getAmount());
                o.setAmount(o.getAmount() - tirar);
                falta -= tirar;
            }
            if (falta > 0) {
                ItemStack d = atual.clone();
                d.setAmount(falta);
                devolver.add(d);
            }
        }
        return devolver;
    }

    /** Põe um item nos slots livres (junta com iguais primeiro). Retorna o que não coube (ou null). */
    ItemStack colocar(ItemStack it) {
        for (int i = 0; i < ITENS && it.getAmount() > 0; i++) {
            ItemStack s = inventario.getItem(i);
            if (s == null || !s.isSimilar(it)) continue;
            int cabe = s.getMaxStackSize() - s.getAmount();
            if (cabe <= 0) continue;
            int n = Math.min(cabe, it.getAmount());
            s.setAmount(s.getAmount() + n);
            it.setAmount(it.getAmount() - n);
        }
        for (int i = 0; i < ITENS && it.getAmount() > 0; i++) {
            ItemStack s = inventario.getItem(i);
            if (s == null || s.getType().isAir()) {
                inventario.setItem(i, it.clone());
                it.setAmount(0);
            }
        }
        return it.getAmount() > 0 ? it : null;
    }
}
