package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Categoria;
import br.com.cpessencial.core.Comando;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Idioma;
import br.com.cpessencial.core.GrupoDef;
import br.com.cpessencial.core.GruposPermissao;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Comando principal /cpessencial. Não pode ser desligado.
 * "comandos" lista só o que cada um pode usar (quem pode usar: config.yml > lista-de-comandos); o resto exige cpessencial.admin.
 */
public final class NucleoModulo extends Modulo {

    public NucleoModulo(CpEssencial plugin) {
        super(plugin, "nucleo", "Geral");
    }

    @Override
    protected void aoAtivar() {
        prepararMenu(100L);
    }

    /** /cpe recarregar: os textos podem ter mudado, então o menu de comandos é montado de novo. */
    @Override
    protected void aoRecarregar() {
        ComandosMenu.limparCache();
        prepararMenu(40L);
    }

    private br.com.cpessencial.core.Agenda.Tarefa preparando;

    /**
     * Monta os itens do menu de comandos como um admin os vê, um módulo por tick (cada um leva menos de 1 ms): o
     * primeiro /cpe comandos do dia abre sem montar ~20 itens de uma vez.
     */
    private void prepararMenu(long atraso) {
        if (preparando != null) preparando.cancel();
        preparando = null;
        if (!usarMenu() || !plugin.isEnabled()) return;
        List<java.util.Iterator<Modulo>> fila = new ArrayList<>(1);
        preparando = br.com.cpessencial.core.Agenda.repetir(plugin, () -> {
            if (fila.isEmpty()) fila.add(modulosAtivos().iterator());
            if (!fila.getFirst().hasNext()) {
                if (preparando != null) preparando.cancel();
                preparando = null;
                return;
            }
            Modulo m = fila.getFirst().next();
            long t = System.nanoTime();
            List<Object[]> linhas = m.linhasAjuda(org.bukkit.Bukkit.getConsoleSender());
            if (!linhas.isEmpty()) ComandosMenu.preparar(m, linhas);
            if (br.com.cpessencial.core.Medidor.LIGADO) br.com.cpessencial.core.Medidor.registrar("preparar menu " + m.id(), System.nanoTime() - t);
        }, atraso, 1L);
    }

