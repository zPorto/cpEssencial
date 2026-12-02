package br.com.cpessencial.modulos.nick;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * O apelido em QUALQUER plugin de chat.
 * <p>
 * Muitos plugins de chat montam a linha com o nome da conta ({@code player.getName()}), que nenhum plugin consegue
 * mudar. Então o apelido é trocado no caminho até o jogador: quando alguém com apelido fala (no chat ou num comando
 * de canal, ex.: /g oi), o plugin anota o nome e a mensagem por alguns segundos; a linha de chat que sai para os
 * jogadores com aquela mensagem tem o nome da conta (o que aparece ANTES da mensagem) trocado pelo apelido.
 * <ul>
 *   <li>só mexe nas linhas com a mensagem que a pessoa acabou de mandar: o resto do chat não é tocado;</li>
 *   <li>o clique no nome (ex.: "/msg Steve") e o texto ao passar o mouse continuam com o nome da conta;</li>
 *   <li>roda nas threads de rede do servidor, fora do tick (não pesa no jogo); sem ninguém com apelido falando
 *       nos últimos segundos, cada pacote só faz uma conferência rápida.</li>
 * </ul>
 * Usa o gancho de conexões do Paper ({@code ChannelInitializeListenerHolder}) por reflexão: se algo mudar numa
 * versão futura, o recurso só desliga (o resto do /nick continua).
 */
final class ApelidoNoChat {

    private ApelidoNoChat() {}

    private static final String NOME_HANDLER = "cpessencial_apelidos";
    private static final Key CHAVE = Key.key("cpessencial", "apelidos");
    /** Quanto tempo depois da fala a linha do chat ainda pode chegar (os plugins de chat mandam na hora). */
    private static final long JANELA_MS = 3000;
    private static final int MAXIMO_DE_FALAS = 200;
    private static final Set<String> PACOTES = Set.of("ClientboundSystemChatPacket", "ClientboundPlayerChatPacket",
            "ClientboundDisguisedChatPacket");
    private static final Pattern CODIGOS = Pattern.compile("(?i)[&§](#[0-9a-f]{6}|x([&§][0-9a-f]){6}|[0-9a-fk-or])");
    private static final LegacyComponentSerializer LEGADO = LegacyComponentSerializer.builder().character('§')
            .hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    /** Uma fala recente de quem tem apelido. */
    private record Fala(String nome, Pattern nomeNoTexto, String mensagem, Component apelido, String apelidoPlano, long ate) {}

    private static final Queue<Fala> FALAS = new ConcurrentLinkedQueue<>();
    private static final Set<Channel> CANAIS = ConcurrentHashMap.newKeySet();
    private static volatile boolean ligado;
    private static Logger log;

    // reflexão (descoberta uma vez)
    private static Class<?> componenteVanilla;
    private static Method paraAdventure, paraVanilla;
    private static final Map<Class<?>, Molde> MOLDES = new ConcurrentHashMap<>();

    /** Como montar de novo um pacote de chat: os campos dele e quais são textos. */
    private record Molde(RecordComponent[] campos, Constructor<?> construtor, boolean[] texto) {}

    // ------------------------------------------------------------------ ligar / desligar

