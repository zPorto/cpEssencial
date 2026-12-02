package br.com.cpessencial.modulos.kits;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Kits: conjuntos de itens que os jogadores pegam com /kit (ou pelo menu /kits), com tempo de espera,
 * uso único e permissão própria (cpessencial.kits.kit.&lt;nome&gt;). Admins criam e editam os itens num
 * menu (/criarkit, /editarkit): o que for colocado no menu vira o kit, exatamente como está.
 * Dados: dados/kits.yml (kits) e dados/kits-usos.yml (quando cada jogador pegou cada kit).
 */
public final class KitsModulo extends Modulo {

    // ---- permissões (prefixo do plugin)
    private static final String R = "cpessencial.kits.";
    public static final String USAR = R + "usar";
    /** Permissão padrão de cada kit: cpessencial.kits.kit.&lt;nome&gt; (e cpessencial.kits.kit.* para todos). */
    public static final String KIT = R + "kit.";
    public static final String TODOS_OS_KITS = KIT + "*";
    public static final String DAR = R + "dar";
    public static final String CRIAR = R + "criar";
    public static final String EDITAR = R + "editar";
    public static final String DELETAR = R + "deletar";
    public static final String BYPASS_ESPERA = R + "bypass.espera";

    private static final String NOME_VALIDO = "[a-z0-9_-]{1,32}";
    private static final int POR_PAGINA = 28;

    private final Map<String, Kit> kits = new TreeMap<>();
    /** Kit em edição -> editor aberto (um admin por vez em cada kit). */
    private final Map<String, KitEditor> emEdicao = new HashMap<>();
    private ConfigArquivo dados;
    private ConfigArquivo usos;

    public KitsModulo(CpEssencial plugin) {
        super(plugin, "kits", "Kits");
    }

    // ------------------------------------------------------------------ ciclo de vida e dados

    @Override
    protected void aoAtivar() {
        aquecerConversor();
        boolean primeiraVez = !new File(plugin.getDataFolder(), "dados/kits.yml").exists();
        dados = new ConfigArquivo(plugin, "dados/kits.yml", false);
        usos = new ConfigArquivo(plugin, "dados/kits-usos.yml", false);
        carregar();
        if (primeiraVez && conf().getBoolean("criar-kit-de-exemplo", true)) criarExemplo();
    }

    /**
     * O primeiro item lido de um kit faz o Paper preparar o conversor de dados dele (~200 ms, uma vez só, na thread
     * principal). Isso é adiantado numa thread à parte ao ligar o módulo; se a classe não existir (outra versão), nada muda.
     */
    private static void aquecerConversor() {
        Thread t = new Thread(() -> {
            try {
                Class.forName("ca.spottedleaf.dataconverter.minecraft.datatypes.MCTypeRegistry", true,
                        Bukkit.getServer().getClass().getClassLoader());
            } catch (Throwable ignorado) {
                // versão sem esse conversor: o primeiro kit lido prepara o que precisar
            }
        }, "cpEssencial-kits-aquecer");
        t.setDaemon(true);
        t.start();
    }

