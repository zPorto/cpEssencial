package br.com.cpessencial.modulos.cadeia;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Locais;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import br.com.cpessencial.modulos.spawn.SpawnModulo;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cadeia: celas com nome, prisão com tempo (que pode contar só com o jogador online), motivo,
 * restrições configuráveis (comandos, blocos, dano, chat, itens, sair da cela), histórico,
 * /pena para o preso ver quanto falta e menus para a equipe (/presos e /celas).
 * Dados em dados/cadeia.yml.
 */
public final class CadeiaModulo extends Modulo {

    private ConfigArquivo dados;
    private final Map<UUID, Preso> presos = new ConcurrentHashMap<>();
    /** Jogadores sendo movidos pelo próprio módulo (o bloqueio de teleporte deixa passar). */
    private final Set<UUID> movendo = new HashSet<>();
    private br.com.cpessencial.core.Agenda.Tarefa tarefa;
    private int ticks;
    private boolean sujo;

    public CadeiaModulo(CpEssencial plugin) {
        super(plugin, "cadeia", "Cadeia");
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/cadeia.yml", false);
        carregarPresos();
        tarefa = br.com.cpessencial.core.Agenda.repetir(plugin, this::segundo, 20L, 20L);
        br.com.cpessencial.core.BloqueioChat.registrar(filtroChat, br.com.cpessencial.core.BloqueioChat.ORDEM_CADEIA);
    }

    @Override
    protected void aoDesativar() {
        br.com.cpessencial.core.BloqueioChat.remover(filtroChat);
        if (tarefa != null) tarefa.cancel();
        salvarPresos();
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // módulo desligado
        salvarPresos();
        dados.recarregar();
        carregarPresos();
    }

