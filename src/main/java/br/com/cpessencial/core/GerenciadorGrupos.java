package br.com.cpessencial.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lê o pacotes.yml e registra no servidor uma permissão por pacote (cpessencial.pacote.&lt;nome&gt;).
 * O nome antigo (cpessencial.grupo.&lt;nome&gt;, do antigo grupos.yml) continua funcionando.
 *
 * Não é um plugin de permissões: não guarda quem tem qual pacote e só aceita permissões do
 * próprio cpEssencial. O plugin de permissões do servidor (LuckPerms etc.) é que dá o pacote aos
 * grupos dele.
 */
public final class GerenciadorGrupos implements org.bukkit.event.Listener {

    public static final String ARQUIVO = "pacotes.yml";

    private final JavaPlugin plugin;
    private final ConfigArquivo arquivo;
    private final List<GrupoDef> grupos = new ArrayList<>();
    private final List<String> avisos = new ArrayList<>();
    private final Set<String> registrados = new HashSet<>();

    public GerenciadorGrupos(JavaPlugin plugin) {
        this.plugin = plugin;
        migrarNomeAntigo(plugin);
        // sem padrões do .jar: o que o usuário apagou de um pacote não pode "voltar sozinho"
        this.arquivo = new ConfigArquivo(plugin, ARQUIVO, false);
    }

    /** Versões antigas usavam grupos.yml: renomeia para pacotes.yml (o conteúdo continua valendo). */
    private static void migrarNomeAntigo(JavaPlugin plugin) {
        java.io.File antigo = new java.io.File(plugin.getDataFolder(), "grupos.yml");
        java.io.File novo = new java.io.File(plugin.getDataFolder(), ARQUIVO);
        if (antigo.isFile() && !novo.exists()) {
            if (antigo.renameTo(novo)) plugin.getLogger().info("grupos.yml agora se chama pacotes.yml (pacotes de permissões). Nada foi perdido.");
        }
        // a seção principal também mudou de nome: "grupos:" -> "pacotes:" (mantendo os comentários)
        if (novo.isFile()) {
            try {
                String texto = java.nio.file.Files.readString(novo.toPath(), java.nio.charset.StandardCharsets.UTF_8);
                if (!texto.matches("(?s).*(?m:^pacotes:).*") && texto.matches("(?s).*(?m:^grupos:).*")) {
                    java.nio.file.Files.writeString(novo.toPath(), texto.replaceFirst("(?m)^grupos:", "pacotes:"),
                            java.nio.charset.StandardCharsets.UTF_8);
                }
            } catch (java.io.IOException e) {
                plugin.getLogger().warning("Não consegui atualizar o pacotes.yml: " + e.getMessage());
            }
        }
    }

    public List<GrupoDef> grupos() {
        return Collections.unmodifiableList(grupos);
    }

    public List<String> avisos() {
        return Collections.unmodifiableList(avisos);
    }

    /** Conteúdo atual do pacotes.yml (como está no arquivo, sem padrões). */
    public YamlConfiguration yaml() {
        return arquivo.yaml();
    }

    /** Lê o arquivo, registra as permissões-pacote e atualiza quem está online. */
    public void aplicar() {
        arquivo.recarregar();
        ler(arquivo.yaml());
        registrar();
        for (String a : avisos) plugin.getLogger().warning("[pacotes.yml] " + a);
        for (Player p : Bukkit.getOnlinePlayers()) {
            // na thread do jogador (no Folia, cada um pode estar numa região diferente)
            Agenda.noJogador(plugin, p, () -> {
                p.recalculatePermissions();
                anexarPadroes(p);
                p.updateCommands(); // comandos que o jogador passou a ver (ou deixou de ver) no Tab
            });
        }
    }

    // ------------------------------------------------------------------ Folia: pacotes padrão

    /**
     * Folia: o servidor dá a quem entra as permissões-pacote padrão (padrao: todos / op), mas não as permissões que
     * elas incluem (filhas), então os comandos do pacote Jogador ficavam desconhecidos. Aqui elas são anexadas ao
     * jogador, já expandidas. No Paper e no Purpur o próprio servidor faz isso: nada é anexado.
     */
    private final Map<java.util.UUID, org.bukkit.permissions.PermissionAttachment> anexos = new java.util.concurrent.ConcurrentHashMap<>();

