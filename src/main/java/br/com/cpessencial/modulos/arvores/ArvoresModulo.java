package br.com.cpessencial.modulos.arvores;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Árvores (estilo TreeAssist): com um machado, quebrar o tronco da base derruba a árvore inteira,
 * entrega a madeira ao jogador e replanta a muda (reflorestamento, sem árvores "flutuando").
 *
 * Só derruba árvores naturais: o tronco precisa estar sobre terra e ter folhas naturais encostadas
 * (folhas colocadas por jogadores não contam), então casas e construções de madeira ficam a salvo.
 * As mudas replantadas pelo módulo podem ser protegidas contra quebra (configurável).
 */
public final class ArvoresModulo extends Modulo {

    private static final BlockFace[] FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    /** Jogadores com uma derrubada em andamento (evita processar os próprios blocos quebrados pelo módulo). */
    private final Set<UUID> derrubando = new HashSet<>();
    /** Mudas plantadas pelo módulo: "mundo;x;y;z". */
    private final Set<String> mudas = new LinkedHashSet<>();
    private ConfigArquivo dados;

    public ArvoresModulo(CpEssencial plugin) {
        super(plugin, "arvores", "Árvores");
    }

    @Override
    protected void registrarComandos() {
        // sem comandos: funciona quebrando a árvore com um machado
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/arvores.yml");
        mudas.clear();
        mudas.addAll(dados.yaml().getStringList("mudas-protegidas"));
    }

    @Override
    protected void aoDesativar() {
        salvarMudas();
    }

    private void salvarMudas() {
        if (dados == null) return;
        dados.yaml().set("mudas-protegidas", new ArrayList<>(mudas));
        dados.salvar();
    }

    // ------------------------------------------------------------------ regras

    private boolean ferramentaValida(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        for (String f : conf().getStringList("ferramentas")) {
            if (f.equalsIgnoreCase("QUALQUER_MACHADO") && Tag.ITEMS_AXES.isTagged(item.getType())) return true;
            if (f.equalsIgnoreCase(item.getType().name())) return true;
        }
        return false;
    }

    private boolean solo(Block b) {
        for (String s : conf().getStringList("solos")) if (s.equalsIgnoreCase(b.getType().name())) return true;
        return false;
    }

    private static boolean tronco(Material m) {
        return Tag.LOGS.isTagged(m);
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

    /** Troncos da árvore: todos os troncos da mesma espécie encostados (inclusive na diagonal), acima da base. */
    private Set<Block> mapearTroncos(Block base, int limite) {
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
                        if (v.getY() < base.getY() || troncos.contains(v)) continue;
                        if (!tronco(v.getType()) || !especie(v.getType()).equals(esp)) continue;
                        troncos.add(v);
                        if (troncos.size() > limite) return troncos; // grande demais: tratado como construção
                        fila.add(v);
                    }
        }
        return troncos;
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

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void aoQuebrarTronco(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block base = e.getBlock();
        if (derrubando.contains(p.getUniqueId()) || !tronco(base.getType())) return;
        if (!p.hasPermission(Permissoes.ARVORES_USAR)) return;
        if (p.getGameMode() == GameMode.CREATIVE && !conf().getBoolean("funcionar-no-criativo", false)) return;
        if (p.isSneaking() && conf().getBoolean("agachar-quebra-normal", true)) return;
        if (!ferramentaValida(p.getInventory().getItemInMainHand())) return;
        if (conf().getBoolean("apenas-pela-base", true) && !solo(base.getRelative(BlockFace.DOWN))) return;

        int limite = Math.max(1, conf().getInt("limite-de-troncos", 300));
        Set<Block> troncos = mapearTroncos(base, limite);
        if (troncos.size() > limite) return; // grande demais: provavelmente construção
        int minimo = Math.max(0, conf().getInt("folhas-minimas", 4));
        if (contarFolhas(troncos, minimo) < minimo) return; // sem folhas naturais: não é árvore

        // posições para replantar: troncos da camada de baixo, apoiados no solo
        Material tipoMuda = muda(especie(base.getType()));
        List<Block> replantio = new ArrayList<>();
        for (Block t : troncos) {
            if (t.getY() == base.getY() && solo(t.getRelative(BlockFace.DOWN))) replantio.add(t);
        }

        // o bloco clicado quebra normalmente agora; o resto no próximo tick, como se o jogador quebrasse
        // (respeita plugins de proteção, gasta o machado e solta os itens normais)
        UUID id = p.getUniqueId();
        derrubando.add(id);
        ItemStack ferramenta = p.getInventory().getItemInMainHand();
        Integer danoAntes = ferramenta.getItemMeta() instanceof Damageable d ? d.getDamage() : null;
        troncos.remove(base);
        Bukkit.getScheduler().runTask(plugin, () -> {
            int quebrados = 1;
            try {
                for (Block t : troncos) {
                    if (!p.isOnline() || !ferramentaValida(p.getInventory().getItemInMainHand())) break; // machado quebrou/trocou
                    if (!tronco(t.getType())) continue;
                    if (p.breakBlock(t)) quebrados++;
                }
                if (!conf().getBoolean("gastar-durabilidade", true) && danoAntes != null) {
                    ItemStack mao = p.getInventory().getItemInMainHand();
                    if (ferramentaValida(mao)) mao.editMeta(Damageable.class, d -> d.setDamage(danoAntes));
                }
            } finally {
                derrubando.remove(id);
            }
            msg(p, "arvore-derrubada", "quantidade", quebrados);
            if (conf().getBoolean("replantar.ativado", true) && tipoMuda != null && !replantio.isEmpty()) {
                long atraso = Math.max(1, conf().getLong("replantar.atraso-segundos", 1) * 20);
                Bukkit.getScheduler().runTaskLater(plugin, () -> replantar(replantio, tipoMuda), atraso);
            }
        });
    }

