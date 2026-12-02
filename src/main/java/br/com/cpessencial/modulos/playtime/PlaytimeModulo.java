package br.com.cpessencial.modulos.playtime;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tempo de jogo dos jogadores. Na primeira vez que o plugin vê um jogador, importa o tempo
 * que o próprio Minecraft já registrou (estatística), então ninguém começa do zero.
 * Dados em dados/playtime.yml.
 */
public final class PlaytimeModulo extends Modulo {

    private static final class Registro {
        String nome;
        long segundos;
    }

    private final Map<UUID, Registro> registros = new HashMap<>();
    /** Início da sessão atual (ms) de quem está online. */
    private final Map<UUID, Long> sessoes = new HashMap<>();
    private ConfigArquivo dados;
    private br.com.cpessencial.core.Agenda.Tarefa autoSalvar;

    public PlaytimeModulo(CpEssencial plugin) {
        super(plugin, "playtime", "Tempo de Jogo");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/playtime.yml");
        ConfigurationSection s = dados.yaml().getConfigurationSection("jogadores");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                try {
                    Registro r = new Registro();
                    r.nome = s.getString(k + ".nome", "?");
                    r.segundos = s.getLong(k + ".segundos");
                    registros.put(UUID.fromString(k), r);
                } catch (IllegalArgumentException ignorado) {
                }
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) iniciarSessao(p); // caso de /reload
        long intervalo = Math.max(1, conf().getLong("salvar-a-cada-minutos", 5)) * 60 * 20;
        autoSalvar = br.com.cpessencial.core.Agenda.repetir(plugin, this::salvar, intervalo, intervalo);
    }

    @Override
    protected void aoDesativar() {
        if (autoSalvar != null) autoSalvar.cancel();
        salvar();
    }

    /** Soma o tempo das sessões abertas aos totais e grava o arquivo. */
    private void salvar() {
        long agora = System.currentTimeMillis();
        for (var e : sessoes.entrySet()) {
            Registro r = registros.get(e.getKey());
            if (r != null) r.segundos += (agora - e.getValue()) / 1000;
            e.setValue(agora - (agora - e.getValue()) % 1000);
        }
        dados.yaml().set("jogadores", null);
        ConfigurationSection s = dados.yaml().createSection("jogadores");
        for (var e : registros.entrySet()) {
            s.set(e.getKey() + ".nome", e.getValue().nome);
            s.set(e.getKey() + ".segundos", e.getValue().segundos);
        }
        dados.salvar();
    }

    private void iniciarSessao(Player p) {
        Registro r = registros.computeIfAbsent(p.getUniqueId(), id -> {
            Registro n = new Registro();
            n.segundos = conf().getBoolean("importar-tempo-do-minecraft", true) ? p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L : 0;
            return n;
        });
        r.nome = p.getName();
        sessoes.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private long total(UUID id) {
        Registro r = registros.get(id);
        long base = r == null ? 0 : r.segundos;
        Long inicio = sessoes.get(id);
        return inicio == null ? base : base + (System.currentTimeMillis() - inicio) / 1000;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoEntrar(PlayerJoinEvent e) {
        iniciarSessao(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        Long inicio = sessoes.remove(id);
        Registro r = registros.get(id);
        if (inicio != null && r != null) r.segundos += (System.currentTimeMillis() - inicio) / 1000;
    }

    @Override
    protected void registrarComandos() {
        comando("playtime", Permissoes.PLAYTIME, "[jogador|top] [página]", c -> {
            String a = c.arg(0);
            if (a != null && (a.equalsIgnoreCase("top") || a.equalsIgnoreCase("ranking"))) {
                c.permissao(Permissoes.PLAYTIME_TOP);
                int pagina = c.arg(1) != null ? Math.max(1, c.inteiro(1)) : 1;
                top(c.sender, pagina);
                return;
            }
            if (a == null) {
                Player p = c.jogador();
                c.msg("playtime-seu", "tempo", Tempo.formatar(total(p.getUniqueId())));
                return;
            }
            c.permissao(Permissoes.PLAYTIME_OUTROS);
            UUID id = null;
            String nome = a;
            Player online = Bukkit.getPlayer(a);
            if (online != null) {
                id = online.getUniqueId();
                nome = online.getName();
            } else {
                for (var e : registros.entrySet()) {
                    if (e.getValue().nome.equalsIgnoreCase(a)) {
                        id = e.getKey();
                        nome = e.getValue().nome;
                        break;
                    }
                }
            }
            if (id == null) throw Falha.msg("jogador-nunca-entrou", "jogador", a);
            c.msg("playtime-outro", "jogador", nome, "tempo", Tempo.formatar(total(id)), "status", br.com.cpessencial.core.Texto.fmt(bruto(online != null ? "status-online" : "status-offline")));
        }, "playtime", "tempodejogo", "pt").descricao("Mostra o tempo de jogo")
                .parte(null, "", "Mostra o seu tempo de jogo")
                .parte(Permissoes.PLAYTIME_OUTROS, "<jogador>", "Mostra o tempo de jogo de outro jogador")
                .parte(Permissoes.PLAYTIME_TOP, "top [página]", "Ranking de quem mais jogou").sugestoes(c -> {
            if (c.digitando() != 0) return List.of();
            List<String> l = new ArrayList<>();
            if (c.tem(Permissoes.PLAYTIME_TOP)) l.add("top");
            if (c.tem(Permissoes.PLAYTIME_OUTROS)) l.addAll(c.jogadores());
            return l;
        });
    }

    private void top(org.bukkit.command.CommandSender s, int pagina) {
        int porPagina = Math.max(1, conf().getInt("top.por-pagina", 10));
        List<UUID> ordem = new ArrayList<>(registros.keySet());
        ordem.sort((a, b) -> Long.compare(total(b), total(a)));
        int paginas = Math.max(1, (ordem.size() + porPagina - 1) / porPagina);
        pagina = Math.min(pagina, paginas);
        separador(s);
        msg(s, "top-cabecalho", "pagina", pagina, "paginas", paginas);
        int inicio = (pagina - 1) * porPagina;
        for (int i = inicio; i < Math.min(ordem.size(), inicio + porPagina); i++) {
            UUID id = ordem.get(i);
            msg(s, "top-linha", "posicao", i + 1, "jogador", registros.get(id).nome, "tempo", Tempo.formatar(total(id)));
        }
        if (ordem.isEmpty()) msg(s, "top-vazio");
        separador(s);
    }
}
