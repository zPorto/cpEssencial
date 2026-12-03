package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Lê o que os comandos de itens recebem: itens (nome ou sintaxe do Minecraft com componentes),
 * encantamentos, atributos, efeitos de poção, cores, flags e raridades — em inglês (nome do Minecraft)
 * ou pelos apelidos em português.
 */
final class LeitorItem {

    private LeitorItem() {}

    // ------------------------------------------------------------------ itens

    /**
     * Item a partir do texto: "diamond_sword", "minecraft:diamond_sword", o número antigo ("35:14", até a 1.12) ou
     * a sintaxe completa com componentes, "diamond_sword[enchantments={sharpness:5}]". null se não existir.
     * @param componentes se a sintaxe com [...] é aceita (inventario.yml > itens.permitir-componentes)
     */
    static ItemStack item(String texto, boolean componentes) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.trim();
        if (t.indexOf('[') >= 0 || t.indexOf('{') >= 0) {
            if (!componentes) return null;
            try {
                ItemStack it = Bukkit.getItemFactory().createItemStack(t);
                return it.getType().isAir() ? null : it;
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        Material m = Material.matchMaterial(t);
        // número antigo do Minecraft (até a 1.12), ex.: 35:14 = lã vermelha (tabela "IDs do Minecraft" da documentação)
        if (m == null) {
            String antigo = br.com.cpessencial.core.IdsAntigos.item(t);
            if (antigo != null) m = Material.matchMaterial(antigo);
        }
        if (m == null || !m.isItem() || m.isAir()) return null;
        return new ItemStack(m);
    }

    /** true se o texto usa a sintaxe de componentes (diamond_sword[...]). */
    static boolean temComponentes(String texto) {
        return texto != null && (texto.indexOf('[') >= 0 || texto.indexOf('{') >= 0);
    }

    /** Nome do item para mensagens: o nome personalizado (com cores) ou o nome traduzido do Minecraft. */
    static Texto.Formatado nome(ItemStack it) {
        // sem dados extras (o comum): não precisa montar o ItemMeta só para descobrir que não há nome
        if (!it.hasItemMeta()) return Texto.fmt("<lang:" + it.translationKey() + ">");
        var meta = it.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return Texto.fmt(MiniMessage.miniMessage().serialize(Objects.requireNonNull(meta.displayName())));
        return Texto.fmt("<lang:" + it.translationKey() + ">");
    }

    /** Nomes de todos os itens (para sugestões). */
    static List<String> materiais(String comeco) {
        String c = comeco == null ? "" : comeco.toLowerCase(Locale.ROOT).replace("minecraft:", "");
        List<String> l = new ArrayList<>();
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isItem() || m.isAir()) continue;
            String n = m.getKey().getKey();
            if (n.startsWith(c)) l.add(n);
            if (l.size() >= 200) break;
        }
        return l;
    }

    // ------------------------------------------------------------------ registros com apelidos

    /** Apelidos em português -> nome do Minecraft. */
    static final Map<String, String> ENCANTAMENTOS = mapa(
            "protecao", "protection", "protecao-fogo", "fire_protection", "queda-suave", "feather_falling",
            "protecao-explosao", "blast_protection", "protecao-projeteis", "projectile_protection",
            "respiracao", "respiration", "afinidade-aquatica", "aqua_affinity", "espinhos", "thorns",
            "passos-profundos", "depth_strider", "passos-gelados", "frost_walker", "maldicao-vinculo", "binding_curse",
            "velocidade-alma", "soul_speed", "passos-furtivos", "swift_sneak", "afiacao", "sharpness",
            "julgamento", "smite", "ruina-artropodes", "bane_of_arthropods", "repulsao", "knockback",
            "aspecto-flamejante", "fire_aspect", "saque", "looting", "alcance-varredura", "sweeping_edge",
            "eficiencia", "efficiency", "toque-suave", "silk_touch", "inquebravel", "unbreaking",
            "fortuna", "fortune", "forca", "power", "impacto", "punch", "chama", "flame", "infinidade", "infinity",
            "sorte-do-mar", "luck_of_the_sea", "isca", "lure", "lealdade", "loyalty", "empalamento", "impaling",
            "correnteza", "riptide", "canalizacao", "channeling", "multiplos-disparos", "multishot",
            "carga-rapida", "quick_charge", "perfuracao", "piercing", "remendo", "mending",
            "maldicao-desaparecimento", "vanishing_curse", "densidade", "density", "brecha", "breach",
            "rajada-de-vento", "wind_burst", "investida", "lunge");

    static final Map<String, String> ATRIBUTOS = mapa(
            "dano", "attack_damage", "velocidade-ataque", "attack_speed", "repulsao-ataque", "attack_knockback",
            "vida", "max_health", "armadura", "armor", "resistencia-armadura", "armor_toughness",
            "velocidade", "movement_speed", "velocidade-voo", "flying_speed", "sorte", "luck",
            "resistencia-repulsao", "knockback_resistance", "tamanho", "scale", "pulo", "jump_strength",
            "gravidade", "gravity", "altura-passo", "step_height", "alcance-blocos", "block_interaction_range",
            "alcance-entidades", "entity_interaction_range", "velocidade-quebra", "block_break_speed",
            "absorcao", "max_absorption", "queda-segura", "safe_fall_distance", "dano-queda", "fall_damage_multiplier",
            "velocidade-mineracao", "mining_efficiency", "oxigenio", "oxygen_bonus", "velocidade-agua", "water_movement_efficiency",
            "velocidade-agachado", "sneaking_speed", "alcance-varredura", "sweeping_damage_ratio",
            "velocidade-submerso", "submerged_mining_speed", "queimadura", "burning_time", "explosao", "explosion_knockback_resistance");

    static final Map<String, String> EFEITOS = mapa(
            "velocidade", "speed", "lentidao", "slowness", "pressa", "haste", "cansaco", "mining_fatigue",
            "forca", "strength", "cura", "instant_health", "dano", "instant_damage", "salto", "jump_boost",
            "nausea", "nausea", "regeneracao", "regeneration", "resistencia", "resistance",
            "resistencia-fogo", "fire_resistance", "respiracao", "water_breathing", "invisibilidade", "invisibility",
            "cegueira", "blindness", "visao-noturna", "night_vision", "fome", "hunger", "fraqueza", "weakness",
            "veneno", "poison", "decomposicao", "wither", "vida-extra", "health_boost", "absorcao", "absorption",
            "saturacao", "saturation", "brilho", "glowing", "levitacao", "levitation", "sorte", "luck",
            "azar", "unluck", "queda-lenta", "slow_falling", "conduite", "conduit_power", "golfinho", "dolphins_grace",
            "ma-sorte", "bad_omen", "heroi", "hero_of_the_village", "escuridao", "darkness");

    /** Operações dos atributos. */
    static final Map<String, AttributeModifier.Operation> OPERACOES = new LinkedHashMap<>();
    /** Grupos de slots dos atributos. */
    static final Map<String, EquipmentSlotGroup> SLOTS = new LinkedHashMap<>();
    /** Flags (esconder partes da descrição do item). */
    static final Map<String, ItemFlag> FLAGS = new LinkedHashMap<>();
    static final Map<String, ItemRarity> RARIDADES = new LinkedHashMap<>();
    static final Map<String, Color> CORES = new LinkedHashMap<>();

    static {
        OPERACOES.put("somar", AttributeModifier.Operation.ADD_NUMBER);
        OPERACOES.put("somar-porcentagem", AttributeModifier.Operation.ADD_SCALAR);
        OPERACOES.put("multiplicar", AttributeModifier.Operation.MULTIPLY_SCALAR_1);

        SLOTS.put("qualquer", EquipmentSlotGroup.ANY);
        SLOTS.put("mao", EquipmentSlotGroup.MAINHAND);
        SLOTS.put("mao-secundaria", EquipmentSlotGroup.OFFHAND);
        SLOTS.put("maos", EquipmentSlotGroup.HAND);
        SLOTS.put("cabeca", EquipmentSlotGroup.HEAD);
        SLOTS.put("peito", EquipmentSlotGroup.CHEST);
        SLOTS.put("pernas", EquipmentSlotGroup.LEGS);
        SLOTS.put("pes", EquipmentSlotGroup.FEET);
        SLOTS.put("armadura", EquipmentSlotGroup.ARMOR);
        SLOTS.put("corpo", EquipmentSlotGroup.BODY);

        FLAGS.put("encantamentos", ItemFlag.HIDE_ENCHANTS);
        FLAGS.put("atributos", ItemFlag.HIDE_ATTRIBUTES);
        FLAGS.put("inquebravel", ItemFlag.HIDE_UNBREAKABLE);
        FLAGS.put("pode-quebrar", ItemFlag.HIDE_DESTROYS);
        FLAGS.put("pode-colocar", ItemFlag.HIDE_PLACED_ON);
        FLAGS.put("extras", ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        FLAGS.put("tintura", ItemFlag.HIDE_DYE);
        FLAGS.put("acabamento", ItemFlag.HIDE_ARMOR_TRIM);
        FLAGS.put("livro", ItemFlag.HIDE_STORED_ENCHANTS);

        RARIDADES.put("comum", ItemRarity.COMMON);
        RARIDADES.put("incomum", ItemRarity.UNCOMMON);
        RARIDADES.put("raro", ItemRarity.RARE);
        RARIDADES.put("epico", ItemRarity.EPIC);

        CORES.put("branco", Color.WHITE);
        CORES.put("prata", Color.SILVER);
        CORES.put("cinza", Color.GRAY);
        CORES.put("preto", Color.BLACK);
        CORES.put("vermelho", Color.RED);
        CORES.put("vinho", Color.MAROON);
        CORES.put("amarelo", Color.YELLOW);
        CORES.put("oliva", Color.OLIVE);
        CORES.put("lima", Color.LIME);
        CORES.put("verde", Color.GREEN);
        CORES.put("ciano", Color.AQUA);
        CORES.put("azul-petroleo", Color.TEAL);
        CORES.put("azul", Color.BLUE);
        CORES.put("marinho", Color.NAVY);
        CORES.put("rosa", Color.FUCHSIA);
        CORES.put("roxo", Color.PURPLE);
        CORES.put("laranja", Color.ORANGE);
    }

    private static Map<String, String> mapa(String... pares) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pares.length; i += 2) m.put(pares[i], pares[i + 1]);
        return m;
    }

    /** Procura no registro pelo nome do Minecraft ("sharpness", "minecraft:sharpness") ou pelo apelido. */
    private static <T extends Keyed> T doRegistro(Registry<T> reg, Map<String, String> apelidos, String nome) {
        if (nome == null || nome.isBlank()) return null;
        String n = nome.trim().toLowerCase(Locale.ROOT);
        String vanilla = apelidos.get(n);
        if (vanilla != null) n = vanilla;
        NamespacedKey k = NamespacedKey.fromString(n.replace('-', '_'));
        if (k == null) return null;
        return reg.get(k);
    }

    static Enchantment encantamento(String nome) {
        return doRegistro(Registry.ENCHANTMENT, ENCANTAMENTOS, nome);
    }

    static Attribute atributo(String nome) {
        return doRegistro(Registry.ATTRIBUTE, ATRIBUTOS, nome);
    }

    static PotionEffectType efeito(String nome) {
        return doRegistro(Registry.EFFECT, EFEITOS, nome);
    }

    /** Nome curto para mostrar: "sharpness" (minecraft) ou "outroplugin:nome". */
    static String chave(Keyed k) {
        NamespacedKey key = k.getKey();
        return key.getNamespace().equals(NamespacedKey.MINECRAFT) ? key.getKey() : key.toString();
    }

    /** Sugestões: apelidos em português (só os que existem nesta versão) + nomes do Minecraft. */
    static List<String> nomesEncantamentos() {
        return nomes(Registry.ENCHANTMENT, ENCANTAMENTOS, LeitorItem::encantamento);
    }

    static List<String> nomesAtributos() {
        return nomes(Registry.ATTRIBUTE, ATRIBUTOS, LeitorItem::atributo);
    }

    static List<String> nomesEfeitos() {
        return nomes(Registry.EFFECT, EFEITOS, LeitorItem::efeito);
    }

    private static <T extends Keyed> List<String> nomes(Registry<T> reg, Map<String, String> apelidos, Function<String, T> ler) {
        List<String> l = new ArrayList<>();
        for (String a : apelidos.keySet()) if (ler.apply(a) != null && !l.contains(a)) l.add(a);
        reg.stream().map(LeitorItem::chave).sorted().forEach(n -> {
            if (!l.contains(n)) l.add(n);
        });
        return l;
    }

    /** Cor: "#RRGGBB", "RRGGBB" ou um nome (vermelho, azul...; também em inglês: red, blue...). null se inválida. */
    static Color cor(String texto) {
        if (texto == null) return null;
        String t = texto.trim().toLowerCase(Locale.ROOT);
        Color c = CORES.get(t);
        if (c != null) return c;
        String hex = t.startsWith("#") ? t.substring(1) : t;
        if (hex.matches("[0-9a-f]{6}")) return Color.fromRGB(Integer.parseInt(hex, 16));
        var nomeada = net.kyori.adventure.text.format.NamedTextColor.NAMES.value(t);
        return nomeada == null ? null : Color.fromRGB(nomeada.value());
    }

    static String hex(Color c) {
        return String.format("#%06X", c.asRGB());
    }

    /** "sim"/"nao" (também true/false, yes/no, on/off). null se não for nenhum. */
    static Boolean simNao(String texto) {
        if (texto == null) return null;
        return switch (texto.trim().toLowerCase(Locale.ROOT)) {
            case "sim", "s", "true", "yes", "y", "on", "ligado" -> true;
            case "nao", "não", "n", "false", "no", "off", "desligado" -> false;
            default -> null;
        };
    }

    /** Chave do mapa a partir do valor (para mostrar flags, slots etc. em português). */
    static <V> String apelidoDe(Map<String, V> mapa, V valor) {
        for (var e : mapa.entrySet()) if (e.getValue().equals(valor)) return e.getKey();
        return String.valueOf(valor).toLowerCase(Locale.ROOT);
    }

    static <V> V doMapa(Map<String, V> mapa, String texto, Function<String, V> alternativa) {
        if (texto == null) return null;
        String t = texto.trim().toLowerCase(Locale.ROOT);
        V v = mapa.get(t);
        if (v != null) return v;
        try {
            return alternativa.apply(t.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
