package br.com.cpessencial.modulos.teleporte;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Locais;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Casas (homes) do módulo de teleporte: /casa, /casas (menu), /sethome e /delhome.
 * Dados em dados/casas.yml: &lt;uuid&gt;.nome e &lt;uuid&gt;.casas.&lt;nome&gt;.{local, icone, criada}.
 * Limite por permissão (configuracoes.casas.limites) e "cama" para ir à cama/âncora.
 */
final class Casas {

    private static final String NOME_VALIDO = "[A-Za-z0-9_-]{1,16}";

    private final TeleporteModulo mod;
    private final CpEssencial plugin;
    private ConfigArquivo dados;

    Casas(TeleporteModulo mod, CpEssencial plugin) {
        this.mod = mod;
        this.plugin = plugin;
    }

    void carregar() {
        dados = new ConfigArquivo(plugin, "dados/casas.yml", false);
    }

    void recarregar() {
        if (dados != null) dados.recarregar();
    }

    private ConfigurationSection cfg() {
        ConfigurationSection s = mod.conf().getConfigurationSection("casas");
        return s != null ? s : mod.conf().createSection("casas");
    }

    // ------------------------------------------------------------------ dados

    private ConfigurationSection casasDe(UUID id, boolean criar) {
        ConfigurationSection s = dados.yaml().getConfigurationSection(id + ".casas");
        if (s == null && criar) s = dados.yaml().createSection(id + ".casas");
        return s;
    }

