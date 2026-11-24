package br.com.cpessencial.modulos.aliases;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.server.ServerLoadEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Aliases (atalhos) para QUALQUER comando do servidor: do Minecraft, do Paper ou de outros plugins.
 * Ex.: /gm 1 -> /gamemode creative.
 *
 * Como funciona:
 * - O alias é executado reescrevendo o comando digitado antes de o servidor processá-lo
 *   (funciona na hora, inclusive para aliases criados pelo /aliases criar).
 * - Na inicialização ele também é registrado como comando, para o Tab completar os argumentos
 *   do comando de destino e o chat não mostrar o comando em vermelho.
 * - Se o nome já existir no servidor (Minecraft, Paper ou outro plugin), o alias fica desativado
 *   e é avisado, a não ser que tenha "sobrescrever: true".
 */
public final class AliasesModulo extends Modulo {

    /** Um alias. comandos = um ou mais comandos executados (sem a /). */
    record Alias(String nome, List<String> comandos, String descricao, String permissao, boolean sobrescrever,
                 Map<String, String> trocarPrimeiro) {

        String destino() {
            return comandos.isEmpty() ? "" : comandos.getFirst();
        }
    }

    enum Estado { ATIVO, CONFLITO, SOBRESCREVENDO }

    record Situacao(Estado estado, Set<String> donos) {}

    private final Map<String, Alias> aliases = new LinkedHashMap<>();
    private final Map<String, Situacao> situacoes = new LinkedHashMap<>();
    private final Set<String> registradosComoComando = new HashSet<>();
    private final RegistroComandos registro = new RegistroComandos();
    private boolean servidorCarregado;

    public AliasesModulo(CpEssencial plugin) {
        super(plugin, "aliases", "Aliases");
    }

    // ------------------------------------------------------------------ carregar

    @Override
    protected void aoAtivar() {
        carregar();
    }

    @Override
    protected void aoRecarregar() {
        carregar();
        if (servidorCarregado) atualizarSituacoes(true);
    }

    private void carregar() {
        aliases.clear();
        ConfigurationSection s = conf().getConfigurationSection("aliases");
        if (s == null) return;
        for (String chave : s.getKeys(false)) {
            String nome = chave.toLowerCase(Locale.ROOT).replace("/", "");
            Alias a = ler(nome, s, chave);
            if (a != null && !a.comandos().isEmpty()) aliases.put(nome, a);
        }
    }

    /** Aceita a forma curta (gm: "gamemode {args}"), lista de comandos, ou a forma completa (seção). */
    private static Alias ler(String nome, ConfigurationSection s, String chave) {
        if (s.isString(chave)) return new Alias(nome, List.of(limpar(s.getString(chave))), "", "", false, Map.of());
        if (s.isList(chave)) return new Alias(nome, s.getStringList(chave).stream().map(AliasesModulo::limpar).toList(), "", "", false, Map.of());
        ConfigurationSection a = s.getConfigurationSection(chave);
        if (a == null) return null;
        List<String> cmds = a.isList("comando") ? a.getStringList("comando") : List.of(a.getString("comando", ""));
        Map<String, String> trocar = new LinkedHashMap<>();
        ConfigurationSection t = a.getConfigurationSection("trocar-primeiro-argumento");
        if (t != null) for (String k : t.getKeys(false)) trocar.put(k.toLowerCase(Locale.ROOT), t.getString(k, k));
        return new Alias(nome, cmds.stream().map(AliasesModulo::limpar).filter(c -> !c.isEmpty()).toList(),
                a.getString("descricao", ""), a.getString("permissao", ""), a.getBoolean("sobrescrever", false), trocar);
    }

    private static String limpar(String c) {
        String t = c == null ? "" : c.trim();
        return t.startsWith("/") ? t.substring(1) : t;
    }

    // ------------------------------------------------------------------ situação (conflitos)