    private void anexarPadroes(Player p) {
        if (!Agenda.FOLIA) return;
        var antigo = anexos.remove(p.getUniqueId());
        if (antigo != null) {
            try {
                p.removeAttachment(antigo);
            } catch (IllegalArgumentException ignorado) {
                // já tinha saído
            }
        }
        PluginManager pm = Bukkit.getPluginManager();
        Map<String, Boolean> efetivas = new HashMap<>();
        // os pacotes registrados pelo plugin cujo padrão vale para este jogador (todos, ou op para OPs). No Folia, a lista
        // de permissões padrão do servidor só tem as que existiam ao ligar: as registradas depois (os pacotes) não entram.
        for (String nome : registrados) {
            Permission pacote = pm.getPermission(nome);
            if (pacote == null || !pacote.getDefault().getValue(p.isOp())) continue;
            efetivas.put(nome, true);
            expandir(pm, pacote.getChildren(), false, efetivas, new HashSet<>());
        }
        if (Medidor.LIGADO) plugin.getLogger().info("[medir] pacotes padrão de " + p.getName() + " -> " + efetivas.size() + " permissão(ões)");
        if (efetivas.isEmpty()) return;
        var anexo = p.addAttachment(plugin);
        efetivas.forEach(anexo::setPermission);
        anexos.put(p.getUniqueId(), anexo);
    }

    private static void expandir(PluginManager pm, Map<String, Boolean> filhos, boolean inverter, Map<String, Boolean> saida, Set<String> vistos) {
        for (var e : filhos.entrySet()) {
            String nome = e.getKey().toLowerCase(Locale.ROOT);
            boolean valor = e.getValue() ^ inverter;
            saida.put(nome, valor);
            Permission filha = pm.getPermission(nome);
            if (filha != null && vistos.add(nome)) expandir(pm, filha.getChildren(), !valor, saida, vistos);
        }
    }

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void aoEntrar(org.bukkit.event.player.PlayerJoinEvent e) {
        if (!Agenda.FOLIA) return;
        anexarPadroes(e.getPlayer());
        e.getPlayer().updateCommands();
    }

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void aoSair(org.bukkit.event.player.PlayerQuitEvent e) {
        anexos.remove(e.getPlayer().getUniqueId());
    }

    /** Ao desligar o plugin: remove as permissões-pacote registradas. */
    public void desregistrar() {
        PluginManager pm = Bukkit.getPluginManager();
        for (String n : registrados) pm.removePermission(n);
        registrados.clear();
    }

    // ------------------------------------------------------------------ leitura e validação

    private void ler(YamlConfiguration y) {
        grupos.clear();
        avisos.clear();
        // "pacotes:" (atual) ou "grupos:" (arquivos antigos)
        ConfigurationSection s = y.getConfigurationSection("pacotes");
        if (s == null) s = y.getConfigurationSection("grupos");
        if (s == null) {
            avisos.add("não tem a seção 'pacotes:'. Nenhum pacote foi criado.");
            return;
        }

        Set<String> conhecidas = new HashSet<>();
        for (Permission p : plugin.getPluginMeta().getPermissions()) conhecidas.add(p.getName().toLowerCase(Locale.ROOT));

        List<String> ids = new ArrayList<>();
        for (String chave : s.getKeys(false)) {
            String id = chave.toLowerCase(Locale.ROOT);
            if (!id.matches("[a-z0-9_-]{1,32}")) {
                avisos.add("pacote '" + chave + "' ignorado: use só letras minúsculas, números, - e _.");
                continue;
            }
            if (!s.isConfigurationSection(chave)) {
                avisos.add("pacote '" + chave + "' ignorado: precisa ter os campos (nome, permissoes...).");
                continue;
            }
            ids.add(id);
        }

        for (String chave : s.getKeys(false)) {
            String id = chave.toLowerCase(Locale.ROOT);
            if (!ids.contains(id)) continue;
            ConfigurationSection g = s.getConfigurationSection(chave);

            String nome = g.getString("nome", Character.toUpperCase(id.charAt(0)) + id.substring(1));
            String descricao = g.getString("descricao", "Pacote " + nome + " do cpEssencial");
            PermissionDefault padrao = padrao(id, g.getString("padrao", "ninguem"));

            List<String> herda = new ArrayList<>();
            for (String h : g.getStringList("herda")) {
                String hid = h.toLowerCase(Locale.ROOT).trim();
                if (hid.equals(id)) avisos.add("pacote '" + id + "' não pode herdar dele mesmo.");
                else if (!ids.contains(hid)) avisos.add("pacote '" + id + "' herda '" + h + "', que não existe neste arquivo (ignorado).");
                else if (!herda.contains(hid)) herda.add(hid);
            }

            List<String> perms = new ArrayList<>();
            for (String bruto : g.getStringList("permissoes")) {
                String p = bruto.trim().toLowerCase(Locale.ROOT);
                boolean tirar = p.startsWith("-");
                String no = tirar ? p.substring(1).trim() : p;
                if (no.isEmpty()) continue;
                if (!no.startsWith("cpessencial.")) {
                    avisos.add("pacote '" + id + "': '" + bruto + "' ignorada. Aqui só entram permissões do cpEssencial (cpessencial.*); "
                            + "as de outros plugins ficam no seu plugin de permissões.");
                    continue;
                }
                String prefixo = no.startsWith(GrupoDef.PREFIXO) ? GrupoDef.PREFIXO : no.startsWith(GrupoDef.PREFIXO_ANTIGO) ? GrupoDef.PREFIXO_ANTIGO : null;
                if (prefixo != null) {
                    avisos.add("pacote '" + id + "': para incluir outro pacote use 'herda: [" + no.substring(prefixo.length()) + "]' em vez de '" + bruto + "'.");
                    continue;
                }
                if (!conhecidas.contains(no) && !no.startsWith("cpessencial.warps.warp.") && !no.startsWith("cpessencial.kits.")) {
                    avisos.add("pacote '" + id + "': permissão '" + no + "' não existe no cpEssencial (erro de digitação?). Mantida mesmo assim.");
                }
                perms.add(tirar ? "-" + no : no);
            }

            String noServidor = g.getString("grupo-no-servidor", id);
            grupos.add(new GrupoDef(id, nome, descricao, padrao, herda, perms, noServidor));
        }
        removerCiclos();
    }

