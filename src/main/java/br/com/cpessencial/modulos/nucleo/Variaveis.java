package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Variáveis (placeholders) das mensagens: {jogador}, {quantidade}... Descobre quais cada texto usa e
 * explica cada uma (docs/ajuda.yml: "variaveis.&lt;nome&gt;" e, por módulo, "modulos.&lt;id&gt;.variaveis.&lt;nome&gt;").
 * Usado pela documentação (página "Variáveis") e pelo configurador (variáveis de cada mensagem).
 */
final class Variaveis {

    private static final Pattern VARIAVEL = Pattern.compile("\\{([a-z][a-z0-9_-]*)}");

    private final YamlConfiguration ajuda;

    Variaveis(CpEssencial plugin) {
        this.ajuda = PaginasIdioma.ajuda(plugin); // explicações no idioma escolhido
    }

    /** Nomes das variáveis usadas no texto, na ordem em que aparecem (sem repetir). */
    static List<String> de(String texto) {
        Set<String> r = new LinkedHashSet<>();
        if (texto != null) {
            Matcher m = VARIAVEL.matcher(texto);
            while (m.find()) r.add(m.group(1));
        }
        return new ArrayList<>(r);
    }

    /** Explicação da variável no módulo (a do módulo, se houver, senão a geral). */
    String descricao(String modulo, String nome) {
        String d = ajuda.getString("variaveis-por-modulo." + modulo + "." + nome);
        if (d == null) d = ajuda.getString("modulos." + modulo + ".variaveis." + nome);
        if (d == null) d = ajuda.getString("variaveis." + nome);
        return d == null ? "" : d;
    }

    /** [{nome, descricao}] das variáveis do texto. */
    List<Object> lista(String modulo, String texto) {
        List<Object> l = new ArrayList<>();
        for (String n : de(texto)) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("nome", n);
            o.put("descricao", descricao(modulo, n));
            l.add(o);
        }
        return l;
    }

    /** Junta as variáveis de vários textos: nome -> onde aparecem. */
    static void juntar(Map<String, Set<String>> onde, String texto, String lugar) {
        for (String n : de(texto)) onde.computeIfAbsent(n, k -> new LinkedHashSet<>()).add(lugar);
    }

    /** Todos os textos (string ou lista) de uma seção, com o caminho de cada um. */
    static void textos(ConfigurationSection s, String prefixo, Map<String, String> saida) {
        Set<String> chaves = new LinkedHashSet<>(s.getKeys(false));
        if (s.getDefaultSection() != null) chaves.addAll(s.getDefaultSection().getKeys(false));
        for (String k : chaves) {
            Object v = s.get(k);
            if (v instanceof ConfigurationSection f) textos(f, prefixo + k + ".", saida);
            else if (v instanceof List<?> l) saida.put(prefixo + k, String.join("\n", l.stream().map(String::valueOf).toList()));
            else if (v instanceof String str) saida.put(prefixo + k, str);
        }
    }
}
