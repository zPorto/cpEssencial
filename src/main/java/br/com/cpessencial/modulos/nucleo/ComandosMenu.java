package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Categoria;
import br.com.cpessencial.core.LayoutMenu;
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
            Map.entry("eventos", Material.BELL),
            Map.entry("warps", Material.COMPASS),
            Map.entry("punicoes", Material.BARRIER),
            Map.entry("inventario", Material.CHEST),
            Map.entry("playtime", Material.CLOCK),
            Map.entry("aliases", Material.NAME_TAG),
            Map.entry("cluster", Material.DIAMOND_PICKAXE),
            Map.entry("gestao", Material.SPYGLASS),
            Map.entry("vitrine", Material.PAINTING),
            Map.entry("entidades", Material.SPAWNER),
            Map.entry("spawn", Material.BEACON),
            Map.entry("cadeia", Material.IRON_BARS),
            Map.entry("nick", Material.OAK_SIGN),
            Map.entry("tutorial", Material.BOOK),
            Map.entry("kits", Material.LIME_SHULKER_BOX),
            Map.entry("autenticacao", Material.TRIPWIRE_HOOK),
            Map.entry("nucleo", Material.NETHER_STAR));

    /** Vidro colorido de cada categoria (fixo). */
    private static final Map<Categoria, Material> VIDROS = Map.of(
            Categoria.JOGADOR, Material.LIME_STAINED_GLASS_PANE,
            Categoria.MUNDO, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
            Categoria.MODERACAO, Material.RED_STAINED_GLASS_PANE,
            Categoria.SERVIDOR, Material.ORANGE_STAINED_GLASS_PANE,
            Categoria.IDENTIDADE, Material.MAGENTA_STAINED_GLASS_PANE);

    private final Inventory inventario;
    final Map<Integer, String> modulos = new HashMap<>();
    /** Slot da seta -> página para onde ela leva. */
    final Map<Integer, Integer> setas = new HashMap<>();
    final int pagina;

    ComandosMenu(Map<Modulo, List<Object[]>> porModulo) {
        this(porModulo, 0);
    }

    /**
     * Uma linha por categoria (o vidro da categoria e os módulos dela ao lado), organizada pelo core/LayoutMenu:
     * o build confere essa organização para qualquer quantidade de módulos (ferramentas/VerificarMenus.java).
     */
    ComandosMenu(Map<Modulo, List<Object[]>> porModulo, int paginaPedida) {
        // agrupa (porModulo já vem ordenado por categoria)
        Map<Categoria, List<Modulo>> porCategoria = new LinkedHashMap<>();
        for (Modulo m : porModulo.keySet()) porCategoria.computeIfAbsent(m.categoria(), k -> new ArrayList<>()).add(m);
        List<Categoria> cats = new ArrayList<>(porCategoria.keySet());
        List<Integer> tamanhos = new ArrayList<>();
        for (Categoria c : cats) tamanhos.add(porCategoria.get(c).size());
        List<LayoutMenu.Pagina> paginas = LayoutMenu.organizar(tamanhos);
        this.pagina = Math.clamp(paginaPedida, 0, paginas.size() - 1);
        LayoutMenu.Pagina pg = paginas.get(pagina);
        int linhas = pg.linhas();

        int total = porModulo.values().stream().mapToInt(Modulo::comandosDistintos).sum();
        String titulo = paginas.size() > 1
                ? t("menu-titulo-paginas", "<dark_gray>Seus comandos <gray>({total}) <dark_gray>· {pagina}/{paginas}")
                : t("menu-titulo", "<dark_gray>Seus comandos <gray>({total})");
        inventario = Bukkit.createInventory(this, linhas * 9, Texto.componente(titulo, "total", total, "pagina", pagina + 1, "paginas", paginas.size()));
        moldura(linhas, pg.molduraEmCima());

        for (LayoutMenu.Posicao pos : pg.posicoes()) {
            Categoria c = cats.get(pos.grupo());
            if (pos.item() < 0) {
                List<Component> loreCat = new ArrayList<>();
                for (String t : quebrar(c.descricao(), 34)) loreCat.add(Texto.item("<gray>" + t));
                loreCat.add(Component.empty());
                loreCat.add(Texto.item(t("categoria-rodape", "<dark_gray>Módulos desta categoria →")));
                inventario.setItem(pos.slot(), item(VIDROS.getOrDefault(c, Material.WHITE_STAINED_GLASS_PANE), Texto.item("{c}", "c", NucleoModulo.rotulo(c)), loreCat));
                continue;
            }
            Modulo m = porCategoria.get(c).get(pos.item());
            inventario.setItem(pos.slot(), itemModulo(m, porModulo.get(m)));
            modulos.put(pos.slot(), m.id());
        }
        if (pg.anterior() >= 0) {
            inventario.setItem(pg.anterior(), item(Material.ARROW, Texto.item(t("menu-anterior", "<yellow>« Página anterior")), List.of()));
            setas.put(pg.anterior(), pagina - 1);
        }
        if (pg.proxima() >= 0) {
            inventario.setItem(pg.proxima(), item(Material.ARROW, Texto.item(t("menu-proxima", "<yellow>Próxima página »")), List.of()));
            setas.put(pg.proxima(), pagina + 1);
        }
        List<String> ajuda = new ArrayList<>(List.of(t("ajuda-lore", "<gray>Os módulos estão separados por categoria.\n<gray>Clique num módulo para ver no chat\n<gray>os comandos que <white>você</white> pode usar nele.").split("\n")));
        ajuda.add("");
        // nome do plugin, autor e copyright: fixos (só a palavra "feito por" e a frase dos direitos vêm do idioma)
        ajuda.add("<dark_gray>cpEssencial · " + t("feito-por", "feito por") + " zPorto");
        ajuda.add("<dark_gray>" + CpEssencial.copyright());
        rodape(pg.rodape(), t("ajuda-nome", "<#34C77B>Como usar"), ajuda);
    }

    /**
     * Itens prontos de cada módulo (o menu tem ~20 itens de ~10 linhas cada): a chave é o módulo, o nome no idioma e
     * os comandos mostrados (que mudam com as permissões). Esvaziado ao recarregar o plugin (textos podem ter mudado).
     */
    private static final Map<String, ItemStack> PRONTOS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void limparCache() {
        PRONTOS.clear();
    }

    /** Deixa pronto (no cache) o item de um módulo com estes comandos. */
    static void preparar(Modulo m, List<Object[]> cmds) {
        itemModulo(m, cmds);
    }

    private static String valor(Object[] kv, String chave) {
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (chave.equals(kv[i])) return kv[i + 1] instanceof Texto.Formatado f ? f.texto() : String.valueOf(kv[i + 1]);
        }
        return "";
    }

    private static ItemStack itemModulo(Modulo m, List<Object[]> cmds) {
        StringBuilder k = new StringBuilder(m.id()).append('\n').append(m.nome()).append('\n').append(cmds.size());
        for (int j = 0; j < Math.min(cmds.size(), 6); j++) k.append('\n').append(valor(cmds.get(j), "comando")).append(' ').append(valor(cmds.get(j), "uso"));
        String chave = k.toString();
        ItemStack pronto = PRONTOS.get(chave);
        if (pronto != null) return pronto.clone();
        ItemStack novo = montarItemModulo(m, cmds);
        if (PRONTOS.size() >= 512) PRONTOS.clear();
        PRONTOS.put(chave, novo.clone());
        return novo;
    }

    private static ItemStack montarItemModulo(Modulo m, List<Object[]> cmds) {
        List<Component> lore = new ArrayList<>();
        lore.add(Texto.item(t("modulo-categoria", "<gray>Categoria: {c}"), "c", NucleoModulo.rotulo(m.categoria())));
        int distintos = Modulo.comandosDistintos(cmds);
        lore.add(Texto.item(distintos == 1 ? t("modulo-um-comando", "<gray>1 comando") : t("modulo-comandos", "<gray>{n} comandos"), "n", distintos));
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

    /** Vidro na linha de baixo (rodapé) e, se o layout pedir, na de cima: as laterais são para os módulos. */
    private void moldura(int linhas, boolean emCima) {
        ItemStack vidro = item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < linhas * 9; i++) {
            int r = i / 9;
            if ((emCima && r == 0) || r == linhas - 1) inventario.setItem(i, vidro);
        }
    }

    private void rodape(int slot, String titulo, List<String> texto) {
        List<Component> lore = new ArrayList<>();
        for (String t : texto) lore.add(Texto.item(t));
        inventario.setItem(slot, item(Material.KNOWLEDGE_BOOK, Texto.item(titulo), lore));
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