    @Override
    protected void registrarComandos() {
        comando("cpessencial", null, "[comandos|recarregar|modulos|pacotes|versao] [modulo] [pagina]", c -> {
            String a = c.arg(0) == null ? "sobre" : c.arg(0).toLowerCase(Locale.ROOT);
            switch (a) {
                case "comandos", "ajuda" -> {
                    if (!podeListar(c.sender)) throw Falha.msg("comandos-bloqueado");
                    // /cpessencial comandos [modulo] [página]   ou   /cpessencial comandos [página]
                    String a1 = c.arg(1), a2 = c.arg(2);
                    if (a1 != null && a1.matches("\\d+")) listarComandos(c.sender, null, Integer.parseInt(a1));
                    else listarComandos(c.sender, a1, a2 != null && a2.matches("\\d+") ? Integer.parseInt(a2) : 1);
                }
                case "recarregar", "reload", "rl" -> {
                    c.permissao(Permissoes.ADMIN);
                    // aos poucos (alguns ticks): o servidor não trava; o aviso sai quando terminar
                    plugin.recarregarAosPoucos(() -> c.msg("recarregado"));
                }
                case "pacotes", "grupos" -> {
                    c.permissao(Permissoes.ADMIN);
                    listarGrupos(c.sender);
                }
                case "modulos", "módulos" -> {
                    c.permissao(Permissoes.ADMIN);
                    c.separador();
                    c.msg("modulos-cabecalho");
                    String cpe = "/" + nomeCurto() + " ";
                    for (Modulo m : plugin.modulos()) {
                        if (m == this) continue;
                        String t = bruto(m.ativo() ? "modulo-ligado" : "modulo-desligado");
                        if (t.isEmpty()) continue;
                        Component linha = Texto.componente(t, "modulo", m.nome(), "id", m.id(), "comandos", m.comandos().size());
                        // módulo ligado: clicar mostra a lista de comandos dele (/cpe <modulo>)
                        if (m.ativo()) linha = linha.clickEvent(ClickEvent.runCommand(cpe + m.id()))
                                .hoverEvent(HoverEvent.showText(Texto.componente(bruto("modulo-clique"), "modulo", m.nome(), "comando", cpe + m.id())));
                        c.sender.sendMessage(linha);
                    }
                    c.separador();
                }
                case "banco", "database", "db" -> {
                    c.permissao(Permissoes.ADMIN);
                    var b = br.com.cpessencial.core.Banco.atual();
                    boolean ligado = plugin.configPrincipal().yaml().getBoolean("banco-de-dados.ligado", false);
                    if (b != null) c.msg("banco-conectado", "tipo", b.tipo().name().toLowerCase(Locale.ROOT), "quantidade", b.quantidade());
                    else c.msg(ligado ? "banco-falhou" : "banco-desligado");
                }
                case "paginas", "páginas", "painel", "site" -> {
                    c.permissao(Permissoes.ADMIN);
                    // /cpe paginas abrir <configurador|documentacao>: o que os botões clicáveis executam
                    if ("abrir".equalsIgnoreCase(c.arg(1))) abrirPagina(c.sender, Pagina.de(c.arg(2)));
                    else mostrarPaginas(c.sender, Pagina.de(c.arg(1)));
                }
                case "configurador", "configurator", "documentacao", "documentação", "docs" -> {
                    c.permissao(Permissoes.ADMIN);
                    mostrarPaginas(c.sender, Pagina.de(a));
                }
                case "sobre", "versao", "versão", "info" -> sobre(c.sender);
                default -> {
                    // /cpessencial <modulo> [página]: a lista de comandos do módulo (o mesmo que /<modulo> ?)
                    Modulo m = moduloPorNome(c.arg(0));
                    if (m == null) throw Falha.uso();
                    if (!m.ativo()) throw Falha.msg("modulo-nao-encontrado", "modulo", c.arg(0));
                    String p = c.arg(1);
                    m.mostrarAjuda(c.sender, p != null && p.matches("\\d{1,4}") ? Integer.parseInt(p) : 1);
                }
            }
        }, "cpessencial", "cpe", "essencial").descricao("Mostra a versão do plugin e os argumentos que você pode usar")
                .parte(null, "", "Mostra a versão do plugin e os argumentos que você pode usar")
                .parte(null, "comandos [modulo] [pagina]", "Lista os comandos que você pode usar")
                .parte(Permissoes.ADMIN, "recarregar", "Recarrega as configurações do plugin")
                .parte(Permissoes.ADMIN, "<modulos|pacotes>", "Mostra os módulos ou os pacotes de permissões")
                // no fim: as traduções das partes são pela posição (arquivos de idioma antigos continuam certos)
                .parte(null, "<modulo> [pagina]", "Lista os comandos de um módulo")
                .parte(Permissoes.ADMIN, "banco", "Mostra se o banco de dados está conectado")
                .parte(Permissoes.ADMIN, "paginas [configurador|documentacao]", "Links para abrir o configurador e a documentação no navegador")
                .sugestoes(c -> {
                    if (c.digitando() == 0) {
                        List<String> l = new ArrayList<>();
                        for (String[] arg : argumentos(c.sender)) l.add(arg[0]);
                        if (c.sender.hasPermission(Permissoes.ADMIN)) l.addAll(List.of("configurador", "documentacao"));
                        for (Modulo m : plugin.modulos()) if (m.ativo() && m != this) l.add(m.id());
                        return l;
                    }
                    if (c.digitando() == 1 && c.arg(0).equalsIgnoreCase("paginas") && c.sender.hasPermission(Permissoes.ADMIN)) {
                        return List.of("configurador", "documentacao");
                    }
                    if (c.digitando() == 1 && c.arg(0).equalsIgnoreCase("comandos")) {
                        List<String> ids = new ArrayList<>(List.of("1", "2", "3"));
                        for (Modulo m : plugin.modulos()) if (m.ativo() && m != this) ids.add(m.id());
                        return ids;
                    }
                    if (c.digitando() == 2 && c.arg(0).equalsIgnoreCase("comandos") && !c.arg(1).matches("\\d+")) {
                        return List.of("1", "2", "3");
                    }
                    return List.of();
                });
    }