    /** Quem mais usa esse nome no servidor (vazio = livre). Ignora o próprio registro do alias. */
    Set<String> donosExternos(String nome) {
        Set<String> donos = new TreeSet<>();
        RegistroComandos.Info info = registro.info(nome);
        if (info != null) donos.addAll(info.donos());
        if (registradosComoComando.contains(nome)) donos.remove(plugin.getName()); // é o nosso próprio alias
        if (plugin.rotulosUsados().contains(nome)) donos.add(plugin.getName());    // comando de verdade do cpEssencial
        if (info != null && donos.isEmpty() && !registradosComoComando.contains(nome)) donos.add("desconhecido");
        return donos;
    }

    private void atualizarSituacoes(boolean avisar) {
        registro.invalidar();
        situacoes.clear();
        for (Alias a : aliases.values()) {
            Set<String> donos = donosExternos(a.nome());
            Estado e = donos.isEmpty() ? Estado.ATIVO : a.sobrescrever() ? Estado.SOBRESCREVENDO : Estado.CONFLITO;
            situacoes.put(a.nome(), new Situacao(e, donos));
            if (avisar && e == Estado.CONFLITO) {
                plugin.getLogger().warning("Alias /" + a.nome() + " desativado: o nome já é usado por " + String.join(", ", donos)
                        + ". Use 'sobrescrever: true' no aliases.yml (ou /aliases forcar " + a.nome() + ") para substituir.");
            }
        }
    }

    Situacao situacao(String nome) {
        if (!servidorCarregado) {
            // antes do servidor terminar de carregar ainda não dá para saber de todos os plugins
            Alias a = aliases.get(nome);
            return new Situacao(a != null && a.sobrescrever() ? Estado.SOBRESCREVENDO : Estado.ATIVO, Set.of());
        }
        Situacao s = situacoes.get(nome);
        if (s == null) {
            atualizarSituacoes(false);
            s = situacoes.getOrDefault(nome, new Situacao(Estado.ATIVO, Set.of()));
        }
        return s;
    }

    @EventHandler
    public void aoCarregarServidor(ServerLoadEvent e) {
        servidorCarregado = true;
        atualizarSituacoes(true);
    }

    // ------------------------------------------------------------------ execução

    /** Monta os comandos finais (sem a /). Placeholders: {args}, {1}..{9}, {jogador}. */
    static List<String> expandir(Alias a, String[] args, CommandSender s) {
        String[] arg = args.clone();
        if (arg.length > 0 && !a.trocarPrimeiro().isEmpty()) {
            String troca = a.trocarPrimeiro().get(arg[0].toLowerCase(Locale.ROOT));
            if (troca != null) arg[0] = troca;
        }
        List<String> r = new ArrayList<>();
        for (String modelo : a.comandos()) {
            boolean usaArgs = modelo.contains("{args}") || modelo.matches(".*\\{[1-9]}.*");
            String t = modelo.replace("{jogador}", s.getName());
            for (int i = 9; i >= 1; i--) t = t.replace("{" + i + "}", i <= arg.length ? arg[i - 1] : "");
            t = t.replace("{args}", String.join(" ", arg));
            if (!usaArgs && arg.length > 0) t = t + " " + String.join(" ", arg);
            r.add(t.trim().replaceAll("\\s+", " "));
        }
        return r;
    }

    /** Alias que deve agir para este nome agora (null = não é alias, ou está desativado por conflito). */
    private Alias ativo(String nome) {
        Alias a = aliases.get(nome);
        if (a == null || situacao(nome).estado() == Estado.CONFLITO) return null;
        return a;
    }

    private boolean podeUsar(CommandSender s, Alias a) {
        return a.permissao().isEmpty() || s.hasPermission(a.permissao());
    }

