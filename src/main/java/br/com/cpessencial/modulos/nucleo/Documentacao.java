package br.com.cpessencial.modulos.nucleo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Comando;
import br.com.cpessencial.core.GrupoDef;
import br.com.cpessencial.core.GruposPermissao;
import br.com.cpessencial.core.Modulo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * Gera plugins/cpEssencial/DOCUMENTACAO.html: uma página interativa (abre no navegador, sem internet)
 * montada a partir do que está realmente carregado — módulos, nomes de comandos configurados,
 * opções e mensagens atuais e permissões do plugin.yml.
 * O visual fica em resources/docs/template.html; aqui só montamos os dados (JSON) e injetamos.
 * É recriado a cada início do servidor e a cada /cpessencial recarregar.
 */
public final class Documentacao {

    public static final String ARQUIVO = "DOCUMENTACAO.html";
    private static final String ARQUIVO_ANTIGO = "DOCUMENTACAO.txt";
    private static final String MODELO = "docs/template.html";
    private static final String MARCADOR = "/*__DADOS__*/null";
    /** Logo que o dono do servidor enviou pelo configurador (ou colocou na pasta). Sem ele: o logo do cpEssencial. */
    static final String ARQUIVO_LOGO = "logo.png";

    /** O logo enviado, como data URL para as páginas, ou null para usar o padrão (que fica dentro das páginas). */
    static String logoPersonalizado(CpEssencial plugin) {
        java.io.File f = new java.io.File(plugin.getDataFolder(), ARQUIVO_LOGO);
        if (!f.isFile() || f.length() > 1024 * 1024) return null;
        try {
            return "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(f.toPath()));
        } catch (IOException e) {
            return null;
        }
    }
    private static final int LIMITE_VALOR = 600;


    /** Resumo exibido nos cartões de cada módulo (módulos novos sem resumo ficam em branco). */
    static final Map<String, String> RESUMOS = Map.ofEntries(
            Map.entry("teleporte", "Teleporte administrativo, pedidos de TPA entre jogadores e /voltar. Casas (/casa, /sethome) com menu."),
            Map.entry("tempo", "Horário e clima com comandos simples: /dia, /noite, /sol, /chuva, /tempo 18:30…"),
            Map.entry("cura", "/curar e /alimentar, para você ou para outros jogadores."),
            Map.entry("eventos", "Mensagens de entrada e saída por grupo, boas-vindas, título e som, e mensagens de morte por causa, com variações, a arma de quem matou, quem vê e sequências de abates."),
            Map.entry("warps", "Warps com menu (GUI), personalização completa e portais que levam até a warp."),
            Map.entry("punicoes", "Kick, ban, tempban e ban de IP com telas personalizadas e modo silencioso."),
            Map.entry("inventario", "Ver/editar inventários e baús do fim de outros jogadores, limpar inventário, reparar itens (/reparar), apagar itens na lixeira (/lixeira) e ferramentas de itens para admins: /dar, /item (com a sintaxe completa do Minecraft), /encantar, /renomear, /lore, /editaritem (todas as propriedades do item) e /tiraritem."),
            Map.entry("playtime", "Tempo de jogo de cada jogador e ranking dos mais ativos."),
            Map.entry("cluster", "Quebra o veio de minério inteiro, a árvore inteira (com replantio) ou outros grupos de blocos de uma vez, com a ferramenta certa. Cada jogador escolhe no /cluster."),
            Map.entry("vitrine", "Como o servidor aparece na lista de servidores: vários MOTDs centralizados, ícones, contagem personalizada, o popup ao passar o mouse na contagem (um texto com as informações do servidor ou a lista de quem está online, com apelidos, tags e ordem por grupo) e modo manutenção."),
            Map.entry("entidades", "Remove de uma vez mobs, itens no chão, xp, flechas, barcos… no mundo, num raio ou em todos os mundos, protegendo pets e mobs com nome."),
            Map.entry("spawn", "Spawn principal, de novatos e por grupo, com menu, o que fazer ao entrar e ao renascer e resgate do void."),
            Map.entry("cadeia", "Prenda jogadores em celas, com tempo, motivo, restrições configuráveis, histórico e menus para a equipe."),
            Map.entry("discord", "Liga o servidor a um Discord: chat dos dois lados (com a cabeça do jogador), entradas, saídas, mortes e conquistas no Discord, status do bot, comandos no Discord (/lista, /vincular, /executar), cópia do console e vínculo de contas com cargos."),
            Map.entry("chat", "Ferramentas para organizar e acompanhar o chat, sem mudar o formato das mensagens (funciona com qualquer plugin de chat): limpar o chat (o seu ou o de todos), travar, chat lento, bloquear repetição, ver os comandos que os outros digitam e as últimas mensagens de um jogador."),
            Map.entry("gestao", "Comandos da equipe para cuidar dos jogadores: invisível (/vanish), modo deus, voo, velocidade, modo de jogo, silenciar no chat, /visto, /info, /sudo, anúncios, tirar todos do servidor, jogadores por perto e mais."),
            Map.entry("nick", "Apelidos no chat e no TAB: cores, hex, formatação e gradiente por permissão (até cor por cor), prefixo de apelido, regras contra nomes falsos ou proibidos e o apelido valendo nos comandos (/tp Pedrinho)."),
            Map.entry("kits", "Kits de itens com menu, tempo de espera, uso único e permissão própria por kit; admins montam os itens num editor dentro do jogo."),
            Map.entry("autenticacao", "Registro e login com senha para servidores offline-mode: tela de senha antes de entrar no mundo (ou dentro dele, com o jogador travado), sessão por IP, recuperação por e-mail e /contas para admins."),
            Map.entry("tutorial", "/ajuda com menu ou texto do jeito que você quiser e /tutorial: um passeio guiado com câmera pelos pontos do servidor."),
            Map.entry("aliases", "Atalhos para qualquer comando do servidor (Minecraft, Paper ou plugins), como /gm para /gamemode."),
            Map.entry("geral", "Comando /cpessencial, prefixo das mensagens, módulos ligados e mensagens gerais."));

