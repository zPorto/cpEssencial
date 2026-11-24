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

        // /portalwarp warp <warp> ...     -> portal que leva a uma warp
        // /portalwarp comando <cmd> ...  -> portal que executa um comando de TELEPORTE (ex.: /rtp de outro plugin)
        // /portalwarp <warp> ...         -> forma antiga (continua valendo)
        comando("portalwarp", Permissoes.WARP_PORTAL, "<warp|comando> <destino> [nether|agua] [jogador]", c -> {
            String primeiro = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            boolean ehComando = primeiro.equals("comando") || primeiro.equals("command");
            int base = ehComando || primeiro.equals("warp") ? 1 : 0;
            String destino = c.argObrigatorio(base, ehComando ? "comando <comando> [nether|agua] [jogador]" : "warp <warp> [nether|agua] [jogador]");
            Portal.Tipo tipo = Portal.Tipo.ler(conf().getString("portal.tipo-padrao", "nether"));
            if (tipo == null) tipo = Portal.Tipo.NETHER;
            if (c.arg(base + 1) != null) {
                tipo = Portal.Tipo.ler(c.arg(base + 1));
                if (tipo == null) throw Falha.msg("portal-tipo-invalido", "tipo", c.arg(base + 1));
            }
            Player alvo = c.arg(base + 2) != null ? c.online(base + 2) : c.jogador();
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
        }, "portalwarp", "criarportal").descricao("Recebe o item que transforma uma moldura em portal para uma warp ou um comando de teleporte")
                .sugestoes(c -> {
                    String primeiro = c.arg(0) == null ? "" : c.arg(0).toLowerCase(Locale.ROOT);
                    boolean ehComando = primeiro.equals("comando");
                    int base = ehComando || primeiro.equals("warp") ? 1 : 0;
                    int i = c.digitando();
                    if (i == 0) {
                        List<String> l = new ArrayList<>(List.of("warp", "comando"));
                        l.addAll(warps.keySet());
                        return l;
                    }
                    if (i == base) {
                        if (!ehComando) return new ArrayList<>(warps.keySet());
                        List<String> l = new ArrayList<>(portais.comandos.destinos());
                        for (String s : portais.comandos.liberados()) l.add(ComandosDePortal.raiz(s));
                        return l;
                    }
                    if (i == base + 1) return List.of("nether", "agua");
                    if (i == base + 2) return c.jogadores();
                    return List.of();
                });

        comando("delportal", Permissoes.WARP_PORTAL, "[warp|comando] [destino]", c -> {
            if (c.arg(0) != null && c.arg(0).equalsIgnoreCase("comando")) {
                String d = c.argObrigatorio(1, "comando <destino>").replaceFirst("^/+", "");
                int n = portais.removerDoComando(d);
                if (n == 0) throw Falha.msg("portal-nenhum-do-comando", "comando", "/" + portais.comandos.comandoDe(d));
                salvarDados();
                c.msg("portal-removido", "quantidade", n);
                return;
            }
            if (c.arg(0) != null) {
                Warp w = warp(c.arg(0));
                int n = portais.removerDaWarp(w.nome);
                if (n == 0) throw Falha.msg("portal-nenhum-da-warp", "warp", Texto.fmt(w.exibicao));
                salvarDados();
                c.msg("portal-removido", "quantidade", n);
                return;
            }
            Player p = c.jogador();
            Block alvo = p.getTargetBlockExact(8, FluidCollisionMode.ALWAYS);
            Portal portal = portais.noBloco(alvo);
            if (portal == null) throw Falha.msg("portal-nao-e-portal");
            portais.remover(portal, true);
            salvarDados();
            c.msg("portal-removido", "quantidade", 1);
        }, "delportal", "deletarportal").descricao("Remove o portal que você está olhando (ou todos de uma warp ou de um comando)")
                .sugestoes(c -> {
                    if (c.digitando() == 0) {
                        List<String> l = new ArrayList<>(List.of("comando"));
                        l.addAll(warps.keySet());
                        return l;
                    }
                    if (c.digitando() == 1 && "comando".equalsIgnoreCase(c.arg(0))) {
                        List<String> l = new ArrayList<>();
                        for (Portal p : portais.todos()) if (p.ehComando() && !l.contains(p.comando)) l.add(p.comando);
                        return l;
                    }
                    return List.of();
                });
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
                c.msg("warp-info", "warp", w.nome, "exibicao", Texto.fmt(w.exibicao), "icone", w.icone.name().toLowerCase(Locale.ROOT),
                        "privada", w.privada ? "sim" : "não", "mundo", w.mundo,
                        "x", (int) w.x, "y", (int) w.y, "z", (int) w.z, "criador", w.criador,
                        "portais", portais.daWarp(w.nome).size());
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