    /** Reescreve o comando do jogador antes de o servidor processá-lo. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoDigitar(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage();
        if (msg.length() < 2 || msg.charAt(0) != '/') return;
        String[] partes = msg.substring(1).trim().split("\\s+");
        String nome = partes[0].toLowerCase(Locale.ROOT);
        if (nome.startsWith(plugin.getName().toLowerCase(Locale.ROOT) + ":")) nome = nome.substring(nome.indexOf(':') + 1);
        Alias a = ativo(nome);
        if (a == null) return;
        if (!podeUsar(e.getPlayer(), a)) {
            e.setCancelled(true);
            msg(e.getPlayer(), "sem-permissao");
            return;
        }
        List<String> cmds = expandir(a, Arrays.copyOfRange(partes, 1, partes.length), e.getPlayer());
        if (cmds.size() == 1) {
            e.setMessage("/" + cmds.getFirst()); // o servidor segue normalmente com o comando de destino
            return;
        }
        e.setCancelled(true); // vários comandos: executa um por um
        for (String c : cmds) e.getPlayer().performCommand(c);
    }

    /** Mesmo para o console e blocos de comando. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoDigitarConsole(ServerCommandEvent e) {
        String[] partes = e.getCommand().trim().replaceFirst("^/", "").split("\\s+");
        if (partes.length == 0 || partes[0].isEmpty()) return;
        Alias a = ativo(partes[0].toLowerCase(Locale.ROOT));
        if (a == null || !podeUsar(e.getSender(), a)) return;
        List<String> cmds = expandir(a, Arrays.copyOfRange(partes, 1, partes.length), e.getSender());
        if (cmds.size() == 1) {
            e.setCommand(cmds.getFirst());
            return;
        }
        e.setCancelled(true);
        for (String c : cmds) Bukkit.dispatchCommand(e.getSender(), c);
    }

    // ------------------------------------------------------------------ registro (Tab e reconhecimento)

    @Override
    public void registrarExtras(Commands reg) {
        registro.definirDispatcher(reg.getDispatcher());
        registradosComoComando.clear();
        for (Alias a : aliases.values()) {
            boolean jaExiste = reg.getDispatcher().getRoot().getChild(a.nome()) != null;
            if (jaExiste && !a.sobrescrever()) continue; // não toma o lugar de comando de outro plugin
            try {
                reg.register(a.nome(), a.descricao().isEmpty() ? "Alias para /" + a.destino() : a.descricao(), List.of(), new ComandoAlias(a));
                registradosComoComando.add(a.nome());
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Não foi possível registrar o alias /" + a.nome() + ": " + ex.getMessage());
            }
        }
    }

    /** O alias como comando: executa o destino e completa com o Tab do comando de destino. */
    private final class ComandoAlias implements BasicCommand {
        private final String nome;

        ComandoAlias(Alias a) {
            this.nome = a.nome();
        }

        @Override
        public void execute(CommandSourceStack fonte, String[] args) {
            CommandSender s = fonte.getSender();
            Alias a = aliases.get(nome);
            if (a == null) {
                msg(s, "alias-removido-reinicie", "nome", nome);
                return;
            }
            if (!podeUsar(s, a)) {
                msg(s, "sem-permissao");
                return;
            }
            for (String c : expandir(a, args, s)) Bukkit.dispatchCommand(s, c);
        }

        @Override
        public Collection<String> suggest(CommandSourceStack fonte, String[] args) {
            Alias a = aliases.get(nome);
            if (a == null || a.comandos().size() != 1 || !podeUsar(fonte.getSender(), a)) return List.of();
            if (args.length == 0) args = new String[]{""};
            // monta a linha do comando de destino SEM trocar argumentos (o jogador ainda está digitando)
            String modelo = a.destino();
            String juntos = String.join(" ", args);
            String linha;
            if (modelo.contains("{args}")) linha = modelo.replace("{args}", juntos);
            else if (modelo.matches(".*\\{[1-9]}.*")) return List.of();
            else linha = modelo + " " + juntos;
            linha = linha.replace("{jogador}", fonte.getSender().getName());
            try {
                List<String> r = Bukkit.getCommandMap().tabComplete(fonte.getSender(), linha);
                return r == null ? List.of() : r;
            } catch (RuntimeException ex) {
                return List.of();
            }
        }

        @Override
        public String permission() {
            Alias a = aliases.get(nome);
            return a == null || a.permissao().isEmpty() ? null : a.permissao();
        }
    }

    // ------------------------------------------------------------------ /aliases