    /**
     * /cpessencial sem argumentos: versão, uma descrição curta, o copyright (fixo) e os argumentos
     * que este jogador pode usar.
     */
    private void sobre(CommandSender s) {
        msg(s, "sobre-cabecalho", "versao", plugin.getPluginMeta().getVersion());
        // o nome do plugin e o aviso de direitos autorais são fixos: não mudam pelo idioma nem pela
        // identidade visual (cores próprias, que não seguem a paleta do servidor)
        s.sendMessage(Texto.componente("<#34C77B><bold>cp</bold></#34C77B><#FFFFFF><bold>Essencial</bold></#FFFFFF> <#B9D3CA>{v} <#FFFFFF>"
                + plugin.getPluginMeta().getVersion(), "v", Idioma.t("nativo.versao", "versão")));
        msg(s, "sobre-descricao", "versao", plugin.getPluginMeta().getVersion());
        s.sendMessage(Texto.componente("<#4F7C79>{f} <#FFFFFF>zPorto</#FFFFFF> · " + CpEssencial.copyright(),
                "f", Idioma.t("nativo.feito-por-maiusculo", "Feito por")));
        br.com.cpessencial.core.Atualizador.mostrar(s); // versão nova no GitHub (só para quem recebe esses avisos)
        List<String[]> args = argumentos(s);
        msg(s, "sobre-argumentos");
        for (String[] arg : args) {
            msg(s, "sobre-linha", "comando", nomeCurto(), "argumento", arg[0], "uso", Texto.uso(arg[1]), "descricao", arg[2]);
        }
        // /cpe <modulo>: todos podem (mostra só os comandos que cada um pode usar)
        msg(s, "sobre-linha-modulo", "comando", nomeCurto(), "uso", Texto.uso(bruto("sobre-uso-modulo")), "descricao", Texto.limpo(bruto("sobre-arg-modulo")));
        msg(s, "sobre-rodape");
    }

    // ------------------------------------------------------------------ /cpe paginas: abrir as páginas no navegador

    /** As duas páginas que o plugin gera na pasta dele. */
    enum Pagina {
        CONFIGURADOR(Configurador.ARQUIVO, "configurador", "configurador"),
        DOCUMENTACAO(Documentacao.ARQUIVO, "documentacao", "gerar-documentacao");

        final String arquivo, id, opcao;

        Pagina(String arquivo, String id, String opcao) {
            this.arquivo = arquivo;
            this.id = id;
            this.opcao = opcao;
        }

        /** configurador, documentacao (e apelidos); null = as duas. */
        static Pagina de(String s) {
            if (s == null) return null;
            String t = s.toLowerCase(Locale.ROOT);
            if (t.startsWith("config")) return CONFIGURADOR;
            if (t.startsWith("doc")) return DOCUMENTACAO;
            return null;
        }
    }

    private boolean ligada(Pagina p) {
        return plugin.configPrincipal().yaml().getBoolean(p.opcao, true);
    }

    private java.io.File arquivoDa(Pagina p) {
        return new java.io.File(plugin.getDataFolder(), p.arquivo);
    }

    /**
     * As páginas com dois botões: "Abrir no navegador" (roda /cpe paginas abrir, que abre o navegador do computador
     * do servidor: o Minecraft não abre arquivos do computador direto pelo chat, só endereços da internet) e
     * "Copiar endereço" (o file:/// da página, para colar no navegador).
     */
    private void mostrarPaginas(CommandSender s, Pagina so) {
        String cpe = "/" + nomeCurto() + " paginas abrir ";
        separador(s);
        msg(s, "paginas-cabecalho");
        for (Pagina p : Pagina.values()) {
            if (so != null && p != so) continue;
            String nome = Texto.limpo(bruto("paginas-nome-" + p.id));
            if (!ligada(p)) {
                msg(s, "paginas-desligada", "pagina", nome, "opcao", p.opcao);
                continue;
            }
            String endereco = arquivoDa(p).getAbsoluteFile().toPath().toUri().toString();
            Component abrir = Texto.componente(bruto("paginas-botao-abrir"))
                    .clickEvent(ClickEvent.runCommand(cpe + p.id))
                    .hoverEvent(HoverEvent.showText(Texto.componente(bruto("paginas-dica-abrir"), "pagina", nome)));
            Component copiar = Texto.componente(bruto("paginas-botao-copiar"))
                    .clickEvent(ClickEvent.copyToClipboard(endereco))
                    .hoverEvent(HoverEvent.showText(Texto.componente(bruto("paginas-dica-copiar"), "endereco", endereco)));
            s.sendMessage(Texto.componente(bruto("paginas-linha"), "pagina", nome, "descricao", Texto.limpo(bruto("paginas-descricao-" + p.id)))
                    .append(Component.space()).append(abrir).append(Component.space()).append(copiar));
        }
        msg(s, "paginas-rodape");
        separador(s);
    }

