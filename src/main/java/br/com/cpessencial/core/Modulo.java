package br.com.cpessencial.core;

import br.com.cpessencial.CpEssencial;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base de todo módulo. Cada módulo tem um arquivo em plugins/cpEssencial/modulos/&lt;id&gt;.yml com 3 seções:
 * <ul>
 *   <li>comandos: nomes/apelidos de cada comando (lista vazia = comando desligado)</li>
 *   <li>configuracoes: opções do módulo</li>
 *   <li>(as mensagens ficam em idiomas/&lt;idioma&gt;.yml, na seção do módulo)</li>
 * </ul>
 */
public abstract class Modulo implements Listener {

    protected final CpEssencial plugin;
    private final String id;
    private final String nome;
    private final ConfigArquivo arquivo;
    private final List<Comando> comandos = new ArrayList<>();
    private boolean ativo;

    protected Modulo(CpEssencial plugin, String id, String nome) {
        this.plugin = plugin;
        this.id = id;
        this.nome = nome;
        this.arquivo = new ConfigArquivo(plugin, "modulos/" + id + ".yml");
        // arquivo de uma versão antiga do plugin: ganha as opções novas e a versão atual (core/VersaoArquivos)
        VersaoArquivos.atualizar(plugin, "modulos/" + id + ".yml");
        // a lista de comandos do módulo (/<modulo> ?) tem nome fixo: some o comandos.ajuda de versões antigas
        VersaoArquivos.tirarNomeDaAjuda(plugin, "modulos/" + id + ".yml");
        arquivo.recarregar();
        textosDasOpcoes();
    }

    /**
     * Textos que o jogador vê mas ficam nas opções (telas de ban, menus, mensagens de entrada...): o padrão
     * deles vem do idioma (idiomas/<idioma>.yml > opcoes.<modulo>). Se o dono do servidor escrever o texto
     * no .yml do módulo, vale o dele; senão, vale o do idioma escolhido.
     */
    private void textosDasOpcoes() {
        ConfigurationSection lang = Idioma.secaoAtual("opcoes." + id);
        if (lang == null) return;
        YamlConfiguration y = arquivo.yaml();
        org.bukkit.configuration.Configuration pad = y.getDefaults();
        if (pad == null) {
            pad = new YamlConfiguration();
            y.setDefaults(pad);
        }
        for (String k : lang.getKeys(true)) {
            if (lang.isConfigurationSection(k)) continue;
            pad.set("configuracoes." + k, lang.get(k));
            // também na memória: quem lê com um valor reserva (getString(caminho, "")) não enxerga os padrões
            if (!y.contains("configuracoes." + k, true)) arquivo.colocarNaMemoria("configuracoes." + k, lang.get(k));
            // a explicação (comentário do arquivo de idioma) vai junto: configurador e documentação mostram
            List<String> com = lang.getComments(k);
            if (com.isEmpty() && lang.getDefaultSection() != null) com = lang.getDefaultSection().getComments(k);
            if (!com.isEmpty() && pad instanceof YamlConfiguration yc) yc.setComments("configuracoes." + k, com);
        }
    }

    /** Texto de várias linhas do idioma (ex.: a lore de um item de menu), uma linha por item da lista. */
    public List<String> linhas(String chave) {
        String t = bruto(chave);
        return t.isEmpty() ? List.of() : List.of(t.split("\n", -1));
    }

    // ------------------------------------------------------------------ ciclo de vida

    public final void ativar() {
        aoAtivar();
        garantirComandos();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        ativo = true;
    }

    public final void desativar() {
        if (!ativo) return;
        aoDesativar();
        HandlerList.unregisterAll(this);
        ativo = false;
    }

    public final void recarregar() {
        arquivo.recarregar();
        textosDasOpcoes();
        aoRecarregar();
    }

    protected abstract void registrarComandos();

    /**
     * Para módulos que registram comandos com nomes definidos pelo usuário (ex.: aliases).
     * Chamado depois dos comandos normais, a cada registro de comandos do servidor.
     */
    public void registrarExtras(io.papermc.paper.command.brigadier.Commands registro) {}

