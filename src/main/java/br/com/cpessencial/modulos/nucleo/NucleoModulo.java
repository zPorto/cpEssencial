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
                    plugin.recarregar();
                    c.msg("recarregado");
                }
                case "pacotes", "grupos" -> {
                    c.permissao(Permissoes.ADMIN);
                    listarGrupos(c.sender);
                }
                case "modulos", "módulos" -> {
                    c.permissao(Permissoes.ADMIN);
                    c.msg("modulos-cabecalho");
                    for (Modulo m : plugin.modulos()) {
                        if (m == this) continue;
                        c.msg(m.ativo() ? "modulo-ligado" : "modulo-desligado", "modulo", m.nome(), "id", m.id(),
                                "comandos", m.comandos().size());
                    }
                }
                case "sobre", "versao", "versão", "info" -> sobre(c.sender);
                default -> throw Falha.uso();
            }
        }, "cpessencial", "cpe", "essencial").descricao("Mostra a versão do plugin e os argumentos que você pode usar")
                .parte(null, "", "Mostra a versão do plugin e os argumentos que você pode usar")
                .parte(null, "comandos [modulo] [pagina]", "Lista os comandos que você pode usar")
                .parte(Permissoes.ADMIN, "recarregar", "Recarrega as configurações do plugin")
                .parte(Permissoes.ADMIN, "<modulos|pacotes>", "Mostra os módulos ou os pacotes de permissões")
                .sugestoes(c -> {
                    if (c.digitando() == 0) {
                        List<String> l = new ArrayList<>();
                        for (String[] arg : argumentos(c.sender)) l.add(arg[0]);
                        return l;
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
        List<String[]> args = argumentos(s);
        if (!args.isEmpty()) msg(s, "sobre-argumentos");
        for (String[] arg : args) {
            msg(s, "sobre-linha", "comando", nomeCurto(), "argumento", arg[0], "uso", Texto.uso(arg[1]), "descricao", arg[2]);
        }
        msg(s, "sobre-rodape");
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
        int total = porModulo.values().stream().mapToInt(List::size).sum();
        int fixas = linhasDe("comandos-cabecalho") + linhasDe("comandos-rodape");
        int limite = limiteChat();
        List<List<Peca>> paginas = paginar(porModulo, limite - fixas);
        if (paginas.size() > 1) paginas = paginar(porModulo, limite - fixas - 1); // a linha dos botões também ocupa espaço
        if (pagina < 1 || pagina > paginas.size()) {
            msg(s, "comandos-pagina-invalida", "paginas", paginas.size());
            return;
        }
        msg(s, "comandos-cabecalho", "quantidade", total, "modulos", porModulo.size());
        for (Peca p : paginas.get(pagina - 1)) msg(s, p.chave(), p.kv());
        if (paginas.size() > 1) navegacao(s, pagina, paginas.size(), "/" + nomeCurto() + " comandos " + (filtro == null ? "" : filtro + " "));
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
                        antes.add(new Peca("comandos-modulo", new Object[]{"modulo", m.nome(), "quantidade", e.getValue().size(),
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
            msg(s, "pacotes-rodape");
        }
        List<String> avisos = plugin.gerenciadorGrupos().avisos();
        if (!avisos.isEmpty()) {
            msg(s, "pacotes-avisos", "quantidade", avisos.size());
            for (String a : avisos) msg(s, "pacotes-aviso", "aviso", a);
        }
    }

    private static boolean combina(Modulo m, String filtro) {
        String f = normalizar(filtro);
        return normalizar(m.id()).equals(f) || normalizar(m.nome()).startsWith(f);
    }

    private static String normalizar(String s) {
        return Texto.limpo(s).toLowerCase(Locale.ROOT)
                .replace('á', 'a').replace('ã', 'a').replace('â', 'a').replace('é', 'e').replace('ê', 'e')
                .replace('í', 'i').replace('ó', 'o').replace('õ', 'o').replace('ú', 'u').replace('ç', 'c')
                .replace(" ", "").replace("-", "");
    }
}
