package br.com.cpessencial.modulos.nucleo;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Uma "lista de criações" que o configurador sabe criar, duplicar e apagar
 * (warps, cenas do tutorial, seções da /ajuda, aliases, grupos...).
 * Cada entrada é uma chave dentro de {@link #caminho} no arquivo {@link #arquivo}.
 */
final class Colecao {

    final String arquivo;
    final String caminho;
    final String nome;
    final String item;
    String explicacao = "";
    boolean criar = true;
    boolean duplicar = true;
    String comoCriar = "";
    String regex = "[a-z0-9_-]{1,32}";
    String dicaChave = "letras minúsculas, números, - e _ (sem espaços)";
    String exemploChave = "";
    boolean numerica;
    Object modelo = new LinkedHashMap<String, Object>();
    final Map<String, String> pedir = new LinkedHashMap<>();
    final Set<String> ocultos = new LinkedHashSet<>();
    final Set<String> mensagens = new LinkedHashSet<>();
    final Map<String, String> campos = new LinkedHashMap<>();
    String campoTitulo = "";
    String rotuloValor = "Valor";
    boolean reinicioAoRemover;
    Function<ConfigurationSection, String> info;

    Colecao(String arquivo, String caminho, String nome, String item) {
        this.arquivo = arquivo;
        this.caminho = caminho;
        this.nome = nome;
        this.item = item;
    }

    Colecao explicacao(String t) { explicacao = t; return this; }

    Colecao soNoJogo(String como, boolean podeDuplicar) {
        criar = false;
        duplicar = podeDuplicar;
        comoCriar = como;
        return this;
    }

    Colecao chave(String regex, String dica, String exemplo) {
        this.regex = regex;
        this.dicaChave = dica;
        this.exemploChave = exemplo;
        return this;
    }

    Colecao numerica() { numerica = true; return this; }

    Colecao modelo(Object m) { modelo = m; return this; }

    Colecao pedir(String campo, String rotulo) { pedir.put(campo, rotulo); return this; }

    Colecao ocultar(String... c) { ocultos.addAll(List.of(c)); return this; }

    Colecao mensagens(String... c) { mensagens.addAll(List.of(c)); return this; }

    /** Pares campo, explicação (para entradas sem comentário no .yml, como as criadas pelo configurador). */
    Colecao campos(String... pares) {
        for (int i = 0; i + 1 < pares.length; i += 2) campos.put(pares[i], pares[i + 1]);
        return this;
    }

    Colecao titulo(String campo) { campoTitulo = campo; return this; }

    Colecao rotuloValor(String r) { rotuloValor = r; return this; }

    Colecao reiniciarAoRemover() { reinicioAoRemover = true; return this; }

    Colecao info(Function<ConfigurationSection, String> f) { info = f; return this; }

    /** O modelo de uma entrada nova, com {chave} e {Chave} trocados pelo nome escolhido. */
    Object novoModelo(String chave) {
        return trocar(modelo, chave);
    }

    private static Object trocar(Object o, String chave) {
        if (o instanceof String s) {
            String maiuscula = chave.isEmpty() ? chave : Character.toUpperCase(chave.charAt(0)) + chave.substring(1);
            return s.replace("{chave}", chave).replace("{Chave}", maiuscula);
        }
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> r = new LinkedHashMap<>();
            for (var e : m.entrySet()) r.put(String.valueOf(e.getKey()), trocar(e.getValue(), chave));
            return r;
        }
        if (o instanceof List<?> l) {
            List<Object> r = new ArrayList<>();
            for (Object x : l) r.add(trocar(x, chave));
            return r;
        }
        return o;
    }

    /**
     * O que o modelo tem neste caminho dentro de uma entrada ("" = a entrada toda; "icone.slot" = um campo de uma
     * subseção), ou null. Usado para mostrar no configurador TODOS os campos de uma entrada, mesmo os que ainda não
     * estão no arquivo (ex.: um alias criado no jogo só com o comando).
     */
    Object campoDoModelo(String rel) {
        Object o = modelo;
        if (rel != null && !rel.isEmpty()) for (String parte : rel.split("\\.")) {
            if (!(o instanceof Map<?, ?> m)) return null;
            o = m.get(parte);
        }
        return o;
    }

    /** Um campo que falta na entrada aparece em branco: texto vazio, lista vazia (ligado/desligado e números: o do modelo). */
    static Object emBranco(Object doModelo) {
        if (doModelo instanceof String) return "";
        if (doModelo instanceof List<?>) return new ArrayList<>();
        return doModelo;
    }

    /** Dados para a página. */
    Map<String, Object> json() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nome", nome);
        m.put("item", item);
        m.put("explicacao", explicacao);
        m.put("criar", criar);
        m.put("duplicar", duplicar);
        m.put("comoCriar", comoCriar);
        m.put("regex", regex);
        m.put("dicaChave", dicaChave);
        m.put("exemploChave", exemploChave);
        m.put("numerica", numerica);
        m.put("escalar", !(modelo instanceof Map<?, ?>));
        m.put("rotuloValor", rotuloValor);
        List<Object> p = new ArrayList<>();
        for (var e : pedir.entrySet()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("campo", e.getKey());
            x.put("rotulo", e.getValue());
            p.add(x);
        }
        m.put("pedir", p);
        m.put("reinicioAoRemover", reinicioAoRemover);
        return m;
    }

    static Map<String, Object> mapa(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    /** Copia uma seção inteira (com subseções) para outra. */
    static void copiar(ConfigurationSection de, ConfigurationSection para) {
        for (String k : de.getKeys(false)) {
            Object v = de.get(k);
            if (v instanceof ConfigurationSection s) copiar(s, para.createSection(k));
            else para.set(k, v instanceof List<?> l ? new ArrayList<>(l) : v);
        }
    }
}
