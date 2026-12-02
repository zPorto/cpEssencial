package br.com.cpessencial.core;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.logging.Level;

/**
 * Placeholders do cpEssencial no PlaceholderAPI (%cpessencial_...%), quando ele está instalado. Cada módulo
 * registra os seus ({@link #fonte}); a classe que conversa com o PlaceholderAPI fica em src/integracoes/java e
 * só é carregada se ele existir (o cpEssencial funciona igual sem ele).
 */
public final class PlaceholdersPapi {

    private PlaceholdersPapi() {}

    /** Nome (ex.: "nick") -> quem responde por %cpessencial_nick% e %cpessencial_nick_...%. */
    private static final Map<String, BiFunction<OfflinePlayer, String, String>> FONTES = new ConcurrentHashMap<>();
    private static Object expansao;

    /** Um módulo responde pelos placeholders que começam com este nome. */
    public static void fonte(String nome, BiFunction<OfflinePlayer, String, String> valor) {
        FONTES.put(nome, valor);
    }

    public static void remover(String nome) {
        FONTES.remove(nome);
    }

    private static String valor(OfflinePlayer p, String params) {
        // o nome mais comprido primeiro: "nome_real" antes de "nome"
        String melhor = null;
        for (String k : FONTES.keySet()) {
            if ((params.equals(k) || params.startsWith(k + "_")) && (melhor == null || k.length() > melhor.length())) melhor = k;
        }
        if (melhor == null) return null;
        try {
            return FONTES.get(melhor).apply(p, params);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Registra os placeholders no PlaceholderAPI (se ele estiver instalado). */
    public static void ligar(JavaPlugin plugin) {
        if (expansao != null || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return;
        try {
            Class<?> c = Class.forName("br.com.cpessencial.integracoes.ExpansaoPlaceholderApi");
            BiFunction<OfflinePlayer, String, String> f = PlaceholdersPapi::valor;
            Object e = c.getConstructor(String.class, BiFunction.class).newInstance(plugin.getPluginMeta().getVersion(), f);
            if (Boolean.TRUE.equals(c.getMethod("registrar").invoke(e))) {
                expansao = e;
                plugin.getLogger().info("PlaceholderAPI: placeholders %cpessencial_...% registrados (ex.: %cpessencial_nick%).");
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui registrar os placeholders no PlaceholderAPI", e);
        }
    }

    public static void desligar() {
        if (expansao == null) return;
        try {
            expansao.getClass().getMethod("desregistrar").invoke(expansao);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignorado) {
            // o PlaceholderAPI já foi desligado
        }
        expansao = null;
    }
}
