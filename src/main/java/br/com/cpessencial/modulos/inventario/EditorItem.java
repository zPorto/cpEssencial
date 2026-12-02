package br.com.cpessencial.modulos.inventario;

import br.com.cpessencial.core.Compat;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /editaritem &lt;propriedade&gt; [valor]: muda qualquer propriedade do item da mão (inquebrável,
 * durabilidade, brilho, flags, atributos, cor, efeitos de poção, cabeça, tamanho do monte, raridade,
 * modelo...), mostra tudo dele (info), duplica ou apaga.
 */
final class EditorItem {

    /** Propriedades, na ordem das sugestões. */
    static final List<String> PROPRIEDADES = List.of("info", "quantidade", "inquebravel", "durabilidade", "durabilidade-maxima",
            "brilho", "flags", "atributo", "cor", "pocao", "cabeca", "empilhar", "raridade", "modelo", "planar",
            "resistente-fogo", "esconder-descricao", "encantabilidade", "duplicar", "apagar");

    private final ItensComandos mod;

    EditorItem(ItensComandos mod) {
        this.mod = mod;
    }

    void executar(Ctx c) {
        Player p = c.jogador();
        String prop = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        ItemStack it = ItensComandos.mao(p);
        String v = c.arg(1);
        switch (prop) {
            case "info" -> {
                info(c, it);
                return;
            }
            case "duplicar" -> {
                int qtd = v == null ? it.getAmount() : c.inteiro(1);
                int max = Math.max(1, mod.conf().getInt("quantidade-maxima", 2304));
                if (qtd < 1 || (qtd > max && !c.tem(ItensComandos.SEM_LIMITE))) throw Falha.msg("quantidade-invalida", "maximo", max);
                ItemStack copia = it.clone();
                copia.setAmount(1);
                int caiu = mod.entregar(p, copia, qtd);
                c.msg("duplicado", "quantidade", qtd, "item", LeitorItem.nome(it));
                if (caiu > 0) c.msg("sobrou-no-chao", "quantidade", caiu, "jogador", p.getName());
                return;
            }
            case "apagar" -> {
                p.getInventory().setItemInMainHand(null);
                c.msg("apagado", "item", LeitorItem.nome(it));
                return;
            }
            case "quantidade" -> {
                int n = c.inteiro(1, "quantidade <1-99>");
                if (n < 1 || n > 99) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", n);
                it.setAmount(n);
                fim(c, p, it, prop, n);
                return;
            }
            default -> { }
        }
        ItemMeta meta = it.getItemMeta();
        Object mostrar = switch (prop) {
            case "inquebravel" -> {
                boolean b = simNao(c, prop, v);
                meta.setUnbreakable(b);
                yield sim(b);
            }
            case "planar" -> {
                boolean b = simNao(c, prop, v);
                novo(prop, meta, "setGlider", new Class<?>[]{boolean.class}, b);
                yield sim(b);
            }
            case "resistente-fogo" -> {
                boolean b = simNao(c, prop, v);
                meta.setFireResistant(b);
                yield sim(b);
            }
            case "esconder-descricao" -> {
                boolean b = simNao(c, prop, v);
                meta.setHideTooltip(b);
                yield sim(b);
            }
            case "brilho" -> {
                if ("padrao".equalsIgnoreCase(v)) {
                    meta.setEnchantmentGlintOverride(null);
                    yield mod.bruto("texto-padrao");
                }
                boolean b = simNao(c, prop, v);
                meta.setEnchantmentGlintOverride(b);
                yield sim(b);
            }
            case "durabilidade" -> {
                if (!(meta instanceof Damageable d) || durabilidadeMaxima(it, d) <= 0) throw Falha.msg("nao-suporta", "propriedade", prop);
                int max = durabilidadeMaxima(it, d);
                if (v == null) throw Falha.uso("durabilidade <restante|cheia>");
                int restante = v.equalsIgnoreCase("cheia") || v.equalsIgnoreCase("max") ? max : c.inteiro(1);
                if (restante < 1 || restante > max) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                d.setDamage(max - restante);
                yield restante + "/" + max;
            }
            case "durabilidade-maxima" -> {
                if (!(meta instanceof Damageable d)) throw Falha.msg("nao-suporta", "propriedade", prop);
                if (v == null) throw Falha.uso("durabilidade-maxima <numero|padrao>");
                if (v.equalsIgnoreCase("padrao")) {
                    d.setMaxDamage(null);
                    yield mod.bruto("texto-padrao");
                }
                int n = c.inteiro(1);
                if (n < 1) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                d.setMaxDamage(n);
                yield n;
            }
            case "empilhar" -> {
                if (v == null) throw Falha.uso("empilhar <1-99|padrao>");
                if (v.equalsIgnoreCase("padrao")) {
                    meta.setMaxStackSize(null);
                    yield mod.bruto("texto-padrao");
                }
                int n = c.inteiro(1);
                if (n < 1 || n > 99) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                meta.setMaxStackSize(n);
                yield n;
            }
            case "encantabilidade" -> {
                if (v == null) throw Falha.uso("encantabilidade <numero|padrao>");
                if (v.equalsIgnoreCase("padrao")) {
                    novo(prop, meta, "setEnchantable", new Class<?>[]{Integer.class}, (Object) null);
                    yield mod.bruto("texto-padrao");
                }
                int n = c.inteiro(1);
                if (n < 1) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                novo(prop, meta, "setEnchantable", new Class<?>[]{Integer.class}, n);
                yield n;
            }
            case "raridade" -> {
                if (v == null) throw Falha.uso("raridade <comum|incomum|raro|epico|padrao>");
                if (v.equalsIgnoreCase("padrao")) {
                    meta.setRarity(null);
                    yield mod.bruto("texto-padrao");
                }
                ItemRarity r = LeitorItem.doMapa(LeitorItem.RARIDADES, v, ItemRarity::valueOf);
                if (r == null) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                meta.setRarity(r);
                yield LeitorItem.apelidoDe(LeitorItem.RARIDADES, r);
            }
            case "modelo" -> {
                if (v == null) throw Falha.uso("modelo <namespace:id|padrao>");
                if (v.equalsIgnoreCase("padrao")) {
                    novo(prop, meta, "setItemModel", new Class<?>[]{NamespacedKey.class}, (Object) null);
                    yield mod.bruto("texto-padrao");
                }
                NamespacedKey k = NamespacedKey.fromString(v.toLowerCase(Locale.ROOT));
                if (k == null) throw Falha.msg("valor-invalido", "propriedade", prop, "valor", v);
                novo(prop, meta, "setItemModel", new Class<?>[]{NamespacedKey.class}, k);
                yield k.toString();
            }
            case "flags" -> flags(c, meta);
            case "atributo" -> atributo(c, meta);
            case "cor" -> cor(c, meta, it);
            case "pocao" -> pocao(c, meta);
            case "cabeca" -> {
                if (!(meta instanceof SkullMeta s)) throw Falha.msg("nao-suporta", "propriedade", prop);
                if (v == null) throw Falha.uso("cabeca <jogador>");
                // nunca pergunta à Mojang no tick (getOfflinePlayer(nome) pode travar o servidor): online, depois o
                // cache do servidor; senão só o nome, e o Paper busca a pele em segundo plano
                org.bukkit.OfflinePlayer dono = Bukkit.getPlayerExact(v);
                if (dono == null) dono = Bukkit.getOfflinePlayerIfCached(v);
                if (dono != null) s.setOwningPlayer(dono);
                else s.setPlayerProfile(Bukkit.createProfile(v));
                yield v;
            }
            default -> throw Falha.msg("propriedade-invalida", "propriedade", prop, "lista", String.join(", ", PROPRIEDADES));
        };
        it.setItemMeta(meta);
        fim(c, p, it, prop, mostrar);
    }