    /** Liga o recurso (true = funcionando). Chamar no tick do servidor. */
    static synchronized boolean ligar(Logger logger) {
        log = logger;
        if (ligado) return true;
        try {
            Class<?> pa = Class.forName("io.papermc.paper.adventure.PaperAdventure");
            for (Method m : pa.getMethods()) {
                if (m.getParameterCount() != 1) continue;
                Class<?> p = m.getParameterTypes()[0];
                if (m.getName().equals("asAdventure") && p.getName().equals("net.minecraft.network.chat.Component")
                        && m.getReturnType() == Component.class) {
                    paraAdventure = m;
                    componenteVanilla = p;
                }
                if (m.getName().equals("asVanilla") && p == Component.class
                        && m.getReturnType().getName().equals("net.minecraft.network.chat.Component")) {
                    paraVanilla = m;
                }
            }
            if (paraAdventure == null || paraVanilla == null) throw new IllegalStateException("conversão de textos do Paper não encontrada");
            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            Class<?> ouvinte = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
            Object proxy = Proxy.newProxyInstance(ouvinte.getClassLoader(), new Class<?>[]{ouvinte}, (o, m, a) -> {
                switch (m.getName()) {
                    case "afterInitChannel" -> injetar((Channel) a[0]);
                    case "hashCode" -> { return System.identityHashCode(o); }
                    case "equals" -> { return o == a[0]; }
                    case "toString" -> { return "cpEssencial apelidos"; }
                    default -> { }
                }
                return null;
            });
            Method tem = holder.getMethod("hasListener", Key.class);
            if ((boolean) tem.invoke(null, CHAVE)) holder.getMethod("removeListener", Key.class).invoke(null, CHAVE);
            holder.getMethod("addListener", Key.class, ouvinte).invoke(null, CHAVE, proxy);
            ligado = true;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            logger.log(Level.WARNING, "Nick: não foi possível ligar o apelido em qualquer plugin de chat nesta versão do servidor"
                    + " (o resto do /nick funciona; use %cpessencial_nick% no plugin de chat).", e);
            return false;
        }
    }

    /** Desliga e tira o recurso das conexões abertas. */
    static synchronized void desligar() {
        if (!ligado) return;
        ligado = false;
        FALAS.clear();
        try {
            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            holder.getMethod("removeListener", Key.class).invoke(null, CHAVE);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignorado) {
            // o servidor está desligando ou a versão mudou: o handler só repassa os pacotes
        }
        for (Channel c : CANAIS) {
            c.eventLoop().execute(() -> {
                if (c.pipeline().get(NOME_HANDLER) != null) c.pipeline().remove(NOME_HANDLER);
            });
        }
        CANAIS.clear();
    }

    static boolean ligado() {
        return ligado;
    }

    private static void injetar(Channel c) {
        if (!ligado || c.pipeline().get(NOME_HANDLER) != null) return;
        c.pipeline().addLast(NOME_HANDLER, Trocador.INSTANCIA);
        CANAIS.add(c);
        c.closeFuture().addListener(f -> CANAIS.remove(c));
    }

    // ------------------------------------------------------------------ falas

