package br.com.cpessencial.modulos.cluster;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Um grupo do Cluster (cluster.yml > grupos.&lt;id&gt;): os blocos que quebram juntos e as ferramentas que servem.
 * Blocos e ferramentas aceitam nomes do Minecraft (DIAMOND_ORE) e tags (#logs, #pickaxes, #minecraft:iron_ores).
 *
 * @param ferramentas vazio = qualquer ferramenta (inclusive a mão)
 * @param ativacao    null = a do jogador (ou a padrão do servidor)
 * @param permissao   null = só a cpessencial.cluster.usar
 * @param nome        null = o nome do idioma (interface.cluster.grupos.&lt;id&gt;)
 */
record Grupo(String id, boolean ativado, Set<Material> blocos, Set<Material> ferramentas, boolean mesmoTipo, int limite,
             boolean arvore, String ativacao, String permissao, Material icone, String nome) {

    /** Nomes fáceis para as ferramentas (também valem as tags: #pickaxes, #axes, #shovels, #hoes). */
    private static final java.util.Map<String, String> ATALHOS = java.util.Map.of(
            "QUALQUER_PICARETA", "pickaxes",
            "QUALQUER_MACHADO", "axes",
            "QUALQUER_PA", "shovels",
            "QUALQUER_ENXADA", "hoes",
            "QUALQUER_ESPADA", "swords");

    static Grupo ler(String id, ConfigurationSection s, int limitePadrao, Logger log) {
        Set<Material> blocos = materiais(s.getStringList("blocos"), true, "cluster.yml > grupos." + id + ".blocos", log);
        List<String> fs = s.getStringList("ferramentas");
        boolean qualquer = fs.isEmpty() || fs.stream().anyMatch(f -> f.equals("*") || f.equalsIgnoreCase("QUALQUER"));
        Set<Material> ferramentas = qualquer ? Set.of() : materiais(fs, false, "cluster.yml > grupos." + id + ".ferramentas", log);
        String ativ = s.getString("ativacao", "");
        String perm = s.getString("permissao", "");
        String nome = s.getString("nome", "");
        Material icone = Material.matchMaterial(s.getString("icone", ""));
        if (icone == null || !icone.isItem()) icone = blocos.stream().filter(Material::isItem).findFirst().orElse(Material.STONE);
        return new Grupo(id, s.getBoolean("ativado", true), blocos, ferramentas, s.getBoolean("mesmo-tipo", true),
                Math.max(2, s.getInt("limite", limitePadrao)), s.getBoolean("arvore", false),
                ativ.isBlank() ? null : Ativacao.normalizar(ativ, null), perm.isBlank() ? null : perm.trim(),
                icone, nome.isBlank() ? null : nome);
    }

    boolean temBloco(Material m) {
        return blocos.contains(m);
    }

    boolean qualquerFerramenta() {
        return ferramentas.isEmpty();
    }

    boolean ferramentaServe(ItemStack mao) {
        if (ferramentas.isEmpty()) return true;
        return mao != null && ferramentas.contains(mao.getType());
    }

    /**
     * "Família" do bloco, para o mesmo-tipo: minério de ardósia conta como o minério comum (ferro com ferro de
     * ardósia) e troncos contam pela espécie (carvalho com carvalho descascado).
     */
    static String familia(Material m) {
        String n = m.name();
        if (Tag.LOGS.isTagged(m)) return "LOG:" + Arvores.especie(m);
        if (n.startsWith("DEEPSLATE_") && n.endsWith("_ORE")) return n.substring("DEEPSLATE_".length());
        return n;
    }

    // ------------------------------------------------------------------ leitura das listas

    private static Set<Material> materiais(List<String> nomes, boolean blocos, String onde, Logger log) {
        Set<Material> s = EnumSet.noneOf(Material.class);
        List<String> ruins = new ArrayList<>();
        for (String bruto : nomes) {
            String n = bruto == null ? "" : bruto.trim();
            if (n.isEmpty()) continue;
            String atalho = ATALHOS.get(n.toUpperCase(Locale.ROOT));
            if (atalho != null) n = "#" + atalho;
            if (n.startsWith("#")) {
                Tag<Material> tag = tag(n.substring(1), blocos);
                if (tag == null) ruins.add(bruto);
                else s.addAll(tag.getValues());
                continue;
            }
            Material m = Material.matchMaterial(n);
            if (m == null || (blocos ? !m.isBlock() : !m.isItem())) ruins.add(bruto);
            else s.add(m);
        }
        if (!ruins.isEmpty()) log.warning(onde + ": não reconheço " + String.join(", ", ruins) + " (ignorado).");
        return Collections.unmodifiableSet(s);
    }

    private static Tag<Material> tag(String nome, boolean blocos) {
        NamespacedKey k = NamespacedKey.fromString(nome.toLowerCase(Locale.ROOT));
        if (k == null) return null;
        return Bukkit.getTag(blocos ? Tag.REGISTRY_BLOCKS : Tag.REGISTRY_ITEMS, k, Material.class);
    }
}
