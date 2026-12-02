package br.com.cpessencial.modulos.cluster;

import br.com.cpessencial.core.ConfigArquivo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Escolhas de cada jogador no /cluster (dados/cluster.yml > jogadores.&lt;uuid&gt;). */
final class Preferencias {

    private final ConfigArquivo dados;

    Preferencias(ConfigArquivo dados) {
        this.dados = dados;
    }

    private String base(UUID id) {
        return "jogadores." + id + ".";
    }

    boolean ligado(UUID id) {
        return dados.yaml().getBoolean(base(id) + "ligado", true);
    }

    void ligar(UUID id, boolean ligado) {
        dados.yaml().set(base(id) + "ligado", ligado ? null : false);
        salvar(id);
    }

    /** Ativação escolhida pelo jogador (null = a padrão do servidor). */
    String ativacao(UUID id) {
        return Ativacao.normalizar(dados.yaml().getString(base(id) + "ativacao"), null);
    }

    void ativacao(UUID id, String modo) {
        dados.yaml().set(base(id) + "ativacao", modo);
        salvar(id);
    }

    boolean grupoDesligado(UUID id, String grupo) {
        return dados.yaml().getStringList(base(id) + "grupos-desligados").contains(grupo);
    }

    void grupo(UUID id, String grupo, boolean ligado) {
        List<String> l = new ArrayList<>(dados.yaml().getStringList(base(id) + "grupos-desligados"));
        l.remove(grupo);
        if (!ligado) l.add(grupo);
        dados.yaml().set(base(id) + "grupos-desligados", l.isEmpty() ? null : l);
        salvar(id);
    }

    /** Grava; quem voltou tudo ao padrão sai do arquivo. */
    private void salvar(UUID id) {
        var s = dados.yaml().getConfigurationSection("jogadores." + id);
        if (s != null && s.getKeys(false).isEmpty()) dados.yaml().set("jogadores." + id, null);
        dados.salvar();
    }
}
