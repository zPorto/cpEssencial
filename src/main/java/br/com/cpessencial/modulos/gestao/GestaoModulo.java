package br.com.cpessencial.modulos.gestao;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Invisivel;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import br.com.cpessencial.core.BloqueioChat;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.FixedMetadataValue;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestão: comandos da equipe para cuidar dos jogadores dentro do jogo. /vanish, /deus, /voar, /velocidade,
 * /modojogo, /silenciar e /dessilenciar, /visto, /info, /sudo, /anunciar, /expulsartodos, /perto, /posicao,
 * /apagarfogo, /queimar e /relampago.
 * <p>
 * Estados que valem entre reinícios (invisíveis, modo deus e silenciados) ficam em dados/gestao.yml. O chat dos
 * silenciados é barrado pelo {@link BloqueioChat} (vale com qualquer plugin de chat e nos comandos de canal): os
 * silenciados ficam num mapa seguro entre threads.
 */
public final class GestaoModulo extends Modulo {

    private ConfigArquivo dados;
    private final Set<UUID> invisiveis = ConcurrentHashMap.newKeySet();
    private final Set<UUID> deuses = ConcurrentHashMap.newKeySet();
    /** Silenciado -> até quando (0 = para sempre) e o motivo. */
    private final Map<UUID, Silencio> silenciados = new ConcurrentHashMap<>();
    private br.com.cpessencial.core.Agenda.Tarefa lembrete;
    private Translucido translucido;

    record Silencio(long ate, String motivo) {
        boolean acabou() {
            return ate > 0 && System.currentTimeMillis() >= ate;
        }
    }

