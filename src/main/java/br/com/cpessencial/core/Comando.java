package br.com.cpessencial.core;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;

/** Um comando do plugin, registrado pela API de comandos do Paper (Brigadier). */
public final class Comando implements BasicCommand {

    @FunctionalInterface
    public interface Executor {
        void executar(Ctx c);
    }

    /** Recebe o contexto; o argumento sendo digitado é o último (índice c.n() - 1). */
    @FunctionalInterface
    public interface Sugestor {
        Collection<String> sugerir(Ctx c);
    }

    private final Modulo modulo;
    private final String id;
    private final String permissao;
    private final String uso;
    private final List<String> apelidosPadrao;
    private final Executor executor;
    private Sugestor sugestor;
    private String descricao = "";
    private String rotulo;
    private final List<Parte> partes = new ArrayList<>();

    /**
     * Uma forma de usar o comando, com permissão própria (null = a do comando).
     * Ex.: /tutorial tem "pular" para todos e "cena ..." só para quem edita o tutorial.
     */
    public record Parte(String permissao, String uso, String descricao) {}

    Comando(Modulo modulo, String id, String permissao, String uso, List<String> apelidosPadrao, Executor executor) {
        this.modulo = modulo;
        this.id = id;
        this.permissao = permissao;
        this.uso = uso;
        this.apelidosPadrao = apelidosPadrao;
        this.executor = executor;
        this.rotulo = apelidosPadrao.isEmpty() ? id : apelidosPadrao.getFirst();
    }

    public Comando sugestoes(Sugestor s) {
        this.sugestor = s;
        return this;
    }

    public Comando descricao(String d) {
        this.descricao = d;
        geracaoTr = -1;
        return this;
    }

    /**
     * Declara uma parte do comando com permissão própria. Quando o comando tem partes, as listas de
     * comandos (e a mensagem de uso) mostram só as partes que o jogador pode usar, uma por linha.
     */
    public Comando parte(String permissao, String uso, String descricao) {
        partes.add(new Parte(permissao, uso, descricao));
        return this;
    }

    /** As partes que o jogador pode usar (sem partes declaradas: o comando inteiro). */
    public List<Parte> partesPara(CommandSender s) {
        if (partes.isEmpty()) return List.of(new Parte(permissao, uso(), descricao()));
        // tradução das partes, na mesma ordem (comandos.<modulo>.<comando>.partes: [{uso, descricao}, ...])
        traducoes();
        List<java.util.Map<?, ?>> tr = partesTr;
        List<Parte> l = new ArrayList<>();
        for (int i = 0; i < partes.size(); i++) {
            Parte p = partes.get(i);
            String perm = p.permissao() == null ? permissao : p.permissao();
            if (perm != null && !s.hasPermission(perm)) continue;
            java.util.Map<?, ?> t = i < tr.size() ? tr.get(i) : java.util.Map.of();
            Object u = t.get("uso"), d = t.get("descricao");
            l.add(new Parte(perm, u != null ? String.valueOf(u) : p.uso(), d != null ? String.valueOf(d) : p.descricao()));
        }
        return l;
    }

    public String id() {
        return id;
    }

    /**
     * As formas de usar o comando numa linha só, separadas por "•": "comandos [modulo] • recarregar • <modulos|pacotes>".
     * Cada forma explica o que faz ao passar o mouse e é digitada ao clicar.
     */
    private Texto.Formatado formas(List<Parte> ps) {
        List<String> l = new ArrayList<>();
        for (Parte p : ps) {
            if (p.uso() == null || p.uso().isBlank()) continue; // o comando sozinho: não precisa explicar
            String desc = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(p.descricao()).replace('\'', '’');
            String sugerir = p.uso().replaceAll("[<\\[].*$", "").trim(); // só a parte fixa (ex.: "comandos")
            String acao = sugerir.isEmpty() ? "" : "<click:suggest_command:'/" + rotulo + " " + sugerir.replace("'", "") + " '>";
            l.add("<hover:show_text:'<normal>" + desc + "'>" + acao + Texto.uso(p.uso()).texto() + (acao.isEmpty() ? "" : "</click>") + "</hover>");
        }
        if (l.isEmpty()) return Texto.uso(uso());
        return Texto.fmt(String.join("<suave>  •  </suave>", l));
    }

    /** Sintaxe no idioma escolhido (idiomas/<idioma>.yml > comandos.<modulo>.<comando>.uso). */
    public String uso() {
        traducoes();
        return usoTr;
    }

    /** Descrição no idioma escolhido (idiomas/<idioma>.yml > comandos.<modulo>.<comando>.descricao). */
    public String descricao() {
        traducoes();
        return descricaoTr;
    }

