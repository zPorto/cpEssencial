package br.com.cpessencial.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Aquecimento, uma vez ao ligar, numa thread à parte de baixa prioridade: a primeira vez que um caminho roda o Java
 * ainda está carregando classes e interpretando o código, e o primeiro /cpe comandos, menu ou item do dia podia
 * levar 10-25 ms na thread do servidor. Aqui esses caminhos rodam antes, longe do tick: os textos dos idiomas
 * (lidos direto do .jar) passam pelo MiniMessage e as classes de item do Paper são preparadas. Não mexe em nada do
 * servidor nem do plugin; qualquer erro é ignorado (o aquecimento só adianta trabalho).
 */
public final class Aquecimento {

    private Aquecimento() {}

    private static final List<Material> ITENS = List.of(Material.DIAMOND_SWORD, Material.POTION, Material.LEATHER_CHESTPLATE,
            Material.PLAYER_HEAD, Material.ENCHANTED_BOOK, Material.WRITTEN_BOOK, Material.FIREWORK_ROCKET, Material.SHIELD,
            Material.COMPASS, Material.OAK_SIGN, Material.WHITE_BANNER, Material.CROSSBOW, Material.BUNDLE, Material.ARROW);

    public static void iniciar(JavaPlugin plugin) {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(3000); // deixa o servidor terminar de ligar
                rodar(plugin);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable ignorado) {
                // só adiantava trabalho: sem aquecimento, tudo funciona igual
            }
        }, "cpEssencial-aquecimento");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Carrega (sem executar) as classes do plugin: o primeiro menu ou comando de cada módulo não lê mais o .jar no tick. */
    private static void carregarClasses(JavaPlugin plugin) {
        try {
            java.io.File jar = new java.io.File(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
            ClassLoader cl = plugin.getClass().getClassLoader();
            try (java.util.jar.JarFile j = new java.util.jar.JarFile(jar)) {
                for (var e : java.util.Collections.list(j.entries())) {
                    String n = e.getName();
                    if (!n.startsWith("br/com/cpessencial/") || !n.endsWith(".class")) continue;
                    try {
                        Class.forName(n.substring(0, n.length() - 6).replace('/', '.'), false, cl);
                    } catch (Throwable ignorado) {
                        // classe de outra versão do Minecraft (só é usada onde existe)
                    }
                }
            }
        } catch (Exception ignorado) {
            // sem acesso ao .jar: as classes carregam quando forem usadas, como sempre
        }
    }

    private static void rodar(JavaPlugin plugin) {
        carregarClasses(plugin);
        List<String> textos = new ArrayList<>();
        for (String recurso : List.of("idiomas/pt_BR.yml", "idiomas/en_US.yml")) {
            try (InputStream in = plugin.getResource(recurso)) {
                if (in == null) continue;
                YamlConfiguration y = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String k : y.getKeys(true)) {
                    Object v = y.get(k);
                    if (v instanceof String s) textos.add(s);
                    else if (v instanceof List<?> l) for (Object o : l) if (o instanceof String s) textos.add(s);
                }
                y.saveToString(); // o YAML também (salvar opções)
            } catch (Exception ignorado) {
                // segue com o que leu
            }
        }
        for (int volta = 0; volta < 4; volta++) { // algumas voltas: o Java otimiza o leitor de MiniMessage depois de muitos usos
            for (String s : textos) {
                try {
                    Texto.aquecer(s);
                } catch (RuntimeException ignorado) {
                    // texto com erro de formatação: o plugin avisa quando for usado
                }
            }
        }
        for (Material m : ITENS) {
            try {
                ItemStack i = new ItemStack(m);
                ItemMeta meta = i.getItemMeta();
                if (meta == null) continue;
                meta.displayName(Component.text("cpEssencial"));
                meta.lore(List.of(Component.text("aquecimento")));
                i.setItemMeta(meta);
                // e com encantamento (o /dar e o /encantar montam o ItemMeta de itens encantados)
                ItemStack e = new ItemStack(m);
                e.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.UNBREAKING, 3);
                e.getItemMeta();
                e.hasItemMeta();
            } catch (Throwable ignorado) {
                // item que esta versão não tem
            }
        }
    }
}
