package br.com.cpessencial.modulos.teleporte;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Teleporte administrativo (/tp, /tphere, /tpall, /tppos), TPA entre jogadores e /voltar. */
public final class TeleporteModulo extends Modulo {

    /** Pedido de TPA. aqui = true quando é /tpahere (o alvo vem até quem pediu). */
    private record Pedido(UUID de, UUID para, boolean aqui, br.com.cpessencial.core.Agenda.Tarefa expiracao) {}

    /** alvo -> (quem pediu -> pedido), na ordem de chegada. */
    private final Map<UUID, LinkedHashMap<UUID, Pedido>> pedidos = new LinkedHashMap<>();
    private final Set<UUID> bloqueados = new HashSet<>();
    private ConfigArquivo dados;
    private final Casas casas = new Casas(this, plugin);

    public TeleporteModulo(CpEssencial plugin) {
        super(plugin, "teleporte", "Teleporte");
    }

    private TeleporteService tp() {
        return plugin.teleporte();
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/teleporte.yml");
        casas.carregar();
        for (String s : dados.yaml().getStringList("tpa-bloqueado")) {
            try {
                bloqueados.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignorado) {
            }
        }
    }

    @Override
    protected void aoRecarregar() {
        casas.recarregar();
    }

    @Override
    protected void aoDesativar() {
        salvarBloqueados();
    }

    private void salvarBloqueados() {
        if (dados == null) return;
        dados.yaml().set("tpa-bloqueado", bloqueados.stream().map(UUID::toString).toList());
        dados.salvar();
    }

