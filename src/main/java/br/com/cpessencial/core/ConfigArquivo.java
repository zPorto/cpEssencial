package br.com.cpessencial.core;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * Um arquivo .yml da pasta do plugin. Se existir um arquivo padrão dentro do .jar,
 * ele é copiado na primeira vez e usado como "valor padrão" para chaves que o usuário
 * ainda não tenha (assim atualizações do plugin não quebram configs antigas).
 */
public final class ConfigArquivo {

    private final JavaPlugin plugin;
    private final String caminho;
    private final File arquivo;
    private final boolean usarPadroes;
    private YamlConfiguration yaml;

    public ConfigArquivo(JavaPlugin plugin, String caminho) {
        this(plugin, caminho, true);
    }

    /**
     * @param usarPadroes false = o que o usuário apagou do arquivo NÃO volta do padrão do .jar
     *                    (usado onde apagar uma linha é uma escolha, como nos grupos).
     */
    public ConfigArquivo(JavaPlugin plugin, String caminho, boolean usarPadroes) {
        this.plugin = plugin;
        this.caminho = caminho;
        this.usarPadroes = usarPadroes;
        this.arquivo = new File(plugin.getDataFolder(), caminho);
        if (!arquivo.exists() && plugin.getResource(caminho) != null) {
            plugin.saveResource(caminho, false);
        }
        recarregar();
    }

    /** Valores colocados só na memória (textos do idioma): não vão para o disco ao salvar. */
    private final java.util.Map<String, Object> naMemoria = new java.util.HashMap<>();

    /**
     * Coloca um valor só na memória: o plugin lê como se estivesse no arquivo, mas ao salvar ele não é
     * gravado (a não ser que tenha sido mudado depois). Usado pelos textos que vêm do idioma.
     */
    public void colocarNaMemoria(String caminho, Object valor) {
        yaml.set(caminho, valor);
        naMemoria.put(caminho, valor);
    }

