package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.modulos.warps.WarpsModulo;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Configurador em HTML (CONFIGURADOR.html, na pasta do plugin).
 *
 * Como funciona, sem nenhuma porta de rede:
 * 1. O plugin gera a página com todas as opções, valores atuais e explicações (dos comentários dos .yml),
 *    e o arquivo editor/estado.json com os valores atuais.
 * 2. A página, aberta no Edge/Chrome no mesmo PC do servidor, grava as mudanças em editor/alteracoes.json
 *    (ou o usuário baixa esse arquivo e o coloca na pasta, no caso de servidor hospedado).
 * 3. O plugin confere essa pasta a cada segundo, aplica as mudanças nos .yml certos (mantendo os
 *    comentários), recarrega tudo e grava editor/resultado.json para a página mostrar o que aconteceu.
 *
 * Listas de criações (warps, cenas, seções da /ajuda, aliases, grupos...): a página também pode criar,
 * duplicar e apagar entradas (veja {@link Colecao}). Ordem de aplicação: criar, mudar valores, apagar.
 *
 * Segurança: só altera opções que já existem (ou entradas das listas conhecidas), nos arquivos de configuração conhecidos do plugin,
 * conferindo o tipo de cada valor. Antes de gravar, guarda uma cópia em editor/backup/.
 */
public final class Configurador {

    public static final String ARQUIVO = "CONFIGURADOR.html";
    private static final String MODELO = "docs/configurador.html";
    private static final String MARCADOR = "/*__DADOS__*/null";

    /** Opções com valores fixos: viram uma lista de escolha na página. Chave = nome final da opção. */
    private static final Map<String, List<String>> ESCOLHAS = Map.ofEntries(
            Map.entry("anunciar", List.of("todos", "staff", "ninguem")),
            Map.entry("aplicar-em", List.of("mundo-atual", "todos")),
            Map.entry("destino-dos-itens", List.of("inventario", "jogador", "arvore")),
            Map.entry("tipo-padrao", List.of("nether", "agua")),
            Map.entry("padrao", List.of("todos", "op", "ninguem")),
            Map.entry("ao-terminar", List.of("voltar", "local")),
            Map.entry("transicao", List.of("deslizar", "corte")),
            Map.entry("quem-pode-usar", List.of("todos", "permissao", "admins")),
            Map.entry("formato", List.of("menu", "chat")),
            Map.entry("contar-tempo", List.of("online", "sempre")),
            Map.entry("ao-soltar", List.of("voltar", "spawn", "ficar")),
            Map.entry("chat", List.of("normal", "so-presos", "bloqueado")),
            Map.entry("ao-renascer", List.of("cama-ou-spawn", "spawn", "nada")));

    /**
     * Escolhas de opções cujo nome se repete em módulos diferentes, com valores diferentes (ex.: "modo" no tutorial
     * e na autenticação; "exibicao" no tutorial é uma escolha, no kits é um texto). Chave = arquivo:caminho completo.
     * Vale antes de {@link #ESCOLHAS}.
     */
    private static final Map<String, List<String>> ESCOLHAS_POR_CAMINHO = Map.ofEntries(
            Map.entry("modulos/tutorial.yml:configuracoes.ajuda.modo", List.of("gui", "texto")),
            Map.entry("modulos/tutorial.yml:configuracoes.ajuda.texto.exibicao", List.of("indice", "tudo", "paginas")),
            Map.entry("modulos/autenticacao.yml:configuracoes.modo", List.of("antes-de-entrar", "no-jogo")),
            Map.entry("modulos/autenticacao.yml:configuracoes.email.seguranca", List.of("starttls", "ssl", "nenhuma")));

    private final CpEssencial plugin;
    private Variaveis variaveis;
    private BukkitTask tarefa;

    public Configurador(CpEssencial plugin) {
        this.plugin = plugin;
    }

    private boolean ligado() {
        return plugin.configPrincipal().yaml().getBoolean("configurador", true);
    }