    /**
     * Abre a página no navegador padrão do computador onde o servidor roda. Só para o console ou para quem está
     * jogando nesse mesmo computador (senão abriria lá, onde ninguém vê). Roda fora do tick; o programa e o arquivo
     * são fixos (nada digitado pelo jogador vai para a linha de comando).
     */
    private void abrirPagina(CommandSender s, Pagina p) {
        if (p == null) throw Falha.uso("paginas abrir <configurador|documentacao>");
        String nome = Texto.limpo(bruto("paginas-nome-" + p.id));
        if (!ligada(p)) throw Falha.msg("paginas-desligada", "pagina", nome, "opcao", p.opcao);
        java.io.File f = arquivoDa(p).getAbsoluteFile();
        if (!f.isFile()) throw Falha.msg("paginas-nao-existe", "arquivo", p.arquivo);
        java.net.InetAddress ip = s instanceof Player pl && pl.getAddress() != null ? pl.getAddress().getAddress() : null;
        if (s instanceof Player && ip == null) throw Falha.msg("paginas-outro-computador", "arquivo", p.arquivo);
        br.com.cpessencial.core.Agenda.assincrono(plugin, () -> {
            String chave;
            Object[] kv = {"pagina", nome, "arquivo", p.arquivo, "motivo", ""};
            if (ip != null && !mesmoComputador(ip)) chave = "paginas-outro-computador";
            else {
                String erro = abrirNoNavegador(f);
                chave = erro == null ? "paginas-abrindo" : "paginas-falhou";
                kv[5] = erro == null ? "" : erro;
            }
            br.com.cpessencial.core.Agenda.tarefa(plugin, () -> msg(s, chave, kv));
        });
    }

