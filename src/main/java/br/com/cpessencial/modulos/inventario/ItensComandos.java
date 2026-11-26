package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Comando;
import org.bukkit.configuration.ConfigurationSection;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parte do módulo de Inventário: comandos de itens para admins — dar itens (com a sintaxe completa do
 * Minecraft), encantar, renomear, lore, editar todas as propriedades do item da mão (/editaritem) e
 * tirar itens de jogadores. Opções em modulos/inventario.yml > configuracoes.itens.
 */
final class ItensComandos {

    // permissões (cpessencial.inventario.*)
    static final String P = "cpessencial.inventario.";
    static final String DAR = P + "dar";
    static final String ITEM = P + "item";
    static final String ENCANTAR = P + "encantar";
    static final String ENCANTAR_INSEGURO = P + "encantar.inseguro";
    static final String RENOMEAR = P + "renomear";
    static final String LORE = P + "lore";
    static final String EDITAR = P + "editaritem";
    static final String TIRAR = P + "tiraritem";
    static final String PROIBIDOS = P + "itens-proibidos";
    static final String SEM_LIMITE = P + "sem-limite";

    private final InventarioModulo mod;
    private final EditorItem editor;

    ItensComandos(InventarioModulo mod) {
        this.mod = mod;
        this.editor = new EditorItem(this);
    }

    CpEssencial plugin() {
        return mod.plugin();
    }

