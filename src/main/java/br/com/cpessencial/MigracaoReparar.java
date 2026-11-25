package br.com.cpessencial;

import br.com.cpessencial.core.ConfigArquivo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Level;

/**
 * O módulo "Reparar" (modulos/reparar.yml, permissões cpessencial.reparar.*) virou parte do Inventário
 * (modulos/inventario.yml, permissões cpessencial.inventario.reparar e .reparar.todos). Leva o que o dono do
 * servidor já tinha: opções, nome do comando, módulo desligado, pacotes de permissões e textos personalizados.
 */
final class MigracaoReparar {

    private final CpEssencial plugin;
    private final ConfigArquivo config;

    MigracaoReparar(CpEssencial plugin, ConfigArquivo config) {
        this.plugin = plugin;
        this.config = config;
    }

    void migrar() {
        boolean algo = arquivoDoModulo() | config() | pacotes() | idiomas();
        if (algo) plugin.getLogger().info("O /reparar agora faz parte do módulo Inventário: opções em modulos/inventario.yml"
                + " e permissões cpessencial.inventario.reparar e cpessencial.inventario.reparar.todos (as suas configurações foram mantidas).");
    }

    private File arquivo(String nome) {
        return new File(plugin.getDataFolder(), nome);
    }

    /** modulos/reparar.yml -> modulos/inventario.yml (configuracoes.reparar, cooldowns e nome do comando). */
    private boolean arquivoDoModulo() {
        File velho = arquivo("modulos/reparar.yml"), inv = arquivo("modulos/inventario.yml");
        if (!velho.isFile()) return false;
        if (!inv.isFile()) plugin.saveResource("modulos/inventario.yml", false);
        YamlConfiguration v = YamlConfiguration.loadConfiguration(velho);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(inv);
        List<String> bloqueados = v.getStringList("configuracoes.itens-bloqueados");
        if (!bloqueados.isEmpty()) y.set("configuracoes.reparar.itens-bloqueados", bloqueados);
        if (v.isSet("configuracoes.cooldowns.mao")) y.set("configuracoes.cooldowns.reparar-mao", v.getLong("configuracoes.cooldowns.mao"));
        if (v.isSet("configuracoes.cooldowns.todos")) y.set("configuracoes.cooldowns.reparar-todos", v.getLong("configuracoes.cooldowns.todos"));
        if (v.isList("comandos.reparar") && !List.of("reparar", "repair", "fix").equals(v.getStringList("comandos.reparar"))) {
            y.set("comandos.reparar", v.getStringList("comandos.reparar"));
        }
        try {
            y.options().width(4096);
            y.save(inv);
            Files.delete(velho.toPath());
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui passar modulos/reparar.yml para modulos/inventario.yml", e);
            return false;
        }
    }

    /** config.yml > modulos.reparar: false vira o /reparar desligado no inventario.yml. */
    private boolean config() {
        YamlConfiguration y = config.yaml();
        if (!y.contains("modulos.reparar", true)) return false;
        if (!y.getBoolean("modulos.reparar", true)) {
            File inv = arquivo("modulos/inventario.yml");
            if (inv.isFile()) {
                YamlConfiguration i = YamlConfiguration.loadConfiguration(inv);
                i.set("comandos.reparar", List.of()); // lista vazia = comando desligado
                try {
                    i.options().width(4096);
                    i.save(inv);
                } catch (IOException e) {
                    plugin.getLogger().log(Level.WARNING, "Não consegui desligar o /reparar no inventario.yml", e);
                }
            }
        }
        y.set("modulos.reparar", null);
        config.salvar();
        config.recarregar();
        return true;
    }

    /** pacotes.yml: troca os nomes das permissões (por texto, para manter os comentários). */
    private boolean pacotes() {
        File f = arquivo("pacotes.yml");
        if (!f.isFile()) return false;
        try {
            String t = Files.readString(f.toPath(), StandardCharsets.UTF_8);
            String n = t.replace("cpessencial.reparar.mao", "cpessencial.inventario.reparar")
                    .replace("cpessencial.reparar.todos", "cpessencial.inventario.reparar.todos")
                    .replace("cpessencial.reparar.*", "cpessencial.inventario.reparar.todos");
            if (n.equals(t)) return false;
            Files.writeString(f.toPath(), n, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui atualizar as permissões de reparo no pacotes.yml", e);
            return false;
        }
    }

    /** idiomas/*.yml: textos de reparar e interface.reparar passam para inventario. */
    private boolean idiomas() {
        File[] fs = arquivo("idiomas").listFiles((d, n) -> n.endsWith(".yml"));
        if (fs == null) return false;
        boolean algo = false;
        for (File f : fs) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            boolean mudou = false;
            for (String[] par : new String[][]{{"reparar", "inventario"}, {"interface.reparar", "interface.inventario"}}) {
                ConfigurationSection s = y.getConfigurationSection(par[0]);
                if (s == null) continue;
                for (String k : s.getKeys(true)) {
                    if (!s.isConfigurationSection(k)) y.set(par[1] + "." + k, s.get(k));
                }
                y.set(par[0], null);
                mudou = true;
            }
            for (String velho : List.of("comandos.reparar", "modulos.reparar")) {
                if (y.contains(velho)) {
                    y.set(velho, null);
                    mudou = true;
                }
            }
            if (!mudou) continue;
            try {
                y.options().width(4096);
                y.save(f);
                algo = true;
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Não consegui atualizar " + f.getName(), e);
            }
        }
        return algo;
    }
}
