package br.com.cpessencial.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Bloqueio de mensagens do chat (silenciados, chat travado, chat lento, quem ainda não entrou na conta, presos...),
 * que funciona com QUALQUER plugin de chat.
 * <p>
 * Por que existe: o Paper dispara primeiro o evento antigo de chat ({@code AsyncPlayerChatEvent}) e só depois o novo
 * ({@code AsyncChatEvent}). Vários plugins de chat (principalmente os com canais) ouvem o evento antigo, cancelam a
 * mensagem original e mandam a deles por conta própria, sem olhar se outro plugin já tinha cancelado. Cancelar só o
 * evento novo, então, chegava tarde: a mensagem já tinha saído pelo plugin de chat.
 * <p>
 * Como funciona:
 * <ul>
 *   <li>a decisão é tomada uma vez por mensagem, no começo do evento antigo (prioridade LOWEST), e vale também para o
 *       evento novo (os dois rodam na mesma thread, um depois do outro);</li>
 *   <li>a mensagem bloqueada é cancelada nos dois eventos;</li>
 *   <li>os ouvintes de outros plugins que NÃO respeitam o cancelamento ({@code ignoreCancelled = false}) são
 *       "embrulhados": continuam recebendo todas as mensagens normais, mas não as que o cpEssencial bloqueou;</li>
 *   <li>comandos de canal dos plugins de chat (ex.: /g oi, /l oi) passam pelos mesmos filtros
 *       ({@link #canal(String)}).</li>
 * </ul>
 * Custo: uma consulta a um mapa por mensagem; nada roda no tick do servidor (o chat é assíncrono).
 */
public final class BloqueioChat implements Listener {

    /** Um filtro de um módulo. Roda na thread do chat (fora do tick): só consulte dados seguros entre threads. */
    public interface Filtro {
        /**
         * true = a mensagem não sai (o filtro já avisou o jogador).
         *
         * @param comando nome do comando sem a barra e sem "plugin:" (minúsculo), ou null no chat normal
         */
        boolean bloqueia(Player p, String mensagem, String comando);

        /** A mensagem passou por todos os filtros (guardar no histórico, marcar a hora da última mensagem...). */
        default void aceita(Player p, String mensagem, String comando) {}
    }

    /** Ordem dos filtros (o primeiro que bloqueia avisa o jogador; os outros nem rodam). */
    public static final int ORDEM_AUTENTICACAO = 0, ORDEM_CADEIA = 10, ORDEM_SILENCIADOS = 20, ORDEM_CHAT = 30;

    /** Comandos de canal mais comuns dos plugins de chat, usados enquanto o módulo Chat não define a lista dele. */
    public static final List<String> CANAIS_PADRAO = List.of("g", "global", "l", "local", "me");

    private record Entrada(int ordem, Filtro filtro) {}

    /** Decisão sobre a mensagem que está passando nesta thread. */
    private static final class Decisao {
        final UUID jogador;
        final boolean bloqueada;
        final long nanos = System.nanoTime();
        boolean usadaNoEventoNovo;

        Decisao(UUID jogador, boolean bloqueada) {
            this.jogador = jogador;
            this.bloqueada = bloqueada;
        }

        boolean valeAgora(UUID id) {
            return jogador.equals(id) && System.nanoTime() - nanos < VALIDADE_NS;
        }
    }

    private static final long VALIDADE_NS = 3_000_000_000L;
    private static final List<Entrada> FILTROS = new CopyOnWriteArrayList<>();
    private static final ThreadLocal<Decisao> ATUAL = new ThreadLocal<>();
    /** Bloqueadas há pouco (para o evento síncrono PlayerChatEvent, que roda em outra thread). */
    private static final Map<UUID, Long> BLOQUEADAS = new ConcurrentHashMap<>();
    /**
     * Mensagens de comando de canal que acabaram de passar pelos filtros. Alguns plugins de chat transformam o
     * comando (/g oi) numa mensagem de chat normal (player.chat): ela não passa pelos filtros de novo (o chat lento e
     * a repetição contariam duas vezes a mesma mensagem). Jogador -> [texto, quando].
     */
    private static final Map<UUID, Object[]> ACEITAS_POR_COMANDO = new ConcurrentHashMap<>();
    private static volatile Set<String> canais = new HashSet<>(CANAIS_PADRAO);
    private static BloqueioChat instancia;

    private final Plugin plugin;
    private boolean avisouErro;

    private BloqueioChat(Plugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ ligar / desligar

    /** Liga o bloqueio (no onEnable). Os ouvintes dos outros plugins são embrulhados no primeiro tick. */
    public static void ligar(Plugin plugin) {
        if (instancia != null) return;
        instancia = new BloqueioChat(plugin);
        org.bukkit.Bukkit.getPluginManager().registerEvents(instancia, plugin);
        // depois que todos os plugins ligaram (os que ligam depois do cpEssencial também)
        Agenda.tarefa(plugin, instancia::embrulharTodos);
    }

    /** Desliga e devolve os ouvintes originais dos outros plugins (no onDisable). */
    public static void desligar() {
        if (instancia == null) return;
        instancia.desembrulharTodos();
        HandlerList.unregisterAll(instancia);
        instancia = null;
        FILTROS.clear();
        BLOQUEADAS.clear();
        ACEITAS_POR_COMANDO.clear();
    }

    public static void registrar(Filtro f, int ordem) {
        remover(f);
        FILTROS.add(new Entrada(ordem, f));
        List<Entrada> l = new ArrayList<>(FILTROS);
        l.sort(Comparator.comparingInt(Entrada::ordem));
        FILTROS.clear();
        FILTROS.addAll(l);
    }

    public static void remover(Filtro f) {
        FILTROS.removeIf(e -> e.filtro() == f);
    }

    /** Comandos que contam como falar no chat (canais dos plugins de chat). null/vazio = a lista padrão. */
    public static void definirCanais(Collection<String> nomes) {
        Set<String> s = new HashSet<>();
        if (nomes != null) for (String n : nomes) {
            String limpo = n == null ? "" : n.trim().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
            if (!limpo.isEmpty()) s.add(limpo);
        }
        canais = nomes == null ? new HashSet<>(CANAIS_PADRAO) : s;
    }

    /** O comando (sem barra, minúsculo) é um canal de chat? Ex.: g, l, global. */
    public static boolean canal(String comando) {
        return comando != null && canais.contains(comando);
    }

    /** O cpEssencial bloqueou esta mensagem? (para quem ouve o chat depois, ex.: o módulo Discord) */
    public static boolean bloqueada(Event e) {
        if (!(e instanceof PlayerEvent pe)) return false;
        UUID id = pe.getPlayer().getUniqueId();
        if (e instanceof PlayerChatEvent) {
            Long quando = BLOQUEADAS.get(id);
            return quando != null && System.nanoTime() - quando < VALIDADE_NS;
        }
        Decisao d = ATUAL.get();
        return d != null && d.bloqueada && d.valeAgora(id);
    }

    // ------------------------------------------------------------------ decisão

    private boolean decidir(Player p, String mensagem, String comando) {
        if (FILTROS.isEmpty()) return false;
        for (Entrada en : FILTROS) {
            try {
                if (en.filtro().bloqueia(p, mensagem, comando)) return true;
            } catch (RuntimeException | LinkageError ex) {
                erro(ex);
            }
        }
        for (Entrada en : FILTROS) {
            try {
                en.filtro().aceita(p, mensagem, comando);
            } catch (RuntimeException | LinkageError ex) {
                erro(ex);
            }
        }
        return false;
    }

    private void erro(Throwable ex) {
        if (avisouErro) return;
        avisouErro = true;
        plugin.getLogger().log(Level.WARNING, "Erro num filtro do chat (a mensagem continua normalmente)", ex);
    }

    private Decisao decidirAgora(Player p, String mensagem) {
        Object[] cmd = ACEITAS_POR_COMANDO.remove(p.getUniqueId());
        boolean jaAceita = cmd != null && System.nanoTime() - (long) cmd[1] < VALIDADE_NS && mensagem.trim().equals(cmd[0]);
        Decisao d = new Decisao(p.getUniqueId(), !jaAceita && decidir(p, mensagem, null));
        ATUAL.set(d);
        if (d.bloqueada) BLOQUEADAS.put(d.jogador, d.nanos);
        return d;
    }

    /** O evento antigo vem primeiro: a decisão é tomada aqui. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void aoFalarAntigo(AsyncPlayerChatEvent e) {
        if (decidirAgora(e.getPlayer(), e.getMessage()).bloqueada) e.setCancelled(true);
    }

    /** O evento novo usa a decisão do antigo (mesma thread, logo em seguida); sem ela, decide agora. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void aoFalar(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Decisao d = ATUAL.get();
        if (d == null || d.usadaNoEventoNovo || !d.valeAgora(p.getUniqueId())) {
            d = decidirAgora(p, PlainTextComponentSerializer.plainText().serialize(e.originalMessage()));
        }
        d.usadaNoEventoNovo = true;
        if (d.bloqueada) e.setCancelled(true);
    }

    /** Comandos de canal (/g oi) e os que cada filtro bloqueia (ex.: /msg para silenciados). */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoComando(PlayerCommandPreprocessEvent e) {
        if (FILTROS.isEmpty()) return;
        String s = e.getMessage();
        if (s.length() < 2) return;
        int espaco = s.indexOf(' ');
        String nome = (espaco < 0 ? s.substring(1) : s.substring(1, espaco)).toLowerCase(Locale.ROOT);
        int dois = nome.indexOf(':');
        if (dois >= 0) nome = nome.substring(dois + 1);
        String texto = espaco < 0 ? "" : s.substring(espaco + 1).trim();
        if (decidir(e.getPlayer(), texto, nome)) e.setCancelled(true);
        else if (canal(nome) && !texto.isEmpty()) ACEITAS_POR_COMANDO.put(e.getPlayer().getUniqueId(), new Object[]{texto, System.nanoTime()});
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        BLOQUEADAS.remove(e.getPlayer().getUniqueId());
        ACEITAS_POR_COMANDO.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ ouvintes dos outros plugins

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoLigarPlugin(PluginEnableEvent e) {
        if (e.getPlugin() != plugin) Agenda.tarefa(plugin, this::embrulharTodos); // plugin carregado depois (PlugManX...)
    }

    private static List<HandlerList> listas() {
        return List.of(AsyncPlayerChatEvent.getHandlerList(), AsyncChatEvent.getHandlerList(), PlayerChatEvent.getHandlerList());
    }

    private void embrulharTodos() {
        if (instancia != this) return;
        int n = 0;
        for (HandlerList hl : listas()) {
            for (RegisteredListener rl : hl.getRegisteredListeners()) {
                if (rl instanceof Embrulho || rl.getPlugin() == plugin || rl.isIgnoringCancelled()) continue;
                hl.unregister(rl);
                hl.register(new Embrulho(rl));
                n++;
            }
        }
        if (n > 0) plugin.getLogger().fine("Chat: " + n + " ouvinte(s) de outros plugins não recebem as mensagens bloqueadas.");
    }

    private void desembrulharTodos() {
        for (HandlerList hl : listas()) {
            for (RegisteredListener rl : hl.getRegisteredListeners()) {
                if (!(rl instanceof Embrulho emb)) continue;
                hl.unregister(rl);
                if (emb.original.getPlugin().isEnabled()) hl.register(emb.original);
            }
        }
    }

    /** Ouvinte de outro plugin que só recebe as mensagens que o cpEssencial não bloqueou. */
    private static final class Embrulho extends RegisteredListener {
        final RegisteredListener original;

        Embrulho(RegisteredListener original) {
            super(original.getListener(), (l, ev) -> original.callEvent(ev), original.getPriority(), original.getPlugin(), false);
            this.original = original;
        }

        @Override
        public void callEvent(Event event) throws EventException {
            if (bloqueada(event)) return;
            original.callEvent(event);
        }
    }
}