    /** Monta a lista de comandos (também usada pela documentação, mesmo com o módulo desligado). */
    public final void garantirComandos() {
        if (comandos.isEmpty()) registrarComandos();
    }

    /** Caminho do arquivo de configuração do módulo, relativo à pasta do plugin. */
    public String caminhoArquivo() {
        return "modulos/" + id + ".yml";
    }

    protected void aoAtivar() {}

    protected void aoDesativar() {}

    protected void aoRecarregar() {}

    // ------------------------------------------------------------------ acesso

    public String id() {
        return id;
    }

    /** Nome do módulo no idioma escolhido (idiomas/<idioma>.yml > modulos.<id>). */
    public String nome() {
        return Idioma.t("modulos." + id, nome);
    }

    /** Categoria do módulo (Jogador, Mundo, Moderação, Servidor), usada para organizar as listas. */
    public Categoria categoria() {
        return Categoria.de(id);
    }

    public boolean ativo() {
        return ativo;
    }

    public List<Comando> comandos() {
        return Collections.unmodifiableList(comandos);
    }

    public ConfigArquivo arquivo() {
        return arquivo;
    }

    public YamlConfiguration yaml() {
        return arquivo.yaml();
    }

    /** Seção "configuracoes" do arquivo do módulo. */
    public ConfigurationSection conf() {
        ConfigurationSection s = arquivo.yaml().getConfigurationSection("configuracoes");
        return s != null ? s : arquivo.yaml().createSection("configuracoes");
    }

    /** Cria um comando deste módulo. Os apelidos passados aqui são usados só se o .yml não tiver a chave. */
    protected Comando comando(String id, String permissao, String uso, Comando.Executor executor, String... apelidosPadrao) {
        Comando c = new Comando(this, id, permissao, uso, List.of(apelidosPadrao), executor);
        comandos.add(c);
        return c;
    }

    /** Apelidos configurados para um comando (primeiro = nome principal). */
    public List<String> apelidos(Comando c) {
        if (c == ajuda) return c.apelidosPadrao(); // a lista de comandos do módulo não muda de nome
        String caminho = "comandos." + c.id();
        if (!arquivo.yaml().contains(caminho)) return c.apelidosPadrao();
        List<String> lista = new ArrayList<>();
        for (String s : arquivo.yaml().getStringList(caminho)) {
            String limpo = s.trim().toLowerCase().replace("/", "");
            if (!limpo.isEmpty() && !lista.contains(limpo)) lista.add(limpo);
        }
        return lista;
    }

    // ------------------------------------------------------------------ ajuda (/<modulo> ?)

    private Comando ajuda;

    /**
     * Nome da lista de comandos do módulo (/<nome> ?). É fixo (não aparece nos .yml nem no configurador): todo
     * módulo tem a sua. O padrão é o id do módulo; quem tem um comando com o mesmo nome escolhe outro.
     */
    protected String nomeDaAjuda() {
        return id;
    }

    /** Comando automático de ajuda do módulo (/<modulo> ?, também /cpessencial <modulo>). Não entra na lista comandos(). */
    public Comando comandoAjuda() {
        if (ajuda == null) {
            ajuda = new Comando(this, "ajuda", null, "[?]", List.of(nomeDaAjuda()), c -> mostrarAjuda(c.sender))
                    .descricao("Lista os comandos do módulo " + nome)
                    .sugestoes(c -> c.digitando() == 0 ? List.of("?") : List.of());
        }
        return ajuda;
    }