    /** Opções dos comandos de itens: inventario.yml > configuracoes.itens. */
    ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("itens");
        return s != null ? s : mod.conf().createSection("itens");
    }

    String bruto(String chave) {
        return mod.bruto(chave);
    }

    void msg(CommandSender para, String chave, Object... kv) {
        mod.msg(para, chave, kv);
    }

    private Comando comando(String id, String permissao, String uso, Comando.Executor executor, String... apelidos) {
        return mod.cmd(id, permissao, uso, executor, apelidos);
    }

    // ------------------------------------------------------------------ comandos

    void registrarComandos() {
        comando("dar", DAR, "<jogador|todos> <item> [quantidade]", this::dar, "dar", "give")
                .descricao("Dá um item a um jogador (ou a todos)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> comTodos(c.jogadores());
                    case 1 -> LeitorItem.materiais(c.arg(1));
                    case 2 -> List.of("1", "16", "64");
                    default -> List.of();
                });

        comando("item", ITEM, "<item> [quantidade]", this::item, "item", "i")
                .descricao("Pega um item para você")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> LeitorItem.materiais(c.arg(0));
                    case 1 -> List.of("1", "16", "64");
                    default -> List.of();
                });

        comando("encantar", ENCANTAR, "<encantamento|remover|lista> [nivel]", this::encantar, "encantar", "enchant")
                .descricao("Encanta o item da mão")
                .parte(null, "<encantamento> [nivel]", "Encanta o item da mão (sem nível: o máximo)")
                .parte(null, "remover <encantamento|todos>", "Tira um encantamento (ou todos) do item da mão")
                .parte(null, "lista", "Mostra os encantamentos que servem no item da mão")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> {
                        List<String> l = new ArrayList<>(List.of("remover", "lista"));
                        l.addAll(LeitorItem.nomesEncantamentos());
                        yield l;
                    }
                    case 1 -> {
                        if ("remover".equalsIgnoreCase(c.arg(0))) {
                            List<String> l = new ArrayList<>(List.of("todos"));
                            l.addAll(encantamentosDaMao(c.sender));
                            yield l;
                        }
                        Enchantment e = LeitorItem.encantamento(c.arg(0));
                        yield e == null ? List.of() : niveis(e.getMaxLevel());
                    }
                    default -> List.of();
                });

        comando("renomear", RENOMEAR, "<nome|limpar>", c -> {
            Player p = c.jogador();
            ItemStack it = mao(p);
            String nome = c.resto(0);
            if (nome.isBlank()) throw Falha.uso();
            if (nome.equalsIgnoreCase("limpar")) {
                it.editMeta(m -> m.displayName(null));
                guardar(p, it);
                c.msg("nome-removido");
                return;
            }
            it.editMeta(m -> m.displayName(Texto.item(nome)));
            guardar(p, it);
            c.msg("renomeado", "nome", Texto.fmt(nome));
        }, "renomear", "rename").descricao("Muda o nome do item da mão (aceita cores)")
                .sugestoes(c -> c.digitando() == 0 ? List.of("limpar") : List.of());

        comando("lore", LORE, "<adicionar|definir|inserir|remover|limpar> [linha] [texto]", this::lore, "lore")
                .descricao("Edita a descrição (lore) do item da mão")
                .parte(null, "adicionar <texto>", "Adiciona linhas no fim (use | para várias)")
                .parte(null, "definir <linha> <texto>", "Troca o texto de uma linha")
                .parte(null, "inserir <linha> <texto>", "Insere uma linha nessa posição")
                .parte(null, "remover <linha>", "Apaga uma linha")
                .parte(null, "limpar", "Apaga toda a lore")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("adicionar", "definir", "inserir", "remover", "limpar");
                    case 1 -> switch (c.arg(0).toLowerCase(Locale.ROOT)) {
                        case "definir", "inserir", "remover" -> linhasDaLore(c.sender);
                        default -> List.of();
                    };
                    default -> List.of();
                });

        comando("editaritem", EDITAR, "<propriedade> [valor]", editor::executar, "editaritem", "itemedit", "ie")
                .descricao("Edita qualquer propriedade do item da mão")
                .sugestoes(editor::sugerir);

        comando("tiraritem", TIRAR, "<jogador> <item> [quantidade]", this::tirar, "tiraritem", "removeritem")
                .descricao("Tira itens do inventário de um jogador")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> c.jogadores();
                    case 1 -> {
                        Player alvo = Bukkit.getPlayerExact(c.arg(0));
                        yield alvo == null ? LeitorItem.materiais(c.arg(1)) : materiaisDe(alvo.getInventory());
                    }
                    case 2 -> List.of("1", "64");
                    default -> List.of();
                });
    }

    // ------------------------------------------------------------------ dar e pegar

    private void dar(Ctx c) {
        String quem = c.argObrigatorio(0);
        if (c.n() < 2) throw Falha.uso();
        Pedido pedido = pedido(c, 1);
        if (quem.equalsIgnoreCase("todos") || quem.equals("*")) {
            Collection<? extends Player> todos = Bukkit.getOnlinePlayers();
            for (Player p : todos) entregarComAviso(c.sender, p, pedido);
            c.msg("dar-todos", "quantidade", pedido.quantidade, "item", LeitorItem.nome(pedido.item), "jogadores", todos.size());
            return;
        }
        Player alvo = c.online(0);
        int caiu = entregarComAviso(c.sender, alvo, pedido);
        c.msg("dar-feito", "quantidade", pedido.quantidade, "item", LeitorItem.nome(pedido.item), "jogador", alvo.getName());
        if (caiu > 0) c.msg("sobrou-no-chao", "quantidade", caiu, "jogador", alvo.getName());
    }

    private void item(Ctx c) {
        Player p = c.jogador();
        if (c.n() < 1) throw Falha.uso();
        Pedido pedido = pedido(c, 0);
        int caiu = entregar(p, pedido.item, pedido.quantidade);
        c.msg("item-pegou", "quantidade", pedido.quantidade, "item", LeitorItem.nome(pedido.item));
        if (caiu > 0) c.msg("sobrou-no-chao", "quantidade", caiu, "jogador", p.getName());
    }

    /** O item e a quantidade pedidos (o último argumento é a quantidade, se for um número). */
    private record Pedido(ItemStack item, int quantidade) {}

    private Pedido pedido(Ctx c, int inicio) {
        int fim = c.n();
        int quantidade = 1;
        if (fim - inicio >= 2 && c.arg(fim - 1).matches("[0-9]{1,7}")) {
            quantidade = Integer.parseInt(c.arg(fim - 1));
            fim--;
        }
        String texto = String.join(" ", java.util.Arrays.copyOfRange(c.args, inicio, fim));
        boolean componentes = conf().getBoolean("permitir-componentes", true);
        if (LeitorItem.temComponentes(texto) && !componentes) throw Falha.msg("componentes-desligados");
        ItemStack it = LeitorItem.item(texto, componentes);
        if (it == null) throw Falha.msg("item-invalido", "item", texto);
        if (proibido(it.getType()) && !c.tem(PROIBIDOS)) throw Falha.msg("item-proibido", "item", it.getType().getKey().getKey());
        int maximo = Math.max(1, conf().getInt("quantidade-maxima", 2304));
        if (quantidade < 1 || (quantidade > maximo && !c.tem(SEM_LIMITE))) throw Falha.msg("quantidade-invalida", "maximo", maximo);
        return new Pedido(it, quantidade);
    }

    private boolean proibido(Material m) {
        String nome = m.getKey().getKey();
        for (String s : conf().getStringList("itens-proibidos")) {
            String n = s.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
            if (n.equals(nome)) return true;
        }
        return false;
    }

    private int entregarComAviso(CommandSender autor, Player alvo, Pedido pedido) {
        int caiu = entregar(alvo, pedido.item, pedido.quantidade);
        if (alvo != autor && conf().getBoolean("avisar-quem-recebe", true)) {
            msg(alvo, "item-recebido", "quantidade", pedido.quantidade, "item", LeitorItem.nome(pedido.item), "autor", autor.getName());
        }
        return caiu;
    }

    /**
     * Coloca a quantidade no inventário, em montes do tamanho máximo do item. O que não couber cai no
     * chão (inventario.yml > itens.soltar-no-chao-se-cheio) ou é descartado. Retorna quantos não couberam.
     */
    int entregar(Player p, ItemStack modelo, int quantidade) {
        int monte = Math.max(1, modelo.getMaxStackSize());
        int resto = quantidade, sobrou = 0;
        boolean soltar = conf().getBoolean("soltar-no-chao-se-cheio", true);
        while (resto > 0) {
            ItemStack parte = modelo.clone();
            parte.setAmount(Math.min(monte, resto));
            resto -= parte.getAmount();
            for (ItemStack fora : p.getInventory().addItem(parte).values()) {
                sobrou += fora.getAmount();
                if (soltar) p.getWorld().dropItemNaturally(p.getLocation(), fora);
            }
        }
        return sobrou;
    }

    // ------------------------------------------------------------------ tirar

    private void tirar(Ctx c) {
        Player alvo = c.online(0);
        if (c.n() < 2) throw Falha.uso();
        int fim = c.n();
        int quantidade = Integer.MAX_VALUE;
        if (fim >= 3 && c.arg(fim - 1).matches("[0-9]{1,7}")) {
            quantidade = Math.max(1, Integer.parseInt(c.arg(fim - 1)));
            fim--;
        }
        String texto = String.join(" ", java.util.Arrays.copyOfRange(c.args, 1, fim));
        boolean exato = LeitorItem.temComponentes(texto);
        ItemStack modelo = LeitorItem.item(texto, true);
        if (modelo == null) throw Falha.msg("item-invalido", "item", texto);

        PlayerInventory inv = alvo.getInventory();
        ItemStack[] conteudo = inv.getContents();
        int tirados = 0;
        for (int i = 0; i < conteudo.length && tirados < quantidade; i++) {
            ItemStack it = conteudo[i];
            if (it == null || it.getType() != modelo.getType()) continue;
            if (exato && !it.isSimilar(modelo)) continue; // com componentes: só os iguais
            int tirar = Math.min(it.getAmount(), quantidade - tirados);
            tirados += tirar;
            if (tirar >= it.getAmount()) conteudo[i] = null;
            else it.setAmount(it.getAmount() - tirar);
        }
        if (tirados == 0) throw Falha.msg("tirou-nada", "jogador", alvo.getName(), "item", LeitorItem.nome(modelo));
        inv.setContents(conteudo);
        c.msg("tirou", "quantidade", tirados, "item", LeitorItem.nome(modelo), "jogador", alvo.getName());
    }

    private static List<String> materiaisDe(PlayerInventory inv) {
        List<String> l = new ArrayList<>();
        for (ItemStack it : inv.getContents()) {
            if (it == null) continue;
            String n = it.getType().getKey().getKey();
            if (!l.contains(n)) l.add(n);
        }
        return l;
    }

    // ------------------------------------------------------------------ encantar

    private void encantar(Ctx c) {
        Player p = c.jogador();
        String primeiro = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        ItemStack it = mao(p);
        switch (primeiro) {
            case "lista" -> {
                List<String> l = new ArrayList<>();
                for (String n : LeitorItem.nomesEncantamentos()) {
                    Enchantment e = LeitorItem.encantamento(n);
                    if (e != null && LeitorItem.chave(e).equals(n) && serve(e, it)) l.add(n + " " + e.getMaxLevel());
                }
                if (l.isEmpty()) throw Falha.msg("encantamentos-nenhum-serve", "item", LeitorItem.nome(it));
                c.msg("encantamentos-lista", "item", LeitorItem.nome(it), "quantidade", l.size(), "lista", String.join(", ", l));
            }
            case "remover" -> {
                String qual = c.argObrigatorio(1, "remover <encantamento|todos>");
                Map<Enchantment, Integer> atuais = encantamentos(it);
                if (atuais.isEmpty()) throw Falha.msg("encantamentos-nenhum", "item", LeitorItem.nome(it));
                if (qual.equalsIgnoreCase("todos")) {
                    it.editMeta(m -> {
                        if (m instanceof EnchantmentStorageMeta lm) new ArrayList<>(lm.getStoredEnchants().keySet()).forEach(lm::removeStoredEnchant);
                        else m.removeEnchantments();
                    });
                    guardar(p, it);
                    c.msg("encantamentos-removidos", "quantidade", atuais.size());
                    return;
                }
                Enchantment e = LeitorItem.encantamento(qual);
                if (e == null) throw Falha.msg("encantamento-invalido", "encantamento", qual);
                if (!atuais.containsKey(e)) throw Falha.msg("encantamento-nao-tem", "encantamento", LeitorItem.chave(e));
                it.editMeta(m -> {
                    if (m instanceof EnchantmentStorageMeta lm) lm.removeStoredEnchant(e);
                    else m.removeEnchant(e);
                });
                guardar(p, it);
                c.msg("encantamento-removido", "encantamento", LeitorItem.chave(e));
            }
            default -> {
                Enchantment e = LeitorItem.encantamento(primeiro);
                if (e == null) throw Falha.msg("encantamento-invalido", "encantamento", primeiro);
                int nivel = c.arg(1) != null ? c.inteiro(1) : e.getMaxLevel();
                int teto = Math.clamp(conf().getInt("nivel-maximo-inseguro", 255), 1, 255);
                if (nivel < 1 || nivel > teto) throw Falha.msg("encantamento-nivel-invalido", "maximo", teto);
                boolean inseguro = c.tem(ENCANTAR_INSEGURO);
                if (!inseguro) {
                    if (!serve(e, it)) throw Falha.msg("encantamento-nao-serve", "encantamento", LeitorItem.chave(e), "item", LeitorItem.nome(it));
                    if (nivel > e.getMaxLevel()) throw Falha.msg("encantamento-nivel-alto", "encantamento", LeitorItem.chave(e), "maximo", e.getMaxLevel());
                    for (Enchantment outro : encantamentos(it).keySet()) {
                        if (!outro.equals(e) && outro.conflictsWith(e)) {
                            throw Falha.msg("encantamento-conflito", "encantamento", LeitorItem.chave(e), "outro", LeitorItem.chave(outro));
                        }
                    }
                }
                // livro comum vira livro encantado (o encantamento fica guardado nele)
                if (it.getType() == Material.BOOK) it = it.withType(Material.ENCHANTED_BOOK);
                final ItemStack alvo = it;
                alvo.editMeta(m -> {
                    if (m instanceof EnchantmentStorageMeta lm) lm.addStoredEnchant(e, nivel, true);
                    else m.addEnchant(e, nivel, true);
                });
                guardar(p, alvo);
                c.msg("encantado", "encantamento", LeitorItem.chave(e), "nivel", nivel, "item", LeitorItem.nome(alvo));
            }
        }
    }

    /** O encantamento pode ir neste item? (livros aceitam qualquer um) */
    private static boolean serve(Enchantment e, ItemStack it) {
        Material t = it.getType();
        return t == Material.BOOK || t == Material.ENCHANTED_BOOK || e.canEnchantItem(it);
    }

    static Map<Enchantment, Integer> encantamentos(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        if (m instanceof EnchantmentStorageMeta lm) return lm.getStoredEnchants();
        return m == null ? Map.of() : m.getEnchants();
    }

    private static List<String> encantamentosDaMao(CommandSender s) {
        if (!(s instanceof Player p)) return List.of();
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir()) return List.of();
        return encantamentos(it).keySet().stream().map(LeitorItem::chave).toList();
    }

    private static List<String> niveis(int max) {
        List<String> l = new ArrayList<>();
        for (int i = 1; i <= Math.max(1, max); i++) l.add(String.valueOf(i));
        return l;
    }

    // ------------------------------------------------------------------ lore

    private void lore(Ctx c) {
        Player p = c.jogador();
        ItemStack it = mao(p);
        String acao = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        ItemMeta meta = it.getItemMeta();
        if (meta.hasLore() && meta.lore() != null) lore.addAll(meta.lore());
        switch (acao) {
            case "adicionar" -> {
                String texto = c.resto(1);
                if (texto.isBlank()) throw Falha.uso("adicionar <texto>");
                for (String l : texto.split("\\|", -1)) lore.add(Texto.item(l));
                c.msg("lore-adicionada", "quantidade", texto.split("\\|", -1).length);
            }
            case "definir", "inserir" -> {
                String uso = acao + " <linha> <texto>";
                int linha = c.inteiro(1, uso);
                String texto = c.resto(2);
                if (texto.isBlank()) throw Falha.uso(uso);
                int max = acao.equals("inserir") ? lore.size() + 1 : lore.size();
                if (linha < 1 || linha > max) throw Falha.msg("lore-linha-invalida", "linha", linha, "total", lore.size());
                if (acao.equals("definir")) lore.set(linha - 1, Texto.item(texto));
                else lore.add(linha - 1, Texto.item(texto));
                c.msg(acao.equals("definir") ? "lore-definida" : "lore-inserida", "linha", linha);
            }
            case "remover" -> {
                int linha = c.inteiro(1, "remover <linha>");
                if (linha < 1 || linha > lore.size()) throw Falha.msg("lore-linha-invalida", "linha", linha, "total", lore.size());
                lore.remove(linha - 1);
                c.msg("lore-removida", "linha", linha);
            }
            case "limpar" -> {
                lore.clear();
                c.msg("lore-limpa");
            }
            default -> throw Falha.uso();
        }
        meta.lore(lore.isEmpty() ? null : lore);
        it.setItemMeta(meta);
        guardar(p, it);
    }

    private static List<String> linhasDaLore(CommandSender s) {
        if (!(s instanceof Player p)) return List.of();
        ItemMeta m = p.getInventory().getItemInMainHand().getItemMeta();
        if (m == null || !m.hasLore() || m.lore() == null) return List.of("1");
        List<String> l = new ArrayList<>();
        for (int i = 1; i <= m.lore().size() + 1; i++) l.add(String.valueOf(i));
        return l;
    }

    // ------------------------------------------------------------------ utilidades

    /** Item da mão principal (exige que tenha um). */
    static ItemStack mao(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir()) throw Falha.msg("mao-vazia");
        return it;
    }

    /** Devolve o item editado para a mão (garante que a alteração vale). */
    static void guardar(Player p, ItemStack it) {
        p.getInventory().setItemInMainHand(it);
    }

    private static List<String> comTodos(List<String> jogadores) {
        List<String> l = new ArrayList<>(jogadores);
        l.add("todos");
        return l;
    }
}
