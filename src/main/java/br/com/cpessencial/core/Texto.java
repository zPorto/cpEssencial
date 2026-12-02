package br.com.cpessencial.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formatação de textos. Aceita MiniMessage (<green>, <bold>, <click:...>) e também
 * os códigos clássicos com & (&a, &l, &#FF8800), que são convertidos automaticamente.
 * Placeholders usam o formato {nome}.
 *
 * Identidade visual: as cores &lt;primaria&gt;, &lt;secundaria&gt;, &lt;normal&gt;, &lt;suave&gt;, &lt;destaque&gt;,
 * &lt;sucesso&gt;, &lt;erro&gt; e &lt;info&gt; são tags de verdade (config.yml > identidade-visual.cores), e
 * {servidor} e {cor-primaria}... são trocados pelo nome do servidor e pelo código da cor.
 */
public final class Texto {

    /** Papéis de cor da identidade visual e a cor padrão de cada um (as cores originais do plugin). */
    public static final Map<String, String> CORES_PADRAO = mapaPadrao();

    private static MiniMessage MM = MiniMessage.miniMessage();
    /**
     * Textos já convertidos (MiniMessage -> componente). Converter é a parte cara de mostrar uma mensagem e os
     * mesmos textos se repetem muito (menus, ajuda, avisos). Componentes não mudam, então podem ser reaproveitados
     * por qualquer thread. Esvazia ao trocar a identidade visual e quando passa do limite.
     */
    private static final Map<String, Component> CONVERTIDOS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAXIMO_CONVERTIDOS = 4096;
    private static volatile Map<String, Component> ANTIGOS = Map.of();
    private static final Map<String, String> cores = new LinkedHashMap<>(CORES_PADRAO);
    private static String servidor = "cpEssencial";
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Map<Character, String> LEGADO = Map.ofEntries(
            Map.entry('0', "<black>"), Map.entry('1', "<dark_blue>"), Map.entry('2', "<dark_green>"),
            Map.entry('3', "<dark_aqua>"), Map.entry('4', "<dark_red>"), Map.entry('5', "<dark_purple>"),
            Map.entry('6', "<gold>"), Map.entry('7', "<gray>"), Map.entry('8', "<dark_gray>"),
            Map.entry('9', "<blue>"), Map.entry('a', "<green>"), Map.entry('b', "<aqua>"),
            Map.entry('c', "<red>"), Map.entry('d', "<light_purple>"), Map.entry('e', "<yellow>"),
            Map.entry('f', "<white>"), Map.entry('k', "<obfuscated>"), Map.entry('l', "<bold>"),
            Map.entry('m', "<strikethrough>"), Map.entry('n', "<underlined>"), Map.entry('o', "<italic>"),
            Map.entry('r', "<reset>"));

    private static String prefixo = "";

    static {
        definirIdentidade(null, null); // cores padrão até o config.yml ser lido
    }

    private Texto() {}

    /** Valor de placeholder que já vem formatado (cores serão aplicadas, não escapadas). */
    public record Formatado(String texto) {}

    public static Formatado fmt(String texto) {
        return new Formatado(texto == null ? "" : texto);
    }

    public static void definirPrefixo(String p) {
        prefixo = p == null ? "" : p;
    }

    private static Map<String, String> mapaPadrao() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("primaria", "#34C77B");
        m.put("secundaria", "#3FC8D0");
        m.put("normal", "#B9D3CA");
        m.put("suave", "#4F7C79");
        m.put("destaque", "#FFFFFF");
        m.put("sucesso", "#62E39B");
        m.put("erro", "#FF6B6B");
        m.put("info", "#8BE0D0");
        return java.util.Collections.unmodifiableMap(m);
    }

    /**
     * Aplica a identidade visual: nome do servidor e cores (papel -> "#RRGGBB" ou nome de cor).
     * Cores inválidas voltam ao padrão.
     */
    public static void definirIdentidade(String nomeServidor, Map<String, String> novas) {
        servidor = nomeServidor == null || nomeServidor.isBlank() ? "cpEssencial" : nomeServidor;
        cores.clear();
        TagResolver.Builder b = TagResolver.builder().resolver(StandardTags.defaults());
        for (var e : CORES_PADRAO.entrySet()) {
            String v = novas == null ? null : novas.get(e.getKey());
            TextColor c = cor(v);
            if (c == null) c = cor(e.getValue());
            cores.put(e.getKey(), c.asHexString().toUpperCase(Locale.ROOT));
            b.resolver(Placeholder.styling(e.getKey(), c));
        }
        MM = MiniMessage.builder().tags(b.build()).build();
        CONVERTIDOS.clear();
        ANTIGOS = Map.of(); // cores novas: nada convertido antes vale mais
    }

    /** "#FFAA00", "FFAA00" ou nome de cor ("gold"); null se inválido. */
    public static TextColor cor(String v) {
        if (v == null || v.isBlank()) return null;
        String s = v.trim();
        if (s.matches("#?[0-9a-fA-F]{6}")) return TextColor.fromHexString(s.startsWith("#") ? s : "#" + s);
        return NamedTextColor.NAMES.value(s.toLowerCase(Locale.ROOT));
    }

    /** Cores atuais da identidade visual (papel -> #RRGGBB). */
    public static Map<String, String> cores() {
        return java.util.Collections.unmodifiableMap(cores);
    }

    public static String servidor() {
        return servidor;
    }

    /** Só para o aquecimento (thread à parte, ver {@link Aquecimento}): converte sem usar o cache nem as cores atuais. */
    static void aquecer(String template) {
        String s = legado(template);
        MM.escapeTags(s);
        MM.deserialize(s);
    }

    /** Converte &a, &l, &#RRGGBB para tags MiniMessage. */
    public static String legado(String s) {
        if (s == null || s.indexOf('&') < 0) return s == null ? "" : s;
        Matcher m = HEX.matcher(s);
        s = m.replaceAll("<#$1>");
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                String tag = LEGADO.get(Character.toLowerCase(s.charAt(i + 1)));
                if (tag != null) {
                    sb.append(tag);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Aplica placeholders e retorna o texto MiniMessage pronto.
     * kv = pares chave/valor. Valores comuns são escapados (seguro para nomes e motivos digitados);
     * valores {@link Formatado} mantêm as cores.
     */
    public static String aplicar(String template, Object... kv) {
        String s = legado(template);
        s = s.replace("{prefixo}", legado(prefixo));
        if (s.indexOf('{') >= 0) {
            s = s.replace("{servidor}", servidor);
            for (var e : cores.entrySet()) s = s.replace("{cor-" + e.getKey() + "}", e.getValue());
        }
        for (int i = 0; i + 1 < kv.length; i += 2) {
            String chave = "{" + kv[i] + "}";
            if (!s.contains(chave)) continue;
            Object v = kv[i + 1];
            // ' vira ’ para não fechar argumentos entre aspas, como <hover:show_text:'{descricao}'>
            String valor = v instanceof Formatado f ? legado(f.texto()) : MM.escapeTags(String.valueOf(v)).replace('\'', '’');
            s = s.replace(chave, valor);
        }
        return s;
    }

    public static Component componente(String template, Object... kv) {
        String s = aplicar(template, kv);
        Component c = CONVERTIDOS.get(s);
        if (c == null) {
            // o que ainda está em uso volta para o cache atual quando o antigo for descartado
            c = ANTIGOS.get(s);
            if (c != null) CONVERTIDOS.put(s, c);
        }
        if (c != null) return c;
        c = MM.deserialize(s);
        if (s.length() <= 4096) {
            if (CONVERTIDOS.size() >= MAXIMO_CONVERTIDOS) {
                // duas gerações: as conversões usadas com frequência sobrevivem (esvaziar tudo fazia o menu e as
                // listas de comandos serem convertidos de novo depois de muito chat)
                ANTIGOS = new java.util.concurrent.ConcurrentHashMap<>(CONVERTIDOS);
                CONVERTIDOS.clear();
            }
            CONVERTIDOS.put(s, c);
        }
        return c;
    }

    /** Para nomes e lores de itens: remove o itálico padrão do Minecraft. */
    public static Component item(String template, Object... kv) {
        return componente(template, kv).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static final Pattern ARGUMENTO = Pattern.compile("<([^<>]*)>|\\[([^\\[\\]]*)]");

    /**
     * Colore a sintaxe de um comando para ficar fácil de ler:
     * &lt;obrigatório&gt; em amarelo, [opcional] em azul-claro e as opções separadas por " | ".
     * Ex.: "&lt;sol|chuva&gt; [mundo]" -> &lt;sol | chuva&gt; [mundo], com cores.
     */
    /** Sintaxes já coloridas: são poucas e fixas (as dos comandos), e as listas de ajuda pedem as mesmas toda vez. */
    private static final Map<String, Formatado> USOS = new java.util.concurrent.ConcurrentHashMap<>();

    public static Formatado uso(String uso) {
        if (uso == null || uso.isBlank()) return fmt("");
        Formatado pronto = USOS.get(uso);
        if (pronto != null) return pronto;
        Formatado novo = colorirUso(uso);
        if (USOS.size() >= 1024) USOS.clear();
        USOS.put(uso, novo);
        return novo;
    }

    private static Formatado colorirUso(String uso) {
        StringBuilder sb = new StringBuilder();
        Matcher m = ARGUMENTO.matcher(uso);
        int fim = 0;
        while (m.find()) {
            sb.append("<destaque>").append(MM.escapeTags(uso.substring(fim, m.start()))).append("</destaque>");
            boolean obrigatorio = m.group(1) != null;
            String cor = obrigatorio ? "secundaria" : "info";
            sb.append("<suave>").append(obrigatorio ? "\\<" : "[").append("</suave>");
            String[] opcoes = (obrigatorio ? m.group(1) : m.group(2)).split("\\|");
            for (int i = 0; i < opcoes.length; i++) {
                if (i > 0) sb.append("<suave> | </suave>");
                sb.append('<').append(cor).append('>').append(MM.escapeTags(opcoes[i].trim())).append("</").append(cor).append('>');
            }
            sb.append("<suave>").append(obrigatorio ? ">" : "]").append("</suave>");
            fim = m.end();
        }
        sb.append("<destaque>").append(MM.escapeTags(uso.substring(fim))).append("</destaque>");
        return new Formatado(sb.toString());
    }

    /** Remove formatação, útil para comparar nomes. */
    public static String limpo(String template) {
        return MM.stripTags(legado(template));
    }
}
