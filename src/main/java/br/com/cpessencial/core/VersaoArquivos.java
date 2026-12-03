package br.com.cpessencial.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versão dos arquivos de configuração (config.yml e modulos/*.yml).
 * <p>
 * Cada arquivo tem, no topo, {@code versao-do-arquivo: N}. O arquivo de dentro do .jar diz qual é a versão
 * atual; quando o do servidor é mais antigo (ou não tem a chave, versão 0), o plugin:
 * <ol>
 *   <li>guarda uma cópia do arquivo antigo em backups/ ;</li>
 *   <li>roda as migrações registradas para cada versão intermediária ({@link #migracao});</li>
 *   <li>acrescenta as opções novas que o arquivo do servidor ainda não tem, com os comentários do .jar
 *       (sem mexer no que o dono do servidor mudou, e sem recriar itens das listas que ele apagou);</li>
 *   <li>grava a versão nova no topo do arquivo.</li>
 * </ol>
 * Ao mudar um arquivo de configuração numa versão nova do plugin: aumente o {@code versao-do-arquivo} dele
 * no .jar e, se uma opção mudou de nome ou de formato, registre uma migração.
 */
public final class VersaoArquivos {

    private VersaoArquivos() {}

    public static final String CHAVE = "versao-do-arquivo";
    private static final String COMENTARIO = "# Versão deste arquivo: o plugin usa para atualizá-lo sozinho em versões novas (não mude).";

    /** Listas que o dono do servidor cria e apaga: ao atualizar, só são criadas se não existirem. */
    private static final Map<String, List<String>> LISTAS_DO_DONO = Map.of(
            "modulos/tutorial.yml", List.of("configuracoes.ajuda.secoes", "configuracoes.tutorial.cenas"),
            "modulos/aliases.yml", List.of("configuracoes.aliases"),
            "modulos/eventos.yml", List.of("configuracoes.grupos"),
            "modulos/tempo.yml", List.of("configuracoes.periodos"),
            "modulos/warps.yml", List.of("configuracoes.portal.comandos.destinos"),
            "modulos/cluster.yml", List.of("configuracoes.grupos"),
            "modulos/vitrine.yml", List.of("configuracoes.motd.lista"));

    /** Migrações: arquivo -> (versão de destino -> o que fazer no arquivo do servidor). */
    private static final Map<String, NavigableMap<Integer, Consumer<YamlConfiguration>>> MIGRACOES = new HashMap<>();

    // ------------------------------------------------------------------ migrações conhecidas
    // Uma linha por mudança de formato. A versão é a que o arquivo do .jar passou a ter.
    static {
        // autenticacao.yml v2 (1.0-SNAPSHOT-b6): o modo no-jogo é só por comandos; a opção que abria a tela saiu
        migracao("modulos/autenticacao.yml", 2, y -> y.set("configuracoes.no-jogo.mostrar-tela", null));
        // autenticacao.yml v3 (1.0-SNAPSHOT-b6): o campo de e-mail do registro segue o email.ligado; registro.pedir-email saiu
        migracao("modulos/autenticacao.yml", 3, y -> y.set("configuracoes.registro", null));
        // config.yml v2 (1.0-SNAPSHOT-b7): módulo novo Vitrine (MOTD e popup da lista de servidores). Em servidores que já
        // existiam ele começa desligado, para não trocar o MOTD sem o dono pedir; em instalações novas vem ligado.
        migracao("config.yml", 2, y -> {
            if (y.isSet("modulos.vitrine")) return;
            y.set("modulos.vitrine", false);
            y.setInlineComments("modulos.vitrine", List.of("MOTD, ícone e popup da lista de servidores, com /manutencao"));
        });
        // config.yml v4 (1.0-SNAPSHOT-b7): módulo novo Chat e a seção banco-de-dados (desligada); nada mudou de nome
        // config.yml v5 (1.0-SNAPSHOT-b8): seção nova "atualizacoes" (procurar versões novas no GitHub); nada mudou de nome
        // chat.yml v2, cluster.yml v2, gestao.yml v2, inventario.yml v2 (1.0-SNAPSHOT-b8): opções novas (comandos-de-canal,
        // efeitos e quebrar-folhas, vanish.translucido, os comandos das bancadas virtuais); nada mudou de nome
        // punicoes.yml v2 (1.0-SNAPSHOT-b8): /ban-ip e /unban-ip viram nomes padrão do /banip e do /unbanip (só nas listas
        // que já existem e não estão vazias: lista vazia = comando desligado pelo dono do servidor)
        migracao("modulos/punicoes.yml", 2, y -> {
            acrescentarNome(y, "comandos.banip", "ban-ip");
            acrescentarNome(y, "comandos.unbanip", "unban-ip");
        });
        // cadeia.yml v2 (1.0-SNAPSHOT-b8): ao ser solto, o jogador vai para o spawn por padrão (antes voltava para onde
        // estava antes de ser preso). Quem estava com o padrão antigo passa para o novo; "ficar" continua.
        migracao("modulos/cadeia.yml", 2, y -> {
            if ("voltar".equalsIgnoreCase(y.getString("configuracoes.ao-soltar", ""))) y.set("configuracoes.ao-soltar", "spawn");
        });
        // config.yml v3 (1.0-SNAPSHOT-b7): módulo novo Discord (vem desligado: precisa do token de um bot); nada mudou de nome
        // nick.yml v2 e v3 (1.0-SNAPSHOT-b7): opções novas do /nick (apelido-em-qualquer-chat...); nada mudou de nome
        // aliases.yml v2 (1.0-SNAPSHOT-b7): o /gm virou nativo (fica no código, não muda nem sai) e as trocas do 1º argumento
        // viraram uma lista de linhas "de -> para" (dá para editar no configurador e com /aliases editar)
        migracao("modulos/aliases.yml", 2, y -> {
            ConfigurationSection s = y.getConfigurationSection("configuracoes.aliases");
            if (s == null) return;
            s.set("gm", null);
            for (String k : s.getKeys(false)) {
                ConfigurationSection t = s.getConfigurationSection(k + ".trocar-primeiro-argumento");
                if (t == null) continue;
                List<String> linhas = new ArrayList<>();
                for (String de : t.getKeys(false)) {
                    String para = t.getString(de, "").trim();
                    if (!para.isEmpty()) linhas.add(de + " -> " + para);
                }
                s.set(k + ".trocar-primeiro-argumento", linhas);
            }
        });
        // aliases.yml v3 (1.0-SNAPSHOT-b7): trocar-primeiro-argumento passou a se chamar abreviacoes (mais fácil de entender)
        migracao("modulos/aliases.yml", 3, y -> {
            ConfigurationSection s = y.getConfigurationSection("configuracoes.aliases");
            if (s == null) return;
            for (String k : s.getKeys(false)) {
                ConfigurationSection a = s.getConfigurationSection(k);
                if (a == null || !a.isSet("trocar-primeiro-argumento")) continue;
                if (!a.isSet("abreviacoes")) a.set("abreviacoes", a.get("trocar-primeiro-argumento"));
                a.set("trocar-primeiro-argumento", null);
            }
        });
        // vitrine.yml v2 (1.0-SNAPSHOT-b7): o popup passa a ser um texto (cabecalho, corpo, rodape) por padrão; a lista de
        // jogadores fica opcional (jogadores.mostrar: false) e o "vazio" vira jogadores.ninguem-online (só vale com a lista).
        migracao("modulos/vitrine.yml", 2, y -> {
            String p = "configuracoes.popup";
            if (!y.isConfigurationSection(p) || y.isSet(p + ".corpo")) return;
            if (y.getBoolean(p + ".jogadores.mostrar", true)) y.set(p + ".jogadores.mostrar", false);
            // o rodapé antigo mostrava a contagem, que agora está no corpo: sem personalização, vem o rodapé novo
            if (y.getStringList(p + ".rodape").equals(List.of("<dark_gray>▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬",
                    "<gray>Online: <green>{online}</green><dark_gray>/</dark_gray><gray>{max}   Equipe: <aqua>{equipe}"))) {
                y.set(p + ".rodape", null);
            }
            if (y.isSet(p + ".vazio")) {
                List<String> vazio = y.getStringList(p + ".vazio");
                boolean padrao = vazio.equals(List.of("<gold><bold>{servidor}</bold>", "", "<gray>Ninguém online agora.", "<yellow>Seja o primeiro a entrar!"));
                if (!padrao && !vazio.isEmpty()) y.set(p + ".jogadores.ninguem-online", vazio);
                y.set(p + ".vazio", null);
            }
        });
    }

    /** Acrescenta um nome à lista de nomes de um comando (se a lista existe, não está vazia e ainda não tem o nome). */
    private static void acrescentarNome(YamlConfiguration y, String caminho, String nome) {
        if (!y.isList(caminho)) return;
        List<String> l = new ArrayList<>(y.getStringList(caminho));
        if (l.isEmpty() || l.stream().anyMatch(nome::equalsIgnoreCase)) return;
        l.add(nome);
        y.set(caminho, l);
    }

    /**
     * Registra o que fazer quando um arquivo passa para uma versão (ex.: renomear uma opção).
     * Roda antes de acrescentar as opções novas.
     */
    public static void migracao(String arquivo, int paraVersao, Consumer<YamlConfiguration> passo) {
        MIGRACOES.computeIfAbsent(arquivo, k -> new TreeMap<>()).put(paraVersao, passo);
    }

    /** Atualiza o arquivo do servidor se ele for de uma versão mais antiga que a do .jar. */
    public static void atualizar(JavaPlugin plugin, String caminho) {
        File f = new File(plugin.getDataFolder(), caminho);
        InputStream in = plugin.getResource(caminho);
        if (in == null || !f.isFile()) return;
        YamlConfiguration jar = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        int alvo = jar.getInt(CHAVE, 1);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        int atual = y.getInt(CHAVE, 0);
        if (atual >= alvo) return;
        try {
            File backup = new File(plugin.getDataFolder(), "backups/" + caminho.replace('/', '_').replaceFirst("\\.yml$", "")
                    + ".v" + atual + ".yml");
            backup.getParentFile().mkdirs();
            Files.copy(f.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);

            NavigableMap<Integer, Consumer<YamlConfiguration>> passos = MIGRACOES.get(caminho);
            if (passos != null) for (Consumer<YamlConfiguration> p : passos.subMap(atual, false, alvo, true).values()) p.accept(y);

            List<String> novas = new ArrayList<>();
            acrescentar(jar, y, "", LISTAS_DO_DONO.getOrDefault(caminho, List.of()), novas);
            for (String secao : REORDENAR.getOrDefault(caminho, List.of())) {
                if (jar.isConfigurationSection(secao) && y.isConfigurationSection(secao)) {
                    reordenar(jar.getConfigurationSection(secao), y.getConfigurationSection(secao));
                }
            }
            y.set(CHAVE, null);
            y.options().width(4096);
            y.save(f);
            gravarVersao(f, alvo);
            plugin.getLogger().info(caminho + ": arquivo atualizado da versão " + atual + " para a " + alvo
                    + (novas.isEmpty() ? "" : " (" + novas.size() + " opção(ões) nova(s): " + resumo(novas) + ")")
                    + ". Cópia do antigo em backups/" + backup.getName() + ".");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui atualizar " + caminho + " para a versão " + alvo + " (o arquivo continua como estava)", e);
        }
    }

    /** Copia do .jar as opções que o arquivo do servidor não tem (com os comentários). */
    private static void acrescentar(ConfigurationSection jar, ConfigurationSection y, String base, List<String> listasDoDono, List<String> novas) {
        for (String k : jar.getKeys(false)) {
            if (base.isEmpty() && k.equals(CHAVE)) continue;
            String caminho = base.isEmpty() ? k : base + "." + k;
            if (!y.contains(k, true)) {
                if (jar.isConfigurationSection(k)) {
                    copiar(jar.getConfigurationSection(k), y.createSection(k));
                } else {
                    y.set(k, jar.get(k));
                }
                y.setComments(k, jar.getComments(k));
                y.setInlineComments(k, jar.getInlineComments(k));
                novas.add(caminho);
                continue;
            }
            // dentro das listas do dono, o que ele apagou não volta
            if (listasDoDono.contains(caminho)) continue;
            if (jar.isConfigurationSection(k) && y.isConfigurationSection(k)) {
                acrescentar(jar.getConfigurationSection(k), y.getConfigurationSection(k), caminho, listasDoDono, novas);
            }
        }
    }

    private static void copiar(ConfigurationSection de, ConfigurationSection para) {
        for (String k : de.getKeys(false)) {
            if (de.isConfigurationSection(k)) copiar(de.getConfigurationSection(k), para.createSection(k));
            else para.set(k, de.get(k));
            para.setComments(k, de.getComments(k));
            para.setInlineComments(k, de.getInlineComments(k));
        }
    }

    /**
     * Seções que ficam na mesma ordem do .jar depois de atualizar (as opções novas entram no fim da seção; aqui a
     * ordem importa para quem lê o arquivo e o configurador, ex.: o corpo do popup antes da lista de jogadores).
     */
    private static final Map<String, List<String>> REORDENAR = Map.of(
            "modulos/vitrine.yml", List.of("configuracoes.popup"));

    /**
     * Põe as chaves da seção do servidor na ordem do .jar (as que só existem no servidor ficam no fim), com os
     * comentários do .jar. Os valores do servidor não mudam, e a seção continua no mesmo lugar do arquivo.
     */
    private static void reordenar(ConfigurationSection jar, ConfigurationSection y) {
        YamlConfiguration copia = new YamlConfiguration();
        copiar(y, copia);
        for (String k : new ArrayList<>(y.getKeys(false))) y.set(k, null);
        preencher(jar, copia, y);
    }

    private static void preencher(ConfigurationSection jar, ConfigurationSection de, ConfigurationSection para) {
        List<String> ordem = new ArrayList<>();
        if (jar != null) for (String k : jar.getKeys(false)) if (de.contains(k, true)) ordem.add(k);
        for (String k : de.getKeys(false)) if (!ordem.contains(k)) ordem.add(k);
        for (String k : ordem) {
            ConfigurationSection doJar = jar != null && jar.isConfigurationSection(k) ? jar.getConfigurationSection(k) : null;
            if (de.isConfigurationSection(k)) preencher(doJar, de.getConfigurationSection(k), para.createSection(k));
            else para.set(k, de.get(k));
            boolean noJar = jar != null && jar.contains(k, true);
            para.setComments(k, noJar ? jar.getComments(k) : de.getComments(k));
            para.setInlineComments(k, noJar ? jar.getInlineComments(k) : de.getInlineComments(k));
        }
    }

    private static String resumo(List<String> l) {
        return l.size() <= 5 ? String.join(", ", l) : String.join(", ", l.subList(0, 5)) + "...";
    }

    private static final Pattern ITEM_DE_LISTA = Pattern.compile("^(\\s+)- ");
    private static final Pattern NOME_DA_AJUDA = Pattern.compile("^(\\s+)ajuda:.*");

    /**
     * Arquivo de módulo de uma versão antiga: a lista de comandos do módulo (/&lt;modulo&gt; ?) tinha o nome em
     * comandos.ajuda; agora o nome é fixo. Tira a opção (e o comentário dela) mexendo só no texto, para os outros
     * comentários ficarem. Só lê o arquivo; grava apenas se a opção existir.
     */
    public static void tirarNomeDaAjuda(JavaPlugin plugin, String caminho) {
        File f = new File(plugin.getDataFolder(), caminho);
        if (!f.isFile()) return;
        try {
            List<String> linhas = new ArrayList<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
            boolean emComandos = false;
            for (int i = 0; i < linhas.size(); i++) {
                String l = linhas.get(i);
                if (!l.isEmpty() && !Character.isWhitespace(l.charAt(0)) && !l.startsWith("#")) emComandos = l.startsWith("comandos:");
                if (!emComandos) continue;
                Matcher m = NOME_DA_AJUDA.matcher(l);
                if (!m.matches()) continue;
                int recuo = m.group(1).length();
                // lista em várias linhas ("- nome"): o Bukkit grava os itens com o MESMO recuo da chave (ou mais)
                int fim = i + 1;
                while (fim < linhas.size() && !linhas.get(fim).isBlank()
                        && linhas.get(fim).length() - linhas.get(fim).stripLeading().length() >= recuo
                        && linhas.get(fim).stripLeading().startsWith("-")) fim++;
                int inicio = i; // o comentário logo acima, se for o da lista de comandos
                while (inicio > 0 && linhas.get(inicio - 1).stripLeading().startsWith("#")
                        && linhas.get(inicio - 1).matches(".*(Ajuda do módulo|Lista de comandos deste módulo|lista de comandos do módulo).*")) inicio--;
                linhas.subList(inicio, fim).clear();
                Files.write(f.toPath(), linhas, StandardCharsets.UTF_8);
                plugin.getLogger().info(caminho + ": a opção comandos.ajuda saiu (a lista de comandos do módulo agora tem nome fixo).");
                return;
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui tirar comandos.ajuda de " + caminho, e);
        }
    }

    /**
     * pacotes.yml de uma versão antiga: acrescenta permissões de um módulo novo ao fim da lista de um pacote.
     * Mexe só no texto (os comentários do arquivo ficam) e não faz nada se o pacote não existir, se a lista não
     * estiver no formato de um item por linha ou se o dono já citou a permissão no pacote (até para tirá-la, com "-").
     */
    public static void acrescentarAoPacote(JavaPlugin plugin, String pacote, List<String> permissoes) {
        File f = new File(plugin.getDataFolder(), "pacotes.yml");
        if (!f.isFile()) return;
        try {
            List<String> linhas = new ArrayList<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
            int inicio = -1;
            for (int i = 0; i < linhas.size() && inicio < 0; i++) {
                if (linhas.get(i).matches("  " + Pattern.quote(pacote) + ":\\s*(#.*)?")) inicio = i;
            }
            if (inicio < 0) return;
            int lista = -1;
            for (int i = inicio + 1; i < linhas.size() && lista < 0 && !linhas.get(i).matches("  \\S.*"); i++) {
                if (linhas.get(i).matches("\\s+permissoes:\\s*(#.*)?")) lista = i;
            }
            if (lista < 0) return;
            int ultimo = -1;
            String recuo = null;
            for (int i = lista + 1; i < linhas.size(); i++) {
                String l = linhas.get(i);
                Matcher m = ITEM_DE_LISTA.matcher(l);
                if (m.find()) {
                    recuo = m.group(1);
                    ultimo = i;
                } else if (!l.isBlank() && !l.trim().startsWith("#")) {
                    break;
                }
            }
            if (ultimo < 0) return;
            String doPacote = String.join("\n", linhas.subList(lista, ultimo + 1));
            List<String> novas = new ArrayList<>();
            for (String p : permissoes) if (!doPacote.contains(p)) novas.add(recuo + "- " + p);
            if (novas.isEmpty()) return;
            linhas.addAll(ultimo + 1, novas);
            Files.write(f.toPath(), linhas, StandardCharsets.UTF_8);
            plugin.getLogger().info("pacotes.yml: o pacote \"" + pacote + "\" passou a liberar "
                    + novas.stream().map(String::trim).map(s -> s.substring(2)).toList() + ".");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui acrescentar permissões novas ao pacote " + pacote + " do pacotes.yml", e);
        }
    }

    /** Põe "versao-do-arquivo: N" antes da primeira opção do arquivo (depois do cabeçalho de comentários). */
    private static void gravarVersao(File f, int versao) throws IOException {
        List<String> linhas = new ArrayList<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
        linhas.removeIf(l -> l.startsWith(CHAVE + ":") || l.equals(COMENTARIO));
        int i = 0;
        while (i < linhas.size() && (linhas.get(i).isBlank() || linhas.get(i).startsWith("#"))) i++;
        // volta para antes do comentário que pertence à primeira opção (sem linha em branco entre eles)
        while (i > 0 && linhas.get(i - 1).startsWith("#")) i--;
        linhas.addAll(i, List.of(COMENTARIO, CHAVE + ": " + versao, ""));
        Files.write(f.toPath(), linhas, StandardCharsets.UTF_8);
    }
}
