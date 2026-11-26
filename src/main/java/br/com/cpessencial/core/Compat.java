package br.com.cpessencial.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Diferenças entre as versões do Paper suportadas (1.21.1 até a mais nova).
 * <p>
 * O plugin é compilado contra a API da 1.21.1. O que só existe em versões mais novas é usado por
 * aqui, por reflexão, e quem chama decide o que fazer quando não existe (ex.: avisar o jogador).
 * O código que depende de APIs grandes e novas (as telas de diálogo da autenticação) fica em
 * src/moderno/java e só é carregado quando {@link #DIALOGOS} é verdadeiro.
 */
public final class Compat {

    private Compat() {}

    /** Versão do Minecraft do servidor, ex.: [1, 21, 4] ou [26, 3, 0]. */
    private static final int[] VERSAO = lerVersao();

    /** Telas de diálogo (Dialog API) e a fase de configuração da conexão: 1.21.8 ou mais nova. */
    public static final boolean DIALOGOS = peloMenos(1, 21, 8)
            && existe("io.papermc.paper.dialog.Dialog")
            && existe("io.papermc.paper.event.player.PlayerCustomClickEvent")
            && existe("io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent");

    private static final Map<String, Optional<Method>> METODOS = new ConcurrentHashMap<>();

    private static int[] lerVersao() {
        int[] v = new int[3];
        try {
            String[] p = Bukkit.getMinecraftVersion().split("[.-]");
            for (int i = 0; i < 3 && i < p.length; i++) v[i] = Integer.parseInt(p[i].replaceAll("\\D.*$", ""));
        } catch (RuntimeException e) {
            // sem servidor (ex.: testes): considera a versão mais nova
            v[0] = Integer.MAX_VALUE;
        }
        return v;
    }

    /** Texto da versão do servidor (ex.: "1.21.4"). */
    public static String versao() {
        try {
            return Bukkit.getMinecraftVersion();
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** O servidor está na versão indicada ou numa mais nova. */
    public static boolean peloMenos(int maior, int menor, int correcao) {
        if (VERSAO[0] != maior) return VERSAO[0] > maior;
        if (VERSAO[1] != menor) return VERSAO[1] > menor;
        return VERSAO[2] >= correcao;
    }

    public static boolean existe(String classe) {
        try {
            Class.forName(classe, false, Compat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ métodos opcionais

    /** Método público (de uma classe ou interface da API), ou vazio se esta versão não tem. */
    public static Optional<Method> metodo(Class<?> dono, String nome, Class<?>... tipos) {
        StringBuilder k = new StringBuilder(dono.getName()).append('#').append(nome);
        for (Class<?> t : tipos) k.append(',').append(t.getName());
        return METODOS.computeIfAbsent(k.toString(), x -> {
            try {
                return Optional.of(dono.getMethod(nome, tipos));
            } catch (NoSuchMethodException | LinkageError e) {
                return Optional.empty();
            }
        });
    }

    public static boolean tem(Class<?> dono, String nome, Class<?>... tipos) {
        return metodo(dono, nome, tipos).isPresent();
    }

    /**
     * Chama um método que pode não existir nesta versão.
     * @throws Indisponivel se a versão do servidor não tem o método
     */
    public static Object chamar(Object alvo, Class<?> dono, String nome, Class<?>[] tipos, Object... args) {
        Method m = metodo(dono, nome, tipos).orElseThrow(Indisponivel::new);
        try {
            return m.invoke(alvo, args);
        } catch (IllegalAccessException e) {
            throw new Indisponivel();
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error er) throw er;
            throw new IllegalStateException(e.getCause());
        }
    }

    /** O recurso não existe na versão do servidor. */
    public static final class Indisponivel extends RuntimeException {
        public Indisponivel() {
            super(null, null, false, false);
        }
    }

    // ------------------------------------------------------------------ diferenças conhecidas

    private static Attribute vidaMaxima;

    /** Atributo de vida máxima ("generic.max_health" até a 1.21.2, "max_health" depois). */
    public static Attribute vidaMaxima() {
        if (vidaMaxima == null) {
            Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("max_health"));
            if (a == null) a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic.max_health"));
            vidaMaxima = a;
        }
        return vidaMaxima;
    }

    private static GameRule<Boolean> regraDoTempo;

    /**
     * Regra que faz o tempo passar: GameRules.ADVANCE_TIME (1.21.11+) ou GameRule.DO_DAYLIGHT_CYCLE.
     */
    @SuppressWarnings("unchecked")
    private static GameRule<Boolean> regraDoTempo() {
        if (regraDoTempo == null) {
            Object r = null;
            try {
                r = Class.forName("org.bukkit.GameRules").getField("ADVANCE_TIME").get(null);
            } catch (ReflectiveOperationException | LinkageError ignorado) {
                // versão antiga
            }
            if (!(r instanceof GameRule<?>)) {
                try {
                    r = GameRule.class.getField("DO_DAYLIGHT_CYCLE").get(null);
                } catch (ReflectiveOperationException | LinkageError ignorado) {
                    r = GameRule.getByName("doDaylightCycle");
                }
            }
            regraDoTempo = (GameRule<Boolean>) r;
        }
        return regraDoTempo;
    }

    /** Liga ou para a passagem do tempo no mundo. */
    public static void tempoPassa(World w, boolean passa) {
        w.setGameRule(regraDoTempo(), passa);
    }

    /** Mensagem mostrada na tela de morte (só nas versões que permitem trocar; nas outras, nada). */
    public static void telaDeMorte(PlayerDeathEvent e, Component msg) {
        metodo(PlayerDeathEvent.class, "deathScreenMessageOverride", Component.class).ifPresent(m -> {
            try {
                m.invoke(e, msg);
            } catch (ReflectiveOperationException ignorado) {
                // fica a mensagem padrão do Minecraft
            }
        });
    }
}
