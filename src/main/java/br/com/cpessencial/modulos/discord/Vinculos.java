package br.com.cpessencial.modulos.discord;

import br.com.cpessencial.core.ConfigArquivo;
import org.bukkit.configuration.ConfigurationSection;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Contas do Minecraft vinculadas a contas do Discord (dados/discord.yml) e os códigos de vínculo.
 * <p>
 * Seguro entre threads: os comandos do Discord chegam fora do tick. Os códigos têm 6 dígitos de um gerador seguro,
 * valem por pouco tempo e cada conta do Discord tem um limite de tentativas erradas (contra quem tenta adivinhar).
 * A gravação no disco é pedida no tick do servidor ({@link #gravar}), como em todo o plugin.
 */
final class Vinculos {

    /** Resultado de usar um código no Discord. */
    enum Resultado { VINCULADO, INVALIDO, BLOQUEADO, DISCORD_JA_VINCULADO }

    record Uso(Resultado resultado, UUID jogador, String nome) {}

    private record Codigo(UUID jogador, String nome, long ate) {}

    private record Erros(int quantos, long desde) {}

    private static final int MAX_ERROS = 5;
    private static final long JANELA_ERROS_MS = 10 * 60_000L;

    private final ConfigArquivo dados;
    private final Map<UUID, String> porJogador = new ConcurrentHashMap<>();
    private final Map<String, UUID> porDiscord = new ConcurrentHashMap<>();
    private final Map<UUID, String> nomes = new ConcurrentHashMap<>();
    /** Nome da conta do Discord de cada jogador (como era ao vincular). */
    private final Map<UUID, String> contas = new ConcurrentHashMap<>();
    private final Map<String, Codigo> codigos = new ConcurrentHashMap<>();
    private final Map<String, Erros> erros = new ConcurrentHashMap<>();
    private final SecureRandom aleatorio = new SecureRandom();

    Vinculos(ConfigArquivo dados) {
        this.dados = dados;
        ConfigurationSection s = dados.yaml().getConfigurationSection("vinculos");
        if (s != null) for (String k : s.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                String discord = s.getString(k + ".discord", "");
                if (discord.isBlank()) continue;
                porJogador.put(id, discord);
                porDiscord.put(discord, id);
                nomes.put(id, s.getString(k + ".nome", ""));
                contas.put(id, s.getString(k + ".conta", ""));
            } catch (IllegalArgumentException ignorado) {
                // chave que não é um UUID
            }
        }
    }

    String discordDe(UUID jogador) {
        return porJogador.get(jogador);
    }

    UUID jogadorDe(String discordId) {
        return porDiscord.get(discordId);
    }

    String nomeDe(UUID jogador) {
        return nomes.getOrDefault(jogador, "");
    }

    /** Nome da conta do Discord vinculada ("" se não souber). */
    String contaDe(UUID jogador) {
        return contas.getOrDefault(jogador, "");
    }

    int quantidade() {
        return porJogador.size();
    }

    /** Um código novo para o jogador (o anterior dele deixa de valer). */
    String gerarCodigo(UUID jogador, String nome, long validadeMs) {
        limpar();
        codigos.values().removeIf(c -> c.jogador().equals(jogador));
        String c;
        do {
            c = String.format("%06d", aleatorio.nextInt(1_000_000));
        } while (codigos.containsKey(c));
        codigos.put(c, new Codigo(jogador, nome, System.currentTimeMillis() + validadeMs));
        return c;
    }

    /** O código que o jogador já tem (ainda válido), ou null. */
    String codigoDe(UUID jogador) {
        limpar();
        for (var e : codigos.entrySet()) if (e.getValue().jogador().equals(jogador)) return e.getKey();
        return null;
    }

    /** Usa um código digitado no Discord: se valer, vincula as contas. */
    Uso usar(String discordId, String conta, String codigo) {
        limpar();
        long agora = System.currentTimeMillis();
        Erros e = erros.get(discordId);
        if (e != null && e.quantos() >= MAX_ERROS && agora - e.desde() < JANELA_ERROS_MS) return new Uso(Resultado.BLOQUEADO, null, null);
        if (porDiscord.containsKey(discordId)) return new Uso(Resultado.DISCORD_JA_VINCULADO, porDiscord.get(discordId), null);
        Codigo c = codigo == null ? null : codigos.remove(codigo.trim());
        if (c == null) {
            erros.merge(discordId, new Erros(1, agora), (a, b) -> agora - a.desde() > JANELA_ERROS_MS ? b : new Erros(a.quantos() + 1, a.desde()));
            return new Uso(Resultado.INVALIDO, null, null);
        }
        erros.remove(discordId);
        vincular(c.jogador(), discordId, c.nome(), conta);
        return new Uso(Resultado.VINCULADO, c.jogador(), c.nome());
    }

    void vincular(UUID jogador, String discordId, String nome, String conta) {
        String antigo = porJogador.put(jogador, discordId);
        if (antigo != null && !antigo.equals(discordId)) porDiscord.remove(antigo);
        UUID outro = porDiscord.put(discordId, jogador);
        if (outro != null && !outro.equals(jogador)) porJogador.remove(outro);
        nomes.put(jogador, nome == null ? "" : nome);
        contas.put(jogador, conta == null ? "" : conta);
    }

    /** Desfaz o vínculo do jogador; devolve o ID do Discord que estava vinculado (ou null). */
    String desvincular(UUID jogador) {
        String d = porJogador.remove(jogador);
        if (d != null) porDiscord.remove(d);
        nomes.remove(jogador);
        contas.remove(jogador);
        return d;
    }

    /** Apaga códigos vencidos (e limpa as tentativas antigas). */
    private void limpar() {
        long agora = System.currentTimeMillis();
        codigos.values().removeIf(c -> c.ate() < agora);
        if (erros.size() > 100) erros.values().removeIf(e -> agora - e.desde() > JANELA_ERROS_MS);
    }

    /** Grava no disco (chamar no tick do servidor; a escrita em si sai fora dele). */
    void gravar() {
        dados.yaml().set("vinculos", null);
        for (var e : porJogador.entrySet()) {
            dados.yaml().set("vinculos." + e.getKey() + ".discord", e.getValue());
            dados.yaml().set("vinculos." + e.getKey() + ".nome", nomes.getOrDefault(e.getKey(), ""));
            dados.yaml().set("vinculos." + e.getKey() + ".conta", contas.getOrDefault(e.getKey(), ""));
        }
        dados.salvar();
    }

    /** Os grupos que o vínculo deu ao jogador (cargos do Discord -> grupos do Minecraft). */
    List<String> gruposDados(UUID jogador) {
        return dados.yaml().getStringList("grupos." + jogador);
    }

    void gruposDados(UUID jogador, List<String> grupos) {
        dados.yaml().set("grupos." + jogador, grupos.isEmpty() ? null : grupos);
    }
}
