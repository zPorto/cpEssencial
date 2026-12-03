package br.com.cpessencial.modulos.vitrine;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Compat;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.LuckPermsPonte;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import br.com.cpessencial.core.Texto;
import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.util.CachedServerIcon;

import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Vitrine: como o servidor aparece na lista de servidores do Minecraft, antes de entrar: MOTD, ícone, contagem de
 * jogadores e o popup que aparece ao passar o mouse na contagem ({@link Popup}), mais o modo manutenção.
 * <p>
 * Os textos ficam no próprio vitrine.yml (pedido do dono do servidor: um arquivo só para eles). A prévia 1:1
 * da lista de servidores existe só no configurador (CONFIGURADOR.html).
 */
public final class VitrineModulo extends Modulo {

    private static final LegacyComponentSerializer LEGADO = LegacyComponentSerializer.legacySection();

    private ConfigArquivo dados;
    /** Hash do IP -> último nome que entrou por ele (para o {jogador} do MOTD). O IP em si não é guardado. */
    private final Map<String, String> nomesPorIp = new ConcurrentHashMap<>();
    private final Map<String, CachedServerIcon> icones = new ConcurrentHashMap<>();
    private final AtomicInteger emOrdem = new AtomicInteger();
    private final Popup popup = new Popup();
    /** Lê quem está online para o popup, a cada 2 segundos (o ping pode chegar fora do tick do servidor). */
    private br.com.cpessencial.core.Agenda.Tarefa tarefaFoto;
    /** Grava os IPs novos de vez em quando (e não a cada entrada: o arquivo pode ter milhares de linhas). */
    private br.com.cpessencial.core.Agenda.Tarefa tarefaSalvar;
    private boolean ipsMudaram;

    public VitrineModulo(CpEssencial plugin) {
        super(plugin, "vitrine", "Vitrine");
    }

    @Override
    protected void registrarComandos() {
        comando("vitrine", Permissoes.VITRINE_GERENCIAR, "", this::previa, "vitrine", "motd")
                .descricao("Abre um menu com a prévia dos MOTDs, do popup da contagem, da contagem de jogadores e da manutenção");
        comando("manutencao", Permissoes.VITRINE_MANUTENCAO, "[ligar|desligar]", this::manutencao, "manutencao", "maintenance")
                .descricao("Liga ou desliga o modo manutenção (só a equipe entra; MOTD de manutenção)")
                .sugestoes(c -> c.digitando() == 0 ? List.of("ligar", "desligar") : List.of());
    }

    @Override
    protected void aoAtivar() {
        dados = new ConfigArquivo(plugin, "dados/vitrine.yml", false);
        nomesPorIp.clear();
        ConfigurationSection ips = dados.yaml().getConfigurationSection("ips");
        if (ips != null) for (String k : ips.getKeys(false)) nomesPorIp.put(k, ips.getString(k, ""));
        new File(plugin.getDataFolder(), "icones").mkdirs();
        carregarIcones();
        if (tarefaFoto != null) tarefaFoto.cancel();
        tarefaFoto = br.com.cpessencial.core.Agenda.repetir(plugin, () -> popup.atualizarFoto(conf()), 1L, 40L);
        if (tarefaSalvar != null) tarefaSalvar.cancel();
        tarefaSalvar = br.com.cpessencial.core.Agenda.repetir(plugin, this::salvarIps, 6000L, 6000L); // a cada 5 minutos
    }

    private void salvarIps() {
        if (!ipsMudaram || dados == null) return;
        ipsMudaram = false;
        dados.salvar();
    }

    @Override
    protected void aoDesativar() {
        if (tarefaFoto != null) tarefaFoto.cancel();
        tarefaFoto = null;
        if (tarefaSalvar != null) tarefaSalvar.cancel();
        tarefaSalvar = null;
        salvarIps();
    }

