package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Texto;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * O coração do módulo: registro, login, recuperação de senha (regras que valem nos dois modos) e o
 * modo "no-jogo" (jogador travado no local de espera até entrar na conta).
 * As regras (registrar, entrar, pedirCodigo, recuperar...) podem rodar em qualquer thread e demoram
 * (hash da senha, envio de e-mail): dentro do jogo elas rodam em segundo plano.
 */
final class Autenticador implements Listener {

    /** Resultado de uma tentativa: erro = chave da mensagem (null = deu certo); aviso = mensagem extra. */
    record Resultado(String erro, String aviso, Object[] kv) {
        static final Resultado OK = new Resultado(null, null, new Object[0]);

        static Resultado erro(String chave, Object... kv) {
            return new Resultado(chave, null, kv);
        }

        static Resultado aviso(String chave, Object... kv) {
            return new Resultado(null, chave, kv);
        }

        boolean certo() {
            return erro == null;
        }
    }

    /** Mensagem para mostrar quando o jogador terminar de entrar no mundo. */
    record Aviso(String chave, Object[] kv) {}

    /** Código enviado por e-mail: tipo "recuperar" ou "confirmar" (vincular e-mail). */
    private record Codigo(String codigo, String tipo, String email, long expira) {}

    /** Jogador esperando para entrar na conta dentro do jogo. */
    static final class Espera {
        Location ultima;
        Telas.Tipo tela;
        int tentativas;
        long fim;
        long proximoLembrete;
        boolean ocupado;
        boolean cegou;
        boolean escondido;
        boolean travou;
        /** Já recebeu o aviso sobre e-mail/recuperação de senha (só uma vez por espera). */
        boolean avisouEmail;
        br.com.cpessencial.core.Agenda.Tarefa tarefa;
    }

    private final AutenticacaoModulo mod;
    private final CpEssencial plugin;
    private final Contas contas;

    /** Quem já entrou na conta (e está online). */
    private final Set<UUID> logados = ConcurrentHashMap.newKeySet();
    private final Set<String> nomesLogados = ConcurrentHashMap.newKeySet();
    /** Quem passou pela tela antes de entrar e ainda está chegando ao mundo, com as mensagens de boas-vindas. */
    private final Map<UUID, List<Aviso>> liberadosAntes = new ConcurrentHashMap<>();
    private final Map<UUID, Espera> esperando = new ConcurrentHashMap<>();
    private final Map<String, Codigo> codigos = new ConcurrentHashMap<>();
    private final Map<String, Long> ultimoEnvio = new ConcurrentHashMap<>();
    /** Telas de senha; null nas versões do Paper sem diálogos (aí só /login e /registrar no chat). */
    private Dialogos dialogos;

    Autenticador(AutenticacaoModulo mod, CpEssencial plugin, Contas contas) {
        this.mod = mod;
        this.plugin = plugin;
        this.contas = contas;
    }

    void ligarDialogos(Dialogos d) {
        this.dialogos = d;
    }

    private ConfigurationSection conf() {
        return mod.conf();
    }

    // ------------------------------------------------------------------ estado

    boolean logado(UUID id) {
        return logados.contains(id);
    }

    boolean esperando(UUID id) {
        return esperando.containsKey(id);
    }

    void marcarLogado(Player p) {
        logados.add(p.getUniqueId());
        nomesLogados.add(Contas.chave(p.getName()));
    }

    /** Usado pela tela antes de entrar: o jogador fica liberado para quando chegar ao mundo. */
    void liberar(UUID id, List<Aviso> avisos) {
        liberadosAntes.put(id, new ArrayList<>(avisos));
    }