    @Override
    protected void aoDesativar() {
        // servidor desligando: salva e fecha os editores abertos
        for (KitEditor ed : new ArrayList<>(emEdicao.values())) {
            Player p = Bukkit.getPlayer(ed.admin);
            if (p != null && p.getOpenInventory().getTopInventory().getHolder(false) == ed) p.closeInventory();
            else finalizarEditor(ed, null);
        }
        emEdicao.clear();
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null || !ativo()) return;
        dados.recarregar();
        usos.recarregar();
        carregar();
    }

    private void carregar() {
        kits.clear();
        ConfigurationSection s = dados.yaml().getConfigurationSection("kits");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection ks = s.getConfigurationSection(k);
            if (ks != null) kits.put(k.toLowerCase(Locale.ROOT), Kit.carregar(k.toLowerCase(Locale.ROOT), ks, plugin.getLogger()));
        }
    }

    private void salvarKits() {
        dados.yaml().set("kits", null);
        ConfigurationSection s = dados.yaml().createSection("kits");
        for (Kit k : kits.values()) k.salvar(s.createSection(k.nome));
        dados.salvar();
    }

    /** Kit "inicial" de exemplo (ferramentas de pedra e pão), criado só na primeira vez. */
    private void criarExemplo() {
        Kit k = new Kit("inicial");
        k.exibicao = "<primaria>Inicial";
        k.icone = Material.STONE_PICKAXE;
        k.descricao = new ArrayList<>(List.of("<normal>Ferramentas de pedra e comida", "<normal>para começar."));
        k.espera = 86400;
        for (Material m : List.of(Material.STONE_SWORD, Material.STONE_PICKAXE, Material.STONE_AXE, Material.STONE_SHOVEL)) k.itens.add(new ItemStack(m));
        k.itens.add(new ItemStack(Material.BREAD, 16));
        kits.put(k.nome, k);
        salvarKits();
    }

    // ------------------------------------------------------------------ regras

    private Kit kit(String nome) {
        Kit k = nome == null ? null : kits.get(nome.toLowerCase(Locale.ROOT));
        if (k == null) throw Falha.msg("kit-nao-existe", "kit", nome);
        return k;
    }

    boolean temPermissao(Player p, Kit k) {
        String perm = k.permissao();
        return perm.isEmpty() || p.hasPermission(perm) || p.hasPermission(TODOS_OS_KITS);
    }

    private String caminhoUso(UUID id, Kit k) {
        return id + "." + k.nome;
    }

    private boolean jaUsou(UUID id, Kit k) {
        return usos.yaml().contains(caminhoUso(id, k));
    }

    /** Segundos que faltam para o jogador poder pegar o kit de novo (0 = pode). */
    private long restante(UUID id, Kit k) {
        if (k.espera <= 0) return 0;
        long ultimo = usos.yaml().getLong(caminhoUso(id, k), 0);
        if (ultimo <= 0) return 0;
        long ms = ultimo + k.espera * 1000 - System.currentTimeMillis();
        return ms <= 0 ? 0 : (ms + 999) / 1000;
    }

    private void registrarUso(UUID id, String nome, Kit k) {
        usos.yaml().set(caminhoUso(id, k), System.currentTimeMillis());
        usos.yaml().set(id + ".nome", nome);
        usos.salvar();
    }

    /** O jogador pega o kit (confere permissão, uso único e espera). Lança Falha se não puder. */
    private void pegar(Player p, Kit k) {
        if (!temPermissao(p, k)) throw Falha.msg("kit-sem-permissao", "kit", Texto.fmt(k.exibicao));
        if (k.usoUnico && jaUsou(p.getUniqueId(), k)) throw Falha.msg("kit-ja-usado", "kit", Texto.fmt(k.exibicao));
        long r = restante(p.getUniqueId(), k);
        if (r > 0 && !p.hasPermission(BYPASS_ESPERA)) {
            throw Falha.msg("kit-em-espera", "kit", Texto.fmt(k.exibicao), "tempo", Tempo.formatar(r));
        }
        entregar(p, k);
        registrarUso(p.getUniqueId(), p.getName(), k);
        msg(p, "kit-recebido", "kit", Texto.fmt(k.exibicao), "itens", k.itens.size());
    }

    /** Coloca os itens no inventário (sem conferir regras). Lança Falha se não couber e a opção for "recusar". */
    private void entregar(Player p, Kit k) {
        if (k.itens.isEmpty()) throw Falha.msg("kit-vazio", "kit", Texto.fmt(k.exibicao));
        boolean recusar = "recusar".equalsIgnoreCase(conf().getString("inventario-cheio", "soltar"));
        if (recusar && !cabe(p, k)) throw Falha.msg("kit-inventario-cheio", "kit", Texto.fmt(k.exibicao));
        Map<Integer, ItemStack> sobra = p.getInventory().addItem(k.copias().toArray(new ItemStack[0]));
        for (ItemStack it : sobra.values()) p.getWorld().dropItemNaturally(p.getLocation(), it);
        if (!sobra.isEmpty()) msg(p, "kit-itens-no-chao");
        String som = conf().getString("som-ao-receber", "");
        if (som != null && !som.isBlank()) p.playSound(p.getLocation(), som, 1f, 1f);
    }

    /** Simula a entrega numa cópia do inventário para ver se tudo cabe. */
    private boolean cabe(Player p, Kit k) {
        ItemStack[] conteudo = p.getInventory().getStorageContents();
        Inventory teste = Bukkit.createInventory(null, 36);
        for (int i = 0; i < conteudo.length && i < 36; i++) if (conteudo[i] != null) teste.setItem(i, conteudo[i].clone());
        return teste.addItem(k.copias().toArray(new ItemStack[0])).isEmpty();
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        comando("kit", USAR, "[kit] [jogador]", c -> {
            if (c.n() == 0) {
                if (c.ehJogador()) abrirMenu(c.jogador(), 0);
                else listar(c);
                return;
            }
            Kit k = kit(c.arg(0));
            if (c.arg(1) != null) {
                c.permissao(DAR);
                Player alvo = c.online(1);
                entregar(alvo, k);
                msg(alvo, "kit-recebido", "kit", Texto.fmt(k.exibicao), "itens", k.itens.size());
                if (alvo != c.sender) c.msg("kit-dado", "kit", Texto.fmt(k.exibicao), "jogador", alvo.getName());
                return;
            }
            pegar(c.jogador(), k);
        }, "kit").descricao("Pega um kit (sem nome abre o menu)")
                .parte(null, "[kit]", "Pega um kit (sem nome abre o menu de kits)")
                .parte(DAR, "<kit> <jogador>", "Dá um kit a outro jogador (sem conferir espera nem permissão)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> nomesVisiveis(c);
                    case 1 -> c.tem(DAR) ? c.jogadores() : List.of();
                    default -> List.of();
                });

        comando("kits", USAR, "[página]", c -> {
            if (!c.ehJogador()) {
                listar(c);
                return;
            }
            abrirMenu(c.jogador(), c.arg(0) != null ? c.inteiro(0) - 1 : 0);
        }, "kits").descricao("Abre o menu de kits");

        comando("criarkit", CRIAR, "<nome>", c -> {
            Player p = c.jogador();
            String nome = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            if (!nome.matches(NOME_VALIDO)) throw Falha.msg("kit-nome-invalido", "kit", nome);
            if (kits.containsKey(nome)) throw Falha.msg("kit-ja-existe", "kit", nome);
            Kit k = new Kit(nome);
            k.exibicao = conf().getString("padrao.exibicao", "<primaria>{nome}").replace("{nome}", capitalizar(nome));
            k.icone = Menu.material(conf().getString("padrao.icone", "CHEST"), Material.CHEST);
            Duration d = Tempo.ler(conf().getString("padrao.espera", "0"));
            k.espera = d == null ? 0 : d.getSeconds();
            kits.put(nome, k);
            salvarKits();
            c.msg("kit-criado", "kit", nome, "permissao", k.permissao());
            abrirEditor(p, k);
        }, "criarkit", "createkit").descricao("Cria um kit e abre o editor de itens");

        comando("editarkit", EDITAR, "<kit> [itens|nome|descricao|icone|espera|uso-unico|permissao|renomear|info|zerar] [valor]",
                this::editar, "editarkit", "editkit").descricao("Edita um kit (sem campo: abre o editor de itens)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> new ArrayList<>(kits.keySet());
                    case 1 -> List.of("itens", "nome", "descricao", "icone", "espera", "uso-unico", "permissao", "renomear", "info", "zerar");
                    case 2 -> switch (c.arg(1).toLowerCase(Locale.ROOT)) {
                        case "uso-unico" -> List.of("sim", "nao");
                        case "icone" -> List.of("mao");
                        case "descricao" -> List.of("limpar");
                        case "espera" -> List.of("0", "30m", "12h", "1d", "7d");
                        case "permissao" -> List.of("padrao", "nenhuma", "vip");
                        case "zerar" -> c.jogadores();
                        default -> List.of();
                    };
                    default -> List.of();
                });

        comando("delkit", DELETAR, "<kit>", c -> {
            Kit k = kit(c.argObrigatorio(0));
            if (emEdicao.containsKey(k.nome)) throw Falha.msg("kit-em-edicao", "kit", k.nome);
            kits.remove(k.nome);
            salvarKits();
            c.msg("kit-deletado", "kit", k.nome);
        }, "delkit", "deletarkit").descricao("Apaga um kit")
                .sugestoes(c -> c.digitando() == 0 ? new ArrayList<>(kits.keySet()) : List.of());
    }

    private void editar(Ctx c) {
        Kit k = kit(c.argObrigatorio(0));
        String campo = c.arg(1) == null ? "itens" : c.arg(1).toLowerCase(Locale.ROOT);
        String valor = c.resto(2).trim();
        if (!campo.equals("info") && emEdicao.containsKey(k.nome)) throw Falha.msg("kit-em-edicao", "kit", k.nome);
        switch (campo) {
            case "itens" -> {
                abrirEditor(c.jogador(), k);
                return;
            }
            case "nome" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> nome <texto>");
                k.exibicao = valor;
            }
            case "descricao" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> descricao <texto|limpar>");
                k.descricao = valor.equalsIgnoreCase("limpar") ? new ArrayList<>() : new ArrayList<>(Arrays.asList(valor.split("\\|")));
            }
            case "icone" -> {
                Material m;
                if (valor.isEmpty() || valor.equalsIgnoreCase("mao")) {
                    ItemStack mao = c.jogador().getInventory().getItemInMainHand();
                    if (mao.getType().isAir()) throw Falha.msg("kit-icone-mao-vazia");
                    m = mao.getType();
                } else {
                    m = Menu.material(valor, null);
                    if (m == null) throw Falha.msg("kit-icone-invalido", "valor", valor);
                }
                k.icone = m;
            }
            case "espera" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> espera <tempo|0>");
                if (valor.equals("0")) k.espera = 0;
                else {
                    Duration d = Tempo.ler(valor);
                    if (d == null) throw Falha.msg("tempo-invalido", "valor", valor);
                    k.espera = d.getSeconds();
                }
            }
            case "uso-unico" -> {
                String v = valor.toLowerCase(Locale.ROOT);
                if (!List.of("sim", "nao", "não", "true", "false").contains(v)) throw Falha.uso("<kit> uso-unico <sim|nao>");
                k.usoUnico = v.equals("sim") || v.equals("true");
            }
            case "permissao" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> permissao <permissao|padrao|nenhuma>");
                String v = valor.toLowerCase(Locale.ROOT);
                if (v.equals("padrao") || v.equals("padrão")) k.permissao = null;
                else if (v.equals("nenhuma")) k.permissao = "";
                else {
                    // sempre com o prefixo do plugin: "vip" vira cpessencial.kits.vip
                    if (!v.startsWith(R)) {
                        if (v.startsWith("cpessencial.")) throw Falha.msg("kit-permissao-invalida", "permissao", v, "inicio", R);
                        v = R + v;
                    }
                    if (!v.matches("[a-z0-9_.*-]+") || v.endsWith(".")) throw Falha.msg("kit-permissao-invalida", "permissao", v, "inicio", R);
                    k.permissao = v;
                }
            }
            case "renomear" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> renomear <novo-nome>");
                String novo = valor.toLowerCase(Locale.ROOT);
                if (!novo.matches(NOME_VALIDO)) throw Falha.msg("kit-nome-invalido", "kit", novo);
                if (kits.containsKey(novo)) throw Falha.msg("kit-ja-existe", "kit", novo);
                kits.remove(k.nome);
                renomearUsos(k.nome, novo);
                k.nome = novo;
                kits.put(novo, k);
            }
            case "zerar" -> {
                if (valor.isEmpty()) throw Falha.uso("<kit> zerar <jogador>");
                OfflinePlayer op = offline(valor);
                usos.yaml().set(caminhoUso(op.getUniqueId(), k), null);
                usos.salvar();
                c.msg("kit-zerado", "kit", Texto.fmt(k.exibicao), "jogador", op.getName() != null ? op.getName() : valor);
                return;
            }
            case "info" -> {
                info(c, k);
                return;
            }
            default -> throw Falha.uso();
        }
        salvarKits();
        c.msg("kit-editado", "kit", k.nome, "campo", campo);
    }

    private void info(Ctx c, Kit k) {
        c.separador();
        c.msg("kit-info", "kit", k.nome, "exibicao", Texto.fmt(k.exibicao), "icone", k.icone.name().toLowerCase(Locale.ROOT),
                "itens", k.itens.size(), "espera", textoEspera(k), "uso-unico", bruto(k.usoUnico ? "texto-sim" : "texto-nao"),
                "permissao", textoPermissao(k));
        c.separador();
    }

    private String textoEspera(Kit k) {
        return k.espera <= 0 ? bruto("texto-sem-espera") : Tempo.formatar(k.espera);
    }

    private String textoPermissao(Kit k) {
        return k.permissao().isEmpty() ? bruto("texto-permissao-nenhuma") : k.permissao();
    }

    /** Ao renomear, quem já pegou o kit continua com a espera/uso contando. */
    private void renomearUsos(String antigo, String novo) {
        for (String id : usos.yaml().getKeys(false)) {
            String c = id + "." + antigo;
            if (usos.yaml().isSet(c)) {
                usos.yaml().set(id + "." + novo, usos.yaml().get(c));
                usos.yaml().set(c, null);
            }
        }
        usos.salvar();
    }

    private OfflinePlayer offline(String nome) {
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null) return online;
        for (String k : usos.yaml().getKeys(false)) {
            if (nome.equalsIgnoreCase(usos.yaml().getString(k + ".nome", ""))) {
                try {
                    return Bukkit.getOfflinePlayer(UUID.fromString(k));
                } catch (IllegalArgumentException ignorado) {
                }
            }
        }
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(nome);
        if (op == null) throw Falha.msg("jogador-nunca-entrou", "jogador", nome);
        return op;
    }

    private List<String> nomesVisiveis(Ctx c) {
        List<String> l = new ArrayList<>();
        for (Kit k : kits.values()) if (!(c.sender instanceof Player p) || temPermissao(p, k)) l.add(k.nome);
        return l;
    }

    private void listar(Ctx c) {
        if (kits.isEmpty()) throw Falha.msg("kit-nenhum");
        c.msg("kit-lista", "quantidade", kits.size(), "kits", String.join(", ", kits.keySet()));
    }

    // ------------------------------------------------------------------ menu dos jogadores

    private void abrirMenu(Player p, int pagina) {
        boolean mostrarBloqueados = conf().getBoolean("menu.mostrar-bloqueados", true);
        List<Kit> lista = new ArrayList<>();
        for (Kit k : kits.values()) if (mostrarBloqueados || temPermissao(p, k)) lista.add(k);
        if (lista.isEmpty()) throw Falha.msg("kit-nenhum");
        int paginas = (lista.size() + POR_PAGINA - 1) / POR_PAGINA;
        int pg = Math.clamp(pagina, 0, paginas - 1);
        List<Kit> nesta = lista.subList(pg * POR_PAGINA, Math.min(lista.size(), (pg + 1) * POR_PAGINA));
        int linhas = paginas > 1 ? 6 : Menu.linhasPara(nesta.size());
        Menu m = new Menu(linhas, bruto("menu-titulo"), "pagina", pg + 1, "paginas", paginas);
        List<Integer> slots = Menu.posicoes(nesta.size(), linhas);
        for (int i = 0; i < nesta.size() && i < slots.size(); i++) {
            Kit k = nesta.get(i);
            m.item(slots.get(i), iconeNoMenu(p, k), e -> {
                if (e.isRightClick()) {
                    previa(p, k, pg);
                    return;
                }
                p.closeInventory();
                try {
                    pegar(p, k);
                } catch (Falha f) {
                    msg(p, f.chave(), f.kv());
                }
            });
        }
        int base = (linhas - 1) * 9;
        if (pg > 0) m.item(base + 3, Menu.criar(Material.ARROW, bruto("menu-anterior")), e -> abrirSeguro(p, pg - 1));
        if (pg < paginas - 1) m.item(base + 5, Menu.criar(Material.ARROW, bruto("menu-proxima")), e -> abrirSeguro(p, pg + 1));
        m.moldura(Menu.material(conf().getString("menu.vidro", "GREEN_STAINED_GLASS_PANE"), Material.GREEN_STAINED_GLASS_PANE));
        m.abrir(p);
    }

    private ItemStack iconeNoMenu(Player p, Kit k) {
        List<String> lore = new ArrayList<>(k.descricao);
        if (!k.descricao.isEmpty()) lore.add("");
        String status;
        long r = 0;
        if (!temPermissao(p, k)) status = "menu-status-bloqueado";
        else if (k.usoUnico && jaUsou(p.getUniqueId(), k)) status = "menu-status-usado";
        else if ((r = restante(p.getUniqueId(), k)) > 0 && !p.hasPermission(BYPASS_ESPERA)) status = "menu-status-espera";
        else status = "menu-status-disponivel";
        lore.addAll(linhas(status));
        lore.addAll(linhas(k.usoUnico ? "menu-kit-lore-unico" : "menu-kit-lore"));
        return Menu.criar(k.icone, bruto("menu-kit-nome"), lore, "kit", Texto.fmt(k.exibicao), "itens", k.itens.size(),
                "espera", textoEspera(k), "tempo", Tempo.formatar(r));
    }

    private void abrirSeguro(Player p, int pagina) {
        try {
            abrirMenu(p, pagina);
        } catch (Falha f) {
            msg(p, f.chave(), f.kv());
        }
    }

    /** Pré-visualização só leitura dos itens do kit. */
    private void previa(Player p, Kit k, int paginaMenu) {
        Menu m = new Menu(6, bruto("menu-previa-titulo"), "kit", Texto.fmt(k.exibicao));
        List<ItemStack> itens = k.copias();
        for (int i = 0; i < itens.size() && i < KitEditor.ITENS; i++) m.item(i, itens.get(i));
        m.item(49, Menu.criar(Material.ARROW, bruto("menu-voltar-kits")), e -> abrirSeguro(p, paginaMenu));
        ItemStack vidro = Menu.criar(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int s = 45; s < 54; s++) if (s != 49) m.item(s, vidro);
        m.abrir(p);
    }

    // ------------------------------------------------------------------ editor (admins)

    private void abrirEditor(Player p, Kit k) {
        KitEditor atual = emEdicao.get(k.nome);
        if (atual != null) {
            if (!atual.admin.equals(p.getUniqueId())) throw Falha.msg("kit-em-edicao", "kit", k.nome);
            finalizarEditor(atual, null);
        }
        KitEditor ed = new KitEditor(k, p.getUniqueId(), bruto("editor-titulo"));
        ItemStack vidro = Menu.criar(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int s = KitEditor.ITENS; s < 54; s++) ed.inventario.setItem(s, vidro);
        ed.inventario.setItem(KitEditor.SALVAR, Menu.criar(Material.LIME_DYE, bruto("editor-salvar-nome"), linhas("editor-salvar-lore")));
        ed.inventario.setItem(KitEditor.CANCELAR, Menu.criar(Material.BARRIER, bruto("editor-cancelar-nome"), linhas("editor-cancelar-lore")));
        atualizarBotoes(ed);
        emEdicao.put(k.nome, ed);
        p.openInventory(ed.inventario);
        msg(p, "kit-editor-aberto", "kit", Texto.fmt(k.exibicao));
    }

    private void atualizarBotoes(KitEditor ed) {
        Kit k = ed.kit;
        ed.inventario.setItem(KitEditor.ICONE, Menu.criar(k.icone, bruto("editor-icone-nome"), linhas("editor-icone-lore"),
                "icone", k.icone.name().toLowerCase(Locale.ROOT)));
        ed.inventario.setItem(KitEditor.INFO, Menu.criar(Material.BOOK, bruto("editor-info-nome"), linhas("editor-info-lore"),
                "kit", k.nome, "exibicao", Texto.fmt(k.exibicao), "espera", textoEspera(k),
                "uso-unico", bruto(k.usoUnico ? "texto-sim" : "texto-nao"), "permissao", textoPermissao(k)));
    }

    /** Fecha a edição: salva (se não foi cancelada). p = quem recebe as mensagens (ou null). */
    private void finalizarEditor(KitEditor ed, Player p) {
        if (emEdicao.get(ed.kit.nome) == ed) emEdicao.remove(ed.kit.nome);
        if (ed.cancelado) return;
        ed.kit.itens = ed.conteudo();
        ed.inventario.clear();
        ed.cancelado = true; // não salva duas vezes
        if (!kits.containsValue(ed.kit)) return; // apagado enquanto estava aberto
        salvarKits();
        if (p != null) msg(p, "kit-salvo", "kit", Texto.fmt(ed.kit.exibicao), "itens", ed.kit.itens.size());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoClicarNoEditor(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof KitEditor ed)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true); // juntaria itens dos botões
            return;
        }
        if (raw >= KitEditor.ITENS && raw < 54) {
            e.setCancelled(true);
            clicarBotao(ed, p, raw, e);
            return;
        }
        if (raw >= 54 && e.isShiftClick()) {
            // do inventário do admin para o editor: só nos slots livres, nunca nos botões
            e.setCancelled(true);
            ItemStack it = e.getCurrentItem();
            if (it == null || it.getType().isAir()) return;
            ItemStack resto = ed.colocar(it.clone());
            e.getClickedInventory().setItem(e.getSlot(), resto);
        }
    }

    private void clicarBotao(KitEditor ed, Player p, int slot, InventoryClickEvent e) {
        switch (slot) {
            case KitEditor.SALVAR -> br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> p.closeInventory(), 1L);
            case KitEditor.CANCELAR -> {
                List<ItemStack> devolver = ed.colocadosPeloAdmin();
                ed.cancelado = true;
                ed.inventario.clear();
                for (ItemStack sobra : p.getInventory().addItem(devolver.toArray(new ItemStack[0])).values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), sobra);
                }
                br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> p.closeInventory(), 1L);
                msg(p, "kit-edicao-cancelada", "kit", Texto.fmt(ed.kit.exibicao), "devolvidos", devolver.size());
            }
            case KitEditor.ICONE -> {
                ItemStack cursor = e.getCursor();
                if (cursor == null || cursor.getType().isAir()) {
                    msg(p, "kit-icone-cursor-vazio");
                    return;
                }
                ed.kit.icone = cursor.getType();
                atualizarBotoes(ed);
                msg(p, "kit-icone-trocado", "kit", Texto.fmt(ed.kit.exibicao), "icone", cursor.getType().name().toLowerCase(Locale.ROOT));
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoArrastarNoEditor(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof KitEditor)) return;
        for (int s : e.getRawSlots()) {
            if (s >= KitEditor.ITENS && s < 54) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void aoFecharEditor(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof KitEditor ed)) return;
        HumanEntity h = e.getPlayer();
        finalizarEditor(ed, h instanceof Player p ? p : null);
    }

    // ------------------------------------------------------------------ kit da primeira entrada

    @EventHandler
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.hasPlayedBefore()) return;
        String nome = conf().getString("kit-primeira-entrada", "");
        if (nome == null || nome.isBlank()) return;
        Kit k = kits.get(nome.toLowerCase(Locale.ROOT));
        if (k == null) {
            plugin.getLogger().warning("kits.yml > kit-primeira-entrada: o kit '" + nome + "' não existe.");
            return;
        }
        br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
            if (!p.isOnline()) return;
            try {
                entregar(p, k);
                registrarUso(p.getUniqueId(), p.getName(), k);
                msg(p, "kit-recebido", "kit", Texto.fmt(k.exibicao), "itens", k.itens.size());
            } catch (Falha f) {
                msg(p, f.chave(), f.kv());
            }
        }, 20L);
    }

    private static String capitalizar(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
