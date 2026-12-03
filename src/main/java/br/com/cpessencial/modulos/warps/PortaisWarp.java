package br.com.cpessencial.modulos.warps;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPortalEnterEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Portais de warp criados com um item especial (/portalwarp):
 * o jogador clica com o botão direito na moldura de um retângulo vertical e o miolo vira
 * a textura do Nether (ou água parada). Quem entra é levado para a warp.
 * Opções e mensagens em modulos/warps.yml (configuracoes.portal).
 */
final class PortaisWarp implements Listener {


    private final WarpsModulo mod;
    private final CpEssencial plugin;
    private final NamespacedKey chaveWarp;
    private final NamespacedKey chaveTipo;
    private final NamespacedKey chaveId;
    private final NamespacedKey chaveComando;
    final ComandosDePortal comandos;

    private final Map<String, Portal> portais = new LinkedHashMap<>();
    private final Map<Portal.Pos, Portal> miolo = new HashMap<>();
    private final Map<Portal.Pos, Portal> moldura = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private br.com.cpessencial.core.Agenda.Tarefa reparo;

    PortaisWarp(WarpsModulo mod, CpEssencial plugin) {
        this.mod = mod;
        this.plugin = plugin;
        this.chaveWarp = new NamespacedKey(plugin, "portal-warp");
        this.chaveTipo = new NamespacedKey(plugin, "portal-tipo");
        this.chaveId = new NamespacedKey(plugin, "portal-item");
        this.chaveComando = new NamespacedKey(plugin, "portal-comando");
        this.comandos = new ComandosDePortal(mod, plugin);
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("portal");
        return s != null ? s : mod.conf().createSection("portal");
    }

    // ------------------------------------------------------------------ ciclo de vida e dados

    void iniciar() {
        // a cada 10s confere os portais carregados: recoloca a textura/água se algo a removeu
        // e apaga o portal se a moldura foi destruída por fora do jogo (ex.: WorldEdit)
        reparo = br.com.cpessencial.core.Agenda.repetir(plugin, this::reparar, 40L, 100L);
    }

    void parar() {
        if (reparo != null) reparo.cancel();
    }

    /**
     * Caixa que contém todos os portais (moldura incluída). Os eventos de física e de líquidos acontecem o tempo todo no
     * mundo inteiro: a caixa descarta quase todos com 6 comparações, sem criar objetos nem consultar os mapas.
     */
    private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE,
            maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

    private void refazerCaixa() {
        int ax = Integer.MAX_VALUE, ay = Integer.MAX_VALUE, az = Integer.MAX_VALUE;
        int bx = Integer.MIN_VALUE, by = Integer.MIN_VALUE, bz = Integer.MIN_VALUE;
        for (Portal.Pos p : moldura.keySet()) {
            ax = Math.min(ax, p.x()); ay = Math.min(ay, p.y()); az = Math.min(az, p.z());
            bx = Math.max(bx, p.x()); by = Math.max(by, p.y()); bz = Math.max(bz, p.z());
        }
        for (Portal.Pos p : miolo.keySet()) {
            ax = Math.min(ax, p.x()); ay = Math.min(ay, p.y()); az = Math.min(az, p.z());
            bx = Math.max(bx, p.x()); by = Math.max(by, p.y()); bz = Math.max(bz, p.z());
        }
        minX = ax; minY = ay; minZ = az; maxX = bx; maxY = by; maxZ = bz;
    }

