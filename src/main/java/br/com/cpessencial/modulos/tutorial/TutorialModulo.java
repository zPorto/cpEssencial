package br.com.cpessencial.modulos.tutorial;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Tutorial e ajuda:
 * - /ajuda: um menu (GUI) com um item por seção, ou só texto no chat com seções formatadas;
 * - /tutorial: um passeio guiado com câmera pelos pontos que o dono do servidor configurar;
 * - /pulartutorial: sai do tutorial.
 */
public final class TutorialModulo extends Modulo {

    /** Uma seção da ajuda (usada tanto no menu quanto no modo texto). */
    record Secao(String id, int numero, String titulo, String subtitulo, String resumo, List<String> descricao,
                 String permissao, int slot, Material item, String nomeItem, List<String> lore, boolean brilho, String som) {
    }

    private final Map<UUID, SessaoTutorial> sessoes = new HashMap<>();
    private final NamespacedKey chaveOrigem;
    private final NamespacedKey chaveModo;

    public TutorialModulo(CpEssencial plugin) {
        super(plugin, "tutorial", "Tutorial e Ajuda");
        this.chaveOrigem = new NamespacedKey(plugin, "tutorial-origem");
        this.chaveModo = new NamespacedKey(plugin, "tutorial-modo");
    }

    CpEssencial plugin() {
        return plugin;
    }

    boolean suavizar() {
        return conf().getBoolean("tutorial.suavizar-movimento", true);
    }

    String dicaPular() {
        return conf().getBoolean("tutorial.permitir-pular", true) ? conf().getString("tutorial.dica-pular", "") : "";
    }

    @Override
    protected void aoDesativar() {
        for (SessaoTutorial s : new ArrayList<>(sessoes.values())) encerrar(s, true);
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        // id "ajudaservidor": "ajuda" é reservado para o /<modulo> ? de cada módulo
        comando("ajudaservidor", Permissoes.TUTORIAL_AJUDA, "[secao|pagina]", this::ajuda, "ajuda")
                .descricao("Mostra a ajuda do servidor")
                .sugestoes(c -> c.digitando() == 0 ? secoes(c.sender).stream().map(Secao::id).toList() : List.of());

        comando("tutorial", Permissoes.TUTORIAL_VER, "[iniciar|pular|cena|fim] [jogador|acao] [numero] [novo-numero]", this::tutorial, "tutorial")
                .descricao("Começa o tutorial guiado do servidor (admins: configuram as cenas)")
                .parte(null, "[pular]", "Começa o tutorial guiado do servidor (ou sai dele com pular)")
                .parte(Permissoes.TUTORIAL_OUTROS, "iniciar <jogador>", "Mostra o tutorial para outro jogador")
                .parte(Permissoes.TUTORIAL_EDITAR, USO_CENA, "Cria e edita as cenas do tutorial (use /tutorial cena lista)")
                .parte(Permissoes.TUTORIAL_EDITAR, "fim <definir|voltar>", "Escolhe onde o jogador fica quando o tutorial acaba")
                .sugestoes(this::sugerirTutorial);

        comando("pulartutorial", Permissoes.TUTORIAL_VER, "", c -> pular(c.jogador()), "pulartutorial", "skiptutorial")
                .descricao("Sai do tutorial que está sendo exibido");
    }

