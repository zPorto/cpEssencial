package br.com.cpessencial.modulos.spawn;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.GrupoDef;
import br.com.cpessencial.core.Locais;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spawn do servidor: /spawn, /setspawn, /delspawn e /spawns (menu).
 * Além do spawn principal: spawn de primeira entrada (novatos), spawn por grupo do grupos.yml,
 * o que fazer ao entrar e ao renascer, e resgate de quem cai no void.
 */
public final class SpawnModulo extends Modulo {

    /** Chaves especiais dos spawns guardados em dados/spawn.yml. */
    private static final String PRINCIPAL = "principal";
    private static final String NOVATOS = "primeira-entrada";

    private ConfigArquivo dados;

    public SpawnModulo(CpEssencial plugin) {
        super(plugin, "spawn", "Spawn");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/spawn.yml", false);
    }

    @Override
    protected void aoRecarregar() {
        if (dados != null) dados.recarregar();
    }

    @Override
    protected void registrarComandos() {
        comando("spawn", Permissoes.SPAWN, "[jogador]", this::spawn, "spawn")
                .descricao("Vai para o spawn do servidor")
                .parte(null, "", "Vai para o spawn do servidor")
                .parte(Permissoes.SPAWN_OUTROS, "<jogador>", "Manda outro jogador para o spawn")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.SPAWN_OUTROS) ? c.jogadores() : List.of());

        comando("setspawn", Permissoes.SPAWN_DEFINIR, "[tipo]", c -> {
            definir(c.jogador(), chave(c.arg(0)));
        }, "setspawn", "definirspawn")
                .descricao("Define o spawn onde você está (principal, de novatos ou de um pacote de permissões)")
                .sugestoes(c -> c.digitando() == 0 ? tipos() : List.of());

        comando("delspawn", Permissoes.SPAWN_DEFINIR, "<tipo>", c -> {
            String chave = chave(c.argObrigatorio(0));
            if (!dados.yaml().isConfigurationSection(caminho(chave))) throw Falha.msg("spawn-nao-definido", "tipo", nomeTipo(chave));
            dados.yaml().set(caminho(chave), null);
            dados.salvar();
            c.msg("spawn-apagado", "tipo", nomeTipo(chave));
        }, "delspawn", "apagarspawn")
                .descricao("Apaga o spawn de novatos ou de um pacote de permissões")
                .sugestoes(c -> c.digitando() == 0 ? definidos() : List.of());

        comando("spawns", Permissoes.SPAWN_DEFINIR, "", c -> menu(c.jogador(), null), "spawns")
                .descricao("Menu com todos os spawns definidos (ir, mudar ou apagar)");
    }

    // ------------------------------------------------------------------ comandos

    private void spawn(Ctx c) {
        Player alvo;
        if (c.arg(0) != null) {
            c.permissao(Permissoes.SPAWN_OUTROS);
            alvo = c.online(0);
        } else {
            alvo = c.jogador();
            c.cooldown("spawn");
            c.marcarCooldown("spawn");
        }
        Location l = spawnDe(alvo);
        boolean outro = alvo != c.sender;
        plugin.teleporte().teleportar(alvo, l, !outro && conf().getBoolean("usar-espera", true), () -> chegou(alvo));
        if (outro) c.msg("spawn-enviou", "jogador", alvo.getName());
    }

    private void chegou(Player p) {
        msg(p, "spawn-chegou");
        String titulo = bruto("spawn-titulo");
        if (!titulo.isEmpty()) {
            String[] partes = titulo.split("\n", 2);
            p.showTitle(net.kyori.adventure.title.Title.title(
                    br.com.cpessencial.core.Texto.componente(partes[0]),
                    br.com.cpessencial.core.Texto.componente(partes.length > 1 ? partes[1] : "")));
        }
    }

    // ------------------------------------------------------------------ spawns

    private void definir(Player p, String chave) {
        ConfigurationSection s = dados.yaml().createSection(caminho(chave));
        Locais.salvar(s, p.getLocation());
        dados.salvar();
        if (chave.equals(PRINCIPAL) && conf().getBoolean("atualizar-spawn-do-mundo", true)) {
            p.getWorld().setSpawnLocation(p.getLocation());
        }
        msg(p, "spawn-definido", "tipo", nomeTipo(chave), "local", Locais.texto(p.getLocation()));
    }

    /**
     * Spawn de um jogador: o do maior grupo dele que tenha spawn (se por-grupo estiver ligado),
     * senão o principal, senão o spawn do primeiro mundo.
     */
    public Location spawnDe(Player p) {
        if (dados != null && conf().getBoolean("por-pacote", conf().getBoolean("por-grupo", true))) {
            List<GrupoDef> grupos = new ArrayList<>(plugin.grupos().grupos());
            for (int i = grupos.size() - 1; i >= 0; i--) {
                GrupoDef g = grupos.get(i);
                Location l = Locais.ler(dados.yaml().getConfigurationSection("grupos." + g.id()));
                if (l != null && p.hasPermission(g.permissao())) return l;
            }
        }
        return principal();
    }

    public Location principal() {
        Location l = dados == null ? null : Locais.ler(dados.yaml().getConfigurationSection(PRINCIPAL));
        return l != null ? l : Bukkit.getWorlds().getFirst().getSpawnLocation().add(0.5, 0, 0.5);
    }

    private Location novatos() {
        Location l = Locais.ler(dados.yaml().getConfigurationSection(NOVATOS));
        return l != null ? l : null;
    }

    /** "principal", "primeira-entrada" ou o id de um grupo do grupos.yml. */
    private String chave(String digitado) {
        if (digitado == null) return PRINCIPAL;
        String d = digitado.toLowerCase(Locale.ROOT);
        if (d.equals(PRINCIPAL) || d.equals("geral")) return PRINCIPAL;
        if (d.equals(NOVATOS) || d.equals("novatos") || d.equals("primeira")) return NOVATOS;
        for (GrupoDef g : plugin.grupos().grupos()) if (g.id().equalsIgnoreCase(d)) return "grupo:" + g.id();
        throw Falha.msg("spawn-tipo-invalido", "valor", digitado);
    }

    private static String caminho(String chave) {
        return chave.startsWith("grupo:") ? "grupos." + chave.substring(6) : chave;
    }

    /** Nome do spawn nas mensagens (vem do idioma: spawn-nome-principal, -novatos, -pacote). */
    private String nomeTipo(String chave) {
        if (chave.equals(PRINCIPAL)) return br.com.cpessencial.core.Texto.limpo(bruto("spawn-nome-principal"));
        if (chave.equals(NOVATOS)) return br.com.cpessencial.core.Texto.limpo(bruto("spawn-nome-novatos"));
        return br.com.cpessencial.core.Texto.limpo(bruto("spawn-nome-pacote").replace("{pacote}", plugin.grupos().nome(chave.substring(6))));
    }

    private List<String> tipos() {
        List<String> l = new ArrayList<>(List.of(PRINCIPAL, NOVATOS));
        for (GrupoDef g : plugin.grupos().grupos()) l.add(g.id());
        return l;
    }

    private List<String> definidos() {
        List<String> l = new ArrayList<>();
        if (dados.yaml().isConfigurationSection(PRINCIPAL)) l.add(PRINCIPAL);
        if (dados.yaml().isConfigurationSection(NOVATOS)) l.add(NOVATOS);
        ConfigurationSection g = dados.yaml().getConfigurationSection("grupos");
        if (g != null) l.addAll(g.getKeys(false));
        return l;
    }

    // ------------------------------------------------------------------ menu

    private void menu(Player p, String confirmar) {
        List<String> chaves = new ArrayList<>();
        chaves.add(PRINCIPAL);
        chaves.add(NOVATOS);
        for (GrupoDef g : plugin.grupos().grupos()) chaves.add("grupo:" + g.id());
        int linhas = Menu.linhasPara(chaves.size());
        Menu m = new Menu(linhas, bruto("menu-spawns-titulo"));
        List<Integer> slots = Menu.posicoes(chaves.size(), linhas);
        for (int i = 0; i < chaves.size() && i < slots.size(); i++) {
            String chave = chaves.get(i);
            ConfigurationSection s = dados.yaml().getConfigurationSection(caminho(chave));
            boolean definido = s != null;
            if (chave.equals(confirmar)) {
                m.item(slots.get(i), Menu.criar(Material.BARRIER, bruto("menu-spawn-apagar-nome"), linhas("menu-spawn-apagar-lore"), "tipo", nomeTipo(chave)), e -> {
                    dados.yaml().set(caminho(chave), null);
                    dados.salvar();
                    msg(p, "spawn-apagado", "tipo", nomeTipo(chave));
                    menu(p, null);
                });
                continue;
            }
            Material icone = chave.equals(PRINCIPAL) ? Material.BEACON : chave.equals(NOVATOS) ? Material.CAKE
                    : definido ? Material.LIME_BANNER : Material.WHITE_BANNER;
            List<String> lore = new ArrayList<>();
            lore.add(bruto(descricao(chave)));
            if (definido) {
                lore.addAll(linhas("menu-spawn-lore-definido"));
                if (!chave.equals(PRINCIPAL)) lore.addAll(linhas("menu-spawn-lore-apagar"));
            } else {
                lore.addAll(linhas(chave.equals(PRINCIPAL) ? "menu-spawn-lore-sem-principal" : "menu-spawn-lore-sem"));
            }
            m.item(slots.get(i), Menu.criar(icone, bruto("menu-spawn-nome"), lore, "tipo", nomeTipo(chave),
                    "local", Locais.texto(s), "pacote", chave.startsWith("grupo:") ? plugin.grupos().nome(chave.substring(6)) : ""), e -> {
                if (definido && e.isShiftClick() && e.isRightClick() && !chave.equals(PRINCIPAL)) {
                    menu(p, chave);
                } else if (!definido || e.isRightClick()) {
                    definir(p, chave);
                    menu(p, null);
                } else {
                    p.closeInventory();
                    Location l = Locais.ler(s);
                    if (l != null) plugin.teleporte().teleportar(p, l, false, null);
                }
            });
        }
        int base = (linhas - 1) * 9;
        m.item(base + 4, Menu.criar(Material.KNOWLEDGE_BOOK, bruto("menu-spawns-ajuda-nome"), linhas("menu-spawns-ajuda-lore")));
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        m.abrir(p);
    }

    /** Chave (no idioma) da linha que explica cada spawn no menu. */
    private static String descricao(String chave) {
        if (chave.equals(PRINCIPAL)) return "menu-spawn-desc-principal";
        if (chave.equals(NOVATOS)) return "menu-spawn-desc-novatos";
        return "menu-spawn-desc-pacote";
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler(priority = EventPriority.HIGH)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Location destino = null;
        if (!p.hasPlayedBefore() && conf().getBoolean("ao-entrar.novatos-no-spawn", true)) {
            destino = novatos();
            if (destino == null) destino = spawnDe(p);
        } else if (conf().getBoolean("ao-entrar.sempre-no-spawn", false)) {
            destino = spawnDe(p);
        }
        if (destino == null) return;
        Location d = destino;
        // um tick depois: outros plugins (e a cadeia) podem mover o jogador no próprio evento
        br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
            if (p.isOnline()) br.com.cpessencial.core.Agenda.teleportarAssincrono(plugin, p, d);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoRenascer(PlayerRespawnEvent e) {
        String modo = conf().getString("ao-renascer", "cama-ou-spawn").toLowerCase(Locale.ROOT);
        if (modo.equals("nada")) return;
        if (modo.equals("cama-ou-spawn") && (e.isBedSpawn() || e.isAnchorSpawn())) return;
        e.setRespawnLocation(spawnDe(e.getPlayer()));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void aoCairNoVoid(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || e.getCause() != EntityDamageEvent.DamageCause.VOID) return;
        if (!conf().getBoolean("salvar-do-void", true) || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        e.setCancelled(true);
        p.setFallDistance(0);
        br.com.cpessencial.core.Agenda.teleportarAssincrono(plugin, p, spawnDe(p)).thenAccept(ok -> {
            if (ok) msg(p, "spawn-void");
        });
    }
}