    @Override
    protected void aoRecarregar() {
        if (dados == null) return; // desligado
        carregarIcones();
        popup.atualizarFoto(conf());
    }

    // ------------------------------------------------------------------ variáveis

    /** Variáveis do MOTD e do popup. */
    private List<Object> variaveisGerais() {
        Date agora = new Date();
        List<Object> kv = new ArrayList<>(List.of(
                "versao", Compat.versao(),
                "data", new SimpleDateFormat("dd/MM/yyyy").format(agora),
                "hora", new SimpleDateFormat("HH:mm").format(agora),
                "contagem-regressiva", Texto.fmt(contagemRegressiva())));
        return kv;
    }

    /** Tempo até a data de contagem-regressiva.data (ex.: "3d 4h 12min"), ou o texto de quando-acabar. */
    private String contagemRegressiva() {
        String data = conf().getString("contagem-regressiva.data", "").trim();
        if (data.isEmpty()) return "";
        try {
            long alvo = new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(data).getTime();
            long falta = (alvo - System.currentTimeMillis()) / 1000;
            if (falta <= 0) return conf().getString("contagem-regressiva.quando-acabar", "");
            return Tempo.formatar(falta);
        } catch (java.text.ParseException e) {
            return data;
        }
    }

    // ------------------------------------------------------------------ lista de servidores (MOTD)

    @EventHandler(priority = EventPriority.HIGH)
    public void aoListar(PaperServerListPingEvent e) {
        boolean manut = manutencao();
        InetSocketAddress end = e.getClient().getAddress();
        String conhecido = end == null || end.getAddress() == null ? null : nomesPorIp.get(hash(end.getAddress().getHostAddress()));
        int online = e.getNumPlayers();
        int max = e.getMaxPlayers();
        String maximo = conf().getString("contagem-de-jogadores.maximo", "").trim();
        if (maximo.equals("+1")) max = online + 1;
        else if (maximo.matches("\\d{1,9}")) max = Integer.parseInt(maximo);
        e.setMaxPlayers(max);

        List<Object> kv = variaveisGerais();
        kv.addAll(List.of("online", online, "max", max, "equipe", popup.equipe(),
                "jogador", conhecido != null ? conhecido : conf().getString("motd.visitante", "visitante")));
        Object[] kva = kv.toArray();

        // MOTD e ícone
        ConfigurationSection entrada = manut ? conf().getConfigurationSection("manutencao")
                : conf().getBoolean("motd.ativado", true) ? escolherMotd(conhecido != null) : null;
        if (entrada != null) {
            e.motd(motd(entrada.getString("linha-1", ""), entrada.getString("linha-2", ""), kva));
            String icone = entrada.getString("icone", "");
            if (icone.isBlank()) icone = conf().getString("motd.icone", "");
            CachedServerIcon ic = icones.get(icone.trim().toLowerCase(Locale.ROOT));
            if (ic != null) e.setServerIcon(ic);
        }

        // contagem de jogadores
        if (conf().getBoolean("contagem-de-jogadores.esconder", false)) e.setHidePlayers(true);
        String texto = manut ? conf().getString("manutencao.texto-da-contagem", "") : conf().getString("contagem-de-jogadores.texto", "");
        if (!texto.isBlank()) {
            // a versão "errada" faz o Minecraft mostrar este texto no lugar da contagem
            e.setVersion(LEGADO.serialize(Texto.componente(texto, kva)));
            e.setProtocolVersion(-1);
        }
        // popup ao passar o mouse na contagem (a manutenção e cada MOTD podem ter o seu)
        if (!e.shouldHidePlayers() && (manut || conf().getBoolean("popup.ativado", true))) {
            List<String> proprias = manut ? conf().getStringList("manutencao.popup") : entrada != null ? entrada.getStringList("popup") : null;
            List<String> linhas = popup.montar(conf(), proprias, kva);
            if (!linhas.isEmpty()) {
                var lista = e.getListedPlayers();
                lista.clear();
                for (int i = 0; i < linhas.size(); i++) lista.add(new PaperServerListPingEvent.ListedPlayerInfo(linhas.get(i), new UUID(0, i)));
            }
        }
    }

