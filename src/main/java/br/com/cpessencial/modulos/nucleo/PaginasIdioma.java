package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Idioma da DOCUMENTACAO.html e do CONFIGURADOR.html (o mesmo de config.yml > idioma), trocado no
 * /cpessencial recarregar:
 * <ul>
 *   <li>o visual de cada página: docs/template_&lt;idioma&gt;.html e docs/configurador_&lt;idioma&gt;.html;</li>
 *   <li>os textos de ajuda: docs/ajuda_&lt;idioma&gt;.yml;</li>
 *   <li>os textos que o plugin monta para as páginas (resumos, explicações das opções, nomes das abas...):
 *       docs/paginas_&lt;idioma&gt;.yml, um dicionário "texto em português -> tradução".</li>
 * </ul>
 * Sem o arquivo do idioma, tudo fica em português (os originais).
 */
final class PaginasIdioma {

    /** Campos dos dados das páginas que são explicações (os outros são valores e nunca são traduzidos). */
    private static final Set<String> CAMPOS = Set.of("descricao", "resumo", "explicacao", "nome", "item", "comoCriar",
            "dicaChave", "rotuloValor", "rotulo", "motivo");

    private static String cacheIdioma;
    private static Map<String, String> cacheDicionario = Map.of();

    private PaginasIdioma() {}

    private static String idioma(CpEssencial plugin) {
        return plugin.idioma().codigo();
    }

    /** "docs/template" + ".html" -> docs/template_en_US.html, se existir no .jar; senão o original. */
    static String recurso(CpEssencial plugin, String base, String extensao) {
        String c = idioma(plugin);
        String traduzido = base + "_" + c + extensao;
        if (!c.equals(br.com.cpessencial.core.Idioma.PADRAO) && plugin.getResource(traduzido) != null) return traduzido;
        return base + extensao;
    }

    /** Textos de ajuda no idioma (o que faltar vem do português). */
    static YamlConfiguration ajuda(CpEssencial plugin) {
        YamlConfiguration pt = carregar(plugin, "docs/ajuda.yml");
        String r = recurso(plugin, "docs/ajuda", ".yml");
        if (r.equals("docs/ajuda.yml")) return pt;
        YamlConfiguration y = carregar(plugin, r);
        y.setDefaults(pt);
        return y;
    }

    private static YamlConfiguration carregar(CpEssencial plugin, String recurso) {
        try (InputStream in = plugin.getResource(recurso)) {
            if (in != null) return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException ignorado) {
            // sem o arquivo: textos em português
        }
        return new YamlConfiguration();
    }

    /** Dicionário "português -> idioma" (docs/paginas_&lt;idioma&gt;.yml, lista de {de, para}). */
    private static Map<String, String> dicionario(CpEssencial plugin) {
        String c = idioma(plugin);
        if (c.equals(cacheIdioma)) return cacheDicionario;
        Map<String, String> m = new HashMap<>();
        String r = recurso(plugin, "docs/paginas", ".yml");
        if (!r.equals("docs/paginas.yml")) {
            for (Map<?, ?> e : carregar(plugin, r).getMapList("textos")) {
                Object de = e.get("de"), para = e.get("para");
                if (de != null && para != null) m.put(String.valueOf(de), String.valueOf(para));
            }
        }
        cacheIdioma = c;
        cacheDicionario = m;
        return m;
    }

    /** Títulos das opções no idioma (nome da chave -> título), de docs/paginas_<idioma>.yml > rotulos. */
    static Map<String, Object> rotulos(CpEssencial plugin) {
        Map<String, Object> m = new LinkedHashMap<>();
        String r = recurso(plugin, "docs/paginas", ".yml");
        if (r.equals("docs/paginas.yml")) return m;
        var s = carregar(plugin, r).getConfigurationSection("rotulos");
        if (s != null) for (String k : s.getKeys(false)) m.put(k, s.getString(k));
        return m;
    }

    /** Um texto fixo (em português) no idioma das páginas. {nome} etc. podem ser trocados depois. */
    static String t(CpEssencial plugin, String portugues) {
        if (portugues == null) return null;
        return dicionario(plugin).getOrDefault(portugues, portugues);
    }

    /** Traduz, nos dados de uma página, só os campos de explicação (descricao, resumo, nome...). */
    @SuppressWarnings("unchecked")
    static Object traduzir(CpEssencial plugin, Object dados) {
        Map<String, String> d = dicionario(plugin);
        if (d.isEmpty()) return dados;
        return percorrer(d, dados, null);
    }

    @SuppressWarnings("unchecked")
    private static Object percorrer(Map<String, String> d, Object v, String campo) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> r = new LinkedHashMap<>();
            for (var e : m.entrySet()) r.put(String.valueOf(e.getKey()), percorrer(d, e.getValue(), String.valueOf(e.getKey())));
            return r;
        }
        if (v instanceof List<?> l) {
            List<Object> r = new java.util.ArrayList<>(l.size());
            for (Object x : l) r.add(percorrer(d, x, campo));
            return r;
        }
        if (v instanceof String s && campo != null && CAMPOS.contains(campo)) return d.getOrDefault(s, s);
        return v;
    }
}