    /** Ao ligar o módulo com gente online (ex.: /reload), ninguém fica travado. */
    void liberarOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) marcarLogado(p);
    }

    /** Ao desligar: solta quem estava esperando (sem levar de volta, para não perder a posição salva). */
    void parar() {
        for (UUID id : new ArrayList<>(esperando.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) desfazerEspera(p, esperando.remove(id), true);
        }
        esperando.clear();
    }

    static String ip(Player p) {
        InetSocketAddress a = p.getAddress();
        return a == null || a.getAddress() == null ? null : a.getAddress().getHostAddress();
    }

    int minutosDeSessao() {
        return conf().getBoolean("sessao.ligada", true) ? Math.max(0, conf().getInt("sessao.minutos", 15)) : 0;
    }

    int tentativasMaximas() {
        return Math.max(1, conf().getInt("tentativas", 5));
    }

    /** Menor tempo aceito em tempo-limite-segundos (menos que isso não dá tempo de digitar a senha). */
    static final int TEMPO_MINIMO = 5;
    private int tempoAvisado = -1;

    /** Segundos para entrar na conta: o tempo-limite-segundos do autenticacao.yml (no mínimo {@link #TEMPO_MINIMO}). */
    int tempoLimite() {
        int v = conf().getInt("tempo-limite-segundos", 90);
        if (v < TEMPO_MINIMO && v != tempoAvisado) {
            tempoAvisado = v;
            plugin.getLogger().warning("[autenticacao] tempo-limite-segundos: " + v + " é pouco; usando " + TEMPO_MINIMO + " segundos (o mínimo).");
        }
        return Math.max(TEMPO_MINIMO, v);
    }

    // ------------------------------------------------------------------ regras (qualquer thread)

    private Object[] regras() {
        return new Object[]{"minimo", Math.max(1, conf().getInt("senha.minimo", 6)), "maximo", conf().getInt("senha.maximo", 32)};
    }

    Resultado registrar(String nome, UUID uuid, String ip, String senha, String confirmar, String email) {
        if (contas.existe(nome)) return Resultado.erro("ja-registrado");
        int limite = conf().getInt("limite-de-contas-por-ip", 3);
        if (limite > 0 && ip != null && contas.registradasNoIp(ip) >= limite) return Resultado.erro("limite-ip", "limite", limite);
        String problema = Senhas.problema(senha, nome, conf().getConfigurationSection("senha"));
        if (problema != null) return Resultado.erro(problema, regras());
        if (!senha.equals(confirmar)) return Resultado.erro("senhas-diferentes");
        String e = email == null ? "" : email.trim();
        if (!e.isEmpty() && !Email.valido(e)) return Resultado.erro("email-invalido", "email", e);
        Contas.Conta c = contas.criar(nome, uuid, Senhas.hash(senha), ip);
        contas.entrou(c, ip, minutosDeSessao());
        if (e.isEmpty()) return Resultado.OK;
        return vincularEmail(c, e);
    }

    Resultado entrar(String nome, String ip, String senha) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) return Resultado.erro("nao-registrado");
        if (!Senhas.confere(senha, c.senha)) {
            contas.errou(c);
            return Resultado.erro("senha-errada");
        }
        contas.entrou(c, ip, minutosDeSessao());
        return Resultado.OK;
    }

    boolean emailLigado() {
        ConfigurationSection e = conf().getConfigurationSection("email");
        return e != null && e.getBoolean("ligado", false) && cliente().configurado();
    }

    private Email cliente() {
        ConfigurationSection e = conf().getConfigurationSection("email");
        String nome = e == null ? "" : e.getString("nome-do-remetente", "{servidor}").replace("{servidor}", Texto.servidor());
        return new Email(e == null ? conf().createSection("email") : e, nome);
    }

    /** O botão "esqueci a senha" aparece: a conta tem e-mail e o envio está configurado. */
    boolean podeRecuperar(String nome) {
        Contas.Conta c = contas.conta(nome);
        return c != null && c.email != null && emailLigado();
    }

    private int minutosDoCodigo() {
        return Math.max(1, conf().getInt("email.codigo-minutos", 15));
    }

    /** Envia o e-mail com o código. Bloqueia (rede). */
    private Resultado enviarCodigo(String nome, String tipo, String email) {
        long agora = System.currentTimeMillis();
        long intervalo = Math.max(0, conf().getInt("email.intervalo-entre-envios-segundos", 60)) * 1000L;
        Long ultimo = ultimoEnvio.get(Contas.chave(nome));
        if (ultimo != null && agora - ultimo < intervalo) {
            return Resultado.erro("aguarde-envio", "segundos", (intervalo - (agora - ultimo) + 999) / 1000);
        }
        String codigo = Senhas.codigo(6);
        String base = tipo.equals("recuperar") ? "email-recuperacao" : "email-confirmacao";
        Map<String, String> kv = Map.of("{jogador}", nome, "{codigo}", codigo, "{minutos}", String.valueOf(minutosDoCodigo()),
                "{servidor}", Texto.servidor());
        try {
            cliente().enviar(email, trocar(Texto.limpo(mod.bruto(base + "-assunto")), kv), trocar(Texto.limpo(mod.bruto(base + "-corpo")), kv));
        } catch (IOException | RuntimeException ex) {
            // a mensagem do servidor SMTP nunca contém a senha do e-mail
            plugin.getLogger().log(Level.WARNING, "[autenticacao] Não consegui enviar o e-mail para " + Email.mascarar(email) + ": " + ex.getMessage());
            return Resultado.erro("email-falhou");
        }
        ultimoEnvio.put(Contas.chave(nome), agora);
        codigos.put(Contas.chave(nome), new Codigo(codigo, tipo, email, agora + minutosDoCodigo() * 60_000L));
        return Resultado.OK;
    }

    private static String trocar(String s, Map<String, String> kv) {
        for (var e : kv.entrySet()) s = s.replace(e.getKey(), e.getValue());
        return s;
    }

    Resultado pedirCodigo(String nome) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) return Resultado.erro("nao-registrado");
        if (!emailLigado()) return Resultado.erro("recuperacao-desligada");
        if (c.email == null) return Resultado.erro("sem-email");
        Resultado r = enviarCodigo(c.nome, "recuperar", c.email);
        return r.certo() ? Resultado.aviso("codigo-enviado", "email", Email.mascarar(c.email), "minutos", minutosDoCodigo()) : r;
    }

    private Codigo codigoValido(String nome, String tipo, String digitado) {
        Codigo k = codigos.get(Contas.chave(nome));
        if (k == null || !k.tipo().equals(tipo) || System.currentTimeMillis() > k.expira()) return null;
        String d = digitado == null ? "" : digitado.replace(" ", "").trim();
        return k.codigo().equals(d) ? k : null;
    }

    Resultado recuperar(String nome, String ip, String codigo, String nova, String confirmar) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) return Resultado.erro("nao-registrado");
        if (codigoValido(nome, "recuperar", codigo) == null) return Resultado.erro("codigo-invalido");
        String problema = Senhas.problema(nova, nome, conf().getConfigurationSection("senha"));
        if (problema != null) return Resultado.erro(problema, regras());
        if (!nova.equals(confirmar)) return Resultado.erro("senhas-diferentes");
        contas.definirSenha(c, Senhas.hash(nova));
        codigos.remove(Contas.chave(nome));
        contas.entrou(c, ip, minutosDeSessao());
        return Resultado.OK;
    }

    /** Liga um e-mail à conta: com o envio ligado e confirmar-email, manda um código antes. */
    Resultado vincularEmail(Contas.Conta c, String email) {
        if (!Email.valido(email)) return Resultado.erro("email-invalido", "email", email);
        if (emailLigado() && conf().getBoolean("email.confirmar-email", true)) {
            Resultado r = enviarCodigo(c.nome, "confirmar", email);
            if (!r.certo()) return Resultado.aviso(r.erro(), r.kv());
            return Resultado.aviso("email-confirmar-enviado", "email", Email.mascarar(email), "minutos", minutosDoCodigo());
        }
        contas.definirEmail(c, email);
        return Resultado.aviso("email-vinculado", "email", Email.mascarar(email));
    }

    Resultado confirmarEmail(String nome, String codigo) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) return Resultado.erro("nao-registrado");
        Codigo k = codigoValido(nome, "confirmar", codigo);
        if (k == null) return Resultado.erro("codigo-invalido");
        contas.definirEmail(c, k.email());
        codigos.remove(Contas.chave(nome));
        return Resultado.aviso("email-confirmado", "email", Email.mascarar(k.email()));
    }

    Resultado trocarSenha(String nome, String atual, String nova) {
        Contas.Conta c = contas.conta(nome);
        if (c == null) return Resultado.erro("nao-registrado");
        if (!Senhas.confere(atual, c.senha)) return Resultado.erro("senha-atual-errada");
        String problema = Senhas.problema(nova, nome, conf().getConfigurationSection("senha"));
        if (problema != null) return Resultado.erro(problema, regras());
        contas.definirSenha(c, Senhas.hash(nova));
        return Resultado.aviso("senha-trocada");
    }

    /** Texto de um erro/aviso para a tela. */
    Component componente(Resultado r) {
        String chave = r.erro() != null ? r.erro() : r.aviso();
        return chave == null ? null : Texto.componente(mod.bruto(chave), r.kv());
    }

    Component componente(String chave, Object... kv) {
        return Texto.componente(mod.bruto(chave), kv);
    }

    /** Roda o trabalho em segundo plano e volta para a thread do jogador com o resultado (se ele ainda estiver online). */
    void emSegundoPlano(org.bukkit.command.CommandSender p, Supplier<Resultado> trabalho, Consumer<Resultado> depois) {
        br.com.cpessencial.core.Agenda.assincrono(plugin, () -> {
            Resultado r;
            try {
                r = trabalho.get();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "[autenticacao] erro inesperado", e);
                r = Resultado.erro("erro-interno");
            }
            Resultado fr = r;
            if (p instanceof Player j) br.com.cpessencial.core.Agenda.noJogador(plugin, j, () -> depois.accept(fr));
            else br.com.cpessencial.core.Agenda.tarefa(plugin, () -> depois.accept(fr)); // console
        });
    }

    // ------------------------------------------------------------------ entrar e sair do servidor

    /** Recusa quem tenta entrar com o nome de alguém que já está logado (em offline-mode qualquer um usa qualquer nome). */
    @EventHandler(priority = EventPriority.HIGH)
    public void aoTentarEntrar(AsyncPlayerPreLoginEvent e) {
        if (!mod.pedirSenha() || !conf().getBoolean("bloquear-nome-em-uso", true)) return;
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        if (nomesLogados.contains(Contas.chave(e.getName()))) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, componente("kick-nome-em-uso", "jogador", e.getName()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // quem chega não vê os jogadores que ainda estão esperando
        for (var ent : esperando.entrySet()) {
            Player outro = Bukkit.getPlayer(ent.getKey());
            if (outro != null && ent.getValue().escondido) p.hidePlayer(plugin, outro);
        }
        if (!mod.pedirSenha()) {
            marcarLogado(p);
            return;
        }
        List<Aviso> avisos = liberadosAntes.remove(p.getUniqueId());
        if (avisos != null) {
            marcarLogado(p);
            for (Aviso a : avisos) mod.msg(p, a.chave(), a.kv());
            return;
        }
        String ip = ip(p);
        if (minutosDeSessao() > 0 && contas.sessaoValida(p.getName(), ip)) {
            contas.entrou(contas.conta(p.getName()), ip, minutosDeSessao());
            marcarLogado(p);
            mod.msg(p, "sessao-restaurada", "jogador", p.getName());
            return;
        }
        iniciarEspera(p, null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Espera esp = esperando.remove(p.getUniqueId());
        if (esp != null) desfazerEspera(p, esp, true);
        if (logados.remove(p.getUniqueId())) nomesLogados.remove(Contas.chave(p.getName()));
        liberadosAntes.remove(p.getUniqueId());
    }

    // ------------------------------------------------------------------ espera dentro do jogo

    private Location localDeEspera() {
        Location l = contas.localDeEspera();
        return l != null ? l : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    /**
     * Trava o jogador até entrar na conta. ultimaConhecida = onde levar depois (null = onde ele está;
     * se o servidor caiu com ele esperando, vale a posição guardada em dados/autenticacao.yml).
     */
    void iniciarEspera(Player p, Location ultimaConhecida) {
        UUID id = p.getUniqueId();
        if (logados.remove(id)) nomesLogados.remove(Contas.chave(p.getName()));
        Espera esp = new Espera();
        esp.tela = contas.existe(p.getName()) ? Telas.Tipo.LOGIN : Telas.Tipo.REGISTRO;
        esp.fim = System.currentTimeMillis() + tempoLimite() * 1000L;
        esperando.put(id, esp);
        ConfigurationSection nj = conf().getConfigurationSection("no-jogo");
        boolean travar = nj == null || nj.getBoolean("travar-no-local-de-espera", true);
        // um tick depois: outros plugins podem teleportar o jogador ao entrar (ex.: spawn ao entrar)
        br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
            if (!p.isOnline() || esperando.get(id) != esp) return;
            Location pendente = contas.pendente(p.getName());
            esp.ultima = pendente != null ? pendente : ultimaConhecida != null ? ultimaConhecida : p.getLocation().clone();
            if (travar) {
                esp.travou = true;
                contas.definirPendente(p.getName(), esp.ultima);
                br.com.cpessencial.core.Agenda.teleportar(p, localDeEspera());
            }
            if (nj == null || nj.getBoolean("cegueira", true)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false, false));
                esp.cegou = true;
            }
            if (nj == null || nj.getBoolean("esconder-dos-outros", true)) {
                for (Player o : Bukkit.getOnlinePlayers()) if (o != p) br.com.cpessencial.core.Agenda.noJogador(plugin, o, () -> o.hidePlayer(plugin, p));
                esp.escondido = true;
            }
            p.updateCommands();
            mostrarTela(p, esp, null);
            lembrar(p, esp);
        }, 1L);
        esp.tarefa = br.com.cpessencial.core.Agenda.noJogadorRepetir(plugin, p, () -> {
            long t = System.nanoTime();
            tick(p, esp);
            br.com.cpessencial.core.Medidor.registrar("login: contador", System.nanoTime() - t);
        }, 20L, 20L);
    }

    private void tick(Player p, Espera esp) {
        if (!p.isOnline() || esperando.get(p.getUniqueId()) != esp) {
            esp.tarefa.cancel();
            return;
        }
        long resta = esp.fim - System.currentTimeMillis();
        if (resta <= 0) {
            p.kick(componente("kick-tempo-esgotado", "segundos", tempoLimite()));
            return;
        }
        p.sendActionBar(componente("barra-espera", "segundos", (resta + 999) / 1000));
        if (System.currentTimeMillis() >= esp.proximoLembrete) lembrar(p, esp);
    }

    /** Lembrete no chat e título na tela (útil para quem fechou a tela ou usa os comandos). */
    private void lembrar(Player p, Espera esp) {
        ConfigurationSection nj = conf().getConfigurationSection("no-jogo");
        int segundos = nj == null ? 15 : Math.max(5, nj.getInt("lembrete-segundos", 15));
        esp.proximoLembrete = System.currentTimeMillis() + segundos * 1000L;
        boolean registro = esp.tela == Telas.Tipo.REGISTRO;
        mod.msg(p, registro ? "lembrete-registro" : "lembrete-login", "jogador", p.getName(), "segundos", (esp.fim - System.currentTimeMillis()) / 1000);
        avisarEmail(p, esp, registro);
        List<String> t = mod.linhas(registro ? "titulo-espera-registro" : "titulo-espera-login");
        if (!t.isEmpty()) {
            p.showTitle(Title.title(Texto.componente(t.getFirst(), "jogador", p.getName()),
                    t.size() > 1 ? Texto.componente(t.get(1), "jogador", p.getName()) : Component.empty(),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(Math.min(segundos, 10)), Duration.ofMillis(500))));
        }
    }

    /**
     * Modo no-jogo, uma vez por espera e só com o envio de e-mail configurado: diz como recuperar a senha
     * (/recuperarsenha), que a conta não tem e-mail vinculado, ou, para quem vai criar a conta, como vincular um.
     */
    private void avisarEmail(Player p, Espera esp, boolean registro) {
        if (esp.avisouEmail || !emailLigado()) return;
        esp.avisouEmail = true;
        if (registro) {
            mod.msg(p, "lembrete-email-registro", "jogador", p.getName());
            return;
        }
        Contas.Conta c = contas.conta(p.getName());
        if (c != null && c.email != null) mod.msg(p, "lembrete-email-recuperar", "jogador", p.getName(), "email", Email.mascarar(c.email));
        else mod.msg(p, "lembrete-email-sem-email", "jogador", p.getName());
    }

    /**
     * Modo no-jogo: é só por comandos (/registrar e /login), com o jogador travado no local de espera. A tela de
     * senha é do modo antes-de-entrar; aqui o aviso vai para o chat. Retorna false (nenhuma tela foi mostrada).
     */
    boolean mostrarTela(Player p, Espera esp, Component aviso) {
        if (aviso != null) p.sendMessage(aviso);
        return false;
    }

    /**
     * Variáveis das telas: {jogador} {segundos} (quanto falta) {tempo-limite} (tempo-limite-segundos) {minimo} {maximo}
     * {email} e {recuperacao} (por que o botão "Esqueci a senha" aparece ou não).
     */
    Object[] kvTela(String nome, long segundos) {
        Contas.Conta c = contas.conta(nome);
        return new Object[]{"jogador", nome, "segundos", Math.max(0, segundos), "tempo-limite", tempoLimite(),
                "minimo", Math.max(1, conf().getInt("senha.minimo", 6)),
                "maximo", conf().getInt("senha.maximo", 32), "email", c == null || c.email == null ? "-" : Email.mascarar(c.email),
                "recuperacao", br.com.cpessencial.core.Texto.fmt(mod.bruto(chaveRecuperacao(c)))};
    }

    /** Explica o botão "Esqueci a senha": aparece (tem e-mail e o envio está ligado), sem e-mail na conta, ou envio desligado. */
    private String chaveRecuperacao(Contas.Conta c) {
        if (!emailLigado()) return "tela-login-recuperacao-desligada";
        if (c == null || c.email == null) return "tela-login-recuperacao-sem-email";
        return "tela-login-recuperacao-com-email";
    }

    /** Tira os efeitos da espera. voltar = levar de volta para a última posição. */
    private void desfazerEspera(Player p, Espera esp, boolean voltar) {
        if (esp == null) return;
        if (esp.tarefa != null) esp.tarefa.cancel();
        if (esp.cegou) p.removePotionEffect(PotionEffectType.BLINDNESS);
        if (esp.escondido) for (Player o : Bukkit.getOnlinePlayers()) if (o != p) br.com.cpessencial.core.Agenda.noJogador(plugin, o, () -> o.showPlayer(plugin, p));
        if (voltar && esp.travou && esp.ultima != null && esp.ultima.getWorld() != null) {
            try {
                br.com.cpessencial.core.Agenda.teleportar(p, esp.ultima); // ao sair: a posição salva pelo Minecraft é a de antes da espera
            } catch (RuntimeException ignorado) {
                // a posição continua guardada em dados/autenticacao.yml (pendentes)
            }
        }
    }

    /** Entrou na conta dentro do jogo: solta o jogador e leva de volta para onde ele estava. */
    void concluir(Player p, Resultado r, String chave) {
        Espera esp = esperando.remove(p.getUniqueId());
        if (esp != null) {
            desfazerEspera(p, esp, false);
            if (dialogos != null) dialogos.fechar(p);
            p.clearTitle();
            p.sendActionBar(Component.empty());
            ConfigurationSection nj = conf().getConfigurationSection("no-jogo");
            if (esp.travou && esp.ultima != null && esp.ultima.getWorld() != null
                    && (nj == null || nj.getBoolean("voltar-para-ultima-localizacao", true))) {
                br.com.cpessencial.core.Agenda.teleportarAssincrono(plugin, p, esp.ultima);
            }
            contas.definirPendente(p.getName(), null);
        }
        marcarLogado(p);
        p.updateCommands();
        mod.msg(p, chave, "jogador", p.getName());
        if (r != null && r.aviso() != null) mod.msg(p, r.aviso(), r.kv());
    }

    /** Resultado de uma tentativa de login/registro dentro do jogo (tela ou comando). */
    void depoisDaTentativa(Player p, Espera esp, Resultado r, String chaveSucesso, boolean contaTentativa) {
        esp.ocupado = false;
        if (!p.isOnline() || esperando.get(p.getUniqueId()) != esp) return;
        if (r.certo()) {
            concluir(p, r, chaveSucesso);
            return;
        }
        if (contaTentativa) {
            esp.tentativas++;
            if (esp.tentativas >= tentativasMaximas()) {
                p.kick(componente("kick-tentativas", "tentativas", tentativasMaximas()));
                return;
            }
        }
        Object[] kv = juntar(r.kv(), "restantes", tentativasMaximas() - esp.tentativas);
        Component erro = Texto.componente(mod.bruto(r.erro()), kv);
        if (mostrarTela(p, esp, erro)) p.sendMessage(erro); // sem tela, o erro já foi para o chat

    }

    static Object[] juntar(Object[] kv, Object... mais) {
        Object[] r = new Object[kv.length + mais.length];
        System.arraycopy(kv, 0, r, 0, kv.length);
        System.arraycopy(mais, 0, r, kv.length, mais.length);
        return r;
    }

    Espera espera(Player p) {
        return esperando.get(p.getUniqueId());
    }

    // ------------------------------------------------------------------ respostas das telas

    /** Botão clicado na tela de quem já está no mundo (chamado pelo TelasDeDialogo, na thread principal). */
    void respostaNoJogo(Player p, String acao, Map<String, String> campos) {
        Espera esp = esperando.get(p.getUniqueId());
        if (esp == null || !p.isOnline()) return;
        String nome = p.getName();
        String ip = ip(p);
        String senha = campos.getOrDefault(Telas.CAMPO_SENHA, "");
        String confirmar = campos.getOrDefault(Telas.CAMPO_CONFIRMAR, "");
        switch (acao) {
            case "sair" -> p.kick(componente("kick-saiu"));
            case "voltar" -> {
                esp.tela = Telas.Tipo.LOGIN;
                mostrarTela(p, esp, null);
            }
            case "registrar", "entrar", "esqueci", "recuperar" -> {
                if (esp.ocupado) return;
                esp.ocupado = true;
                switch (acao) {
                    case "registrar" -> emSegundoPlano(p, () -> registrar(nome, p.getUniqueId(), ip, senha, confirmar, campos.get(Telas.CAMPO_EMAIL)),
                            r -> depoisDaTentativa(p, esp, r, "registrado", false));
                    case "entrar" -> emSegundoPlano(p, () -> entrar(nome, ip, senha), r -> depoisDaTentativa(p, esp, r, "logado", true));
                    case "recuperar" -> emSegundoPlano(p, () -> recuperar(nome, ip, campos.get(Telas.CAMPO_CODIGO), senha, confirmar),
                            r -> depoisDaTentativa(p, esp, r, "senha-recuperada", false));
                    default -> emSegundoPlano(p, () -> pedirCodigo(nome), r -> {
                        esp.ocupado = false;
                        if (!p.isOnline() || esperando.get(p.getUniqueId()) != esp) return;
                        if (r.certo()) esp.tela = Telas.Tipo.RECUPERAR;
                        mostrarTela(p, esp, componente(r));
                    });
                }
            }
            default -> {
                // ação desconhecida: ignora
            }
        }
    }

    // ------------------------------------------------------------------ bloqueios enquanto espera

    private boolean preso(Player p) {
        return p != null && esperando.containsKey(p.getUniqueId());
    }

    private void bloquear(Player p, Cancellable e) {
        if (preso(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoMover(PlayerMoveEvent e) {
        if (esperando.isEmpty() || !e.hasChangedPosition()) return; // olhar em volta pode
        if (preso(e.getPlayer())) e.setCancelled(true);
    }

    /** Quem ainda não entrou na conta não fala no chat (vale com qualquer plugin de chat; os comandos ficam no aoComando). */
    final br.com.cpessencial.core.BloqueioChat.Filtro filtroChat = (p, mensagem, comando) -> {
        if (comando != null || !preso(p)) return false;
        avisarPrecisaLogar(p);
        return true;
    };

    private void avisarPrecisaLogar(Player p) {
        mod.msg(p, "precisa-logar");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoFalar(AsyncChatEvent e) {
        if (preso(e.getPlayer())) {
            e.setCancelled(true); // o BloqueioChat já avisou e cancelou; aqui só garante
            return;
        }
        // quem ainda não entrou na conta também não recebe o chat dos outros
        if (!esperando.isEmpty()) e.viewers().removeIf(a -> a instanceof Player v && esperando.containsKey(v.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoComando(PlayerCommandPreprocessEvent e) {
        if (!preso(e.getPlayer())) return;
        String raiz = e.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        int dois = raiz.indexOf(':');
        if (dois >= 0) raiz = raiz.substring(dois + 1);
        if (mod.comandosLiberados().contains(raiz)) return;
        e.setCancelled(true);
        mod.msg(e.getPlayer(), "precisa-logar");
    }

    /** Enquanto não entra na conta, o jogador só vê (e completa com TAB) os comandos de login. */
    @EventHandler
    public void aoEnviarComandos(PlayerCommandSendEvent e) {
        Player p = e.getPlayer();
        if (!mod.pedirSenha() || logados.contains(p.getUniqueId()) || liberadosAntes.containsKey(p.getUniqueId())) return;
        Set<String> ok = mod.comandosLiberados();
        e.getCommands().removeIf(c -> {
            String n = c.toLowerCase(Locale.ROOT);
            int dois = n.indexOf(':');
            return !ok.contains(dois >= 0 ? n.substring(dois + 1) : n);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoInteragir(PlayerInteractEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoInteragirEntidade(PlayerInteractEntityEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoQuebrar(BlockBreakEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoColocar(BlockPlaceEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoDropar(PlayerDropItemEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoPegar(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoTrocarMao(PlayerSwapHandItemsEvent e) {
        bloquear(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoAbrirInventario(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoClicarInventario(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoLevarDano(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoCausarDano(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoSerAlvo(EntityTargetLivingEntityEvent e) {
        if (e.getTarget() instanceof Player p) bloquear(p, e);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoTerFome(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p) bloquear(p, e);
    }
}