    // traduções guardadas até o idioma ser lido de novo (as listas de ajuda pedem as de todos os comandos toda vez)
    private volatile int geracaoTr = -1;
    private String usoTr, descricaoTr;
    private List<java.util.Map<?, ?>> partesTr = List.of();

    private void traducoes() {
        int g = Idioma.geracao();
        if (g == geracaoTr) return;
        usoTr = traduzir("uso", uso);
        descricaoTr = traduzir("descricao", descricao);
        partesTr = Idioma.mapas(caminhoIdioma() + "partes");
        geracaoTr = g;
    }

    /** Sintaxe como está no código (a documentação usa esta, porque explica cada parte dela). */
    public String usoOriginal() {
        return uso;
    }

    public String descricaoOriginal() {
        return descricao;
    }

    /** As partes como estão no código: {permissão, uso, descrição}. */
    public List<Parte> partes() {
        return List.copyOf(partes);
    }

    private String caminhoIdioma() {
        return "comandos." + modulo.id() + "." + id + ".";
    }

    private String traduzir(String campo, String padrao) {
        return Idioma.t(caminhoIdioma() + campo, padrao);
    }

    /** Sintaxe de um subcomando (ex.: "cena remover <numero>") no idioma: comandos.<modulo>.<comando>.usos."<texto>". */
    public String traduzirUso(String especifico) {
        if (especifico == null) return null;
        var s = Idioma.secaoAtual(caminhoIdioma() + "usos");
        if (s == null) return especifico;
        for (String k : s.getKeys(false)) if (k.equals(especifico)) return s.getString(k, especifico);
        return especifico;
    }

    public List<String> apelidosPadrao() {
        return apelidosPadrao;
    }

    public String rotulo() {
        return rotulo;
    }

    public void definirRotulo(String r) {
        this.rotulo = r;
    }

    @Override
    public String permission() {
        return permissao;
    }

    @Override
    public void execute(CommandSourceStack fonte, String[] args) {
        CommandSender s = fonte.getSender();
        if (!modulo.ativo()) return;
        if (permissao != null && !s.hasPermission(permissao)) {
            modulo.msg(s, "sem-permissao");
            return;
        }
        // "/<qualquer comando do módulo> ?" mostra a ajuda do módulo
        if (args.length >= 1 && args.length <= 2 && args[0].equals("?") && (args.length == 1 || args[1].matches("[0-9]{1,3}"))) {
            modulo.mostrarAjuda(s, args.length == 2 ? Integer.parseInt(args[1]) : 1);
            return;
        }
        Ctx c = new Ctx(modulo, this, s, args);
        long inicio = Medidor.LIGADO ? System.nanoTime() : 0;
        try {
            executor.executar(c);
        } catch (Ctx.OutraRegiao r) {
            // Folia: refaz o comando na thread do jogador alvo (lá ele é "da região" e pode ser mexido)
            Agenda.noJogador(modulo.plugin, r.alvo, () -> execute(fonte, args));
        } catch (Falha f) {
            if (f.isUso()) {
                if (f.usoEspecifico() != null || partes.isEmpty()) {
                    String sintaxe = f.usoEspecifico() != null ? traduzirUso(f.usoEspecifico()) : uso();
                    modulo.msg(s, "uso", "comando", rotulo, "uso", Texto.uso(sintaxe), "descricao", descricao());
                } else {
                    // uma mensagem só, com as formas que este jogador pode usar separadas por "•"
                    // (não mostra as de admin para quem não é); passar o mouse explica, clicar digita
                    modulo.msg(s, "uso", "comando", rotulo, "uso", formas(partesPara(s)), "descricao", descricao());
                }
            }
            else modulo.msg(s, f.chave(), f.kv());
        } catch (Exception e) {
            modulo.msg(s, "erro-interno");
            modulo.plugin.getLogger().log(Level.SEVERE, "Erro ao executar /" + rotulo, e);
        } finally {
            if (Medidor.LIGADO) Medidor.registrar("/" + rotulo + (args.length > 0 ? " " + String.join(" ", args) : ""), System.nanoTime() - inicio);
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack fonte, String[] args) {
        if (sugestor == null) return List.of();
        CommandSender s = fonte.getSender();
        if (permissao != null && !s.hasPermission(permissao)) return List.of();
        if (args.length == 0) args = new String[]{""};
        Ctx c = new Ctx(modulo, this, s, args);
        String atual = args[args.length - 1].toLowerCase();
        List<String> saida = new ArrayList<>();
        try {
            for (String opcao : sugestor.sugerir(c)) {
                if (opcao.toLowerCase().startsWith(atual)) saida.add(opcao);
            }
        } catch (Falha ignorada) {
            return List.of();
        }
        return saida;
    }
}