    /** Leva os itens das madeiras derrubadas direto para o inventário (ou para o pé do jogador). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void aoSoltarItens(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        if (!derrubando.contains(p.getUniqueId()) || !tronco(e.getBlockState().getType())) return;
        String destino = conf().getString("destino-dos-itens", "inventario").toLowerCase(Locale.ROOT);
        if (destino.equals("arvore")) return; // comportamento normal: caem onde estavam os blocos
        for (Item item : e.getItems()) {
            ItemStack stack = item.getItemStack();
            if (destino.equals("inventario")) {
                for (ItemStack sobra : p.getInventory().addItem(stack).values()) p.getWorld().dropItemNaturally(p.getLocation(), sobra);
            } else {
                p.getWorld().dropItemNaturally(p.getLocation(), stack); // "jogador": no pé do jogador
            }
        }
        e.getItems().clear();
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
        if (mudou) salvarMudas();
    }

    // ------------------------------------------------------------------ proteção das mudas replantadas

    /** Muda plantada pelo módulo que ainda existe (limpa registros de mudas que cresceram ou sumiram). */
    private boolean mudaProtegida(Block b) {
        if (mudas.isEmpty()) return false;
        String k = chave(b);
        if (!mudas.contains(k)) return false;
        if (!ehMuda(b.getType())) {
            mudas.remove(k);
            salvarMudas();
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
        if (!conf().getBoolean("mudas-protegidas", true) || p.hasPermission(Permissoes.ARVORES_QUEBRAR_MUDAS)) {
            if (muda) {
                mudas.remove(chave(b)); // quebrada por quem pode: deixa de ser protegida
                salvarMudas();
            }
            return;
        }
        e.setCancelled(true);
        msg(p, muda ? "muda-protegida" : "solo-da-muda-protegido");
    }

    /** A muda cresceu: deixa de ser protegida (a árvore nova é uma árvore comum). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoCrescer(StructureGrowEvent e) {
        if (mudas.isEmpty()) return;
        boolean mudou = mudas.remove(chave(e.getLocation().getBlock()));
        World w = e.getWorld();
        for (BlockState s : e.getBlocks()) mudou |= mudas.remove(w.getName() + ";" + s.getX() + ";" + s.getY() + ";" + s.getZ());
        if (mudou) salvarMudas();
    }

    @EventHandler(ignoreCancelled = true)
    public void aoFluir(BlockFromToEvent e) {
        if (protecaoLigada() && mudaProtegida(e.getToBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoBalde(PlayerBucketEmptyEvent e) {
        if (!protecaoLigada() || e.getPlayer().hasPermission(Permissoes.ARVORES_QUEBRAR_MUDAS)) return;
        if (mudaProtegida(e.getBlock())) {
            e.setCancelled(true);
            msg(e.getPlayer(), "muda-protegida");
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