    private PermissionDefault padrao(String id, String v) {
        return switch (v.toLowerCase(Locale.ROOT).trim()) {
            case "todos", "true", "sim" -> PermissionDefault.TRUE;
            case "op", "ops" -> PermissionDefault.OP;
            case "nao-op", "não-op" -> PermissionDefault.NOT_OP;
            case "ninguem", "ninguém", "false", "nao", "não" -> PermissionDefault.FALSE;
            default -> {
                avisos.add("pacote '" + id + "': padrao '" + v + "' inválido (use todos, op ou ninguem). Usando 'ninguem'.");
                yield PermissionDefault.FALSE;
            }
        };
    }

    /** Herança em círculo (a herda b, b herda a) travaria o servidor: corta a ligação que fecha o círculo. */
    private void removerCiclos() {
        Map<String, GrupoDef> porId = new HashMap<>();
        for (GrupoDef g : grupos) porId.put(g.id(), g);
        for (int i = 0; i < grupos.size(); i++) {
            GrupoDef g = grupos.get(i);
            List<String> herda = new ArrayList<>(g.herda());
            boolean mudou = false;
            for (String h : g.herda()) {
                if (alcanca(h, g.id(), porId, new HashSet<>())) {
                    herda.remove(h);
                    mudou = true;
                    avisos.add("herança em círculo entre '" + g.id() + "' e '" + h + "': '" + g.id() + "' deixou de herdar '" + h + "'.");
                }
            }
            if (mudou) {
                GrupoDef novo = new GrupoDef(g.id(), g.nome(), g.descricao(), g.padrao(), herda, g.permissoes(), g.noServidor());
                grupos.set(i, novo);
                porId.put(g.id(), novo);
            }
        }
    }

    private static boolean alcanca(String de, String alvo, Map<String, GrupoDef> porId, Set<String> vistos) {
        if (de.equals(alvo)) return true;
        if (!vistos.add(de)) return false;
        GrupoDef g = porId.get(de);
        if (g == null) return false;
        for (String h : g.herda()) if (alcanca(h, alvo, porId, vistos)) return true;
        return false;
    }

    // ------------------------------------------------------------------ registro

    private void registrar() {
        PluginManager pm = Bukkit.getPluginManager();
        Set<String> novos = new LinkedHashSet<>();
        for (GrupoDef g : grupos) {
            String nome = g.permissao();
            // remover e adicionar de novo (em vez de alterar) para o LuckPerms perceber a mudança
            if (pm.getPermission(nome) != null) pm.removePermission(nome);
            pm.addPermission(g.criarPermissao());
            novos.add(nome);
            // nome antigo (cpessencial.grupo.<id>) aponta para o novo
            String antigo = g.permissaoAntiga();
            if (pm.getPermission(antigo) != null) pm.removePermission(antigo);
            pm.addPermission(g.criarPermissaoAntiga());
            novos.add(antigo);
        }
        for (String antigo : registrados) {
            if (!novos.contains(antigo)) pm.removePermission(antigo); // pacote apagado do arquivo
        }
        registrados.clear();
        registrados.addAll(novos);
    }
}
