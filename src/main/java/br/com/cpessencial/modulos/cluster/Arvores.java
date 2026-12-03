package br.com.cpessencial.modulos.cluster;

import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Regras dos grupos de árvore do Cluster (cluster.yml > arvores), herdadas do antigo módulo Árvores:
 * só derruba árvores naturais (tronco sobre o solo e com folhas naturais encostadas, então casas e construções
 * de madeira ficam a salvo), replanta a muda da mesma espécie e protege a muda replantada até ela crescer.
 */
final class Arvores implements Listener {

    private static final BlockFace[] FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private final ClusterModulo mod;
    private final ConfigArquivo dados;
    /** Mudas plantadas pelo módulo: "mundo;x;y;z". */
    private final Set<String> mudas = new LinkedHashSet<>();

    Arvores(ClusterModulo mod, ConfigArquivo dados) {
        this.mod = mod;
        this.dados = dados;
    }

    void carregar() {
        mudas.clear();
        mudas.addAll(dados.yaml().getStringList("mudas-protegidas"));
    }

    void salvar() {
        dados.yaml().set("mudas-protegidas", mudas.isEmpty() ? null : new ArrayList<>(mudas));
        dados.salvar();
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("arvores");
        return s != null ? s : mod.conf().createSection("arvores");
    }

    // ------------------------------------------------------------------ regras

    private boolean solo(Block b) {
        for (String s : conf().getStringList("solos")) if (s.equalsIgnoreCase(b.getType().name())) return true;
        return false;
    }

    /** Folha natural (as colocadas por jogadores ficam "persistentes" e não contam) ou bloco de "folha" do Nether. */
    private static boolean folhaNatural(Block b) {
        Material m = b.getType();
        if (Tag.WART_BLOCKS.isTagged(m) || m == Material.SHROOMLIGHT) return true;
        if (!Tag.LEAVES.isTagged(m)) return false;
        return !(b.getBlockData() instanceof Leaves l) || !l.isPersistent();
    }

    /** "OAK", "DARK_OAK", "CRIMSON"... a partir do tipo de tronco (inclui descascado, madeira e caule). */
    static String especie(Material m) {
        String n = m.name();
        if (n.startsWith("STRIPPED_")) n = n.substring("STRIPPED_".length());
        for (String suf : new String[]{"_LOG", "_WOOD", "_STEM", "_HYPHAE"}) {
            if (n.endsWith(suf)) return n.substring(0, n.length() - suf.length());
        }
        return n;
    }

    /** Muda correspondente à espécie (null = espécie sem muda). */
    static Material muda(String especie) {
        return switch (especie) {
            case "MANGROVE" -> Material.MANGROVE_PROPAGULE;
            case "CRIMSON" -> Material.CRIMSON_FUNGUS;
            case "WARPED" -> Material.WARPED_FUNGUS;
            default -> Material.matchMaterial(especie + "_SAPLING");
        };
    }

    private static boolean ehMuda(Material m) {
        return Tag.SAPLINGS.isTagged(m) || m == Material.MANGROVE_PROPAGULE || m == Material.CRIMSON_FUNGUS || m == Material.WARPED_FUNGUS;
    }