    /** As duas linhas, cada uma centralizada se motd.centralizar estiver ligado. */
    Component motd(String l1, String l2, Object... kv) {
        Component c1 = Texto.componente(l1, kv);
        Component c2 = Texto.componente(l2, kv);
        if (conf().getBoolean("motd.centralizar", true)) {
            c1 = Largura.centralizar(c1, Largura.LINHA_DO_MOTD);
            c2 = Largura.centralizar(c2, Largura.LINHA_DO_MOTD);
        }
        return Component.text().append(c1).append(Component.newline()).append(c2).build();
    }

    /** Um MOTD da lista (aleatório ou em ordem), só entre os que valem para quem está olhando. */
    private ConfigurationSection escolherMotd(boolean conhecido) {
        ConfigurationSection lista = conf().getConfigurationSection("motd.lista");
        if (lista == null) return null;
        List<ConfigurationSection> validos = new ArrayList<>();
        for (String k : lista.getKeys(false)) {
            ConfigurationSection s = lista.getConfigurationSection(k);
            if (s == null || !s.getBoolean("ativado", true)) continue;
            String para = s.getString("para", "todos").toLowerCase(Locale.ROOT);
            if (para.equals("conhecidos") && !conhecido || para.equals("visitantes") && conhecido) continue;
            validos.add(s);
        }
        if (validos.isEmpty()) return null;
        boolean ordem = conf().getString("motd.escolha", "aleatorio").toLowerCase(Locale.ROOT).startsWith("em");
        int i = ordem ? Math.floorMod(emOrdem.getAndIncrement(), validos.size()) : ThreadLocalRandom.current().nextInt(validos.size());
        return validos.get(i);
    }

    // ------------------------------------------------------------------ ícones (pasta icones/)

    /** Prévias dos ícones (data URL) para o configurador, montadas junto com os ícones. */
    private volatile Map<String, String> previas = Map.of();

