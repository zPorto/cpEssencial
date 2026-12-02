package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Locais;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Contas registradas (dados/autenticacao.yml), por nome em minúsculas (em offline-mode o UUID vem do nome).
 * Usada por várias threads (a tela "antes de entrar" roda fora da thread principal): tudo é sincronizado.
 *
 * <pre>
 * contas:
 *   steve: {nome: Steve, uuid: ..., senha: pbkdf2$..., email: ..., registrado-em: ..., ultimo-login: ..., ip-registro: ..., ultimo-ip: ..., falhas: 0, sessao: {ip: ..., ate: ...}}
 * local-de-espera: {mundo, x, y, z, yaw, pitch}
 * pendentes:            # onde o jogador estava antes de ir para o local de espera (caso o servidor caia)
 *   steve: {mundo, x, y, z, yaw, pitch}
 * </pre>
 */
final class Contas {

    /** Uma conta. Os campos só são mudados com o objeto Contas travado. */
    static final class Conta {
        final String chave;
        String nome;
        UUID uuid;
        String senha;
        String email;
        long registradoEm;
        long ultimoLogin;
        String ipRegistro;
        String ultimoIp;
        int falhas;
        String sessaoIp;
        long sessaoAte;

        Conta(String chave) {
            this.chave = chave;
        }
    }

    private final CpEssencial plugin;
    private final ConfigArquivo arquivo;
    private final Map<String, Conta> contas = new HashMap<>();
    private Location localDeEspera;

    Contas(CpEssencial plugin) {
        this.plugin = plugin;
        this.arquivo = new ConfigArquivo(plugin, "dados/autenticacao.yml", false);
        carregar();
    }

    static String chave(String nome) {
        return nome.toLowerCase(Locale.ROOT);
    }