    private void fim(Ctx c, Player p, ItemStack it, String prop, Object valor) {
        ItensComandos.guardar(p, it);
        c.msg("editado", "propriedade", prop, "valor", valor);
    }

    private boolean simNao(Ctx c, String prop, String v) {
        if (v == null) throw Falha.uso(prop + " <sim|nao>");
        Boolean b = LeitorItem.simNao(v);
        if (b == null) throw Falha.uso(prop + " <sim|nao>");
        return b;
    }

    /** Propriedade que só existe em versões mais novas do Minecraft (1.21.2+): avisa se o servidor não tem. */
    private static Object novo(String prop, ItemMeta meta, String metodo, Class<?>[] tipos, Object... args) {
        try {
            return Compat.chamar(meta, ItemMeta.class, metodo, tipos, args);
        } catch (Compat.Indisponivel e) {
            throw Falha.msg("indisponivel-na-versao", "propriedade", prop, "versao", Compat.versao());
        }
    }

    /** Lê uma propriedade nova; nas versões que não têm, o item também não tem. */
    private static Object ler(ItemMeta meta, String metodo) {
        return Compat.metodo(ItemMeta.class, metodo).map(m -> {
            try {
                return m.invoke(meta);
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }).orElse(null);
    }

    private String sim(boolean b) {
        return mod.bruto(b ? "texto-sim" : "texto-nao");
    }

    private static int durabilidadeMaxima(ItemStack it, Damageable d) {
        return d.hasMaxDamage() ? d.getMaxDamage() : it.getType().getMaxDurability();
    }

    // ------------------------------------------------------------------ partes com subcomandos

    private Object flags(Ctx c, ItemMeta meta) {
        String acao = c.argObrigatorio(1, "flags <adicionar|remover|todas|limpar> [flag]").toLowerCase(Locale.ROOT);
        switch (acao) {
            case "todas" -> meta.addItemFlags(ItemFlag.values());
            case "limpar" -> meta.removeItemFlags(ItemFlag.values());
            case "adicionar", "remover" -> {
                String nome = c.argObrigatorio(2, "flags " + acao + " <flag>");
                ItemFlag f = LeitorItem.doMapa(LeitorItem.FLAGS, nome, n -> ItemFlag.valueOf(n.startsWith("HIDE_") ? n : "HIDE_" + n));
                if (f == null) throw Falha.msg("valor-invalido", "propriedade", "flags", "valor", nome);
                if (acao.equals("adicionar")) meta.addItemFlags(f);
                else meta.removeItemFlags(f);
            }
            default -> throw Falha.uso("flags <adicionar|remover|todas|limpar> [flag]");
        }
        return textoFlags(meta);
    }

    private Object atributo(Ctx c, ItemMeta meta) {
        String uso = "atributo <adicionar|remover|limpar> [atributo] [valor] [operacao] [slot]";
        String acao = c.argObrigatorio(1, uso).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "limpar" -> {
                meta.setAttributeModifiers(null);
                return mod.bruto("texto-nenhum");
            }
            case "remover" -> {
                String nome = c.argObrigatorio(2, "atributo remover <atributo>");
                Attribute a = LeitorItem.atributo(nome);
                if (a == null) throw Falha.msg("atributo-invalido", "atributo", nome);
                if (!meta.removeAttributeModifier(a)) throw Falha.msg("atributo-nao-tem", "atributo", LeitorItem.chave(a));
                return textoAtributos(meta);
            }
            case "adicionar" -> {
                String usoAdd = "atributo adicionar <atributo> <valor> [somar|somar-porcentagem|multiplicar] [slot]";
                String nome = c.argObrigatorio(2, usoAdd);
                Attribute a = LeitorItem.atributo(nome);
                if (a == null) throw Falha.msg("atributo-invalido", "atributo", nome);
                c.argObrigatorio(3, usoAdd);
                double valor = c.decimal(3);
                AttributeModifier.Operation op = AttributeModifier.Operation.ADD_NUMBER;
                if (c.arg(4) != null) {
                    op = LeitorItem.doMapa(LeitorItem.OPERACOES, c.arg(4), AttributeModifier.Operation::valueOf);
                    if (op == null) throw Falha.msg("valor-invalido", "propriedade", "operacao", "valor", c.arg(4));
                }
                EquipmentSlotGroup slot = EquipmentSlotGroup.ANY;
                if (c.arg(5) != null) {
                    slot = LeitorItem.SLOTS.get(c.arg(5).toLowerCase(Locale.ROOT));
                    if (slot == null) slot = EquipmentSlotGroup.getByName(c.arg(5).toLowerCase(Locale.ROOT));
                    if (slot == null) throw Falha.msg("valor-invalido", "propriedade", "slot", "valor", c.arg(5));
                }
                NamespacedKey chave = new NamespacedKey(mod.plugin(), "itens-" + UUID.randomUUID().toString().substring(0, 8));
                meta.addAttributeModifier(a, new AttributeModifier(chave, valor, op, slot));
                return textoAtributos(meta);
            }
            default -> throw Falha.uso(uso);
        }
    }