    private final CpEssencial plugin;
    private final Map<String, Permission> perms = new LinkedHashMap<>();
    /** permissão -> menor grupo pronto que a recebe */
    private final Map<String, String> grupoMinimo = new LinkedHashMap<>();

    /** Textos de ajuda (guia de cada módulo, parâmetros e exemplos dos comandos) — docs/ajuda.yml no .jar. */
    private final YamlConfiguration ajuda;
    private final Variaveis variaveis;

    private Documentacao(CpEssencial plugin) {
        this.plugin = plugin;
        perms.putAll(plugin.grupos().permissoes());
        grupoMinimo.putAll(plugin.grupos().mapa());
        // textos de ajuda no idioma escolhido (docs/ajuda_<idioma>.yml; o que faltar vem do português)
        this.ajuda = PaginasIdioma.ajuda(plugin);
        this.variaveis = new Variaveis(plugin);
    }

    /** Guia "Como funciona" do módulo (lista de linhas; "# " = subtítulo, "- " = item). */
    private List<String> guia(String idModulo) {
        return ajuda.getStringList("modulos." + idModulo + ".guia");
    }

    private static final java.util.regex.Pattern ARGUMENTO = java.util.regex.Pattern.compile("<([^<>]*)>|\\[([^\\[\\]]*)]");

    /** Cada parâmetro da sintaxe do comando, na ordem, com obrigatoriedade e explicação (docs/ajuda.yml). */
    private List<Object> parametros(String idModulo, Comando c) {
        List<Object> l = new ArrayList<>();
        ConfigurationSection s = ajuda.getConfigurationSection("modulos." + idModulo + ".comandos." + c.id() + ".parametros");
        // a explicação é procurada pelo nome original (português); o nome mostrado vem da sintaxe no
        // idioma escolhido (ex.: <jogador> -> <player>), quando ela tem as mesmas partes
        List<String> traduzidos = new ArrayList<>();
        java.util.regex.Matcher mt = ARGUMENTO.matcher(c.uso());
        while (mt.find()) traduzidos.add(mt.group(1) != null ? mt.group(1) : mt.group(2));
        List<String> originais = new ArrayList<>();
        java.util.regex.Matcher mo = ARGUMENTO.matcher(c.usoOriginal());
        while (mo.find()) originais.add(mo.group(1) != null ? mo.group(1) : mo.group(2));
        boolean usarTraducao = traduzidos.size() == originais.size();
        java.util.regex.Matcher m = ARGUMENTO.matcher(c.usoOriginal());
        int i = 0;
        while (m.find()) {
            boolean obrigatorio = m.group(1) != null;
            String nome = obrigatorio ? m.group(1) : m.group(2);
            String mostrado = usarTraducao ? traduzidos.get(i) : nome;
            i++;
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("nome", mostrado);
            p.put("obrigatorio", obrigatorio);
            p.put("opcoes", List.of(mostrado.split("\\|")));
            List<String> desc = new ArrayList<>();
            if (s != null && s.isList(nome)) desc.addAll(s.getStringList(nome));
            else if (s != null && s.isString(nome)) desc.add(s.getString(nome));
            p.put("descricao", desc);
            l.add(p);
        }
        return l;
    }

