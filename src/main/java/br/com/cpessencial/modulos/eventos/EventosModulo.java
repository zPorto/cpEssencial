package br.com.cpessencial.modulos.eventos;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Mensagens de eventos do servidor: entrada e saída por grupo (permissão), primeira entrada,
 * boas-vindas privadas, título e som. Também as mensagens de morte ({@link MensagensDeMorte}).
 * Editável pelo arquivo ou pelo comando /msgeventos.
 */
public final class EventosModulo extends Modulo {

    private static final List<String> TIPOS = List.of("entrada", "saida", "primeira-entrada");
    private final MensagensDeMorte mortes = new MensagensDeMorte(this);

    public EventosModulo(CpEssencial plugin) {
        super(plugin, "eventos", "Mensagens de Eventos");
    }

    /** /msgeventos ? (o comando principal do módulo já se chama assim). */
    @Override
    protected String nomeDaAjuda() {
        return "msgeventos";
    }

    CpEssencial plugin() {
        return plugin;
    }

    @Override
    protected void registrarComandos() {
        comando("eventos", Permissoes.EVENTOS_EDITAR, "<ver|definir|testar|ligar|desligar> [entrada|saida|primeira-entrada|mortes] [texto]", c -> {
            String acao = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            switch (acao) {
                case "ver" -> {
                    c.separador();
                    for (String t : TIPOS) {
                        c.msg("es-ver-linha", "tipo", t, "estado", Texto.fmt(bruto(ligado(t) ? "es-ligado" : "es-desligado")),
                                "texto", conf().getString(t + ".mensagem", ""));
                    }
                    c.msg("es-ver-linha", "tipo", "mortes", "estado", Texto.fmt(bruto(mortes.ligado() ? "es-ligado" : "es-desligado")),
                            "texto", bruto("es-mortes-resumo"));
                    c.separador();
                }
                case "testar" -> {
                    Player p = c.jogador();
                    if (c.arg(1) != null && c.arg(1).equalsIgnoreCase("mortes")) {
                        mortes.previa(p);
                        return;
                    }
                    c.separador();
                    for (String t : TIPOS) {
                        String tpl = formato(p, t);
                        if (!tpl.isEmpty()) p.sendMessage(Texto.componente(tpl, placeholders(p, tpl)));
                    }
                    enviarBoasVindas(p);
                    c.separador();
                }
                case "definir" -> {
                    String sintaxe = "definir <entrada|saida|primeira-entrada> <texto>";
                    String tipo = tipo(c.argObrigatorio(1, sintaxe));
                    String texto = c.resto(2);
                    if (texto.isBlank()) throw Falha.uso(sintaxe);
                    conf().set(tipo + ".mensagem", texto);
                    arquivo().salvar();
                    c.msg("es-definido", "tipo", tipo, "texto", texto);
                }
                case "ligar", "desligar" -> {
                    if ("mortes".equalsIgnoreCase(c.argObrigatorio(1, acao + " <entrada|saida|primeira-entrada|mortes>"))) {
                        conf().set("mortes.ativado", acao.equals("ligar"));
                        arquivo().salvar();
                        c.msg(acao.equals("ligar") ? "es-ligou" : "es-desligou", "tipo", "mortes");
                        return;
                    }
                    String tipo = tipo(c.argObrigatorio(1, acao + " <entrada|saida|primeira-entrada|mortes>"));
                    conf().set(tipo + ".ativado", acao.equals("ligar"));
                    arquivo().salvar();
                    c.msg(acao.equals("ligar") ? "es-ligou" : "es-desligou", "tipo", tipo);
                }
                default -> throw Falha.uso();
            }
        }, "msgeventos", "eventmsg").descricao("Configura as mensagens de entrada, saída e morte").sugestoes(c -> switch (c.digitando()) {
            case 0 -> List.of("ver", "definir", "testar", "ligar", "desligar");
            case 1 -> switch (c.arg(0).toLowerCase(Locale.ROOT)) {
                case "definir" -> TIPOS;
                case "ligar", "desligar" -> List.of("entrada", "saida", "primeira-entrada", "mortes");
                case "testar" -> List.of("mortes");
                default -> List.<String>of();
            };
            default -> List.of();
        });
    }

    private static String tipo(String s) {
        String t = s.toLowerCase(Locale.ROOT).replace("ç", "c").replace("í", "i");
        if (t.equals("primeira") || t.equals("primeira-vez")) t = "primeira-entrada";
        if (!TIPOS.contains(t)) throw Falha.msg("es-tipo-invalido", "tipo", s);
        return t;
    }

    private boolean ligado(String tipo) {
        return conf().getBoolean(tipo + ".ativado", true);
    }