    @Override
    protected void registrarComandos() {
        comando("aliases", Permissoes.ALIASES_GERENCIAR, "[lista|criar|remover|forcar|verificar|info] [nome] [comando]", c -> {
            String acao = c.arg(0) == null ? "lista" : c.arg(0).toLowerCase(Locale.ROOT);
            switch (acao) {
                case "lista", "listar" -> listar(c);
                case "criar", "add" -> criar(c);
                case "remover", "apagar" -> remover(c);
                case "forcar", "forçar", "sobrescrever" -> forcar(c);
                case "verificar", "checar" -> verificar(c);
                case "info", "nativos" -> info(c);
                default -> throw Falha.uso();
            }
        }, "aliases", "atalhos").descricao("Cria e gerencia atalhos para qualquer comando do servidor")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("lista", "criar", "remover", "forcar", "verificar", "info");
                    case 1 -> switch (c.arg(0).toLowerCase(Locale.ROOT)) {
                        case "remover", "forcar" -> new ArrayList<>(aliases.keySet());
                        case "info" -> nomesConhecidos();
                        default -> List.of();
                    };
                    case 2 -> switch (c.arg(0).toLowerCase(Locale.ROOT)) {
                        case "criar" -> nomesConhecidos();
                        case "forcar" -> List.of("sim", "nao");
                        default -> List.of();
                    };
                    default -> List.of();
                });
    }

    private List<String> nomesConhecidos() {
        List<String> l = new ArrayList<>();
        for (String n : registro.analisar().keySet()) if (!registradosComoComando.contains(n)) l.add(n);
        l.sort(null);
        return l;
    }

    private Texto.Formatado estadoTexto(Situacao s) {
        return Texto.fmt(bruto(switch (s.estado()) {
            case ATIVO -> "estado-ativo";
            case CONFLITO -> "estado-conflito";
            case SOBRESCREVENDO -> "estado-sobrescrevendo";
        }));
    }

    private Texto.Formatado detalhe(String nome, Situacao s) {
        String chave = switch (s.estado()) {
            case ATIVO -> "detalhe-ativo";
            case CONFLITO -> "detalhe-conflito";
            case SOBRESCREVENDO -> "detalhe-sobrescrevendo";
        };
        return Texto.fmt(Texto.aplicar(bruto(chave), "nome", nome, "donos", String.join(", ", s.donos())));
    }

    private void listar(Ctx c) {
        if (aliases.isEmpty()) throw Falha.msg("aliases-vazio");
        c.msg("aliases-cabecalho", "quantidade", aliases.size());
        for (Alias a : aliases.values()) {
            Situacao s = situacao(a.nome());
            c.msg("aliases-linha", "nome", a.nome(), "destino", a.destino() + (a.comandos().size() > 1 ? " (+" + (a.comandos().size() - 1) + ")" : ""),
                    "comandos", "/" + String.join("  /", a.comandos()), "descricao", a.descricao().isEmpty() ? "-" : a.descricao(),
                    "permissao", a.permissao().isEmpty() ? Texto.limpo(bruto("texto-sem-permissao-extra")) : a.permissao(),
                    "estado", estadoTexto(s), "detalhe", detalhe(a.nome(), s));
        }
        c.msg("aliases-rodape");
    }

    private void criar(Ctx c) {
        String nome = c.argObrigatorio(1, "criar <nome> <comando>").toLowerCase(Locale.ROOT).replace("/", "");
        if (!nome.matches("[a-z0-9_.\\-]{1,32}")) throw Falha.msg("alias-nome-invalido", "nome", nome);
        if (aliases.containsKey(nome)) throw Falha.msg("alias-ja-existe", "nome", nome);
        String destino = limpar(c.resto(2));
        if (destino.isEmpty()) throw Falha.uso("criar <nome> <comando>");
        if (destino.split("\\s+")[0].equalsIgnoreCase(nome)) throw Falha.msg("alias-circular", "nome", nome);

        conf().set("aliases." + nome + ".comando", destino);
        arquivo().salvar();
        aliases.put(nome, new Alias(nome, List.of(destino), "", "", false, Map.of()));
        situacoes.remove(nome);

        Situacao s = situacao(nome);
        if (s.estado() == Estado.CONFLITO) c.msg("alias-criado-conflito", "nome", nome, "destino", destino, "donos", String.join(", ", s.donos()));
        else c.msg("alias-criado", "nome", nome, "destino", destino);
    }

    private void remover(Ctx c) {
        String nome = c.argObrigatorio(1, "remover <nome>").toLowerCase(Locale.ROOT).replace("/", "");
        if (aliases.remove(nome) == null) throw Falha.msg("alias-nao-existe", "nome", nome);
        conf().set("aliases." + nome, null);
        arquivo().salvar();
        situacoes.remove(nome);
        c.msg("alias-removido", "nome", nome);
    }

    private void forcar(Ctx c) {
        String nome = c.argObrigatorio(1, "forcar <nome> [sim|nao]").toLowerCase(Locale.ROOT).replace("/", "");
        Alias a = aliases.get(nome);
        if (a == null) throw Falha.msg("alias-nao-existe", "nome", nome);
        boolean sim = c.arg(2) == null || c.arg(2).equalsIgnoreCase("sim") || c.arg(2).equalsIgnoreCase("true");
        // se estava na forma curta, converte para a forma completa para guardar a opção
        conf().set("aliases." + nome, null);
        conf().set("aliases." + nome + ".comando", a.comandos().size() == 1 ? a.destino() : a.comandos());
        if (!a.descricao().isEmpty()) conf().set("aliases." + nome + ".descricao", a.descricao());
        if (!a.permissao().isEmpty()) conf().set("aliases." + nome + ".permissao", a.permissao());
        conf().set("aliases." + nome + ".sobrescrever", sim);
        if (!a.trocarPrimeiro().isEmpty()) conf().set("aliases." + nome + ".trocar-primeiro-argumento", a.trocarPrimeiro());
        arquivo().salvar();
        aliases.put(nome, new Alias(nome, a.comandos(), a.descricao(), a.permissao(), sim, a.trocarPrimeiro()));
        situacoes.remove(nome);
        c.msg(sim ? "alias-forcado" : "alias-nao-forcado", "nome", nome);
    }

    private void verificar(Ctx c) {
        String nome = c.argObrigatorio(1, "verificar <nome>").toLowerCase(Locale.ROOT).replace("/", "");
        registro.invalidar();
        Alias nosso = aliases.get(nome);
        if (nosso != null) {
            Situacao s = situacao(nome);
            c.msg("verificar-nosso", "nome", nome, "destino", nosso.destino(), "estado", estadoTexto(s), "detalhe", detalhe(nome, s));
            return;
        }
        Set<String> donos = donosExternos(nome);
        if (donos.isEmpty()) {
            c.msg("verificar-livre", "nome", nome);
            return;
        }
        RegistroComandos.Info info = registro.info(nome);
        String de = info != null && info.aliasDe() != null ? Texto.aplicar(bruto("verificar-alias-de"), "principal", info.aliasDe()) : "";
        c.msg("verificar-usado", "nome", nome, "donos", String.join(", ", donos), "alias", Texto.fmt(de));
    }

    private void info(Ctx c) {
        String nome = c.argObrigatorio(1, "info <comando>").toLowerCase(Locale.ROOT).replace("/", "");
        registro.invalidar();
        RegistroComandos.Info info = registro.info(nome);
        if (info == null) throw Falha.msg("info-nao-existe", "comando", nome);
        String principal = registro.principal(nome);
        RegistroComandos.Info infoPrincipal = registro.info(principal);
        Set<String> donos = infoPrincipal != null && !infoPrincipal.donos().isEmpty() ? infoPrincipal.donos() : info.donos();

        List<String> nativos = new ArrayList<>(registro.nomesDe(principal));
        nativos.removeAll(registradosComoComando);
        List<String> nossos = new ArrayList<>();
        for (Alias a : aliases.values()) {
            String alvo = a.destino().split("\\s+")[0].toLowerCase(Locale.ROOT);
            if (alvo.contains(":")) alvo = alvo.substring(alvo.indexOf(':') + 1);
            if (registro.principal(alvo).equals(principal)) nossos.add(a.nome());
        }
        c.msg("info-cabecalho", "comando", principal, "donos", donos.isEmpty() ? "?" : String.join(", ", donos));
        if (!principal.equals(nome)) c.msg("info-alias-de", "comando", nome, "principal", principal);
        c.msg("info-nativos", "nomes", nativos.isEmpty() ? "-" : "/" + String.join("  /", nativos));
        c.msg("info-nossos", "nomes", nossos.isEmpty() ? "-" : "/" + String.join("  /", nossos));
    }
}
