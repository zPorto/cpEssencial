package br.com.cpessencial.modulos.chat;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.BloqueioChat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ferramentas para organizar e acompanhar o chat, sem formatar mensagens: funciona junto com qualquer plugin de chat.
 * Os bloqueios (chat travado, chat lento, repetição) passam pelo {@link BloqueioChat}, que barra a mensagem antes de
 * qualquer plugin de chat (inclusive os que mandam a mensagem por conta própria) e vale também para os comandos de
 * canal desses plugins (ex.: /g oi), configurados em comandos-de-canal.
 * <ul>
 *   <li>/limparchat [todos]: limpa o próprio chat, ou o de todos (com permissão)</li>
 *   <li>/travarchat: só a equipe fala até destravar</li>
 *   <li>/chatlento &lt;tempo|desligar&gt;: um tempo mínimo entre as mensagens de cada jogador</li>
 *   <li>/espiarcomandos: a equipe vê os comandos que os outros digitam (menos os de senha)</li>
 *   <li>/historicochat &lt;jogador&gt;: as últimas mensagens de um jogador (só na memória)</li>
 * </ul>
 * O chat é assíncrono: o que ele lê fica em campos voláteis e mapas seguros entre threads.
 */
public final class ChatModulo extends Modulo {

    private ConfigArquivo dados;
    private volatile boolean travado;
    private volatile long lentoMs;
    // opções lidas ao ligar/recarregar (o chat roda fora da thread do servidor: não lê o .yml lá)
    private volatile boolean bloquearRepeticao;
    private volatile long janelaRepeticaoMs;
    private volatile int maxHistorico;
    private final Map<UUID, Long> ultimaMensagem = new ConcurrentHashMap<>();
    private final Map<UUID, String> ultimoTexto = new ConcurrentHashMap<>();
    private final Set<UUID> espioes = ConcurrentHashMap.newKeySet();
    /** Últimas mensagens de cada jogador (por nome em minúsculas): [hora, texto]. */
    private final Map<String, Deque<String[]>> historico = new ConcurrentHashMap<>();

    public ChatModulo(CpEssencial plugin) {
        super(plugin, "chat", "Chat");
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/chat.yml", false);
        travado = dados.yaml().getBoolean("travado", false);
        lentoMs = Math.max(0, dados.yaml().getLong("lento-segundos", 0)) * 1000L;
        lerOpcoes();
        BloqueioChat.registrar(filtro, BloqueioChat.ORDEM_CHAT);
    }

    @Override
    protected void aoRecarregar() {
        lerOpcoes();
    }

    private void lerOpcoes() {
        bloquearRepeticao = conf().getBoolean("bloquear-repeticao", false);
        janelaRepeticaoMs = Math.max(1, conf().getLong("repeticao-segundos", 30)) * 1000L;
        maxHistorico = Math.max(0, Math.min(200, conf().getInt("historico.mensagens-por-jogador", 20)));
        BloqueioChat.definirCanais(conf().isList("comandos-de-canal") ? conf().getStringList("comandos-de-canal") : null);
    }

    @Override
    protected void aoDesativar() {
        BloqueioChat.remover(filtro);
        BloqueioChat.definirCanais(null);
        ultimaMensagem.clear();
        ultimoTexto.clear();
        historico.clear();
        espioes.clear();
    }