    List<String> nomes(UUID id) {
        ConfigurationSection s = casasDe(id, false);
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    private String achar(UUID id, String nome) {
        for (String n : nomes(id)) if (n.equalsIgnoreCase(nome)) return n;
        return null;
    }

    /** Limite de casas do jogador: o maior entre o padrão e os limites das permissões que ele tem. */
    int limite(Player p) {
        if (p.hasPermission(Permissoes.CASAS_ILIMITADO)) return Integer.MAX_VALUE;
        int max = cfg().getInt("limite-padrao", 1);
        ConfigurationSection l = cfg().getConfigurationSection("limites");
        if (l != null) {
            for (String k : l.getKeys(false)) {
                if (p.hasPermission(Permissoes.CASAS_LIMITE + k)) max = Math.max(max, l.getInt(k));
            }
        }
        return max;
    }

    private static String textoLimite(int n) {
        return n == Integer.MAX_VALUE ? "∞" : String.valueOf(n);
    }

    // ------------------------------------------------------------------ comandos

    /** /sethome [nome] */
    void definir(Ctx c) {
        Player p = c.jogador();
        String nome = c.arg(0) == null ? cfg().getString("nome-padrao", "casa") : c.arg(0);
        if (!nome.matches(NOME_VALIDO) || nome.equalsIgnoreCase("cama")) throw Falha.msg("casa-nome-invalido", "nome", nome);
        criar(p, nome, c);
    }

    private void criar(Player p, String nome, Ctx c) {
        if (cfg().getStringList("mundos-bloqueados").stream().anyMatch(m -> m.equalsIgnoreCase(p.getWorld().getName()))
                && !p.hasPermission(Permissoes.TP)) {
            throw Falha.msg("casa-mundo-bloqueado", "mundo", p.getWorld().getName());
        }
        String existente = achar(p.getUniqueId(), nome);
        int total = nomes(p.getUniqueId()).size();
        int lim = limite(p);
        if (existente == null && total >= lim) throw Falha.msg("casa-limite", "limite", textoLimite(lim));
        String chave = existente != null ? existente : nome;
        ConfigurationSection todas = casasDe(p.getUniqueId(), true);
        // ao redefinir, mantém o ícone escolhido
        String icone = existente != null ? todas.getString(chave + ".icone") : null;
        ConfigurationSection s = todas.createSection(chave);
        Locais.salvar(s, p.getLocation());
        s.set("icone", icone != null ? icone : cfg().getString("icone-padrao", "RED_BED"));
        s.set("criada", System.currentTimeMillis());
        dados.yaml().set(p.getUniqueId() + ".nome", p.getName());
        dados.salvar();
        mod.msg(p, existente != null ? "casa-atualizada" : "casa-definida", "nome", chave,
                "quantidade", nomes(p.getUniqueId()).size(), "limite", textoLimite(lim));
    }

    /** /delhome &lt;nome|jogador:nome&gt; */
    void apagar(Ctx c) {
        Alvo a = alvo(c, c.argObrigatorio(0));
        String n = achar(a.id(), a.casa());
        if (n == null) throw Falha.msg("casa-nao-existe", "nome", a.casa());
        apagar(a.id(), n);
        boolean minha = c.ehJogador() && a.id().equals(c.jogador().getUniqueId());
        c.msg(minha ? "casa-apagada-sua" : "casa-apagada", "nome", n, "jogador", a.nome());
    }

    private void apagar(UUID id, String nome) {
        ConfigurationSection s = casasDe(id, false);
        if (s == null) return;
        s.set(nome, null);
        dados.salvar();
    }

    /** /casa [nome|jogador:nome|cama] */
    void ir(Ctx c) {
        Player p = c.jogador();
        String pedido = c.arg(0);
        if (pedido == null) {
            List<String> nomes = nomes(p.getUniqueId());
            if (nomes.isEmpty()) throw Falha.msg("casa-nenhuma");
            if (nomes.size() == 1) {
                teleportar(c, p, p.getUniqueId(), nomes.getFirst(), p.getName());
                return;
            }
            String padrao = achar(p.getUniqueId(), cfg().getString("nome-padrao", "casa"));
            if (cfg().getBoolean("abrir-menu-sem-nome", true) || padrao == null) {
                menu(p, p.getUniqueId(), p.getName(), null);
            } else {
                teleportar(c, p, p.getUniqueId(), padrao, p.getName());
            }
            return;
        }
        if (pedido.equalsIgnoreCase("cama") && cfg().getBoolean("usar-cama", true) && achar(p.getUniqueId(), "cama") == null) {
            Location cama = p.getRespawnLocation();
            if (cama == null) throw Falha.msg("casa-sem-cama");
            c.cooldown("casa");
            c.marcarCooldown("casa");
            plugin.teleporte().teleportar(p, cama, cfg().getBoolean("usar-espera", true), () -> mod.msg(p, "casa-cama"));
            return;
        }
        Alvo a = alvo(c, pedido);
        String n = achar(a.id(), a.casa());
        if (n == null) throw Falha.msg("casa-nao-existe", "nome", a.casa());
        teleportar(c, p, a.id(), n, a.nome());
    }

    private void teleportar(Ctx c, Player p, UUID dono, String nome, String nomeDono) {
        Location l = Locais.ler(casasDe(dono, false).getConfigurationSection(nome));
        if (l == null) throw Falha.msg("casa-mundo-sumiu", "nome", nome);
        if (c != null) {
            c.cooldown("casa");
            c.marcarCooldown("casa");
        }
        boolean minha = dono.equals(p.getUniqueId());
        plugin.teleporte().teleportar(p, l, cfg().getBoolean("usar-espera", true) && minha,
                () -> mod.msg(p, minha ? "casa-teleportado" : "casa-teleportado-outro", "nome", nome, "jogador", nomeDono));
    }

    /** /casas [jogador] */
    void listar(Ctx c) {
        UUID id;
        String nome;
        if (c.arg(0) != null) {
            c.permissao(Permissoes.CASA_OUTROS);
            OfflinePlayer op = offline(c.arg(0));
            id = op.getUniqueId();
            nome = op.getName() != null ? op.getName() : c.arg(0);
        } else {
            Player p = c.jogador();
            id = p.getUniqueId();
            nome = p.getName();
        }
        if (c.sender instanceof Player p) {
            menu(p, id, nome, null);
            return;
        }
        List<String> nomes = nomes(id);
        c.msg("casas-chat", "jogador", nome, "quantidade", nomes.size(), "casas", nomes.isEmpty() ? "-" : String.join(", ", nomes));
    }

    // ------------------------------------------------------------------ menu

    /** Menu de casas. confirmar = casa esperando o segundo clique para ser apagada. */
    void menu(Player quem, UUID dono, String nomeDono, String confirmar) {
        boolean minhas = quem.getUniqueId().equals(dono);
        List<String> nomes = nomes(dono);
        int lim = minhas ? limite(quem) : Integer.MAX_VALUE;
        int linhas = Menu.linhasPara(nomes.size());
        Menu m = new Menu(linhas, mod.bruto(minhas ? "menu-casas-titulo" : "menu-casas-titulo-outro"),
                "n", nomes.size(), "lim", textoLimite(lim), "dono", nomeDono);
        List<Integer> slots = Menu.posicoes(nomes.size(), linhas);
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy");
        ConfigurationSection todas = casasDe(dono, false);
        for (int i = 0; i < nomes.size() && i < slots.size(); i++) {
            String n = nomes.get(i);
            ConfigurationSection s = todas.getConfigurationSection(n);
            ItemStack it;
            if (n.equals(confirmar)) {
                it = Menu.criar(Material.BARRIER, mod.bruto("menu-casa-apagar-nome"), mod.linhas("menu-casa-apagar-lore"), "nome", n);
                m.item(slots.get(i), it, e -> {
                    apagar(dono, n);
                    mod.msg(quem, quem.getUniqueId().equals(dono) ? "casa-apagada-sua" : "casa-apagada", "nome", n, "jogador", nomeDono);
                    menu(quem, dono, nomeDono, null);
                });
                continue;
            }
            List<String> lore = new ArrayList<>(mod.linhas("menu-casa-lore"));
            if (minhas) {
                lore.addAll(mod.linhas("menu-casa-lore-sua"));
            } else if (quem.hasPermission(Permissoes.CASA_OUTROS)) {
                lore.addAll(mod.linhas("menu-casa-lore-outro"));
            }
            it = Menu.criar(Menu.material(s.getString("icone"), Material.RED_BED), mod.bruto("menu-casa-nome"), lore,
                    "nome", n, "local", Locais.texto(s), "data", fmt.format(new Date(s.getLong("criada", System.currentTimeMillis()))));
            m.item(slots.get(i), it, e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    menu(quem, dono, nomeDono, n);
                } else if (e.isRightClick() && minhas) {
                    ItemStack mao = quem.getInventory().getItemInMainHand();
                    if (mao.getType().isAir()) {
                        mod.msg(quem, "casa-icone-mao-vazia");
                        return;
                    }
                    s.set("icone", mao.getType().name());
                    dados.salvar();
                    mod.msg(quem, "casa-icone-trocado", "nome", n);
                    menu(quem, dono, nomeDono, null);
                } else if (!e.isRightClick()) {
                    quem.closeInventory();
                    try {
                        teleportar(null, quem, dono, n, nomeDono);
                    } catch (Falha f) {
                        mod.msg(quem, f.chave(), f.kv());
                    }
                }
            });
        }
        int base = (linhas - 1) * 9;
        if (minhas && nomes.size() < lim) {
            m.item(base + 4, Menu.criar(Material.EMERALD, mod.bruto("menu-casa-nova-nome"), mod.linhas("menu-casa-nova-lore")), e -> {
                String nova = proximoNome(dono);
                try {
                    criar(quem, nova, null);
                } catch (Falha f) {
                    mod.msg(quem, f.chave(), f.kv());
                }
                menu(quem, dono, nomeDono, null);
            });
        }
        if (minhas && cfg().getBoolean("usar-cama", true) && quem.getRespawnLocation() != null) {
            m.item(base + 6, Menu.criar(Material.WHITE_BED, mod.bruto("menu-casa-cama-nome"), mod.linhas("menu-casa-cama-lore")), e -> {
                quem.closeInventory();
                Location cama = quem.getRespawnLocation();
                if (cama != null) plugin.teleporte().teleportar(quem, cama, cfg().getBoolean("usar-espera", true), () -> mod.msg(quem, "casa-cama"));
            });
        }
        m.item(base + 2, Menu.criar(Material.KNOWLEDGE_BOOK, mod.bruto("menu-casas-ajuda-nome"), mod.linhas("menu-casas-ajuda-lore"),
                "limite", textoLimite(lim)));
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        m.abrir(quem);
    }

    private String proximoNome(UUID dono) {
        String base = cfg().getString("nome-padrao", "casa");
        if (achar(dono, base) == null) return base;
        for (int i = 2; ; i++) if (achar(dono, base + i) == null) return base + i;
    }

    // ------------------------------------------------------------------ utilitários

    private record Alvo(UUID id, String nome, String casa) {}

    /** "nome" (minha casa) ou "jogador:nome" (casa de outro, exige permissão). */
    private Alvo alvo(Ctx c, String texto) {
        int i = texto.indexOf(':');
        if (i <= 0) {
            Player p = c.jogador();
            return new Alvo(p.getUniqueId(), p.getName(), texto);
        }
        c.permissao(Permissoes.CASA_OUTROS);
        OfflinePlayer op = offline(texto.substring(0, i));
        String casa = texto.substring(i + 1);
        if (casa.isEmpty()) casa = cfg().getString("nome-padrao", "casa");
        return new Alvo(op.getUniqueId(), op.getName() != null ? op.getName() : texto.substring(0, i), casa);
    }

    private OfflinePlayer offline(String nome) {
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null) return online;
        // procura pelo nome salvo nos dados (funciona mesmo sem cache do servidor)
        for (String k : dados.yaml().getKeys(false)) {
            if (nome.equalsIgnoreCase(dados.yaml().getString(k + ".nome", ""))) {
                try {
                    return Bukkit.getOfflinePlayer(UUID.fromString(k));
                } catch (IllegalArgumentException ignorado) {
                }
            }
        }
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(nome);
        if (op == null) throw Falha.msg("jogador-nunca-entrou", "jogador", nome);
        return op;
    }

    /** Sugestões para /casa e /delhome: minhas casas, "cama" e, com permissão, "jogador:". */
    List<String> sugerir(Ctx c, boolean incluirCama) {
        if (!(c.sender instanceof Player p) || c.digitando() != 0) return List.of();
        String digitado = c.arg(0).toLowerCase(Locale.ROOT);
        List<String> l = new ArrayList<>(nomes(p.getUniqueId()));
        if (incluirCama && cfg().getBoolean("usar-cama", true)) l.add("cama");
        if (c.tem(Permissoes.CASA_OUTROS)) {
            int i = digitado.indexOf(':');
            if (i > 0) {
                Player outro = Bukkit.getPlayerExact(digitado.substring(0, i));
                if (outro != null) for (String n : nomes(outro.getUniqueId())) l.add(outro.getName() + ":" + n);
            } else {
                for (String j : c.jogadores()) l.add(j + ":");
            }
        }
        return l;
    }
}
