package br.com.cpessencial.modulos.cadeia;

import br.com.cpessencial.core.Locais;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.UUID;

/** Um jogador preso. duracao = 0 é pena sem fim (até alguém soltar). Tempos em segundos. */
final class Preso {

    final UUID id;
    String nome;
    String cela;
    String motivo;
    String autor;
    /** Quando foi preso (ms). */
    long desde;
    long duracao;
    /** Segundos já cumpridos (usado quando o tempo só conta com o jogador online). */
    long cumprido;
    /** Onde estava antes de ser preso (para voltar ao ser solto). */
    Location anterior;

    Preso(UUID id) {
        this.id = id;
    }

    /** Segundos que faltam (Long.MAX_VALUE se a pena não tem fim). */
    long restante(boolean soOnline) {
        if (duracao <= 0) return Long.MAX_VALUE;
        long passou = soOnline ? cumprido : (System.currentTimeMillis() - desde) / 1000;
        return Math.max(0, duracao - passou);
    }

    void salvar(ConfigurationSection s) {
        s.set("nome", nome);
        s.set("cela", cela);
        s.set("motivo", motivo);
        s.set("autor", autor);
        s.set("desde", desde);
        s.set("duracao", duracao);
        s.set("cumprido", cumprido);
        if (anterior != null && anterior.getWorld() != null) Locais.salvar(s.createSection("anterior"), anterior);
    }

    static Preso ler(UUID id, ConfigurationSection s) {
        Preso p = new Preso(id);
        p.nome = s.getString("nome", "?");
        p.cela = s.getString("cela", "");
        p.motivo = s.getString("motivo", "");
        p.autor = s.getString("autor", "?");
        p.desde = s.getLong("desde", System.currentTimeMillis());
        p.duracao = s.getLong("duracao", 0);
        p.cumprido = s.getLong("cumprido", 0);
        p.anterior = Locais.ler(s.getConfigurationSection("anterior"));
        return p;
    }
}