    private Object cor(Ctx c, ItemMeta meta, ItemStack it) {
        String v = c.argObrigatorio(1, "cor <#RRGGBB|nome>");
        Color cor = LeitorItem.cor(v);
        if (cor == null) throw Falha.msg("cor-invalida", "cor", v);
        if (meta instanceof LeatherArmorMeta l) l.setColor(cor);
        else if (meta instanceof PotionMeta pm) pm.setColor(cor);
        else if (meta instanceof FireworkEffectMeta fm) fm.setEffect(FireworkEffect.builder().withColor(cor).build());
        else throw Falha.msg("nao-suporta", "propriedade", "cor");
        return LeitorItem.hex(cor);
    }

    private Object pocao(Ctx c, ItemMeta meta) {
        if (!(meta instanceof PotionMeta pm)) throw Falha.msg("nao-suporta", "propriedade", "pocao");
        String uso = "pocao <efeito|limpar> [segundos] [nivel]";
        String nome = c.argObrigatorio(1, uso);
        if (nome.equalsIgnoreCase("limpar")) {
            pm.clearCustomEffects();
            return mod.bruto("texto-nenhum");
        }
        PotionEffectType tipo = LeitorItem.efeito(nome);
        if (tipo == null) throw Falha.msg("efeito-invalido", "efeito", nome);
        c.argObrigatorio(2, uso);
        int segundos = c.inteiro(2);
        int nivel = c.arg(3) != null ? c.inteiro(3) : 1;
        if (segundos < 1 || nivel < 1 || nivel > 255) throw Falha.msg("valor-invalido", "propriedade", "pocao", "valor", segundos + "s/" + nivel);
        pm.addCustomEffect(new PotionEffect(tipo, segundos * 20, nivel - 1), true);
        return LeitorItem.chave(tipo) + " " + nivel + " (" + segundos + "s)";
    }