    /** O jogador está conectado do próprio computador do servidor (localhost ou um endereço desta máquina)? */
    private static boolean mesmoComputador(java.net.InetAddress ip) {
        if (ip.isLoopbackAddress() || ip.isAnyLocalAddress()) return true;
        try {
            return java.net.NetworkInterface.getByInetAddress(ip) != null;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** Abre o arquivo no navegador padrão (Windows, macOS ou Linux com área de trabalho). null = deu certo; senão o motivo. */
    private static String abrirNoNavegador(java.io.File f) {
        String so = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> cmd = so.contains("win") ? List.of("rundll32", "url.dll,FileProtocolHandler", f.getPath())
                : so.contains("mac") ? List.of("open", f.getPath())
                : List.of("xdg-open", f.getPath());
        try {
            Process pr = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            // o abridor costuma terminar logo; erro (ex.: servidor sem área de trabalho) volta como código diferente de 0
            if (pr.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) && pr.exitValue() != 0) return cmd.getFirst() + " saiu com o código " + pr.exitValue();
            return null;
        } catch (java.io.IOException e) {
            return cmd.getFirst() + " não disponível neste computador";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrompido";
        }
    }

    /** O nome mais curto do /cpessencial (normalmente "cpe"). */
    private String nomeCurto() {
        String curto = "cpessencial";
        for (Comando c : comandos()) {
            for (String a : apelidos(c)) if (a.length() < curto.length()) curto = a;
        }
        return curto;
    }

    /** Argumentos do /cpessencial que o jogador pode usar: {nome, sintaxe dos argumentos seguintes, descrição}. */
    private List<String[]> argumentos(CommandSender s) {
        List<String[]> l = new ArrayList<>();
        if (podeListar(s)) l.add(new String[]{"comandos", Idioma.t("geral.sobre-uso-comandos", "[modulo]"), Texto.limpo(bruto("sobre-arg-comandos"))});
        if (s.hasPermission(Permissoes.ADMIN)) {
            l.add(new String[]{"recarregar", "", Texto.limpo(bruto("sobre-arg-recarregar"))});
            l.add(new String[]{"modulos", "", Texto.limpo(bruto("sobre-arg-modulos"))});
            l.add(new String[]{"pacotes", "", Texto.limpo(bruto("sobre-arg-pacotes"))});
            l.add(new String[]{"banco", "", Texto.limpo(bruto("sobre-arg-banco"))});
            l.add(new String[]{"paginas", "", Texto.limpo(bruto("sobre-arg-paginas"))});
        }
        return l;
    }

    /**
     * Quem pode usar /cpessencial comandos (config.yml > lista-de-comandos.quem-pode-usar):
     * todos, quem tem cpessencial.comandos ("permissao") ou só admins. Admins sempre podem.
     */
    private boolean podeListar(CommandSender s) {
        if (s.hasPermission(Permissoes.ADMIN)) return true;
        String quem = plugin.configPrincipal().yaml().getString("lista-de-comandos.quem-pode-usar", "todos");
        return switch (quem.trim().toLowerCase(Locale.ROOT)) {
            case "permissao", "permissão" -> s.hasPermission(Permissoes.COMANDOS);
            case "admins", "admin", "ninguem", "ninguém" -> false;
            default -> true;
        };
    }

    /** "/cpessencial ?" também mostra a lista completa (em vez da ajuda só do núcleo). */
    @Override
    public void mostrarAjuda(CommandSender s) {
        if (!podeListar(s)) {
            msg(s, "comandos-bloqueado");
            return;
        }
        listarComandos(s, null);
    }

    /** /cpessencial comandos [modulo] — comandos que o jogador pode usar, agrupados por módulo. */
    private void listarComandos(CommandSender s, String filtro) {
        listarComandos(s, filtro, 1);
    }

    private void listarComandos(CommandSender s, String filtro, int pagina) {
        List<Modulo> alvo = new ArrayList<>();
        for (Modulo m : plugin.modulos()) {
            if (!m.ativo()) continue;
            if (filtro != null && !combina(m, filtro)) continue;
            alvo.add(m);
        }
        if (filtro != null && alvo.isEmpty()) {
            msg(s, "modulo-nao-encontrado", "modulo", filtro);
            return;
        }
        ordenar(alvo);

        Map<Modulo, List<Object[]>> porModulo = comandosPorModulo(s, alvo);
        if (porModulo.isEmpty()) {
            msg(s, "comandos-vazio");
            return;
        }
        // formato "menu": abre o baú com os módulos (com um módulo escolhido, ou no console, vai direto para o chat)
        if (filtro == null && s instanceof Player p && usarMenu()) {
            p.openInventory(new ComandosMenu(porModulo).getInventory());
            return;
        }
        mostrarNoChat(s, porModulo, pagina, filtro);
    }

    /** Uma mensagem da lista: a chave e os valores das variáveis. */
    private record Peca(String chave, Object[] kv) {}

    /**
     * A lista no chat (formato "chat", ou um módulo clicado no menu). Se couber no chat aberto (tecla T,
     * lista-de-comandos.linhas-do-chat), vai inteira; senão em páginas com botões [« Anterior] [Próxima »],
     * cada uma com o máximo de linhas que cabe (contando títulos de categoria e módulo, que se repetem no
     * começo de cada página). filtro = o módulo pedido (entra no comando dos botões), ou null.
     */
    private void mostrarNoChat(CommandSender s, Map<Modulo, List<Object[]>> porModulo, int pagina, String filtro) {
        int total = porModulo.values().stream().mapToInt(Modulo::comandosDistintos).sum();
        // cabeçalho, lista (cada categoria já começa com uma linha vazia), [troca de página], linha vazia, dica e rodapé
        int fixas = linhasDe("comandos-cabecalho") + linhasDe("comandos-rodape") + 1;
        int limite = limiteChat();
        List<List<Peca>> paginas = paginar(porModulo, limite - fixas);
        if (paginas.size() > 1) paginas = paginar(porModulo, limite - fixas - LINHAS_DA_NAVEGACAO); // a troca de página também ocupa espaço
        if (pagina < 1 || pagina > paginas.size()) {
            msg(s, "comandos-pagina-invalida", "paginas", paginas.size());
            return;
        }
        msg(s, "comandos-cabecalho", "quantidade", total, "modulos", porModulo.size());
        for (Peca p : paginas.get(pagina - 1)) msg(s, p.chave(), p.kv());
        if (paginas.size() > 1) navegacao(s, pagina, paginas.size(), "/" + nomeCurto() + " comandos " + (filtro == null ? "" : filtro + " "));
        linhaVazia(s);
        msg(s, "comandos-rodape", "quantidade", total);
    }

    /** Divide a lista em páginas de no máximo "espaco" linhas (no mínimo um comando por página). */
    private List<List<Peca>> paginar(Map<Modulo, List<Object[]>> porModulo, int espaco) {
        List<List<Peca>> paginas = new ArrayList<>();
        List<Peca> atual = new ArrayList<>();
        int usadas = 0;
        Categoria cat = null;
        Modulo mod = null;
        int linhaCat = linhasDe("comandos-categoria"), linhaMod = linhasDe("comandos-modulo"), linhaCmd = linhasDe("ajuda-linha");
        for (var e : porModulo.entrySet()) {
            Modulo m = e.getKey();
            for (Object[] linha : e.getValue()) {
                for (int tentativa = 0; tentativa < 2; tentativa++) {
                    List<Peca> antes = new ArrayList<>();
                    int precisa = linhaCmd;
                    if (m != mod) {
                        if (m.categoria() != cat) {
                            antes.add(new Peca("comandos-categoria", new Object[]{"categoria", rotulo(m.categoria()), "descricao", m.categoria().descricao()}));
                            precisa += linhaCat;
                        }
                        String ajuda = plugin.comandoAjuda(m);
                        antes.add(new Peca("comandos-modulo", new Object[]{"modulo", m.nome(), "quantidade", Modulo.comandosDistintos(e.getValue()),
                                "ajuda", ajuda == null ? "/cpessencial comandos" : ajuda}));
                        precisa += linhaMod;
                    }
                    if (usadas + precisa > espaco && !atual.isEmpty() && tentativa == 0) {
                        // não cabe: começa outra página (com a categoria e o módulo de novo)
                        paginas.add(atual);
                        atual = new ArrayList<>();
                        usadas = 0;
                        cat = null;
                        mod = null;
                        continue;
                    }
                    atual.addAll(antes);
                    atual.add(new Peca("ajuda-linha", linha));
                    usadas += precisa;
                    cat = m.categoria();
                    mod = m;
                    break;
                }
            }
        }
        if (!atual.isEmpty()) paginas.add(atual);
        if (paginas.isEmpty()) paginas.add(List.of());
        return paginas;
    }

    /** Nome da categoria já colorido (ex.: <green><bold>Jogador). */
    static Texto.Formatado rotulo(Categoria c) {
        return Texto.fmt("<" + c.cor() + "><bold>" + c.nome() + "</bold></" + c.cor() + ">");
    }

    /** Comandos que o jogador pode usar em cada módulo (só módulos com pelo menos um). */
    private Map<Modulo, List<Object[]>> comandosPorModulo(CommandSender s, List<Modulo> alvo) {
        Map<Modulo, List<Object[]>> porModulo = new LinkedHashMap<>();
        for (Modulo m : alvo) {
            List<Object[]> linhas = m.linhasAjuda(s);
            if (!linhas.isEmpty()) porModulo.put(m, linhas);
        }
        return porModulo;
    }

    /** Módulos ligados, agrupados por categoria. */
    private List<Modulo> modulosAtivos() {
        List<Modulo> l = new ArrayList<>();
        for (Modulo m : plugin.modulos()) if (m.ativo()) l.add(m);
        ordenar(l);
        return l;
    }

    /** Agrupa por categoria (Jogador, Mundo, Moderação, Servidor); o núcleo (/cpessencial) vai por último. */
    private void ordenar(List<Modulo> l) {
        l.sort(Comparator.comparingInt((Modulo m) -> m.categoria().ordinal()).thenComparing(m -> m == this));
    }

    /** config.yml > lista-de-comandos.formato: "menu" (baú) ou "chat". */
    private boolean usarMenu() {
        String f = plugin.configPrincipal().yaml().getString("lista-de-comandos.formato", "menu");
        return !f.trim().equalsIgnoreCase("chat");
    }

    // ------------------------------------------------------------------ menu

    @EventHandler
    public void aoClicarMenu(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof ComandosMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getSlot();
        // recalcula na hora: as permissões podem ter mudado com o menu aberto
        Map<Modulo, List<Object[]>> porModulo = comandosPorModulo(p, modulosAtivos());
        Integer pagina = menu.setas.get(slot);
        if (pagina != null) {
            p.openInventory(new ComandosMenu(porModulo, pagina).getInventory());
            return;
        }
        Modulo m = porId(porModulo, menu.modulos.get(slot));
        if (m == null) return;
        // fecha o menu e mostra os comandos do módulo no chat (com detalhes ao passar o mouse e clique para digitar)
        p.closeInventory();
        Map<Modulo, List<Object[]>> so = new LinkedHashMap<>();
        so.put(m, porModulo.get(m));
        mostrarNoChat(p, so, 1, m.id());
    }

    @EventHandler
    public void aoArrastarMenu(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof ComandosMenu) e.setCancelled(true);
    }

