package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Comando;
import br.com.cpessencial.core.Compat;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Locais;
import br.com.cpessencial.core.Modulo;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Autenticação (registro e login com senha), feita para servidores em offline-mode, onde qualquer
 * pessoa pode entrar com qualquer nome. Dois modos (configuracoes.modo):
 * <ul>
 *   <li>antes-de-entrar: a tela de senha aparece enquanto o jogo conecta, antes de carregar o mundo ({@link PreEntrada});</li>
 *   <li>no-jogo: o jogador entra, fica travado no local de espera e usa /registrar ou /login (só comandos) ({@link Autenticador}).</li>
 * </ul>
 * Também: sessão por IP, recuperação de senha por e-mail ({@link Email}), troca de senha e o /contas para admins.
 */
public final class AutenticacaoModulo extends Modulo {

    // ---- permissões
    /** /trocarsenha, /email e /logout (todos têm por padrão). */
    public static final String PERM_CONTA = "cpessencial.autenticacao.conta";
    /** /contas: gerenciar senhas e acessos. */
    public static final String PERM_ADMIN = "cpessencial.autenticacao.admin";

    private Contas contas;
    private Autenticador aut;
    /** Telas de senha (Paper 1.21.8+); null nas versões sem diálogos. */
    private Dialogos dialogos;

    private Comando cLogin;
    private Comando cRegistrar;
    private Comando cRecuperar;
    private Comando cTrocar;
    private Comando cContas;
    private Comando cEmail;
    private volatile Set<String> liberados = Set.of();

