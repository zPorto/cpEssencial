package br.com.cpessencial.core;

import org.bukkit.permissions.Permission;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Descobre, para cada permissão, qual é o menor grupo do grupos.yml que já a recebe
 * (na ordem do arquivo: do menor para o maior). Usado na ajuda do chat e na documentação.
 */
public final class GruposPermissao {

    private final Map<String, Permission> perms = new LinkedHashMap<>();
    private final Map<String, GrupoDef> grupos = new LinkedHashMap<>();
    private final Map<String, String> minimo = new LinkedHashMap<>();
    private final Map<String, Set<String>> conteudo = new LinkedHashMap<>();

    /**
     * @param permissoesPlugin permissões do plugin.yml (com os filhos dos curingas)
     * @param defs             grupos do grupos.yml, na ordem do arquivo
     */
    public GruposPermissao(Collection<Permission> permissoesPlugin, List<GrupoDef> defs) {
        for (Permission p : permissoesPlugin) perms.put(p.getName(), p);
        for (GrupoDef g : defs) {
            grupos.put(g.id(), g);
            perms.put(g.permissao(), g.criarPermissao());
        }
        for (GrupoDef g : defs) {
            Set<String> tudo = expandirGrupo(g.id(), new HashSet<>());
            conteudo.put(g.id(), tudo);
            for (String p : tudo) minimo.putIfAbsent(p, g.id());
        }
    }

    /** Id do menor grupo que tem a permissão, ou null se nenhum grupo a recebe. */
    public String minimo(String permissao) {
        return minimo.get(permissao);
    }

    /** Nome amigável do grupo (ex.: "VIP"). null = nenhum grupo. */
    public String nome(String id) {
        if (id == null) return Idioma.t("geral.texto-nenhum-pacote", "nenhum (dar individualmente)");
        GrupoDef g = grupos.get(id);
        return g == null ? id : g.nome();
    }

    public List<GrupoDef> grupos() {
        return List.copyOf(grupos.values());
    }

    /** Todas as permissões que o grupo acaba recebendo (herança e curingas já resolvidos). */
    public Set<String> conteudo(String id) {
        return Collections.unmodifiableSet(conteudo.getOrDefault(id, Set.of()));
    }

    public Map<String, String> mapa() {
        return Collections.unmodifiableMap(minimo);
    }

    public Map<String, Permission> permissoes() {
        return Collections.unmodifiableMap(perms);
    }

    // ------------------------------------------------------------------ expansão

    private Set<String> expandirGrupo(String id, Set<String> visitados) {
        Set<String> r = new LinkedHashSet<>();
        GrupoDef g = grupos.get(id);
        if (g == null || !visitados.add(id)) return r;
        r.add(g.permissao());
        for (String h : g.herda()) r.addAll(expandirGrupo(h, visitados));
        for (String p : g.permissoes()) {
            if (p.startsWith("-")) r.removeAll(expandir(p.substring(1), new HashSet<>()));
            else r.addAll(expandir(p, new HashSet<>()));
        }
        return r;
    }

    /** A permissão e tudo o que ela inclui (filhos dos curingas do plugin.yml). */
    private Set<String> expandir(String nome, Set<String> visitados) {
        Set<String> r = new LinkedHashSet<>();
        if (!visitados.add(nome)) return r;
        r.add(nome);
        Permission p = perms.get(nome);
        if (p == null) return r;
        for (var e : p.getChildren().entrySet()) {
            if (Boolean.TRUE.equals(e.getValue())) r.addAll(expandir(e.getKey(), visitados));
        }
        return r;
    }
}
