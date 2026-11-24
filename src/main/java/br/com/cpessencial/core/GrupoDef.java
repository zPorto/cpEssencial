package br.com.cpessencial.core;

import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Um pacote de permissões do pacotes.yml. Vira a permissão cpessencial.pacote.&lt;id&gt;.
 * (Antes se chamava "grupo": cpessencial.grupo.&lt;id&gt; continua funcionando como nome antigo.)
 *
 * @param permissoes permissões do cpEssencial; as que começam com "-" são retiradas (valor false)
 * @param noServidor nome do grupo equivalente no plugin de permissões do servidor (só para comandos prontos)
 */
public record GrupoDef(String id, String nome, String descricao, PermissionDefault padrao,
                       List<String> herda, List<String> permissoes, String noServidor) {

    public static final String PREFIXO = "cpessencial.pacote.";
    /** Nome antigo (versões anteriores): quem já deu cpessencial.grupo.vip no LuckPerms não perde nada. */
    public static final String PREFIXO_ANTIGO = "cpessencial.grupo.";

    public String permissao() {
        return PREFIXO + id;
    }

    public String permissaoAntiga() {
        return PREFIXO_ANTIGO + id;
    }

    /** Filhos da permissão-pacote: primeiro os pacotes herdados, depois as permissões (as "-" por último vencem). */
    public Map<String, Boolean> filhos() {
        Map<String, Boolean> f = new LinkedHashMap<>();
        for (String h : herda) f.put(PREFIXO + h, true);
        for (String p : permissoes) {
            if (p.startsWith("-")) f.put(p.substring(1), false);
            else f.put(p, true);
        }
        return f;
    }

    public Permission criarPermissao() {
        return new Permission(permissao(), descricao, padrao, filhos());
    }

    /** O nome antigo só aponta para o novo (e não é dado a ninguém sozinho). */
    public Permission criarPermissaoAntiga() {
        return new Permission(permissaoAntiga(), "Nome antigo de " + permissao() + " (continua funcionando)",
                PermissionDefault.FALSE, Map.of(permissao(), true));
    }
}