    public GestaoModulo(CpEssencial plugin) {
        super(plugin, "gestao", "Gestão");
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/gestao.yml", false);
        translucido = new Translucido(plugin);
        invisiveis.clear();
        deuses.clear();
        silenciados.clear();
        for (String s : dados.yaml().getStringList("invisiveis")) uuid(s).ifPresent(invisiveis::add);
        for (String s : dados.yaml().getStringList("deuses")) uuid(s).ifPresent(deuses::add);
        ConfigurationSection sil = dados.yaml().getConfigurationSection("silenciados");
        if (sil != null) for (String k : sil.getKeys(false)) {
            uuid(k).ifPresent(id -> silenciados.put(id, new Silencio(sil.getLong(k + ".ate"), sil.getString(k + ".motivo", ""))));
        }
        translucido.limparSobras(invisiveis); // o servidor caiu com alguém invisível: o time ficou salvo no mundo
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (invisiveis.contains(p.getUniqueId())) aplicarVanish(p, true);
            esconderInvisiveisDe(p);
        }
        iniciarLembrete();
        lerComandosBloqueados();
        BloqueioChat.registrar(filtroSilenciados, BloqueioChat.ORDEM_SILENCIADOS);
    }

    @Override
    protected void aoDesativar() {
        BloqueioChat.remover(filtroSilenciados);
        if (lembrete != null) lembrete.cancel();
        lembrete = null;
        // ninguém fica escondido com o módulo desligado
        for (Player p : Bukkit.getOnlinePlayers()) if (invisiveis.contains(p.getUniqueId())) aplicarVanish(p, false);
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // desligado
        iniciarLembrete();
        lerComandosBloqueados();
    }

    /** Comandos que o silenciado não pode usar (lidos aqui: o filtro roda fora da thread do servidor). */
    private volatile Set<String> comandosBloqueados = Set.of();

    private void lerComandosBloqueados() {
        Set<String> s = new java.util.HashSet<>();
        for (String c : conf().getStringList("silenciar.comandos-bloqueados")) {
            String limpo = c.trim().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
            if (!limpo.isEmpty()) s.add(limpo);
        }
        comandosBloqueados = s;
    }

    private static java.util.Optional<UUID> uuid(String s) {
        try {
            return java.util.Optional.of(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return java.util.Optional.empty();
        }
    }

    private void salvar() {
        dados.yaml().set("invisiveis", invisiveis.stream().map(UUID::toString).toList());
        dados.yaml().set("deuses", deuses.stream().map(UUID::toString).toList());
        dados.yaml().set("silenciados", null);
        for (var e : silenciados.entrySet()) {
            dados.yaml().set("silenciados." + e.getKey() + ".ate", e.getValue().ate());
            dados.yaml().set("silenciados." + e.getKey() + ".motivo", e.getValue().motivo());
        }
        dados.salvar(); // gravado fora do tick (core/ConfigArquivo)
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        comando("vanish", Permissoes.GESTAO_VANISH, "[jogador]", this::vanish, "vanish", "v", "sumir", "invisivel")
                .descricao("Fica invisível para os jogadores (a equipe continua vendo)")
                .parte(null, "", "Liga/desliga o seu modo invisível")
                .parte(Permissoes.GESTAO_VANISH_OUTROS, "<jogador>", "Liga/desliga o modo invisível de outro jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.GESTAO_VANISH_OUTROS) ? c.jogadores() : List.of());
        comando("deus", Permissoes.GESTAO_DEUS, "[jogador]", c -> alternar(c, deuses, Permissoes.GESTAO_DEUS_OUTROS, "deus"), "deus", "god", "godmode")
                .descricao("Modo deus: não leva dano nem sente fome")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.GESTAO_DEUS_OUTROS) ? c.jogadores() : List.of());
        comando("voar", Permissoes.GESTAO_VOAR, "[jogador]", this::voar, "voar", "fly")
                .descricao("Liga/desliga o voo (no modo sobrevivência)")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.GESTAO_VOAR_OUTROS) ? c.jogadores() : List.of());
        comando("velocidade", Permissoes.GESTAO_VELOCIDADE, "<1-10|padrao> [voo|andar] [jogador]", this::velocidade, "velocidade", "speed")
                .descricao("Muda a velocidade de voo ou de andar")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("1", "2", "3", "5", "10", "padrao");
                    case 1 -> List.of("voo", "andar");
                    case 2 -> c.tem(Permissoes.GESTAO_VELOCIDADE_OUTROS) ? c.jogadores() : List.of();
                    default -> List.of();
                });
        comando("modojogo", Permissoes.GESTAO_MODOJOGO, "<criativo|sobrevivencia|aventura|espectador> [jogador]", this::modojogo, "modojogo", "modo")
                .descricao("Troca o modo de jogo (aceita também 0-3, c, s, a e sp)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("criativo", "sobrevivencia", "aventura", "espectador");
                    case 1 -> c.tem(Permissoes.GESTAO_MODOJOGO_OUTROS) ? c.jogadores() : List.of();
                    default -> List.of();
                });
        comando("silenciar", Permissoes.GESTAO_SILENCIAR, "<jogador> [tempo] [motivo]", this::silenciar, "silenciar", "mute", "mutar")
                .descricao("Impede o jogador de falar no chat (por um tempo ou para sempre)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> c.jogadores();
                    case 1 -> List.of("10m", "1h", "1d");
                    default -> List.of();
                });
        comando("dessilenciar", Permissoes.GESTAO_SILENCIAR, "<jogador>", this::dessilenciar, "dessilenciar", "unmute", "desmutar")
                .descricao("Deixa o jogador falar no chat de novo")
                .sugestoes(c -> c.digitando() == 0 ? silenciadosOnline() : List.of());
        comando("visto", Permissoes.GESTAO_VISTO, "<jogador>", this::visto, "visto", "seen")
                .descricao("Mostra quando o jogador foi visto pela última vez")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());
        comando("info", Permissoes.GESTAO_INFO, "<jogador>", this::info, "info", "whois")
                .descricao("Mostra tudo sobre um jogador online: vida, posição, modo, voo, invisível, silenciado...")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());
        comando("sudo", Permissoes.GESTAO_SUDO, "<jogador> <comando|c:mensagem>", this::sudo, "sudo")
                .descricao("Faz o jogador usar um comando (ou falar no chat, com c: na frente)")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());
        comando("anunciar", Permissoes.GESTAO_ANUNCIAR, "<mensagem>", c -> {
            String texto = c.resto(0);
            if (texto == null || texto.isBlank()) throw Falha.uso();
            anunciar("anuncio", null, "mensagem", Texto.fmt(Texto.legado(texto)), "autor", c.sender.getName());
        }, "anunciar", "broadcast", "bc")
                .descricao("Envia um anúncio para todo o servidor (aceita cores)");
        comando("expulsartodos", Permissoes.GESTAO_EXPULSAR_TODOS, "[motivo]", this::expulsarTodos, "expulsartodos", "kickall")
                .descricao("Tira do servidor todos os jogadores (menos você e a equipe com permissão)");
        comando("perto", Permissoes.GESTAO_PERTO, "[raio]", this::perto, "perto", "near")
                .descricao("Lista os jogadores perto de você, com a distância");
        comando("posicao", Permissoes.GESTAO_POSICAO, "[jogador]", this::posicao, "posicao", "getpos", "coords")
                .descricao("Mostra as coordenadas de um jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.GESTAO_POSICAO_OUTROS) ? c.jogadores() : List.of());
        comando("apagarfogo", Permissoes.GESTAO_APAGAR_FOGO, "[jogador]", c -> {
            Player alvo = c.alvoOuEu(0, Permissoes.GESTAO_APAGAR_FOGO_OUTROS);
            alvo.setFireTicks(0);
            c.msg("apagarfogo-feito", "jogador", alvo.getName());
        }, "apagarfogo", "ext", "extinguish")
                .descricao("Apaga o fogo de um jogador")
                .sugestoes(c -> c.digitando() == 0 && c.tem(Permissoes.GESTAO_APAGAR_FOGO_OUTROS) ? c.jogadores() : List.of());
        comando("queimar", Permissoes.GESTAO_QUEIMAR, "<jogador> [segundos]", c -> {
            Player alvo = c.online(0);
            int seg = c.arg(1) == null ? 5 : Math.clamp(c.inteiro(1), 1, 300);
            alvo.setFireTicks(seg * 20);
            c.msg("queimar-feito", "jogador", alvo.getName(), "segundos", seg);
        }, "queimar", "burn")
                .descricao("Põe fogo num jogador por alguns segundos")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());
        comando("relampago", Permissoes.GESTAO_RELAMPAGO, "[jogador]", c -> {
            Location l;
            String nome;
            if (c.arg(0) != null) {
                Player alvo = c.online(0);
                l = alvo.getLocation();
                nome = alvo.getName();
            } else {
                Player eu = c.jogador();
                var bloco = eu.getTargetBlockExact(Math.max(8, conf().getInt("relampago.distancia-maxima", 100)));
                if (bloco == null) throw Falha.msg("relampago-longe");
                l = bloco.getLocation().add(0.5, 1, 0.5);
                nome = "";
            }
            l.getWorld().strikeLightning(l);
            c.msg(nome.isEmpty() ? "relampago-feito-bloco" : "relampago-feito", "jogador", nome);
        }, "relampago", "smite", "raio")
                .descricao("Faz cair um raio num jogador (ou onde você está olhando)")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());
    }

    // ------------------------------------------------------------------ vanish

    private void vanish(Ctx c) {
        Player alvo = c.alvoOuEu(0, Permissoes.GESTAO_VANISH_OUTROS);
        boolean ligar = !invisiveis.contains(alvo.getUniqueId());
        if (ligar) invisiveis.add(alvo.getUniqueId());
        else invisiveis.remove(alvo.getUniqueId());
        aplicarVanish(alvo, ligar);
        salvar();
        boolean outro = alvo != c.sender;
        c.msg(outro ? (ligar ? "vanish-outro-ligado" : "vanish-outro-desligado") : (ligar ? "vanish-ligado" : "vanish-desligado"), "jogador", alvo.getName());
        if (outro) msg(alvo, ligar ? "vanish-ligado" : "vanish-desligado");
    }

    /** Esconde (ou mostra) o jogador para quem não tem cpessencial.gestao.vanish.ver, e marca o metadado "vanished". */
    private void aplicarVanish(Player p, boolean ligar) {
        if (ligar) p.setMetadata(Invisivel.METADADO, new FixedMetadataValue(plugin, true));
        else p.removeMetadata(Invisivel.METADADO, plugin);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            if (ligar && !o.hasPermission(Permissoes.GESTAO_VANISH_VER)) o.hidePlayer(plugin, p);
            else o.showPlayer(plugin, p);
        }
        // quem está invisível não é alvo de mobs (e não fica sendo perseguido)
        p.setCollidable(!ligar);
        // ele se vê translúcido (F5 e inventário): referência visual, além do aviso na hotbar
        if (translucido != null && (!ligar || conf().getBoolean("vanish.translucido", true))) translucido.aplicar(p, ligar);
    }

    /** Quem acabou de entrar não vê os invisíveis (a menos que tenha a permissão). */
    private void esconderInvisiveisDe(Player p) {
        if (p.hasPermission(Permissoes.GESTAO_VANISH_VER)) return;
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && invisiveis.contains(o.getUniqueId())) p.hidePlayer(plugin, o);
    }

    private void iniciarLembrete() {
        if (lembrete != null) lembrete.cancel();
        lembrete = null;
        if (!conf().getBoolean("vanish.lembrete-na-tela", true)) return;
        // a cada 2 segundos, só para quem está invisível (leve)
        lembrete = br.com.cpessencial.core.Agenda.repetir(plugin, () -> {
            if (invisiveis.isEmpty()) return;
            var texto = Texto.componente(bruto("vanish-lembrete"));
            for (UUID id : invisiveis) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendActionBar(texto);
            }
        }, 40L, 40L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean continua = invisiveis.contains(p.getUniqueId());
        if (continua && (!conf().getBoolean("vanish.continuar-ao-voltar", true) || !p.hasPermission(Permissoes.GESTAO_VANISH))) {
            invisiveis.remove(p.getUniqueId());
            continua = false;
            salvar();
        }
        if (continua) {
            aplicarVanish(p, true); // antes das mensagens de entrada: entra sem aviso
            // o TAB carrega o jogador alguns ticks depois de ele entrar: aplica o efeito translúcido de novo
            if (conf().getBoolean("vanish.translucido", true)) {
                br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
                    if (p.isOnline() && invisiveis.contains(p.getUniqueId())) translucido.aplicar(p, true);
                }, 40L);
            }
        }
        esconderInvisiveisDe(p);
        if (deuses.contains(p.getUniqueId()) && !p.hasPermission(Permissoes.GESTAO_DEUS)) {
            deuses.remove(p.getUniqueId());
            salvar();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        // o metadado é do jogador online; ao voltar, aoEntrar aplica de novo. Sai por último: os outros módulos
        // (mensagens de saída, Discord) ainda veem que ele estava invisível e não anunciam a saída.
        e.getPlayer().removeMetadata(Invisivel.METADADO, plugin);
        // não fica salvo invisível nem no time do vanish (ao voltar, aoEntrar aplica de novo)
        if (translucido != null && invisiveis.contains(e.getPlayer().getUniqueId())) translucido.aplicar(e.getPlayer(), false);
    }

    /** Ao renascer ou trocar de mundo, o jogo recria o jogador do lado dele: manda o efeito translúcido de novo. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void aoRenascer(org.bukkit.event.player.PlayerRespawnEvent e) {
        reenviarTranslucido(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoTrocarDeMundo(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        reenviarTranslucido(e.getPlayer());
    }

    private void reenviarTranslucido(Player p) {
        if (translucido == null || invisiveis.isEmpty() || !invisiveis.contains(p.getUniqueId())
                || !conf().getBoolean("vanish.translucido", true)) return;
        br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, p, () -> {
            if (p.isOnline() && invisiveis.contains(p.getUniqueId())) translucido.reenviar(p);
        }, 2L);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoPegarItem(EntityPickupItemEvent e) {
        if (!invisiveis.isEmpty() && e.getEntity() instanceof Player p && invisiveis.contains(p.getUniqueId()) && !conf().getBoolean("vanish.pegar-itens", false)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoMirar(EntityTargetEvent e) {
        if (!invisiveis.isEmpty() && e.getTarget() instanceof Player p && invisiveis.contains(p.getUniqueId())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ deus e voo

    private void alternar(Ctx c, Set<UUID> conjunto, String permOutros, String chave) {
        Player alvo = c.alvoOuEu(0, permOutros);
        boolean ligar = conjunto.add(alvo.getUniqueId());
        if (!ligar) conjunto.remove(alvo.getUniqueId());
        if (ligar) {
            alvo.setFireTicks(0);
            alvo.setFoodLevel(20);
        }
        salvar();
        boolean outro = alvo != c.sender;
        c.msg(chave + (outro ? "-outro" : "") + (ligar ? "-ligado" : "-desligado"), "jogador", alvo.getName());
        if (outro) msg(alvo, chave + (ligar ? "-ligado" : "-desligado"));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void aoLevarDano(EntityDamageEvent e) {
        if (!deuses.isEmpty() && e.getEntity() instanceof Player p && deuses.contains(p.getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoPerderFome(FoodLevelChangeEvent e) {
        if (!deuses.isEmpty() && e.getEntity() instanceof Player p && deuses.contains(p.getUniqueId()) && e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    private void voar(Ctx c) {
        Player alvo = c.alvoOuEu(0, Permissoes.GESTAO_VOAR_OUTROS);
        boolean ligar = !alvo.getAllowFlight();
        alvo.setAllowFlight(ligar);
        if (!ligar) alvo.setFlying(false);
        boolean outro = alvo != c.sender;
        c.msg("voar" + (outro ? "-outro" : "") + (ligar ? "-ligado" : "-desligado"), "jogador", alvo.getName());
        if (outro) msg(alvo, ligar ? "voar-ligado" : "voar-desligado");
    }

    private void velocidade(Ctx c) {
        String v = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        int max = Math.clamp(conf().getInt("velocidade.maxima", 10), 1, 10);
        String tipo = null;
        int idxJogador = 1;
        if (c.arg(1) != null && (c.arg(1).equalsIgnoreCase("voo") || c.arg(1).equalsIgnoreCase("andar")
                || c.arg(1).equalsIgnoreCase("fly") || c.arg(1).equalsIgnoreCase("walk"))) {
            tipo = c.arg(1).toLowerCase(Locale.ROOT).startsWith("v") || c.arg(1).equalsIgnoreCase("fly") ? "voo" : "andar";
            idxJogador = 2;
        }
        Player alvo = c.alvoOuEu(idxJogador, Permissoes.GESTAO_VELOCIDADE_OUTROS);
        if (tipo == null) tipo = alvo.isFlying() ? "voo" : "andar";
        float valor;
        if (v.equals("padrao") || v.equals("padrão") || v.equals("reset")) {
            valor = tipo.equals("voo") ? 0.1f : 0.2f;
        } else {
            int n;
            try {
                n = Integer.parseInt(v);
            } catch (NumberFormatException e) {
                throw Falha.msg("velocidade-invalida", "maximo", max);
            }
            if (n < 1 || n > max) throw Falha.msg("velocidade-invalida", "maximo", max);
            // 1 = normal; 10 = o máximo do Minecraft
            float base = tipo.equals("voo") ? 0.1f : 0.2f;
            valor = Math.min(1f, base + (1f - base) * (n - 1) / 9f);
        }
        if (tipo.equals("voo")) alvo.setFlySpeed(valor);
        else alvo.setWalkSpeed(valor);
        c.msg("velocidade-definida", "jogador", alvo.getName(), "tipo", Texto.fmt(bruto("tipo-" + tipo)), "valor", v);
    }

    private void modojogo(Ctx c) {
        GameMode modo = switch (c.argObrigatorio(0).toLowerCase(Locale.ROOT)) {
            case "criativo", "creative", "c", "1" -> GameMode.CREATIVE;
            case "sobrevivencia", "sobrevivência", "survival", "s", "0" -> GameMode.SURVIVAL;
            case "aventura", "adventure", "a", "2" -> GameMode.ADVENTURE;
            case "espectador", "spectator", "sp", "3" -> GameMode.SPECTATOR;
            default -> throw Falha.msg("modojogo-invalido");
        };
        Player alvo = c.alvoOuEu(1, Permissoes.GESTAO_MODOJOGO_OUTROS);
        alvo.setGameMode(modo);
        String nome = bruto("modo-" + modo.name().toLowerCase(Locale.ROOT));
        c.msg("modojogo-definido", "jogador", alvo.getName(), "modo", Texto.fmt(nome));
        if (alvo != c.sender) msg(alvo, "modojogo-seu", "modo", Texto.fmt(nome));
    }

    // ------------------------------------------------------------------ silenciar

    private void silenciar(Ctx c) {
        Player online = Bukkit.getPlayerExact(c.argObrigatorio(0));
        if (online == null) online = br.com.cpessencial.core.Apelidos.jogador(c.arg(0));
        OfflinePlayer alvo = online != null ? online : Bukkit.getOfflinePlayerIfCached(c.arg(0));
        if (alvo == null) throw Falha.msg("jogador-nunca-entrou", "jogador", c.arg(0));
        if (online != null && online.hasPermission(Permissoes.GESTAO_SILENCIAR_IMUNE)) throw Falha.msg("silenciar-imune", "jogador", alvo.getName());
        Duration d = c.arg(1) == null ? null : Tempo.ler(c.arg(1));
        int inicioMotivo = d == null ? 1 : 2;
        String motivo = c.resto(inicioMotivo);
        if (motivo == null || motivo.isBlank()) motivo = bruto("motivo-padrao");
        long ate = d == null ? 0 : System.currentTimeMillis() + d.toMillis();
        silenciados.put(alvo.getUniqueId(), new Silencio(ate, motivo));
        salvar();
        Object duracao = Texto.fmt(d == null ? bruto("duracao-para-sempre") : Texto.aplicar(bruto("duracao-por"), "tempo", Tempo.formatar(d.toSeconds())));
        c.msg("silenciar-feito", "jogador", alvo.getName(), "duracao", duracao, "motivo", motivo);
        if (online != null) msg(online, "silenciado", "duracao", duracao, "motivo", motivo);
    }

    private void dessilenciar(Ctx c) {
        String nome = c.argObrigatorio(0);
        Player online = Bukkit.getPlayerExact(nome);
        OfflinePlayer alvo = online != null ? online : Bukkit.getOfflinePlayerIfCached(nome);
        if (alvo == null || silenciados.remove(alvo.getUniqueId()) == null) throw Falha.msg("nao-silenciado", "jogador", nome);
        salvar();
        c.msg("dessilenciar-feito", "jogador", alvo.getName());
        if (online != null) msg(online, "dessilenciado");
    }

    private List<String> silenciadosOnline() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (silenciados.containsKey(p.getUniqueId())) l.add(p.getName());
        return l;
    }

    /** O jogador está silenciado agora? (o módulo Discord não repassa o chat de quem está silenciado). Qualquer thread. */
    public boolean silenciado(UUID id) {
        return !silenciados.isEmpty() && silencio(id) != null;
    }

    private Silencio silencio(UUID id) {
        Silencio s = silenciados.get(id);
        if (s != null && s.acabou()) {
            silenciados.remove(id);
            br.com.cpessencial.core.Agenda.tarefa(plugin, this::salvar);
            return null;
        }
        return s;
    }

    /**
     * Silenciados não falam no chat, nos comandos de canal (/g oi) nem nos comandos de silenciar.comandos-bloqueados
     * (/msg, /r...). Roda na thread do chat: só lê o mapa (seguro entre threads).
     */
    private final BloqueioChat.Filtro filtroSilenciados = (p, mensagem, comando) -> {
        if (silenciados.isEmpty()) return false;
        if (comando != null && !BloqueioChat.canal(comando) && !comandosBloqueados.contains(comando)) return false;
        Silencio s = silencio(p.getUniqueId());
        if (s == null) return false;
        avisarSilenciado(p, s);
        return true;
    };

    private void avisarSilenciado(Player p, Silencio s) {
        Object restante = Texto.fmt(s.ate() == 0 ? bruto("duracao-para-sempre")
                : Texto.aplicar(bruto("duracao-por"), "tempo", Tempo.formatar(Math.max(1, (s.ate() - System.currentTimeMillis()) / 1000))));
        msg(p, "silenciado-tentou", "duracao", restante, "motivo", s.motivo());
    }

    // ------------------------------------------------------------------ informações

    private void visto(Ctx c) {
        String nome = c.argObrigatorio(0);
        Player online = Bukkit.getPlayerExact(nome);
        if (online == null) online = br.com.cpessencial.core.Apelidos.jogador(nome);
        boolean ve = online != null && (!(c.sender instanceof Player eu) || eu.canSee(online) || eu.hasPermission(Permissoes.GESTAO_VANISH_VER));
        if (ve) {
            long desde = Math.max(0, (System.currentTimeMillis() - online.getLastLogin()) / 1000);
            c.msg("visto-online", "jogador", online.getName(), "tempo", Tempo.formatar(Math.max(1, desde)));
            return;
        }
        // sem consultar a Mojang: só quem o servidor já conhece (não trava o servidor)
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(nome);
        if (op == null || !op.hasPlayedBefore()) throw Falha.msg("jogador-nunca-entrou", "jogador", nome);
        long visto = op.getLastSeen() > 0 ? op.getLastSeen() : op.getLastPlayed();
        long seg = Math.max(1, (System.currentTimeMillis() - visto) / 1000);
        c.msg("visto-offline", "jogador", op.getName() == null ? nome : op.getName(), "tempo", Tempo.formatar(seg),
                "data", new SimpleDateFormat(conf().getString("formato-data", "dd/MM/yyyy HH:mm")).format(new Date(visto)));
    }

    private void info(Ctx c) {
        Player p = c.online(0);
        Location l = p.getLocation();
        boolean ip = c.tem(Permissoes.GESTAO_INFO_IP);
        Silencio s = silencio(p.getUniqueId());
        String sim = bruto("sim"), nao = bruto("nao");
        c.separador();
        c.msg("info", "jogador", p.getName(), "uuid", p.getUniqueId().toString(),
                "ip", ip && p.getAddress() != null ? p.getAddress().getAddress().getHostAddress() : bruto("escondido"),
                "modo", Texto.fmt(bruto("modo-" + p.getGameMode().name().toLowerCase(Locale.ROOT))),
                "vida", String.format(Locale.ROOT, "%.1f", p.getHealth()), "fome", p.getFoodLevel(), "nivel", p.getLevel(),
                "mundo", l.getWorld().getName(), "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ(),
                "voo", p.getAllowFlight() ? sim : nao, "deus", deuses.contains(p.getUniqueId()) ? sim : nao,
                "vanish", invisiveis.contains(p.getUniqueId()) ? sim : nao, "silenciado", s != null ? sim : nao,
                "ping", p.getPing(),
                "primeira", new SimpleDateFormat(conf().getString("formato-data", "dd/MM/yyyy HH:mm")).format(new Date(p.getFirstPlayed())));
        c.separador();
    }

    private void posicao(Ctx c) {
        Player alvo = c.alvoOuEu(0, Permissoes.GESTAO_POSICAO_OUTROS);
        Location l = alvo.getLocation();
        c.msg("posicao", "jogador", alvo.getName(), "mundo", l.getWorld().getName(), "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ(),
                "yaw", Math.round(l.getYaw()), "pitch", Math.round(l.getPitch()));
    }

    private void perto(Ctx c) {
        Player eu = c.jogador();
        int max = Math.max(1, conf().getInt("perto.raio-maximo", 500));
        int raio = c.arg(0) == null ? Math.max(1, conf().getInt("perto.raio-padrao", 100)) : c.inteiro(0);
        if (raio > max && !c.tem(Permissoes.GESTAO_PERTO_SEM_LIMITE)) throw Falha.msg("perto-raio-grande", "maximo", max);
        List<Object[]> l = new ArrayList<>();
        double r2 = (double) raio * raio;
        for (Player o : eu.getWorld().getPlayers()) { // só o mundo dele: rápido
            if (o == eu || !eu.canSee(o)) continue;
            double d2 = o.getLocation().distanceSquared(eu.getLocation());
            if (d2 <= r2) l.add(new Object[]{o.getName(), Math.sqrt(d2)});
        }
        if (l.isEmpty()) throw Falha.msg("perto-ninguem", "raio", raio);
        l.sort((a, b) -> Double.compare((double) a[1], (double) b[1]));
        c.separador();
        c.msg("perto-cabecalho", "raio", raio, "quantidade", l.size());
        for (Object[] o : l) c.msg("perto-linha", "jogador", o[0], "distancia", Math.round((double) o[1]));
        c.separador();
    }

    // ------------------------------------------------------------------ sudo e expulsar todos

    private void sudo(Ctx c) {
        Player alvo = c.online(0);
        String acao = c.resto(1);
        if (acao == null || acao.isBlank()) throw Falha.uso();
        if (alvo.hasPermission(Permissoes.GESTAO_SUDO_IMUNE) && alvo != c.sender) throw Falha.msg("sudo-imune", "jogador", alvo.getName());
        if (acao.regionMatches(true, 0, "c:", 0, 2)) {
            String texto = acao.substring(2).trim();
            alvo.chat(texto);
            c.msg("sudo-chat", "jogador", alvo.getName(), "mensagem", texto);
        } else {
            String cmd = acao.startsWith("/") ? acao.substring(1) : acao;
            alvo.performCommand(cmd);
            c.msg("sudo-comando", "jogador", alvo.getName(), "comando", cmd);
        }
    }

    private void expulsarTodos(Ctx c) {
        String motivo = c.resto(0);
        if (motivo == null || motivo.isBlank()) motivo = bruto("motivo-padrao");
        var tela = Texto.componente(bruto("expulsartodos-tela"), "motivo", motivo, "autor", c.sender.getName());
        int n = 0;
        for (Player p : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (p == c.sender || p.hasPermission(Permissoes.GESTAO_EXPULSAR_TODOS_IMUNE)) continue;
            p.kick(tela);
            n++;
        }
        c.msg("expulsartodos-feito", "quantidade", n);
    }
}
