package br.com.cpessencial.modulos.cluster;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cluster: quebrar um bloco de um grupo (minérios, troncos...) com a ferramenta certa quebra
 * junto todos os blocos iguais encostados nele, como se o jogador quebrasse um por um (respeita proteção de
 * terreno, gasta a ferramenta com Inquebrável, vale Fortuna e Toque Suave e solta a experiência normal).
 * <p>
 * Os grupos ficam em cluster.yml > grupos. O grupo de árvores usa as regras de árvore natural (só derruba
 * árvores de verdade, replanta a muda e protege a muda replantada): veja {@link Arvores}.
 * Cada jogador liga/desliga o Cluster, escolhe os grupos e como ativa no /cluster ({@link MenuCluster}).
 */
public final class ClusterModulo extends Modulo {

    /** Quebras em andamento: o jogador e o que está sendo quebrado por ele. */
    private final Map<UUID, Sessao> sessoes = new HashMap<>();
    private final Map<UUID, Long> esperaAte = new HashMap<>();
    private final Map<String, Grupo> grupos = new java.util.LinkedHashMap<>();
    private ConfigArquivo dados;
    private Preferencias preferencias;
    private Arvores arvores;

    public ClusterModulo(CpEssencial plugin) {
        super(plugin, "cluster", "Cluster");
        permissoesAntigas();
    }

    /**
     * Permissões do antigo módulo Árvores: quem já as deu no plugin de permissões continua com o Cluster.
     * Registradas aqui (e não no plugin.yml) para não aparecerem como permissões a mais nas listas.
     */
    private static void permissoesAntigas() {
        var pm = Bukkit.getPluginManager();
        String[][] pares = {
                {"cpessencial.arvores.usar", Permissoes.CLUSTER_USAR},
                {"cpessencial.arvores.quebrar-mudas", Permissoes.CLUSTER_QUEBRAR_MUDAS},
                {"cpessencial.arvores.*", "cpessencial.cluster.*"}};
        for (String[] p : pares) {
            if (pm.getPermission(p[0]) != null) continue;
            pm.addPermission(new org.bukkit.permissions.Permission(p[0], "Nome antigo de " + p[1] + " (módulo Árvores)",
                    org.bukkit.permissions.PermissionDefault.FALSE, Map.of(p[1], true)));
        }
    }

    @Override
    protected void registrarComandos() {
        comando("cluster", Permissoes.CLUSTER_USAR, "[ligar|desligar]", this::cluster, "cluster")
                .descricao("Menu do Cluster: liga/desliga, escolhe os grupos e como ativar")
                .sugestoes(c -> c.digitando() == 0 ? List.of("ligar", "desligar") : List.of());
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/cluster.yml", false);
        preferencias = new Preferencias(dados);
        arvores = new Arvores(this, dados);
        arvores.carregar();
        Bukkit.getPluginManager().registerEvents(arvores, plugin);
        lerGrupos();
    }

    @Override
    protected void aoDesativar() {
        for (Sessao s : new ArrayList<>(sessoes.values())) s.terminar();
        sessoes.clear();
        if (arvores != null) {
            org.bukkit.event.HandlerList.unregisterAll(arvores);
            arvores.salvar();
        }
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // desligado
        lerGrupos();
    }

