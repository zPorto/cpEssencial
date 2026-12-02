package br.com.cpessencial.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

/** Contexto de execução de um comando: quem executou, argumentos e atalhos úteis. */
public final class Ctx {

    public final Modulo mod;
    public final Comando cmd;
    public final CommandSender sender;
    public final String[] args;

    Ctx(Modulo mod, Comando cmd, CommandSender sender, String[] args) {
        this.mod = mod;
        this.cmd = cmd;
        this.sender = sender;
        this.args = args;
    }

    /** Quantidade de argumentos. */
    public int n() {
        return args.length;
    }

    /** Argumento i (ou null se não existir). */
    public String arg(int i) {
        return i < args.length ? args[i] : null;
    }

    /** Argumento i obrigatório (mostra o uso correto se faltar). */
    public String argObrigatorio(int i) {
        if (i >= args.length) throw Falha.uso();
        return args[i];
    }

    /** Argumento i obrigatório; se faltar, mostra a sintaxe do subcomando (ex.: "cena remover &lt;numero&gt;"). */
    public String argObrigatorio(int i, String usoDoSubcomando) {
        if (i >= args.length) throw Falha.uso(usoDoSubcomando);
        return args[i];
    }

    /** Inteiro obrigatório; se faltar, mostra a sintaxe do subcomando. */
    public int inteiro(int i, String usoDoSubcomando) {
        argObrigatorio(i, usoDoSubcomando);
        return inteiro(i);
    }

    /** Junta os argumentos a partir de i (para motivos, textos etc.). */
    public String resto(int i) {
        if (i >= args.length) return "";
        return String.join(" ", Arrays.copyOfRange(args, i, args.length));
    }

    public boolean ehJogador() {
        return sender instanceof Player;
    }

    /** Quem executou, exigindo que seja um jogador. */
    public Player jogador() {
        if (sender instanceof Player p) return p;
        throw Falha.msg("apenas-jogadores");
    }

    /** Jogador online pelo nome (ou pelo apelido do módulo Nick) no argumento i. */
    public Player online(int i) {
        String nome = argObrigatorio(i);
        Player p = Bukkit.getPlayerExact(nome);
        if (p == null) p = Apelidos.jogador(nome);
        if (p == null) p = Bukkit.getPlayer(nome);
        if (p == null || (sender instanceof Player eu && !eu.canSee(p) && !eu.hasPermission(Permissoes.VER_INVISIVEIS))) {
            throw Falha.msg("jogador-nao-encontrado", "jogador", nome);
        }
        // Folia: o alvo está em outra região (outra thread). O comando é refeito inteiro na thread dele (Comando.execute).
        if (Agenda.FOLIA && !Bukkit.isOwnedByCurrentRegion(p)) throw new OutraRegiao(p);
        return p;
    }

    /** Folia: o comando precisa rodar na thread de outro jogador (ver {@link #online}). */
    static final class OutraRegiao extends RuntimeException {
        final Player alvo;

        OutraRegiao(Player alvo) {
            super(null, null, false, false);
            this.alvo = alvo;
        }
    }

    /** Alvo do comando: o jogador no argumento i se informado (exigindo a permissão "outros"), senão quem executou. */
    public Player alvoOuEu(int i, String permissaoOutros) {
        if (arg(i) == null) return jogador();
        Player alvo = online(i);
        if (alvo != sender) permissao(permissaoOutros);
        return alvo;
    }

    public World mundo(int i) {
        String nome = argObrigatorio(i);
        World w = Bukkit.getWorld(nome);
        if (w == null) throw Falha.msg("mundo-nao-encontrado", "mundo", nome);
        return w;
    }

    public int inteiro(int i) {
        String a = argObrigatorio(i);
        try {
            return Integer.parseInt(a);
        } catch (NumberFormatException e) {
            throw Falha.msg("numero-invalido", "valor", a);
        }
    }

    public double decimal(int i) {
        String a = argObrigatorio(i);
        try {
            return Double.parseDouble(a.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw Falha.msg("numero-invalido", "valor", a);
        }
    }

    public boolean tem(String permissao) {
        return sender.hasPermission(permissao);
    }

    public void permissao(String permissao) {
        if (!sender.hasPermission(permissao)) throw Falha.msg("sem-permissao");
    }

    public void msg(String chave, Object... kv) {
        mod.msg(sender, chave, kv);
    }

    public void msg(CommandSender para, String chave, Object... kv) {
        mod.msg(para, chave, kv);
    }

    /** Linha que separa um bloco de várias mensagens do resto do chat (antes e depois do bloco). */
    public void separador() {
        mod.separador(sender);
    }

    public void cooldown(String chave) {
        mod.verificarCooldown(sender, chave);
    }

    public void marcarCooldown(String chave) {
        mod.marcarCooldown(sender, chave);
    }

    // ------------------------------------------------------------------ sugestões

    /** Índice do argumento sendo digitado (para sugestões). */
    public int digitando() {
        return args.length - 1;
    }

    public List<String> jogadores() {
        List<String> l = new java.util.ArrayList<>(Bukkit.getOnlinePlayers().stream()
                .filter(p -> !(sender instanceof Player eu) || eu.canSee(p))
                .map(Player::getName).toList());
        for (String a : Apelidos.sugestoes()) if (!l.contains(a)) l.add(a);
        return l;
    }

    public List<String> mundos() {
        return Bukkit.getWorlds().stream().map(World::getName).toList();
    }
}
