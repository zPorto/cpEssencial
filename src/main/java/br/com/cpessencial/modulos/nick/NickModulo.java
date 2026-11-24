package br.com.cpessencial.modulos.nick;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * /nick: apelido no chat e na lista do TAB, com cores, formatação e gradiente liberados por permissão,
 * regras de tamanho, caracteres e palavras proibidas, sem copiar o nome de outro jogador.
 * /nomereal descobre quem está por trás de um apelido e /nicks lista os apelidos de quem está online.
 */
public final class NickModulo extends Modulo {

    private static final Pattern TAG = Pattern.compile("<(/?)([!#]?[a-zA-Z0-9_#:-]+)(:[^>]*)?>");
    private static final Set<String> CORES = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "grey", "dark_gray", "dark_grey", "blue", "green", "aqua", "red", "light_purple", "yellow", "white", "color", "colour", "c");
    private static final Set<String> FORMATOS = Set.of("bold", "b", "italic", "i", "em", "underlined", "u", "strikethrough", "st",
            "obfuscated", "obf", "reset");
    private static final Set<String> GRADIENTES = Set.of("gradient", "rainbow", "transition");

    private ConfigArquivo dados;

    public NickModulo(CpEssencial plugin) {
        super(plugin, "nick", "Nick");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/nicks.yml", false);
        for (Player p : Bukkit.getOnlinePlayers()) aplicar(p);
    }

    @Override
    protected void aoDesativar() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.displayName(null);
            p.playerListName(null);
        }
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // módulo desligado
        dados.recarregar();
        for (Player p : Bukkit.getOnlinePlayers()) aplicar(p);
    }

    @Override
    protected void registrarComandos() {
        comando("nick", Permissoes.NICK, "<apelido|off> [jogador]", this::nick, "nick", "apelido", "nickname")
                .descricao("Muda o seu nome no chat e na lista do TAB")
                .parte(null, "<apelido|off>", "Muda o seu nome no chat e na lista do TAB (off = volta ao normal)")
                .parte(Permissoes.NICK_OUTROS, "<apelido|off> <jogador>", "Muda o apelido de outro jogador")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("off");
                    case 1 -> c.tem(Permissoes.NICK_OUTROS) ? c.jogadores() : List.of();
                    default -> List.of();
                });

        comando("nomereal", Permissoes.NICK_NOMEREAL, "<apelido>", c -> {
            String busca = Texto.limpo(c.argObrigatorio(0)).toLowerCase(Locale.ROOT);
            List<String> achados = new ArrayList<>();
            for (String k : dados.yaml().getKeys(false)) {
                String nick = semCor(dados.yaml().getString(k + ".nick", "")).toLowerCase(Locale.ROOT);
                if (!nick.isEmpty() && (nick.equals(busca) || nick.contains(busca))) {
                    achados.add(dados.yaml().getString(k + ".nick") + "<gray> → <white>" + dados.yaml().getString(k + ".nome", "?"));
                }
            }
            if (achados.isEmpty()) throw Falha.msg("nick-ninguem", "apelido", c.arg(0));
            for (String a : achados.subList(0, Math.min(10, achados.size()))) c.msg("nick-nomereal", "resultado", Texto.fmt(a));
        }, "nomereal", "realname")
                .descricao("Mostra o nome verdadeiro de quem usa um apelido")
                .sugestoes(c -> c.digitando() == 0 ? apelidosOnline() : List.of());

        comando("nicks", Permissoes.NICK_NOMEREAL, "", c -> {
            List<Player> com = Bukkit.getOnlinePlayers().stream().filter(p -> nick(p.getUniqueId()) != null)
                    .map(p -> (Player) p).toList();
            if (!(c.sender instanceof Player eu)) {
                if (com.isEmpty()) throw Falha.msg("nick-nenhum-online");
                for (Player p : com) c.msg("nick-nomereal", "resultado", Texto.fmt(nick(p.getUniqueId()) + "<gray> → <white>" + p.getName()));
                return;
            }
            int linhas = Menu.linhasPara(com.size());
            Menu m = new Menu(linhas, bruto("menu-nicks-titulo"), "n", com.size());
            List<Integer> slots = Menu.internos(linhas);
            for (int i = 0; i < com.size() && i < slots.size(); i++) {
                Player p = com.get(i);
                m.item(slots.get(i), Menu.cabeca(p, "{nick}", linhas("menu-nick-lore"), "nick", Texto.fmt(nick(p.getUniqueId())), "nome", p.getName()), e -> {
                    eu.closeInventory();
                    msg(eu, "nick-clique-tell", "nome", p.getName());
                });
            }
            if (com.isEmpty()) m.item(13, Menu.criar(org.bukkit.Material.NAME_TAG, bruto("menu-nicks-vazio")));
            m.moldura(org.bukkit.Material.GRAY_STAINED_GLASS_PANE);
            m.abrir(eu);
        }, "nicks", "apelidos")
                .descricao("Menu com os apelidos de quem está online e o nome real de cada um");
    }

    // ------------------------------------------------------------------ /nick

    private void nick(Ctx c) {
        String pedido = c.argObrigatorio(0);
        Player alvo;
        if (c.arg(1) != null) {
            c.permissao(Permissoes.NICK_OUTROS);
            alvo = c.online(1);
        } else {
            alvo = c.jogador();
            c.cooldown("nick");
        }
        boolean outro = alvo != c.sender;
        if (pedido.equalsIgnoreCase("off") || pedido.equalsIgnoreCase("remover") || pedido.equalsIgnoreCase(alvo.getName())) {
            definir(alvo, null);
            c.msg(outro ? "nick-removido-outro" : "nick-removido", "jogador", alvo.getName());
            if (outro) msg(alvo, "nick-removido");
            return;
        }

        // quem muda o de outro jogador usa as permissões de quem digitou
        String nick = filtrar(c.sender, Texto.legado(pedido));
        String limpo = semCor(nick);
        boolean livre = c.tem(Permissoes.NICK_LIVRE);
        validar(limpo, alvo, livre);
        definir(alvo, nick);
        if (!outro) c.marcarCooldown("nick");
        c.msg(outro ? "nick-definido-outro" : "nick-definido", "nick", Texto.fmt(exibicao(nick)), "jogador", alvo.getName());
        if (outro) msg(alvo, "nick-definido", "nick", Texto.fmt(exibicao(nick)));
    }

    private void validar(String limpo, Player alvo, boolean livre) {
        int min = conf().getInt("tamanho-minimo", 3);
        int max = conf().getInt("tamanho-maximo", 16);
        if (limpo.length() < min || limpo.length() > max) throw Falha.msg("nick-tamanho", "minimo", min, "maximo", max);
        if (livre) return;
        String regex = conf().getString("caracteres-permitidos", "[A-Za-z0-9_]+");
        if (!limpo.matches(regex)) throw Falha.msg("nick-caracteres");
        String baixo = limpo.toLowerCase(Locale.ROOT);
        for (String palavra : conf().getStringList("palavras-proibidas")) {
            if (!palavra.isBlank() && baixo.contains(palavra.toLowerCase(Locale.ROOT))) throw Falha.msg("nick-proibido");
        }
        if (conf().getBoolean("impedir-nome-de-outro-jogador", true)) {
            // o nome verdadeiro de outro jogador (online ou que já entrou)
            Player online = Bukkit.getPlayerExact(limpo);
            OfflinePlayer op = online != null ? online : Bukkit.getOfflinePlayerIfCached(limpo);
            if (op != null && !op.getUniqueId().equals(alvo.getUniqueId())) throw Falha.msg("nick-nome-de-outro", "nome", limpo);
        }
        if (conf().getBoolean("apelidos-unicos", true)) {
            for (String k : dados.yaml().getKeys(false)) {
                if (k.equals(alvo.getUniqueId().toString())) continue;
                if (semCor(dados.yaml().getString(k + ".nick", "")).equalsIgnoreCase(limpo)) throw Falha.msg("nick-em-uso");
            }
        }
    }

    // ------------------------------------------------------------------ aplicar

    private void definir(Player p, String nick) {
        String k = p.getUniqueId().toString();
        if (nick == null) {
            dados.yaml().set(k, null);
        } else {
            dados.yaml().set(k + ".nick", nick);
            dados.yaml().set(k + ".nome", p.getName());
        }
        dados.salvar();
        aplicar(p);
    }

    private String nick(UUID id) {
        return dados == null ? null : dados.yaml().getString(id + ".nick");
    }

    /** Texto do apelido como aparece (com o prefixo de apelido, ex.: "~"). */
    private String exibicao(String nick) {
        return conf().getString("prefixo-de-apelido", "") + "<reset>" + nick + "<reset>";
    }

    private void aplicar(Player p) {
        String nick = nick(p.getUniqueId());
        if (nick == null) {
            p.displayName(null);
            if (conf().getBoolean("mudar-na-lista-tab", true)) p.playerListName(null);
            return;
        }
        Component c = Texto.componente(exibicao(nick));
        p.displayName(c);
        if (conf().getBoolean("mudar-na-lista-tab", true)) p.playerListName(c);
        // guarda o nome atual (para /nomereal mesmo se o jogador mudou de nome na Mojang)
        if (!p.getName().equals(dados.yaml().getString(p.getUniqueId() + ".nome"))) {
            dados.yaml().set(p.getUniqueId() + ".nome", p.getName());
            dados.salvar();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoEntrar(PlayerJoinEvent e) {
        aplicar(e.getPlayer());
    }

    // ------------------------------------------------------------------ cores

    /** Tira as tags que quem digitou não pode usar (cores, formatação, gradiente) e qualquer tag "perigosa" (clique, hover...). */
    private String filtrar(org.bukkit.command.CommandSender s, String texto) {
        boolean cores = s.hasPermission(Permissoes.NICK_CORES);
        boolean formatos = s.hasPermission(Permissoes.NICK_FORMATACAO);
        boolean gradientes = s.hasPermission(Permissoes.NICK_GRADIENTE);
        Matcher m = TAG.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String nome = m.group(2).toLowerCase(Locale.ROOT);
            boolean ok;
            if (nome.startsWith("#") || CORES.contains(nome)) ok = cores;
            else if (FORMATOS.contains(nome)) ok = formatos;
            else if (GRADIENTES.contains(nome)) ok = gradientes;
            else ok = false;
            m.appendReplacement(sb, ok ? Matcher.quoteReplacement(m.group()) : "");
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String semCor(String s) {
        return Texto.limpo(s == null ? "" : s).trim();
    }

    private List<String> apelidosOnline() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String n = nick(p.getUniqueId());
            if (n != null) l.add(semCor(n));
        }
        return l;
    }
}
