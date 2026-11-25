package br.com.cpessencial;

import br.com.cpessencial.core.ConfigArquivo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.logging.Level;

/**
 * O módulo "Entrada e Saída" (id entrada-saida, comando /entradasaida) virou "Mensagens de Eventos"
 * (id eventos, comando /msgeventos). Leva o que o dono do servidor já tinha para o nome novo:
 * <ul>
 *   <li>modulos/entrada-saida.yml -> modulos/eventos.yml (sem os nomes antigos dos comandos);</li>
 *   <li>config.yml > modulos.entrada-saida -> modulos.eventos;</li>
 *   <li>idiomas/*.yml: textos personalizados de opcoes/interface.entrada-saida -> .eventos.</li>
 * </ul>
 */
final class MigracaoEventos {

    private static final String ANTIGO = "entrada-saida", NOVO = "eventos";

    private final CpEssencial plugin;
    private final ConfigArquivo config;

    MigracaoEventos(CpEssencial plugin, ConfigArquivo config) {
        this.plugin = plugin;
        this.config = config;
    }

    void migrar() {
        boolean algo = arquivoDoModulo() | config() | idiomas();
        if (algo) plugin.getLogger().info("O módulo \"Entrada e Saída\" agora se chama \"Mensagens de Eventos\": comando /msgeventos,"
                + " arquivo modulos/eventos.yml e permissões cpessencial.eventos.* (as suas configurações foram mantidas).");
        if (nomesDosComandos()) plugin.getLogger().info("Mensagens de Eventos: o comando agora é /msgeventos (o nome /eventos ficou livre para outros plugins).");
    }

    private boolean arquivoDoModulo() {
        File velho = new File(plugin.getDataFolder(), "modulos/" + ANTIGO + ".yml");
        File novo = new File(plugin.getDataFolder(), "modulos/" + NOVO + ".yml");
        if (!velho.isFile() || novo.exists()) return false;
        try {
            Files.move(velho.toPath(), novo.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui renomear modulos/" + ANTIGO + ".yml para " + NOVO + ".yml", e);
            return false;
        }
    }

    /**
     * Tira do modulos/eventos.yml os nomes padrão antigos do comando (/entradasaida, joinmsg e, no primeiro
     * b4, /eventos), para valer o padrão novo do .jar (/msgeventos). Nomes personalizados ficam.
     */
    private boolean nomesDosComandos() {
        File f = new File(plugin.getDataFolder(), "modulos/" + NOVO + ".yml");
        if (!f.isFile()) return false;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        boolean mudou = false;
        if (y.isList("comandos.entradasaida")) {
            List<String> l = y.getStringList("comandos.entradasaida");
            if (!l.equals(List.of("entradasaida", "joinmsg")) && !y.isSet("comandos.eventos")) y.set("comandos.eventos", l);
            y.set("comandos.entradasaida", null);
            mudou = true;
        }
        if (List.of("eventos", "eventmsg").equals(y.getStringList("comandos.eventos"))) {
            y.set("comandos.eventos", null);
            mudou = true;
        }
        List<String> ajuda = y.getStringList("comandos.ajuda");
        if (ajuda.equals(List.of(ANTIGO)) || ajuda.equals(List.of(NOVO))) {
            y.set("comandos.ajuda", null);
            mudou = true;
        }
        if (!mudou) return false;
        ConfigurationSection cmds = y.getConfigurationSection("comandos");
        if (cmds != null && cmds.getKeys(false).isEmpty()) y.set("comandos", null); // o padrão do .jar vale
        try {
            y.options().width(4096);
            y.save(f);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não consegui atualizar modulos/" + NOVO + ".yml", e);
            return false;
        }
    }

    private boolean config() {
        YamlConfiguration y = config.yaml();
        if (!y.contains("modulos." + ANTIGO, true)) return false;
        if (!y.contains("modulos." + NOVO, true)) y.set("modulos." + NOVO, y.getBoolean("modulos." + ANTIGO));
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
            for (String secao : List.of("opcoes", "interface", ANTIGO)) {
                String de = secao.equals(ANTIGO) ? ANTIGO : secao + "." + ANTIGO;
                String para = secao.equals(ANTIGO) ? NOVO : secao + "." + NOVO;
                ConfigurationSection s = y.getConfigurationSection(de);
                if (s == null) continue;
                // o texto que estava no nome antigo vale (é o que o dono do servidor tinha antes da troca)
                for (String k : s.getKeys(true)) {
                    if (!s.isConfigurationSection(k)) y.set(para + "." + k, s.get(k));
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
}