    private static String chave(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    // ------------------------------------------------------------------ derrubada

    /**
     * Troncos da árvore (o primeiro é a base), ou null se não for uma árvore natural: precisa estar apoiada
     * no solo (com apenas-pela-base), ter folhas naturais e não passar do limite do grupo.
     */
    List<Block> troncos(Block base, Grupo g) {
        if (conf().getBoolean("apenas-pela-base", true) && !solo(base.getRelative(BlockFace.DOWN))) return null;
        int limite = g.limite();
        String esp = especie(base.getType());
        Set<Block> troncos = new LinkedHashSet<>();
        Deque<Block> fila = new ArrayDeque<>();
        troncos.add(base);
        fila.add(base);
        while (!fila.isEmpty()) {
            Block b = fila.poll();
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = 0; dy <= 1; dy++) // nunca desce abaixo da base
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block v = b.getRelative(dx, dy, dz);
                        if (v.getY() < base.getY() || troncos.contains(v) || !g.temBloco(v.getType())) continue;
                        if (g.mesmoTipo() && !especie(v.getType()).equals(esp)) continue;
                        troncos.add(v);
                        if (troncos.size() > limite) return null; // grande demais: provavelmente construção
                        fila.add(v);
                    }
        }
        int minimo = Math.max(0, conf().getInt("folhas-minimas", 4));
        if (contarFolhas(troncos, minimo) < minimo) return null; // sem folhas naturais: não é árvore
        return new ArrayList<>(troncos);
    }

    private int contarFolhas(Set<Block> troncos, int bastam) {
        Set<Block> folhas = new HashSet<>();
        for (Block t : troncos) {
            for (BlockFace f : FACES) {
                Block v = t.getRelative(f);
                if (folhaNatural(v)) {
                    folhas.add(v);
                    if (folhas.size() >= bastam) return folhas.size();
                }
            }
        }
        return folhas.size();
    }

    /** Onde e o que replantar depois de derrubar uma árvore. */
    record Replantio(List<Block> posicoes, Material muda) {}

    /**
     * Onde replantar: os troncos da camada de baixo, apoiados no solo. Lido antes de quebrar (depois, os
     * troncos viram ar e não dá mais para saber a espécie). null = não replantar.
     */
    Replantio replantio(Block base, List<Block> outros) {
        if (!conf().getBoolean("replantar.ativado", true)) return null;
        Material tipo = muda(especie(base.getType()));
        if (tipo == null) return null;
        List<Block> l = new ArrayList<>();
        if (solo(base.getRelative(BlockFace.DOWN))) l.add(base);
        for (Block t : outros) if (t.getY() == base.getY() && solo(t.getRelative(BlockFace.DOWN))) l.add(t);
        return l.isEmpty() ? null : new Replantio(l, tipo);
    }

    void replantarDepois(Replantio r) {
        long atraso = Math.max(1, conf().getLong("replantar.atraso-segundos", 1) * 20);
        // na região dos blocos (no Folia, cada região do mundo tem a sua thread)
        br.com.cpessencial.core.Agenda.depois(mod.plugin(), () -> br.com.cpessencial.core.Agenda.noLocal(mod.plugin(),
                r.posicoes().getFirst().getLocation(), () -> replantar(r.posicoes(), r.muda())), atraso);
    }

    private void replantar(List<Block> posicoes, Material tipo) {
        BlockData dadosMuda = tipo.createBlockData();
        boolean mudou = false;
        for (Block b : posicoes) {
            if (!b.getType().isAir() || !solo(b.getRelative(BlockFace.DOWN)) || !b.canPlace(dadosMuda)) continue;
            b.setBlockData(dadosMuda);
            mudas.add(chave(b));
            mudou = true;
        }
        if (mudou) salvar();
    }

    // ------------------------------------------------------------------ folhas da árvore derrubada

    /**
     * Quebra as folhas da árvore derrubada que iam cair sozinhas com o tempo (sem tronco por perto), para o lugar
     * ficar livre e a muda nova crescer sem bloqueio. Espera alguns ticks: o Minecraft recalcula a distância de cada
     * folha até o tronco mais próximo aos poucos (uma camada por tick). Folhas de árvores vizinhas, que ainda têm
     * tronco por perto, ficam; folhas colocadas por jogadores (persistentes) nunca são quebradas.
     * <p>
     * Os itens caem no chão, como quando as folhas caem sozinhas (mudas, gravetos, maçãs): não vão para o inventário.
     * Cada folha passa pelo evento de folha caindo do Minecraft, então plugins de proteção que barram folhas caindo
     * continuam valendo. Espalhado pelos ticks, como a quebra dos troncos.
     */
    void quebrarFolhasDepois(List<Block> troncos, Player p) {
        if (!conf().getBoolean("quebrar-folhas", true) || troncos.isEmpty()) return;
        int maximo = Math.max(1, conf().getInt("folhas-maximas", 300));
        int porTick = Math.max(0, mod.conf().getInt("blocos-por-tick", 8));
        int quantos = porTick == 0 ? Integer.MAX_VALUE : porTick * 2; // folha é leve: o dobro dos troncos por tick
        org.bukkit.Location onde = troncos.getFirst().getLocation();
        br.com.cpessencial.core.Agenda.depois(mod.plugin(), () -> br.com.cpessencial.core.Agenda.noLocal(mod.plugin(), onde, () -> {
            List<Block> folhas = folhasSoltas(troncos, maximo);
            if (folhas.isEmpty()) return;
            int[] i = {0};
            br.com.cpessencial.core.Agenda.Tarefa[] t = new br.com.cpessencial.core.Agenda.Tarefa[1];
            Runnable passo = () -> {
                for (int n = 0; n < quantos && i[0] < folhas.size(); n++) quebrarFolha(folhas.get(i[0]++));
                if (i[0] >= folhas.size() && t[0] != null) t[0].cancel();
            };
            t[0] = br.com.cpessencial.core.Agenda.noLocalRepetir(mod.plugin(), onde, passo, 1L, 1L);
        }), 10L);
    }

    /** Folhas naturais ligadas à árvore derrubada que já não têm tronco por perto (distância 7 = vão cair). */
    private List<Block> folhasSoltas(List<Block> troncos, int maximo) {
        Set<Block> vistas = new HashSet<>();
        Deque<Block> fila = new ArrayDeque<>();
        List<Block> soltas = new ArrayList<>();
        for (Block t : troncos) {
            for (BlockFace f : FACES) {
                Block v = t.getRelative(f);
                if (vistas.add(v) && folhaQueCai(v)) fila.add(v);
            }
        }
        while (!fila.isEmpty() && soltas.size() < maximo) {
            Block b = fila.poll();
            soltas.add(b);
            for (BlockFace f : FACES) {
                Block v = b.getRelative(f);
                if (vistas.add(v) && folhaQueCai(v)) fila.add(v);
            }
        }
        return soltas;
    }

    private static boolean folhaQueCai(Block b) {
        return Tag.LEAVES.isTagged(b.getType()) && b.getBlockData() instanceof Leaves l && !l.isPersistent() && l.getDistance() >= 7;
    }

    private static void quebrarFolha(Block b) {
        if (!folhaQueCai(b)) return; // já caiu, foi quebrada ou ganhou um tronco por perto
        org.bukkit.event.block.LeavesDecayEvent ev = new org.bukkit.event.block.LeavesDecayEvent(b);
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) return;
        b.breakNaturally(); // itens no chão, sem som, como a folha caindo sozinha no Minecraft
    }

    // ------------------------------------------------------------------ proteção das mudas replantadas

    /** Muda plantada pelo módulo que ainda existe (limpa registros de mudas que cresceram ou sumiram). */
    private boolean mudaProtegida(Block b) {
        if (mudas.isEmpty()) return false;
        String k = chave(b);
        if (!mudas.contains(k)) return false;
        if (!ehMuda(b.getType())) {
            mudas.remove(k);
            salvar();
            return false;
        }
        return true;
    }

    private boolean protecaoLigada() {
        return conf().getBoolean("mudas-protegidas", true) && !mudas.isEmpty();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void aoQuebrarMuda(BlockBreakEvent e) {
        if (mudas.isEmpty()) return;
        Block b = e.getBlock();
        Player p = e.getPlayer();
        boolean muda = mudaProtegida(b);
        boolean soloDeMuda = !muda && mudaProtegida(b.getRelative(BlockFace.UP));
        if (!muda && !soloDeMuda) return;
        if (!conf().getBoolean("mudas-protegidas", true) || p.hasPermission(Permissoes.CLUSTER_QUEBRAR_MUDAS)) {
            if (muda) {
                mudas.remove(chave(b)); // quebrada por quem pode: deixa de ser protegida
                salvar();
            }
            return;
        }
        e.setCancelled(true);
        mod.msg(p, muda ? "muda-protegida" : "solo-da-muda-protegido");
    }

    /** A muda cresceu: deixa de ser protegida (a árvore nova é uma árvore comum). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoCrescer(StructureGrowEvent e) {
        if (mudas.isEmpty()) return;
        boolean mudou = mudas.remove(chave(e.getLocation().getBlock()));
        World w = e.getWorld();
        for (BlockState s : e.getBlocks()) mudou |= mudas.remove(w.getName() + ";" + s.getX() + ";" + s.getY() + ";" + s.getZ());
        if (mudou) salvar();
    }

    @EventHandler(ignoreCancelled = true)
    public void aoFluir(BlockFromToEvent e) {
        if (protecaoLigada() && mudaProtegida(e.getToBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoBalde(PlayerBucketEmptyEvent e) {
        if (!protecaoLigada() || e.getPlayer().hasPermission(Permissoes.CLUSTER_QUEBRAR_MUDAS)) return;
        if (mudaProtegida(e.getBlock())) {
            e.setCancelled(true);
            mod.msg(e.getPlayer(), "muda-protegida");
        }
    }

    private boolean afetaMuda(Block b) {
        return mudaProtegida(b) || mudaProtegida(b.getRelative(BlockFace.UP));
    }

    @EventHandler(ignoreCancelled = true)
    public void aoExplodir(EntityExplodeEvent e) {
        if (protecaoLigada()) e.blockList().removeIf(this::afetaMuda);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoExplodirBloco(BlockExplodeEvent e) {
        if (protecaoLigada()) e.blockList().removeIf(this::afetaMuda);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoEmpurrar(BlockPistonExtendEvent e) {
        if (!protecaoLigada()) return;
        for (Block b : e.getBlocks()) {
            if (afetaMuda(b) || mudaProtegida(b.getRelative(e.getDirection()))) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoPuxar(BlockPistonRetractEvent e) {
        if (!protecaoLigada()) return;
        for (Block b : e.getBlocks()) {
            if (afetaMuda(b)) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