    public AutenticacaoModulo(CpEssencial plugin) {
        super(plugin, "autenticacao", "Autenticação");
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void aoAtivar() {
        garantirComandos();
        contas = new Contas(plugin);
        aut = new Autenticador(this, plugin, contas);
        dialogos = criarDialogos();
        aut.ligarDialogos(dialogos);
        Bukkit.getPluginManager().registerEvents(aut, plugin);
        br.com.cpessencial.core.BloqueioChat.registrar(aut.filtroChat, br.com.cpessencial.core.BloqueioChat.ORDEM_AUTENTICACAO);
        if (dialogos != null) dialogos.ligar(plugin);
        else if (!"no-jogo".equalsIgnoreCase(conf().getString("modo", "antes-de-entrar").trim())) {
            plugin.getLogger().warning("[autenticacao] O Minecraft " + Compat.versao() + " não tem as telas de senha (precisa do Paper 1.21.8 ou mais novo): "
                    + "o modo \"antes-de-entrar\" vira \"no-jogo\" e os jogadores usam /registrar e /login no chat.");
        }
        atualizarListas();
        aut.liberarOnline(); // ex.: ligado com gente online: ninguém fica travado
        if (Bukkit.getOnlineMode() && conf().getBoolean("desligar-em-modo-online", true)) {
            plugin.getLogger().warning("[autenticacao] O servidor está em online-mode (contas originais): o módulo não vai pedir senha. "
                    + "Ele serve para servidores em offline-mode.");
        }
    }

    /** As telas ficam numa classe compilada à parte (src/moderno/java), carregada só quando o servidor tem diálogos. */
    private Dialogos criarDialogos() {
        if (!Compat.DIALOGOS) return null;
        try {
            return (Dialogos) Class.forName(getClass().getPackageName() + ".TelasDeDialogo")
                    .getDeclaredConstructor(AutenticacaoModulo.class, Autenticador.class, Contas.class)
                    .newInstance(this, aut, contas);
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("[autenticacao] Não consegui carregar as telas de senha neste servidor (" + e
                    + "): os jogadores usam /registrar e /login no chat.");
            return null;
        }
    }

    @Override
    protected void aoDesativar() {
        if (dialogos != null) {
            dialogos.desligar();
            dialogos = null;
        }
        if (aut != null) {
            br.com.cpessencial.core.BloqueioChat.remover(aut.filtroChat);
            aut.parar();
            HandlerList.unregisterAll(aut);
        }
        try {
            FiltroLog.desativar();
        } catch (Throwable ignorado) {
            // Log4j indisponível: o filtro nunca foi instalado
        }
    }

    @Override
    protected void aoRecarregar() {
        if (contas == null || !ativo()) return;
        contas.carregar();
        atualizarListas();
    }

    /** Comandos liberados antes do login e comandos escondidos do console (têm senha). */
    private void atualizarListas() {
        Set<String> l = new HashSet<>();
        for (Comando c : List.of(cLogin, cRegistrar, cRecuperar)) l.addAll(apelidos(c));
        liberados = Set.copyOf(l);
        if (!conf().getBoolean("esconder-senhas-do-console", true)) {
            try {
                FiltroLog.desativar();
            } catch (Throwable ignorado) {
                // sem Log4j
            }
            return;
        }
        Set<String> secretos = new HashSet<>(l);
        for (Comando c : List.of(cTrocar, cContas, cEmail)) secretos.addAll(apelidos(c));
        try {
            FiltroLog.instalar(secretos);
        } catch (Throwable t) {
            plugin.getLogger().warning("[autenticacao] Não consegui esconder as senhas do console (" + t.getClass().getSimpleName()
                    + "): os comandos /login e /registrar podem aparecer no log. A tela de senha nunca aparece.");
        }
    }

    // ------------------------------------------------------------------ para o resto do plugin

    /** O módulo está pedindo senha (ligado e, se for o caso, o servidor não está em online-mode). */
    boolean pedirSenha() {
        return ativo() && !(Bukkit.getOnlineMode() && conf().getBoolean("desligar-em-modo-online", true));
    }

    /** Tela antes de entrar no mundo: só com diálogos (Paper 1.21.8+); sem eles, vale o modo no-jogo. */
    boolean modoAntesDeEntrar() {
        return dialogos != null && !"no-jogo".equalsIgnoreCase(conf().getString("modo", "antes-de-entrar").trim());
    }

    Set<String> comandosLiberados() {
        return liberados;
    }

    /**
     * Para outros módulos: o jogador já entrou na conta (ou o módulo não está pedindo senha).
     * Ex.: não mostrar mensagens, tutorial ou teleportes para quem ainda está na tela de login.
     */
    public boolean logado(Player p) {
        return !pedirSenha() || aut == null || aut.logado(p.getUniqueId());
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        cLogin = comando("login", null, "<senha>", c -> {
            Player p = c.jogador();
            Autenticador.Espera e = esperaOuFalha(p);
            String senha = c.argObrigatorio(0);
            if (!contas.existe(p.getName())) throw Falha.msg("nao-registrado");
            if (e.ocupado) return;
            e.ocupado = true;
            String ip = Autenticador.ip(p);
            aut.emSegundoPlano(p, () -> aut.entrar(p.getName(), ip, senha), r -> aut.depoisDaTentativa(p, e, r, "logado", true));
        }, "login", "logar", "l").descricao("Entra na sua conta com a sua senha");

        cRegistrar = comando("registrar", null, "<senha> <senha>", c -> {
            Player p = c.jogador();
            Autenticador.Espera e = esperaOuFalha(p);
            String senha = c.argObrigatorio(0);
            String confirmar = c.argObrigatorio(1);
            if (contas.existe(p.getName())) throw Falha.msg("ja-registrado");
            if (e.ocupado) return;
            e.ocupado = true;
            String ip = Autenticador.ip(p);
            aut.emSegundoPlano(p, () -> aut.registrar(p.getName(), p.getUniqueId(), ip, senha, confirmar, null),
                    r -> aut.depoisDaTentativa(p, e, r, "registrado", false));
        }, "registrar", "register", "reg").descricao("Cria a sua conta no servidor (digite a senha duas vezes)");

        cRecuperar = comando("recuperarsenha", null, "[codigo] [nova-senha]", c -> {
            Player p = c.jogador();
            if (!pedirSenha()) throw Falha.msg("nao-necessario");
            Autenticador.Espera e = aut.espera(p);
            if (e == null) throw Falha.msg("recuperar-logado");
            if (c.n() == 0) {
                aut.emSegundoPlano(p, () -> aut.pedirCodigo(p.getName()), r -> {
                    if (r.certo()) msg(p, "codigo-enviado-comando", r.kv());
                    else msg(p, r.erro(), r.kv());
                });
                return;
            }
            String codigo = c.arg(0);
            String nova = c.argObrigatorio(1, "<codigo> <nova-senha>");
            if (e.ocupado) return;
            e.ocupado = true;
            String ip = Autenticador.ip(p);
            aut.emSegundoPlano(p, () -> aut.recuperar(p.getName(), ip, codigo, nova, nova), r -> aut.depoisDaTentativa(p, e, r, "senha-recuperada", false));
        }, "recuperarsenha", "recuperar", "esqueciasenha").descricao("Recupera a senha com um código enviado ao seu e-mail");

        cTrocar = comando("trocarsenha", PERM_CONTA, "<senha-atual> <nova-senha>", c -> {
            Player p = logadoOuFalha(c);
            String atual = c.argObrigatorio(0);
            String nova = c.argObrigatorio(1);
            aut.emSegundoPlano(p, () -> aut.trocarSenha(p.getName(), atual, nova), r -> responder(p, r));
        }, "trocarsenha", "mudarsenha", "changepassword").descricao("Troca a sua senha");

        cEmail = comando("email", PERM_CONTA, "[vincular|confirmar|remover] [email|codigo]", this::email, "email")
                .descricao("Vincula um e-mail à sua conta para recuperar a senha")
                .sugestoes(c -> c.digitando() == 0 ? List.of("vincular", "confirmar", "remover") : List.of());

        comando("logout", PERM_CONTA, "", c -> {
            Player p = logadoOuFalha(c);
            Contas.Conta conta = contas.conta(p.getName());
            if (conta != null) contas.encerrarSessao(conta);
            if (modoAntesDeEntrar()) {
                p.kick(aut.componente("kick-logout"));
                return;
            }
            aut.iniciarEspera(p, p.getLocation().clone());
            msg(p, "deslogou");
        }, "logout", "deslogar").descricao("Sai da sua conta (vai pedir a senha de novo)");

        cContas = comando("contas", PERM_ADMIN, "<senha|apagar|logar|deslogar|info|ip|email|local> [jogador|ip] [valor]", this::admin,
                "contas", "auth", "authadmin")
                .descricao("Gerencia senhas e acessos dos jogadores")
                .parte(PERM_ADMIN, "senha <jogador> <nova-senha>", "Define uma senha nova para o jogador")
                .parte(PERM_ADMIN, "apagar <jogador>", "Apaga o registro (o jogador cria a conta de novo)")
                .parte(PERM_ADMIN, "logar <jogador>", "Libera um jogador que está na tela de login")
                .parte(PERM_ADMIN, "deslogar <jogador>", "Encerra a sessão do jogador (desconecta se estiver online)")
                .parte(PERM_ADMIN, "info <jogador>", "Registro, último login, IP, e-mail e tentativas erradas")
                .parte(PERM_ADMIN, "ip <jogador|ip>", "Contas registradas ou usadas no mesmo IP")
                .parte(PERM_ADMIN, "email <jogador> [email|remover]", "Mostra, define ou remove o e-mail de uma conta")
                .parte(PERM_ADMIN, "local", "Define o local de espera (onde quem não entrou na conta fica no modo no-jogo)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("senha", "apagar", "logar", "deslogar", "info", "ip", "email", "local");
                    case 1 -> c.arg(0).equalsIgnoreCase("local") ? List.of() : nomesParaSugerir(c);
                    case 2 -> c.arg(0).equalsIgnoreCase("email") ? List.of("remover") : List.of();
                    default -> List.of();
                });
    }

