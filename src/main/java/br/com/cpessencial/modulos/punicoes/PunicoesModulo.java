package br.com.cpessencial.modulos.punicoes;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.ban.BanListType;
import net.kyori.adventure.text.Component;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.ban.IpBanList;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * Kick, ban, tempban, ban de IP e consulta. Usa a lista de banimentos oficial do servidor
 * (banned-players.json / banned-ips.json), então é compatível com o /ban do Minecraft.
 * As telas mostradas ao jogador punido são personalizáveis em modulos/punicoes.yml.
 */
public final class PunicoesModulo extends Modulo {

    /** Argumentos sem a flag -s, e se a punição é silenciosa. */
    private record Args(List<String> lista, boolean silencioso) {
        String get(int i) {
            return i < lista.size() ? lista.get(i) : null;
        }

        String resto(int i) {
            return i >= lista.size() ? "" : String.join(" ", lista.subList(i, lista.size()));
        }
    }

    public PunicoesModulo(CpEssencial plugin) {
        super(plugin, "punicoes", "Punições");
    }

    private static Args args(Ctx c) {
        List<String> l = new ArrayList<>(Arrays.asList(c.args));
        boolean s = l.removeIf(a -> a.equalsIgnoreCase("-s"));
        return new Args(l, s);
    }

    @Override
    protected void registrarComandos() {
        comando("kick", Permissoes.KICK, "<jogador> [motivo] [-s]", c -> {
            Args a = args(c);
            if (a.get(0) == null) throw Falha.uso();
            Player alvo = Bukkit.getPlayer(a.get(0));
            if (alvo == null) throw Falha.msg("jogador-nao-encontrado", "jogador", a.get(0));
            verificarImune(c, alvo);
            String motivo = motivo(a.resto(1));
            alvo.kick(tela("kick", motivo, autor(c), null));
            anunciar(c, "anuncio-kick", a.silencioso(), "jogador", alvo.getName(), "motivo", motivo, "autor", autor(c));
        }, "kick", "expulsar").descricao("Expulsa um jogador").sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("ban", Permissoes.BAN, "<jogador> [motivo] [-s]", c -> {
            Args a = args(c);
            if (a.get(0) == null) throw Falha.uso();
            banir(c, a, offline(a.get(0)), null, a.resto(1));
        }, "ban", "banir").descricao("Bane um jogador permanentemente").sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("tempban", Permissoes.TEMPBAN, "<jogador> <tempo> [motivo] [-s]", c -> {
            Args a = args(c);
            if (a.get(1) == null) throw Falha.uso();
            Duration d = Tempo.ler(a.get(1));
            if (d == null) throw Falha.msg("tempo-invalido", "valor", a.get(1));
            banir(c, a, offline(a.get(0)), d, a.resto(2));
        }, "tempban", "banirtemp").descricao("Bane um jogador por um tempo (ex: 1d, 12h, 30m)").sugestoes(c -> switch (c.digitando()) {
            case 0 -> c.jogadores();
            case 1 -> List.of("30m", "1h", "12h", "1d", "7d", "30d");
            default -> List.of();
        });

        comando("unban", Permissoes.UNBAN, "<jogador>", c -> {
            OfflinePlayer alvo = offline(c.argObrigatorio(0));
            ProfileBanList lista = Bukkit.getBanList(BanListType.PROFILE);
            if (!lista.isBanned(alvo.getPlayerProfile())) throw Falha.msg("unban-nao-banido", "jogador", nome(alvo, c.arg(0)));
            lista.pardon(alvo.getPlayerProfile());
            anunciar(c, "anuncio-unban", false, "jogador", nome(alvo, c.arg(0)), "autor", autor(c));
        }, "unban", "desbanir", "pardon").descricao("Remove o banimento de um jogador");

        comando("banip", Permissoes.BANIP, "<jogador|ip> [motivo] [-s]", c -> {
            Args a = args(c);
            if (a.get(0) == null) throw Falha.uso();
            InetAddress ip = ipDe(a.get(0));
            Player online = Bukkit.getPlayer(a.get(0));
            if (online != null) verificarImune(c, online);
            String motivo = motivo(a.resto(1));
            IpBanList lista = Bukkit.getBanList(BanListType.IP);
            lista.addBan(ip, motivo, (Date) null, autor(c));
            Component tela = tela("banip", motivo, autor(c), null);
            int n = 0;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getAddress() != null && ip.equals(p.getAddress().getAddress())) {
                    p.kick(tela);
                    n++;
                }
            }
            anunciar(c, "anuncio-banip", a.silencioso(), "jogador", online != null ? online.getName() : ocultarIp(ip),
                    "motivo", motivo, "autor", autor(c), "quantidade", n);
        }, "banip", "banirip").descricao("Bane o IP de um jogador").sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("unbanip", Permissoes.UNBANIP, "<ip>", c -> {
            InetAddress ip = ipDe(c.argObrigatorio(0));
            IpBanList lista = Bukkit.getBanList(BanListType.IP);
            if (!lista.isBanned(ip)) throw Falha.msg("unbanip-nao-banido", "ip", c.arg(0));
            lista.pardon(ip);
            anunciar(c, "anuncio-unbanip", false, "ip", c.arg(0), "autor", autor(c));
        }, "unbanip", "desbanirip", "pardon-ip").descricao("Remove o banimento de um IP");

        comando("verban", Permissoes.VERBAN, "<jogador>", c -> {
            OfflinePlayer alvo = offline(c.argObrigatorio(0));
            ProfileBanList lista = Bukkit.getBanList(BanListType.PROFILE);
            BanEntry<?> b = lista.getBanEntry(alvo.getPlayerProfile());
            if (b == null) throw Falha.msg("verban-nao-banido", "jogador", nome(alvo, c.arg(0)));
            c.separador();
            c.msg("verban", "jogador", nome(alvo, c.arg(0)), "motivo", valor(b.getReason()), "autor", valor(b.getSource()),
                    "data", data(b.getCreated()), "expira", b.getExpiration() == null ? bruto("permanente") : data(b.getExpiration()));
            c.separador();
        }, "verban", "checkban").descricao("Mostra as informações de banimento de um jogador");
    }

    // ------------------------------------------------------------------ ações

    private void banir(Ctx c, Args a, OfflinePlayer alvo, Duration duracao, String motivoTexto) {
        String nome = nome(alvo, a.get(0));
        Player online = alvo.getPlayer();
        if (online != null) verificarImune(c, online);
        String motivo = motivo(motivoTexto);
        String autor = autor(c);
        if (duracao == null) alvo.ban(motivo, (Date) null, autor);
        else alvo.ban(motivo, duracao, autor);

        Date expira = duracao == null ? null : new Date(System.currentTimeMillis() + duracao.toMillis());
        if (online != null) online.kick(tela(duracao == null ? "ban" : "tempban", motivo, autor, expira));
        if (duracao == null) {
            anunciar(c, "anuncio-ban", a.silencioso(), "jogador", nome, "motivo", motivo, "autor", autor);
        } else {
            anunciar(c, "anuncio-tempban", a.silencioso(), "jogador", nome, "motivo", motivo, "autor", autor,
                    "duracao", Tempo.formatar(duracao.toSeconds()), "expira", data(expira));
        }
    }

    /** Bloqueia a entrada de banidos mostrando a tela personalizada. */
    @EventHandler(priority = EventPriority.HIGH)
    public void aoTentarEntrar(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        PlayerProfile perfil = e.getPlayerProfile();
        ProfileBanList bans = Bukkit.getBanList(BanListType.PROFILE);
        BanEntry<?> b = bans.getBanEntry(perfil);
        if (b == null) {
            IpBanList ips = Bukkit.getBanList(BanListType.IP);
            BanEntry<?> ipb = ips.getBanEntry(e.getAddress());
            if (ipb != null && !expirado(ipb)) {
                e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, tela("banip", valor(ipb.getReason()), valor(ipb.getSource()), ipb.getExpiration()));
            }
            return;
        }
        if (expirado(b)) return;
        e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                tela(b.getExpiration() == null ? "ban" : "tempban", valor(b.getReason()), valor(b.getSource()), b.getExpiration()));
    }

    // ------------------------------------------------------------------ utilitários

    private static boolean expirado(BanEntry<?> b) {
        return b.getExpiration() != null && b.getExpiration().before(new Date());
    }

    private void verificarImune(Ctx c, Player alvo) {
        if (alvo == c.sender) throw Falha.msg("punicao-voce-mesmo");
        if (c.ehJogador() && alvo.hasPermission(Permissoes.PUNICOES_IMUNE)) throw Falha.msg("punicao-imune", "jogador", alvo.getName());
    }

    private static OfflinePlayer offline(String nome) {
        if (nome == null) throw Falha.uso();
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null) return online;
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(nome);
        if (op == null) throw Falha.msg("jogador-nunca-entrou", "jogador", nome);
        return op;
    }

    private static String nome(OfflinePlayer p, String padrao) {
        return p.getName() != null ? p.getName() : padrao;
    }

    private static InetAddress ipDe(String texto) {
        Player p = Bukkit.getPlayerExact(texto);
        if (p != null && p.getAddress() != null) return p.getAddress().getAddress();
        if (!texto.matches("[0-9a-fA-F:.]+") || !texto.contains(".") && !texto.contains(":")) {
            throw Falha.msg("ip-invalido", "ip", texto);
        }
        try {
            return InetAddress.getByName(texto); // literal: não faz consulta DNS
        } catch (UnknownHostException e) {
            throw Falha.msg("ip-invalido", "ip", texto);
        }
    }

    private static String ocultarIp(InetAddress ip) {
        String s = ip.getHostAddress();
        int i = s.lastIndexOf('.');
        return i > 0 ? s.substring(0, i) + ".*" : s;
    }

    private String motivo(String digitado) {
        return digitado == null || digitado.isBlank() ? conf().getString("motivo-padrao", "Sem motivo") : digitado;
    }

    private String autor(Ctx c) {
        return c.ehJogador() ? c.sender.getName() : conf().getString("nome-do-console", "Console");
    }

    private String valor(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private String data(Date d) {
        if (d == null) return bruto("permanente");
        return new SimpleDateFormat(conf().getString("formato-data", "dd/MM/yyyy HH:mm")).format(d);
    }

    /** Tela mostrada ao jogador expulso/banido (configuracoes.telas.&lt;tipo&gt;). */
    private Component tela(String tipo, String motivo, String autor, Date expira) {
        List<String> linhas = conf().getStringList("telas." + tipo);
        String tpl = linhas.isEmpty() ? "<red>{motivo}" : String.join("\n", linhas);
        long restante = expira == null ? 0 : Math.max(0, (expira.getTime() - System.currentTimeMillis()) / 1000);
        return Texto.componente(tpl, "motivo", motivo, "autor", autor, "expira", data(expira), "duracao", Tempo.formatar(restante));
    }

    /** Anuncia a punição conforme configuracoes.anunciar (todos | staff | ninguem). Quem executou sempre recebe. */
    private void anunciar(Ctx c, String chave, boolean silencioso, Object... kv) {
        String tpl = bruto(chave);
        if (tpl.isEmpty()) return;
        if (silencioso) tpl = conf().getString("prefixo-silencioso", "<gray>[Silencioso]</gray> ") + tpl;
        Component comp = Texto.componente(tpl, kv);
        String modo = silencioso ? "staff" : conf().getString("anunciar", "todos").toLowerCase();
        boolean recebeu = !c.ehJogador();
        if (!modo.equals("ninguem")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (modo.equals("todos") || p.hasPermission(Permissoes.PUNICOES_NOTIFICAR)) {
                    p.sendMessage(comp);
                    if (p == c.sender) recebeu = true;
                }
            }
        }
        Bukkit.getConsoleSender().sendMessage(comp);
        if (!recebeu) c.sender.sendMessage(comp);
    }
}