    /** O bloco pode ser de um portal? (false = com certeza não é) */
    private boolean perto(Block b) {
        int x = b.getX(), y = b.getY(), z = b.getZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    void carregar(ConfigurationSection s) {
        portais.clear();
        miolo.clear();
        moldura.clear();
        refazerCaixa();
        if (s == null) return;
        int antigos = 0;
        for (String id : s.getKeys(false)) {
            ConfigurationSection ps = s.getConfigurationSection(id);
            if (ps == null) {
                antigos++; // formato antigo (portal de bloco único)
                continue;
            }
            Portal p = Portal.carregar(id, ps);
            if (p != null) indexar(p);
        }
        if (antigos > 0) {
            plugin.getLogger().warning(antigos + " bloco(s) de portal do formato antigo foram descartados. Recrie os portais com /portalwarp.");
        }
    }

    void salvar(ConfigurationSection s) {
        for (Portal p : portais.values()) p.salvar(s.createSection(p.id));
    }

    private void indexar(Portal p) {
        portais.put(p.id, p);
        World w = p.world();
        if (w == null) return; // mundo não carregado: o portal continua salvo
        for (Block b : p.miolo(w)) miolo.put(Portal.Pos.de(b), p);
        for (Block b : p.moldura(w)) moldura.put(Portal.Pos.de(b), p);
        refazerCaixa();
    }

    private void desindexar(Portal p) {
        portais.remove(p.id);
        miolo.values().removeIf(x -> x == p);
        moldura.values().removeIf(x -> x == p);
        refazerCaixa();
    }

    /** Remove um portal. Se limpar for true, tira a textura/água do miolo. */
    void remover(Portal p, boolean limpar) {
        desindexar(p);
        World w = p.world();
        if (limpar && w != null) p.esvaziar(w);
    }

    int removerDaWarp(String warp) {
        List<Portal> lista = daWarp(warp);
        lista.forEach(p -> remover(p, true));
        return lista.size();
    }

    void renomearWarp(String antigo, String novo) {
        for (Portal p : portais.values()) if (antigo.equals(p.warp)) p.warp = novo;
    }

    List<Portal> daWarp(String warp) {
        List<Portal> l = new ArrayList<>();
        for (Portal p : portais.values()) if (warp.equals(p.warp)) l.add(p);
        return l;
    }

    /** Portais que executam este comando/destino (ex.: "rtp"). */
    List<Portal> doComando(String destino) {
        List<Portal> l = new ArrayList<>();
        for (Portal p : portais.values()) if (destino.equalsIgnoreCase(p.comando)) l.add(p);
        return l;
    }

    int removerDoComando(String destino) {
        List<Portal> lista = doComando(destino);
        lista.forEach(p -> remover(p, true));
        return lista.size();
    }

    /** Como o destino do portal aparece nas mensagens: o nome da warp, ou "/rtp". */
    Object exibicao(Portal p) {
        if (p.ehComando()) return "/" + comandos.comandoDe(p.comando);
        Warp w = mod.warpPorNome(p.warp);
        return w != null ? Texto.fmt(w.exibicao) : p.warp;
    }

    Portal noBloco(Block b) {
        if (b == null) return null;
        Portal.Pos pos = Portal.Pos.de(b);
        Portal p = miolo.get(pos);
        return p != null ? p : moldura.get(pos);
    }

    Collection<Portal> todos() {
        return portais.values();
    }

    private void reparar() {
        if (br.com.cpessencial.core.Agenda.FOLIA) {
            // no Folia, os blocos de cada portal só podem ser lidos na thread da região deles
            for (Portal p : new ArrayList<>(portais.values())) {
                World w = p.world();
                if (w == null) continue;
                br.com.cpessencial.core.Agenda.noLocal(plugin, new org.bukkit.Location(w, p.x1, p.y1, p.z1), () -> {
                    if (repararUm(p, w)) return;
                    br.com.cpessencial.core.Agenda.tarefa(plugin, () -> {
                        remover(p, true);
                        mod.salvarDados();
                        plugin.getLogger().info("1 portal de warp removido porque a moldura foi destruída.");
                    });
                });
            }
            return;
        }
        List<Portal> quebrados = new ArrayList<>();
        for (Portal p : portais.values()) {
            World w = p.world();
            if (w != null && !repararUm(p, w)) quebrados.add(p);
        }
        if (!quebrados.isEmpty()) {
            quebrados.forEach(p -> remover(p, true));
            mod.salvarDados();
            plugin.getLogger().info(quebrados.size() + " portal(is) de warp removido(s) porque a moldura foi destruída.");
        }
    }

    /** Confere um portal: refaz o miolo que sumiu. Devolve false se a moldura foi destruída (o portal deve sair). */
    private boolean repararUm(Portal p, World w) {
        if (!w.isChunkLoaded(p.x1 >> 4, p.z1 >> 4) || !w.isChunkLoaded(p.x2 >> 4, p.z2 >> 4)) return true;
        for (Block b : p.moldura(w)) {
            if (b.getType().isAir()) return false;
        }
        Material esperado = p.tipo == Portal.Tipo.NETHER ? Material.NETHER_PORTAL : Material.WATER;
        for (Block b : p.miolo(w)) {
            if (b.getType() != esperado) b.setBlockData(p.preenchimento(), false);
        }
        return true;
    }

    // ------------------------------------------------------------------ item

    ItemStack criarItem(Warp w, Portal.Tipo tipo) {
        return criarItem(w.nome, null, Texto.fmt(w.exibicao), tipo);
    }

    /** Item para um portal de comando de teleporte (destino = nome em portal.comandos.destinos ou o comando). */
    ItemStack criarItemComando(String destino, Portal.Tipo tipo) {
        return criarItem(null, destino, "/" + comandos.comandoDe(destino), tipo);
    }

    private ItemStack criarItem(String warp, String comando, Object exibicao, Portal.Tipo tipo) {
        ConfigurationSection c = conf();
        Material m = WarpMenu.material(c.getString("item.material", "BLAZE_ROD"), Material.BLAZE_ROD);
        ItemStack it = new ItemStack(m);
        Object[] ph = {"warp", exibicao, "nome", warp != null ? warp : comando, "tipo", nomeTipo(tipo)};
        it.editMeta(meta -> {
            meta.displayName(Texto.item(c.getString("item.nome", "<light_purple><bold>Criador de Portal"), ph));
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            for (String l : c.getStringList("item.lore")) lore.add(Texto.item(l, ph));
            meta.lore(lore);
            meta.setEnchantmentGlintOverride(true);
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            if (warp != null) pdc.set(chaveWarp, PersistentDataType.STRING, warp);
            else pdc.set(chaveComando, PersistentDataType.STRING, comando);
            pdc.set(chaveTipo, PersistentDataType.STRING, tipo.nome());
            pdc.set(chaveId, PersistentDataType.STRING, UUID.randomUUID().toString()); // nunca empilha
        });
        return it;
    }

    String nomeTipo(Portal.Tipo t) {
        return mod.bruto(t == Portal.Tipo.NETHER ? "portal-tipo-nether" : "portal-tipo-agua");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoUsarItem(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getItem() == null || !e.getItem().hasItemMeta()) return;
        // leitura direta (sem copiar os dados do item): roda a cada clique com qualquer item
        var pdc = e.getItem().getPersistentDataContainer();
        String warpNome = pdc.get(chaveWarp, PersistentDataType.STRING);
        String comando = pdc.get(chaveComando, PersistentDataType.STRING);
        if (warpNome == null && comando == null) return;

        // é o nosso item: ele nunca faz a ação normal (ex.: colocar bloco)
        e.setCancelled(true);
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;

        Player p = e.getPlayer();
        if (conf().getBoolean("item.exigir-permissao-para-usar", true) && !p.hasPermission(Permissoes.WARP_PORTAL)) {
            mod.msg(p, "sem-permissao");
            return;
        }
        Object exibicao;
        if (comando != null) {
            Object[] erro = comandos.problema(comando, true);
            if (erro != null) {
                mod.msg(p, (String) erro[0], "comando", erro[1], "liberados", String.join(", ", comandos.liberados()));
                return;
            }
            exibicao = "/" + comandos.comandoDe(comando);
        } else {
            Warp w = mod.warpPorNome(warpNome);
            if (w == null) {
                mod.msg(p, "portal-warp-sumiu", "warp", warpNome);
                return;
            }
            exibicao = Texto.fmt(w.exibicao);
        }
        Portal.Tipo tipo = Portal.Tipo.ler(pdc.get(chaveTipo, PersistentDataType.STRING));
        if (tipo == null) tipo = Portal.Tipo.NETHER;

        DetectorMoldura.Deteccao d = detector().detectar(e.getClickedBlock(), e.getBlockFace(), warpNome, tipo);
        if (d.portal() == null) {
            mod.msg(p, d.erro(), kvLimites(d.kv()));
            return;
        }
        Portal novo = d.portal();
        novo.comando = comando;
        novo.preencher(e.getClickedBlock().getWorld());
        indexar(novo);
        mod.salvarDados();

        if (conf().getBoolean("item.consumir-ao-usar", true)) {
            ItemStack mao = p.getInventory().getItemInMainHand();
            mao.setAmount(mao.getAmount() - 1);
            p.getInventory().setItemInMainHand(mao.getAmount() > 0 ? mao : null);
        }
        String som = conf().getString("som-ao-criar", "");
        if (som != null && !som.isBlank()) p.playSound(e.getClickedBlock().getLocation(), som, 1f, 1f);
        mod.msg(p, "portal-criado", "warp", exibicao, "tipo", nomeTipo(tipo),
                "largura", novo.largura(), "altura", novo.altura());
    }

    // ------------------------------------------------------------------ detecção da moldura

    private int[] limites() {
        ConfigurationSection c = conf();
        return new int[]{
                Math.max(1, c.getInt("tamanho.largura-minima", 1)), Math.max(1, c.getInt("tamanho.largura-maxima", 21)),
                Math.max(1, c.getInt("tamanho.altura-minima", 2)), Math.max(1, c.getInt("tamanho.altura-maxima", 21))};
    }

    /** Placeholders {min} {max} {permitidos} + os específicos do erro. */
    private Object[] kvLimites(Object... extra) {
        int[] lim = limites();
        Object[] base = {"min", lim[0] + "x" + lim[2], "max", lim[1] + "x" + lim[3], "permitidos", textoPermitidos()};
        Object[] r = new Object[base.length + extra.length];
        System.arraycopy(base, 0, r, 0, base.length);
        System.arraycopy(extra, 0, r, base.length, extra.length);
        return r;
    }

    private String textoPermitidos() {
        List<String> l = conf().getStringList("molduras-permitidas");
        return l.isEmpty() ? mod.bruto("portal-qualquer-bloco") : String.join(", ", l).toLowerCase(Locale.ROOT);
    }

    private DetectorMoldura detector() {
        int[] lim = limites();
        List<String> permitidas = conf().getStringList("molduras-permitidas");
        return new DetectorMoldura(lim[0], lim[1], lim[2], lim[3], conf().getBoolean("exigir-cantos", false), new DetectorMoldura.Regras() {
            @Override
            public boolean vazio(Block b) {
                return b.getType().isAir();
            }

            @Override
            public boolean molduraValida(Block b) {
                Material t = b.getType();
                if (t.isAir() || !t.isSolid()) return false;
                if (permitidas.isEmpty()) return true;
                for (String s : permitidas) if (s.equalsIgnoreCase(t.name())) return true;
                return false;
            }

            @Override
            public boolean emPortal(Block b) {
                return miolo.containsKey(Portal.Pos.de(b));
            }

            @Override
            public boolean emMoldura(Block b) {
                return moldura.containsKey(Portal.Pos.de(b));
            }
        });
    }

    // ------------------------------------------------------------------ teleporte

    private Portal emPortal(Location l) {
        if (miolo.isEmpty() || l == null || l.getWorld() == null) return null;
        UUID w = l.getWorld().getUID();
        Portal p = miolo.get(new Portal.Pos(w, l.getBlockX(), l.getBlockY(), l.getBlockZ()));
        return p != null ? p : miolo.get(new Portal.Pos(w, l.getBlockX(), l.getBlockY() + 1, l.getBlockZ()));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void aoMover(PlayerMoveEvent e) {
        if (miolo.isEmpty()) return;
        Location de = e.getFrom(), para = e.getTo();
        if (de.getBlockX() == para.getBlockX() && de.getBlockY() == para.getBlockY() && de.getBlockZ() == para.getBlockZ()) return;
        Portal portal = emPortal(para);
        if (portal == null) return;

        Player p = e.getPlayer();
        long agora = System.currentTimeMillis();
        Long ate = cooldown.get(p.getUniqueId());
        if (ate != null && ate > agora) return;
        cooldown.put(p.getUniqueId(), agora + conf().getLong("cooldown-segundos", 3) * 1000);

        if (portal.ehComando()) {
            if (!p.hasPermission(Permissoes.WARP_USAR)) {
                mod.msg(p, "sem-permissao");
                return;
            }
            comandos.executar(p, portal);
            return;
        }
        Warp w = mod.warpPorNome(portal.warp);
        if (w == null) {
            mod.msg(p, "portal-warp-sumiu", "warp", portal.warp);
            return;
        }
        if (!p.hasPermission(Permissoes.WARP_USAR) || !mod.podeUsar(p, w)) {
            mod.msg(p, "warp-sem-acesso", "warp", Texto.fmt(w.exibicao));
            return;
        }
        Location destino = w.local();
        if (destino == null) {
            mod.msg(p, "warp-mundo-indisponivel", "warp", Texto.fmt(w.exibicao), "mundo", w.mundo);
            return;
        }
        plugin.teleporte().teleportar(p, destino, false, () -> mod.msg(p, "warp-teleportado", "warp", Texto.fmt(w.exibicao)));
    }

    /** Nossos portais nunca levam para o Nether (nem jogadores, nem itens/mobs). */
    @EventHandler(ignoreCancelled = true)
    public void aoEntrarNoPortal(EntityPortalEnterEvent e) {
        if (emPortal(e.getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoUsarPortalJogador(PlayerPortalEvent e) {
        if (emPortal(e.getFrom()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoUsarPortalEntidade(EntityPortalEvent e) {
        if (emPortal(e.getFrom()) != null) e.setCancelled(true);
    }

    /** O portal do Nether faz nascer piglins zumbis; nos nossos, não. */
    @EventHandler(ignoreCancelled = true)
    public void aoNascer(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NETHER_PORTAL && emPortal(e.getLocation()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        cooldown.remove(e.getPlayer().getUniqueId());
        comandos.saiu(e.getPlayer().getUniqueId());
    }

    /** Confirma que o comando de um portal de comando realmente teleportou o jogador. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void aoTeleportar(org.bukkit.event.player.PlayerTeleportEvent e) {
        comandos.teleportou(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ proteção

    private boolean protegido(Block b) {
        Portal.Pos pos = Portal.Pos.de(b);
        return miolo.containsKey(pos) || moldura.containsKey(pos);
    }

    /** Sem isto o Minecraft desfaz a textura do Nether quando a moldura não é de obsidiana. */
    @EventHandler(ignoreCancelled = true)
    public void aoFisica(BlockPhysicsEvent e) {
        if (!miolo.isEmpty() && perto(e.getBlock()) && protegido(e.getBlock())) e.setCancelled(true);
    }

    /** A água do portal não escorre, e nenhum líquido entra no portal. */
    @EventHandler(ignoreCancelled = true)
    public void aoFluir(BlockFromToEvent e) {
        if (miolo.isEmpty()) return;
        Block de = e.getBlock(), para = e.getToBlock();
        if (!perto(de) && !perto(para)) return;
        if (miolo.containsKey(Portal.Pos.de(de)) || miolo.containsKey(Portal.Pos.de(para))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoQuebrar(BlockBreakEvent e) {
        Portal p = noBloco(e.getBlock());
        if (p == null) return;
        Player j = e.getPlayer();
        if (!j.hasPermission(Permissoes.WARP_PORTAL)) {
            e.setCancelled(true);
            mod.msg(j, "portal-protegido");
            return;
        }
        if (miolo.containsKey(Portal.Pos.de(e.getBlock()))) e.setCancelled(true); // o miolo é limpo por inteiro abaixo
        remover(p, true);
        mod.salvarDados();
        mod.msg(j, "portal-quebrado", "warp", exibicao(p));
    }

    @EventHandler(ignoreCancelled = true)
    public void aoColocar(BlockPlaceEvent e) {
        if (!miolo.isEmpty() && miolo.containsKey(Portal.Pos.de(e.getBlock()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoEncherBalde(PlayerBucketFillEvent e) {
        if (!miolo.isEmpty() && miolo.containsKey(Portal.Pos.de(e.getBlock()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoEsvaziarBalde(PlayerBucketEmptyEvent e) {
        if (!miolo.isEmpty() && miolo.containsKey(Portal.Pos.de(e.getBlock()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoExplodirEntidade(EntityExplodeEvent e) {
        if (!portais.isEmpty()) e.blockList().removeIf(this::protegido);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoExplodirBloco(BlockExplodeEvent e) {
        if (!portais.isEmpty()) e.blockList().removeIf(this::protegido);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoQueimar(BlockBurnEvent e) {
        if (!portais.isEmpty() && protegido(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoEmpurrar(BlockPistonExtendEvent e) {
        if (portais.isEmpty()) return;
        for (Block b : e.getBlocks()) {
            if (protegido(b) || protegido(b.getRelative(e.getDirection()))) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoPuxar(BlockPistonRetractEvent e) {
        if (portais.isEmpty()) return;
        for (Block b : e.getBlocks()) {
            if (protegido(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
