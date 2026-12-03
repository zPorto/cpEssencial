package br.com.cpessencial.modulos.gestao;

import br.com.cpessencial.core.Agenda;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Quem está invisível (/vanish) se vê translúcido (na terceira pessoa, F5, e no boneco do inventário), além do aviso
 * na hotbar: uma referência visual de que está escondido.
 * <p>
 * É o efeito de quem tem invisibilidade num time com "ver invisíveis do time", mas SÓ para o próprio jogador: no
 * servidor ele continua visível, e o sinal de "invisível" é acrescentado apenas nos pacotes de dados da entidade que
 * vão para a conexão dele (um filtro na conexão desse jogador, só enquanto ele está invisível). Assim, a equipe que vê
 * invisíveis o vê por completo, normalmente, como se ele não estivesse em vanish; os jogadores comuns já não o veem
 * (o /vanish esconde). O time ({@value #TIME}) só serve para o próprio jogador se ver translúcido.
 * <p>
 * O plugin TAB monta os times dos jogadores por conta própria e não deixa outros plugins mexerem neles: enquanto o
 * jogador está invisível, o cpEssencial pede ao TAB (pela API dele, por reflexão) para pausar o time desse jogador, e
 * devolve quando ele aparece de novo. No Folia não existe placar (scoreboard): lá o recurso fica desligado.
 * Se algo mudar numa versão futura do servidor, o efeito só desliga (o /vanish continua funcionando).
 */
final class Translucido {

    static final String TIME = "cpe_vanish";
    private static final String FILTRO = "cpessencial_translucido";
    /** Bit "invisível" dos dados compartilhados da entidade (índice 0). */
    private static final byte INVISIVEL = 0x20;

    private final Plugin plugin;
    /** Time em que o jogador estava antes (de outro plugin), para devolver ao aparecer. */
    private final Map<UUID, String> timeAnterior = new ConcurrentHashMap<>();
    private Object tabApi;
    private Method tabGetPlayer, tabNameTags, tabPausar, tabRetomar;
    private boolean tabFalhou;

    // reflexão dos pacotes (descoberta uma vez; null = indisponível nesta versão)
    private static volatile Rede rede;
    private static volatile boolean redeFalhou;

    /** O que é preciso para montar e reconhecer o pacote de dados da entidade. */
    private record Rede(Field conexaoJogo, Field conexao, Field canal, Class<?> pacote, RecordComponent pacoteId,
                        RecordComponent pacoteItens, Constructor<?> pacoteNovo, RecordComponent valorId,
                        RecordComponent valorSerializador, RecordComponent valorValor, Constructor<?> valorNovo,
                        Object serializadorFlags) {}

    Translucido(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Liga (true) ou desliga o efeito no jogador. Chamar na thread do jogador. */
    void aplicar(Player p, boolean ligar) {
        if (Agenda.FOLIA) return;
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
            Team t = sb.getTeam(TIME);
            if (ligar) {
                Rede r = rede(p);
                if (r == null) return; // sem o filtro, o efeito deixaria o jogador invisível para a equipe: fica desligado
                if (t == null) {
                    t = sb.registerNewTeam(TIME);
                    t.setCanSeeFriendlyInvisibles(true);
                    t.setAllowFriendlyFire(true);
                    t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
                }
                Team antes = sb.getEntryTeam(p.getName());
                if (antes != null && antes != t) timeAnterior.put(p.getUniqueId(), antes.getName());
                pausarTab(p, true);
                t.addEntry(p.getName());
                // versões de teste anteriores deixavam o jogador invisível no servidor (e isso fica salvo no jogador)
                if (p.isInvisible() && !p.hasPotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY)) p.setInvisible(false);
                Channel c = canal(r, p);
                if (c != null) {
                    int id = p.getEntityId();
                    c.eventLoop().execute(() -> {
                        if (c.pipeline().get(FILTRO) != null) c.pipeline().remove(FILTRO);
                        if (c.isOpen()) c.pipeline().addLast(FILTRO, new Filtro(r, id));
                    });
                }
                reenviar(p);
            } else {
                Rede r = rede;
                Channel c = r == null ? null : canal(r, p);
                if (c != null) {
                    c.eventLoop().execute(() -> {
                        if (c.pipeline().get(FILTRO) != null) c.pipeline().remove(FILTRO);
                    });
                    enviarFlags(r, c, p, flags(p)); // ele volta a se ver normal na hora
                }
                if (t != null) {
                    t.removeEntry(p.getName());
                    if (t.getEntries().isEmpty()) t.unregister();
                }
                String antes = timeAnterior.remove(p.getUniqueId());
                Team a = antes == null ? null : sb.getTeam(antes);
                if (a != null) a.addEntry(p.getName());
                pausarTab(p, false);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Vanish: não consegui aplicar o efeito translúcido", e);
        }
    }

    /**
     * Manda de novo para o jogador os dados dele com o sinal de invisível (ao ligar, ao renascer e ao trocar de mundo:
     * o jogo recria o jogador do lado dele e só manda os dados que mudaram).
     */
    void reenviar(Player p) {
        if (Agenda.FOLIA) return;
        Rede r = rede;
        Channel c = r == null ? null : canal(r, p);
        if (c != null) enviarFlags(r, c, p, (byte) (flags(p) | INVISIVEL));
    }

    /** Sobras de um desligamento brusco (o time fica salvo no mundo): tira o time se ninguém mais está nele. */
    void limparSobras(java.util.Set<UUID> invisiveis) {
        if (Agenda.FOLIA) return;
        try {
            Team t = Bukkit.getScoreboardManager().getMainScoreboard().getTeam(TIME);
            if (t == null) return;
            for (String nome : t.getEntries()) {
                Player p = Bukkit.getPlayerExact(nome);
                if (p == null || !invisiveis.contains(p.getUniqueId())) t.removeEntry(nome);
            }
            if (t.getEntries().isEmpty()) t.unregister();
        } catch (RuntimeException ignorado) {
            // placar indisponível: nada a limpar
        }
    }

    // ------------------------------------------------------------------ pacotes

    /** Os dados compartilhados (índice 0) como o servidor tem agora: fogo, agachado, correndo, nadando, brilho, élitro. */
    private static byte flags(Player p) {
        int f = 0;
        if (p.getFireTicks() > 0 || p.isVisualFire()) f |= 0x01;
        if (p.isSneaking()) f |= 0x02;
        if (p.isSprinting()) f |= 0x08;
        if (p.isSwimming()) f |= 0x10;
        if (p.isInvisible()) f |= INVISIVEL;
        if (p.isGlowing()) f |= 0x40;
        if (p.isGliding()) f |= 0x80;
        return (byte) f;
    }

    private void enviarFlags(Rede r, Channel c, Player p, byte valor) {
        try {
            Object dado = r.valorNovo().newInstance(0, r.serializadorFlags(), valor);
            Object pacote = r.pacoteNovo().newInstance(p.getEntityId(), List.of(dado));
            if (c.isOpen()) c.writeAndFlush(pacote);
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Vanish: não consegui mandar o efeito translúcido", e);
        }
    }

    /** Acrescenta o sinal de invisível nos dados da própria entidade que vão para o jogador. */
    private static final class Filtro extends ChannelOutboundHandlerAdapter {
        private final Rede r;
        private final int id;

        Filtro(Rede r, int id) {
            this.r = r;
            this.id = id;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (msg != null && msg.getClass() == r.pacote()) {
                try {
                    if ((int) r.pacoteId().getAccessor().invoke(msg) == id) msg = marcar(msg);
                } catch (ReflectiveOperationException | RuntimeException ignorado) {
                    // o pacote vai como estava
                }
            }
            super.write(ctx, msg, promise);
        }

        private Object marcar(Object pacote) throws ReflectiveOperationException {
            List<?> itens = (List<?>) r.pacoteItens().getAccessor().invoke(pacote);
            if (itens == null) return pacote;
            List<Object> novos = null;
            for (int i = 0; i < itens.size(); i++) {
                Object v = itens.get(i);
                if ((int) r.valorId().getAccessor().invoke(v) != 0) continue;
                Object bruto = r.valorValor().getAccessor().invoke(v);
                if (!(bruto instanceof Byte b) || (b & INVISIVEL) != 0) continue;
                if (novos == null) novos = new ArrayList<>(itens);
                novos.set(i, r.valorNovo().newInstance(0, r.valorSerializador().getAccessor().invoke(v), (byte) (b | INVISIVEL)));
            }
            return novos == null ? pacote : r.pacoteNovo().newInstance(id, novos);
        }
    }

    private static Channel canal(Rede r, Player p) {
        try {
            Object h = p.getClass().getMethod("getHandle").invoke(p);
            Object jogo = r.conexaoJogo().get(h);
            Object con = jogo == null ? null : r.conexao().get(jogo);
            return con == null ? null : (Channel) r.canal().get(con);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Descobre (uma vez) os campos e pacotes pelo TIPO, sem depender dos nomes internos de cada versão. */
    private Rede rede(Player p) {
        if (rede != null || redeFalhou) return rede;
        synchronized (Translucido.class) {
            if (rede != null || redeFalhou) return rede;
            try {
                Object h = p.getClass().getMethod("getHandle").invoke(p);
                Field conexaoJogo = campo(h.getClass(), t -> t.getSimpleName().equals("ServerGamePacketListenerImpl"));
                Object jogo = conexaoJogo.get(h);
                Field conexao = campo(jogo.getClass(), t -> t.getName().equals("net.minecraft.network.Connection"));
                Field canal = campo(conexao.get(jogo).getClass(), t -> t == Channel.class);

                ClassLoader cl = h.getClass().getClassLoader();
                Class<?> pacote = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket", true, cl);
                RecordComponent[] pc = pacote.getRecordComponents();
                if (pc == null || pc.length != 2 || pc[0].getType() != int.class || pc[1].getType() != List.class) {
                    throw new IllegalStateException("formato do pacote de dados mudou");
                }
                Class<?> valor = (Class<?>) ((ParameterizedType) ((ParameterizedType) pc[1].getGenericType())
                        .getActualTypeArguments()[0]).getRawType();
                RecordComponent[] vc = valor.getRecordComponents();
                if (vc == null || vc.length != 3 || vc[0].getType() != int.class) throw new IllegalStateException("formato dos dados mudou");
                for (RecordComponent c : pc) c.getAccessor().setAccessible(true);
                for (RecordComponent c : vc) c.getAccessor().setAccessible(true);
                Constructor<?> pacoteNovo = pacote.getDeclaredConstructor(int.class, List.class);
                pacoteNovo.setAccessible(true);
                Constructor<?> valorNovo = valor.getDeclaredConstructor(int.class, vc[1].getType(), vc[2].getType());
                valorNovo.setAccessible(true);

                // o serializador do índice 0 (dados compartilhados): o "acessor" estático de id 0 da classe Entity
                Object serializador = null;
                for (Class<?> k = h.getClass(); k != null && serializador == null; k = k.getSuperclass()) {
                    if (!k.getName().equals("net.minecraft.world.entity.Entity")) continue;
                    for (Field f : k.getDeclaredFields()) {
                        if (!Modifier.isStatic(f.getModifiers()) || !f.getType().isRecord()) continue;
                        RecordComponent[] ac = f.getType().getRecordComponents();
                        if (ac.length != 2 || ac[0].getType() != int.class || ac[1].getType() != vc[1].getType()) continue;
                        f.setAccessible(true);
                        Object acessor = f.get(null);
                        ac[0].getAccessor().setAccessible(true);
                        ac[1].getAccessor().setAccessible(true);
                        if ((int) ac[0].getAccessor().invoke(acessor) == 0) {
                            serializador = ac[1].getAccessor().invoke(acessor);
                            break;
                        }
                    }
                }
                if (serializador == null) throw new IllegalStateException("dados compartilhados da entidade não encontrados");
                rede = new Rede(conexaoJogo, conexao, canal, pacote, pc[0], pc[1], pacoteNovo, vc[0], vc[1], vc[2], valorNovo, serializador);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                redeFalhou = true;
                plugin.getLogger().log(Level.INFO, "Vanish: o efeito translúcido não funciona nesta versão do servidor e ficou"
                        + " desligado (o /vanish continua funcionando normalmente).", e);
            }
            return rede;
        }
    }

    private static Field campo(Class<?> c, Predicate<Class<?>> tipo) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !tipo.test(f.getType())) continue;
                f.setAccessible(true);
                return f;
            }
        }
        throw new NoSuchFieldException("campo não encontrado em " + c.getName());
    }

    // ------------------------------------------------------------------ TAB

    private void pausarTab(Player p, boolean pausar) {
        if (tabFalhou) return;
        Plugin tab = Bukkit.getPluginManager().getPlugin("TAB");
        if (tab == null || !tab.isEnabled()) return;
        try {
            if (tabApi == null) {
                Class<?> c = Class.forName("me.neznamy.tab.api.TabAPI", true, tab.getClass().getClassLoader());
                tabApi = c.getMethod("getInstance").invoke(null);
                tabGetPlayer = c.getMethod("getPlayer", UUID.class);
                tabNameTags = c.getMethod("getNameTagManager");
                Class<?> tp = tabGetPlayer.getReturnType();
                Class<?> ntm = tabNameTags.getReturnType();
                tabPausar = ntm.getMethod("pauseTeamHandling", tp);
                tabRetomar = ntm.getMethod("resumeTeamHandling", tp);
            }
            Object gerente = tabNameTags.invoke(tabApi);
            Object jogador = tabGetPlayer.invoke(tabApi, p.getUniqueId());
            if (gerente == null || jogador == null) return; // times do TAB desligados, ou o jogador ainda não carregou nele
            (pausar ? tabPausar : tabRetomar).invoke(gerente, jogador);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            tabFalhou = true;
            plugin.getLogger().log(Level.INFO, "Vanish: não consegui pausar os times do TAB (versão diferente?): o efeito"
                    + " translúcido pode não aparecer com o TAB ligado.", e);
        }
    }
}
