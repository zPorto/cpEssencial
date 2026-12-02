package br.com.cpessencial;

import br.com.cpessencial.core.ConfigArquivo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * O módulo "Árvores" (id arvores) virou o "Cluster" (id cluster): além das árvores, quebra veios de minério e
 * outros grupos de blocos. Leva o que o dono do servidor já tinha para o nome novo:
 * <ul>
 *   <li>modulos/arvores.yml -> as opções equivalentes do modulos/cluster.yml (o antigo vai para backups/);</li>
 *   <li>dados/arvores.yml (mudas protegidas) -> dados/cluster.yml;</li>
 *   <li>config.yml > modulos.arvores -> modulos.cluster;</li>
 *   <li>idiomas/*.yml: textos personalizados de arvores/interface.arvores -> cluster/interface.cluster;</li>
 *   <li>pacotes.yml: cpessencial.arvores.* -> cpessencial.cluster.* (as permissões antigas continuam valendo).</li>
 * </ul>
 */
final class MigracaoCluster {

    private static final String ANTIGO = "arvores", NOVO = "cluster";

    /** Opção antiga (configuracoes.*) -> opção nova (configuracoes.*). */
    private static final Map<String, String> OPCOES = Map.ofEntries(
            Map.entry("ferramentas", "grupos.arvores.ferramentas"),
            Map.entry("limite-de-troncos", "grupos.arvores.limite"),
            Map.entry("funcionar-no-criativo", "funcionar-no-criativo"),
            Map.entry("gastar-durabilidade", "gastar-durabilidade"),
            Map.entry("apenas-pela-base", "arvores.apenas-pela-base"),
            Map.entry("folhas-minimas", "arvores.folhas-minimas"),
            Map.entry("replantar.ativado", "arvores.replantar.ativado"),
            Map.entry("replantar.atraso-segundos", "arvores.replantar.atraso-segundos"),
            Map.entry("mudas-protegidas", "arvores.mudas-protegidas"),
            Map.entry("solos", "arvores.solos"));

    private final CpEssencial plugin;
    private final ConfigArquivo config;

    MigracaoCluster(CpEssencial plugin, ConfigArquivo config) {
        this.plugin = plugin;
        this.config = config;
    }

    void migrar() {
        boolean algo = arquivoDoModulo() | dados() | config() | idiomas() | pacotes();
        if (algo) plugin.getLogger().info("O módulo \"Árvores\" agora se chama \"Cluster\": derruba árvores inteiras como antes e também"
                + " quebra veios de minério e outros grupos (modulos/cluster.yml, comando /cluster, permissões cpessencial.cluster.*)."
                + " As suas configurações foram mantidas; o arquivo antigo ficou em backups/.");
    }

    private boolean arquivoDoModulo() {
        File velho = new File(plugin.getDataFolder(), "modulos/" + ANTIGO + ".yml");
        File novo = new File(plugin.getDataFolder(), "modulos/" + NOVO + ".yml");
        if (!velho.isFile() || novo.exists()) return false;
        try {
            plugin.saveResource("modulos/" + NOVO + ".yml", false);
            YamlConfiguration antigo = YamlConfiguration.loadConfiguration(velho);
            YamlConfiguration y = YamlConfiguration.loadConfiguration(novo);
            for (var e : OPCOES.entrySet()) {
                String de = "configuracoes." + e.getKey();
                if (antigo.isSet(de)) y.set("configuracoes." + e.getValue(), antigo.get(de));
            }
            // agachar-quebra-normal: true = agachado quebra um bloco só (o "em-pe" de agora); false = sempre derruba
            if (antigo.isSet("configuracoes.agachar-quebra-normal") && !antigo.getBoolean("configuracoes.agachar-quebra-normal")) {
                y.set("configuracoes.grupos.arvores.ativacao", "sempre");
            }
            String destino = antigo.getString("configuracoes.destino-dos-itens");
            if (destino != null) y.set("configuracoes.destino-dos-itens", destino.equalsIgnoreCase("arvore") ? "bloco" : destino);
            y.options().width(4096);
            y.save(novo);
            File backup = new File(plugin.getDataFolder(), "backups/modulos_" + ANTIGO + ".yml");
            backup.getParentFile().mkdirs();
            Files.move(velho.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui levar modulos/" + ANTIGO + ".yml para modulos/" + NOVO + ".yml", e);
            return false;
        }
    }

    private boolean dados() {
        File velho = new File(plugin.getDataFolder(), "dados/" + ANTIGO + ".yml");
        File novo = new File(plugin.getDataFolder(), "dados/" + NOVO + ".yml");
        if (!velho.isFile() || novo.exists()) return false;
        try {
            Files.move(velho.toPath(), novo.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui renomear dados/" + ANTIGO + ".yml para " + NOVO + ".yml", e);
            return false;
        }
    }

    private boolean config() {
        YamlConfiguration y = config.yaml();
        if (!y.contains("modulos." + ANTIGO, true)) return false;
        if (!y.contains("modulos." + NOVO, true)) {
            y.set("modulos." + NOVO, y.getBoolean("modulos." + ANTIGO));
            y.setInlineComments("modulos." + NOVO, List.of("/cluster: veio de minério e árvore inteira de uma vez"));
        }
        y.set("modulos." + ANTIGO, null);
        config.salvar();
        config.recarregar();
        return true;
    }

    private boolean idiomas() {
        File[] fs = new File(plugin.getDataFolder(), "idiomas").listFiles((d, n) -> n.endsWith(".yml"));
        if (fs == null) return false;
        boolean algo = false;
        for (File f : fs) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            boolean mudou = false;
            for (String de : List.of(ANTIGO, "interface." + ANTIGO, "opcoes." + ANTIGO)) {
                ConfigurationSection s = y.getConfigurationSection(de);
                if (s == null) continue;
                String para = de.substring(0, de.length() - ANTIGO.length()) + NOVO;
                // o texto que estava no nome antigo vale (é o que o dono do servidor tinha antes da troca)
                for (String k : s.getKeys(true)) {
                    if (s.isConfigurationSection(k)) continue;
                    String chave = k.equals("arvore-derrubada") ? "cluster-quebrados" : k;
                    y.set(para + "." + chave, s.get(k));
                }
                y.set(de, null);
                mudou = true;
            }
            // textos dos comandos e o nome do módulo: o padrão novo do .jar vale
            for (String velho : List.of("comandos." + ANTIGO, "modulos." + ANTIGO)) {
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

    /** Troca as permissões antigas pelas novas nos pacotes (texto direto: mantém os comentários). */
    private boolean pacotes() {
        File f = new File(plugin.getDataFolder(), "pacotes.yml");
        if (!f.isFile()) return false;
        try {
            String t = Files.readString(f.toPath(), StandardCharsets.UTF_8);
            String n = t.replace("cpessencial." + ANTIGO + ".", "cpessencial." + NOVO + ".");
            if (n.equals(t)) return false;
            Files.writeString(f.toPath(), n, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui atualizar as permissões do pacotes.yml", e);
            return false;
        }
    }
}