    private List<String> sugerirTutorial(Ctx c) {
        boolean editor = c.tem(Permissoes.TUTORIAL_EDITAR);
        return switch (c.digitando()) {
            case 0 -> {
                List<String> l = new ArrayList<>(List.of("iniciar", "pular"));
                if (editor) l.addAll(List.of("cena", "fim"));
                yield l;
            }
            case 1 -> switch (c.arg(0).toLowerCase(Locale.ROOT)) {
                case "iniciar" -> c.tem(Permissoes.TUTORIAL_OUTROS) ? c.jogadores() : List.of();
                case "cena" -> editor ? List.of("adicionar", "posicionar", "remover", "ir", "mover", "lista") : List.of();
                case "fim" -> editor ? List.of("definir", "voltar") : List.of();
                default -> List.of();
            };
            case 2 -> {
                if (!c.arg(0).equalsIgnoreCase("cena") || !editor) yield List.of();
                if (c.arg(1).equalsIgnoreCase("adicionar")) yield List.of(String.valueOf(proximoNumero()));
                yield numerosDasCenas().stream().map(String::valueOf).toList();
            }
            case 3 -> c.arg(0).equalsIgnoreCase("cena") && c.arg(1).equalsIgnoreCase("mover") && editor
                    ? List.of(String.valueOf(proximoNumero())) : List.of();
            default -> List.of();
        };
    }

    // ------------------------------------------------------------------ /ajuda