    /**
     * Placeholders de cada comando deste módulo que o jogador pode usar (uma entrada por linha da
     * mensagem "ajuda-linha"). Usado pelo /&lt;modulo&gt; ? e pelo /cpessencial comandos.
     */
    public List<Object[]> linhasAjuda(CommandSender s) {
        List<Object[]> linhas = new ArrayList<>();
        for (Comando c : comandos) {
            List<String> ap = apelidos(c);
            if (ap.isEmpty()) continue;
            if (c.permission() != null && !s.hasPermission(c.permission())) continue;
            if (plugin.ocultoNaLista(s, ap)) continue;
            // comandos com partes (ex.: /tutorial cena só para admins) viram uma linha por parte permitida
            for (Comando.Parte p : c.partesPara(s)) {
                // menor pacote de permissões (pacotes.yml) que já libera; {grupo} é o nome antigo do placeholder
                String pacote = p.permissao() == null ? Idioma.t("geral.texto-todos", "todos") : plugin.grupos().nome(plugin.grupos().minimo(p.permissao()));
                linhas.add(new Object[]{"comando", ap.getFirst(), "uso", Texto.uso(p.uso()), "descricao", p.descricao(),
                        "apelidos", ap.size() > 1 ? "/" + String.join(", /", ap.subList(1, ap.size())) : Idioma.t("geral.texto-nenhum", "nenhum"),
                        "permissao", p.permissao() == null ? Idioma.t("geral.texto-sem-permissao", "nenhuma (liberado para todos)") : p.permissao(),
                        "pacote", pacote, "grupo", pacote,
                        "modulo", nome});
            }
        }
        return linhas;
    }

    /** Quantos comandos diferentes há nas linhas de linhasAjuda (um comando com várias formas de uso conta uma vez). */
    public static int comandosDistintos(List<Object[]> linhas) {
        return (int) linhas.stream().map(l -> l[1]).distinct().count();
    }

    /** Lista os comandos deste módulo que o jogador pode usar. */
    public void mostrarAjuda(CommandSender s) {
        mostrarAjuda(s, 1);
    }

    /**
     * /&lt;modulo&gt; ? [página]: tudo de uma vez se couber no chat aberto (lista-de-comandos.linhas-do-chat);
     * senão em páginas, com botões [« Anterior] [Próxima »].
     */
    public void mostrarAjuda(CommandSender s, int pagina) {
        List<Object[]> linhas = linhasAjuda(s);
        if (linhas.isEmpty()) {
            msg(s, "ajuda-vazio", "modulo", nome);
            return;
        }
        // cabeçalho, linha vazia, lista, linha vazia, [troca de página, linha vazia], dica e rodapé
        int fixas = linhasDe("ajuda-cabecalho") + linhasDe("ajuda-rodape") + 2;
        int limite = limiteChat();
        int porPagina = fixas + linhas.size() <= limite ? linhas.size() : Math.max(3, limite - fixas - LINHAS_DA_NAVEGACAO);
        int paginas = (linhas.size() + porPagina - 1) / porPagina;
        if (pagina < 1 || pagina > paginas) {
            msg(s, "comandos-pagina-invalida", "paginas", paginas);
            return;
        }
        msg(s, "ajuda-cabecalho", "modulo", nome, "quantidade", linhas.size());
        linhaVazia(s);
        for (int i = (pagina - 1) * porPagina; i < Math.min(linhas.size(), pagina * porPagina); i++) msg(s, "ajuda-linha", linhas.get(i));
        String ajuda = plugin.comandoAjuda(this);
        if (paginas > 1 && ajuda != null) navegacao(s, pagina, paginas, ajuda + " ");
        linhaVazia(s);
        msg(s, "ajuda-rodape", "modulo", nome);
    }

    /** Linhas que a troca de página ocupa no chat: uma vazia antes e a dos botões. */
    public static final int LINHAS_DA_NAVEGACAO = 2;

    /** Uma linha vazia no chat: isola a lista da troca de página e das dicas (não polui o chat). */
    public void linhaVazia(CommandSender para) {
        para.sendMessage(net.kyori.adventure.text.Component.empty());
    }

    /** Quantas linhas uma mensagem ocupa no chat. */
    public int linhasDe(String chave) {
        String t = bruto(chave);
        return t.isEmpty() ? 0 : t.split("\n", -1).length;
    }

    /** Quantas linhas cabem no chat aberto (tecla T): config.yml > lista-de-comandos.linhas-do-chat (padrão 20). */
    public int limiteChat() {
        return Math.max(8, plugin.configPrincipal().yaml().getInt("lista-de-comandos.linhas-do-chat", 20));
    }

