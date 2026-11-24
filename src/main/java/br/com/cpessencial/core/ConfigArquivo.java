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
        naMemoria.clear();
        yaml = YamlConfiguration.loadConfiguration(arquivo);
        InputStream padrao = usarPadroes ? plugin.getResource(caminho) : null;
        if (padrao != null) {
            yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(padrao, StandardCharsets.UTF_8)));
        }
    }

    public YamlConfiguration yaml() {
        return yaml;
    }

    public void salvar() {
        try {
            arquivo.getParentFile().mkdirs();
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
            try {
                yaml.save(arquivo);
            } finally {
                for (var e : tirados.entrySet()) yaml.set(e.getKey(), e.getValue());
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Não foi possível salvar " + caminho, e);
        }
    }
}