    private List<Secao> secoes(CommandSender s) {
        List<Secao> l = new ArrayList<>();
        ConfigurationSection sec = conf().getConfigurationSection("ajuda.secoes");
        if (sec == null) return l;
        int n = 0;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection x = sec.getConfigurationSection(id);
            if (x == null) continue;
            String perm = x.getString("permissao", "");
            if (!perm.isEmpty() && !s.hasPermission(perm)) continue;
            n++;
            Material m = Material.matchMaterial(x.getString("icone.item", "BOOK"));
            l.add(new Secao(id, n, x.getString("titulo", id), x.getString("subtitulo", ""), x.getString("resumo", ""),
                    x.getStringList("descricao"), perm, x.getInt("icone.slot", -1), m != null && m.isItem() ? m : Material.BOOK,
                    x.getString("icone.nome", ""), x.getStringList("icone.lore"), x.getBoolean("icone.brilho", false), x.getString("som", "")));
        }
        return l;
    }

    private boolean modoGui() {
        return conf().getString("ajuda.modo", "gui").equalsIgnoreCase("gui");
    }

    private void ajuda(Ctx c) {
        List<Secao> secoes = secoes(c.sender);
        if (secoes.isEmpty()) throw Falha.msg("ajuda-vazia");
        String a = c.arg(0);
        if (a != null) {
            Secao s = acharSecao(secoes, a);
            boolean pagina = a.matches("\\d+") && !modoGui() && conf().getString("ajuda.texto.exibicao", "indice").equalsIgnoreCase("paginas");
            if (pagina) {
                mostrarPagina(c.sender, secoes, Integer.parseInt(a));
                return;
            }
            if (s == null) throw Falha.msg("ajuda-secao-nao-existe", "secao", a);
            mostrarSecao(c.sender, s, modoGui() && conf().getBoolean("ajuda.gui.titulo-na-tela", true));
            return;
        }
        if (modoGui() && c.sender instanceof Player p) {
            abrirMenu(p, secoes);
            return;
        }
        switch (conf().getString("ajuda.texto.exibicao", "indice").toLowerCase(Locale.ROOT)) {
            case "tudo" -> mostrarTudo(c.sender, secoes);
            case "paginas" -> mostrarPagina(c.sender, secoes, 1);
            default -> mostrarIndice(c.sender, secoes);
        }
    }

    private static Secao acharSecao(List<Secao> secoes, String a) {
        for (Secao s : secoes) {
            if (s.id().equalsIgnoreCase(a) || String.valueOf(s.numero()).equals(a)) return s;
        }
        return null;
    }

    private Object[] ph(CommandSender s) {
        return new Object[]{"jogador", s.getName(), "online", Bukkit.getOnlinePlayers().size()};
    }

    private void linhas(CommandSender s, String caminho, Object... extra) {
        List<String> l = conf().getStringList(caminho);
        if (l.isEmpty()) return;
        Object[] base = ph(s);
        Object[] kv = new Object[base.length + extra.length];
        System.arraycopy(base, 0, kv, 0, base.length);
        System.arraycopy(extra, 0, kv, base.length, extra.length);
        s.sendMessage(Texto.componente(String.join("\n", l), kv));
    }

    private void enviar(CommandSender s, String modelo, Object... kv) {
        if (modelo == null || modelo.isEmpty()) return;
        s.sendMessage(Texto.componente(modelo, kv));
    }

    /** Título formatado da seção + as linhas da descrição (com o prefixo de linha). */
    private void corpoSecao(CommandSender s, Secao sec) {
        enviar(s, conf().getString("ajuda.texto.titulo-secao", "<gold><bold>{titulo}"),
                "titulo", Texto.fmt(sec.titulo()), "numero", sec.numero(), "id", sec.id());
        String prefixo = conf().getString("ajuda.texto.prefixo-linha", "");
        Object[] kv = ph(s);
        for (String linha : sec.descricao()) s.sendMessage(Texto.componente(prefixo + linha, kv));
    }

    private void mostrarSecao(CommandSender s, Secao sec, boolean tituloNaTela) {
        enviar(s, conf().getString("ajuda.texto.separador", ""));
        corpoSecao(s, sec);
        enviar(s, conf().getString("ajuda.texto.separador", ""));
        if (s instanceof Player p) {
            if (tituloNaTela) {
                p.showTitle(Title.title(Texto.componente(sec.titulo(), ph(s)), Texto.componente(sec.subtitulo(), ph(s)),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
            }
            if (!sec.som().isBlank()) p.playSound(p.getLocation(), sec.som(), 1f, 1f);
        }
    }

    private void mostrarIndice(CommandSender s, List<Secao> secoes) {
        linhas(s, "ajuda.texto.cabecalho");
        String modelo = conf().getString("ajuda.texto.item-indice", "  <yellow>{numero}.</yellow> {titulo}");
        for (Secao sec : secoes) {
            enviar(s, modelo, "numero", sec.numero(), "id", sec.id(), "titulo", Texto.fmt(sec.titulo()), "resumo", Texto.fmt(sec.resumo()));
        }
        linhas(s, "ajuda.texto.rodape");
    }

    private void mostrarTudo(CommandSender s, List<Secao> secoes) {
        linhas(s, "ajuda.texto.cabecalho");
        for (int i = 0; i < secoes.size(); i++) {
            if (i > 0) enviar(s, conf().getString("ajuda.texto.separador", ""));
            corpoSecao(s, secoes.get(i));
        }
        linhas(s, "ajuda.texto.rodape");
    }

    private void mostrarPagina(CommandSender s, List<Secao> secoes, int pagina) {
        int porPagina = Math.max(1, conf().getInt("ajuda.texto.secoes-por-pagina", 2));
        int paginas = Math.max(1, (secoes.size() + porPagina - 1) / porPagina);
        int p = Math.clamp(pagina, 1, paginas);
        linhas(s, "ajuda.texto.cabecalho", "pagina", p, "paginas", paginas);
        int inicio = (p - 1) * porPagina;
        for (int i = inicio; i < Math.min(secoes.size(), inicio + porPagina); i++) {
            if (i > inicio) enviar(s, conf().getString("ajuda.texto.separador", ""));
            corpoSecao(s, secoes.get(i));
        }
        String anterior = p > 1 ? Texto.aplicar(conf().getString("ajuda.texto.botao-anterior", ""), "pagina", p - 1) : "";
        String proxima = p < paginas ? Texto.aplicar(conf().getString("ajuda.texto.botao-proxima", ""), "pagina", p + 1) : "";
        enviar(s, conf().getString("ajuda.texto.navegacao", ""), "pagina", p, "paginas", paginas,
                "anterior", Texto.fmt(anterior), "proxima", Texto.fmt(proxima));
        linhas(s, "ajuda.texto.rodape", "pagina", p, "paginas", paginas);
    }

    private void abrirMenu(Player p, List<Secao> secoes) {
        int linhas = Math.clamp(conf().getInt("ajuda.gui.linhas", 3), 1, 6);
        AjudaMenu menu = new AjudaMenu();
        Inventory inv = Bukkit.createInventory(menu, linhas * 9, Texto.componente(conf().getString("ajuda.gui.titulo", "Ajuda"), ph(p)));
        menu.inventario = inv;
        int livre = 0;
        for (Secao s : secoes) {
            int slot = s.slot();
            if (slot < 0 || slot >= inv.getSize() || inv.getItem(slot) != null) {
                while (livre < inv.getSize() && inv.getItem(livre) != null) livre++; // sem espaço definido: o próximo livre
                if (livre >= inv.getSize()) break;
                slot = livre;
            }
            ItemStack item = new ItemStack(s.item());
            item.editMeta(meta -> {
                String nome = s.nomeItem().isEmpty() ? s.titulo() : s.nomeItem();
                meta.displayName(Texto.item(nome, ph(p)));
                List<Component> lore = new ArrayList<>();
                for (String l : s.lore()) lore.add(Texto.item(l, ph(p)));
                meta.lore(lore);
                if (s.brilho()) meta.setEnchantmentGlintOverride(true);
            });
            inv.setItem(slot, item);
            menu.secoes.put(slot, s.id());
        }
        Material fundo = Material.matchMaterial(conf().getString("ajuda.gui.preenchimento", "NENHUM"));
        if (fundo != null && fundo.isItem() && !fundo.isAir()) {
            ItemStack vidro = new ItemStack(fundo);
            vidro.editMeta(meta -> meta.displayName(Component.text(" ")));
            for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, vidro);
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void aoClicarMenu(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof AjudaMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        String id = menu.secoes.get(e.getSlot());
        if (id == null) return;
        Secao s = acharSecao(secoes(p), id);
        if (s == null) return;
        if (conf().getBoolean("ajuda.gui.fechar-ao-clicar", true)) p.closeInventory();
        mostrarSecao(p, s, conf().getBoolean("ajuda.gui.titulo-na-tela", true));
    }

    @EventHandler
    public void aoArrastarMenu(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof AjudaMenu) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ /tutorial

    /** Cenas em ordem (1, 2, 3...). Cenas de mundos não carregados são ignoradas. */
    private List<Cena> cenasConfiguradas() {
        List<Cena> l = new ArrayList<>();
        ConfigurationSection s = conf().getConfigurationSection("tutorial.cenas");
        if (s == null) return l;
        List<String> ids = new ArrayList<>(s.getKeys(false));
        ids.sort((a, b) -> Integer.compare(numero(a), numero(b)));
        for (String id : ids) {
            ConfigurationSection c = s.getConfigurationSection(id);
            if (c == null) continue;
            Cena cena = Cena.carregar(id, c);
            if (cena.ponto() != null) l.add(cena);
        }
        return l;
    }

    private static int numero(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private void tutorial(Ctx c) {
        String a = c.arg(0) == null ? "iniciar" : c.arg(0).toLowerCase(Locale.ROOT);
        switch (a) {
            case "iniciar" -> {
                Player alvo = c.arg(1) != null ? c.online(1) : c.jogador();
                if (alvo != c.sender) c.permissao(Permissoes.TUTORIAL_OUTROS);
                iniciar(alvo);
                if (alvo != c.sender) c.msg("tutorial-iniciado-outro", "jogador", alvo.getName());
            }
            case "pular" -> pular(c.jogador());
            case "cena" -> {
                c.permissao(Permissoes.TUTORIAL_EDITAR);
                cena(c);
            }
            case "fim" -> {
                c.permissao(Permissoes.TUTORIAL_EDITAR);
                String acao = c.argObrigatorio(1, "fim <definir|voltar>").toLowerCase(Locale.ROOT);
                if (acao.equals("definir")) {
                    Location l = c.jogador().getLocation();
                    conf().set("tutorial.local-final", null);
                    Cena.salvarLocal(conf().createSection("tutorial.local-final"), l);
                    conf().set("tutorial.ao-terminar", "local");
                    arquivo().salvar();
                    c.msg("tutorial-fim-definido");
                } else if (acao.equals("voltar")) {
                    conf().set("tutorial.ao-terminar", "voltar");
                    arquivo().salvar();
                    c.msg("tutorial-fim-voltar");
                } else {
                    throw Falha.uso("fim <definir|voltar>");
                }
            }
            default -> throw Falha.uso();
        }
    }

    void iniciar(Player p) {
        if (sessoes.containsKey(p.getUniqueId())) throw Falha.msg("tutorial-ja-em-andamento");
        List<Cena> cenas = cenasConfiguradas();
        if (cenas.isEmpty()) throw Falha.msg("tutorial-sem-cenas");
        SessaoTutorial s = new SessaoTutorial(this, p, cenas);
        sessoes.put(p.getUniqueId(), s);
        // guarda de onde o jogador veio nos dados dele: se o servidor cair no meio, ele é devolvido ao entrar de novo
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(chaveOrigem, PersistentDataType.STRING, local(s.origem()));
        pdc.set(chaveModo, PersistentDataType.STRING, s.modoOriginal().name());
        msg(p, "tutorial-iniciado", "cenas", cenas.size());
        s.iniciar();
    }

    private void pular(Player p) {
        SessaoTutorial s = sessoes.get(p.getUniqueId());
        if (s == null) throw Falha.msg("tutorial-nao-esta");
        if (!conf().getBoolean("tutorial.permitir-pular", true) && !p.hasPermission(Permissoes.TUTORIAL_EDITAR)) {
            throw Falha.msg("tutorial-pular-desativado");
        }
        encerrar(s, true);
    }

    /** Termina a sessão (fim normal ou pulado) e devolve o jogador. */
    void encerrar(SessaoTutorial s, boolean pulado) {
        Player p = s.jogador();
        if (sessoes.remove(p.getUniqueId()) == null) return;
        Location destino = s.origem();
        if (conf().getString("tutorial.ao-terminar", "voltar").equalsIgnoreCase("local")) {
            Location fim = Cena.lerLocal(conf().getConfigurationSection("tutorial.local-final"));
            if (fim != null) destino = fim;
        }
        s.desfazer(destino);
        p.getPersistentDataContainer().remove(chaveOrigem);
        p.getPersistentDataContainer().remove(chaveModo);
        if (p.isOnline()) {
            msg(p, pulado ? "tutorial-pulado" : "tutorial-concluido");
            for (String cmd : conf().getStringList("tutorial.comandos-ao-terminar")) {
                String linha = cmd.replace("{jogador}", p.getName()).replaceFirst("^/", "");
                if (!linha.isBlank()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), linha);
            }
        }
    }

    private static final String USO_CENA = "cena <adicionar|posicionar|remover|ir|mover|lista> [numero]";

    /**
     * Cenas têm número FIXO, escolhido por quem cria (a ordem do tutorial é a ordem dos números).
     * Remover uma cena não mexe nas outras: dá para apagar a 1 e criar de novo a 1 no lugar.
     */
    private void cena(Ctx c) {
        String acao = c.argObrigatorio(1, USO_CENA).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "adicionar" -> {
                Player p = c.jogador();
                int n = c.arg(2) != null ? c.inteiro(2) : proximoNumero();
                if (n < 1 || n > 9999) throw Falha.msg("tutorial-cena-numero-invalido", "numero", n);
                if (existeCena(n)) throw Falha.msg("tutorial-cena-ja-existe", "numero", n);
                ConfigurationSection s = conf().createSection("tutorial.cenas." + n);
                Cena.salvarCamera(s.createSection("ponto"), p.getEyeLocation());
                s.set("transicao", "deslizar");
                s.set("segundos-transicao", 3);
                s.set("segundos-na-cena", 6);
                s.set("girar-graus", 0);
                s.set("titulo", "<gold>Cena " + n);
                s.set("subtitulo", "");
                s.set("mensagem", List.of(bruto("tutorial-cena-texto-inicial").replace("{numero}", String.valueOf(n))));
                s.set("som", "");
                arquivo().salvar();
                c.msg("tutorial-cena-adicionada", "numero", n);
            }
            case "posicionar" -> {
                int n = numeroExistente(c, "cena posicionar <numero>");
                ConfigurationSection s = conf().getConfigurationSection("tutorial.cenas." + n);
                s.set("ponto", null);
                Cena.salvarCamera(s.createSection("ponto"), c.jogador().getEyeLocation());
                arquivo().salvar();
                c.msg("tutorial-cena-posicionada", "numero", n);
            }
            case "remover" -> {
                int n = numeroExistente(c, "cena remover <numero>");
                conf().set("tutorial.cenas." + n, null); // as outras cenas ficam com o número que tinham
                arquivo().salvar();
                c.msg("tutorial-cena-removida", "numero", n);
            }
            case "ir" -> {
                int n = numeroExistente(c, "cena ir <numero>");
                Cena cena = Cena.carregar(String.valueOf(n), conf().getConfigurationSection("tutorial.cenas." + n));
                if (cena.ponto() == null) throw Falha.msg("tutorial-cena-mundo", "numero", n);
                // coloca os OLHOS de quem está editando exatamente onde a câmera fica
                Player p = c.jogador();
                br.com.cpessencial.core.Agenda.teleportar(p, cena.ponto().clone().subtract(0, p.getEyeHeight(), 0), PlayerTeleportEvent.TeleportCause.PLUGIN);
                c.msg("tutorial-cena-teleportado", "numero", n);
            }
            case "mover" -> {
                String sintaxe = "cena mover <numero> <novo-numero>";
                int n = numeroExistente(c, sintaxe);
                int novo = c.inteiro(3, sintaxe);
                if (novo < 1 || novo > 9999) throw Falha.msg("tutorial-cena-numero-invalido", "numero", novo);
                if (existeCena(novo)) throw Falha.msg("tutorial-cena-ja-existe", "numero", novo);
                ConfigurationSection antiga = conf().getConfigurationSection("tutorial.cenas." + n);
                Map<String, Object> valores = new java.util.LinkedHashMap<>();
                for (var e : antiga.getValues(true).entrySet()) {
                    if (!(e.getValue() instanceof ConfigurationSection)) valores.put(e.getKey(), e.getValue());
                }
                ConfigurationSection nova = conf().createSection("tutorial.cenas." + novo);
                for (var e : valores.entrySet()) nova.set(e.getKey(), e.getValue());
                conf().set("tutorial.cenas." + n, null);
                arquivo().salvar();
                c.msg("tutorial-cena-movida", "de", n, "para", novo);
            }
            case "lista" -> {
                List<Integer> nums = numerosDasCenas();
                if (nums.isEmpty()) throw Falha.msg("tutorial-sem-cenas");
                c.separador();
                c.msg("tutorial-cena-lista-cabecalho", "quantidade", nums.size());
                for (int n : nums) {
                    ConfigurationSection s = conf().getConfigurationSection("tutorial.cenas." + n);
                    Location l = Cena.lerLocal(s.getConfigurationSection("ponto"));
                    c.msg("tutorial-cena-lista-linha", "numero", n, "titulo", Texto.fmt(s.getString("titulo", "")),
                            "local", l == null ? Texto.limpo(bruto("texto-mundo-nao-carregado")) : l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ(),
                            "transicao", s.getString("transicao", "deslizar"), "segundos", s.getDouble("segundos-na-cena", 6));
                }
                c.separador();
            }
            default -> throw Falha.uso(USO_CENA);
        }
    }

    /** Números das cenas existentes, em ordem (pode ter buracos: 1, 2, 5...). */
    private List<Integer> numerosDasCenas() {
        ConfigurationSection s = conf().getConfigurationSection("tutorial.cenas");
        List<Integer> l = new ArrayList<>();
        if (s == null) return l;
        for (String k : s.getKeys(false)) {
            int n = numero(k);
            if (n != Integer.MAX_VALUE && s.isConfigurationSection(k)) l.add(n);
        }
        l.sort(null);
        return l;
    }

    private boolean existeCena(int n) {
        return conf().isConfigurationSection("tutorial.cenas." + n);
    }

    private int proximoNumero() {
        List<Integer> l = numerosDasCenas();
        return l.isEmpty() ? 1 : l.getLast() + 1;
    }

    private int numeroExistente(Ctx c, String sintaxe) {
        int n = c.inteiro(2, sintaxe);
        if (!existeCena(n)) throw Falha.msg("tutorial-cena-nao-existe", "numero", n);
        return n;
    }

    // ------------------------------------------------------------------ travas durante o tutorial

    /** Shift tiraria o jogador da câmera: durante o tutorial isso é bloqueado. */
    @EventHandler(ignoreCancelled = true)
    public void aoSairDaCamera(PlayerStopSpectatingEntityEvent e) {
        SessaoTutorial s = sessoes.get(e.getPlayer().getUniqueId());
        if (s != null && s.camera() != null && e.getSpectatorTarget() == s.camera()) e.setCancelled(true);
    }

    /** No modo espectador dá para teleportar até jogadores pelo menu: bloqueado durante o tutorial. */
    @EventHandler(ignoreCancelled = true)
    public void aoTeleportarEspectador(PlayerTeleportEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE && sessoes.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void aoUsarComando(PlayerCommandPreprocessEvent e) {
        if (!sessoes.containsKey(e.getPlayer().getUniqueId()) || !conf().getBoolean("tutorial.bloquear-comandos", true)) return;
        String rotulo = e.getMessage().substring(1).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (rotulo.contains(":")) rotulo = rotulo.substring(rotulo.indexOf(':') + 1);
        for (String permitido : conf().getStringList("tutorial.comandos-permitidos")) {
            if (permitido.equalsIgnoreCase(rotulo)) return;
        }
        e.setCancelled(true);
        msg(e.getPlayer(), "tutorial-comando-bloqueado");
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        SessaoTutorial s = sessoes.get(e.getPlayer().getUniqueId());
        if (s != null) encerrar(s, true);
    }

    @EventHandler
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // o servidor caiu no meio do tutorial: devolve o jogador ao normal
        String origem = p.getPersistentDataContainer().get(chaveOrigem, PersistentDataType.STRING);
        if (origem != null && !sessoes.containsKey(p.getUniqueId())) {
            String modo = p.getPersistentDataContainer().get(chaveModo, PersistentDataType.STRING);
            br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
                if (!p.isOnline()) return;
                try {
                    p.setGameMode(GameMode.valueOf(modo));
                } catch (RuntimeException ignorado) {
                    p.setGameMode(Bukkit.getDefaultGameMode());
                }
                Location l = local(origem);
                if (l != null) br.com.cpessencial.core.Agenda.teleportar(p, l, PlayerTeleportEvent.TeleportCause.PLUGIN);
                p.getPersistentDataContainer().remove(chaveOrigem);
                p.getPersistentDataContainer().remove(chaveModo);
                msg(p, "tutorial-restaurado");
            }, 5L);
            return;
        }
        if (!p.hasPlayedBefore() && conf().getBoolean("tutorial.iniciar-na-primeira-entrada", false)) {
            long atraso = Math.max(1, conf().getLong("tutorial.atraso-primeira-entrada-segundos", 3)) * 20;
            br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
                if (!p.isOnline()) return;
                try {
                    iniciar(p);
                } catch (Falha f) {
                    // sem cenas configuradas: simplesmente não começa
                }
            }, atraso);
        }
    }

    private static String local(Location l) {
        return l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    private static Location local(String s) {
        try {
            String[] p = s.split(";");
            World w = Bukkit.getWorld(p[0]);
            if (w == null) return null;
            return new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    Float.parseFloat(p[4]), Float.parseFloat(p[5]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