    private File pastaEditor() {
        return new File(plugin.getDataFolder(), "editor");
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void iniciar() {
        parar();
        tarefa = Bukkit.getScheduler().runTaskTimer(plugin, this::verificar, 40L, 20L);
    }

    public void parar() {
        if (tarefa != null) tarefa.cancel();
        tarefa = null;
    }

    /** Gera CONFIGURADOR.html e editor/estado.json com os valores atuais. */
    public void gerar() {
        if (!ligado()) return;
        String recurso = PaginasIdioma.recurso(plugin, "docs/configurador", ".html"); // no idioma escolhido
        try (InputStream in = plugin.getResource(recurso)) {
            if (in == null) throw new IOException("modelo " + recurso + " não encontrado no .jar");
            StringBuilder json = new StringBuilder(64 * 1024);
            Documentacao.escrever(PaginasIdioma.traduzir(plugin, dados()), json);
            Path pasta = plugin.getDataFolder().toPath();
            Files.createDirectories(pastaEditor().toPath());
            String modelo = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Files.writeString(pasta.resolve(ARQUIVO), modelo.replace(MARCADOR, json), StandardCharsets.UTF_8);
            Files.writeString(pastaEditor().toPath().resolve("estado.json"), json, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não foi possível gerar " + ARQUIVO, e);
        }
    }

    // ------------------------------------------------------------------ listas de criações

    /** As listas que a página deixa criar/duplicar/apagar. */
    private List<Colecao> colecoes() {
        List<Colecao> l = new ArrayList<>();

        l.add(new Colecao("pacotes.yml", "pacotes", "Pacotes de permissões", "pacote")
                .explicacao("Cada pacote é um kit pronto de permissões do cpEssencial e vira a permissão cpessencial.pacote.<nome>. Não é um grupo de jogadores: você entrega o pacote a um grupo do seu plugin de permissões (ex.: no LuckPerms, dê cpessencial.pacote.vip ao grupo vip). Deixe os pacotes do MENOR para o MAIOR.")
                .chave("[a-z0-9_-]{1,32}", "letras minúsculas, números, - e _", "construtor")
                .modelo(Colecao.mapa("nome", "{Chave}", "descricao", "", "padrao", "ninguem", "grupo-no-servidor", "{chave}",
                        "herda", List.of(), "permissoes", List.of()))
                .pedir("nome", "Nome bonito (aparece na ajuda)")
                .titulo("nome")
                .campos("nome", "Nome bonito usado na ajuda e na documentação.",
                        "descricao", "Para que serve o pacote.",
                        "padrao", "Quem recebe o pacote SEM você dar: todos | op | ninguem.",
                        "grupo-no-servidor", "Nome do grupo do SEU plugin de permissões que vai receber este pacote (ex.: vip no LuckPerms). Só serve para montar os comandos prontos do LuckPerms.",
                        "herda", "Pacotes deste arquivo que este pacote também inclui (um por linha). Ex.: o VIP inclui o jogador",
                        "permissoes", "Permissões do cpEssencial, uma por linha. Ponha - na frente para TIRAR uma permissão herdada. Curingas valem: cpessencial.teleporte.*"));

        l.add(new Colecao("modulos/tutorial.yml", "configuracoes.ajuda.secoes", "Seções da /ajuda", "seção")
                .explicacao("Cada seção é um item no menu da /ajuda (ou um bloco de texto no chat). A ordem aqui é a ordem mostrada: seções novas entram no fim.")
                .chave("[a-z0-9_-]{1,32}", "letras minúsculas, números, - e _ (o jogador pode digitar /ajuda <nome>)", "vip")
                .modelo(Colecao.mapa("titulo", "<gold><bold>{Chave}", "subtitulo", "", "resumo", "<gray>Resumo da seção",
                        "descricao", List.of("<gray>Escreva aqui o texto desta seção."), "permissao", "",
                        "icone", Colecao.mapa("slot", -1, "item", "PAPER", "nome", "", "lore", List.of("<yellow>▶ Clique para ler"), "brilho", false),
                        "som", "ui.button.click"))
                .pedir("titulo", "Título (aparece no menu e no chat)")
                .titulo("titulo")
                .mensagens("titulo", "subtitulo", "resumo", "descricao", "icone.nome", "icone.lore")
                .campos("titulo", "Nome da seção (no menu, no chat e no título da tela).",
                        "subtitulo", "Texto menor do título na tela (modo menu).",
                        "resumo", "Uma linha que aparece no índice (modo texto).",
                        "descricao", "O que é enviado no chat ao abrir a seção (uma linha por item).",
                        "permissao", "Vazio = todos veem. Com uma permissão, só quem a tem vê a seção.",
                        "icone", "Como a seção aparece no menu.",
                        "icone.slot", "Espaço do menu (0 = primeiro, 9 = início da 2ª linha). -1 = primeiro espaço livre.",
                        "icone.item", "Item mostrado. Ex.: BOOK, COMPASS, DIAMOND.",
                        "icone.nome", "Nome do item (vazio = usa o título).",
                        "icone.lore", "Linhas embaixo do nome do item.",
                        "icone.brilho", "Ligado = o item brilha (como encantado).",
                        "som", "Som tocado ao abrir a seção (\"\" = nenhum). Ex.: ui.button.click"));

        l.add(new Colecao("modulos/tutorial.yml", "configuracoes.tutorial.cenas", "Cenas do /tutorial", "cena")
                .explicacao("A câmera passa pelas cenas na ordem dos NÚMEROS (1, 2, 3...). O número é fixo: apagar ou editar uma cena não muda o número das outras.")
                .soNoJogo("Cenas novas precisam de uma posição: no jogo, vá até o lugar, olhe para onde a câmera deve olhar e use /tutorial cena adicionar <numero>. Aqui você pode DUPLICAR uma cena (mesma posição) e mudar os textos.", true)
                .chave("[1-9][0-9]{0,3}", "um número de 1 a 9999 (define a ordem)", "4")
                .numerica()
                .ocultar("ponto")
                .titulo("titulo")
                .mensagens("titulo", "subtitulo", "mensagem")
                .info(s -> s.isConfigurationSection("ponto")
                        ? "Câmera em " + s.getString("ponto.mundo", "?") + " (" + (int) Math.floor(s.getDouble("ponto.x")) + ", "
                        + (int) Math.floor(s.getDouble("ponto.y")) + ", " + (int) Math.floor(s.getDouble("ponto.z")) + ")"
                        : "Sem posição: use /tutorial cena posicionar <numero> no jogo.")
                .campos("transicao", "deslizar = a câmera viaja desde a cena anterior; corte = troca na hora.",
                        "segundos-transicao", "Quanto tempo a câmera leva viajando até esta cena.",
                        "segundos-na-cena", "Quanto tempo a câmera fica mostrando a cena.",
                        "girar-graus", "Quanto a câmera gira para o lado enquanto mostra (0 = parada; 45 = um pouco).",
                        "titulo", "Texto grande na tela ao chegar. Variáveis: {jogador} {cena} {cenas}",
                        "subtitulo", "Texto menor embaixo do título.",
                        "mensagem", "Explicação enviada no chat (uma linha por item).",
                        "som", "Som ao chegar na cena (\"\" = nenhum). Ex.: block.note_block.pling"));

        l.add(new Colecao("modulos/aliases.yml", "configuracoes.aliases", "Aliases (atalhos de comandos)", "alias")
                .explicacao("Cada alias é um comando novo que executa outro. Ex.: /gmc → gamemode creative. No comando de destino: {args} = tudo o que foi digitado depois, {1} {2} = só um argumento, {jogador} = quem usou.")
                .chave("[a-z0-9_-]{1,32}", "o nome do comando, sem a / (letras minúsculas, números, - e _)", "gmc")
                .modelo(Colecao.mapa("comando", "", "descricao", "", "permissao", "", "sobrescrever", false))
                .pedir("comando", "Comando que ele executa, sem a / (ex.: gamemode creative {args})")
                .titulo("descricao")
                .reiniciarAoRemover()
                .campos("comando", "Comando executado (sem a /). Use uma lista (um por linha) para executar vários em ordem.",
                        "descricao", "Texto mostrado na ajuda.",
                        "permissao", "Vazio = sem permissão extra (o comando de destino continua conferindo a dele).",
                        "sobrescrever", "Ligado = substitui um comando que já exista com esse nome.",
                        "trocar-primeiro-argumento", "Troca o 1º argumento digitado (ex.: 1 → creative)."));

        l.add(new Colecao("modulos/eventos.yml", "configuracoes.grupos", "Formatos especiais (por permissão)", "formato")
                .explicacao("Mensagens de entrada/saída diferentes por grupo. O jogador usa o PRIMEIRO formato (de cima para baixo) cuja permissão ele tenha.")
                .chave("[a-z0-9_-]{1,32}", "letras minúsculas, números, - e _", "vip")
                .modelo(Colecao.mapa("permissao", "cpessencial.eventos.grupo.{chave}",
                        "entrada", "<dark_gray>[<green>+</green>]</dark_gray> <yellow>{jogador}</yellow> <gray>entrou!",
                        "saida", "<dark_gray>[<red>-</red>]</dark_gray> <yellow>{jogador}</yellow> <gray>saiu."))
                .titulo("permissao")
                .mensagens("entrada", "saida")
                .campos("permissao", "Quem tiver esta permissão usa este formato (dê pelo seu plugin de permissões).",
                        "entrada", "Mensagem quando entra. Variáveis: {jogador}",
                        "saida", "Mensagem quando sai. Variáveis: {jogador}",
                        "ignorar-ops", "Desligado = este formato vale também para OPs."));

        l.add(new Colecao("modulos/tempo.yml", "configuracoes.periodos", "Períodos do /tempo", "período")
                .explicacao("Nomes aceitos por /tempo <período>. O valor é o horário do Minecraft em ticks: 0 = 06:00, 6000 = meio-dia, 12000 = 18:00, 18000 = meia-noite.")
                .chave("[a-z0-9_-]{1,32}", "o nome que o jogador digita (letras minúsculas, sem espaço)", "madrugada")
                .modelo(6000)
                .pedir("", "Horário em ticks (0 a 23999)")
                .rotuloValor("Horário (ticks)"));

        l.add(new Colecao("dados/warps.yml", "warps", "Warps criadas", "warp")
                .explicacao("As warps do servidor. Aqui você muda o nome bonito, o ícone, a descrição e se é privada, ou apaga a warp (os portais dela também somem).")
                .soNoJogo("Warps novas precisam de um lugar: no jogo, vá até o local e use /setwarp <nome>. Para mudar o local: /editwarp <warp> local.", false)
                .ocultar("mundo", "x", "y", "z", "yaw", "pitch", "criador", "criada-em")
                .titulo("nome")
                .mensagens("nome", "descricao")
                .info(s -> "Fica em " + s.getString("mundo", "?") + " (" + (int) Math.floor(s.getDouble("x")) + ", " + (int) Math.floor(s.getDouble("y")) + ", "
                        + (int) Math.floor(s.getDouble("z")) + ")" + (s.getString("criador", "").isEmpty() ? "" : " · criada por " + s.getString("criador")))
                .campos("nome", "Nome bonito mostrado no menu e nas mensagens (aceita cores).",
                        "icone", "Item que representa a warp no menu. Ex.: DIAMOND, GRASS_BLOCK, ENDER_PEARL.",
                        "descricao", "Linhas mostradas embaixo do nome, no menu.",
                        "privada", "Ligado = só quem tem cpessencial.warps.warp.<nome> pode usar."));
        return l;
    }

    private Colecao colecao(String arquivo, String caminho) {
        for (Colecao c : colecoes()) if (c.arquivo.equals(arquivo) && c.caminho.equals(caminho)) return c;
        return null;
    }

    /** A lista que contém este caminho (ex.: configuracoes.aliases.gm.comando -> aliases), ou null. */
    private Colecao colecaoQueContem(String arquivo, String caminho) {
        for (Colecao c : colecoes()) if (c.arquivo.equals(arquivo) && caminho.startsWith(c.caminho + ".")) return c;
        return null;
    }

    private WarpsModulo warps() {
        for (Modulo m : plugin.modulos()) if (m instanceof WarpsModulo w && w.ativo() && w.dados() != null) return w;
        return null;
    }

    // ------------------------------------------------------------------ dados para a página

    private Map<String, Object> dados() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("versao", plugin.getPluginMeta().getVersion());
        d.put("gerado", new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
        d.put("categorias", Documentacao.categorias());
        d.put("prefixo", plugin.configPrincipal().yaml().getString("prefixo", ""));
        // identidade visual (página própria no configurador) e idiomas
        d.put("paleta", br.com.cpessencial.core.Texto.cores());
        d.put("paletaPadrao", br.com.cpessencial.core.Texto.CORES_PADRAO);
        d.put("servidor", br.com.cpessencial.core.Texto.servidor());
        d.put("papeisAntigos", br.com.cpessencial.core.Idioma.PAPEL_DA_COR);
        d.put("idioma", plugin.idioma().codigo());
        d.put("arquivoIdioma", plugin.idioma().caminho());
        d.put("rotulos", PaginasIdioma.rotulos(plugin)); // títulos das opções no idioma
        d.put("logo", Documentacao.logoPersonalizado(plugin)); // null = logo padrão do cpEssencial
        List<Object> idiomas = new ArrayList<>();
        for (var i : plugin.idioma().disponiveis()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("codigo", i.codigo());
            o.put("nome", i.nome());
            o.put("completo", i.completo());
            o.put("faltando", i.faltando());
            idiomas.add(o);
        }
        d.put("idiomas", idiomas);
        List<Object> arquivos = new ArrayList<>();
        variaveis = new Variaveis(plugin);
        YamlConfiguration lang = plugin.idioma().yaml();
        String arqIdioma = plugin.idioma().caminho();

        YamlConfiguration cfg = plugin.configPrincipal().yaml();
        // a aba "Identidade visual" mostra só identidade-visual e prefixo; as outras opções ficam em "Opções"
        Set<String> foraDaIdentidade = new LinkedHashSet<>(cfg.getKeys(false));
        if (cfg.getDefaults() != null) foraDaIdentidade.addAll(cfg.getDefaults().getKeys(false));
        foraDaIdentidade.removeAll(Set.of("identidade-visual", "prefixo"));
        arquivos.add(arquivo("geral", "Geral", "config.yml", true, Documentacao.RESUMOS.get("geral"), List.of(
                aba("opcoes", "Opções", new Achatador("config.yml", "", Set.of("mensagens", "modulos", "identidade-visual", "prefixo", br.com.cpessencial.core.VersaoArquivos.CHAVE), "texto", false).de(cfg)),
                aba("identidade", "Identidade visual", new Achatador("config.yml", "", foraDaIdentidade, "texto", false).de(cfg)),
                aba("modulos", "Ligar/desligar módulos", new Achatador("config.yml", "modulos.", Set.of(), "texto", true).de(secao(cfg, "modulos"))),
                aba("mensagens", "Mensagens gerais", mensagensDoIdioma(lang, arqIdioma, "geral")))));

        YamlConfiguration pacotes = plugin.gerenciadorGrupos().yaml();
        arquivos.add(arquivo("pacotes", "Pacotes de permissões", "pacotes.yml", true,
                "Kits prontos de permissões do cpEssencial (cpessencial.pacote.<nome>). Não são grupos de jogadores: você entrega cada pacote a um grupo do seu plugin de permissões (LuckPerms etc.).",
                List.of(aba("pacotes", "Pacotes", new Achatador("pacotes.yml", "", Set.of(), "texto", false).de(pacotes)))));

        WarpsModulo w = warps();
        for (Modulo m : plugin.modulos()) {
            if (m instanceof NucleoModulo) continue;
            YamlConfiguration y = m.yaml();
            List<Object> abas = new ArrayList<>();
            if (m == w) {
                Achatador a = new Achatador("dados/warps.yml", "", Set.of("portais"), "texto", false);
                a.arquivoItem = "dados/warps.yml";
                abas.add(aba("criadas", "Warps criadas", a.de(w.dados().yaml())));
            }
            abas.add(aba("opcoes", "Opções", new Achatador(m.caminhoArquivo(), "configuracoes.", Set.of(), "texto", false).de(m.conf())));
            abas.add(aba("comandos", "Nomes dos comandos", new Achatador(m.caminhoArquivo(), "comandos.", Set.of(), "texto", true).de(secao(y, "comandos"))));
            abas.add(aba("mensagens", "Mensagens", mensagensDoIdioma(lang, arqIdioma, m.id())));
            Map<String, Object> arq = arquivo(m.id(), m.nome(), m.caminhoArquivo(), m.ativo(), Documentacao.RESUMOS.getOrDefault(m.id(), ""), abas);
            arq.put("categoria", m.categoria().nome());
            arquivos.add(arq);
        }
        d.put("arquivos", arquivos);
        return d;
    }

    /**
     * Mensagens de um módulo, lidas do arquivo do idioma (idiomas/<idioma>.yml, seção do módulo), mas
     * mostradas na aba "Mensagens" do próprio módulo. Cada uma leva as variáveis que aceita.
     */
    private List<Object> mensagensDoIdioma(YamlConfiguration lang, String arqIdioma, String secao) {
        Achatador a = new Achatador(arqIdioma, secao + ".", Set.of(), "mensagem", false);
        a.arquivoItem = arqIdioma;
        a.secaoVariaveis = secao;
        return a.de(secao(lang, secao));
    }

    private static ConfigurationSection secao(YamlConfiguration y, String caminho) {
        ConfigurationSection s = y.getConfigurationSection(caminho);
        return s != null ? s : new YamlConfiguration();
    }

    private static Map<String, Object> arquivo(String id, String nome, String caminho, boolean ativo, String resumo, List<Object> abas) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id);
        a.put("nome", nome);
        a.put("arquivo", caminho);
        a.put("ativo", ativo);
        a.put("resumo", resumo == null ? "" : resumo);
        a.put("abas", abas);
        return a;
    }