    private void salvarEstado() {
        dados.yaml().set("travado", travado);
        dados.yaml().set("lento-segundos", lentoMs / 1000L);
        dados.salvar();
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        comando("limparchat", Permissoes.CHAT_LIMPAR, "[todos]", this::limpar, "limparchat")
                .descricao("Limpa o seu chat")
                .parte(null, "", "Limpa o seu chat")
                .parte(Permissoes.CHAT_LIMPAR_TODOS, "todos", "Limpa o chat de todos os jogadores")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.CHAT_LIMPAR_TODOS) ? List.of("todos") : List.of());

        comando("travarchat", Permissoes.CHAT_TRAVAR, "[motivo]", c -> {
            travado = !travado;
            salvarEstado();
            String motivo = c.resto(0).trim();
            anunciar(travado ? "chat-travado-anuncio" : "chat-destravado-anuncio", null, "autor", c.sender.getName(),
                    "motivo", motivo.isEmpty() ? "-" : motivo);
        }, "travarchat").descricao("Trava ou destrava o chat (só a equipe fala com ele travado)");

        comando("chatlento", Permissoes.CHAT_LENTO, "<tempo|desligar>", c -> {
            String a = c.argObrigatorio(0);
            if (a.equalsIgnoreCase("desligar") || a.equalsIgnoreCase("off") || a.equals("0")) {
                lentoMs = 0;
                salvarEstado();
                anunciar("chat-lento-desligado", null, "autor", c.sender.getName());
                return;
            }
            long seg;
            try {
                seg = a.matches("\\d+") ? Long.parseLong(a) : Tempo.ler(a).toSeconds();
            } catch (RuntimeException e) {
                throw Falha.msg("chat-lento-invalido", "valor", a);
            }
            int max = Math.max(1, conf().getInt("chat-lento.maximo-segundos", 600));
            if (seg <= 0 || seg > max) throw Falha.msg("chat-lento-invalido", "valor", a);
            lentoMs = seg * 1000L;
            salvarEstado();
            anunciar("chat-lento-ligado", null, "autor", c.sender.getName(), "tempo", Tempo.formatar(seg));
        }, "chatlento").descricao("Liga um tempo mínimo entre as mensagens de cada jogador")
                .sugestoes(c -> c.digitando() == 0 ? List.of("3", "5", "10", "30s", "1m", "desligar") : List.of());

        comando("espiarcomandos", Permissoes.CHAT_ESPIAR, "", c -> {
            Player p = c.jogador();
            boolean ligou = espioes.add(p.getUniqueId());
            if (!ligou) espioes.remove(p.getUniqueId());
            c.msg(ligou ? "espiar-ligado" : "espiar-desligado");
        }, "espiarcomandos").descricao("Mostra (ou para de mostrar) os comandos que os outros jogadores digitam");

        comando("historicochat", Permissoes.CHAT_HISTORICO, "<jogador> [quantidade]", c -> {
            String nome = c.argObrigatorio(0);
            Deque<String[]> h = historico.get(nome.toLowerCase(Locale.ROOT));
            if (h == null || h.isEmpty()) throw Falha.msg("historico-vazio", "jogador", nome);
            int max = Math.max(1, maxHistorico);
            int qtd = c.arg(1) == null ? 10 : Math.min(max, Math.max(1, c.inteiro(1)));
            List<String[]> l;
            synchronized (h) {
                l = new ArrayList<>(h);
            }
            l = l.subList(Math.max(0, l.size() - qtd), l.size());
            c.separador();
            c.msg("historico-cabecalho", "jogador", nome, "quantidade", l.size());
            for (String[] m : l) c.msg("historico-linha", "hora", m[0], "mensagem", m[1]);
            c.separador();
        }, "historicochat").descricao("Mostra as últimas mensagens de um jogador no chat")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : c.digitando() == 1 ? List.of("5", "10", "20") : List.of());
    }

    /**
     * /limparchat: uma mensagem só, com várias linhas em branco (um pacote por jogador, em vez de uma centena).
     * Com "todos", quem tem cpessencial.chat.limpar.imune não perde o chat (a equipe continua vendo o histórico).
     */
    private void limpar(Ctx c) {
        int linhas = Math.max(20, Math.min(300, conf().getInt("limpar.linhas", 100)));
        Component vazio = Component.text("\n".repeat(linhas - 1));
        if (c.arg(0) != null && c.arg(0).equalsIgnoreCase("todos")) {
            c.permissao(Permissoes.CHAT_LIMPAR_TODOS);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p != c.sender && p.hasPermission(Permissoes.CHAT_LIMPAR_IMUNE)) continue;
                p.sendMessage(vazio);
            }
            anunciar("chat-limpo-todos", null, "autor", c.sender.getName());
            return;
        }
        if (c.arg(0) != null) throw Falha.uso();
        c.sender.sendMessage(vazio);
        c.msg("chat-limpo");
    }

    // ------------------------------------------------------------------ chat (assíncrono)

    /**
     * Chat travado, chat lento e repetição. Vale para o chat normal e para os comandos de canal dos plugins de chat
     * (comandos-de-canal). Roda na thread do chat: só lê campos voláteis e mapas seguros entre threads.
     */
    private final BloqueioChat.Filtro filtro = new BloqueioChat.Filtro() {
        @Override
        public boolean bloqueia(Player p, String texto, String comando) {
            if (comando != null && !BloqueioChat.canal(comando)) return false;
            if (travado && !p.hasPermission(Permissoes.CHAT_FALAR_TRAVADO)) {
                msg(p, "chat-travado-aviso");
                return true;
            }
            long agora = System.currentTimeMillis();
            UUID id = p.getUniqueId();
            boolean bypass = (lentoMs > 0 || bloquearRepeticao) && p.hasPermission(Permissoes.CHAT_BYPASS);
            long lento = lentoMs;
            if (lento > 0 && !bypass) {
                Long antes = ultimaMensagem.get(id);
                if (antes != null && agora - antes < lento) {
                    msg(p, "chat-lento-aviso", "segundos", (lento - (agora - antes) + 999) / 1000);
                    return true;
                }
            }
            if (bloquearRepeticao && !bypass) {
                String anterior = ultimoTexto.get(id);
                Long antes = ultimaMensagem.get(id);
                if (anterior != null && antes != null && agora - antes < janelaRepeticaoMs && anterior.equalsIgnoreCase(texto.trim())) {
                    msg(p, "chat-repetido-aviso");
                    return true;
                }
            }
            return false;
        }

        @Override
        public void aceita(Player p, String texto, String comando) {
            if (comando != null && !BloqueioChat.canal(comando)) return;
            if (texto.isBlank()) return;
            UUID id = p.getUniqueId();
            ultimaMensagem.put(id, System.currentTimeMillis());
            ultimoTexto.put(id, texto.trim());
            guardarNoHistorico(p.getName(), texto);
        }
    };

    private void guardarNoHistorico(String nome, String texto) {
        int max = maxHistorico;
        if (max == 0) return;
        Deque<String[]> h = historico.computeIfAbsent(nome.toLowerCase(Locale.ROOT), k -> new ArrayDeque<>());
        String hora = new SimpleDateFormat("HH:mm:ss").format(new Date());
        synchronized (h) {
            h.addLast(new String[]{hora, texto.length() > 256 ? texto.substring(0, 256) + "…" : texto});
            while (h.size() > max) h.removeFirst();
        }
    }

    // ------------------------------------------------------------------ espiar comandos

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void aoUsarComando(PlayerCommandPreprocessEvent e) {
        if (espioes.isEmpty()) return; // quase sempre: ninguém espiando
        String msg = e.getMessage();
        String nome = msg.length() > 1 ? msg.substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT) : "";
        if (nome.contains(":")) nome = nome.substring(nome.indexOf(':') + 1);
        if (escondido(nome)) return;
        Player autor = e.getPlayer();
        for (UUID id : espioes) {
            Player espiao = Bukkit.getPlayer(id);
            if (espiao == null || espiao == autor || autor.hasPermission(Permissoes.CHAT_ESPIAR_IMUNE)) continue;
            msg(espiao, "espiar-linha", "jogador", autor.getName(), "comando", msg.length() > 200 ? msg.substring(0, 200) + "…" : msg);
        }
    }

    /** Comandos que nunca aparecem para quem espia (senhas, e-mail...). */
    private boolean escondido(String nome) {
        for (String s : conf().getStringList("espiar.nunca-mostrar")) {
            if (s.trim().replaceFirst("^/", "").equalsIgnoreCase(nome)) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        ultimaMensagem.remove(id);
        ultimoTexto.remove(id);
        espioes.remove(id);
        // o histórico fica um tempo depois de sair (para a equipe ver o que a pessoa disse antes de sair)
        String chave = e.getPlayer().getName().toLowerCase(Locale.ROOT);
        long minutos = Math.max(0, conf().getLong("historico.minutos-depois-de-sair", 30));
        br.com.cpessencial.core.Agenda.assincronoDepois(plugin, () -> {
            if (Bukkit.getPlayerExact(chave) == null) historico.remove(chave);
        }, minutos * 60L * 20L + 1L);
    }

}