    /**
     * Lê os PNG da pasta icones/ (de qualquer tamanho: são redimensionados para 64x64, o tamanho que o Minecraft
     * aceita) FORA do tick do servidor; quando termina, troca os ícones de uma vez. O nome no vitrine.yml é o do
     * arquivo, com ou sem ".png".
     */
    private void carregarIcones() {
        File pastaIcones = new File(plugin.getDataFolder(), "icones");
        File servidor = new File(Bukkit.getWorldContainer(), "server-icon.png");
        br.com.cpessencial.core.Agenda.assincrono(plugin, () -> {
            Map<String, CachedServerIcon> novos = new java.util.HashMap<>();
            Map<String, String> prev = new LinkedHashMap<>();
            List<File> fs = new ArrayList<>();
            if (servidor.isFile()) fs.add(servidor);
            File[] lista = pastaIcones.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".png"));
            if (lista != null) fs.addAll(List.of(lista));
            for (File f : fs) {
                try {
                    BufferedImage img = ImageIO.read(f);
                    if (img == null) continue;
                    BufferedImage img64 = img64(img);
                    String nome = f == servidor ? "" : f.getName().toLowerCase(Locale.ROOT).replaceFirst("\\.png$", "");
                    var out = new java.io.ByteArrayOutputStream();
                    ImageIO.write(img64, "png", out);
                    prev.put(nome, "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray()));
                    if (f == servidor) continue;
                    CachedServerIcon ic = Bukkit.loadServerIcon(img64);
                    novos.put(nome, ic);
                    novos.put(nome + ".png", ic);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Vitrine: não consegui ler o ícone " + f.getName(), e);
                }
            }
            icones.clear();
            icones.putAll(novos);
            previas = Map.copyOf(prev);
        });
    }

    /** A imagem em 64x64 (pixel art pequena aumenta sem borrar; o resto, suavizado). */
    static BufferedImage img64(BufferedImage img) {
        if (img.getWidth() == 64 && img.getHeight() == 64 && img.getType() == BufferedImage.TYPE_INT_ARGB) return img;
        BufferedImage n = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        var g = n.createGraphics();
        boolean pixelArt = img.getWidth() <= 64 && 64 % img.getWidth() == 0 && img.getWidth() == img.getHeight();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, pixelArt ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(img, 0, 0, 64, 64, null);
        g.dispose();
        return n;
    }

    /** Ícones da pasta icones/ e o server-icon.png, como data URL, para a prévia do configurador (já prontos). */
    public Map<String, String> iconesParaPrevia() {
        return previas;
    }

    // ------------------------------------------------------------------ IP -> nome (para o {jogador} do MOTD)

    private static String hash(String ip) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(("cpessencial:" + ip).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 12);
        } catch (NoSuchAlgorithmException e) {
            return ip;
        }
    }

    /** Último jogador que entrou com este IP (o IP fica guardado só como código, nunca o número). null = nenhum. */
    public String ultimoNomeDoIp(String ip) {
        return ip == null ? null : nomesPorIp.get(hash(ip));
    }

    /** Quem saiu sai do popup já no próximo tick. */
    @EventHandler
    public void aoSair(org.bukkit.event.player.PlayerQuitEvent e) {
        br.com.cpessencial.core.Agenda.tarefa(plugin, () -> popup.atualizarFoto(conf()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void lembrarIp(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!p.isOnline() || p.getAddress() == null) return;
        String k = hash(p.getAddress().getAddress().getHostAddress());
        if (p.getName().equals(nomesPorIp.get(k))) {
            br.com.cpessencial.core.Agenda.tarefa(plugin, () -> popup.atualizarFoto(conf()));
            return;
        }
        nomesPorIp.put(k, p.getName());
        dados.yaml().set("ips." + k, p.getName());
        // guarda no máximo 5000 IPs (os mais antigos saem)
        ConfigurationSection ips = dados.yaml().getConfigurationSection("ips");
        if (ips != null && ips.getKeys(false).size() > 5000) {
            String primeiro = ips.getKeys(false).iterator().next();
            ips.set(primeiro, null);
            nomesPorIp.remove(primeiro);
        }
        ipsMudaram = true;
        // quem entrou aparece no popup já no próximo tick
        br.com.cpessencial.core.Agenda.tarefa(plugin, () -> popup.atualizarFoto(conf()));
    }

    // ------------------------------------------------------------------ manutenção

    boolean manutencao() {
        return conf().getBoolean("manutencao.ligada", false);
    }

    private void manutencao(Ctx c) {
        String a = c.arg(0);
        if (a == null) {
            c.msg(manutencao() ? "manutencao-estado-ligada" : "manutencao-estado-desligada");
            return;
        }
        boolean ligar = switch (a.toLowerCase(Locale.ROOT)) {
            case "ligar", "on" -> true;
            case "desligar", "off" -> false;
            default -> throw Falha.uso();
        };
        yaml().set("configuracoes.manutencao.ligada", ligar);
        // grava no tick seguinte: o valor já vale agora, e tirar os jogadores e montar o .yml não somam no mesmo tick
        br.com.cpessencial.core.Agenda.tarefa(plugin, () -> arquivo().salvar());
        if (!ligar) {
            c.msg("manutencao-desligada");
            return;
        }
        int expulsos = 0;
        if (conf().getBoolean("manutencao.expulsar-ao-ligar", true)) {
            for (Player p : List.copyOf(Bukkit.getOnlinePlayers())) {
                if (podeEntrar(p)) continue;
                p.kick(telaDeManutencao());
                expulsos++;
            }
        }
        c.msg("manutencao-ligada", "expulsos", expulsos);
    }

    private Component telaDeManutencao() {
        return Texto.componente(String.join("\n", conf().getStringList("manutencao.tela")));
    }

    private boolean liberadoPelaLista(UUID id, String nome) {
        for (String s : conf().getStringList("manutencao.liberados")) {
            if (s.equalsIgnoreCase(nome) || s.equalsIgnoreCase(id.toString())) return true;
        }
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.isOp();
    }

    private boolean podeEntrar(Player p) {
        return p.hasPermission(Permissoes.VITRINE_ENTRAR_NA_MANUTENCAO) || liberadoPelaLista(p.getUniqueId(), p.getName());
    }

    /** Antes de entrar: barra quem não é da equipe (com o LuckPerms, confere a permissão já aqui). */
    @EventHandler(priority = EventPriority.HIGH)
    public void aoTentarEntrar(AsyncPlayerPreLoginEvent e) {
        if (!manutencao() || e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        if (liberadoPelaLista(e.getUniqueId(), e.getName())) return;
        Boolean lp = LuckPermsPonte.temPermissao(e.getUniqueId(), Permissoes.VITRINE_ENTRAR_NA_MANUTENCAO);
        if (lp == null || lp) return; // sem LuckPerms: confere ao entrar (aoEntrar)
        e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, telaDeManutencao());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void aoEntrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!manutencao() || podeEntrar(p)) return;
        e.joinMessage(null);
        p.kick(telaDeManutencao());
    }

    // ------------------------------------------------------------------ /vitrine (prévia no chat)

    private void previa(Ctx c) {
        List<Object> kv = variaveisGerais();
        kv.addAll(List.of("online", Bukkit.getOnlinePlayers().size(), "max", Bukkit.getMaxPlayers(), "equipe", popup.equipe(),
                "jogador", c.sender.getName()));
        Object[] kva = kv.toArray();
        popup.atualizarFoto(conf());
        if (c.sender instanceof Player p) {
            menuPrevia(kva).abrir(p);
            return;
        }
        // console: no chat, separado do resto
        c.separador();
        c.msg("previa-motd-cabecalho");
        ConfigurationSection lista = conf().getConfigurationSection("motd.lista");
        boolean algum = false;
        if (lista != null) for (String k : lista.getKeys(false)) {
            ConfigurationSection s = lista.getConfigurationSection(k);
            if (s == null) continue;
            algum = true;
            c.msg("previa-motd-nome", "nome", k);
            c.sender.sendMessage(Texto.componente(s.getString("linha-1", ""), kva));
            c.sender.sendMessage(Texto.componente(s.getString("linha-2", ""), kva));
        }
        if (!algum) c.msg("previa-vazio");
        c.separador();
        c.msg("previa-popup-cabecalho");
        for (String l : popup.montar(conf(), null, kva)) c.sender.sendMessage(LEGADO.deserialize(l));
        c.separador();
        c.msg("previa-dica");
    }

    // ------------------------------------------------------------------ /vitrine (menu)

    /**
     * Menu da prévia: em cima, um item por MOTD (passe o mouse para ver as duas linhas como aparecem, para quem
     * vale, o ícone e o popup próprio); embaixo, separados, o popup da contagem, a contagem de jogadores e a
     * manutenção. Cada prévia fica num item, sem misturar no chat.
     */
    private br.com.cpessencial.core.Menu menuPrevia(Object[] kva) {
        ConfigurationSection lista = conf().getConfigurationSection("motd.lista");
        List<String> chaves = new ArrayList<>();
        if (lista != null) for (String k : lista.getKeys(false)) if (lista.isConfigurationSection(k)) chaves.add(k);
        int n = chaves.size();
        var m = new br.com.cpessencial.core.Menu(linhasDaPrevia(n), bruto("menu-titulo"));

        // cabeçalho dos MOTDs (no meio da moldura de cima)
        String escolha = bruto(conf().getString("motd.escolha", "aleatorio").toLowerCase(Locale.ROOT).startsWith("em")
                ? "menu-escolha-em-ordem" : "menu-escolha-aleatorio");
        Cartao cab = new Cartao()
                .secao("menu-secao-sobre").textos("menu-motds-sobre")
                .espaco().secao("menu-secao-detalhes").textos("menu-motds-detalhes", "escolha", escolha,
                        "situacao", Texto.fmt(bruto(conf().getBoolean("motd.ativado", true) ? "menu-ligado" : "menu-desligado")))
                .espaco().texto("menu-motds-dica");
        m.item(SLOT_CABECALHO, item(org.bukkit.Material.OAK_SIGN, bruto("menu-motds-nome"), cab.linhas(), "quantidade", n));

        // um item por MOTD
        List<Integer> slots = slotsDosMotds(n);
        for (int i = 0; i < slots.size(); i++) {
            String k = chaves.get(i);
            ConfigurationSection s = lista.getConfigurationSection(k);
            String icone = s.getString("icone", "");
            Cartao c = new Cartao()
                    .secao("menu-secao-previa")
                    .previa(Texto.componente(s.getString("linha-1", ""), kva))
                    .previa(Texto.componente(s.getString("linha-2", ""), kva))
                    .espaco().secao("menu-secao-detalhes").textos("menu-motd-detalhes",
                            "para", bruto("menu-para-" + paraDe(s)),
                            "icone", icone.isBlank() ? bruto("menu-padrao") : icone,
                            "situacao", Texto.fmt(bruto(s.getBoolean("ativado", true) ? "menu-ligado" : "menu-desligado")));
            List<String> proprio = s.getStringList("popup");
            if (!proprio.isEmpty()) c.espaco().secao("menu-secao-popup-proprio").previas(popup.montar(conf(), proprio, kva));
            m.item(slots.get(i), item(s.getBoolean("ativado", true) ? org.bukkit.Material.NAME_TAG : org.bukkit.Material.PAPER,
                    bruto("menu-motd-nome"), c.linhas(), "nome", k));
        }
        if (n == 0) m.item(SLOT_SEM_MOTD, item(org.bukkit.Material.BARRIER, bruto("previa-vazio"), List.of()));
        if (n > MOTDS_NO_MENU) m.item(slotMaisMotds(n), item(org.bukkit.Material.PAPER, bruto("menu-mais"), List.of(), "resto", n - MOTDS_NO_MENU));

        // linha divisória entre os MOTDs e o resto
        var vidro = br.com.cpessencial.core.Menu.criar(org.bukkit.Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ");
        int divisoria = linhaDivisoria(n) * 9;
        for (int c = 0; c < 9; c++) m.item(divisoria + c, vidro);

        int[] extras = slotsDosExtras(n); // popup, contagem, manutenção
        Cartao pop = new Cartao()
                .secao("menu-secao-sobre").textos("menu-popup-sobre",
                        "situacao", Texto.fmt(bruto(conf().getBoolean("popup.ativado", true) ? "menu-ligado" : "menu-desligado")))
                .espaco().secao("menu-secao-popup").previas(popup.montar(conf(), null, kva));
        m.item(extras[0], item(org.bukkit.Material.PLAYER_HEAD, bruto("menu-popup-nome"), pop.linhas()));

        String maximo = conf().getString("contagem-de-jogadores.maximo", "").trim();
        String texto = conf().getString("contagem-de-jogadores.texto", "");
        Cartao cont = new Cartao()
                .secao("menu-secao-sobre").textos("menu-contagem-sobre")
                .espaco().secao("menu-secao-detalhes").textos("menu-contagem-detalhes",
                        "maximo", maximo.isEmpty() ? bruto("menu-padrao") : maximo,
                        "escondida", bruto(conf().getBoolean("contagem-de-jogadores.esconder", false) ? "texto-sim" : "texto-nao"),
                        "texto", texto.isBlank() ? Texto.fmt(bruto("menu-nenhum")) : Texto.fmt(texto));
        m.item(extras[1], item(org.bukkit.Material.CLOCK, bruto("menu-contagem-nome"), cont.linhas()));

        boolean manut = manutencao();
        String textoManut = conf().getString("manutencao.texto-da-contagem", "");
        Cartao man = new Cartao()
                .secao("menu-secao-previa")
                .previa(Texto.componente(conf().getString("manutencao.linha-1", ""), kva))
                .previa(Texto.componente(conf().getString("manutencao.linha-2", ""), kva))
                .espaco().secao("menu-secao-detalhes").textos("menu-manutencao-detalhes",
                        "texto", textoManut.isBlank() ? Texto.fmt(bruto("menu-nenhum")) : Texto.fmt(textoManut));
        List<String> popupManut = conf().getStringList("manutencao.popup");
        if (!popupManut.isEmpty()) man.espaco().secao("menu-secao-popup-proprio").previas(popup.montar(conf(), popupManut, kva));
        man.espaco().texto("menu-manutencao-dica");
        m.item(extras[2], item(manut ? org.bukkit.Material.REDSTONE_BLOCK : org.bukkit.Material.ANVIL, bruto("menu-manutencao-nome"),
                man.linhas(), "situacao", Texto.fmt(bruto(manut ? "menu-ligado" : "menu-desligado"))));

        // rodapé: onde fica a prévia exata
        m.item(slotDaDica(n), item(org.bukkit.Material.BOOK, bruto("menu-dica-nome"), new Cartao().textos("menu-dica-lore").linhas()));
        m.moldura(org.bukkit.Material.GRAY_STAINED_GLASS_PANE);
        return m;
    }

    /**
     * O texto que aparece ao passar o mouse num item do /vitrine, montado em seções: título de cada parte, as
     * linhas da prévia com uma barra na frente e um espaço entre as partes. A prévia fica sempre isolada: uma linha
     * vazia em cima e uma embaixo, para não se misturar com títulos e explicações (nunca duas linhas vazias seguidas).
     */
    private final class Cartao {
        private final List<Component> linhas = new ArrayList<>();
        private boolean naPrevia;

        /** As linhas prontas (fecha a prévia que estiver aberta). */
        List<Component> linhas() {
            fecharPrevia();
            while (!linhas.isEmpty() && linhas.getLast() == Component.empty()) linhas.removeLast();
            return linhas;
        }

        Cartao secao(String chaveTitulo) {
            fecharPrevia();
            linhas.add(Texto.item(bruto("menu-secao"), "titulo", bruto(chaveTitulo)));
            return this;
        }

        Cartao textos(String chave, Object... kv) {
            fecharPrevia();
            for (String s : VitrineModulo.this.linhas(chave)) linhas.add(Texto.item("  " + s, kv));
            return this;
        }

        Cartao texto(String chave) {
            fecharPrevia();
            linhas.add(Texto.item(bruto(chave)));
            return this;
        }

        /** Uma linha da prévia (já com as cores dela), com a barra na frente. */
        Cartao previa(Component linha) {
            if (!naPrevia) {
                vazia();
                naPrevia = true;
            }
            linhas.add(Component.text().append(Texto.item(bruto("menu-barra"))).append(linha).build());
            return this;
        }

        /** Linhas de popup (texto do Minecraft com §), cada uma com a barra na frente. */
        Cartao previas(List<String> legado) {
            for (String l : legado) previa(LEGADO.deserialize(l));
            return this;
        }

        Cartao espaco() {
            fecharPrevia();
            vazia();
            return this;
        }

        private void fecharPrevia() {
            if (!naPrevia) return;
            naPrevia = false;
            vazia();
        }

        /** Uma linha vazia, se a anterior já não for. */
        private void vazia() {
            if (!linhas.isEmpty() && linhas.getLast() != Component.empty()) linhas.add(Component.empty());
        }
    }

    // ------------------------------------------------------------------ disposição do menu (conferida no build)

    /** Quantos MOTDs cabem no menu (2 linhas de 7). */
    static final int MOTDS_NO_MENU = 14;
    static final int SLOT_CABECALHO = 4;
    static final int SLOT_SEM_MOTD = 13;

    /** Linhas de MOTDs (1 ou 2). */
    static int linhasDeMotds(int motds) {
        return Math.clamp((Math.max(1, Math.min(motds, MOTDS_NO_MENU)) + 6) / 7, 1, 2);
    }

    /** Linhas do menu: moldura de cima + MOTDs + divisória + popup/contagem/manutenção + moldura de baixo. */
    static int linhasDaPrevia(int motds) {
        return linhasDeMotds(motds) + 4;
    }

    /** A linha divisória (logo abaixo dos MOTDs). */
    static int linhaDivisoria(int motds) {
        return linhasDeMotds(motds) + 1;
    }

    /**
     * Slots dos MOTDs: linhas cheias de 7 e a última espelhada em volta do meio, com espaço entre os itens quando
     * cabe (2 itens: colunas 3 e 5; 3: 2, 4 e 6; 4: 1, 3, 5 e 7...).
     */
    static List<Integer> slotsDosMotds(int motds) {
        int n = Math.min(Math.max(0, motds), MOTDS_NO_MENU);
        List<Integer> l = new ArrayList<>();
        for (int r = 0; r * 7 < n; r++) {
            int nesta = Math.min(7, n - r * 7);
            for (int c : COLUNAS[nesta]) l.add((r + 1) * 9 + c);
        }
        return l;
    }

    /** Colunas usadas por quantidade de itens numa linha (sempre simétricas em volta da coluna 4). */
    static final int[][] COLUNAS = {
            {}, {4}, {3, 5}, {2, 4, 6}, {1, 3, 5, 7}, {2, 3, 4, 5, 6}, {1, 2, 3, 5, 6, 7}, {1, 2, 3, 4, 5, 6, 7}};

    /** Aviso "e mais N" (na ponta direita da última linha de MOTDs, só quando passa do limite). */
    static int slotMaisMotds(int motds) {
        return linhasDeMotds(motds) * 9 + 8;
    }

    /** Popup, contagem e manutenção, espaçados na linha abaixo da divisória. */
    static int[] slotsDosExtras(int motds) {
        int base = (linhaDivisoria(motds) + 1) * 9;
        return new int[]{base + COLUNAS[3][0], base + COLUNAS[3][1], base + COLUNAS[3][2]};
    }

    /** O livro com a dica, no meio da moldura de baixo. */
    static int slotDaDica(int motds) {
        return (linhasDaPrevia(motds) - 1) * 9 + 4;
    }

    /** Para quem o MOTD vale: todos, conhecidos ou visitantes. */
    private static String paraDe(ConfigurationSection s) {
        String para = s.getString("para", "todos").toLowerCase(Locale.ROOT);
        return para.equals("conhecidos") || para.equals("visitantes") ? para : "todos";
    }

    /** Item com o nome do idioma e uma lore já montada (sem o itálico padrão do Minecraft). */
    private static org.bukkit.inventory.ItemStack item(org.bukkit.Material mat, String nome, List<Component> lore, Object... kv) {
        var it = br.com.cpessencial.core.Menu.criar(mat, nome, List.of(), kv);
        it.editMeta(meta -> {
            List<Component> l = new ArrayList<>();
            for (Component c : lore) l.add(c.decorationIfAbsent(net.kyori.adventure.text.format.TextDecoration.ITALIC,
                    net.kyori.adventure.text.format.TextDecoration.State.FALSE));
            meta.lore(l);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        });
        return it;
    }
}
