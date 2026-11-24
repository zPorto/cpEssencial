package br.com.cpessencial.modulos.warps;

import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Menu (baú) de warps com paginação automática. */
final class WarpMenu implements InventoryHolder {

    static final int POR_PAGINA = 45;

    private final Inventory inventario;
    final int pagina;
    final int totalPaginas;
    final Map<Integer, String> slots = new HashMap<>();
    int slotAnterior = -1;
    int slotProxima = -1;

    WarpMenu(WarpsModulo mod, Player p, int paginaPedida) {
        ConfigurationSection m = mod.conf().getConfigurationSection("menu");
        if (m == null) m = mod.conf().createSection("menu");

        List<Warp> lista = new ArrayList<>();
        for (Warp w : mod.warps()) {
            if (mod.podeUsar(p, w) || m.getBoolean("mostrar-sem-acesso", true)) lista.add(w);
        }

        totalPaginas = Math.max(1, (lista.size() + POR_PAGINA - 1) / POR_PAGINA);
        pagina = Math.clamp(paginaPedida, 0, totalPaginas - 1);
        boolean paginado = totalPaginas > 1;
        int linhas = paginado ? 6 : Math.clamp((lista.size() + 8) / 9, 1, 6);

        Component titulo = Texto.componente(m.getString("titulo", "Warps"),
                "pagina", pagina + 1, "paginas", totalPaginas);
        inventario = Bukkit.createInventory(this, linhas * 9, titulo);

        int inicio = pagina * POR_PAGINA;
        for (int i = 0; i < POR_PAGINA && inicio + i < lista.size(); i++) {
            Warp w = lista.get(inicio + i);
            inventario.setItem(i, item(mod, m, p, w));
            slots.put(i, w.nome);
        }

        if (paginado) {
            Material nav = material(m.getString("navegacao.item", "ARROW"), Material.ARROW);
            if (pagina > 0) {
                slotAnterior = 45;
                inventario.setItem(45, simples(nav, m.getString("navegacao.anterior", "<yellow>« Página anterior")));
            }
            if (pagina < totalPaginas - 1) {
                slotProxima = 53;
                inventario.setItem(53, simples(nav, m.getString("navegacao.proxima", "<yellow>Próxima página »")));
            }
        }

        Material fundo = material(m.getString("preenchimento", "NENHUM"), null);
        if (fundo != null) {
            ItemStack vidro = simples(fundo, " ");
            for (int i = 0; i < inventario.getSize(); i++) {
                if (inventario.getItem(i) == null) inventario.setItem(i, vidro);
            }
        }
    }

    private static ItemStack item(WarpsModulo mod, ConfigurationSection m, Player p, Warp w) {
        ItemStack it = new ItemStack(w.icone);
        Object[] ph = {
                "nome", w.nome, "mundo", w.mundo,
                "x", (int) Math.floor(w.x), "y", (int) Math.floor(w.y), "z", (int) Math.floor(w.z),
                "criador", w.criador
        };
        List<Component> lore = new ArrayList<>();
        for (String linha : m.getStringList("lore")) {
            if (linha.contains("{descricao}")) {
                for (String d : w.descricao) lore.add(Texto.item(linha.replace("{descricao}", d), ph));
                continue;
            }
            lore.add(Texto.item(linha, ph));
        }
        if (!mod.podeUsar(p, w)) {
            for (String linha : m.getStringList("lore-sem-acesso")) lore.add(Texto.item(linha, ph));
        }
        String nomeTpl = m.getString("nome-item", "{exibicao}").replace("{exibicao}", w.exibicao);
        it.editMeta(meta -> {
            meta.displayName(Texto.item(nomeTpl, ph));
            meta.lore(lore);
        });
        return it;
    }

    private static ItemStack simples(Material mat, String nome) {
        ItemStack it = new ItemStack(mat);
        it.editMeta(meta -> meta.displayName(Texto.item(nome)));
        return it;
    }

    static Material material(String nome, Material padrao) {
        if (nome == null || nome.equalsIgnoreCase("NENHUM") || nome.isBlank()) return padrao;
        Material m = Material.matchMaterial(nome.toUpperCase(Locale.ROOT));
        return m != null && m.isItem() ? m : padrao;
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }
}
