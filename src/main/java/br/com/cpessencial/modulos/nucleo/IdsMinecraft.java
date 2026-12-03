package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.core.IdsAntigos;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.translation.Translatable;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dados da página "IDs do Minecraft" da documentação: todos os itens e blocos, mobs e entidades, encantamentos,
 * efeitos e biomas que o servidor conhece (lidos dos registros do próprio servidor: sempre batem com a versão
 * dele), com o nome do jogo e o número antigo de cada um (até a 1.12, {@link IdsAntigos}).
 * <p>
 * Os registros não mudam com o servidor ligado: a lista é montada uma vez e guardada. A montagem é dividida em
 * partes pequenas (etapas da documentação, uma por tick), para não pesar no tick do servidor.
 */
final class IdsMinecraft {

    private IdsMinecraft() {}

    private static final int ITENS_POR_ETAPA = 250;
    private static volatile Map<String, Object> pronto;

    /** As etapas que montam (ou só entregam, se já montada) a lista, colocando-a em d.ids no fim. */
    static List<Runnable> passos(Map<String, Object> d) {
        Map<String, Object> cache = pronto;
        if (cache != null) return List.of(() -> d.put("ids", cache));
        Map<String, Object> ids = new LinkedHashMap<>();
        List<Object> itens = new ArrayList<>();
        List<Runnable> p = new ArrayList<>();
        Material[] materiais = Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && !m.isAir())
                .sorted(Comparator.comparing(m -> m.getKey().getKey())).toArray(Material[]::new);
        for (int i = 0; i < materiais.length; i += ITENS_POR_ETAPA) {
            int de = i, ate = Math.min(materiais.length, i + ITENS_POR_ETAPA);
            p.add(() -> {
                for (int j = de; j < ate; j++) {
                    Material m = materiais[j];
                    String id = m.getKey().getKey();
                    // [id, nome, número antigo, tipo: i = item (dá para pegar), b = só bloco (/setblock)]
                    itens.add(Arrays.asList(id, nome(m, id), IdsAntigos.numero("item", id), m.isItem() ? "i" : "b"));
                }
            });
        }
        p.add(() -> {
            ids.put("itens", itens);
            List<Object> entidades = new ArrayList<>();
            for (EntityType t : EntityType.values()) {
                if (t == EntityType.UNKNOWN) continue;
                try {
                    String id = t.getKey().getKey();
                    // [id, nome, número antigo, invocável com /summon]
                    entidades.add(Arrays.asList(id, nome(t, id), IdsAntigos.numero("entidade", id), t.isSpawnable()));
                } catch (RuntimeException ignorado) {
                    // tipo sem nome no registro
                }
            }
            entidades.sort(Comparator.comparing(o -> (String) ((List<?>) o).getFirst()));
            ids.put("entidades", entidades);
        });
        p.add(() -> {
            List<Object> encantamentos = new ArrayList<>();
            for (Object o : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)) {
                org.bukkit.enchantments.Enchantment e = (org.bukkit.enchantments.Enchantment) o;
                String id = chave(o);
                if (id == null) continue;
                // [id, nome, nível máximo]
                encantamentos.add(Arrays.asList(id, nome(o, id), e.getMaxLevel()));
            }
            ids.put("encantamentos", ordenado(encantamentos));
            List<Object> efeitos = new ArrayList<>();
            for (Object o : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)) {
                String id = chave(o);
                if (id != null) efeitos.add(Arrays.asList(id, nome(o, id), IdsAntigos.numero("efeito", id)));
            }
            ids.put("efeitos", ordenado(efeitos));
            List<Object> biomas = new ArrayList<>();
            for (Object o : RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME)) {
                String id = chave(o);
                if (id != null) biomas.add(Arrays.asList(id, nome(o, id)));
            }
            ids.put("biomas", ordenado(biomas));
            pronto = ids;
            d.put("ids", ids);
        });
        return p;
    }

    private static List<Object> ordenado(List<Object> l) {
        l.sort(Comparator.comparing(o -> (String) ((List<?>) o).getFirst()));
        return l;
    }

    /** Id sem "minecraft:" (os de datapacks ficam com o prefixo deles), ou null se não tiver. */
    private static String chave(Object o) {
        try {
            NamespacedKey k = ((Keyed) o).getKey();
            return NamespacedKey.MINECRAFT.equals(k.getNamespace()) ? k.getKey() : k.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Nome no jogo (em inglês, o idioma que vem no servidor); sem tradução, o id arrumado ("red_wool" -> "Red Wool"). */
    private static String nome(Object o, String id) {
        try {
            if (o instanceof Translatable t) {
                String chave = t.translationKey();
                String txt = PlainTextComponentSerializer.plainText().serialize(Component.translatable(chave));
                if (!txt.isBlank() && !txt.equals(chave)) return txt;
            }
        } catch (RuntimeException ignorado) {
            // sem tradução: usa o id
        }
        String s = id.substring(id.indexOf(':') + 1).replace('_', ' ');
        StringBuilder b = new StringBuilder(s.length());
        boolean maiuscula = true;
        for (char c : s.toCharArray()) {
            b.append(maiuscula ? Character.toUpperCase(c) : c);
            maiuscula = c == ' ';
        }
        return b.toString();
    }
}