    /** Exemplos prontos do comando, já com o nome que o comando tem no servidor. */
    private List<Object> exemplos(String idModulo, Comando c, String rotulo) {
        List<Object> l = new ArrayList<>();
        for (Object o : ajuda.getList("modulos." + idModulo + ".comandos." + c.id() + ".exemplos", List.of())) {
            if (!(o instanceof List<?> par) || par.size() < 2) continue;
            String args = String.valueOf(par.get(0)).trim();
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("comando", "/" + rotulo + (args.isEmpty() ? "" : " " + args));
            e.put("texto", String.valueOf(par.get(1)));
            l.add(e);
        }
        return l;
    }

    /** Montagem em andamento (uma por vez: um novo pedido cancela a anterior). */
    private static br.com.cpessencial.core.Agenda.Tarefa montando;

    /**
     * Gera o DOCUMENTACAO.html. Os dados do plugin são lidos no tick do servidor, mas aos poucos (no máximo ~2 ms por
     * tick: cabeçalho, um módulo por vez, permissões, pacotes); a tradução, a montagem e a gravação da página vão para
     * fora do tick. Com o plugin desligando, faz tudo na hora.
     */
    public static void gerar(CpEssencial plugin) {
        if (!plugin.configPrincipal().yaml().getBoolean("gerar-documentacao", true)) return;
        String recurso = PaginasIdioma.recurso(plugin, "docs/template", ".html"); // no idioma escolhido
        Map<String, Object> d = new LinkedHashMap<>();
        java.util.Iterator<Runnable> passos = passos(plugin, d).iterator();
        Runnable fim = () -> gravar(plugin, recurso, d);
        if (montando != null) montando.cancel();
        montando = null;
        if (!plugin.isEnabled()) {
            try {
                while (passos.hasNext()) passos.next().run();
                fim.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Não foi possível gerar " + ARQUIVO, e);
            }
            return;
        }
        int[] etapa = {0};
        br.com.cpessencial.core.Agenda.Tarefa[] tarefa = new br.com.cpessencial.core.Agenda.Tarefa[1];
        tarefa[0] = br.com.cpessencial.core.Agenda.repetir(plugin, () -> {
            long inicio = System.nanoTime();
            try {
                while (passos.hasNext()) {
                    long p = System.nanoTime();
                    passos.next().run();
                    etapa[0]++;
                    if (System.nanoTime() - p > 5_000_000L) br.com.cpessencial.core.Medidor.registrar("documentacao: etapa " + etapa[0], System.nanoTime() - p);
                    if (System.nanoTime() - inicio > 2_000_000L) {
                        br.com.cpessencial.core.Medidor.registrar("documentacao (parte)", System.nanoTime() - inicio);
                        return; // continua no próximo tick
                    }
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Não foi possível gerar " + ARQUIVO, e);
            }
            tarefa[0].cancel();
            if (montando == tarefa[0]) montando = null;
            br.com.cpessencial.core.Medidor.registrar("documentacao (fim)", System.nanoTime() - inicio);
            if (!passos.hasNext()) fim.run();
        }, 1L, 1L);
        montando = tarefa[0];
    }

    /** Tradução, montagem e gravação da página (centenas de KB): fora do tick do servidor. */
    private static void gravar(CpEssencial plugin, String recurso, Map<String, Object> dados) {
        Path pasta = plugin.getDataFolder().toPath();
        br.com.cpessencial.core.ConfigArquivo.naFila(() -> {
            try (InputStream in = plugin.getResource(recurso)) {
                if (in == null) throw new IOException("modelo " + recurso + " não encontrado no .jar");
                String modelo = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                StringBuilder json = new StringBuilder(64 * 1024);
                escrever(PaginasIdioma.traduzir(plugin, dados), json);
                Files.createDirectories(pasta);
                Files.writeString(pasta.resolve(ARQUIVO), modelo.replace(MARCADOR, json), StandardCharsets.UTF_8);
                Files.deleteIfExists(pasta.resolve(ARQUIVO_ANTIGO)); // versão antiga em texto
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Não foi possível gerar " + ARQUIVO, e);
            }
        });
    }

    // ------------------------------------------------------------------ dados

    /** As etapas da leitura dos dados (cada uma pequena), que enchem o mapa d na ordem da página. */
    private static List<Runnable> passos(CpEssencial plugin, Map<String, Object> d) {
        List<Modulo> modulos = new ArrayList<>();
        Modulo nucleo = null;
        for (Modulo m : plugin.modulos()) {
            if (m instanceof NucleoModulo) nucleo = m;
            else modulos.add(m);
        }
        Documentacao[] doc = new Documentacao[1];
        List<Object> lista = new ArrayList<>();
        Set<String> usados = new java.util.HashSet<>();
        Set<String> ids = new LinkedHashSet<>();
        List<Runnable> p = new ArrayList<>();
        p.add(() -> {
            for (Modulo m : plugin.modulos()) m.garantirComandos();
            doc[0] = new Documentacao(plugin);
            usados.addAll(plugin.rotulosUsados());
            modulos.forEach(m -> ids.add(m.id()));
            d.put("versao", plugin.getPluginMeta().getVersion());
            d.put("gerado", new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()));
            d.put("atualizacao", br.com.cpessencial.core.Atualizador.paraPaginas()); // versão nova (null = nenhuma)
            d.put("categorias", categorias());
            d.put("prefixo", plugin.configPrincipal().yaml().getString("prefixo", ""));
            d.put("paleta", br.com.cpessencial.core.Texto.cores());
            d.put("servidor", br.com.cpessencial.core.Texto.servidor());
            d.put("idioma", plugin.idioma().codigo());
            d.put("logo", logoPersonalizado(plugin)); // null = logo padrão do cpEssencial
            d.put("modulos", lista);
        });
        for (Modulo m : modulos) p.add(() -> lista.add(doc[0].modulo(m, usados)));
        if (nucleo != null) {
            Modulo n = nucleo;
            p.add(() -> lista.add(doc[0].geral(n)));
        }
        p.add(() -> d.put("permissoes", doc[0].permissoes(ids)));
        p.add(() -> d.put("grupos", doc[0].grupos()));
        p.addAll(IdsMinecraft.passos(d)); // página "IDs do Minecraft" (montada uma vez, em partes)
        return p;
    }