    /**
     * Formato da mensagem para o jogador: o primeiro grupo (na ordem do arquivo) cuja permissão
     * o jogador tenha e que defina esse tipo; senão o formato geral.
     */
    private String formato(Player p, String tipo) {
        if (!ligado(tipo)) return "";
        ConfigurationSection grupos = conf().getConfigurationSection("grupos");
        if (grupos != null) {
            for (String g : grupos.getKeys(false)) {
                ConfigurationSection gs = grupos.getConfigurationSection(g);
                if (gs == null || !gs.isString(tipo)) continue;
                String perm = gs.getString("permissao", "");
                if (perm.isEmpty()) continue;
                // OPs passam em qualquer permissão não registrada; esta opção os exclui do grupo
                if (p.isOp() && gs.getBoolean("ignorar-ops", conf().getBoolean("ignorar-ops-nos-grupos", true))) continue;
                if (p.hasPermission(perm)) return gs.getString(tipo, "");
            }
        }
        return conf().getString(tipo + ".mensagem", "");
    }

    /** Quantos jogadores já entraram (lido do mundo uma vez; depois só soma os novatos). */
    private int unicos = -1;

    private int jogadoresUnicos(Player p) {
        if (unicos < 0) unicos = Bukkit.getOfflinePlayers().length;
        else if (!p.hasPlayedBefore()) unicos++;
        return unicos;
    }

    private Object[] placeholders(Player p, String... textos) {
        // {numero} percorre todos os jogadores que já entraram: só calcula se alguma mensagem usar
        boolean precisaNumero = false;
        for (String t : textos) if (t != null && t.contains("{numero}")) precisaNumero = true;
        return new Object[]{
                "jogador", p.getName(),
                "online", Bukkit.getOnlinePlayers().size(),
                "max", Bukkit.getMaxPlayers(),
                "numero", precisaNumero ? jogadoresUnicos(p) : 0
        };
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean primeira = !p.hasPlayedBefore();
        String tpl = formato(p, primeira && ligado("primeira-entrada") ? "primeira-entrada" : "entrada");
        if (primeira && tpl.isEmpty()) tpl = formato(p, "entrada");
        if (br.com.cpessencial.core.Invisivel.esta(p)) { // invisível (vanish): entra sem aviso
            e.joinMessage(null);
            enviarBoasVindas(p);
            return;
        }

        if (p.hasPermission(Permissoes.EVENTOS_SILENCIOSO) || tpl.isEmpty()) {
            if (conf().getBoolean("esconder-mensagem-padrao", true) || p.hasPermission(Permissoes.EVENTOS_SILENCIOSO)) {
                e.joinMessage(null);
            }
        } else {
            e.joinMessage(Texto.componente(tpl, placeholders(p, tpl)));
        }
        enviarBoasVindas(p);
    }

    /** Mensagem de morte (prioridade alta: substitui a do Minecraft depois dos outros plugins). */
    @EventHandler(priority = EventPriority.HIGH)
    public void aoMorrer(org.bukkit.event.entity.PlayerDeathEvent e) {
        mortes.aoMorrer(e);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void aoSair(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        mortes.saiu(p.getUniqueId());
        String tpl = formato(p, "saida");
        if (br.com.cpessencial.core.Invisivel.esta(p)) { // invisível (vanish): sai sem aviso
            e.quitMessage(null);
            return;
        }
        if (p.hasPermission(Permissoes.EVENTOS_SILENCIOSO) || tpl.isEmpty()) {
            if (conf().getBoolean("esconder-mensagem-padrao", true) || p.hasPermission(Permissoes.EVENTOS_SILENCIOSO)) {
                e.quitMessage(null);
            }
        } else {
            // o jogador ainda conta como online neste momento
            Object[] ph = placeholders(p, tpl);
            ph[3] = Bukkit.getOnlinePlayers().size() - 1;
            e.quitMessage(Texto.componente(tpl, ph));
        }
    }

    /** Mensagem privada, título e som enviados só para quem entrou. */
    private void enviarBoasVindas(Player p) {
        Object[] ph = placeholders(p, String.join("\n", conf().getStringList("boas-vindas.linhas")),
                conf().getString("titulo.titulo", ""), conf().getString("titulo.subtitulo", ""));
        if (conf().getBoolean("boas-vindas.ativado", true)) {
            List<String> linhas = conf().getStringList("boas-vindas.linhas");
            if (!linhas.isEmpty()) p.sendMessage(Texto.componente(String.join("\n", linhas), ph));
        }
        if (conf().getBoolean("titulo.ativado", true)) {
            Component t = Texto.componente(conf().getString("titulo.titulo", ""), ph);
            Component s = Texto.componente(conf().getString("titulo.subtitulo", ""), ph);
            p.showTitle(Title.title(t, s, Title.Times.times(
                    Duration.ofMillis(500), Duration.ofMillis(conf().getLong("titulo.duracao-segundos", 3) * 1000), Duration.ofMillis(800))));
        }
        String som = conf().getString("som", "");
        if (som != null && !som.isBlank()) p.playSound(p.getLocation(), som, 1f, 1f);
    }
}