    private List<String> nomesParaSugerir(Ctx c) {
        List<String> l = new ArrayList<>(c.jogadores());
        if (contas != null) for (String n : contas.nomes()) if (!l.contains(n)) l.add(n);
        return l;
    }

    private Autenticador.Espera esperaOuFalha(Player p) {
        if (!pedirSenha()) throw Falha.msg("nao-necessario");
        Autenticador.Espera e = aut.espera(p);
        if (e == null) throw Falha.msg("ja-logado");
        return e;
    }

    private Player logadoOuFalha(Ctx c) {
        Player p = c.jogador();
        if (!pedirSenha()) throw Falha.msg("nao-necessario");
        if (!aut.logado(p.getUniqueId())) throw Falha.msg("precisa-logar");
        if (contas.conta(p.getName()) == null) throw Falha.msg("nao-registrado");
        return p;
    }

    private void responder(org.bukkit.command.CommandSender s, Autenticador.Resultado r) {
        if (r.erro() != null) msg(s, r.erro(), r.kv());
        else if (r.aviso() != null) msg(s, r.aviso(), r.kv());
    }

    private void email(Ctx c) {
        Player p = logadoOuFalha(c);
        Contas.Conta conta = contas.conta(p.getName());
        String acao = c.arg(0) == null ? "" : c.arg(0).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "" -> {
                if (conta.email == null) c.msg("email-nenhum");
                else c.msg("email-atual", "email", Email.mascarar(conta.email));
            }
            case "vincular" -> {
                String e = c.argObrigatorio(1, "vincular <email>").trim();
                aut.emSegundoPlano(p, () -> aut.vincularEmail(conta, e), r -> responder(p, r));
            }
            case "confirmar" -> {
                String codigo = c.argObrigatorio(1, "confirmar <codigo>");
                responder(p, aut.confirmarEmail(p.getName(), codigo));
            }
            case "remover" -> {
                contas.definirEmail(conta, null);
                c.msg("email-removido");
            }
            default -> throw Falha.uso();
        }
    }

    // ------------------------------------------------------------------ /contas (admins)

    private Contas.Conta contaOuFalha(String nome) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) throw Falha.msg("admin-sem-conta", "jogador", nome);
        return c;
    }

    private static String data(long t) {
        return t <= 0 ? "-" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(t));
    }

    private void admin(Ctx c) {
        if (contas == null) throw Falha.msg("nao-necessario");
        String acao = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        switch (acao) {
            case "senha" -> {
                Contas.Conta conta = contaOuFalha(c.argObrigatorio(1, "senha <jogador> <nova-senha>"));
                String nova = c.argObrigatorio(2, "senha <jogador> <nova-senha>");
                int minimo = Math.max(1, conf().getInt("senha.minimo", 6));
                if (nova.length() < minimo) throw Falha.msg("senha-curta", "minimo", minimo, "maximo", conf().getInt("senha.maximo", 32));
                var quem = c.sender;
                aut.emSegundoPlano(quem, () -> {
                    contas.definirSenha(conta, Senhas.hash(nova));
                    return Autenticador.Resultado.aviso("admin-senha-definida", "jogador", conta.nome);
                }, r -> responder(quem, r));
            }
            case "apagar" -> {
                Contas.Conta conta = contaOuFalha(c.argObrigatorio(1, "apagar <jogador>"));
                contas.apagar(conta.nome);
                Player online = Bukkit.getPlayerExact(conta.nome);
                if (online != null) online.kick(aut.componente("kick-conta-apagada"));
                c.msg("admin-apagada", "jogador", conta.nome);
            }
            case "logar" -> {
                Player p = c.online(1);
                if (!pedirSenha() || aut.espera(p) == null) throw Falha.msg("admin-nao-esperando", "jogador", p.getName());
                aut.concluir(p, null, "logado-por-admin");
                c.msg("admin-logou", "jogador", p.getName());
            }
            case "deslogar" -> {
                Contas.Conta conta = contaOuFalha(c.argObrigatorio(1, "deslogar <jogador>"));
                contas.encerrarSessao(conta);
                Player online = Bukkit.getPlayerExact(conta.nome);
                if (online != null) online.kick(aut.componente("kick-deslogado-admin"));
                c.msg("admin-deslogou", "jogador", conta.nome);
            }
            case "info" -> {
                Contas.Conta conta = contaOuFalha(c.argObrigatorio(1, "info <jogador>"));
                Player online = Bukkit.getPlayerExact(conta.nome);
                String estado = online == null ? bruto("estado-offline") : aut.logado(online.getUniqueId()) ? bruto("estado-logado") : bruto("estado-esperando");
                c.separador();
                c.msg("admin-info", "jogador", conta.nome, "registrado", data(conta.registradoEm), "ultimo-login", data(conta.ultimoLogin),
                        "ip", conta.ultimoIp == null ? "-" : conta.ultimoIp, "ip-registro", conta.ipRegistro == null ? "-" : conta.ipRegistro,
                        "email", conta.email == null ? "-" : conta.email, "falhas", conta.falhas,
                        "contas", conta.ultimoIp == null ? 0 : contas.doIp(conta.ultimoIp).size(),
                        "estado", br.com.cpessencial.core.Texto.fmt(estado));
                c.separador();
            }
            case "ip" -> {
                String alvo = c.argObrigatorio(1, "ip <jogador|ip>");
                String ip;
                if (alvo.matches("[0-9a-fA-F:.]+") && (alvo.contains(".") || alvo.contains(":"))) ip = alvo;
                else {
                    ip = contaOuFalha(alvo).ultimoIp;
                    if (ip == null) throw Falha.msg("admin-sem-ip", "jogador", alvo);
                }
                List<String> nomes = new ArrayList<>();
                for (Contas.Conta k : contas.doIp(ip)) nomes.add(k.nome);
                c.msg("admin-ip", "ip", ip, "quantidade", nomes.size(), "contas", nomes.isEmpty() ? "-" : String.join(", ", nomes));
            }
            case "email" -> {
                Contas.Conta conta = contaOuFalha(c.argObrigatorio(1, "email <jogador> [email|remover]"));
                String v = c.arg(2);
                if (v == null) {
                    c.msg("admin-email-ver", "jogador", conta.nome, "email", conta.email == null ? "-" : conta.email);
                } else if (v.equalsIgnoreCase("remover")) {
                    contas.definirEmail(conta, null);
                    c.msg("admin-email-removido", "jogador", conta.nome);
                } else {
                    if (!Email.valido(v)) throw Falha.msg("email-invalido", "email", v);
                    contas.definirEmail(conta, v);
                    c.msg("admin-email-definido", "jogador", conta.nome, "email", v);
                }
            }
            case "local" -> {
                Player p = c.jogador();
                contas.definirLocalDeEspera(p.getLocation());
                c.msg("admin-local-definido", "local", Locais.texto(p.getLocation()));
            }
            default -> throw Falha.uso();
        }
    }
}