    private void lerGrupos() {
        grupos.clear();
        var sec = conf().getConfigurationSection("grupos");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            var g = sec.getConfigurationSection(id);
            if (g == null) continue;
            Grupo grupo = Grupo.ler(id, g, conf().getInt("limite-de-blocos", 64), plugin.getLogger());
            if (!grupo.blocos().isEmpty()) grupos.put(id, grupo);
        }
    }

    // ------------------------------------------------------------------ acesso (menu)

    org.bukkit.plugin.Plugin plugin() {
        return plugin;
    }

    Map<String, Grupo> grupos() {
        return grupos;
    }

    Preferencias preferencias() {
        return preferencias;
    }

    /** O jogador pode escolher no /cluster (cluster.yml > jogador-escolhe). */
    boolean jogadorEscolhe() {
        return conf().getBoolean("jogador-escolhe", true);
    }

    /** Ativação padrão do servidor: em-pe, agachado ou sempre. */
    String ativacaoPadrao() {
        return Ativacao.normalizar(conf().getString("ativacao", "em-pe"), "em-pe");
    }

    /** Como o Cluster ativa para este jogador neste grupo (o grupo pode fixar a dele). */
    String ativacao(Player p, Grupo g) {
        if (g != null && g.ativacao() != null) return g.ativacao();
        String escolhida = jogadorEscolhe() ? preferencias.ativacao(p.getUniqueId()) : null;
        return escolhida != null ? escolhida : ativacaoPadrao();
    }

    // ------------------------------------------------------------------ /cluster

    private void cluster(Ctx c) {
        Player p = c.jogador();
        String a = c.arg(0);
        if (a == null) {
            new MenuCluster(this, p).abrir();
            return;
        }
        if (!jogadorEscolhe()) throw Falha.msg("cluster-escolha-fixa");
        switch (a.toLowerCase(Locale.ROOT)) {
            case "ligar", "on" -> {
                preferencias.ligar(p.getUniqueId(), true);
                c.msg("cluster-ligado");
            }
            case "desligar", "off" -> {
                preferencias.ligar(p.getUniqueId(), false);
                c.msg("cluster-desligado");
            }
            default -> throw Falha.uso();
        }
    }

    // ------------------------------------------------------------------ quebra

    /** Grupo que vale para este bloco com esta ferramenta, para este jogador (null = nenhum). */
    private Grupo grupoPara(Player p, Block b, ItemStack mao) {
        for (Grupo g : grupos.values()) {
            if (!g.ativado() || !g.temBloco(b.getType()) || !g.ferramentaServe(mao)) continue;
            if (g.permissao() != null && !p.hasPermission(g.permissao())) continue;
            if (jogadorEscolhe() && preferencias.grupoDesligado(p.getUniqueId(), g.id())) continue;
            return g;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoQuebrar(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Sessao s = sessoes.get(p.getUniqueId());
        if (s != null) {
            s.experiencia(e);
            return;
        }
        Block b = e.getBlock();
        if (!p.hasPermission(Permissoes.CLUSTER_USAR)) return;
        if (p.getGameMode() == GameMode.CREATIVE && !conf().getBoolean("funcionar-no-criativo", false)) return;
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.ADVENTURE) return;
        if (jogadorEscolhe() && !preferencias.ligado(p.getUniqueId())) return;
        ItemStack mao = p.getInventory().getItemInMainHand();
        Grupo g = grupoPara(p, b, mao);
        if (g == null) return;
        if (!Ativacao.ativa(ativacao(p, g), p.isSneaking())) return;
        if (conf().getBoolean("exigir-ferramenta-certa", true) && !b.isPreferredTool(mao)) return;
        Long ate = esperaAte.get(p.getUniqueId());
        if (ate != null && ate > System.currentTimeMillis()) return; // em espera: quebra normal

        List<Block> blocos = g.arvore() ? arvores.troncos(b, g) : veio(b, g);
        if (blocos == null || blocos.size() <= 1) return;
        blocos.remove(b); // o bloco clicado o Minecraft já está quebrando
        s = new Sessao(p, g, b, blocos);
        sessoes.put(p.getUniqueId(), s);
        s.experiencia(e); // a do bloco clicado também segue o destino-da-experiencia
        s.comecar();
    }

    /** Blocos do veio: os do mesmo grupo (e do mesmo tipo, se o grupo pede) encostados, até o limite. */
    private List<Block> veio(Block origem, Grupo g) {
        int raio = Math.clamp(conf().getInt("raio-de-busca", 1), 1, 3);
        String familia = Grupo.familia(origem.getType());
        Set<Block> achados = new LinkedHashSet<>();
        Deque<Block> fila = new ArrayDeque<>();
        achados.add(origem);
        fila.add(origem);
        int limite = g.limite();
        while (!fila.isEmpty() && achados.size() < limite) {
            Block b = fila.poll();
            for (int dx = -raio; dx <= raio && achados.size() < limite; dx++)
                for (int dy = -raio; dy <= raio && achados.size() < limite; dy++)
                    for (int dz = -raio; dz <= raio && achados.size() < limite; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block v = b.getRelative(dx, dy, dz);
                        if (achados.contains(v) || !g.temBloco(v.getType())) continue;
                        if (g.mesmoTipo() && !Grupo.familia(v.getType()).equals(familia)) continue;
                        achados.add(v);
                        fila.add(v);
                    }
        }
        return new ArrayList<>(achados);
    }

    /** Leva os itens para onde o destino-dos-itens manda. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void aoSoltarItens(BlockDropItemEvent e) {
        Sessao s = sessoes.get(e.getPlayer().getUniqueId());
        if (s != null) s.itens(e);
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        Sessao s = sessoes.get(e.getPlayer().getUniqueId());
        if (s != null) s.terminar();
        esperaAte.remove(e.getPlayer().getUniqueId()); // não acumula quem já saiu
    }

    // ------------------------------------------------------------------ uma quebra em andamento

    private final class Sessao {
        private final Player p;
        private final Grupo g;
        private final Location origem;
        private final List<Block> fila;
        private final ItemStack ferramenta;
        private final Integer danoAntes;
        private final String destinoItens;
        private final boolean xpParaJogador;
        private final double fomeExtra;
        private final boolean proteger;
        private final Arvores.Replantio replantio;
        private final boolean som;
        private final boolean particulas;
        private final float volume;
        private final List<Block> troncos;
        private br.com.cpessencial.core.Agenda.Tarefa tarefa;
        private int quebrados = 1;
        private int proximo;
        private boolean terminou;
        private boolean avisouFerramenta;

        Sessao(Player p, Grupo g, Block origem, List<Block> fila) {
            this.p = p;
            this.g = g;
            this.origem = origem.getLocation().toCenterLocation();
            this.fila = fila;
            this.ferramenta = p.getInventory().getItemInMainHand();
            this.danoAntes = ferramenta.getItemMeta() instanceof Damageable d ? d.getDamage() : null;
            String destino = conf().getString("destino-dos-itens", "inventario").toLowerCase(Locale.ROOT);
            this.destinoItens = destino.equals("arvore") ? "bloco" : destino; // nome antigo (módulo Árvores)
            this.xpParaJogador = !conf().getString("destino-da-experiencia", "jogador").equalsIgnoreCase("bloco");
            this.fomeExtra = Math.max(0, conf().getDouble("fome-extra-por-bloco", 0));
            this.proteger = conf().getBoolean("proteger-ferramenta", true);
            this.replantio = g.arvore() ? arvores.replantio(origem, fila) : null;
            this.som = conf().getBoolean("efeitos.som", true);
            this.particulas = conf().getBoolean("efeitos.particulas", true);
            this.volume = (float) Math.clamp(conf().getDouble("efeitos.volume", 0.8), 0.0, 1.0);
            // as posições da árvore, para achar as folhas dela depois de derrubar (o bloco clicado também)
            this.troncos = g.arvore() ? new ArrayList<>(fila) : null;
            if (troncos != null) troncos.add(origem);
        }

        void comecar() {
            int porTick = Math.max(0, conf().getInt("blocos-por-tick", 8));
            // começa no próximo tick: o bloco clicado termina de quebrar antes
            // na thread do jogador: os blocos são os de perto dele e os itens vão para o inventário dele (Folia)
            tarefa = br.com.cpessencial.core.Agenda.noJogadorRepetir(plugin, p, () -> passo(porTick == 0 ? Integer.MAX_VALUE : porTick), 1L, 1L);
        }

        private void passo(int quantos) {
            int sons = 0;
            try {
                for (int n = 0; n < quantos && proximo < fila.size(); n++) {
                    Block b = fila.get(proximo++);
                    if (!p.isOnline() || !podeContinuar()) {
                        proximo = fila.size();
                        break;
                    }
                    if (!g.temBloco(b.getType())) continue; // já foi quebrado ou mudou
                    org.bukkit.block.data.BlockData antes = (som || particulas) ? b.getBlockData() : null;
                    if (p.breakBlock(b)) {
                        quebrados++;
                        if (fomeExtra > 0) p.setExhaustion(p.getExhaustion() + (float) fomeExtra);
                        if (antes != null && efeito(b, antes, sons < SONS_POR_TICK)) sons++;
                    }
                }
            } catch (RuntimeException e) {
                proximo = fila.size();
                throw e;
            } finally {
                if (proximo >= fila.size()) terminar();
            }
        }

        /**
         * O Minecraft mostra o som e as partículas da quebra para todos MENOS para quem quebrou (o jogo dele faria
         * isso sozinho, mas só faz no bloco que ele mesmo clicou). Aqui o próprio jogador vê e ouve os blocos que o
         * Cluster quebra: as partículas de cada bloco e o som de até {@value #SONS_POR_TICK} blocos por tick (com tons
         * um pouco diferentes, para soar como vários blocos sem virar barulho).
         * Só para ele: os outros já recebem o efeito normal do Minecraft.
         */
        private boolean efeito(Block b, org.bukkit.block.data.BlockData antes, boolean tocarSom) {
            Location centro = b.getLocation().add(0.5, 0.5, 0.5);
            if (particulas) p.spawnParticle(Particle.BLOCK, centro, 12, 0.25, 0.25, 0.25, 0, antes);
            if (!som || !tocarSom || volume <= 0) return false;
            Sound s = antes.getSoundGroup().getBreakSound();
            p.playSound(centro, s, SoundCategory.BLOCKS, volume, 0.85f + (float) Math.random() * 0.3f);
            return true;
        }

        private static final int SONS_POR_TICK = 3;

        /** A ferramenta continua na mão e não está para quebrar. */
        private boolean podeContinuar() {
            ItemStack mao = p.getInventory().getItemInMainHand();
            if (mao.getType() != ferramenta.getType() || !g.ferramentaServe(mao)) return false;
            if (proteger && conf().getBoolean("gastar-durabilidade", true) && mao.getItemMeta() instanceof Damageable d) {
                int max = mao.getType().getMaxDurability();
                if (max > 0 && max - d.getDamage() <= 1) {
                    if (!avisouFerramenta) msg(p, "cluster-ferramenta-protegida");
                    avisouFerramenta = true;
                    return false;
                }
            }
            return true;
        }

        void experiencia(BlockBreakEvent e) {
            if (!xpParaJogador || e.getExpToDrop() <= 0) return;
            p.giveExp(e.getExpToDrop(), true); // conserta com Remendo, como as bolinhas
            e.setExpToDrop(0);
        }

        void itens(BlockDropItemEvent e) {
            switch (destinoItens) {
                case "inventario" -> {
                    for (Item item : e.getItems()) {
                        for (ItemStack sobra : p.getInventory().addItem(item.getItemStack()).values()) {
                            p.getWorld().dropItemNaturally(p.getLocation(), sobra);
                        }
                    }
                    e.getItems().clear();
                }
                case "jogador" -> {
                    for (Item item : e.getItems()) p.getWorld().dropItemNaturally(p.getLocation(), item.getItemStack());
                    e.getItems().clear();
                }
                case "origem" -> {
                    for (Item item : e.getItems()) br.com.cpessencial.core.Agenda.teleportar(item, origem);
                }
                default -> {
                    // "bloco": cada item cai onde o bloco estava (como no Minecraft)
                }
            }
        }

        void terminar() {
            if (terminou) return;
            terminou = true;
            if (tarefa != null) tarefa.cancel();
            sessoes.remove(p.getUniqueId(), this);
            if (!conf().getBoolean("gastar-durabilidade", true) && danoAntes != null && p.isOnline()) {
                ItemStack mao = p.getInventory().getItemInMainHand();
                if (mao.getType() == ferramenta.getType()) mao.editMeta(Damageable.class, d -> d.setDamage(danoAntes));
            }
            long espera = Math.max(0, conf().getLong("cooldown-segundos", 1));
            if (espera > 0 && !p.hasPermission(Permissoes.BYPASS_COOLDOWN)) esperaAte.put(p.getUniqueId(), System.currentTimeMillis() + espera * 1000);
            if (p.isOnline()) msg(p, "cluster-quebrados", "quantidade", quebrados, "grupo", MenuCluster.nomeDoGrupo(ClusterModulo.this, g));
            if (replantio != null) arvores.replantarDepois(replantio);
            if (troncos != null && quebrados > 1) arvores.quebrarFolhasDepois(troncos, p);
        }
    }
}