    /**
     * Linha "[« Anterior]  Página X de Y  [Próxima »]", com uma linha vazia antes (separada da lista);
     * base = comando sem o número (ex.: "/cpe comandos "). Ocupa {@link #LINHAS_DA_NAVEGACAO} linhas.
     */
    public void navegacao(CommandSender s, int pagina, int paginas, String base) {
        linhaVazia(s);
        Object anterior = pagina > 1 ? Texto.fmt(bruto("comandos-botao-anterior").replace("{comando}", base + (pagina - 1)))
                : Texto.fmt(bruto("comandos-botao-anterior-off"));
        Object proxima = pagina < paginas ? Texto.fmt(bruto("comandos-botao-proxima").replace("{comando}", base + (pagina + 1)))
                : Texto.fmt(bruto("comandos-botao-proxima-off"));
        msg(s, "comandos-paginas", "pagina", pagina, "paginas", paginas, "anterior", anterior, "proxima", proxima);
    }

    // ------------------------------------------------------------------ mensagens

    /**
     * Texto bruto de uma mensagem, no idioma escolhido (idiomas/&lt;idioma&gt;.yml): procura na seção do
     * módulo e depois na seção "geral".
     */
    public String bruto(String chave) {
        String t = plugin.idioma().texto(id, chave);
        return t == null ? "<red>[cpEssencial] Mensagem não encontrada: " + id + "." + chave : t;
    }

    public void msg(CommandSender para, String chave, Object... kv) {
        String t = bruto(chave);
        if (t.isEmpty()) return;
        para.sendMessage(Texto.componente(t, kv));
    }

    /**
     * Linha que separa do resto do chat um bloco de várias mensagens (listas, informações, prévias): vai antes e
     * depois do bloco. O texto fica no idioma (interface.geral.separador; vazio = sem linha).
     */
    public void separador(CommandSender para) {
        msg(para, "separador");
    }

    /** Envia para todos os jogadores (ou só quem tem a permissão, se não for nula) e para o console. */
    public void anunciar(String chave, String permissao, Object... kv) {
        String t = bruto(chave);
        if (t.isEmpty()) return;
        var comp = Texto.componente(t, kv);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (permissao == null || p.hasPermission(permissao)) p.sendMessage(comp);
        }
        Bukkit.getConsoleSender().sendMessage(comp);
        var gancho = aoAnunciar;
        if (gancho != null) gancho.accept(comp, permissao != null);
    }

    /**
     * Recebe os anúncios do plugin (punições, cadeia, /anunciar...): o texto e se é só para a equipe (com permissão).
     * Usado pelo módulo Discord; null = ninguém escutando. Só repassa: quem usa não deve travar o tick.
     */
    public static volatile java.util.function.BiConsumer<net.kyori.adventure.text.Component, Boolean> aoAnunciar;

    /**
     * Recebe as mensagens de morte próprias do plugin (módulo Eventos), que substituem a do Minecraft: quem morreu e
     * a mensagem mostrada a todos. Usado pelo módulo Discord; null = ninguém escutando.
     */
    public static volatile java.util.function.BiConsumer<Player, net.kyori.adventure.text.Component> aoMorrer;

    // ------------------------------------------------------------------ cooldown

    /** Lança Falha se o jogador estiver em cooldown para a chave (configuracoes.cooldowns.&lt;chave&gt;). */
    public void verificarCooldown(CommandSender s, String chave) {
        if (!(s instanceof Player p) || p.hasPermission(Permissoes.BYPASS_COOLDOWN)) return;
        long r = plugin.cooldowns().restante(id + ":" + chave, p.getUniqueId());
        if (r > 0) throw Falha.msg("em-cooldown", "tempo", Tempo.formatar(r));
    }

    public void marcarCooldown(CommandSender s, String chave) {
        if (!(s instanceof Player p) || p.hasPermission(Permissoes.BYPASS_COOLDOWN)) return;
        plugin.cooldowns().marcar(id + ":" + chave, p.getUniqueId(), conf().getLong("cooldowns." + chave, 0));
    }
}
