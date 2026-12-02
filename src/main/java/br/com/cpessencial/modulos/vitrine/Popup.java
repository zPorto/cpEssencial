package br.com.cpessencial.modulos.vitrine;

import br.com.cpessencial.core.LuckPermsPonte;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * O popup da lista de servidores: as linhas que aparecem ao passar o mouse na contagem de jogadores
 * (vitrine.yml &gt; popup). Cabeçalho, o corpo (um texto com variáveis, o padrão) ou, se ligada, a lista de quem
 * está online (com apelido, tag do LuckPerms, ordem por grupo, limite e sem quem está invisível), e o rodapé.
 * <p>
 * A lista de jogadores é lida no tick do servidor ({@link #atualizarFoto}) e o ping só usa essa "foto": o ping
 * da lista de servidores pode chegar fora do tick, onde não é seguro ler jogadores e permissões.
 */
final class Popup {

    private static final LegacyComponentSerializer LEGADO = LegacyComponentSerializer.legacySection();
    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** Um jogador visível na lista, já com o que o popup mostra dele. */
    record Jogador(String nome, String mostrado, String tag, String sufixo, int ordem, boolean equipe) {}

    /** A foto de quem está online (trocada inteira a cada atualização). */
    private volatile List<Jogador> foto = List.of();

    /**
     * O que é caro de ler de cada jogador (permissões, tag do LuckPerms, nome em MiniMessage), guardado entre as
     * atualizações: a foto é refeita a cada 2 segundos, mas isso só é lido de novo a cada 10 s (ou quando o nome muda).
     */
    private record Lido(int ordem, boolean equipe, String tag, String sufixo, Component nome, String mostrado, long ate) {}

    private static final long VALIDADE_MS = 10_000;
    private final java.util.Map<java.util.UUID, Lido> lidos = new java.util.HashMap<>();
    private List<String> ordemLida = List.of();

    private boolean listaLida;

    /** Lê quem está online (no tick do servidor). */
    void atualizarFoto(ConfigurationSection conf) {
        // sem a lista de jogadores no popup (o padrão), só a contagem {equipe} é usada: não lê tags nem nomes
        boolean lista = conf.getBoolean("popup.jogadores.mostrar", false);
        boolean apelido = lista && conf.getBoolean("popup.jogadores.usar-apelido", true);
        boolean semInvisiveis = conf.getBoolean("popup.jogadores.esconder-invisiveis", true);
        List<String> ordem = lista ? conf.getStringList("popup.jogadores.ordem") : List.of();
        if (!ordem.equals(ordemLida) || lista != listaLida) { // mudou (recarregar): lê tudo de novo
            lidos.clear();
            ordemLida = ordem;
            listaLida = lista;
        }
        long agora = System.currentTimeMillis();
        List<Jogador> l = new ArrayList<>();
        java.util.Set<java.util.UUID> online = new java.util.HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.add(p.getUniqueId());
            if (semInvisiveis && invisivel(p)) continue;
            Lido d = lidos.get(p.getUniqueId());
            Component nome = apelido ? p.displayName() : null;
            if (d == null || d.ate() <= agora) {
                int o = ordem.size();
                for (int i = 0; i < ordem.size(); i++) {
                    if (p.hasPermission(ordem.get(i))) {
                        o = i;
                        break;
                    }
                }
                String[] lp = lista ? LuckPermsPonte.prefixoESufixo(p.getUniqueId()) : null;
                d = new Lido(o, p.hasPermission(Permissoes.VITRINE_EQUIPE), lp == null ? "" : Texto.legado(lp[0]),
                        lp == null ? "" : Texto.legado(lp[1]), nome, lista ? mostrado(p, nome) : "", agora + VALIDADE_MS);
                lidos.put(p.getUniqueId(), d);
            } else if (lista && !java.util.Objects.equals(nome, d.nome())) { // apelido novo: só o nome é refeito
                d = new Lido(d.ordem(), d.equipe(), d.tag(), d.sufixo(), nome, mostrado(p, nome), d.ate());
                lidos.put(p.getUniqueId(), d);
            }
            l.add(new Jogador(p.getName(), d.mostrado(), d.tag(), d.sufixo(), d.ordem(), d.equipe()));
        }
        lidos.keySet().retainAll(online); // quem saiu não fica guardado
        l.sort(Comparator.comparingInt(Jogador::ordem).thenComparing(j -> j.nome().toLowerCase(Locale.ROOT)));
        foto = List.copyOf(l);
    }

    private static String mostrado(Player p, Component nome) {
        return nome != null ? MM.serialize(nome) : MM.escapeTags(p.getName());
    }

    static boolean invisivel(Player p) {
        return br.com.cpessencial.core.Invisivel.esta(p);
    }

    /** Quantos da equipe estão online e visíveis ({equipe}). */
    int equipe() {
        int n = 0;
        for (Jogador j : foto) if (j.equipe()) n++;
        return n;
    }

    int visiveis() {
        return foto.size();
    }

    /**
     * As linhas do popup, já em texto do Minecraft (§). Só as 16 cores básicas valem aqui: cores #hex e degradês
     * viram a cor básica mais próxima.
     *
     * @param linhasProprias linhas de um MOTD ou da manutenção (substituem o popup inteiro), ou null
     * @param kv             variáveis ({servidor}, {online}...)
     */
    List<String> montar(ConfigurationSection conf, List<String> linhasProprias, Object... kv) {
        List<Component> linhas = new ArrayList<>();
        if (linhasProprias != null && !linhasProprias.isEmpty()) {
            for (String s : linhasProprias) linhas.add(Texto.componente(s, kv));
        } else {
            // cabeçalho, o corpo (texto, o padrão) ou a lista de quem está online, e o rodapé
            for (String s : conf.getStringList("popup.cabecalho")) linhas.add(Texto.componente(s, kv));
            if (conf.getBoolean("popup.jogadores.mostrar", false)) {
                List<Jogador> js = foto;
                if (js.isEmpty()) {
                    for (String s : conf.getStringList("popup.jogadores.ninguem-online")) linhas.add(Texto.componente(s, kv));
                } else {
                    String formato = conf.getString("popup.jogadores.formato", "{tag}{jogador}");
                    int max = Math.max(0, conf.getInt("popup.jogadores.maximo", 10));
                    int n = 0;
                    for (Jogador j : js) {
                        if (n++ >= max) break;
                        linhas.add(Texto.componente(formato, "jogador", Texto.fmt(j.mostrado()), "nome", j.nome(),
                                "tag", Texto.fmt(j.tag()), "sufixo", Texto.fmt(j.sufixo())));
                    }
                    int resto = js.size() - Math.min(js.size(), max);
                    String mais = conf.getString("popup.jogadores.e-mais", "");
                    if (resto > 0 && !mais.isBlank()) linhas.add(Texto.componente(mais, "resto", resto));
                }
            } else {
                for (String s : conf.getStringList("popup.corpo")) linhas.add(Texto.componente(s, kv));
            }
            for (String s : conf.getStringList("popup.rodape")) linhas.add(Texto.componente(s, kv));
        }
        if (conf.getBoolean("popup.centralizar", true)) {
            int largura = 0;
            for (Component c : linhas) largura = Math.max(largura, Largura.de(c));
            List<Component> c2 = new ArrayList<>();
            for (Component c : linhas) c2.add(Largura.centralizar(c, largura));
            linhas = c2;
        }
        List<String> out = new ArrayList<>();
        for (Component c : linhas) out.add(LEGADO.serialize(c));
        return out;
    }
}
