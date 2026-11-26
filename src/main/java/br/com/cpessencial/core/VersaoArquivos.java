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
            "modulos/warps.yml", List.of("configuracoes.portal.comandos.destinos"));

    /** Migrações: arquivo -> (versão de destino -> o que fazer no arquivo do servidor). */
    private static final Map<String, NavigableMap<Integer, Consumer<YamlConfiguration>>> MIGRACOES = new HashMap<>();

    // ------------------------------------------------------------------ migrações conhecidas
    // Uma linha por mudança de formato. A versão é a que o arquivo do .jar passou a ter.
    static {
        // autenticacao.yml v2 (1.0-SNAPSHOT-b6): o modo no-jogo é só por comandos; a opção que abria a tela saiu
        migracao("modulos/autenticacao.yml", 2, y -> y.set("configuracoes.no-jogo.mostrar-tela", null));
        // autenticacao.yml v3 (1.0-SNAPSHOT-b6): o campo de e-mail do registro segue o email.ligado; registro.pedir-email saiu
        migracao("modulos/autenticacao.yml", 3, y -> y.set("configuracoes.registro", null));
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

    private static String resumo(List<String> l) {
        return l.size() <= 5 ? String.join(", ", l) : String.join(", ", l.subList(0, 5)) + "...";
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
