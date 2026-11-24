package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Categoria;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu (baú) do /cpessencial comandos: um item por módulo; ao clicar, os comandos do módulo aparecem no chat.
 * É a visão nativa do plugin: o visual não é configurável (só dá para escolher menu ou chat no config.yml).
 */
final class ComandosMenu implements InventoryHolder {

    /** Ícone de cada módulo (fixo). */
    private static final Map<String, Material> ICONES = Map.ofEntries(
            Map.entry("teleporte", Material.ENDER_PEARL),
            Map.entry("tempo", Material.SUNFLOWER),
            Map.entry("cura", Material.GOLDEN_APPLE),
            Map.entry("reparar", Material.ANVIL),
            Map.entry("entrada-saida", Material.OAK_DOOR),
            Map.entry("warps", Material.COMPASS),
            Map.entry("punicoes", Material.BARRIER),
            Map.entry("inventario", Material.CHEST),
            Map.entry("playtime", Material.CLOCK),
            Map.entry("aliases", Material.NAME_TAG),
            Map.entry("arvores", Material.OAK_SAPLING),
            Map.entry("entidades", Material.SPAWNER),
            Map.entry("spawn", Material.BEACON),
            Map.entry("cadeia", Material.IRON_BARS),
            Map.entry("nick", Material.OAK_SIGN),
            Map.entry("tutorial", Material.BOOK),
            Map.entry("kits", Material.LIME_SHULKER_BOX),
            Map.entry("autenticacao", Material.TRIPWIRE_HOOK),
            Map.entry("nucleo", Material.NETHER_STAR));

    /**
     * Uma linha por categoria: o vidro colorido com o nome da categoria na 1ª coluna e os módulos dela nas
     * outras 8 (se passar de 8, continua na linha de baixo).
     */
    static final int POR_LINHA = 8;
    /** Linhas disponíveis para categorias e módulos (o baú tem 6; a 1ª e a última são a moldura). */
    private static final int LINHAS_INTERNAS = 4;

    /** Vidro colorido de cada categoria (fixo). */
    private static final Map<Categoria, Material> VIDROS = Map.of(
            Categoria.JOGADOR, Material.LIME_STAINED_GLASS_PANE,
            Categoria.MUNDO, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
            Categoria.MODERACAO, Material.RED_STAINED_GLASS_PANE,
            Categoria.SERVIDOR, Material.ORANGE_STAINED_GLASS_PANE);

    private final Inventory inventario;
    final Map<Integer, String> modulos = new HashMap<>();

    /** Tela inicial: os módulos, organizados por categoria. */
    ComandosMenu(Map<Modulo, List<Object[]>> porModulo) {
        // agrupa (porModulo já vem ordenado por categoria)
        Map<Categoria, List<Modulo>> porCategoria = new LinkedHashMap<>();
        for (Modulo m : porModulo.keySet()) porCategoria.computeIfAbsent(m.categoria(), k -> new ArrayList<>()).add(m);
        int linhasInternas = 0;
        for (List<Modulo> l : porCategoria.values()) linhasInternas += Math.max(1, (l.size() + POR_LINHA - 1) / POR_LINHA);
        // não coube uma linha por categoria: tudo em sequência (vidro da categoria e logo depois os módulos dela)
        boolean compacto = linhasInternas > LINHAS_INTERNAS;
        if (compacto) {
            int itens = porCategoria.size() + porModulo.size();
            linhasInternas = (itens + 8) / 9;
        }
        int linhas = Math.clamp(linhasInternas + 2, 3, 6);

        int total = porModulo.values().stream().mapToInt(List::size).sum();
        inventario = Bukkit.createInventory(this, linhas * 9,
                Texto.componente(t("menu-titulo", "<dark_gray>Seus comandos <gray>({total})"), "total", total));
        moldura(linhas);

        int ultimo = (linhas - 1) * 9; // primeiro slot da moldura de baixo
        int pos = 9;                   // próximo slot livre (modo compacto)
        int r = 1;                     // próxima linha (uma linha por categoria)
        for (var cat : porCategoria.entrySet()) {
            Categoria c = cat.getKey();
            List<Component> loreCat = new ArrayList<>();
            for (String t : quebrar(c.descricao(), 34)) loreCat.add(Texto.item("<gray>" + t));
            loreCat.add(Component.empty());
            loreCat.add(Texto.item(t("categoria-rodape", "<dark_gray>Módulos desta categoria →")));
            ItemStack vidroCat = item(VIDROS.get(c), Texto.item("{c}", "c", NucleoModulo.rotulo(c)), loreCat);

            List<Modulo> mods = cat.getValue();
            if (compacto) {
                if (pos >= ultimo) break;
                inventario.setItem(pos++, vidroCat);
                for (Modulo m : mods) {
                    if (pos >= ultimo) break;
                    inventario.setItem(pos, itemModulo(m, porModulo.get(m)));
                    modulos.put(pos++, m.id());
                }
                continue;
            }
            inventario.setItem(r * 9, vidroCat);
            for (int i = 0; i < mods.size(); i++) {
                if (i > 0 && i % POR_LINHA == 0) r++;
                int slot = r * 9 + 1 + (i % POR_LINHA);
                Modulo m = mods.get(i);
                inventario.setItem(slot, itemModulo(m, porModulo.get(m)));
                modulos.put(slot, m.id());
            }
            r++;
        }
        List<String> ajuda = new ArrayList<>(List.of(t("ajuda-lore", "<gray>Os módulos estão separados por categoria.\n<gray>Clique num módulo para ver no chat\n<gray>os comandos que <white>você</white> pode usar nele.").split("\n")));
        ajuda.add("");
        // nome do plugin, autor e copyright: fixos (só a palavra "feito por" e a frase dos direitos vêm do idioma)
        ajuda.add("<dark_gray>cpEssencial · " + t("feito-por", "feito por") + " zPorto");
        ajuda.add("<dark_gray>" + CpEssencial.copyright());
        rodape(linhas, t("ajuda-nome", "<#34C77B>Como usar"), ajuda);
    }