    public void recarregar() {
        esperarPendentes(); // lê do disco só depois que as gravações na fila terminarem (senão lê a versão velha)
        naMemoria.clear();
        yaml = ler();
        InputStream padrao = usarPadroes ? plugin.getResource(caminho) : null;
        if (padrao != null) {
            yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(padrao, StandardCharsets.UTF_8)));
        }
    }

    /**
     * Lê o conteúdo: dos arquivos de dados (dados/...) com o banco de dados ligado, a cópia que está no banco; o que só
     * existir no arquivo local é enviado para o banco (na primeira vez que o banco é ligado).
     */
    private YamlConfiguration ler() {
        Banco b = deDados() ? Banco.atual() : null;
        if (b == null) return YamlConfiguration.loadConfiguration(arquivo);
        String texto = b.ler(caminho);
        if (texto == null) {
            YamlConfiguration local = YamlConfiguration.loadConfiguration(arquivo);
            if (arquivo.isFile()) {
                String conteudo = local.saveToString();
                naFila(() -> b.gravar(caminho, conteudo));
            }
            return local;
        }
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(texto);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Banco de dados: " + caminho + " está com o conteúdo inválido no banco; usando o arquivo local.");
            return YamlConfiguration.loadConfiguration(arquivo);
        }
        return y;
    }

    private boolean deDados() {
        return caminho.startsWith("dados/");
    }

    /** Grava um arquivo de dados também no banco, se ele estiver ligado (chamado fora do tick, na fila de gravações). */
    public static void tambemNoBanco(String caminho, String conteudo) {
        Banco b = caminho.startsWith("dados/") ? Banco.atual() : null;
        if (b != null) b.gravar(caminho, conteudo);
    }

    public YamlConfiguration yaml() {
        return yaml;
    }

    /**
     * Quando (System.currentTimeMillis) foi salvo pela última vez um arquivo que aparece no configurador e na
     * documentação (ex.: /aliases criar, /setwarp). 0 = nenhum. O configurador usa para atualizar as páginas.
     */
    private static volatile long ultimaMudancaNasPaginas;

    public static long ultimaMudancaNasPaginas() {
        return ultimaMudancaNasPaginas;
    }

    /** As configurações e as warps aparecem nas páginas; os outros dados (tempo de jogo, casas...) não. */
    private boolean apareceNasPaginas() {
        return !deDados() || caminho.equals("dados/warps.yml");
    }

    public void salvar() {
        if (apareceNasPaginas()) ultimaMudancaNasPaginas = System.currentTimeMillis();
        try {
            yaml.options().width(4096); // não quebra mensagens longas em várias linhas
            // tira os textos do idioma que ninguém mudou (eles continuam vindo do idioma)
            java.util.Map<String, Object> tirados = new java.util.HashMap<>();
            for (var e : naMemoria.entrySet()) {
                if (java.util.Objects.equals(yaml.get(e.getKey()), e.getValue())) {
                    tirados.put(e.getKey(), e.getValue());
                    yaml.set(e.getKey(), null);
                    // e as seções que ficaram vazias (ex.: "telas: {}")
                    String c = e.getKey();
                    for (int i = c.lastIndexOf('.'); i > 0; i = c.lastIndexOf('.')) {
                        c = c.substring(0, i);
                        var s = yaml.getConfigurationSection(c);
                        if (s == null || !s.getKeys(false).isEmpty()) break;
                        yaml.set(c, null);
                    }
                }
            }
            String texto;
            try {
                texto = yaml.saveToString(); // montado aqui (thread do servidor): o YAML não é seguro entre threads
            } finally {
                for (var e : tirados.entrySet()) yaml.set(e.getKey(), e.getValue());
            }
            // a gravação no disco vai para a fila (fora do tick do servidor), menos ao desligar o plugin
            if (plugin.isEnabled() && !FILA.isShutdown()) naFila(() -> gravar(texto));
            else gravar(texto);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Não foi possível salvar " + caminho, e);
        }
    }

    /** Grava num arquivo temporário e troca no fim (se o servidor cair no meio, o arquivo antigo fica inteiro). */
    private void gravar(String texto) {
        try {
            java.nio.file.Path destino = arquivo.toPath();
            java.nio.file.Files.createDirectories(destino.getParent()); // aqui, fora do tick do servidor
            java.nio.file.Path tmp = destino.resolveSibling(arquivo.getName() + ".tmp");
            java.nio.file.Files.writeString(tmp, texto, StandardCharsets.UTF_8);
            trocar(tmp, destino);
            tambemNoBanco(caminho, texto); // a cópia local já está gravada: o banco recebe a mesma versão
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Não foi possível salvar " + caminho, e);
        }
    }

    /**
     * Põe o arquivo novo no lugar do antigo. No Windows, o antivírus ou o indexador às vezes deixam o arquivo recém-gravado
     * aberto por alguns milissegundos e a troca é negada (AccessDeniedException): tenta de novo algumas vezes, com uma
     * pausa curta. Roda na fila de arquivos, fora do tick do servidor.
     */
    static void trocar(java.nio.file.Path tmp, java.nio.file.Path destino) throws IOException {
        for (int tentativa = 1; ; tentativa++) {
            try {
                try {
                    java.nio.file.Files.move(tmp, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    java.nio.file.Files.move(tmp, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (java.nio.file.FileSystemException e) { // AccessDeniedException e parecidas (arquivo aberto por outro programa)
                if (e instanceof java.nio.file.NoSuchFileException || tentativa >= 8) throw e;
                try {
                    Thread.sleep(25L * tentativa); // 25, 50, 75... ms (no máximo ~0,7 s ao todo)
                } catch (InterruptedException i) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    /** Uma fila só para todas as gravações (em ordem: a última versão de um arquivo é sempre a que fica). */
    private static final java.util.concurrent.ExecutorService FILA = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cpEssencial-arquivos");
        t.setDaemon(true);
        return t;
    });

    /**
     * Roda uma gravação de arquivo fora do tick do servidor, na mesma fila (em ordem). Se o plugin estiver desligando,
     * roda na hora.
     */
    public static void naFila(Runnable gravacao) {
        if (FILA.isShutdown()) {
            gravacao.run();
            return;
        }
        PENDENTES.incrementAndGet();
        try {
            FILA.execute(() -> {
                try {
                    gravacao.run();
                } finally {
                    PENDENTES.decrementAndGet();
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            PENDENTES.decrementAndGet();
            gravacao.run();
        }
    }

    /** Gravações na fila que ainda não terminaram. */
    private static final java.util.concurrent.atomic.AtomicInteger PENDENTES = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Espera as gravações da fila terminarem (até 5 s) antes de ler ou escrever um arquivo direto no disco (recarregar,
     * configurador). Quase sempre a fila está vazia e isto não espera nada.
     */
    public static void esperarPendentes() {
        if (PENDENTES.get() == 0 || FILA.isShutdown() || Thread.currentThread().getName().equals("cpEssencial-arquivos")) return;
        try {
            FILA.submit(() -> { }).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException
                 | java.util.concurrent.RejectedExecutionException ignorado) {
            // segue com o que estiver no disco
        }
    }

    /** Ao desligar: espera as gravações pendentes (até 10 s). */
    public static void esperarGravacoes() {
        FILA.shutdown();
        try {
            FILA.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
