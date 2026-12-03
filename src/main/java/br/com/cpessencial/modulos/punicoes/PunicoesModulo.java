package br.com.cpessencial.modulos.punicoes;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Kick, ban, tempban, ban de IP e consulta. Usa a lista de banimentos oficial do servidor
 * (banned-players.json / banned-ips.json), então é compatível com o /ban do Minecraft.
 * As telas mostradas ao jogador punido são personalizáveis em modulos/punicoes.yml.
 * <p>
 * Para o /unbanip aceitar o nick de um jogador, o módulo lembra quais jogadores estão ligados a cada IP banido
 * (dados/punicoes.yml): quem foi banido pelo /banip e quem tentou entrar por um IP banido. Só os IPs banidos
 * ficam guardados (o servidor já os guarda no banned-ips.json).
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

    private ConfigArquivo dados;

    public PunicoesModulo(CpEssencial plugin) {
        super(plugin, "punicoes", "Punições");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/punicoes.yml", false);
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
            List<String> nomes = new ArrayList<>();
            if (online != null) nomes.add(online.getName());
            for (Player p : List.copyOf(Bukkit.getOnlinePlayers())) {
                if (p.getAddress() != null && ip.equals(p.getAddress().getAddress())) {
                    nomes.add(p.getName());
                    p.kick(tela);
                    n++;
                }
            }
            lembrarIp(ip.getHostAddress(), nomes);
            anunciar(c, "anuncio-banip", a.silencioso(), "jogador", online != null ? online.getName() : ocultarIp(ip),
                    "motivo", motivo, "autor", autor(c), "quantidade", n);
        }, "banip", "banirip", "ban-ip").descricao("Bane o IP de um jogador").sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("unbanip", Permissoes.UNBANIP, "<ip|jogador>", this::desbanirIp, "unbanip", "desbanirip", "pardon-ip", "unban-ip")
                .descricao("Remove o banimento de um IP (ou dos IPs banidos ligados a um jogador)")
                .parte(null, "<ip>", "Desbane o IP")
                .parte(null, "<jogador>", "Desbane os IPs banidos ligados ao jogador")
                .sugestoes(c -> c.digitando() == 0 ? nomesComIpBanido() : List.of());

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

    /** /unbanip &lt;ip|jogador&gt;: com um nick, procura os IPs banidos ligados a ele e desbane todos. */
    private void desbanirIp(Ctx c) {
        String alvo = c.argObrigatorio(0);
        IpBanList lista = Bukkit.getBanList(BanListType.IP);
        if (pareceIp(alvo)) {
            InetAddress ip = ipDe(alvo);
            if (!lista.isBanned(ip)) throw Falha.msg("unbanip-nao-banido", "ip", alvo);
            lista.pardon(ip);
            esquecerIp(ip.getHostAddress());
            anunciar(c, "anuncio-unbanip", false, "ip", alvo, "autor", autor(c));
            return;
        }
        List<InetAddress> ips = ipsBanidosDe(alvo, lista);
        if (ips.isEmpty()) throw Falha.msg("unbanip-jogador-sem-ip", "jogador", alvo);
        for (InetAddress ip : ips) {
            lista.pardon(ip);
            esquecerIp(ip.getHostAddress());
        }
        anunciar(c, "anuncio-unbanip-jogador", false, "jogador", alvo, "quantidade", ips.size(), "autor", autor(c));
    }

    /** Texto com cara de IP (números com pontos, ou IPv6 com dois-pontos). */
    private static boolean pareceIp(String s) {
        return s.matches("[0-9.]+") && s.contains(".") || s.matches("[0-9a-fA-F:.]+") && s.contains(":");
    }

    /**
     * IPs banidos ligados a este jogador: os que o módulo lembra (banidos pelo /banip ou de onde ele tentou entrar),
     * o IP atual dele (se estiver online) e, com o módulo Vitrine ligado, os IPs em que ele foi o último a entrar.
     */
    private List<InetAddress> ipsBanidosDe(String nome, IpBanList lista) {
        Set<String> achados = new LinkedHashSet<>();
        var sec = dados.yaml().getConfigurationSection("ips");
        if (sec != null) {
            for (String k : sec.getKeys(false)) {
                for (String n : sec.getStringList(k)) if (n.equalsIgnoreCase(nome)) achados.add(ipDaChave(k));
            }
        }
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null && online.getAddress() != null) achados.add(online.getAddress().getAddress().getHostAddress());
        var vitrine = plugin.modulo(br.com.cpessencial.modulos.vitrine.VitrineModulo.class);
        List<InetAddress> resultado = new ArrayList<>();
        for (BanEntry<?> b : lista.getEntries()) {
            if (!(b.getBanTarget() instanceof InetAddress ip)) continue;
            String txt = ip.getHostAddress();
            if (achados.contains(txt)
                    || vitrine != null && vitrine.ativo() && nome.equalsIgnoreCase(vitrine.ultimoNomeDoIp(txt))) {
                resultado.add(ip);
            }
        }
        return resultado;
    }

    /** Jogadores ligados a IPs banidos (para completar com TAB). */
    private List<String> nomesComIpBanido() {
        Set<String> l = new LinkedHashSet<>();
        var sec = dados == null ? null : dados.yaml().getConfigurationSection("ips");
        if (sec != null) for (String k : sec.getKeys(false)) l.addAll(sec.getStringList(k));
        return new ArrayList<>(l);
    }

    /** O YAML usa "." para separar as chaves: no arquivo, o IP fica com "_" no lugar ("10_0_0_1"). */
    private static String chaveDoIp(String ip) {
        return ip.replace('.', '_').replace(':', '-');
    }

    private static String ipDaChave(String k) {
        return k.replace('_', '.').replace('-', ':');
    }

    /** Liga estes jogadores ao IP banido (chamar na thread do servidor). */
    private void lembrarIp(String ip, List<String> nomes) {
        if (dados == null || nomes.isEmpty()) return;
        String k = "ips." + chaveDoIp(ip);
        List<String> l = new ArrayList<>(dados.yaml().getStringList(k));
        boolean mudou = false;
        for (String n : nomes) {
            if (l.stream().noneMatch(n::equalsIgnoreCase)) {
                l.add(n);
                mudou = true;
            }
        }
        if (!mudou) return;
        while (l.size() > 20) l.removeFirst(); // um IP com muitas contas: guarda as 20 últimas
        dados.yaml().set(k, l);
        dados.salvar();
    }

    private void esquecerIp(String ip) {
        if (dados == null || !dados.yaml().contains("ips." + chaveDoIp(ip))) return;
        dados.yaml().set("ips." + chaveDoIp(ip), null);
        dados.salvar();
    }

    private void banir(Ctx c, Args a, OfflinePlayer alvo, Duration duracao, String motivoTexto) {
        String nome = nome(alvo, a.get(0));
        Player online = alvo.getPlayer();
        if (online != null) verificarImune(c, online);
        String motivo = motivo(motivoTexto);
        String autor = autor(c);
        Date expira = duracao == null ? null : new Date(System.currentTimeMillis() + duracao.toMillis());
        if (online != null) {
            // o ban do Paper num jogador online expulsa na hora mostrando só o motivo ("Conexão perdida" + motivo):
            // aqui ele bane sem expulsar e expulsa com a tela completa (para sempre ou até quando, motivo e autor)
            if (duracao == null) online.ban(motivo, (Date) null, autor, false);
            else online.ban(motivo, duracao, autor, false);
            online.kick(tela(duracao == null ? "ban" : "tempban", motivo, autor, expira));
        } else if (duracao == null) {
            alvo.ban(motivo, (Date) null, autor);
        } else {
            alvo.ban(motivo, duracao, autor);
        }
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
                // quem tenta entrar por um IP banido fica ligado a ele (o /unbanip <jogador> acha o IP)
                String ip = e.getAddress().getHostAddress(), nome = e.getName();
                br.com.cpessencial.core.Agenda.tarefa(plugin, () -> lembrarIp(ip, List.of(nome)));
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