    private void carregarPresos() {
        presos.clear();
        ConfigurationSection s = dados.yaml().getConfigurationSection("presos");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                presos.put(id, Preso.ler(id, s.getConfigurationSection(k)));
            } catch (IllegalArgumentException ignorado) {
            }
        }
    }

    private void salvarPresos() {
        if (dados == null) return;
        dados.yaml().set("presos", null);
        ConfigurationSection s = dados.yaml().createSection("presos");
        for (Preso p : presos.values()) p.salvar(s.createSection(p.id.toString()));
        dados.salvar();
        sujo = false;
    }

    private boolean soOnline() {
        return conf().getString("contar-tempo", "online").equalsIgnoreCase("online");
    }

    // ------------------------------------------------------------------ comandos

    @Override
    protected void registrarComandos() {
        comando("prender", Permissoes.CADEIA_PRENDER, "<jogador> [cela] [tempo] [motivo] [-s]", this::prender, "prender", "jail")
                .descricao("Prende um jogador numa cela (com tempo e motivo opcionais)")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> c.jogadores();
                    case 1, 2 -> {
                        List<String> l = new ArrayList<>(celas());
                        l.addAll(List.of("10m", "30m", "1h", "1d"));
                        yield l;
                    }
                    default -> List.of("-s");
                });

        comando("soltar", Permissoes.CADEIA_SOLTAR, "<jogador>", c -> {
            Preso p = presoPorNome(c.argObrigatorio(0));
            soltar(p, autor(c), false);
            if (!recebeAnuncioSolto(c.sender)) c.msg("cadeia-soltou", "jogador", p.nome); // o anúncio já avisa quem soltou
        }, "soltar", "unjail")
                .descricao("Solta um jogador da cadeia")
                .sugestoes(c -> c.digitando() == 0 ? nomesPresos() : List.of());

        comando("presos", Permissoes.CADEIA_VER, "[jogador]", c -> {
            if (c.arg(0) != null) {
                info(c.sender, c.arg(0));
                return;
            }
            if (c.sender instanceof Player p) {
                menuPresos(p);
                return;
            }
            if (presos.isEmpty()) throw Falha.msg("cadeia-ninguem-preso");
            for (Preso p : presos.values()) {
                c.msg("cadeia-lista-linha", "jogador", p.nome, "cela", p.cela, "restante", restanteTexto(p), "motivo", p.motivo);
            }
        }, "presos", "jails")
                .descricao("Menu com os presos (ou detalhes e histórico de um jogador)")
                .sugestoes(c -> c.digitando() == 0 ? c.jogadores() : List.of());

        comando("celas", Permissoes.CADEIA_CELAS, "", c -> menuCelas(c.jogador(), null), "celas")
                .descricao("Menu com as celas: ir até elas, ver quem está preso ou apagar");

        comando("setcela", Permissoes.CADEIA_CELAS, "<nome>", c -> {
            Player p = c.jogador();
            String nome = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            if (!nome.matches("[a-z0-9_-]{1,24}")) throw Falha.msg("cadeia-nome-invalido", "nome", nome);
            boolean existia = dados.yaml().isConfigurationSection("celas." + nome);
            ConfigurationSection s = dados.yaml().createSection("celas." + nome);
            Locais.salvar(s, p.getLocation());
            s.set("criada-por", p.getName());
            dados.salvar();
            c.msg(existia ? "cadeia-cela-movida" : "cadeia-cela-criada", "cela", nome, "local", Locais.texto(p.getLocation()));
        }, "setcela", "setjail", "criarcela")
                .descricao("Cria uma cela (ou muda de lugar) onde você está")
                .sugestoes(c -> c.digitando() == 0 ? celas() : List.of());

        comando("delcela", Permissoes.CADEIA_CELAS, "<cela>", c -> {
            String nome = cela(c.argObrigatorio(0));
            apagarCela(nome);
            c.msg("cadeia-cela-apagada", "cela", nome);
        }, "delcela", "deljail")
                .descricao("Apaga uma cela (quem estava nela vai para outra)")
                .sugestoes(c -> c.digitando() == 0 ? celas() : List.of());

        comando("pena", Permissoes.CADEIA_PENA, "", c -> {
            Player eu = c.jogador();
            Preso p = presos.get(eu.getUniqueId());
            if (p == null) throw Falha.msg("cadeia-nao-esta-preso");
            c.msg("cadeia-pena", "cela", p.cela, "motivo", p.motivo, "autor", p.autor, "restante", restanteTexto(p),
                    "modo", Texto.fmt(bruto(soOnline() ? "cadeia-modo-online" : "cadeia-modo-sempre")));
        }, "pena", "tempopreso")
                .descricao("Mostra quanto tempo falta da sua pena na cadeia");
    }

    // ------------------------------------------------------------------ prender / soltar

    private void prender(Ctx c) {
        List<String> args = new ArrayList<>(List.of(c.args));
        boolean silencioso = args.removeIf(a -> a.equalsIgnoreCase("-s"));
        if (args.isEmpty()) throw Falha.uso();
        OfflinePlayer alvo = offline(args.removeFirst());
        String nome = alvo.getName() != null ? alvo.getName() : "?";
        if (alvo.getUniqueId().equals(c.sender instanceof Player eu ? eu.getUniqueId() : null)) throw Falha.msg("cadeia-voce-mesmo");
        Player online = alvo.getPlayer();
        if (online != null && c.ehJogador() && online.hasPermission(Permissoes.CADEIA_IMUNE)) {
            throw Falha.msg("cadeia-imune", "jogador", nome);
        }
        if (celas().isEmpty()) throw Falha.msg("cadeia-sem-celas");

        // cela, tempo e motivo em qualquer ordem: o que for nome de cela é a cela, o que for tempo é o tempo
        String cela = null;
        Duration duracao = null;
        while (!args.isEmpty()) {
            String a = args.getFirst();
            if (cela == null && celaOuNull(a) != null) {
                cela = celaOuNull(a);
            } else if (duracao == null && Tempo.ler(a) != null) {
                duracao = Tempo.ler(a);
            } else {
                break;
            }
            args.removeFirst();
        }
        if (cela == null) cela = celaPadrao();
        String motivo = args.isEmpty() ? conf().getString("motivo-padrao", "Sem motivo") : String.join(" ", args);
        long max = conf().getLong("tempo-maximo-segundos", 0);
        if (duracao == null) {
            long padrao = conf().getLong("tempo-padrao-segundos", 0);
            if (padrao > 0) duracao = Duration.ofSeconds(padrao);
        }
        if (duracao == null && !c.tem(Permissoes.CADEIA_SOLTAR) && max > 0) duracao = Duration.ofSeconds(max);
        if (duracao != null && max > 0 && duracao.toSeconds() > max && c.ehJogador()) {
            throw Falha.msg("cadeia-tempo-maximo", "maximo", Tempo.formatar(max));
        }

        Preso existente = presos.get(alvo.getUniqueId());
        Preso p = existente != null ? existente : new Preso(alvo.getUniqueId());
        p.nome = nome;
        p.cela = cela;
        p.motivo = motivo;
        p.autor = autor(c);
        p.desde = System.currentTimeMillis();
        p.duracao = duracao == null ? 0 : duracao.toSeconds();
        p.cumprido = 0;
        if (existente == null && online != null) p.anterior = online.getLocation().clone();
        presos.put(p.id, p);
        historico(p, "preso");
        salvarPresos();

        if (online != null) {
            levarParaCela(online, p);
            msg(online, "cadeia-voce-foi-preso", "cela", cela, "motivo", motivo, "autor", p.autor, "restante", restanteTexto(p));
        }
        anunciar(c, silencioso, "cadeia-anuncio-preso", "jogador", nome, "cela", cela, "motivo", motivo, "autor", p.autor,
                "duracao", p.duracao > 0 ? Tempo.formatar(p.duracao) : Texto.fmt(bruto("cadeia-sem-fim")));
        if (existente != null) c.msg("cadeia-pena-atualizada", "jogador", nome);
    }

    /** Solta o preso. automatico = a pena acabou sozinha. */
    private void soltar(Preso p, String quem, boolean automatico) {
        presos.remove(p.id);
        historico(p, automatico ? "cumpriu" : "solto:" + quem);
        salvarPresos();
        Player online = Bukkit.getPlayer(p.id);
        if (online != null) {
            Location destino = destinoAoSoltar(online, p);
            if (destino != null) mover(online, destino);
            msg(online, automatico ? "cadeia-pena-cumprida" : "cadeia-voce-foi-solto", "autor", quem);
        } else {
            // offline: tira da cela quando entrar de novo
            ConfigurationSection s = dados.yaml().createSection("liberados." + p.id);
            if (p.anterior != null && p.anterior.getWorld() != null) Locais.salvar(s.createSection("anterior"), p.anterior);
            s.set("automatico", automatico);
            s.set("autor", quem);
            dados.salvar();
        }
        String chave = automatico ? "cadeia-anuncio-cumpriu" : "cadeia-anuncio-solto";
        String tpl = bruto(chave);
        if (!tpl.isEmpty()) anunciarTexto(tpl, false, "jogador", p.nome, "autor", quem);
    }

    private Location destinoAoSoltar(Player p, Preso preso) {
        String modo = conf().getString("ao-soltar", "spawn").toLowerCase(Locale.ROOT);
        return switch (modo) {
            case "ficar" -> null;
            case "spawn" -> spawn(p);
            case "voltar" -> preso.anterior != null && preso.anterior.getWorld() != null ? preso.anterior : spawn(p);
            default -> spawn(p);
        };
    }

    private Location spawn(Player p) {
        for (Modulo m : plugin.modulos()) if (m instanceof SpawnModulo s && s.ativo()) return s.spawnDe(p);
        return Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    private void levarParaCela(Player online, Preso p) {
        Location l = localCela(p.cela);
        if (l == null) {
            p.cela = celaPadrao();
            l = localCela(p.cela);
        }
        if (l != null) mover(online, l);
    }

    private void mover(Player p, Location l) {
        movendo.add(p.getUniqueId());
        br.com.cpessencial.core.Agenda.teleportarAssincrono(plugin, p, l, PlayerTeleportEvent.TeleportCause.PLUGIN).whenComplete((ok, erro) -> movendo.remove(p.getUniqueId()));
    }

    // ------------------------------------------------------------------ relógio

    /** Roda a cada segundo: conta o tempo, solta quem cumpriu a pena e mostra o tempo na barra de ação. */
    private void segundo() {
        ticks++;
        if (presos.isEmpty()) {
            if (sujo && ticks % 30 == 0) salvarPresos();
            return; // quase sempre: ninguém preso
        }
        boolean soOnline = soOnline();
        boolean barra = conf().getBoolean("barra-de-acao", true);
        for (Preso p : new ArrayList<>(presos.values())) {
            Player online = Bukkit.getPlayer(p.id);
            if (online != null && soOnline) {
                p.cumprido++;
                sujo = true;
            }
            if (p.duracao > 0 && p.restante(soOnline) <= 0) {
                // na thread do jogador (no Folia, cada um pode estar numa região diferente)
                if (online != null) br.com.cpessencial.core.Agenda.noJogador(plugin, online, () -> soltar(p, "-", true));
                else if (!soOnline) soltar(p, "-", true);
                continue;
            }
            if (online != null && barra && ticks % 2 == 0) {
                online.sendActionBar(Texto.componente(bruto("cadeia-barra"), "restante", restanteTexto(p), "cela", p.cela));
            }
        }
        if (sujo && ticks % 30 == 0) salvarPresos();
    }

    private String restanteTexto(Preso p) {
        long r = p.restante(soOnline());
        return r == Long.MAX_VALUE ? Texto.limpo(bruto("cadeia-sem-fim")) : Tempo.formatar(r);
    }

    // ------------------------------------------------------------------ celas

    private List<String> celas() {
        ConfigurationSection s = dados == null ? null : dados.yaml().getConfigurationSection("celas");
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    private String celaOuNull(String nome) {
        for (String c : celas()) if (c.equalsIgnoreCase(nome)) return c;
        return null;
    }

    private String cela(String nome) {
        String c = celaOuNull(nome);
        if (c == null) throw Falha.msg("cadeia-cela-nao-existe", "cela", nome);
        return c;
    }

    private String celaPadrao() {
        String p = celaOuNull(conf().getString("cela-padrao", ""));
        if (p != null) return p;
        List<String> l = celas();
        if (l.isEmpty()) return "";
        if (conf().getBoolean("distribuir-entre-celas", true)) {
            // a cela com menos presos
            String melhor = l.getFirst();
            long menos = Long.MAX_VALUE;
            for (String c : l) {
                long n = presos.values().stream().filter(x -> x.cela.equals(c)).count();
                if (n < menos) {
                    menos = n;
                    melhor = c;
                }
            }
            return melhor;
        }
        return l.getFirst();
    }

    private Location localCela(String nome) {
        return nome == null || nome.isEmpty() ? null : Locais.ler(dados.yaml().getConfigurationSection("celas." + nome));
    }

    private void apagarCela(String nome) {
        dados.yaml().set("celas." + nome, null);
        dados.salvar();
        for (Preso p : presos.values()) {
            if (!p.cela.equals(nome)) continue;
            p.cela = celaPadrao();
            Player online = Bukkit.getPlayer(p.id);
            if (online != null) levarParaCela(online, p);
        }
        salvarPresos();
    }

    // ------------------------------------------------------------------ histórico e info

    private void historico(Preso p, String fim) {
        String caminho = "historico." + p.id;
        List<Map<?, ?>> l = new ArrayList<>(dados.yaml().getMapList(caminho));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("data", System.currentTimeMillis());
        r.put("evento", fim);
        r.put("motivo", p.motivo);
        r.put("autor", p.autor);
        r.put("duracao", p.duracao);
        r.put("cela", p.cela);
        l.add(r);
        int max = conf().getInt("historico-maximo", 20);
        while (max > 0 && l.size() > max) l.removeFirst();
        dados.yaml().set(caminho, l);
        dados.yaml().set("nomes." + p.id, p.nome);
    }

    private void info(org.bukkit.command.CommandSender s, String nome) {
        OfflinePlayer op = offline(nome);
        Preso p = presos.get(op.getUniqueId());
        String n = op.getName() != null ? op.getName() : nome;
        separador(s);
        if (p != null) {
            msg(s, "cadeia-info-preso", "jogador", n, "cela", p.cela, "motivo", p.motivo, "autor", p.autor,
                    "restante", restanteTexto(p), "desde", data(p.desde));
        } else {
            msg(s, "cadeia-info-livre", "jogador", n);
        }
        List<Map<?, ?>> h = dados.yaml().getMapList("historico." + op.getUniqueId());
        msg(s, "cadeia-historico-cabecalho", "jogador", n, "quantidade", h.stream().filter(x -> "preso".equals(x.get("evento"))).count());
        int inicio = Math.max(0, h.size() - 8);
        for (Map<?, ?> r : h.subList(inicio, h.size())) {
            long dur = r.get("duracao") instanceof Number num ? num.longValue() : 0;
            msg(s, "cadeia-historico-linha", "data", data(r.get("data") instanceof Number num ? num.longValue() : 0),
                    "evento", evento(String.valueOf(r.get("evento"))), "motivo", String.valueOf(r.get("motivo")),
                    "autor", String.valueOf(r.get("autor")), "duracao", dur > 0 ? Tempo.formatar(dur) : "∞");
        }
        separador(s);
    }

    /** Texto do evento do histórico no idioma (preso, cumpriu a pena, solto por alguém). */
    private String evento(String codigo) {
        String quem = codigo.startsWith("solto:") ? codigo.substring(6) : codigo.startsWith("solto por ") ? codigo.substring(10) : null;
        if (quem != null) return Texto.limpo(bruto("cadeia-evento-solto").replace("{autor}", quem));
        if (codigo.equals("preso") || codigo.equals("cumpriu")) return Texto.limpo(bruto("cadeia-evento-" + codigo));
        return codigo;
    }

    private String data(long ms) {
        return new SimpleDateFormat(conf().getString("formato-data", "dd/MM/yyyy HH:mm")).format(new Date(ms));
    }

    // ------------------------------------------------------------------ menus

    private void menuPresos(Player quem) {
        List<Preso> lista = new ArrayList<>(presos.values());
        int linhas = Menu.linhasPara(lista.size());
        Menu m = new Menu(linhas, bruto("menu-presos-titulo"), "n", lista.size());
        List<Integer> slots = Menu.posicoes(lista.size(), linhas);
        for (int i = 0; i < lista.size() && i < slots.size(); i++) {
            Preso p = lista.get(i);
            boolean online = Bukkit.getPlayer(p.id) != null;
            List<String> lore = new ArrayList<>();
            lore.add(bruto(online ? "menu-preso-online" : "menu-preso-offline"));
            lore.addAll(linhas("menu-preso-lore"));
            m.item(slots.get(i), Menu.cabeca(Bukkit.getOfflinePlayer(p.id), bruto("menu-preso-nome"), lore,
                    "jogador", p.nome, "cela", p.cela, "motivo", p.motivo, "autor", p.autor, "desde", data(p.desde),
                    "restante", restanteTexto(p)), e -> menuPreso(quem, p.id));
        }
        int base = (linhas - 1) * 9;
        if (lista.isEmpty()) {
            m.item(13, Menu.criar(Material.LIME_DYE, bruto("menu-presos-vazio")));
        }
        m.item(base + 4, Menu.criar(Material.IRON_BARS, bruto("menu-presos-ver-celas-nome"), linhas("menu-presos-ver-celas-lore")),
                e -> {
                    if (quem.hasPermission(Permissoes.CADEIA_CELAS)) menuCelas(quem, null);
                    else msg(quem, "sem-permissao");
                });
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        m.abrir(quem);
    }

    private void menuPreso(Player quem, UUID id) {
        Preso p = presos.get(id);
        if (p == null) {
            menuPresos(quem);
            return;
        }
        Menu m = new Menu(3, bruto("menu-preso-titulo"), "jogador", p.nome);
        m.item(4, Menu.cabeca(Bukkit.getOfflinePlayer(id), bruto("menu-preso-nome"), linhas("menu-preso-resumo"),
                "jogador", p.nome, "cela", p.cela, "motivo", p.motivo, "restante", restanteTexto(p)));
        m.item(10, Menu.criar(Material.LIME_DYE, bruto("menu-preso-soltar")), e -> {
            if (!quem.hasPermission(Permissoes.CADEIA_SOLTAR)) {
                msg(quem, "sem-permissao");
                return;
            }
            soltar(p, quem.getName(), false);
            if (!recebeAnuncioSolto(quem)) msg(quem, "cadeia-soltou", "jogador", p.nome);
            menuPresos(quem);
        });
        m.item(12, Menu.criar(Material.CLOCK, bruto("menu-preso-mais-10m"), linhas("menu-preso-aumenta")), e -> mudarTempo(quem, p, 600));
        m.item(13, Menu.criar(Material.CLOCK, bruto("menu-preso-mais-1h"), linhas("menu-preso-aumenta")), e -> mudarTempo(quem, p, 3600));
        m.item(14, Menu.criar(Material.COMPASS, bruto("menu-preso-menos-10m"), linhas("menu-preso-diminui")), e -> mudarTempo(quem, p, -600));
        m.item(16, Menu.criar(Material.ENDER_PEARL, bruto("menu-preso-ir-nome"), linhas("menu-preso-ir-lore")), e -> {
            quem.closeInventory();
            Location l = localCela(p.cela);
            if (l != null) plugin.teleporte().teleportar(quem, l, false, null);
        });
        m.item(22, Menu.criar(Material.ARROW, bruto("menu-voltar")), e -> menuPresos(quem));
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        m.abrir(quem);
    }

    private void mudarTempo(Player quem, Preso p, long segundos) {
        if (!quem.hasPermission(Permissoes.CADEIA_PRENDER)) {
            msg(quem, "sem-permissao");
            return;
        }
        if (p.duracao <= 0) {
            if (segundos < 0) return;
            // pena sem fim vira pena com tempo, contando a partir de agora
            p.duracao = segundos + (soOnline() ? p.cumprido : (System.currentTimeMillis() - p.desde) / 1000);
        } else {
            p.duracao = Math.max(1, p.duracao + segundos);
        }
        salvarPresos();
        msg(quem, "cadeia-tempo-mudou", "jogador", p.nome, "restante", restanteTexto(p));
        Player online = Bukkit.getPlayer(p.id);
        if (online != null) msg(online, "cadeia-seu-tempo-mudou", "restante", restanteTexto(p));
        menuPreso(quem, p.id);
    }

    private void menuCelas(Player quem, String confirmar) {
        List<String> lista = celas();
        int linhas = Menu.linhasPara(lista.size() + 1);
        Menu m = new Menu(linhas, bruto("menu-celas-titulo"), "n", lista.size());
        List<Integer> slots = Menu.posicoes(lista.size(), linhas);
        for (int i = 0; i < lista.size() && i < slots.size(); i++) {
            String c = lista.get(i);
            if (c.equals(confirmar)) {
                m.item(slots.get(i), Menu.criar(Material.BARRIER, bruto("menu-cela-apagar-nome"), linhas("menu-cela-apagar-lore"), "cela", c), e -> {
                    apagarCela(c);
                    msg(quem, "cadeia-cela-apagada", "cela", c);
                    menuCelas(quem, null);
                });
                continue;
            }
            List<String> nomes = presos.values().stream().filter(p -> p.cela.equals(c)).map(p -> p.nome).toList();
            String quem5 = nomes.isEmpty() ? "" : "(" + String.join(", ", nomes.subList(0, Math.min(5, nomes.size()))) + ")";
            m.item(slots.get(i), Menu.criar(nomes.isEmpty() ? Material.IRON_BARS : Material.IRON_DOOR, bruto("menu-cela-nome"), linhas("menu-cela-lore"),
                    "cela", c, "local", Locais.texto(dados.yaml().getConfigurationSection("celas." + c)), "n", nomes.size(), "nomes", quem5), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    menuCelas(quem, c);
                } else if (e.isRightClick()) {
                    Locais.salvar(dados.yaml().createSection("celas." + c), quem.getLocation());
                    dados.salvar();
                    msg(quem, "cadeia-cela-movida", "cela", c, "local", Locais.texto(quem.getLocation()));
                    menuCelas(quem, null);
                } else {
                    quem.closeInventory();
                    Location l = localCela(c);
                    if (l != null) plugin.teleporte().teleportar(quem, l, false, null);
                }
            });
        }
        int base = (linhas - 1) * 9;
        m.item(base + 4, Menu.criar(Material.KNOWLEDGE_BOOK, bruto("menu-celas-ajuda-nome"), linhas("menu-celas-ajuda-lore")));
        m.item(base + 6, Menu.criar(Material.PLAYER_HEAD, bruto("menu-celas-ver-presos")), e -> menuPresos(quem));
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        m.abrir(quem);
    }

    // ------------------------------------------------------------------ utilitários

    private Preso presoPorNome(String nome) {
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null && presos.containsKey(online.getUniqueId())) return presos.get(online.getUniqueId());
        for (Preso p : presos.values()) if (p.nome.equalsIgnoreCase(nome)) return p;
        throw Falha.msg("cadeia-nao-preso", "jogador", nome);
    }

    private List<String> nomesPresos() {
        return presos.values().stream().map(p -> p.nome).toList();
    }

    private OfflinePlayer offline(String nome) {
        Player online = Bukkit.getPlayerExact(nome);
        if (online != null) return online;
        for (Preso p : presos.values()) if (p.nome.equalsIgnoreCase(nome)) return Bukkit.getOfflinePlayer(p.id);
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(nome);
        if (op == null) throw Falha.msg("jogador-nunca-entrou", "jogador", nome);
        return op;
    }

    private String autor(Ctx c) {
        return c.ehJogador() ? c.sender.getName() : conf().getString("nome-do-console", "Console");
    }

    /** Anuncia conforme configuracoes.anunciar (todos | staff | ninguem); -s = só a equipe. */
    private void anunciar(Ctx c, boolean silencioso, String chave, Object... kv) {
        String tpl = bruto(chave);
        if (tpl.isEmpty()) return;
        boolean recebeu = anunciarTexto(tpl, silencioso, kv);
        if (!recebeu && !(c.sender instanceof org.bukkit.command.ConsoleCommandSender)) {
            c.sender.sendMessage(Texto.componente(tpl, kv));
        }
    }

    /** O anúncio "X foi solto por Y" chega a quem soltou? (aí a confirmação "X foi solto" seria repetida) */
    private boolean recebeAnuncioSolto(org.bukkit.command.CommandSender s) {
        if (bruto("cadeia-anuncio-solto").isEmpty()) return false;
        if (!(s instanceof Player)) return true; // o console sempre recebe o anúncio
        String modo = conf().getString("anunciar", "todos").toLowerCase(Locale.ROOT);
        return modo.equals("todos") || !modo.equals("ninguem") && s.hasPermission(Permissoes.CADEIA_NOTIFICAR);
    }

    private boolean anunciarTexto(String tpl, boolean silencioso, Object... kv) {
        if (silencioso) tpl = conf().getString("prefixo-silencioso", "<gray>[Silencioso]</gray> ") + tpl;
        Component comp = Texto.componente(tpl, kv);
        String modo = silencioso ? "staff" : conf().getString("anunciar", "todos").toLowerCase(Locale.ROOT);
        boolean algum = false;
        if (!modo.equals("ninguem")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (modo.equals("todos") || p.hasPermission(Permissoes.CADEIA_NOTIFICAR)) {
                    p.sendMessage(comp);
                    algum = true;
                }
            }
        }
        Bukkit.getConsoleSender().sendMessage(comp);
        return algum;
    }

    private boolean preso(Player p) {
        return presos.containsKey(p.getUniqueId());
    }

    private boolean bloqueia(String opcao) {
        return !conf().getBoolean("restricoes." + opcao, false);
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler(priority = EventPriority.HIGHEST)
    public void aoEntrar(PlayerJoinEvent e) {
        Player pl = e.getPlayer();
        ConfigurationSection lib = dados.yaml().getConfigurationSection("liberados." + pl.getUniqueId());
        if (lib != null) {
            Preso solto = new Preso(pl.getUniqueId());
            solto.anterior = Locais.ler(lib.getConfigurationSection("anterior"));
            boolean auto = lib.getBoolean("automatico");
            String autor = lib.getString("autor", "-");
            dados.yaml().set("liberados." + pl.getUniqueId(), null);
            dados.salvar();
            br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, pl, () -> {
                if (!pl.isOnline()) return;
                Location d = destinoAoSoltar(pl, solto);
                if (d != null) mover(pl, d);
                msg(pl, auto ? "cadeia-pena-cumprida" : "cadeia-voce-foi-solto", "autor", autor);
            }, 2L);
        }
        Preso p = presos.get(e.getPlayer().getUniqueId());
        if (p == null) return;
        p.nome = pl.getName();
        // um tick depois, para vencer o spawn e outros plugins que movem o jogador ao entrar
        br.com.cpessencial.core.Agenda.noJogadorDepois(plugin, pl, () -> {
            if (!pl.isOnline() || !presos.containsKey(pl.getUniqueId())) return;
            if (p.anterior == null) p.anterior = pl.getLocation().clone();
            levarParaCela(pl, p);
            msg(pl, "cadeia-ainda-preso", "restante", restanteTexto(p), "motivo", p.motivo);
        }, 2L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void aoRenascer(PlayerRespawnEvent e) {
        Preso p = presos.get(e.getPlayer().getUniqueId());
        if (p == null) return;
        Location l = localCela(p.cela);
        if (l != null) e.setRespawnLocation(l);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void aoTeleportar(PlayerTeleportEvent e) {
        Player pl = e.getPlayer();
        if (!preso(pl) || movendo.contains(pl.getUniqueId())) return;
        Location cela = localCela(presos.get(pl.getUniqueId()).cela);
        if (cela == null || dentro(e.getTo(), cela)) return;
        // em vez de só cancelar, manda para a cela (assim nada deixa o preso parado no ar, como o resgate do void)
        e.setTo(cela);
        msg(pl, "cadeia-bloqueado-teleporte");
    }

    @EventHandler(ignoreCancelled = true)
    public void aoMover(PlayerMoveEvent e) {
        if (presos.isEmpty() || !e.hasChangedBlock() || !preso(e.getPlayer())) return; // quase sempre: ninguém preso
        Location cela = localCela(presos.get(e.getPlayer().getUniqueId()).cela);
        if (cela == null || dentro(e.getTo(), cela)) return;
        e.setTo(cela);
        msg(e.getPlayer(), "cadeia-bloqueado-sair");
    }

    private boolean dentro(Location l, Location cela) {
        double raio = conf().getDouble("raio", 8);
        if (raio <= 0) return true;
        return l.getWorld() == cela.getWorld() && l.distanceSquared(cela) <= raio * raio;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
    public void aoUsarComando(PlayerCommandPreprocessEvent e) {
        if (!preso(e.getPlayer())) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (cmd.contains(":")) cmd = cmd.substring(cmd.indexOf(':') + 1);
        for (String permitido : conf().getStringList("comandos-permitidos")) {
            if (permitido.replaceFirst("^/", "").equalsIgnoreCase(cmd)) return;
        }
        // o /pena (com qualquer nome que ele tenha) sempre é permitido
        for (var c : comandos()) if (c.id().equals("pena") && apelidos(c).contains(cmd)) return;
        e.setCancelled(true);
        msg(e.getPlayer(), "cadeia-bloqueado-comando");
    }

    @EventHandler(ignoreCancelled = true)
    public void aoQuebrar(BlockBreakEvent e) {
        if (preso(e.getPlayer()) && bloqueia("quebrar-e-colocar-blocos")) {
            e.setCancelled(true);
            msg(e.getPlayer(), "cadeia-bloqueado-blocos");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoColocar(BlockPlaceEvent e) {
        if (preso(e.getPlayer()) && bloqueia("quebrar-e-colocar-blocos")) {
            e.setCancelled(true);
            msg(e.getPlayer(), "cadeia-bloqueado-blocos");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoInteragir(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null || !preso(e.getPlayer()) || !bloqueia("usar-blocos")) return;
        if (e.getClickedBlock().getType().isInteractable()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoDano(EntityDamageByEntityEvent e) {
        Player atacante = e.getDamager() instanceof Player p ? p
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
        if (atacante != null && preso(atacante) && bloqueia("causar-dano")) {
            e.setCancelled(true);
            return;
        }
        if (e.getEntity() instanceof Player vitima && preso(vitima) && atacante != null && bloqueia("receber-dano-de-jogadores")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void aoPegarItem(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && preso(p) && bloqueia("pegar-itens")) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void aoSoltarItem(PlayerDropItemEvent e) {
        if (preso(e.getPlayer()) && bloqueia("soltar-itens")) e.setCancelled(true);
    }

    /** chat: bloqueado = presos não falam no chat nem nos comandos de canal (vale com qualquer plugin de chat). */
    private final br.com.cpessencial.core.BloqueioChat.Filtro filtroChat = (p, mensagem, comando) -> {
        if (presos.isEmpty() || !presos.containsKey(p.getUniqueId())) return false;
        if (comando != null && !br.com.cpessencial.core.BloqueioChat.canal(comando)) return false;
        if (!conf().getString("chat", "normal").equalsIgnoreCase("bloqueado")) return false;
        msg(p, "cadeia-bloqueado-chat");
        return true;
    };

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void aoFalar(AsyncChatEvent e) {
        if (presos.isEmpty()) return;
        String modo = conf().getString("chat", "normal").toLowerCase(Locale.ROOT);
        boolean falaPreso = presos.containsKey(e.getPlayer().getUniqueId());
        if (modo.equals("so-presos")) {
            // presos só falam entre si (e com a equipe); quem está livre não vê o chat dos presos
            e.viewers().removeIf(a -> a instanceof Player v && presos.containsKey(v.getUniqueId()) != falaPreso
                    && !v.hasPermission(Permissoes.CADEIA_NOTIFICAR));
        }
    }
}