    // ------------------------------------------------------------------ info

    private void info(Ctx c, ItemStack it) {
        ItemMeta m = it.getItemMeta();
        String nenhum = mod.bruto("texto-nenhum");
        String nome = m.hasDisplayName() && m.displayName() != null ? MiniMessage.miniMessage().serialize(m.displayName()) : nenhum;
        List<String> lore = new ArrayList<>();
        if (m.hasLore() && m.lore() != null) for (Component l : m.lore()) lore.add(MiniMessage.miniMessage().serialize(l));
        List<String> enc = new ArrayList<>();
        for (Map.Entry<Enchantment, Integer> e : ItensComandos.encantamentos(it).entrySet()) enc.add(LeitorItem.chave(e.getKey()) + " " + e.getValue());
        String durabilidade = nenhum;
        if (m instanceof Damageable d && durabilidadeMaxima(it, d) > 0) {
            int max = durabilidadeMaxima(it, d);
            durabilidade = (max - d.getDamage()) + "/" + max;
        }
        List<String> extras = new ArrayList<>();
        if (m.hasRarity()) extras.add(mod.bruto("info-raridade") + " " + LeitorItem.apelidoDe(LeitorItem.RARIDADES, m.getRarity()));
        if (m.hasMaxStackSize()) extras.add(mod.bruto("info-monte") + " " + m.getMaxStackSize());
        if (Boolean.TRUE.equals(ler(m, "hasItemModel"))) extras.add(mod.bruto("info-modelo") + " " + ler(m, "getItemModel"));
        if (m.hasEnchantmentGlintOverride()) extras.add(mod.bruto("info-brilho") + " " + sim(Boolean.TRUE.equals(m.getEnchantmentGlintOverride())));
        if (Boolean.TRUE.equals(ler(m, "isGlider"))) extras.add(mod.bruto("info-planar"));
        if (m.isFireResistant()) extras.add(mod.bruto("info-resistente-fogo"));
        if (m.isHideTooltip()) extras.add(mod.bruto("info-esconder-descricao"));
        if (Boolean.TRUE.equals(ler(m, "hasEnchantable"))) extras.add(mod.bruto("info-encantabilidade") + " " + ler(m, "getEnchantable"));
        if (m instanceof PotionMeta pm) {
            for (PotionEffect e : pm.getCustomEffects()) extras.add(LeitorItem.chave(e.getType()) + " " + (e.getAmplifier() + 1) + " (" + e.getDuration() / 20 + "s)");
            if (pm.hasColor() && pm.getColor() != null) extras.add(mod.bruto("info-cor") + " " + LeitorItem.hex(pm.getColor()));
        }
        if (m instanceof LeatherArmorMeta l) extras.add(mod.bruto("info-cor") + " " + LeitorItem.hex(l.getColor()));
        if (m instanceof SkullMeta s && s.getOwningPlayer() != null && s.getOwningPlayer().getName() != null) {
            extras.add(mod.bruto("info-cabeca") + " " + s.getOwningPlayer().getName());
        }

        c.separador();
        c.msg("item-info", "item", LeitorItem.nome(it), "material", it.getType().getKey().getKey(),
                "quantidade", it.getAmount(), "monte", it.getMaxStackSize(),
                "nome", Texto.fmt(nome),
                "lore", lore.isEmpty() ? nenhum : Texto.fmt(String.join("<suave> | </suave>", lore)),
                "encantamentos", enc.isEmpty() ? nenhum : String.join(", ", enc),
                "durabilidade", durabilidade, "inquebravel", sim(m.isUnbreakable()),
                "flags", textoFlags(m), "atributos", textoAtributos(m),
                "extras", extras.isEmpty() ? nenhum : String.join(", ", extras));

        // botão para copiar o comando que recria este item (o mesmo item, com todos os componentes)
        String comando = "/item " + it.getType().getKey().getKey() + m.getAsComponentString() + (it.getAmount() > 1 ? " " + it.getAmount() : "");
        String rotulo = mod.bruto("item-info-copiar");
        if (!rotulo.isEmpty()) {
            c.sender.sendMessage(Texto.componente(rotulo)
                    .clickEvent(ClickEvent.copyToClipboard(comando))
                    .hoverEvent(HoverEvent.showText(Component.text(comando))));
        }
        c.separador();
    }

