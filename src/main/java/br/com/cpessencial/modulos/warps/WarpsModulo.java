package br.com.cpessencial.modulos.warps;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Warps: criar, usar, personalizar, menu (GUI) e portais (item /portalwarp). */
public final class WarpsModulo extends Modulo {

    private final Map<String, Warp> warps = new TreeMap<>();
    private ConfigArquivo dados;
    private PortaisWarp portais;

    public WarpsModulo(CpEssencial plugin) {
        super(plugin, "warps", "Warps");
    }

    // ------------------------------------------------------------------ dados

    @Override
    protected void aoAtivar() {
        atualizarTamanhoMinimo();
        dados = new ConfigArquivo(plugin, "dados/warps.yml");
        portais = new PortaisWarp(this, plugin);
        carregar();
        Bukkit.getPluginManager().registerEvents(portais, plugin);
        portais.iniciar();
    }

    @Override
    protected void aoDesativar() {
        if (portais != null) {
            portais.parar();
            HandlerList.unregisterAll(portais);
        }
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null || !ativo()) return;
        // dados/warps.yml pode ter sido alterado pelo configurador (editar/apagar warps)
        dados.recarregar();
        carregar();
        int orfaos = 0;
        for (Portal p : new ArrayList<>(portais.todos())) {
            if (!p.ehComando() && !warps.containsKey(p.warp)) {
                portais.remover(p, true);
                orfaos++;
            }
        }
        if (orfaos > 0) salvarDados();
    }

    /**
     * Até o 1.0-SNAPSHOT-b3 o menor portal era 2x3 (como o do Nether). Quem ainda tem esse padrão no
     * warps.yml passa para 1x2 (o espaço de um jogador); quem mudou os valores continua com os seus.
     */
    private void atualizarTamanhoMinimo() {
        var y = arquivo().yaml();
        boolean mudou = false;
        String l = "configuracoes.portal.tamanho.largura-minima", a = "configuracoes.portal.tamanho.altura-minima";
        if (y.contains(l, true) && y.contains(a, true) && y.getInt(l) == 2 && y.getInt(a) == 3) {
            y.set(l, 1);
            y.set(a, 2);
            mudou = true;
            plugin.getLogger().info("Warps: o tamanho mínimo dos portais passou de 2x3 para 1x2 (o espaço de um jogador).");
        }
        // /portalwarp e /delportal viraram /portal criar e /portal remover: os nomes padrão antigos saem do arquivo
        if (List.of("portalwarp", "criarportal").equals(y.getStringList("comandos.portalwarp"))
                | List.of("delportal", "deletarportal").equals(y.getStringList("comandos.delportal"))) {
            if (List.of("portalwarp", "criarportal").equals(y.getStringList("comandos.portalwarp"))) y.set("comandos.portalwarp", null);
            if (List.of("delportal", "deletarportal").equals(y.getStringList("comandos.delportal"))) y.set("comandos.delportal", null);
            mudou = true;
            plugin.getLogger().info("Warps: /portalwarp e /delportal agora são /portal criar e /portal remover (e /portal lista mostra todos).");
        }
        if (mudou) arquivo().salvar();
    }

    /** dados/warps.yml (usado pelo configurador). Null se o módulo nunca foi ligado. */
    public ConfigArquivo dados() {
        return dados;
    }

    private void carregar() {
        warps.clear();
        ConfigurationSection s = dados.yaml().getConfigurationSection("warps");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                ConfigurationSection ws = s.getConfigurationSection(k);
                if (ws != null) warps.put(k.toLowerCase(Locale.ROOT), Warp.carregar(k.toLowerCase(Locale.ROOT), ws));
            }
        }
        portais.carregar(dados.yaml().getConfigurationSection("portais"));
    }

    /** Grava warps e portais em dados/warps.yml. */
    void salvarDados() {
        dados.yaml().set("warps", null);
        ConfigurationSection s = dados.yaml().createSection("warps");
        for (Warp w : warps.values()) w.salvar(s.createSection(w.nome));
        dados.yaml().set("portais", null);
        portais.salvar(dados.yaml().createSection("portais"));
        dados.salvar();
    }

    public Collection<Warp> warps() {
        return warps.values();
    }

    Warp warpPorNome(String nome) {
        return nome == null ? null : warps.get(nome.toLowerCase(Locale.ROOT));
    }

    public boolean podeUsar(Player p, Warp w) {
        boolean exigir = w.privada || conf().getBoolean("permissao-por-warp", false);
        if (!exigir) return true;
        return p.hasPermission(Permissoes.WARP_INDIVIDUAL + w.nome) || p.hasPermission(Permissoes.WARP_INDIVIDUAL + "*");
    }

    private Warp warp(String nome) {
        Warp w = warpPorNome(nome);
        if (w == null) throw Falha.msg("warp-nao-existe", "warp", nome);
        return w;
    }

    private List<String> nomesVisiveis(Ctx c) {
        List<String> l = new ArrayList<>();
        for (Warp w : warps.values()) {
            if (!(c.sender instanceof Player p) || podeUsar(p, w)) l.add(w.nome);
        }
        return l;
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        comando("warp", Permissoes.WARP_USAR, "[warp] [jogador]", c -> {
            if (c.n() == 0) {
                if (c.ehJogador() && conf().getBoolean("menu.abrir-com-warp-sem-argumento", true)) {
                    abrirMenu(c.jogador(), 0);
                } else {
                    listar(c);
                }
                return;
            }
            Warp w = warp(c.arg(0));
            if (c.arg(1) != null) {
                c.permissao(Permissoes.WARP_USAR_OUTROS);
                Player alvo = c.online(1);
                enviar(alvo, w, false);
                c.msg("warp-enviou", "jogador", alvo.getName(), "warp", Texto.fmt(w.exibicao));
                return;
            }
            Player p = c.jogador();
            if (!podeUsar(p, w)) throw Falha.msg("warp-sem-acesso", "warp", Texto.fmt(w.exibicao));
            c.cooldown("warp");
            c.marcarCooldown("warp");
            enviar(p, w, conf().getBoolean("usar-espera", true));
        }, "warp", "w").descricao("Vai para uma warp (sem nome abre o menu)")
                .parte(null, "[warp]", "Vai para uma warp (sem nome abre o menu)")
                .parte(Permissoes.WARP_USAR_OUTROS, "<warp> <jogador>", "Manda outro jogador para uma warp").sugestoes(c -> switch (c.digitando()) {
            case 0 -> nomesVisiveis(c);
            case 1 -> c.tem(Permissoes.WARP_USAR_OUTROS) ? c.jogadores() : List.of();
            default -> List.of();
        });

        comando("warps", Permissoes.WARP_USAR, "[página]", c -> {
            if (!c.ehJogador()) {
                listar(c);
                return;
            }
            int pagina = c.arg(0) != null ? c.inteiro(0) - 1 : 0;
            abrirMenu(c.jogador(), pagina);
        }, "warps").descricao("Abre o menu de warps");

        comando("setwarp", Permissoes.WARP_CRIAR, "<nome>", c -> {
            Player p = c.jogador();
            String nome = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            if (!nome.matches("[a-z0-9_-]{1,32}")) throw Falha.msg("warp-nome-invalido", "warp", nome);
            if (warps.containsKey(nome)) throw Falha.msg("warp-ja-existe", "warp", nome);
            int limite = conf().getInt("limite-de-warps", 0);
            if (limite > 0 && warps.size() >= limite) throw Falha.msg("warp-limite", "limite", limite);
            Warp w = new Warp(nome);
            w.exibicao = conf().getString("padrao.nome", "<gold>{nome}").replace("{nome}", capitalizar(nome));
            w.icone = WarpMenu.material(conf().getString("padrao.icone", "ENDER_PEARL"), Material.ENDER_PEARL);
            w.descricao = new ArrayList<>(conf().getStringList("padrao.descricao"));
            w.criador = p.getName();
            w.criadaEm = System.currentTimeMillis();
            w.definirLocal(p.getLocation());
            warps.put(nome, w);
            salvarDados();
            c.msg("warp-criada", "warp", nome);
        }, "setwarp", "criarwarp").descricao("Cria uma warp no seu local");

        comando("delwarp", Permissoes.WARP_DELETAR, "<warp>", c -> {
            Warp w = warp(c.argObrigatorio(0));
            warps.remove(w.nome);
            int n = portais.removerDaWarp(w.nome);
            salvarDados();
            c.msg("warp-deletada", "warp", w.nome, "portais", n);
        }, "delwarp", "deletarwarp").descricao("Apaga uma warp (e os portais dela)")
                .sugestoes(c -> c.digitando() == 0 ? new ArrayList<>(warps.keySet()) : List.of());

        comando("editwarp", Permissoes.WARP_EDITAR, "<warp> <nome|icone|descricao|local|privada|renomear|info> [valor]", this::editar,
                "editwarp", "editarwarp").descricao("Personaliza uma warp").sugestoes(c -> switch (c.digitando()) {
            case 0 -> new ArrayList<>(warps.keySet());
            case 1 -> List.of("nome", "icone", "descricao", "local", "privada", "renomear", "info");
            case 2 -> switch (c.arg(1).toLowerCase(Locale.ROOT)) {
                case "privada" -> List.of("sim", "nao");
                case "icone" -> List.of("mao");
                case "descricao" -> List.of("limpar");
                default -> List.of();
            };
            default -> List.of();
        });

        // /portal criar warp <warp> ...      -> item que cria um portal para uma warp
        // /portal criar comando <cmd> ...   -> item que cria um portal que executa um comando de TELEPORTE
        // /portal lista [warp|comando]      -> portais criados, separados em de warps e de comandos
        // /portal remover [warp|comando]... -> remove o portal à frente, ou todos de uma warp/comando
        // /portal ir <id>                   -> vai até um portal da lista
        comando("portal", Permissoes.WARP_PORTAL, "<criar|lista|remover|ir> [warp|comando] [destino|portal] [nether|agua] [jogador]", this::portal, "portal", "portais")
                .descricao("Cria, lista e remove portais (para warps e para comandos de teleporte)")
                .parte(null, "criar <warp|comando> <destino> [nether|agua] [jogador]", "Recebe o item que transforma uma moldura em portal")
                .parte(null, "lista [warp|comando] [página]", "Lista os portais criados, separados em portais de warps e de comandos")
                .parte(null, "remover [warp|comando] [destino]", "Remove o portal que você está olhando, ou todos de uma warp ou de um comando")
                .parte(null, "ir <portal>", "Vai até um portal da lista")
                .sugestoes(this::sugerirPortal);
    }

    private void portal(Ctx c) {
        String acao = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "criar", "create" -> portalCriar(c);
            case "lista", "listar", "list" -> portalLista(c);
            case "remover", "apagar", "remove" -> portalRemover(c);
            case "ir", "tp" -> portalIr(c);
            default -> throw Falha.uso();
        }
    }

    private void portalCriar(Ctx c) {
        String sintaxe = "criar <warp|comando> <destino> [nether|agua] [jogador]";
        String para = c.argObrigatorio(1, sintaxe).toLowerCase(Locale.ROOT);
        boolean ehComando = para.equals("comando") || para.equals("command");
        if (!ehComando && !para.equals("warp")) throw Falha.uso(sintaxe);
        String destino = c.argObrigatorio(2, sintaxe);
        Portal.Tipo tipo = Portal.Tipo.ler(conf().getString("portal.tipo-padrao", "nether"));
        if (tipo == null) tipo = Portal.Tipo.NETHER;
        if (c.arg(3) != null) {
            tipo = Portal.Tipo.ler(c.arg(3));
            if (tipo == null) throw Falha.msg("portal-tipo-invalido", "tipo", c.arg(3));
        }
        Player alvo = c.arg(4) != null ? c.online(4) : c.jogador();
        ItemStack item;
        Object exibicao;
        if (ehComando) {
            String d = destino.replaceFirst("^/+", "");
            Object[] erro = portais.comandos.problema(d, true);
            if (erro != null) throw Falha.msg((String) erro[0], "comando", erro[1], "liberados", String.join(", ", portais.comandos.liberados()));
            item = portais.criarItemComando(d, tipo);
            exibicao = "/" + portais.comandos.comandoDe(d);
        } else {
            Warp w = warp(destino);
            item = portais.criarItem(w, tipo);
            exibicao = Texto.fmt(w.exibicao);
        }
        for (ItemStack sobrou : alvo.getInventory().addItem(item).values()) {
            alvo.getWorld().dropItemNaturally(alvo.getLocation(), sobrou); // inventário cheio
        }
        c.msg(alvo, "portal-item-recebido", "warp", exibicao, "tipo", portais.nomeTipo(tipo));
        if (alvo != c.sender) c.msg("portal-item-dado", "warp", exibicao, "jogador", alvo.getName());
    }

    private void portalRemover(Ctx c) {
        String qual = c.arg(1) == null ? null : c.arg(1).toLowerCase(Locale.ROOT);
        if ("comando".equals(qual)) {
            String d = c.argObrigatorio(2, "remover comando <destino>").replaceFirst("^/+", "");
            int n = portais.removerDoComando(d);
            if (n == 0) throw Falha.msg("portal-nenhum-do-comando", "comando", "/" + portais.comandos.comandoDe(d));
            salvarDados();
            c.msg("portal-removido", "quantidade", n);
            return;
        }
        if ("warp".equals(qual)) {
            Warp w = warp(c.argObrigatorio(2, "remover warp <warp>"));
            int n = portais.removerDaWarp(w.nome);
            if (n == 0) throw Falha.msg("portal-nenhum-da-warp", "warp", Texto.fmt(w.exibicao));
            salvarDados();
            c.msg("portal-removido", "quantidade", n);
            return;
        }
        if (qual != null) throw Falha.uso("remover [warp|comando] [destino]");
        Player p = c.jogador();
        Block alvo = p.getTargetBlockExact(8, FluidCollisionMode.ALWAYS);
        Portal portal = portais.noBloco(alvo);
        if (portal == null) throw Falha.msg("portal-nao-e-portal");
        portais.remover(portal, true);
        salvarDados();
        c.msg("portal-removido", "quantidade", 1);
    }

    /** /portal lista [warp|comando] [página]: em páginas só se não couber no chat aberto. */
    private void portalLista(Ctx c) {
        String filtro = null;
        int pagina = 1;
        for (int i = 1; i < c.n(); i++) {
            String a = c.arg(i).toLowerCase(Locale.ROOT);
            if (a.matches("[0-9]{1,3}")) pagina = Integer.parseInt(a);
            else if (a.equals("warp") || a.equals("warps")) filtro = "warp";
            else if (a.equals("comando") || a.equals("comandos")) filtro = "comando";
            else throw Falha.uso("lista [warp|comando] [página]");
        }
        List<Portal> deWarps = new ArrayList<>(), deComandos = new ArrayList<>();
        for (Portal p : portais.todos()) (p.ehComando() ? deComandos : deWarps).add(p);
        if (deWarps.isEmpty() && deComandos.isEmpty()) throw Falha.msg("portal-lista-vazia");

        // cada linha: {chave, kv}
        List<Object[]> linhas = new ArrayList<>();
        boolean podeIr = c.sender instanceof Player;
        if (!"comando".equals(filtro)) {
            linhas.add(new Object[]{"portal-lista-secao-warps", new Object[]{"quantidade", deWarps.size()}});
            if (deWarps.isEmpty()) linhas.add(new Object[]{"portal-lista-secao-vazia", new Object[0]});
            for (Portal p : deWarps) linhas.add(linhaPortal(p, podeIr));
        }
        if (!"warp".equals(filtro)) {
            linhas.add(new Object[]{"portal-lista-secao-comandos", new Object[]{"quantidade", deComandos.size()}});
            if (deComandos.isEmpty()) linhas.add(new Object[]{"portal-lista-secao-vazia", new Object[0]});
            for (Portal p : deComandos) linhas.add(linhaPortal(p, podeIr));
        }
        int limite = limiteChat() - linhasDe("portal-lista-cabecalho") - 2 * linhasDe("separador");
        int porPagina = linhas.size() <= limite ? linhas.size() : Math.max(3, limite - LINHAS_DA_NAVEGACAO);
        int paginas = (linhas.size() + porPagina - 1) / porPagina;
        if (pagina < 1 || pagina > paginas) throw Falha.msg("comandos-pagina-invalida", "paginas", paginas);
        c.separador();
        c.msg("portal-lista-cabecalho", "quantidade", deWarps.size() + deComandos.size(), "warps", deWarps.size(), "comandos", deComandos.size());
        for (int i = (pagina - 1) * porPagina; i < Math.min(linhas.size(), pagina * porPagina); i++) {
            c.msg((String) linhas.get(i)[0], (Object[]) linhas.get(i)[1]);
        }
        if (paginas > 1) navegacao(c.sender, pagina, paginas, "/" + c.cmd.rotulo() + " lista " + (filtro == null ? "" : filtro + " "));
        c.separador();
    }

    private Object[] linhaPortal(Portal p, boolean podeIr) {
        String rotulo = comandos().stream().filter(x -> x.id().equals("portal")).findFirst().map(x -> x.rotulo()).orElse("portal");
        Object ir = podeIr ? Texto.fmt(bruto("portal-lista-ir").replace("{comando}", "/" + rotulo + " ir " + p.id)) : Texto.fmt("");
        return new Object[]{"portal-lista-linha", new Object[]{"destino", portais.exibicao(p), "tipo", portais.nomeTipo(p.tipo),
                "largura", p.largura(), "altura", p.altura(), "mundo", p.mundo,
                "x", (p.x1 + p.x2) / 2, "y", p.y1, "z", (p.z1 + p.z2) / 2, "id", p.id, "ir", ir}};
    }

    /** /portal ir <portal>: para na frente do portal (não dentro, senão ele leva o admin embora). */
    private void portalIr(Ctx c) {
        Player p = c.jogador();
        String id = c.argObrigatorio(1, "ir <portal>");
        Portal portal = null;
        for (Portal x : portais.todos()) if (x.id.equalsIgnoreCase(id)) portal = x;
        if (portal == null) throw Falha.msg("portal-nao-encontrado", "id", id);
        org.bukkit.World w = portal.world();
        if (w == null) throw Falha.msg("warp-mundo-indisponivel", "warp", portais.exibicao(portal), "mundo", portal.mundo);
        Location l;
        if (portal.eixo == org.bukkit.Axis.X) {
            l = new Location(w, (portal.x1 + portal.x2 + 1) / 2.0, portal.y1, portal.z1 - 0.5, 0f, 0f);
        } else {
            l = new Location(w, portal.x1 - 0.5, portal.y1, (portal.z1 + portal.z2 + 1) / 2.0, -90f, 0f);
        }
        Portal destino = portal;
        plugin.teleporte().teleportar(p, l, false, () -> msg(p, "portal-teleportado", "destino", portais.exibicao(destino)));
    }

    private List<String> sugerirPortal(Ctx c) {
        int i = c.digitando();
        if (i == 0) return List.of("criar", "lista", "remover", "ir");
        String acao = c.arg(0).toLowerCase(Locale.ROOT);
        String qual = c.arg(1) == null ? "" : c.arg(1).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "criar" -> {
                if (i == 1) return List.of("warp", "comando");
                if (i == 2) {
                    if (qual.equals("warp")) return new ArrayList<>(warps.keySet());
                    List<String> l = new ArrayList<>(portais.comandos.destinos());
                    for (String s : portais.comandos.liberados()) l.add(ComandosDePortal.raiz(s));
                    return l;
                }
                if (i == 3) return List.of("nether", "agua");
                if (i == 4) return c.jogadores();
            }
            case "lista" -> {
                if (i == 1) return List.of("warp", "comando");
            }
            case "remover" -> {
                if (i == 1) return List.of("warp", "comando");
                if (i == 2 && qual.equals("warp")) return new ArrayList<>(warps.keySet());
                if (i == 2 && qual.equals("comando")) {
                    List<String> l = new ArrayList<>();
                    for (Portal p : portais.todos()) if (p.ehComando() && !l.contains(p.comando)) l.add(p.comando);
                    return l;
                }
            }
            case "ir" -> {
                if (i == 1) {
                    List<String> l = new ArrayList<>();
                    for (Portal p : portais.todos()) l.add(p.id);
                    return l;
                }
            }
            default -> { }
        }
        return List.of();
    }

    private void editar(Ctx c) {
        Warp w = warp(c.argObrigatorio(0));
        String campo = c.argObrigatorio(1).toLowerCase(Locale.ROOT);
        String valor = c.resto(2);
        switch (campo) {
            case "nome" -> {
                if (valor.isBlank()) throw Falha.uso("<warp> nome <texto>");
                w.exibicao = valor;
            }
            case "icone" -> {
                Material m;
                if (valor.isBlank() || valor.equalsIgnoreCase("mao")) {
                    ItemStack mao = c.jogador().getInventory().getItemInMainHand();
                    if (mao.getType().isAir()) throw Falha.msg("warp-icone-mao-vazia");
                    m = mao.getType();
                } else {
                    m = WarpMenu.material(valor, null);
                    if (m == null) throw Falha.msg("warp-icone-invalido", "valor", valor);
                }
                w.icone = m;
            }
            case "descricao" -> {
                if (valor.isBlank()) throw Falha.uso("<warp> descricao <texto|limpar>");
                w.descricao = valor.equalsIgnoreCase("limpar") ? new ArrayList<>() : new ArrayList<>(Arrays.asList(valor.split("\\|")));
            }
            case "local" -> w.definirLocal(c.jogador().getLocation());
            case "privada" -> {
                String v = valor.trim().toLowerCase(Locale.ROOT);
                if (!List.of("sim", "nao", "não", "true", "false").contains(v)) throw Falha.uso("<warp> privada <sim|nao>");
                w.privada = v.equals("sim") || v.equals("true");
            }
            case "renomear" -> {
                if (valor.isBlank()) throw Falha.uso("<warp> renomear <novo-nome>");
                String novo = valor.toLowerCase(Locale.ROOT).trim();
                if (!novo.matches("[a-z0-9_-]{1,32}")) throw Falha.msg("warp-nome-invalido", "warp", novo);
                if (warps.containsKey(novo)) throw Falha.msg("warp-ja-existe", "warp", novo);
                warps.remove(w.nome);
                portais.renomearWarp(w.nome, novo);
                w.nome = novo;
                warps.put(novo, w);
            }
            case "info" -> {
                c.separador();
                c.msg("warp-info", "warp", w.nome, "exibicao", Texto.fmt(w.exibicao), "icone", w.icone.name().toLowerCase(Locale.ROOT),
                        "privada", bruto(w.privada ? "texto-sim" : "texto-nao"), "mundo", w.mundo,
                        "x", (int) w.x, "y", (int) w.y, "z", (int) w.z, "criador", w.criador,
                        "portais", portais.daWarp(w.nome).size());
                c.separador();
                return;
            }
            default -> throw Falha.uso();
        }
        salvarDados();
        c.msg("warp-editada", "warp", w.nome, "campo", campo);
    }

    // ------------------------------------------------------------------ uso

    private void enviar(Player p, Warp w, boolean espera) {
        Location l = w.local();
        if (l == null) throw Falha.msg("warp-mundo-indisponivel", "warp", Texto.fmt(w.exibicao), "mundo", w.mundo);
        plugin.teleporte().teleportar(p, l, espera, () -> msg(p, "warp-teleportado", "warp", Texto.fmt(w.exibicao)));
    }

    private void listar(Ctx c) {
        if (warps.isEmpty()) throw Falha.msg("warp-nenhuma");
        c.msg("warp-lista", "quantidade", warps.size(), "warps", String.join(", ", nomesVisiveis(c)));
    }

    private void abrirMenu(Player p, int pagina) {
        if (warps.isEmpty()) throw Falha.msg("warp-nenhuma");
        p.openInventory(new WarpMenu(this, p, pagina).getInventory());
    }

    @EventHandler
    public void aoClicar(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof WarpMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getSlot();
        if (slot == menu.slotAnterior) {
            abrirMenuSeguro(p, menu.pagina - 1);
            return;
        }
        if (slot == menu.slotProxima) {
            abrirMenuSeguro(p, menu.pagina + 1);
            return;
        }
        String nome = menu.slots.get(slot);
        Warp w = nome == null ? null : warps.get(nome);
        if (w == null) return;
        p.closeInventory();
        if (!podeUsar(p, w)) {
            msg(p, "warp-sem-acesso", "warp", Texto.fmt(w.exibicao));
            return;
        }
        long r = plugin.cooldowns().restante(id() + ":warp", p.getUniqueId());
        if (r > 0 && !p.hasPermission(Permissoes.BYPASS_COOLDOWN)) {
            msg(p, "em-cooldown", "tempo", Tempo.formatar(r));
            return;
        }
        marcarCooldown(p, "warp");
        try {
            enviar(p, w, conf().getBoolean("usar-espera", true));
        } catch (Falha f) {
            msg(p, f.chave(), f.kv());
        }
    }

    private void abrirMenuSeguro(Player p, int pagina) {
        try {
            abrirMenu(p, pagina);
        } catch (Falha f) {
            msg(p, f.chave(), f.kv());
        }
    }

    @EventHandler
    public void aoArrastar(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof WarpMenu) e.setCancelled(true);
    }

    private static String capitalizar(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
