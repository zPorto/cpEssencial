package br.com.cpessencial;

import br.com.cpessencial.core.Idioma;
import br.com.cpessencial.core.Texto;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;

import java.util.ArrayList;
import java.util.List;

/**
 * Aviso colorido no console quando o plugin termina de carregar: versão, se carregou sem erros,
 * o resumo e o copyright. Na primeira vez (plugin recém-instalado) pede para ler a documentação e
 * fazer a configuração inicial; depois só lembra onde tirar dúvidas e personalizar o visual.
 * Visão nativa: cores fixas (não seguem a identidade visual); os textos vêm do idioma (nativo.banner-*).
 */
final class Boas {

    private static final String LINHA = "─".repeat(62);

    private final CpEssencial plugin;

    Boas(CpEssencial plugin) {
        this.plugin = plugin;
    }

    void mostrar(boolean primeiraVez, int modulos, int comandos, int problemas, long ms) {
        ConsoleCommandSender console = Bukkit.getConsoleSender();
        for (var c : linhas(primeiraVez, modulos, comandos, problemas, ms)) console.sendMessage(c);
    }

    /** As linhas do aviso, já formatadas. */
    List<net.kyori.adventure.text.Component> linhas(boolean primeiraVez, int modulos, int comandos, int problemas, long ms) {
        String pasta = plugin.getDataFolder().getPath().replace('\\', '/');
        var cfg = plugin.configPrincipal().yaml();
        String desligado = " " + t("banner-desligado", "<dark_gray>(desligado no config.yml)");
        String docs = "<aqua>" + pasta + "/DOCUMENTACAO.html</aqua>" + (cfg.getBoolean("gerar-documentacao", true) ? "" : desligado);
        String conf = "<aqua>" + pasta + "/CONFIGURADOR.html</aqua>" + (cfg.getBoolean("configurador", true) ? "" : desligado);
        Object[] kv = {"modulos", modulos, "comandos", comandos, "idioma", plugin.idioma().codigo(), "ms", ms, "n", problemas,
                "docs", Texto.fmt(docs), "configurador", Texto.fmt(conf), "versao", plugin.getPluginMeta().getVersion()};

        List<String> l = new ArrayList<>();
        l.add("");
        l.add("<dark_gray>┌" + LINHA);
        // nome do plugin, versão e copyright: fixos
        l.add("<dark_gray>│</dark_gray> <#34C77B><bold>cp</bold></#34C77B><white><bold>Essencial</bold></white> <gray>v" + plugin.getPluginMeta().getVersion() + "</gray>   "
                + (problemas == 0 ? t("banner-ok", "<green>✔ carregado sem erros") : t("banner-problemas", "<yellow>⚠ carregado com {n} problema(s) — veja as mensagens acima")));
        l.add("<dark_gray>│</dark_gray> " + t("banner-resumo", "<gray>{modulos} módulos ligados · {comandos} comandos · idioma {idioma} · {ms} ms"));
        l.add("<dark_gray>│");
        String bloco = primeiraVez
                ? t("banner-primeira-vez", "<yellow><bold>Primeira vez por aqui? Antes de abrir o servidor:\n"
                        + " <#3FC8D0>1.</#3FC8D0> <white>Leia a documentação:</white> {docs}\n"
                        + " <#3FC8D0>2.</#3FC8D0> <white>Faça a configuração inicial no configurador:</white>\n"
                        + "    {configurador}\n"
                        + "    <gray>(nome do servidor, cores, idioma e pacotes de permissões)\n"
                        + " <gray>Abra os dois arquivos no navegador (Edge ou Chrome).")
                : t("banner-depois", "<gray>Dúvidas? Veja a documentação: {docs}\n"
                        + "<gray>Quer um visual mais agradável? Personalize no configurador: {configurador}");
        for (String s : bloco.split("\n")) l.add("<dark_gray>│</dark_gray> " + s);
        l.add("<dark_gray>│");
        l.add("<dark_gray>│ " + t("feito-por-maiusculo", "Feito por") + " zPorto · " + CpEssencial.copyright());
        l.add("<dark_gray>└" + LINHA);

        List<net.kyori.adventure.text.Component> r = new ArrayList<>();
        for (String s : l) r.add(Texto.componente(s, kv));
        return r;
    }

    private static String t(String chave, String padrao) {
        return Idioma.t("nativo." + chave, padrao);
    }
}