    @Override
    protected void registrarComandos() {
        // ------------------------------------------------ administrativos
        comando("tp", Permissoes.TP, "<jogador> [alvo]", this::tp, "tp", "teleportar")
                .descricao("Teleporta até um jogador (ou um jogador até outro)")
                .parte(null, "<jogador>", "Teleporta você até um jogador")
                .parte(Permissoes.TP_OUTROS, "<jogador> <alvo>", "Teleporta um jogador até outro")
                .sugestoes(c -> c.digitando() <= 1 ? c.jogadores() : List.of());

        comando("tphere", Permissoes.TPHERE, "<jogador>", c -> {
            Player eu = c.jogador();
            Player alvo = c.online(0);
            tp().teleportar(alvo, eu.getLocation(), false, null);
            c.msg("tphere", "jogador", alvo.getName());
            c.msg(alvo, "tphere-alvo", "jogador", eu.getName());
        }, "tphere", "puxar", "s").descricao("Puxa um jogador até você").sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("tpall", Permissoes.TPALL, "", c -> {
            Player eu = c.jogador();
            int n = 0;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p == eu) continue;
                tp().teleportar(p, eu.getLocation(), false, null);
                c.msg(p, "tphere-alvo", "jogador", eu.getName());
                n++;
            }
            c.msg("tpall", "quantidade", n);
        }, "tpall", "puxartodos").descricao("Puxa todos os jogadores até você");

        comando("tppos", Permissoes.TPPOS, "<x> <y> <z> [mundo]", c -> {
            Player eu = c.jogador();
            if (c.n() < 3) throw Falha.uso();
            Location base = eu.getLocation();
            World mundo = c.arg(3) != null ? c.mundo(3) : base.getWorld();
            double x = coord(c.arg(0), base.getX());
            double y = coord(c.arg(1), base.getY());
            double z = coord(c.arg(2), base.getZ());
            Location destino = new Location(mundo, x, y, z, base.getYaw(), base.getPitch());
            tp().teleportar(eu, destino, false, null);
            c.msg("tppos", "x", fmt(x), "y", fmt(y), "z", fmt(z), "mundo", mundo.getName());
        }, "tppos", "tpcoords").descricao("Teleporta para coordenadas").sugestoes(c -> c.digitando() == 3 ? c.mundos() : List.of("~"));

        // ------------------------------------------------ TPA
        comando("tpa", Permissoes.TPA, "<jogador>", c -> pedir(c, false), "tpa")
                .descricao("Pede para se teleportar até um jogador")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("tpahere", Permissoes.TPAHERE, "<jogador>", c -> pedir(c, true), "tpahere", "tpaqui")
                .descricao("Pede para um jogador se teleportar até você")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("tpaceitar", Permissoes.TPACEITAR, "[jogador]", c -> responder(c, true), "tpaceitar", "tpaccept", "tpac")
                .descricao("Aceita um pedido de teleporte")
                .sugestoes(this::sugerirPedidos);

        comando("tpnegar", Permissoes.TPACEITAR, "[jogador]", c -> responder(c, false), "tpnegar", "tpdeny", "tpn")
                .descricao("Recusa um pedido de teleporte")
                .sugestoes(this::sugerirPedidos);

        comando("tpacancelar", Permissoes.TPA, "", c -> {
            Player eu = c.jogador();
            int n = 0;
            for (var mapa : pedidos.values()) {
                Pedido p = mapa.remove(eu.getUniqueId());
                if (p != null) {
                    p.expiracao().cancel();
                    n++;
                }
            }
            if (n == 0) throw Falha.msg("tpa-nenhum-enviado");
            c.msg("tpa-cancelado", "quantidade", n);
        }, "tpacancelar", "tpacancel").descricao("Cancela seus pedidos de teleporte");

        comando("tptoggle", Permissoes.TPTOGGLE, "", c -> {
            Player eu = c.jogador();
            if (bloqueados.remove(eu.getUniqueId())) {
                c.msg("tptoggle-desbloqueado");
            } else {
                bloqueados.add(eu.getUniqueId());
                c.msg("tptoggle-bloqueado");
            }
            salvarBloqueados();
        }, "tptoggle", "tpabloquear").descricao("Bloqueia/desbloqueia pedidos de TPA");

        // ------------------------------------------------ voltar
        comando("voltar", Permissoes.VOLTAR, "", c -> {
            Player eu = c.jogador();
            TeleporteService.Volta v = tp().volta(eu.getUniqueId());
            if (v == null) throw Falha.msg("voltar-sem-local");
            if (v.morte() && !c.tem(Permissoes.VOLTAR_MORTE)) throw Falha.msg("voltar-morte-sem-permissao");
            c.cooldown("voltar");
            c.marcarCooldown("voltar");
            tp().teleportar(eu, v.local(), true, () -> c.msg("voltar"));
        }, "voltar", "back").descricao("Volta para o local anterior");

        // ------------------------------------------------ casas (homes)
        comando("casa", Permissoes.CASA, "[casa]", casas::ir, "casa", "home")
                .descricao("Vai para uma das suas casas (sem nome: abre o menu)")
                .parte(null, "[casa|cama]", "Vai para uma das suas casas (sem nome: abre o menu)")
                .parte(Permissoes.CASA_OUTROS, "<jogador:casa>", "Vai para a casa de outro jogador")
                .sugestoes(c -> casas.sugerir(c, true));
        comando("casas", Permissoes.CASA, "[jogador]", casas::listar, "casas", "homes")
                .descricao("Abre o menu com as suas casas")
                .parte(null, "", "Abre o menu com as suas casas")
                .parte(Permissoes.CASA_OUTROS, "<jogador>", "Abre o menu de casas de outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.CASA_OUTROS) ? c.jogadores() : List.of());
        comando("sethome", Permissoes.CASA, "[nome]", casas::definir, "sethome", "definircasa", "setcasa")
                .descricao("Cria (ou muda de lugar) uma casa onde você está")
                .sugestoes(c -> c.digitando() == 0 && c.sender instanceof Player p ? casas.nomes(p.getUniqueId()) : List.of());
        comando("delhome", Permissoes.CASA, "<casa>", casas::apagar, "delhome", "delcasa", "apagarcasa")
                .descricao("Apaga uma das suas casas")
                .sugestoes(c -> casas.sugerir(c, false));
    }

    // ------------------------------------------------------------------ tp

    private void tp(Ctx c) {
        if (c.n() == 0) throw Falha.uso();
        if (c.n() == 1) {
            Player eu = c.jogador();
            Player alvo = c.online(0);
            if (alvo == eu) throw Falha.msg("tp-voce-mesmo");
            tp().teleportar(eu, alvo.getLocation(), false, null);
            c.msg("tp", "jogador", alvo.getName());
            return;
        }
        c.permissao(Permissoes.TP_OUTROS);
        Player a = c.online(0);
        Player b = c.online(1);
        tp().teleportar(a, b.getLocation(), false, null);
        c.msg("tp-outros", "jogador", a.getName(), "alvo", b.getName());
    }

    private static double coord(String s, double atual) {
        try {
            if (s.startsWith("~")) return atual + (s.length() > 1 ? Double.parseDouble(s.substring(1).replace(',', '.')) : 0);
            double v = Double.parseDouble(s.replace(',', '.'));
            return s.contains(".") || s.contains(",") ? v : v + 0.5;
        } catch (NumberFormatException e) {
            throw Falha.msg("numero-invalido", "valor", s);
        }
    }

    private static String fmt(double d) {
        return String.format(java.util.Locale.ROOT, "%.1f", d);
    }

    // ------------------------------------------------------------------ TPA

    private void pedir(Ctx c, boolean aqui) {
        Player eu = c.jogador();
        Player alvo = c.online(0);
        if (alvo == eu) throw Falha.msg("tpa-voce-mesmo");
        if (bloqueados.contains(alvo.getUniqueId()) && !c.tem(Permissoes.TP)) {
            throw Falha.msg("tpa-alvo-bloqueado", "jogador", alvo.getName());
        }
        var mapa = pedidos.computeIfAbsent(alvo.getUniqueId(), k -> new LinkedHashMap<>());
        if (mapa.containsKey(eu.getUniqueId())) throw Falha.msg("tpa-ja-enviado", "jogador", alvo.getName());
        c.cooldown("tpa");

        int segundos = Math.max(5, conf().getInt("tpa.expirar-segundos", 60));
        br.com.cpessencial.core.Agenda.Tarefa exp = br.com.cpessencial.core.Agenda.depois(plugin, () -> {
            var m = pedidos.get(alvo.getUniqueId());
            if (m != null && m.remove(eu.getUniqueId()) != null && eu.isOnline()) {
                msg(eu, "tpa-expirou", "jogador", alvo.getName());
            }
        }, segundos * 20L);
        mapa.put(eu.getUniqueId(), new Pedido(eu.getUniqueId(), alvo.getUniqueId(), aqui, exp));
        c.marcarCooldown("tpa");

        c.msg("tpa-enviado", "jogador", alvo.getName(), "segundos", segundos);
        c.msg(alvo, aqui ? "tpahere-recebido" : "tpa-recebido", "jogador", eu.getName(), "segundos", segundos);
    }

    private void responder(Ctx c, boolean aceitar) {
        Player eu = c.jogador();
        var mapa = pedidos.get(eu.getUniqueId());
        if (mapa == null || mapa.isEmpty()) throw Falha.msg("tpa-sem-pedidos");

        Pedido pedido;
        if (c.arg(0) != null) {
            Player de = Bukkit.getPlayer(c.arg(0));
            pedido = de == null ? null : mapa.get(de.getUniqueId());
            if (pedido == null) throw Falha.msg("tpa-sem-pedido-de", "jogador", c.arg(0));
        } else {
            pedido = null;
            for (Pedido p : mapa.values()) pedido = p; // o mais recente
        }
        mapa.remove(pedido.de());
        pedido.expiracao().cancel();

        Player solicitante = Bukkit.getPlayer(pedido.de());
        if (solicitante == null) throw Falha.msg("jogador-nao-encontrado", "jogador", "?");

        if (!aceitar) {
            c.msg("tpa-negado-voce", "jogador", solicitante.getName());
            c.msg(solicitante, "tpa-negado", "jogador", eu.getName());
            return;
        }
        c.msg("tpa-aceito-voce", "jogador", solicitante.getName());
        c.msg(solicitante, "tpa-aceito", "jogador", eu.getName());
        if (pedido.aqui()) {
            tp().teleportar(eu, solicitante::getLocation, true, null);
        } else {
            tp().teleportar(solicitante, eu::getLocation, true, null);
        }
    }

    private List<String> sugerirPedidos(Ctx c) {
        if (!(c.sender instanceof Player eu) || c.digitando() != 0) return List.of();
        var mapa = pedidos.get(eu.getUniqueId());
        if (mapa == null) return List.of();
        List<String> nomes = new ArrayList<>();
        for (UUID id : mapa.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) nomes.add(p.getName());
        }
        return nomes;
    }

    @EventHandler
    public void aoSair(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        var recebidos = pedidos.remove(id);
        if (recebidos != null) recebidos.values().forEach(p -> p.expiracao().cancel());
        for (var mapa : pedidos.values()) {
            Pedido p = mapa.remove(id);
            if (p != null) p.expiracao().cancel();
        }
    }
}