    private static Modulo porId(Map<Modulo, List<Object[]>> porModulo, String id) {
        if (id == null) return null;
        for (Modulo m : porModulo.keySet()) if (m.id().equals(id)) return m;
        return null;
    }

    /** /cpessencial pacotes — os pacotes do pacotes.yml, com o comando pronto do LuckPerms para cada um. */
    private void listarGrupos(CommandSender s) {
        GruposPermissao gp = plugin.grupos();
        List<GrupoDef> grupos = gp.grupos();
        if (grupos.isEmpty()) {
            msg(s, "pacotes-vazio");
        } else {
            msg(s, "pacotes-cabecalho", "quantidade", grupos.size());
            linhaVazia(s);
            for (GrupoDef g : grupos) {
                long total = gp.conteudo(g.id()).stream().filter(p -> !p.startsWith(GrupoDef.PREFIXO) && !p.endsWith(".*")).count();
                List<String> herda = new ArrayList<>();
                for (String h : g.herda()) herda.add(gp.nome(h));
                msg(s, "pacotes-linha", "id", g.id(), "nome", g.nome(), "permissao", g.permissao(), "descricao", g.descricao(),
                        "total", total, "herda", herda.isEmpty() ? Texto.limpo(bruto("texto-nenhum")) : String.join(", ", herda),
                        "padrao", Texto.limpo(bruto(switch (g.padrao()) {
                            case TRUE -> "texto-padrao-todos";
                            case OP -> "texto-padrao-ops";
                            case NOT_OP -> "texto-padrao-nao-ops";
                            case FALSE -> "texto-padrao-ninguem";
                        })),
                        "servidor", g.noServidor(),
                        "lp", "/lp group " + g.noServidor() + " permission set " + g.permissao() + " true");
            }
            linhaVazia(s);
            msg(s, "pacotes-rodape");
        }
        List<String> avisos = plugin.gerenciadorGrupos().avisos();
        if (!avisos.isEmpty()) {
            msg(s, "pacotes-avisos", "quantidade", avisos.size());
            for (String a : avisos) msg(s, "pacotes-aviso", "aviso", a);
        }
    }