    private String textoFlags(ItemMeta m) {
        if (m.getItemFlags().isEmpty()) return mod.bruto("texto-nenhum");
        List<String> l = new ArrayList<>();
        for (ItemFlag f : m.getItemFlags()) l.add(LeitorItem.apelidoDe(LeitorItem.FLAGS, f));
        return String.join(", ", l);
    }

    private String textoAtributos(ItemMeta m) {
        if (!m.hasAttributeModifiers() || m.getAttributeModifiers() == null || m.getAttributeModifiers().isEmpty()) return mod.bruto("texto-nenhum");
        List<String> l = new ArrayList<>();
        for (var e : m.getAttributeModifiers().entries()) {
            AttributeModifier am = e.getValue();
            String sinal = am.getAmount() >= 0 ? "+" : "";
            l.add(LeitorItem.chave(e.getKey()) + " " + sinal + am.getAmount() + " (" + LeitorItem.apelidoDe(LeitorItem.OPERACOES, am.getOperation())
                    + ", " + LeitorItem.apelidoDe(LeitorItem.SLOTS, am.getSlotGroup()) + ")");
        }
        return String.join(", ", l);
    }

    // ------------------------------------------------------------------ sugestões

    List<String> sugerir(Ctx c) {
        int i = c.digitando();
        if (i == 0) return PROPRIEDADES;
        String prop = c.arg(0).toLowerCase(Locale.ROOT);
        String a1 = c.arg(1) == null ? "" : c.arg(1).toLowerCase(Locale.ROOT);
        if (i == 1) {
            return switch (prop) {
                case "inquebravel", "planar", "resistente-fogo", "esconder-descricao" -> List.of("sim", "nao");
                case "brilho" -> List.of("sim", "nao", "padrao");
                case "durabilidade" -> List.of("cheia", "1");
                case "durabilidade-maxima", "encantabilidade" -> List.of("padrao", "100");
                case "empilhar" -> List.of("1", "16", "64", "99", "padrao");
                case "quantidade", "duplicar" -> List.of("1", "16", "64");
                case "raridade" -> List.of("comum", "incomum", "raro", "epico", "padrao");
                case "modelo" -> List.of("padrao", "minecraft:");
                case "flags" -> List.of("adicionar", "remover", "todas", "limpar");
                case "atributo" -> List.of("adicionar", "remover", "limpar");
                case "cor" -> new ArrayList<>(LeitorItem.CORES.keySet());
                case "pocao" -> {
                    List<String> l = new ArrayList<>(List.of("limpar"));
                    l.addAll(LeitorItem.nomesEfeitos());
                    yield l;
                }
                case "cabeca" -> c.jogadores();
                default -> List.of();
            };
        }
        return switch (prop) {
            case "flags" -> i == 2 && (a1.equals("adicionar") || a1.equals("remover")) ? new ArrayList<>(LeitorItem.FLAGS.keySet()) : List.of();
            case "atributo" -> switch (i) {
                case 2 -> a1.equals("adicionar") || a1.equals("remover") ? LeitorItem.nomesAtributos() : List.of();
                case 3 -> a1.equals("adicionar") ? List.of("1", "5", "-0.5") : List.of();
                case 4 -> a1.equals("adicionar") ? new ArrayList<>(LeitorItem.OPERACOES.keySet()) : List.of();
                case 5 -> a1.equals("adicionar") ? new ArrayList<>(LeitorItem.SLOTS.keySet()) : List.of();
                default -> List.of();
            };
            case "pocao" -> switch (i) {
                case 2 -> List.of("30", "60", "180", "480");
                case 3 -> List.of("1", "2", "3");
                default -> List.of();
            };
            default -> List.of();
        };
    }
}