    /** Categorias de módulos, na ordem (para agrupar o menu lateral das páginas). */
    static List<Object> categorias() {
        List<Object> l = new ArrayList<>();
        for (br.com.cpessencial.core.Categoria c : br.com.cpessencial.core.Categoria.values()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("nome", c.nome());
            o.put("descricao", c.descricao());
            l.add(o);
        }
        return l;
    }

    private Map<String, Object> modulo(Modulo m, Set<String> usados) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", m.id());
        r.put("nome", m.nome());
        r.put("resumo", RESUMOS.getOrDefault(m.id(), ""));
        r.put("categoria", m.categoria().nome());
        r.put("ativo", m.ativo());
        r.put("arquivo", m.caminhoArquivo());
        r.put("ajuda", m.ativo() ? plugin.comandoAjuda(m) : null);
        r.put("guia", guia(m.id()));
        r.put("comandos", comandos(m, m.id()));
        List<Object> opcoes = new ArrayList<>();
        opcoes(m.conf(), "configuracoes.", "", Set.of(), opcoes);
        r.put("opcoes", opcoes);
        r.put("mensagens", mensagens(m.id()));
        r.put("variaveis", variaveis(m.id(), m.conf()));
        return r;
    }

    /** O "módulo" Geral: config.yml + /cpessencial. */
    private Map<String, Object> geral(Modulo nucleo) {
        YamlConfiguration cfg = plugin.configPrincipal().yaml();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", "geral");
        r.put("nome", "Geral");
        r.put("resumo", RESUMOS.get("geral"));
        r.put("ativo", true);
        r.put("arquivo", "config.yml");
        r.put("ajuda", "/cpessencial comandos");
        r.put("guia", guia("geral"));
        r.put("comandos", comandos(nucleo, "geral"));
        List<Object> opcoes = new ArrayList<>();
        opcoes(cfg, "", "", Set.of("mensagens", br.com.cpessencial.core.VersaoArquivos.CHAVE), opcoes);
        r.put("opcoes", opcoes);
        r.put("mensagens", mensagens("geral"));
        r.put("variaveis", variaveis("geral", null));
        return r;
    }

    private List<Object> comandos(Modulo m, String idAjuda) {
        List<Object> lista = new ArrayList<>();
        for (Comando c : m.comandos()) {
            List<String> ap = m.apelidos(c);
            Map<String, Object> o = new LinkedHashMap<>();
            String nome = ap.isEmpty() ? c.id() : ap.getFirst();
            o.put("id", c.id());
            o.put("nome", nome);
            o.put("parametros", parametros(idAjuda, c));
            o.put("exemplos", exemplos(idAjuda, c, nome));
            o.put("apelidos", ap.size() > 1 ? ap.subList(1, ap.size()) : List.of());
            o.put("uso", c.uso());
            o.put("descricao", c.descricao());
            o.put("permissao", c.permission());
            o.put("grupo", c.permission() == null ? null : grupoMinimo.get(c.permission()));
            o.put("ligado", !ap.isEmpty());
            lista.add(o);
        }
        return lista;
    }

    /** Achata uma seção do .yml em linhas (seções viram cabeçalhos), com os comentários do arquivo. */
    private void opcoes(ConfigurationSection secao, String raizCaminho, String prefixoChave, Set<String> ignorar, List<Object> saida) {
        Set<String> chaves = new LinkedHashSet<>(secao.getKeys(false));
        ConfigurationSection padrao = secao.getDefaultSection();
        if (padrao != null) chaves.addAll(padrao.getKeys(false)); // opções novas que o arquivo antigo ainda não tem
        for (String k : chaves) {
            if (prefixoChave.isEmpty() && ignorar.contains(k)) continue;
            String chave = prefixoChave + k;
            String descricao = comentario(secao, padrao, k);
            Object v = secao.get(k);
            if (v instanceof ConfigurationSection filho) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("chave", chave);
                o.put("caminho", raizCaminho + chave);
                o.put("secao", true);
                o.put("descricao", descricao);
                saida.add(o);
                opcoes(filho, raizCaminho, chave + ".", ignorar, saida);
                continue;
            }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("chave", chave);
            o.put("caminho", raizCaminho + chave);
            o.put("secao", false);
            o.put("tipo", v instanceof Boolean ? "bool" : v instanceof Number ? "num" : v instanceof List<?> ? "lista" : "txt");
            // segredos (senha do e-mail, token do Discord) nunca vão para a página
            o.put("valor", segredo(raizCaminho + chave) && v != null && !String.valueOf(v).isEmpty() ? "••••••••" : valor(v));
            o.put("descricao", descricao);
            saida.add(o);
        }
    }

    /** Opções secretas (senha do e-mail, token do bot do Discord): o valor nunca aparece nas páginas. */
    static boolean segredo(String caminho) {
        return caminho.endsWith("email.senha") || caminho.endsWith("configuracoes.token")
                || caminho.equals("banco-de-dados.senha") || caminho.equals("banco-de-dados.uri");
    }

    static String comentario(ConfigurationSection secao, ConfigurationSection padrao, String k) {
        return comentario(secao, padrao, k, " ");
    }

    /** Comentário do .yml acima da chave (sem linhas decorativas), com as linhas unidas por {@code separador}. */
    private static final java.util.regex.Pattern ENFEITE_INICIO = java.util.regex.Pattern.compile("^[═─=_*#-]{3,}\\s*");
    private static final java.util.regex.Pattern ENFEITE_FIM = java.util.regex.Pattern.compile("\\s*[═─=_*#-]{3,}$");

    static String comentario(ConfigurationSection secao, ConfigurationSection padrao, String k, String separador) {
        List<String> linhas = secao.getComments(k);
        if ((linhas == null || linhas.isEmpty()) && padrao != null) linhas = padrao.getComments(k);
        if ((linhas == null || linhas.isEmpty())) linhas = secao.getInlineComments(k);
        if (linhas == null) return "";
        List<String> uteis = new ArrayList<>();
        for (String l : linhas) {
            if (l == null) continue;
            String t = l.trim();
            t = ENFEITE_FIM.matcher(ENFEITE_INICIO.matcher(t).replaceAll("")).replaceAll("");
            if (t.isEmpty() || t.chars().allMatch(ch -> "═─=-_*#".indexOf(ch) >= 0 || Character.isWhitespace(ch))) continue;
            uteis.add(t);
        }
        return String.join(separador, uteis);
    }

    private static String valor(Object v) {
        String s;
        if (v == null) s = "";
        else if (v instanceof List<?> l) {
            List<String> partes = new ArrayList<>();
            for (Object x : l) partes.add(String.valueOf(x));
            s = String.join("\n", partes);
        } else s = String.valueOf(v);
        return s.length() > LIMITE_VALOR ? s.substring(0, LIMITE_VALOR) + "…" : s;
    }

    /** Mensagens do módulo no idioma escolhido (idiomas/<idioma>.yml, seção do módulo). */
    private List<Object> mensagens(String secao) {
        List<Object> lista = new ArrayList<>();
        Map<String, String> textos = new LinkedHashMap<>();
        ConfigurationSection s = plugin.idioma().yaml().getConfigurationSection(secao);
        if (s != null) Variaveis.textos(s, "", textos);
        for (var e : textos.entrySet()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("chave", e.getKey());
            o.put("texto", e.getValue());
            // de onde vem a mensagem (comentário acima dela no arquivo do idioma)
            o.put("descricao", s == null ? "" : comentario(s, s.getDefaultSection(), e.getKey()));
            // as variáveis vêm do texto padrão (o que o plugin realmente preenche), mesmo se o texto atual não usar
            String padrao = plugin.idioma().padrao(secao, e.getKey());
            o.put("variaveis", Variaveis.de(padrao != null ? padrao : e.getValue()));
            lista.add(o);
        }
        return lista;
    }

    /**
     * Variáveis do módulo (página "Variáveis"): cada uma com a explicação e onde aparece —
     * nas mensagens (idioma) e nos textos das opções do módulo.
     */
    private List<Object> variaveis(String secao, ConfigurationSection opcoes) {
        Map<String, Set<String>> onde = new LinkedHashMap<>();
        Map<String, String> textos = new LinkedHashMap<>();
        ConfigurationSection base = plugin.idioma().base().getConfigurationSection(secao);
        if (base != null) Variaveis.textos(base, "", textos);
        for (var e : textos.entrySet()) Variaveis.juntar(onde, e.getValue(), "mensagem " + e.getKey());
        if (opcoes != null) {
            Map<String, String> ops = new LinkedHashMap<>();
            Variaveis.textos(opcoes, "", ops);
            for (var e : ops.entrySet()) Variaveis.juntar(onde, e.getValue(), "opção " + e.getKey());
        }
        List<Object> l = new ArrayList<>();
        for (var e : onde.entrySet()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("nome", e.getKey());
            o.put("descricao", variaveis.descricao(secao, e.getKey()));
            o.put("onde", new ArrayList<>(e.getValue()));
            l.add(o);
        }
        return l;
    }

    private List<Object> permissoes(Set<String> ids) {
        List<Object> lista = new ArrayList<>();
        for (Permission p : perms.values()) {
            String n = p.getName();
            if (n.startsWith(GrupoDef.PREFIXO) || n.startsWith(GrupoDef.PREFIXO_ANTIGO)) continue;
            String modulo = "geral";
            for (String id : ids) {
                if (n.startsWith("cpessencial." + id + ".")) {
                    modulo = id;
                    break;
                }
            }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("nome", n);
            o.put("descricao", p.getDescription() == null ? "" : p.getDescription());
            o.put("padrao", padrao(p.getDefault()));
            o.put("grupo", grupoMinimo.get(n));
            o.put("modulo", modulo);
            o.put("curinga", n.endsWith(".*"));
            o.put("grupos", gruposCom(n));
            lista.add(o);
        }
        if (ids.contains("warps")) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("nome", "cpessencial.warps.warp.<nome>");
            o.put("descricao", "Acesso a uma warp privada específica (ex.: cpessencial.warps.warp.loja)");
            o.put("padrao", "");
            List<String> comWarps = gruposCom("cpessencial.warps.warp.*");
            o.put("grupo", comWarps.isEmpty() ? null : comWarps.getFirst());
            o.put("modulo", "warps");
            o.put("curinga", false);
            o.put("virtual", true);
            o.put("grupos", comWarps);
            lista.add(o);
        }
        if (ids.contains("nick")) {
            // permissões de uma cor ou de um formato só
            for (String[] v : new String[][]{
                    {"cpessencial.nick.cor.<cor>", "Só uma cor no apelido (ex.: cpessencial.nick.cor.red, .gold, .aqua; os nomes das 16 cores do Minecraft)"},
                    {"cpessencial.nick.formato.<formato>", "Só um formato no apelido: negrito, italico, sublinhado ou riscado (ex.: cpessencial.nick.formato.negrito)"}}) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("nome", v[0]);
                o.put("descricao", v[1]);
                o.put("padrao", "");
                o.put("grupo", null);
                o.put("modulo", "nick");
                o.put("curinga", false);
                o.put("virtual", true);
                o.put("grupos", List.of());
                lista.add(o);
            }
        }
        return lista;
    }

    /** Ids dos grupos que acabam recebendo a permissão (herança e curingas já resolvidos). */
    private List<String> gruposCom(String permissao) {
        List<String> l = new ArrayList<>();
        for (GrupoDef g : plugin.grupos().grupos()) if (plugin.grupos().conteudo(g.id()).contains(permissao)) l.add(g.id());
        return l;
    }

    /** Grupos do grupos.yml, na ordem do arquivo (do menor para o maior). */
    private List<Object> grupos() {
        List<Object> lista = new ArrayList<>();
        GruposPermissao gp = plugin.grupos();
        for (GrupoDef g : gp.grupos()) {
            List<Object> adiciona = new ArrayList<>();
            for (var e : grupoMinimo.entrySet()) {
                String n = e.getKey();
                if (!e.getValue().equals(g.id()) || n.startsWith(GrupoDef.PREFIXO) || n.endsWith(".*")) continue;
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("nome", n);
                Permission pp = perms.get(n);
                a.put("descricao", pp == null || pp.getDescription() == null ? "" : pp.getDescription());
                adiciona.add(a);
            }
            List<Object> retira = new ArrayList<>();
            for (String p : g.permissoes()) if (p.startsWith("-")) retira.add(p.substring(1));
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", g.id());
            o.put("nome", g.nome());
            o.put("perm", g.permissao());
            o.put("descricao", g.descricao());
            o.put("padrao", padrao(g.padrao()));
            o.put("herda", g.herda());
            o.put("servidor", g.noServidor());
            o.put("tudo", gp.conteudo(g.id()).contains("cpessencial.*"));
            o.put("total", gp.conteudo(g.id()).stream().filter(n -> !n.startsWith(GrupoDef.PREFIXO) && !n.endsWith(".*")).count());
            o.put("adiciona", adiciona);
            o.put("retira", retira);
            lista.add(o);
        }
        return lista;
    }

    // ------------------------------------------------------------------ permissões

    private static String padrao(PermissionDefault d) {
        return switch (d) {
            case TRUE -> "Todos têm por padrão";
            case OP -> "OPs têm por padrão";
            case NOT_OP -> "Quem não é OP tem por padrão";
            case FALSE -> "Ninguém tem por padrão";
        };
    }

    // ------------------------------------------------------------------ JSON

    /** JSON mínimo e seguro para colocar dentro de &lt;script&gt; (escapa &lt; e quebras de linha especiais). */
    static void escrever(Object o, StringBuilder sb) {
        switch (o) {
            case null -> sb.append("null");
            case String s -> texto(s, sb);
            case Boolean b -> sb.append(b);
            case Number n -> sb.append(n);
            case Map<?, ?> m -> {
                sb.append('{');
                boolean primeiro = true;
                for (var e : m.entrySet()) {
                    if (!primeiro) sb.append(',');
                    primeiro = false;
                    texto(String.valueOf(e.getKey()), sb);
                    sb.append(':');
                    escrever(e.getValue(), sb);
                }
                sb.append('}');
            }
            case Iterable<?> it -> {
                sb.append('[');
                boolean primeiro = true;
                for (Object x : it) {
                    if (!primeiro) sb.append(',');
                    primeiro = false;
                    escrever(x, sb);
                }
                sb.append(']');
            }
            default -> texto(o.toString(), sb);
        }
    }

    private static void texto(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '<' -> sb.append("\\u003c");
                case '>' -> sb.append("\\u003e");
                case '&' -> sb.append("\\u0026");
                case ' ' -> sb.append("\\u2028");
                case ' ' -> sb.append("\\u2029");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