    /** Módulo pelo id ou pelo nome (sem acentos e espaços); um começo de nome só vale se for de um módulo só. */
    private Modulo moduloPorNome(String nome) {
        String f = normalizar(nome);
        if (f.isEmpty()) return null;
        Modulo achado = null;
        int parecidos = 0;
        for (Modulo m : plugin.modulos()) {
            if (m == this) continue;
            if (normalizar(m.id()).equals(f) || normalizar(m.nome()).equals(f)) return m;
            if (normalizar(m.nome()).startsWith(f)) {
                achado = m;
                parecidos++;
            }
        }
        return parecidos == 1 ? achado : null;
    }

    private static boolean combina(Modulo m, String filtro) {
        String f = normalizar(filtro);
        return normalizar(m.id()).equals(f) || normalizar(m.nome()).startsWith(f);
    }

    private static String normalizar(String s) {
        // nomes de módulo quase nunca têm formatação: só passa pelo MiniMessage quando precisa
        String limpo = s.indexOf('<') >= 0 || s.indexOf('&') >= 0 ? Texto.limpo(s) : s;
        return limpo.toLowerCase(Locale.ROOT)
                .replace('á', 'a').replace('ã', 'a').replace('â', 'a').replace('é', 'e').replace('ê', 'e')
                .replace('í', 'i').replace('ó', 'o').replace('õ', 'o').replace('ú', 'u').replace('ç', 'c')
                .replace(" ", "").replace("-", "");
    }
}