    private static ItemStack itemModulo(Modulo m, List<Object[]> cmds) {
        List<Component> lore = new ArrayList<>();
        lore.add(Texto.item(t("modulo-categoria", "<gray>Categoria: {c}"), "c", NucleoModulo.rotulo(m.categoria())));
        lore.add(Texto.item(cmds.size() == 1 ? t("modulo-um-comando", "<gray>1 comando") : t("modulo-comandos", "<gray>{n} comandos"), "n", cmds.size()));
        lore.add(Component.empty());
        int mostrar = Math.min(cmds.size(), 6);
        for (int j = 0; j < mostrar; j++) {
            lore.add(Texto.item("<dark_gray>▪ <#34C77B>/{comando}</#34C77B> {uso}", cmds.get(j)));
        }
        if (cmds.size() > mostrar) lore.add(Texto.item(t("modulo-mais", "<dark_gray>  e mais {n}…"), "n", cmds.size() - mostrar));
        lore.add(Component.empty());
        lore.add(Texto.item(t("modulo-clique", "<yellow>▶ Clique para ver os comandos no chat")));
        return item(icone(m), Texto.item("<#34C77B><bold>{nome}", "nome", m.nome()), lore);
    }

    /** Texto da visão nativa no idioma (idiomas/<idioma>.yml > nativo.<chave>). */
    private static String t(String chave, String padrao) {
        return br.com.cpessencial.core.Idioma.t("nativo." + chave, padrao);
    }

    /** Quebra um texto em linhas de até n caracteres (para a lore). */
    private static List<String> quebrar(String texto, int n) {
        List<String> l = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (String p : texto.split(" ")) {
            if (sb.length() > 0 && sb.length() + 1 + p.length() > n) {
                l.add(sb.toString());
                sb.setLength(0);
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        if (sb.length() > 0) l.add(sb.toString());
        return l;
    }

    private static Material icone(Modulo m) {
        return ICONES.getOrDefault(m.id(), Material.PAPER);
    }

    private void moldura(int linhas) {
        ItemStack vidro = item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < linhas * 9; i++) {
            int r = i / 9, c = i % 9;
            if (r == 0 || r == linhas - 1) inventario.setItem(i, vidro); // só em cima e embaixo: as laterais são para os módulos
        }
    }

    private void rodape(int linhas, String titulo, List<String> texto) {
        List<Component> lore = new ArrayList<>();
        for (String t : texto) lore.add(Texto.item(t));
        inventario.setItem((linhas - 1) * 9 + 4, item(Material.KNOWLEDGE_BOOK, Texto.item(titulo), lore));
    }

    private static ItemStack item(Material mat, Component nome, List<Component> lore) {
        ItemStack it = new ItemStack(mat);
        it.editMeta(meta -> {
            meta.displayName(nome);
            if (!lore.isEmpty()) meta.lore(lore);
        });
        return it;
    }

    @Override
    public Inventory getInventory() {
        return inventario;
    }
}