    private static Map<String, Object> aba(String id, String nome, List<Object> itens) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("id", id);
        a.put("nome", nome);
        a.put("itens", itens);
        return a;
    }

    /** Texto com cores do MiniMessage (<red>) ou do & (&c): mostrado com prévia na página. */
    private static final Pattern COR = Pattern.compile("<(?:[a-z_]+|#[0-9a-fA-F]{6}|/[a-z_]+)(?::[^>]*)?>|&[0-9a-fk-orA-FK-OR]");

    /** Lista cada opção (e cabeçalhos de seção / listas de criações) com tipo, valor atual e explicação do comentário do .yml. */
    private final class Achatador {
        final String arquivo;
        final String raiz;
        final Set<String> ignorar;
        final String tipoTexto;
        final boolean reinicio;
        String arquivoItem;
        /** Seção do idioma (módulo) cujas mensagens estamos listando: para achar as variáveis de cada uma. */
        String secaoVariaveis;
        final List<Object> saida = new ArrayList<>();

        Achatador(String arquivo, String raiz, Set<String> ignorar, String tipoTexto, boolean reinicio) {
            this.arquivo = arquivo;
            this.raiz = raiz;
            this.ignorar = ignorar;
            this.tipoTexto = tipoTexto;
            this.reinicio = reinicio;
        }

        List<Object> de(ConfigurationSection s) {
            percorrer(s, "", null, null, null);
            return saida;
        }

        private Map<String, Object> base(String caminho, String chave, String descricao, String entrada) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("caminho", caminho);
            o.put("chave", chave);
            o.put("descricao", descricao);
            o.put("reinicio", reinicio);
            if (arquivoItem != null) o.put("arquivo", arquivoItem);
            if (entrada != null) o.put("entrada", entrada);
            return o;
        }

        /**
         * @param col     lista de criações em que estamos (null = fora de uma)
         * @param entrada caminho da entrada atual da lista
         * @param rel     caminho relativo dentro da entrada ("" no topo dela)
         */
        void percorrer(ConfigurationSection s, String prefixo, Colecao col, String entrada, String rel) {
            Set<String> chaves = new LinkedHashSet<>(s.getKeys(false));
            ConfigurationSection padrao = s.getDefaultSection();
            if (padrao != null) chaves.addAll(padrao.getKeys(false));
            for (String k : chaves) {
                if (prefixo.isEmpty() && ignorar.contains(k)) continue;
                String chave = prefixo + k;
                String caminho = raiz + chave;
                String relK = rel == null ? null : rel.isEmpty() ? k : rel + "." + k;
                if (col != null && col.ocultos.contains(relK)) continue;
                if (caminho.endsWith("email.senha")) continue; // senha do e-mail: só no arquivo, nunca na página
                Object v = s.get(k);
                String desc = Documentacao.comentario(s, padrao, k, "\n");
                if (desc.isEmpty() && col != null) desc = col.campos.getOrDefault(relK, "");

                Colecao lista = col == null && v instanceof ConfigurationSection ? colecao(arquivo, caminho) : null;
                if (lista != null) {
                    lista((ConfigurationSection) v, chave, caminho, desc, lista);
                    continue;
                }
                Map<String, Object> o = base(caminho, chave, desc, entrada);
                if (v instanceof ConfigurationSection filho) {
                    o.put("tipo", "secao");
                    saida.add(o);
                    percorrer(filho, chave + ".", col, entrada, relK);
                    continue;
                }
                valor(o, k, v, col != null && col.mensagens.contains(relK));
                saida.add(o);
            }
        }

        /** Uma lista de criações: cabeçalho + cada entrada (só o que está no arquivo, sem as do padrão do .jar). */
        private void lista(ConfigurationSection s, String chave, String caminho, String desc, Colecao c) {
            List<String> chaves = new ArrayList<>(s.getKeys(false));
            if (c.numerica) chaves.sort((a, b) -> Long.compare(numero(a), numero(b)));
            Map<String, Object> h = base(caminho, chave, desc, null);
            h.put("tipo", "colecao");
            h.put("colecao", c.json());
            h.put("entradas", chaves);
            saida.add(h);
            for (String k : chaves) {
                String ePath = caminho + "." + k;
                Object v = s.get(k);
                Map<String, Object> e = base(ePath, chave + "." + k, "", null);
                e.put("tipo", "entrada");
                e.put("colecao", caminho);
                e.put("nome", k);
                if (v instanceof ConfigurationSection es) {
                    e.put("titulo", c.campoTitulo.isEmpty() ? "" : es.getString(c.campoTitulo, ""));
                    e.put("info", c.info == null ? "" : c.info.apply(es));
                    saida.add(e);
                    percorrer(es, chave + "." + k + ".", c, ePath, "");
                } else {
                    e.put("titulo", "");
                    e.put("info", "");
                    saida.add(e);
                    Map<String, Object> o = base(ePath, chave + "." + k, "", ePath);
                    o.put("rotulo", c.rotuloValor);
                    valor(o, k, v, false);
                    saida.add(o);
                }
            }
        }

        private void valor(Map<String, Object> o, String k, Object v, boolean mensagem) {
            List<String> escolhas = ESCOLHAS_POR_CAMINHO.get(arquivo + ":" + o.get("caminho"));
            if (escolhas == null) escolhas = ESCOLHAS.get(k);
            if (k.equals("idioma") && arquivo.equals("config.yml")) {
                // só os idiomas completos da pasta idiomas/ (os incompletos aparecem na explicação)
                escolhas = new ArrayList<>();
                List<String> incompletos = new ArrayList<>();
                for (var i : plugin.idioma().disponiveis()) {
                    if (i.completo()) escolhas.add(i.codigo());
                    else incompletos.add(i.codigo() + " (faltam " + i.faltando() + ")");
                }
                if (!incompletos.isEmpty()) {
                    o.put("descricao", o.get("descricao") + "\nArquivos incompletos (não aparecem na lista até terem todas as mensagens): "
                            + String.join(", ", incompletos) + ".");
                }
            }
            boolean colorido = escolhas == null && (v instanceof String str && COR.matcher(str).find()
                    || v instanceof List<?> l && l.stream().anyMatch(x -> COR.matcher(String.valueOf(x)).find()));
            if (tipoTexto.equals("mensagem") || ((mensagem || colorido) && (v instanceof String || v instanceof List<?>))) {
                o.put("tipo", "mensagem");
                o.put("lista", v instanceof List<?>);
                o.put("valor", v instanceof List<?> lista ? String.join("\n", textos(lista)) : v == null ? "" : String.valueOf(v));
                if (secaoVariaveis != null) {
                    // variáveis do texto PADRÃO: são as que o plugin preenche, mesmo que o texto atual não use
                    String padrao = plugin.idioma().padrao(secaoVariaveis, String.valueOf(o.get("chave")));
                    o.put("variaveis", variaveis.lista(secaoVariaveis, padrao != null ? padrao : String.valueOf(o.get("valor"))));
                } else if (variaveis != null && arquivo.startsWith("modulos/")) {
                    // textos das opções (telas, menus...): as variáveis do texto padrão do idioma
                    String mod = arquivo.substring(8, arquivo.length() - 4);
                    String padrao = br.com.cpessencial.core.Idioma.t("opcoes." + mod + "." + String.valueOf(o.get("caminho")).replace("configuracoes.", ""), null);
                    o.put("variaveis", variaveis.lista(mod, padrao != null ? padrao : String.valueOf(o.get("valor"))));
                }
            } else if (v instanceof Boolean b) {
                o.put("tipo", "bool");
                o.put("valor", b);
            } else if (v instanceof Integer || v instanceof Long || v instanceof Short) {
                o.put("tipo", "int");
                o.put("valor", ((Number) v).longValue());
            } else if (v instanceof Number n) {
                o.put("tipo", "decimal");
                o.put("valor", n.doubleValue());
            } else if (v instanceof List<?> lista) {
                o.put("tipo", "lista");
                o.put("valor", textos(lista));
            } else {
                o.put("tipo", "texto");
                o.put("valor", v == null ? "" : String.valueOf(v));
                if (escolhas != null) o.put("escolhas", escolhas);
            }
        }
    }

    private static long numero(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    private static List<String> textos(List<?> l) {
        List<String> r = new ArrayList<>();
        for (Object x : l) r.add(String.valueOf(x));
        return r;
    }

    // ------------------------------------------------------------------ aplicar alterações

    /** Chamado a cada segundo: se a página deixou alterações, aplica. */
    private void verificar() {
        if (!ligado()) return;
        File f = new File(pastaEditor(), "alteracoes.json");
        if (!f.isFile() || f.length() == 0) return;
        aplicar(f);
    }

    /** Arquivos que o configurador pode alterar (caminho relativo -> configuração carregada, com padrões). */
    private Map<String, YamlConfiguration> arquivosPermitidos() {
        Map<String, YamlConfiguration> m = new LinkedHashMap<>();
        m.put("config.yml", plugin.configPrincipal().yaml());
        m.put("pacotes.yml", plugin.gerenciadorGrupos().yaml());
        // mensagens: o arquivo do idioma escolhido (idiomas/<idioma>.yml)
        m.put(plugin.idioma().caminho(), plugin.idioma().yaml());
        for (Modulo mod : plugin.modulos()) {
            if (!(mod instanceof NucleoModulo)) m.put(mod.caminhoArquivo(), mod.yaml());
        }
        WarpsModulo w = warps();
        if (w != null) m.put("dados/warps.yml", w.dados().yaml());
        return m;
    }

    /** Uma rodada de alterações: os arquivos lidos do disco (sem padrões) e o resultado de cada pedido. */
    private final class Rodada {
        final Map<String, YamlConfiguration> permitidos = arquivosPermitidos();
        final Map<String, YamlConfiguration> lidos = new LinkedHashMap<>();
        final Set<String> alterados = new LinkedHashSet<>();
        final List<Object> ok = new ArrayList<>();
        final List<Object> erros = new ArrayList<>();
        boolean reiniciar;

        YamlConfiguration disco(String arquivo) {
            return lidos.computeIfAbsent(arquivo, k -> YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), k)));
        }

        /** Se a lista só existe no padrão do .jar, copia para o arquivo antes de mexer (senão as outras entradas sumiriam). */
        void materializar(String arquivo, YamlConfiguration y, String caminho) {
            if (y.isConfigurationSection(caminho)) return;
            ConfigurationSection ref = permitidos.get(arquivo).getConfigurationSection(caminho);
            ConfigurationSection nova = y.createSection(caminho);
            if (ref != null) Colecao.copiar(ref, nova);
        }

        void sucesso(JsonObject a, String op) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("arquivo", texto(a, "arquivo"));
            o.put("caminho", texto(a, "caminho"));
            if (!op.equals("definir")) {
                o.put("op", op);
                o.put("chave", texto(a, "chave"));
            }
            ok.add(o);
        }

        void falha(JsonObject a, String op, String motivo) {
            Map<String, Object> o = erro(texto(a, "arquivo"), texto(a, "caminho"), tr(motivo)); // textos fixos no idioma das páginas
            if (!op.equals("definir")) {
                o.put("op", op);
                o.put("chave", texto(a, "chave"));
            }
            erros.add(o);
        }

        /**
         * Logo das páginas (canto de cima): valor = imagem em data URL (salva em logo.png) ou "" (apaga e
         * volta o logo padrão do cpEssencial, que fica dentro das páginas e não pode ser apagado).
         */
        void logo(JsonObject a) {
            File f = new File(plugin.getDataFolder(), Documentacao.ARQUIVO_LOGO);
            String v = texto(a, "valor");
            try {
                if (v.isEmpty()) {
                    Files.deleteIfExists(f.toPath());
                    sucesso(a, "logo");
                    return;
                }
                int i = v.indexOf("base64,");
                if (!v.startsWith("data:image/") || i < 0) throw new IllegalArgumentException("o logo precisa ser uma imagem");
                byte[] b = java.util.Base64.getDecoder().decode(v.substring(i + 7));
                if (b.length > 512 * 1024) throw new IllegalArgumentException("o logo é grande demais (máximo 512 KB)");
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(b));
                if (img == null) throw new IllegalArgumentException("o arquivo não é uma imagem válida");
                // sempre quadrado (corta o meio, se precisar) e em PNG
                int lado = Math.min(img.getWidth(), img.getHeight());
                img = img.getSubimage((img.getWidth() - lado) / 2, (img.getHeight() - lado) / 2, lado, lado);
                if (!javax.imageio.ImageIO.write(img, "png", f)) throw new IllegalArgumentException("o arquivo não é uma imagem válida");
                sucesso(a, "logo");
            } catch (IOException | IllegalArgumentException e) {
                falha(a, "logo", e.getMessage());
            }
        }

        void adicionar(JsonObject a) {
            String arquivo = texto(a, "arquivo"), caminho = texto(a, "caminho");
            Colecao c = colecao(arquivo, caminho);
            if (c == null || !permitidos.containsKey(arquivo)) {
                falha(a, "adicionar", "esta lista não pode ser alterada pelo configurador");
                return;
            }
            String chave = texto(a, "chave").trim().toLowerCase(Locale.ROOT);
            if (!chave.matches(c.regex)) {
                falha(a, "adicionar", tr("nome inválido \"{chave}\": use {dica}", "chave", chave, "dica", tr(c.dicaChave)));
                return;
            }
            String copiar = texto(a, "copiar");
            YamlConfiguration y = disco(arquivo);
            materializar(arquivo, y, caminho);
            String nova = caminho + "." + chave;
            if (y.contains(nova, true)) {
                falha(a, "adicionar", tr("já existe {item} com o nome \"{chave}\"", "item", tr(c.item), "chave", chave));
                return;
            }
            try {
                if (!copiar.isEmpty()) {
                    if (!c.duplicar) throw new IllegalArgumentException("esta lista não permite duplicar");
                    ConfigurationSection origem = y.getConfigurationSection(caminho + "." + copiar);
                    if (origem == null) throw new IllegalArgumentException(tr("\"{chave}\" não existe para duplicar", "chave", copiar));
                    Colecao.copiar(origem, y.createSection(nova));
                } else {
                    if (!c.criar) throw new IllegalArgumentException(c.comoCriar);
                    Object modelo = c.novoModelo(chave);
                    if (modelo instanceof Map<?, ?> m) y.createSection(nova, m);
                    else y.set(nova, modelo);
                    JsonObject valores = a.has("valores") && a.get("valores").isJsonObject() ? a.getAsJsonObject("valores") : new JsonObject();
                    for (var p : c.pedir.entrySet()) {
                        JsonElement v = valores.get(p.getKey());
                        if (v == null || v.isJsonNull() || (v.isJsonPrimitive() && v.getAsString().isBlank())) {
                            throw new IllegalArgumentException(tr("preencha: {campo}", "campo", tr(p.getValue())));
                        }
                        String alvo = p.getKey().isEmpty() ? nova : nova + "." + p.getKey();
                        y.set(alvo, converter(y.get(alvo), v));
                    }
                }
            } catch (IllegalArgumentException ex) {
                y.set(nova, null);
                falha(a, "adicionar", ex.getMessage());
                return;
            }
            alterados.add(arquivo);
            sucesso(a, "adicionar");
        }

        void definir(JsonObject a) {
            String arquivo = texto(a, "arquivo"), caminho = texto(a, "caminho");
            YamlConfiguration referencia = permitidos.get(arquivo);
            if (referencia == null) {
                falha(a, "definir", "arquivo não pode ser alterado pelo configurador");
                return;
            }
            Colecao c = colecaoQueContem(arquivo, caminho);
            YamlConfiguration y = null;
            Object atual;
            if (c != null) {
                y = disco(arquivo);
                materializar(arquivo, y, c.caminho);
                String resto = caminho.substring(c.caminho.length() + 1);
                int ponto = resto.indexOf('.');
                String entrada = ponto < 0 ? resto : resto.substring(0, ponto);
                String rel = ponto < 0 ? "" : resto.substring(ponto + 1);
                if (!y.contains(c.caminho + "." + entrada, true)) {
                    falha(a, "definir", tr("{item} \"{chave}\" não existe mais (talvez tenha sido removido)", "item", tr(c.item), "chave", entrada));
                    return;
                }
                if (c.ocultos.contains(rel) || c.ocultos.stream().anyMatch(o -> rel.startsWith(o + "."))) {
                    falha(a, "definir", "esta opção só muda pelo jogo");
                    return;
                }
                atual = y.contains(caminho, true) ? y.get(caminho) : referencia.get(caminho);
            } else if (arquivo.startsWith("dados/")) {
                atual = null;
            } else {
                atual = referencia.contains(caminho) ? referencia.get(caminho) : null;
            }
            if (atual == null || atual instanceof ConfigurationSection) {
                falha(a, "definir", "opção não existe neste arquivo");
                return;
            }
            Object novo;
            try {
                novo = converter(atual, a.get("valor"));
            } catch (IllegalArgumentException ex) {
                falha(a, "definir", ex.getMessage());
                return;
            }
            if (y == null) y = disco(arquivo);
            y.set(caminho, novo);
            alterados.add(arquivo);
            sucesso(a, "definir");
            if (caminho.startsWith("comandos.") || (arquivo.equals("config.yml") && caminho.startsWith("modulos."))) reiniciar = true;
        }

        void remover(JsonObject a) {
            String arquivo = texto(a, "arquivo"), caminho = texto(a, "caminho");
            Colecao c = colecao(arquivo, caminho);
            if (c == null || !permitidos.containsKey(arquivo)) {
                falha(a, "remover", "esta lista não pode ser alterada pelo configurador");
                return;
            }
            String chave = texto(a, "chave");
            YamlConfiguration y = disco(arquivo);
            materializar(arquivo, y, caminho);
            if (chave.isEmpty() || !y.contains(caminho + "." + chave, true)) {
                falha(a, "remover", tr("{item} \"{chave}\" não existe mais (talvez já tenha sido removido)", "item", tr(c.item), "chave", chave));
                return;
            }
            y.set(caminho + "." + chave, null);
            alterados.add(arquivo);
            sucesso(a, "remover");
            if (c.reinicioAoRemover) reiniciar = true;
        }
    }

    private static String texto(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private void aplicar(File f) {
        String id = "?";
        Rodada r = new Rodada();
        try {
            JsonObject raiz = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            id = raiz.has("id") ? raiz.get("id").getAsString() : "?";
            List<JsonObject> adicionar = new ArrayList<>(), definir = new ArrayList<>(), remover = new ArrayList<>();
            for (JsonElement el : raiz.getAsJsonArray("alteracoes")) {
                JsonObject a = el.getAsJsonObject();
                switch (texto(a, "op")) {
                    case "adicionar" -> adicionar.add(a);
                    case "remover" -> remover.add(a);
                    case "logo" -> r.logo(a);
                    default -> definir.add(a);
                }
            }
            // ordem: criar entradas novas, depois mudar valores (inclusive das novas), por último apagar
            adicionar.forEach(r::adicionar);
            definir.forEach(r::definir);
            remover.forEach(r::remover);

            // grava (com cópia de segurança do arquivo anterior)
            File backup = new File(pastaEditor(), "backup");
            for (String arq : r.alterados) {
                File destino = new File(plugin.getDataFolder(), arq);
                if (destino.isFile()) {
                    File copia = new File(backup, arq.replace('/', '_') + ".bak");
                    Files.createDirectories(copia.getParentFile().toPath());
                    Files.copy(destino.toPath(), copia.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                r.lidos.get(arq).options().width(4096); // não quebra mensagens longas em várias linhas
                r.lidos.get(arq).save(destino);
            }
        } catch (IOException | RuntimeException ex) {
            r.erros.add(erro("-", "-", tr("arquivo de alterações inválido: {erro}", "erro", ex.getMessage())));
            r.ok.clear();
        } finally {
            try {
                Files.deleteIfExists(f.toPath());
            } catch (IOException ignorado) {
                f.deleteOnExit();
            }
        }

        if (!r.ok.isEmpty()) {
            plugin.recarregar(); // reaplica tudo (inclui regenerar este configurador e a documentação)
            plugin.getLogger().info("Configurador: " + r.ok.size() + " alteração(ões) aplicada(s) em " + String.join(", ", r.alterados)
                    + (r.reiniciar ? " (algumas só valem após reiniciar o servidor)" : "") + ".");
        }
        if (!r.erros.isEmpty()) plugin.getLogger().warning("Configurador: " + r.erros.size() + " alteração(ões) recusada(s). Veja editor/resultado.json.");

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("id", id);
        res.put("ok", r.ok);
        res.put("erros", r.erros);
        res.put("reiniciar", r.reiniciar);
        res.put("quando", new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
        StringBuilder sb = new StringBuilder();
        Documentacao.escrever(res, sb);
        try {
            Files.createDirectories(pastaEditor().toPath());
            Files.writeString(pastaEditor().toPath().resolve("resultado.json"), sb, StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Configurador: não foi possível gravar editor/resultado.json", e);
        }
    }

    /** Texto fixo no idioma das páginas, com {chave} trocadas pelos valores (pares chave, valor). */
    private String tr(String portugues, Object... kv) {
        String s = PaginasIdioma.t(plugin, portugues);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", String.valueOf(kv[i + 1]));
        return s;
    }

    private static Map<String, Object> erro(String arquivo, String caminho, String motivo) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("arquivo", arquivo);
        o.put("caminho", caminho);
        o.put("motivo", motivo);
        return o;
    }

    /** Converte o valor vindo da página para o mesmo tipo do valor atual (recusa tipos errados). */
    static Object converter(Object atual, JsonElement valor) {
        if (valor == null || valor.isJsonNull()) throw new IllegalArgumentException("valor vazio");
        if (atual instanceof Boolean) {
            if (valor.isJsonPrimitive() && valor.getAsJsonPrimitive().isBoolean()) return valor.getAsBoolean();
            throw new IllegalArgumentException("esperava ligado/desligado (true/false)");
        }
        if (atual instanceof Integer || atual instanceof Long || atual instanceof Short) {
            if (!valor.isJsonPrimitive() || !valor.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("esperava um número inteiro");
            double d = valor.getAsDouble();
            if (d != Math.rint(d)) throw new IllegalArgumentException("esperava um número inteiro (sem vírgula)");
            long l = (long) d;
            return (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) ? (Object) (int) l : (Object) l;
        }
        if (atual instanceof Number) {
            if (!valor.isJsonPrimitive() || !valor.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("esperava um número");
            return valor.getAsDouble();
        }
        if (atual instanceof List<?>) {
            List<String> l = new ArrayList<>();
            if (valor.isJsonArray()) {
                for (JsonElement x : valor.getAsJsonArray()) l.add(x.getAsString());
            } else if (valor.isJsonPrimitive()) {
                for (String linha : valor.getAsString().split("\n", -1)) l.add(linha); // mensagem em várias linhas
            } else {
                throw new IllegalArgumentException("esperava uma lista");
            }
            return l;
        }
        if (valor.isJsonPrimitive()) return valor.getAsString();
        throw new IllegalArgumentException("esperava um texto");
    }
}
