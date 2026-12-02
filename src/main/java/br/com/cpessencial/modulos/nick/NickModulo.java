package br.com.cpessencial.modulos.nick;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Apelidos;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.LuckPermsPonte;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * /nick: apelido no chat e na lista do TAB: /nick [jogador] &lt;apelido|off&gt;, cores,
 * formatação, "mágico", hex e gradiente liberados por permissão (inclusive cor por cor), prefixo de apelido,
 * tamanho máximo (contando ou não as cores), caracteres seguros, lista de bloqueio (palavras e expressões
 * regulares), sem copiar o nome ou o apelido de outro jogador, "só mudar as cores do próprio nome", tag do
 * LuckPerms no nome, apelido escondido para quem está invisível (vanish) e os comandos aceitando o apelido no
 * lugar do nome (/tp Pedrinho).
 * /nomereal descobre quem está por trás de um apelido e /nicks lista os apelidos de quem está online.
 */
public final class NickModulo extends Modulo {

    private static final Pattern TAG = Pattern.compile("<(/?)([!#]?[a-zA-Z0-9_#:-]+)(:[^>]*)?>");
    private static final Set<String> CORES = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "grey", "dark_gray", "dark_grey", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");
    /** Formatos e o nome de cada um na permissão cpessencial.nick.formato.&lt;nome&gt;. */
    private static final java.util.Map<String, String> FORMATOS = java.util.Map.ofEntries(
            java.util.Map.entry("bold", "negrito"), java.util.Map.entry("b", "negrito"),
            java.util.Map.entry("italic", "italico"), java.util.Map.entry("i", "italico"), java.util.Map.entry("em", "italico"),
            java.util.Map.entry("underlined", "sublinhado"), java.util.Map.entry("u", "sublinhado"),
            java.util.Map.entry("strikethrough", "riscado"), java.util.Map.entry("st", "riscado"));
    private static final Set<String> MAGICO = Set.of("obfuscated", "obf");
    private static final Set<String> GRADIENTES = Set.of("gradient", "rainbow", "transition");

    private ConfigArquivo dados;
    /** Apelido de cada jogador (MiniMessage), para os placeholders: o PlaceholderAPI pode perguntar fora do tick. */
    private final java.util.Map<UUID, String> cache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer LEGADO_HEX =
            net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('§').hexColors()
                    .useUnusualXRepeatedCharacterHexFormat().build();
    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer LEGADO_E =
            net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('&').hexColors().build();
    /** Quem está com o apelido escondido por estar invisível (vanish). */
    private final Set<UUID> escondidos = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private IntegracaoTab tab;
    private br.com.cpessencial.core.Agenda.Tarefa tarefaVanish;
    /** O apelido como aparece no chat, de quem está com ele valendo agora (lido pelas threads de chat e de rede). */
    private final java.util.Map<UUID, Component> noChat = new java.util.concurrent.ConcurrentHashMap<>();

    public NickModulo(CpEssencial plugin) {
        super(plugin, "nick", "Nick");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/nicks.yml", false);
        tab = new IntegracaoTab(plugin);
        lerCache();
        br.com.cpessencial.core.PlaceholdersPapi.fonte("nick", this::placeholder);
        br.com.cpessencial.core.PlaceholdersPapi.fonte("tem_nick", this::placeholder);
        br.com.cpessencial.core.PlaceholdersPapi.fonte("nome_real", this::placeholder);
        ligarExtras();
        for (Player p : Bukkit.getOnlinePlayers()) aplicar(p);
    }

