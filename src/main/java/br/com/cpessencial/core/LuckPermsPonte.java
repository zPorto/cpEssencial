package br.com.cpessencial.core;

import org.bukkit.Bukkit;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Leitura opcional do LuckPerms (prefixo, sufixo e permissões), por reflexão: o cpEssencial não depende dele.
 * Sem o LuckPerms instalado (ou com o jogador ainda não carregado por ele), tudo devolve null.
 * <p>
 * Os métodos da API são encontrados uma vez só (nas interfaces públicas dela) e chamados por MethodHandle, e o
 * prefixo/sufixo de cada jogador fica guardado por alguns segundos: pedir ao LuckPerms recalcula os contextos do
 * jogador, o que pesa quando é feito para todos várias vezes por minuto.
 */
public final class LuckPermsPonte {

    private LuckPermsPonte() {}

    /** Por quanto tempo o prefixo/sufixo lido vale (uma troca de cargo aparece em até esse tempo). */
    private static final long VALIDADE_MS = 10_000;

    private static volatile Api api;
    /** Sem o LuckPerms, procura de novo só de tempos em tempos (é chamado várias vezes por segundo). */
    private static volatile long proximaBusca;

    private record Api(Object luckPerms, MethodHandle getUserManager, MethodHandle getUser, MethodHandle getCachedData,
                       MethodHandle getMetaData, MethodHandle getPrefix, MethodHandle getSuffix,
                       MethodHandle getPermissionData, MethodHandle checkPermission, MethodHandle asBoolean) {}

    private record Tag(String prefixo, String sufixo, long ate) {}

    private static final Map<UUID, Tag> TAGS = new ConcurrentHashMap<>();

    private static Api api() {
        Api a = api;
        if (a != null) return a;
        long agora = System.currentTimeMillis();
        if (agora < proximaBusca) return null;
        synchronized (LuckPermsPonte.class) {
            if (api != null) return api;
            proximaBusca = agora + 30_000;
            try {
                // o LuckPerms registra a API dele como serviço do Bukkit
                Class<?> classeApi = Bukkit.getServicesManager().getKnownServices().stream()
                        .filter(c -> c.getName().equals("net.luckperms.api.LuckPerms")).findFirst().orElse(null);
                if (classeApi == null) return null;
                Object lp = Bukkit.getServicesManager().load(classeApi);
                if (lp == null) return null;
                ClassLoader cl = classeApi.getClassLoader();
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                Class<?> userManager = Class.forName("net.luckperms.api.model.user.UserManager", false, cl);
                Class<?> user = Class.forName("net.luckperms.api.model.user.User", false, cl);
                Class<?> cached = Class.forName("net.luckperms.api.cacheddata.CachedDataManager", false, cl);
                Class<?> meta = Class.forName("net.luckperms.api.cacheddata.CachedMetaData", false, cl);
                Class<?> perms = Class.forName("net.luckperms.api.cacheddata.CachedPermissionData", false, cl);
                Class<?> tristate = Class.forName("net.luckperms.api.util.Tristate", false, cl);
                api = new Api(lp,
                        l.findVirtual(classeApi, "getUserManager", MethodType.methodType(userManager)),
                        l.findVirtual(userManager, "getUser", MethodType.methodType(user, UUID.class)),
                        l.findVirtual(user, "getCachedData", MethodType.methodType(cached)),
                        l.findVirtual(cached, "getMetaData", MethodType.methodType(meta)),
                        l.findVirtual(meta, "getPrefix", MethodType.methodType(String.class)),
                        l.findVirtual(meta, "getSuffix", MethodType.methodType(String.class)),
                        l.findVirtual(cached, "getPermissionData", MethodType.methodType(perms)),
                        l.findVirtual(perms, "checkPermission", MethodType.methodType(tristate, String.class)),
                        l.findVirtual(tristate, "asBoolean", MethodType.methodType(boolean.class)));
                return api;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }
    }

    /** Dados em cache do usuário no LuckPerms (getCachedData()), ou null se ele não estiver carregado. */
    private static Object dados(Api a, UUID id) throws Throwable {
        Object u = a.getUser().invoke(a.getUserManager().invoke(a.luckPerms()), id);
        return u == null ? null : a.getCachedData().invoke(u);
    }

    /** Prefixo e sufixo do jogador no LuckPerms ("" quando não tem), ou null sem LuckPerms. */
    public static String[] prefixoESufixo(UUID id) {
        long agora = System.currentTimeMillis();
        Tag t = TAGS.get(id);
        if (t != null && t.ate() > agora) return new String[]{t.prefixo(), t.sufixo()};
        Api a = api();
        if (a == null) return null;
        try {
            Object d = dados(a, id);
            if (d == null) return null;
            Object meta = a.getMetaData().invoke(d);
            String pre = (String) a.getPrefix().invoke(meta);
            String suf = (String) a.getSuffix().invoke(meta);
            t = new Tag(pre == null ? "" : pre, suf == null ? "" : suf, agora + VALIDADE_MS);
            if (TAGS.size() > 1000) TAGS.values().removeIf(x -> x.ate() <= agora); // não acumula quem já saiu
            TAGS.put(id, t);
            return new String[]{t.prefixo(), t.sufixo()};
        } catch (Throwable e) {
            return null;
        }
    }

    /** Esquece o prefixo/sufixo guardado (ex.: o jogador saiu). */
    public static void esquecer(UUID id) {
        TAGS.remove(id);
    }

    /** O jogador tem a permissão no LuckPerms? null = sem LuckPerms ou jogador ainda não carregado. */
    public static Boolean temPermissao(UUID id, String permissao) {
        Api a = api();
        if (a == null) return null;
        try {
            Object d = dados(a, id);
            if (d == null) return null;
            Object tri = a.checkPermission().invoke(a.getPermissionData().invoke(d), permissao);
            return (boolean) a.asBoolean().invoke(tri);
        } catch (Throwable e) {
            return null;
        }
    }
}