    synchronized void carregar() {
        arquivo.recarregar();
        contas.clear();
        ConfigurationSection s = arquivo.yaml().getConfigurationSection("contas");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                ConfigurationSection c = s.getConfigurationSection(k);
                if (c == null) continue;
                Conta conta = new Conta(chave(k));
                conta.nome = c.getString("nome", k);
                try {
                    conta.uuid = c.getString("uuid") == null ? null : UUID.fromString(c.getString("uuid"));
                } catch (IllegalArgumentException ignorado) {
                    conta.uuid = null;
                }
                conta.senha = c.getString("senha");
                conta.email = c.getString("email");
                conta.registradoEm = c.getLong("registrado-em");
                conta.ultimoLogin = c.getLong("ultimo-login");
                conta.ipRegistro = c.getString("ip-registro");
                conta.ultimoIp = c.getString("ultimo-ip");
                conta.falhas = c.getInt("falhas");
                conta.sessaoIp = c.getString("sessao.ip");
                conta.sessaoAte = c.getLong("sessao.ate");
                contas.put(conta.chave, conta);
            }
        }
        localDeEspera = Locais.ler(arquivo.yaml().getConfigurationSection("local-de-espera"));
    }

    // ------------------------------------------------------------------ leitura

    synchronized Conta conta(String nome) {
        return nome == null ? null : contas.get(chave(nome));
    }

    synchronized boolean existe(String nome) {
        return contas.containsKey(chave(nome));
    }

    synchronized int total() {
        return contas.size();
    }

    /** Contas registradas ou usadas por último a partir de um IP. */
    synchronized List<Conta> doIp(String ip) {
        List<Conta> l = new ArrayList<>();
        for (Conta c : contas.values()) {
            if (ip.equals(c.ipRegistro) || ip.equals(c.ultimoIp)) l.add(c);
        }
        return l;
    }

    synchronized int registradasNoIp(String ip) {
        int n = 0;
        for (Conta c : contas.values()) if (ip.equals(c.ipRegistro)) n++;
        return n;
    }

    /** true se a conta tem uma sessão aberta para este IP (não precisa digitar a senha de novo). */
    synchronized boolean sessaoValida(String nome, String ip) {
        Conta c = conta(nome);
        return c != null && ip != null && ip.equals(c.sessaoIp) && System.currentTimeMillis() < c.sessaoAte;
    }

    synchronized List<String> nomes() {
        List<String> l = new ArrayList<>();
        for (Conta c : contas.values()) l.add(c.nome);
        return l;
    }

    // ------------------------------------------------------------------ escrita

    synchronized Conta criar(String nome, UUID uuid, String hash, String ip) {
        Conta c = new Conta(chave(nome));
        c.nome = nome;
        c.uuid = uuid;
        c.senha = hash;
        c.registradoEm = System.currentTimeMillis();
        c.ultimoLogin = c.registradoEm;
        c.ipRegistro = ip;
        c.ultimoIp = ip;
        contas.put(c.chave, c);
        salvar();
        return c;
    }

    synchronized void apagar(String nome) {
        contas.remove(chave(nome));
        arquivo.yaml().set("pendentes." + chave(nome), null);
        salvar();
    }

    /** Login certo: guarda IP, horário e (se minutos &gt; 0) abre a sessão. */
    synchronized void entrou(Conta c, String ip, int minutosDeSessao) {
        c.ultimoLogin = System.currentTimeMillis();
        c.ultimoIp = ip;
        c.falhas = 0;
        if (minutosDeSessao > 0 && ip != null) {
            c.sessaoIp = ip;
            c.sessaoAte = c.ultimoLogin + minutosDeSessao * 60_000L;
        } else {
            c.sessaoIp = null;
            c.sessaoAte = 0;
        }
        salvar();
    }

    synchronized void errou(Conta c) {
        c.falhas++;
        salvar();
    }

    synchronized void encerrarSessao(Conta c) {
        c.sessaoIp = null;
        c.sessaoAte = 0;
        salvar();
    }

    synchronized void definirSenha(Conta c, String hash) {
        c.senha = hash;
        c.sessaoIp = null;
        c.sessaoAte = 0;
        c.falhas = 0;
        salvar();
    }

    synchronized void definirEmail(Conta c, String email) {
        c.email = email;
        salvar();
    }

    // ------------------------------------------------------------------ locais

    synchronized Location localDeEspera() {
        return localDeEspera;
    }

    synchronized void definirLocalDeEspera(Location l) {
        localDeEspera = l;
        arquivo.yaml().set("local-de-espera", null);
        Locais.salvar(arquivo.yaml().createSection("local-de-espera"), l);
        salvar();
    }

    /** Onde o jogador estava antes de ir para o local de espera (sobrevive a uma queda do servidor). */
    synchronized Location pendente(String nome) {
        return Locais.ler(arquivo.yaml().getConfigurationSection("pendentes." + chave(nome)));
    }

    synchronized void definirPendente(String nome, Location l) {
        arquivo.yaml().set("pendentes." + chave(nome), null);
        if (l != null && l.getWorld() != null) Locais.salvar(arquivo.yaml().createSection("pendentes." + chave(nome)), l);
        salvar();
    }

    // ------------------------------------------------------------------ disco

    /** Grava o arquivo inteiro (chamado com o objeto travado; é rápido, o arquivo é pequeno). */
    private void salvar() {
        var y = arquivo.yaml();
        y.set("contas", null);
        ConfigurationSection s = y.createSection("contas");
        for (Conta c : contas.values()) {
            ConfigurationSection cs = s.createSection(c.chave);
            cs.set("nome", c.nome);
            cs.set("uuid", c.uuid == null ? null : c.uuid.toString());
            cs.set("senha", c.senha);
            cs.set("email", c.email);
            cs.set("registrado-em", c.registradoEm);
            cs.set("ultimo-login", c.ultimoLogin);
            cs.set("ip-registro", c.ipRegistro);
            cs.set("ultimo-ip", c.ultimoIp);
            cs.set("falhas", c.falhas);
            if (c.sessaoIp != null) {
                cs.set("sessao.ip", c.sessaoIp);
                cs.set("sessao.ate", c.sessaoAte);
            }
        }
        String conteudo = y.saveToString();
        long versao = ++versaoAtual;
        if (Bukkit.isPrimaryThread() && plugin.isEnabled()) {
            // na thread principal, grava em segundo plano para não travar o servidor
            br.com.cpessencial.core.Agenda.assincrono(plugin, () -> gravar(conteudo, versao));
        } else {
            gravar(conteudo, versao);
        }
    }

    private final Object travaDisco = new Object();
    private long versaoAtual;
    private long versaoGravada;

    /** Grava no disco; uma versão mais antiga que chegue atrasada é ignorada. */
    private void gravar(String conteudo, long versao) {
        synchronized (travaDisco) {
            if (versao < versaoGravada) return;
            versaoGravada = versao;
            java.io.File f = new java.io.File(plugin.getDataFolder(), "dados/autenticacao.yml");
            try {
                f.getParentFile().mkdirs();
                java.nio.file.Files.writeString(f.toPath(), conteudo, java.nio.charset.StandardCharsets.UTF_8);
                br.com.cpessencial.core.ConfigArquivo.tambemNoBanco("dados/autenticacao.yml", conteudo);
            } catch (java.io.IOException e) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Não foi possível salvar dados/autenticacao.yml", e);
            }
        }
    }
}