    @Override
    protected void aoDesativar() {
        Apelidos.definir(null, null);
        for (String k : List.of("nick", "tem_nick", "nome_real")) br.com.cpessencial.core.PlaceholdersPapi.remover(k);
        if (tarefaVanish != null) tarefaVanish.cancel();
        tarefaVanish = null;
        ApelidoNoChat.desligar();
        noChat.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.displayName(null);
            p.playerListName(null);
        }
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // módulo desligado
        dados.recarregar();
        lerCache();
        ligarExtras();
        for (Player p : Bukkit.getOnlinePlayers()) aplicar(p);
    }

    /** Apelido nos comandos/Tab e a conferência do vanish, conforme as opções. */
    private void ligarExtras() {
        Apelidos.definir(conf().getBoolean("apelido-nos-comandos", true) ? this::jogadorPeloApelido : null,
                conf().getBoolean("apelido-no-tab-dos-comandos", false) ? this::apelidosParaSugerir : null);
        if (tarefaVanish != null) tarefaVanish.cancel();
        tarefaVanish = null;
        // apelido em qualquer plugin de chat (os que usam o nome da conta e ignoram o apelido)
        if (conf().getBoolean("mudar-nome-no-chat", true) && conf().getBoolean("apelido-em-qualquer-chat", true)) {
            ApelidoNoChat.ligar(plugin.getLogger());
        } else {
            ApelidoNoChat.desligar();
        }
        // plugins de vanish não avisam quando alguém some: confere a cada 2 segundos (só quem tem apelido)
        if (conf().getBoolean("esconder-quando-invisivel", true)) {
            tarefaVanish = br.com.cpessencial.core.Agenda.repetir(plugin, () -> {
                if (cache.isEmpty()) return; // ninguém tem apelido
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (nick(p.getUniqueId()) != null && invisivel(p) != escondidos.contains(p.getUniqueId()))
                        br.com.cpessencial.core.Agenda.noJogador(plugin, p, () -> aplicar(p)); // na thread do jogador (Folia)
                }
            }, 40L, 40L);
        }
    }

    @Override
    protected void registrarComandos() {
        comando("nick", null, "[jogador] <apelido|off>", this::nick, "nick", "apelido", "nickname")
                .descricao("Muda o seu nome no chat e na lista do TAB")
                .parte(Permissoes.NICK, "<apelido|off>", "Muda o seu nome no chat e na lista do TAB (off = volta ao normal)")
                .parte(Permissoes.NICK_SO_CORES, "<seu nome com cores>", "Muda só as cores do seu próprio nome")
                .parte(Permissoes.NICK_OUTROS, "<jogador> <apelido|off>", "Muda o apelido de outro jogador")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> {
                        List<String> l = new ArrayList<>(List.of("off"));
                        if (c.tem(Permissoes.NICK_OUTROS)) l.addAll(c.jogadores());
                        yield l;
                    }
                    case 1 -> c.tem(Permissoes.NICK_OUTROS) ? List.of("off") : List.of();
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
            List<Integer> slots = Menu.posicoes(com.size(), linhas);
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
        // /nick [jogador] <apelido|off>; o jeito antigo (/nick <apelido> <jogador>) também vale
        Player alvo;
        String pedido;
        if (c.arg(1) != null) {
            c.permissao(Permissoes.NICK_OUTROS);
            Player primeiro = jogadorDoArgumento(c, 0);
            if (primeiro != null) {
                alvo = primeiro;
                pedido = c.resto(1);
            } else {
                alvo = c.online(1); // jeito antigo
                pedido = c.arg(0);
            }
        } else {
            pedido = c.argObrigatorio(0);
            alvo = c.jogador();
            if (!c.tem(Permissoes.NICK) && !c.tem(Permissoes.NICK_SO_CORES)) throw Falha.msg("sem-permissao");
            c.cooldown("nick");
        }
        boolean outro = alvo != c.sender;
        if (pedido.equalsIgnoreCase("off") || pedido.equalsIgnoreCase("remover") || pedido.equals(alvo.getName())) {
            definir(alvo, null);
            c.msg(outro ? "nick-removido-outro" : "nick-removido", "jogador", alvo.getName());
            if (outro) msg(alvo, "nick-removido");
            return;
        }

        // quem muda o de outro jogador usa as permissões de quem digitou
        String nick = filtrar(c.sender, Texto.legado(pedido));
        String limpo = semCor(nick);
        if (!outro && !c.tem(Permissoes.NICK)) {
            // só cpessencial.nick.so-cores: o texto tem que ser o próprio nome (maiúsculas tanto faz)
            if (!limpo.equalsIgnoreCase(alvo.getName())) throw Falha.msg("nick-so-cores", "nome", alvo.getName());
        }
        validar(c.sender, nick, limpo, alvo);
        definir(alvo, nick);
        if (!outro) c.marcarCooldown("nick");
        c.msg(outro ? "nick-definido-outro" : "nick-definido", "nick", Texto.fmt(exibicao(alvo, nick)), "jogador", alvo.getName());
        if (outro) msg(alvo, "nick-definido", "nick", Texto.fmt(exibicao(alvo, nick)));
    }

    /** O jogador do argumento i (pelo nome ou apelido), sem dar erro se não achar. */
    private static Player jogadorDoArgumento(Ctx c, int i) {
        try {
            return c.online(i);
        } catch (Falha f) {
            return null;
        }
    }

    private void validar(CommandSender s, String nick, String limpo, Player alvo) {
        boolean livre = s.hasPermission(Permissoes.NICK_LIVRE);
        int min = conf().getInt("tamanho-minimo", 3);
        int max = conf().getInt("tamanho-maximo", 16);
        // contando as cores: cada código conta (ex.: &a = 2)
        int tamanho = conf().getBoolean("contar-cores-no-tamanho", false)
                ? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('&').hexColors().build().serialize(Texto.componente(nick)).length()
                : limpo.length();
        if (limpo.length() < min || tamanho > max) throw Falha.msg("nick-tamanho", "minimo", min, "maximo", max);
        if (limpo.isBlank()) throw Falha.msg("nick-tamanho", "minimo", min, "maximo", max);
        if (!livre && !s.hasPermission(Permissoes.NICK_CARACTERES_LIVRES)) {
            String regex = conf().getString("caracteres-permitidos", "[A-Za-z0-9_]+");
            if (!limpo.matches(regex)) throw Falha.msg("nick-caracteres");
        }
        if (!livre && !s.hasPermission(Permissoes.NICK_IGNORAR_PROIBIDAS) && proibido(limpo)) throw Falha.msg("nick-proibido");
        if (livre) return;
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

    /** Lista de bloqueio: palavras (em qualquer parte do apelido) ou expressões regulares com "regex:" na frente. */
    private boolean proibido(String limpo) {
        String baixo = limpo.toLowerCase(Locale.ROOT);
        for (String item : conf().getStringList("palavras-proibidas")) {
            if (item == null || item.isBlank()) continue;
            if (item.regionMatches(true, 0, "regex:", 0, 6)) {
                try {
                    if (Pattern.compile(item.substring(6).trim(), Pattern.CASE_INSENSITIVE).matcher(limpo).find()) return true;
                } catch (PatternSyntaxException e) {
                    plugin.getLogger().warning("nick.yml > palavras-proibidas: expressão inválida " + item + " (ignorada).");
                }
            } else if (baixo.contains(item.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ aplicar

    private void definir(Player p, String nick) {
        String k = p.getUniqueId().toString();
        if (nick == null) {
            dados.yaml().set(k, null);
            cache.remove(p.getUniqueId());
        } else {
            dados.yaml().set(k + ".nick", nick);
            dados.yaml().set(k + ".nome", p.getName());
            cache.put(p.getUniqueId(), nick);
        }
        dados.salvar();
        aplicar(p);
    }

    private String nick(UUID id) {
        return cache.get(id);
    }

    private void lerCache() {
        cache.clear();
        for (String k : dados.yaml().getKeys(false)) {
            String n = dados.yaml().getString(k + ".nick");
            if (n == null) continue;
            try {
                cache.put(UUID.fromString(k), n);
            } catch (IllegalArgumentException ignorado) {
                // chave que não é um UUID
            }
        }
    }

    // ------------------------------------------------------------------ PlaceholderAPI

    /**
     * %cpessencial_nick%            o apelido como aparece (com o prefixo), ou o nome se não tiver apelido
     * %cpessencial_nick_sem_cor%    o mesmo, sem cores
     * %cpessencial_nick_hex%        com cores no formato &a / &#RRGGBB (para plugins que pedem esse formato)
     * %cpessencial_nick_minimessage% em MiniMessage (<red>...)
     * %cpessencial_tem_nick%        sim / nao
     * %cpessencial_nome_real%       o nome do jogador no Minecraft
     */
    private String placeholder(OfflinePlayer jogador, String params) {
        if (jogador == null) return "";
        String nome = jogador.getName() == null ? "" : jogador.getName();
        String nick = cache.get(jogador.getUniqueId());
        Player online = jogador.getPlayer();
        if (nick != null && online != null && conf().getBoolean("esconder-quando-invisivel", true) && escondidos.contains(online.getUniqueId())) nick = null;
        String mm = nick == null ? MM_ESCAPAR(nome) : exibicaoPlaceholder(online, nick);
        return switch (params) {
            case "nick" -> LEGADO_HEX.serialize(Texto.componente(mm));
            case "nick_sem_cor" -> nick == null ? nome : semCor(mm);
            case "nick_hex" -> LEGADO_E.serialize(Texto.componente(mm));
            case "nick_minimessage" -> mm;
            case "tem_nick" -> nick == null ? "nao" : "sim";
            case "nome_real" -> nome;
            default -> null;
        };
    }

    private String exibicaoPlaceholder(Player online, String nick) {
        boolean semPrefixo = online != null && online.hasPermission(Permissoes.NICK_SEM_PREFIXO);
        return (semPrefixo ? "" : conf().getString("prefixo-de-apelido", "")) + "<reset>" + nick + "<reset>";
    }

    private static String MM_ESCAPAR(String s) {
        return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(s);
    }

    /** Texto do apelido como aparece: prefixo de apelido (o "~"), a não ser para quem tem cpessencial.nick.sem-prefixo. */
    private String exibicao(Player p, String nick) {
        String prefixo = p.hasPermission(Permissoes.NICK_SEM_PREFIXO) ? "" : conf().getString("prefixo-de-apelido", "");
        return prefixo + "<reset>" + nick + "<reset>";
    }

    private void aplicar(Player p) {
        String nick = nick(p.getUniqueId());
        boolean esconder = nick != null && conf().getBoolean("esconder-quando-invisivel", true) && invisivel(p);
        if (esconder) escondidos.add(p.getUniqueId());
        else escondidos.remove(p.getUniqueId());
        boolean chat = conf().getBoolean("mudar-nome-no-chat", true);
        boolean tab = conf().getBoolean("mudar-na-lista-tab", true);
        Component nome;
        if (nick == null || esconder) {
            nome = conf().getBoolean("adicionar-tag-do-luckperms", false) ? comTag(p, Component.text(p.getName())) : null;
        } else {
            nome = Texto.componente(exibicao(p, nick));
            if (conf().getBoolean("adicionar-tag-do-luckperms", false)) nome = comTag(p, nome);
        }
        p.displayName(chat ? nome : null);
        // para os plugins de chat que usam o nome da conta: só o apelido (eles já põem a tag do cargo)
        if (chat && nick != null && !esconder) noChat.put(p.getUniqueId(), Texto.componente(exibicao(p, nick)));
        else noChat.remove(p.getUniqueId());
        if (tab) p.playerListName(nome);
        else p.playerListName(null);
        // o plugin TAB monta a lista por conta própria: o apelido vai pela API dele (o prefixo/sufixo do TAB ficam)
        if (tab && this.tab != null && conf().getBoolean("integrar-com-tab", true) && IntegracaoTab.presente()) {
            this.tab.definir(p, nick == null || esconder ? null : LEGADO_E.serialize(Texto.componente(exibicao(p, nick))));
        }
        // guarda o nome atual (para /nomereal mesmo se o jogador mudou de nome na Mojang)
        if (nick != null && !p.getName().equals(dados.yaml().getString(p.getUniqueId() + ".nome"))) {
            dados.yaml().set(p.getUniqueId() + ".nome", p.getName());
            dados.salvar();
        }
    }

    /** Prefixo + nome + sufixo do LuckPerms (opção adicionar-tag-do-luckperms; sem LuckPerms, só o nome). */
    private static Component comTag(Player p, Component nome) {
        String[] lp = LuckPermsPonte.prefixoESufixo(p.getUniqueId());
        if (lp == null) return nome;
        return Component.text().append(Texto.componente(Texto.legado(lp[0]))).append(nome).append(Texto.componente(Texto.legado(lp[1]))).build();
    }

    private static boolean invisivel(Player p) {
        return br.com.cpessencial.core.Invisivel.esta(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoEntrar(PlayerJoinEvent e) {
        aplicar(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void aoSair(PlayerQuitEvent e) {
        noChat.remove(e.getPlayer().getUniqueId());
        escondidos.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ apelido em qualquer plugin de chat
    // Anota o que quem tem apelido acabou de mandar; a linha do chat com essa mensagem sai com o apelido
    // (ApelidoNoChat). Antes e depois dos filtros, porque alguns plugins mudam a mensagem no caminho.

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoFalarAntes(AsyncPlayerChatEvent e) {
        falou(e.getPlayer(), e.getMessage());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void aoFalarDepois(AsyncPlayerChatEvent e) {
        falou(e.getPlayer(), e.getMessage());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoFalarPaper(io.papermc.paper.event.player.AsyncChatEvent e) {
        if (noChat.isEmpty()) return;
        falou(e.getPlayer(), net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message()));
    }

    /** Comandos de canal dos plugins de chat (ex.: /g oi, /l oi) e mensagens privadas (/msg Pedro oi). */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoComando(PlayerCommandPreprocessEvent e) {
        if (noChat.isEmpty() || !noChat.containsKey(e.getPlayer().getUniqueId())) return;
        String s = e.getMessage();
        int a = s.indexOf(' ');
        if (a < 0) return;
        String resto = s.substring(a + 1);
        falou(e.getPlayer(), resto);
        int b = resto.indexOf(' ');
        if (b > 0) falou(e.getPlayer(), resto.substring(b + 1));
    }

    private void falou(Player p, String mensagem) {
        if (noChat.isEmpty() || !ApelidoNoChat.ligado()) return;
        Component apelido = noChat.get(p.getUniqueId());
        if (apelido != null) ApelidoNoChat.falou(p.getName(), mensagem, apelido);
    }

    // ------------------------------------------------------------------ apelido nos comandos

    /** O jogador online com esse apelido (sem cores, maiúsculas tanto faz), ou null. */
    private Player jogadorPeloApelido(String apelido) {
        String busca = Texto.limpo(apelido).trim();
        if (busca.isEmpty() || dados == null) return null;
        for (Player p : Bukkit.getOnlinePlayers()) {
            String n = nick(p.getUniqueId());
            if (n != null && semCor(n).equalsIgnoreCase(busca)) return p;
        }
        return null;
    }

    /** Apelidos de quem está online e visível, para o Tab dos comandos. */
    private List<String> apelidosParaSugerir() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String n = nick(p.getUniqueId());
            if (n != null && !invisivel(p)) l.add(semCor(n));
        }
        return l;
    }

    // ------------------------------------------------------------------ cores

    /**
     * Tira as tags que quem digitou não pode usar e qualquer tag "perigosa" (clique, hover...). Cada tipo tem a sua permissão: cores (todas ou cor por cor), hex, formatação (toda ou uma por uma), mágico
     * (letras embaralhadas) e gradiente.
     */
    private String filtrar(CommandSender s, String texto) {
        Matcher m = TAG.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String nome = m.group(2).toLowerCase(Locale.ROOT);
            boolean ok;
            if (nome.startsWith("#")) ok = s.hasPermission(Permissoes.NICK_CORES) || s.hasPermission(Permissoes.NICK_HEX);
            else if (CORES.contains(nome)) {
                String cor = nome.replace("grey", "gray");
                ok = s.hasPermission(Permissoes.NICK_CORES) || s.hasPermission(Permissoes.NICK_COR + cor);
            } else if (nome.equals("color") || nome.equals("colour") || nome.equals("c")) {
                ok = s.hasPermission(Permissoes.NICK_CORES);
            } else if (FORMATOS.containsKey(nome)) {
                ok = s.hasPermission(Permissoes.NICK_FORMATACAO) || s.hasPermission(Permissoes.NICK_FORMATO + FORMATOS.get(nome));
            } else if (MAGICO.contains(nome)) ok = s.hasPermission(Permissoes.NICK_MAGICO);
            else if (nome.equals("reset")) ok = true;
            else if (GRADIENTES.contains(nome)) ok = s.hasPermission(Permissoes.NICK_GRADIENTE);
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