    /**
     * Anota que alguém com apelido acabou de mandar uma mensagem (qualquer thread).
     *
     * @param apelido o apelido como aparece no chat (sem a tag do LuckPerms)
     */
    static void falou(String nome, String mensagem, Component apelido) {
        if (!ligado || mensagem == null || apelido == null) return;
        String m = limpar(mensagem).trim();
        if (m.length() < 2) return;
        long agora = System.currentTimeMillis();
        podar(agora);
        for (Fala f : FALAS) if (f.nome().equals(nome) && f.mensagem().equals(m)) return; // já anotada (antes/depois dos filtros)
        if (FALAS.size() >= MAXIMO_DE_FALAS) FALAS.poll();
        Pattern p = Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(nome) + "(?![\\p{L}\\p{N}_])");
        FALAS.add(new Fala(nome, p, m, apelido, PlainTextComponentSerializer.plainText().serialize(apelido), agora + JANELA_MS));
    }

    private static void podar(long agora) {
        for (Fala f = FALAS.peek(); f != null && f.ate() < agora; f = FALAS.peek()) FALAS.poll();
    }

    private static String limpar(String s) {
        return CODIGOS.matcher(s).replaceAll("");
    }

    // ------------------------------------------------------------------ troca nos pacotes

    @ChannelHandler.Sharable
    private static final class Trocador extends ChannelOutboundHandlerAdapter {
        static final Trocador INSTANCIA = new Trocador();

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (ligado && !FALAS.isEmpty() && msg != null) {
                Object novo = trocar(msg);
                if (novo != null) msg = novo;
            }
            super.write(ctx, msg, promise);
        }
    }

    private static volatile boolean avisouErro;

    /** O pacote com o apelido no lugar do nome, ou null se não for uma linha de chat de alguém com apelido. */
    private static Object trocar(Object pacote) {
        Class<?> c = pacote.getClass();
        if (!c.isRecord() || !PACOTES.contains(c.getSimpleName())) return null;
        try {
            Molde molde = MOLDES.computeIfAbsent(c, ApelidoNoChat::molde);
            if (molde.construtor() == null) return null;
            long agora = System.currentTimeMillis();
            Object[] valores = null;
            for (int i = 0; i < molde.campos().length; i++) {
                if (!molde.texto()[i]) continue;
                Object v = molde.campos()[i].getAccessor().invoke(pacote);
                if (v == null) continue;
                Component original = (Component) paraAdventure.invoke(null, v);
                Component trocado = trocarTexto(original, agora);
                if (trocado == null) continue;
                if (valores == null) {
                    valores = new Object[molde.campos().length];
                    for (int j = 0; j < valores.length; j++) valores[j] = molde.campos()[j].getAccessor().invoke(pacote);
                }
                valores[i] = paraVanilla.invoke(null, trocado);
            }
            return valores == null ? null : molde.construtor().newInstance(valores);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!avisouErro) {
                avisouErro = true;
                if (log != null) log.log(Level.WARNING, "Nick: falha ao trocar o nome pelo apelido numa linha de chat (a linha foi como estava).", e);
            }
            return null;
        }
    }

    private static Molde molde(Class<?> c) {
        RecordComponent[] campos = c.getRecordComponents();
        boolean[] texto = new boolean[campos.length];
        Class<?>[] tipos = new Class<?>[campos.length];
        boolean algum = false;
        for (int i = 0; i < campos.length; i++) {
            tipos[i] = campos[i].getType();
            texto[i] = tipos[i] == componenteVanilla;
            algum |= texto[i];
            campos[i].getAccessor().setAccessible(true);
        }
        Constructor<?> k = null;
        if (algum) {
            try {
                k = c.getDeclaredConstructor(tipos);
                k.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                k = null;
            }
        }
        return new Molde(campos, k, texto);
    }

    /** O texto com o apelido no lugar do nome de quem falou, ou null se não for a linha de uma fala recente. */
    static Component trocarTexto(Component texto, long agora) {
        String plano = null, limpo = null;
        Component resultado = null;
        for (Fala f : FALAS) {
            if (f.ate() < agora) continue;
            if (plano == null) {
                plano = PlainTextComponentSerializer.plainText().serialize(texto);
                limpo = limpar(plano);
            }
            int msg = limpo.lastIndexOf(f.mensagem());
            if (msg <= 0) continue;
            String antes = limpo.substring(0, msg);
            // a linha já mostra o apelido (o plugin de chat usa o nome de exibição): nada a fazer
            if (!f.apelidoPlano().equals(f.nome()) && antes.contains(f.apelidoPlano())) continue;
            if (!f.nomeNoTexto().matcher(antes).find()) continue;
            Component base = resultado == null ? normalizar(texto) : resultado;
            resultado = base.replaceText(TextReplacementConfig.builder().match(f.nomeNoTexto()).once()
                    // mesmo estilo do pedaço trocado (cor, clique e texto do mouse da linha) + o apelido com as cores dele
                    .replacement((r, b) -> Component.text().style(b.build().style()).append(f.apelido()))
                    .build());
            plano = PlainTextComponentSerializer.plainText().serialize(resultado);
            limpo = limpar(plano);
        }
        return resultado;
    }

    /**
     * Textos com códigos § dentro (plugins antigos mandam o chat assim) viram componentes de verdade, para o apelido
     * entrar no meio sem perder as cores do resto da linha. O resultado aparece igual no jogo.
     */
    static Component normalizar(Component c) {
        List<Component> filhos = c.children();
        List<Component> novos = new ArrayList<>(filhos.size());
        boolean mudou = false;
        for (Component f : filhos) {
            Component n = normalizar(f);
            novos.add(n);
            mudou |= n != f;
        }
        if (c instanceof TextComponent t && t.content().indexOf('§') >= 0) {
            return Component.text().style(t.style()).append(LEGADO.deserialize(t.content())).append(novos).build();
        }
        return mudou ? c.children(novos) : c;
    }
}
