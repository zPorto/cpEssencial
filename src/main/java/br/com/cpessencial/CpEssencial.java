package br.com.cpessencial;

import br.com.cpessencial.core.Comando;
import br.com.cpessencial.core.ConfigArquivo;
import br.com.cpessencial.core.Cooldowns;
import br.com.cpessencial.core.GerenciadorGrupos;
import br.com.cpessencial.core.GruposPermissao;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import br.com.cpessencial.modulos.aliases.AliasesModulo;
import br.com.cpessencial.modulos.cadeia.CadeiaModulo;
import br.com.cpessencial.modulos.nick.NickModulo;
import br.com.cpessencial.modulos.spawn.SpawnModulo;
import br.com.cpessencial.modulos.cura.CuraModulo;
import br.com.cpessencial.modulos.entidades.EntidadesModulo;
import br.com.cpessencial.modulos.eventos.EventosModulo;
import br.com.cpessencial.modulos.inventario.InventarioModulo;
import br.com.cpessencial.modulos.nucleo.Configurador;
import br.com.cpessencial.modulos.nucleo.Documentacao;
import br.com.cpessencial.modulos.nucleo.NucleoModulo;
import br.com.cpessencial.modulos.playtime.PlaytimeModulo;
import br.com.cpessencial.modulos.punicoes.PunicoesModulo;
import br.com.cpessencial.modulos.teleporte.TeleporteModulo;
import br.com.cpessencial.modulos.teleporte.TeleporteService;
import br.com.cpessencial.modulos.tempo.TempoModulo;
import br.com.cpessencial.modulos.tutorial.TutorialModulo;
import br.com.cpessencial.modulos.warps.WarpsModulo;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CpEssencial extends JavaPlugin {

    /** Aviso de direitos autorais (fixo: aparece no /cpessencial, no menu, na documentação e no configurador). */
    public static final String COPYRIGHT = "© 2026 zPorto. Todos os direitos reservados.";

    /** Copyright no idioma escolhido: "© 2026 zPorto." é fixo; só a frase dos direitos é traduzida. */
    public static String copyright() {
        return "© 2026 zPorto. " + br.com.cpessencial.core.Idioma.t("nativo.direitos", "Todos os direitos reservados.");
    }

    private ConfigArquivo configPrincipal;
    private final br.com.cpessencial.core.Idioma idioma = new br.com.cpessencial.core.Idioma(this);
    private final Cooldowns cooldowns = new Cooldowns();
    private final Map<String, Modulo> modulos = new LinkedHashMap<>();
    private TeleporteService teleporte;

    @Override
    public void onEnable() {
        long inicio = System.currentTimeMillis();
        br.com.cpessencial.core.Medidor.ligar(this);
        // adianta, numa thread à parte, o "primeiro uso" de textos e itens (o primeiro menu ou lista não pesa no tick)
        br.com.cpessencial.core.Aquecimento.iniciar(this);
        // primeira vez = ainda não existe config.yml (o plugin acabou de ser instalado)
        boolean primeiraVez = !new java.io.File(getDataFolder(), "config.yml").exists();
        configPrincipal = new ConfigArquivo(this, "config.yml");
        // até o 1.0-SNAPSHOT-b4: o módulo "Entrada e Saída" virou "Mensagens de Eventos" (eventos)
        new MigracaoEventos(this, configPrincipal).migrar();
        // até o 1.0-SNAPSHOT-b4: o módulo "Reparar" virou parte do Inventário
        new MigracaoReparar(this, configPrincipal).migrar();
        // até o 1.0-SNAPSHOT-b6: o módulo "Árvores" virou o "Cluster" (veios de minério e árvores inteiras)
        new MigracaoCluster(this, configPrincipal).migrar();
        // antes do config.yml v3 (1.0-SNAPSHOT-b7) não existia o módulo Discord: os pacotes de quem já tinha o
        // pacotes.yml passam a liberar o /discord e o /vincular (Jogador) e a entrada sem vínculo (Moderador)
        if (!primeiraVez && configPrincipal.yaml().getInt(br.com.cpessencial.core.VersaoArquivos.CHAVE, 0) < 3) {
            br.com.cpessencial.core.VersaoArquivos.acrescentarAoPacote(this, "jogador",
                    List.of(Permissoes.DISCORD_VER, Permissoes.DISCORD_VINCULAR));
            br.com.cpessencial.core.VersaoArquivos.acrescentarAoPacote(this, "moderador", List.of(Permissoes.DISCORD_SEM_VINCULO));
        }
        // antes do config.yml v4 (1.0-SNAPSHOT-b7) não existiam o módulo Chat nem os containers virtuais
        if (!primeiraVez && configPrincipal.yaml().getInt(br.com.cpessencial.core.VersaoArquivos.CHAVE, 0) < 4) {
            br.com.cpessencial.core.VersaoArquivos.acrescentarAoPacote(this, "jogador", List.of(Permissoes.CHAT_LIMPAR));
            br.com.cpessencial.core.VersaoArquivos.acrescentarAoPacote(this, "vip", List.of(Permissoes.INV_BANCADA));
            br.com.cpessencial.core.VersaoArquivos.acrescentarAoPacote(this, "moderador", List.of(Permissoes.CHAT_LIMPAR_TODOS,
                    Permissoes.CHAT_LIMPAR_IMUNE, Permissoes.CHAT_TRAVAR, Permissoes.CHAT_FALAR_TRAVADO, Permissoes.CHAT_LENTO,
                    Permissoes.CHAT_BYPASS, Permissoes.CHAT_ESPIAR, Permissoes.CHAT_HISTORICO));
        }
        // config.yml de uma versão antiga do plugin: ganha as opções novas e a versão atual
        br.com.cpessencial.core.VersaoArquivos.atualizar(this, "config.yml");
        // versões antigas: mensagens espalhadas nos .yml -> idiomas/pt_BR.yml
        idioma.migrar();
        idioma.migrarOpcoes();
        configPrincipal.recarregar();
        // banco de dados (config.yml > banco-de-dados): antes dos módulos, que leem os arquivos de dados ao ligar
        br.com.cpessencial.core.Banco.iniciar(this, configPrincipal.yaml().getConfigurationSection("banco-de-dados"));
        atualizarPrefixoAntigo();
        idioma.carregar(configPrincipal.yaml().getString("idioma", br.com.cpessencial.core.Idioma.PADRAO));
        aplicarIdentidade();

        // pacotes de permissões (pacotes.yml): registra as permissões cpessencial.pacote.<nome>
        gerenciadorGrupos = new GerenciadorGrupos(this);
        Bukkit.getPluginManager().registerEvents(gerenciadorGrupos, this); // Folia: pacotes padrão de quem entra
        gerenciadorGrupos.aplicar();

        // Todos os módulos são instanciados (assim todos os arquivos de configuração são criados),
        // mas só os ligados no config.yml são ativados.
        TeleporteModulo teleporteModulo = new TeleporteModulo(this);
        teleporte = new TeleporteService(this, teleporteModulo);
        Bukkit.getPluginManager().registerEvents(teleporte, this);
        Bukkit.getPluginManager().registerEvents(new br.com.cpessencial.core.Menu.Ouvinte(), this);
        // bloqueios do chat (silenciados, chat travado, chat lento...) que valem com qualquer plugin de chat
        br.com.cpessencial.core.BloqueioChat.ligar(this);

        adicionar(new NucleoModulo(this));
        adicionar(new br.com.cpessencial.modulos.autenticacao.AutenticacaoModulo(this));
        adicionar(teleporteModulo);
        adicionar(new TempoModulo(this));
        adicionar(new CuraModulo(this));
        adicionar(new EventosModulo(this));
        adicionar(new WarpsModulo(this));
        adicionar(new PunicoesModulo(this));
        adicionar(new InventarioModulo(this));
        adicionar(new PlaytimeModulo(this));
        adicionar(new AliasesModulo(this));
        adicionar(new br.com.cpessencial.modulos.cluster.ClusterModulo(this));
        adicionar(new EntidadesModulo(this));
        adicionar(new SpawnModulo(this));
        adicionar(new CadeiaModulo(this));
        adicionar(new br.com.cpessencial.modulos.gestao.GestaoModulo(this));
        adicionar(new br.com.cpessencial.modulos.chat.ChatModulo(this));
        adicionar(new NickModulo(this));
        adicionar(new TutorialModulo(this));
        adicionar(new br.com.cpessencial.modulos.kits.KitsModulo(this));
        adicionar(new br.com.cpessencial.modulos.vitrine.VitrineModulo(this));
        adicionar(new br.com.cpessencial.modulos.discord.DiscordModulo(this));

        List<String> ativos = new ArrayList<>();
        int problemas = 0;
        int comandos = 0;
        for (Modulo m : modulos.values()) {
            boolean ligado = m instanceof NucleoModulo || configPrincipal.yaml().getBoolean("modulos." + m.id()); // sem a linha no config.yml: vale o padrão do .jar (ex.: autenticacao vem desligado)
            if (!ligado) continue;
            try {
                m.ativar();
            } catch (RuntimeException | LinkageError e) {
                problemas++;
                getLogger().log(java.util.logging.Level.SEVERE, "Erro ao ligar o módulo " + m.id() + " (os outros continuam funcionando)", e);
                continue;
            }
            comandos += m.comandos().size();
            if (!(m instanceof NucleoModulo)) ativos.add(m.nome());
        }
        problemas += gerenciadorGrupos.avisos().size();

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, ev -> registrarComandos(ev.registrar()));
        Documentacao.gerar(this);
        configurador = new Configurador(this);
        configurador.gerar();
        configurador.iniciar(); // aplica as alterações feitas pelo CONFIGURADOR.html
        // %cpessencial_...% no PlaceholderAPI (se instalado): apelido do /nick para plugins de TAB e chat
        br.com.cpessencial.core.PlaceholdersPapi.ligar(this);
        // versões novas no GitHub (config.yml > atualizacoes): só lê a lista pública, fora do tick
        br.com.cpessencial.core.Atualizador.ligar(this, getFile());
        new Boas(this).mostrar(primeiraVez, ativos.size(), comandos, problemas, System.currentTimeMillis() - inicio);
    }

    @Override
    public void onDisable() {
        br.com.cpessencial.core.PlaceholdersPapi.desligar();
        List<Modulo> lista = new ArrayList<>(modulos.values());
        Collections.reverse(lista);
        lista.forEach(Modulo::desativar);
        br.com.cpessencial.core.BloqueioChat.desligar();
        if (configurador != null) configurador.parar();
        if (gerenciadorGrupos != null) gerenciadorGrupos.desregistrar();
        // gravações de arquivos ainda na fila (feitas fora do tick): espera terminarem antes de desligar
        br.com.cpessencial.core.ConfigArquivo.esperarGravacoes();
        br.com.cpessencial.core.Banco.fechar(); // depois das gravações (elas também vão para o banco)
        // por último: com o plugin descarregado, uma versão nova já baixada pode entrar no lugar do .jar ao desligar
        br.com.cpessencial.core.Atualizador.desligar();
    }

    private void adicionar(Modulo m) {
        modulos.put(m.id(), m);
    }

    private GerenciadorGrupos gerenciadorGrupos;
    private Configurador configurador;
    private GruposPermissao grupos;

    public GerenciadorGrupos gerenciadorGrupos() {
        return gerenciadorGrupos;
    }

    /** Grupo mínimo de cada permissão (calculado uma vez a partir do plugin.yml). */
    public GruposPermissao grupos() {
        if (grupos == null) grupos = new GruposPermissao(getPluginMeta().getPermissions(), gerenciadorGrupos.grupos());
        return grupos;
    }

    /** Comando que mostra a ajuda de um módulo no jogo (ex.: "/teleporte ?"), ou null. */
    /**
     * true se o comando (qualquer um dos nomes) está em config.yml > lista-de-comandos.ocultar.
     * Quem tem cpessencial.admin sempre vê tudo.
     */
    public boolean ocultoNaLista(CommandSender s, List<String> nomes) {
        if (s.hasPermission(Permissoes.ADMIN)) return false;
        for (String o : configPrincipal().yaml().getStringList("lista-de-comandos.ocultar")) {
            String n = o.trim().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
            for (String nome : nomes) if (nome.equalsIgnoreCase(n)) return true;
        }
        return false;
    }

    public String comandoAjuda(Modulo m) {
        if (m instanceof NucleoModulo) return "/cpessencial comandos";
        if (m.comandos().isEmpty()) return null; // módulo sem comandos (ex.: árvores)
        Set<String> usados = rotulosUsados();
        Set<String> doModulo = new HashSet<>();
        for (Comando c : m.comandos()) doModulo.addAll(m.apelidos(c));
        // o nome de ajuda vale se estiver livre, ou se for um comando deste mesmo módulo (ex.: /warps ?)
        for (String a : m.apelidos(m.comandoAjuda())) {
            if (!usados.contains(a) || doModulo.contains(a)) return "/" + a + " ?";
        }
        for (Comando c : m.comandos()) {
            List<String> ap = m.apelidos(c);
            if (!ap.isEmpty()) return "/" + ap.getFirst() + " ?";
        }
        return null;
    }

    /** Todos os nomes/apelidos dos comandos dos módulos ligados. */
    public Set<String> rotulosUsados() {
        Set<String> usados = new HashSet<>();
        for (Modulo m : modulos.values()) {
            if (!m.ativo()) continue;
            for (Comando c : m.comandos()) usados.addAll(m.apelidos(c));
        }
        return usados;
    }

    private void registrarComandos(Commands registro) {
        Set<String> usados = rotulosUsados();
        for (Modulo m : modulos.values()) {
            if (!m.ativo()) continue;
            for (Comando c : m.comandos()) {
                List<String> apelidos = m.apelidos(c);
                if (apelidos.isEmpty()) continue; // comando desligado no .yml
                c.definirRotulo(apelidos.getFirst());
                registro.register(apelidos.getFirst(), c.descricao(), apelidos.subList(1, apelidos.size()), c);
            }
        }
        for (Modulo m : modulos.values()) {
            if (m.ativo()) m.registrarExtras(registro);
        }
        // Comando de ajuda de cada módulo (/teleporte, /punicoes...). Se o nome já for um comando
        // (ex.: /warps), ele é pulado — nesse caso "/warps ?" já mostra a ajuda.
        for (Modulo m : modulos.values()) {
            if (!m.ativo() || m instanceof NucleoModulo || m.comandos().isEmpty()) continue; // sem comandos: sem /<modulo> ?
            Comando ajuda = m.comandoAjuda();
            List<String> apelidos = new ArrayList<>(m.apelidos(ajuda));
            apelidos.removeAll(usados);
            if (apelidos.isEmpty()) continue;
            ajuda.definirRotulo(apelidos.getFirst());
            registro.register(apelidos.getFirst(), ajuda.descricao(), apelidos.subList(1, apelidos.size()), ajuda);
            usados.addAll(apelidos);
        }
    }

    /** Recarrega config.yml e os arquivos de todos os módulos (ligar/desligar módulos e renomear comandos exige reinício). */
    public void recarregar() {
        recarregarAosPoucos(null);
    }

    private br.com.cpessencial.core.Agenda.Tarefa recarregando;

    /**
     * Recarrega como {@link #recarregar}, mas sem travar o servidor: o config.yml e o idioma no tick atual e os
     * módulos nos ticks seguintes (no máximo ~3 ms por tick), depois as páginas. {@code aoTerminar} roda no fim
     * (no tick do servidor). Sem o agendador (servidor desligando), faz tudo na hora.
     */
    public void recarregarAosPoucos(Runnable aoTerminar) {
        br.com.cpessencial.core.Banco banco = br.com.cpessencial.core.Banco.atual();
        if (banco != null && isEnabled()) {
            // com o banco de dados: lê os dados de novo fora do tick (rede) e só então recarrega os módulos
            br.com.cpessencial.core.Agenda.assincrono(this, () -> {
                // o que acabou de ser salvo (configurador, comandos) precisa chegar ao banco antes de ler de novo
                br.com.cpessencial.core.ConfigArquivo.esperarPendentes();
                banco.atualizar();
                br.com.cpessencial.core.Agenda.tarefa(this, () -> recarregarAgora(aoTerminar));
            });
            return;
        }
        recarregarAgora(aoTerminar);
    }

    /** Refaz a DOCUMENTACAO.html e o CONFIGURADOR.html (aos poucos, sem pesar no tick). Chamar na thread do servidor. */
    public void regerarPaginas() {
        if (!isEnabled()) return;
        br.com.cpessencial.core.Agenda.tarefa(this, () -> Documentacao.gerar(this));
        if (configurador != null) br.com.cpessencial.core.Agenda.depois(this, configurador::gerarAosPoucos, 2L);
    }

    private void recarregarAgora(Runnable aoTerminar) {
        if (recarregando != null) recarregando.cancel();
        recarregando = null;
        configPrincipal.recarregar();
        idioma.carregar(configPrincipal.yaml().getString("idioma", br.com.cpessencial.core.Idioma.PADRAO));
        aplicarIdentidade();
        br.com.cpessencial.core.Atualizador.recarregar();
        gerenciadorGrupos.aplicar();
        grupos = null; // recalcula o "grupo mínimo" com os grupos novos
        java.util.Iterator<Modulo> fila = new java.util.ArrayList<>(modulos.values()).iterator();
        Runnable fim = () -> {
            br.com.cpessencial.core.Agenda.tarefa(this, () -> Documentacao.gerar(this));
            if (configurador != null) br.com.cpessencial.core.Agenda.depois(this, configurador::gerarAosPoucos, 2L);
            if (aoTerminar != null) aoTerminar.run();
        };
        if (!isEnabled()) {
            while (fila.hasNext()) recarregarModulo(fila.next());
            return;
        }
        recarregando = br.com.cpessencial.core.Agenda.repetir(this, () -> {
            long inicio = System.nanoTime();
            while (fila.hasNext()) {
                Modulo m = fila.next();
                long t = System.nanoTime();
                recarregarModulo(m);
                if (br.com.cpessencial.core.Medidor.LIGADO) br.com.cpessencial.core.Medidor.registrar("recarregar " + m.id(), System.nanoTime() - t);
                if (System.nanoTime() - inicio > 3_000_000L) return; // continua no próximo tick
            }
            recarregando.cancel();
            recarregando = null;
            fim.run();
        }, 1L, 1L);
    }

    private void recarregarModulo(Modulo m) {
        try {
            m.recarregar();
        } catch (RuntimeException | LinkageError e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Erro ao recarregar o módulo " + m.id() + " (os outros continuam funcionando)", e);
        }
    }

    /** Cores, nome do servidor e prefixo (config.yml > identidade-visual e prefixo). */
    private void aplicarIdentidade() {
        var y = configPrincipal.yaml();
        Map<String, String> cores = new LinkedHashMap<>();
        var s = y.getConfigurationSection("identidade-visual.cores");
        if (s != null) for (String k : s.getKeys(false)) cores.put(k, s.getString(k));
        Texto.definirIdentidade(y.getString("identidade-visual.nome-do-servidor"), cores);
        Texto.definirPrefixo(y.getString("prefixo"));
    }

    /** Quem ainda usa o prefixo padrão antigo passa a usar o novo (com o nome do servidor e as cores da identidade). */
    private void atualizarPrefixoAntigo() {
        String antigo = "<dark_gray>[<gold>cp<yellow>Essencial</yellow></gold>]</dark_gray> ";
        if (antigo.equals(configPrincipal.yaml().getString("prefixo"))) {
            configPrincipal.yaml().set("prefixo", null); // volta a usar o padrão novo do .jar
            configPrincipal.salvar();
            configPrincipal.recarregar();
        }
        atualizarPaletaAntiga();
    }

    /** Paleta padrão até o 1.0-SNAPSHOT-b1 (laranja/amarelo). */
    private static final Map<String, String> PALETA_ANTIGA = Map.of("primaria", "#FFAA00", "secundaria", "#FFFF55",
            "normal", "#AAAAAA", "suave", "#555555", "destaque", "#FFFFFF", "sucesso", "#55FF55", "erro", "#FF5555", "info", "#55FFFF");

    /**
     * Quem ainda usa a paleta padrão antiga (as 8 cores iguais) passa para a nova, que combina com o logo.
     * Quem mudou qualquer cor continua com a sua (no configurador há o modelo "Clássico (laranja)").
     */
    private void atualizarPaletaAntiga() {
        var y = configPrincipal.yaml();
        var s = y.getConfigurationSection("identidade-visual.cores");
        if (s == null) return;
        for (var e : PALETA_ANTIGA.entrySet()) {
            if (!s.contains(e.getKey(), true) || !e.getValue().equalsIgnoreCase(s.getString(e.getKey()))) return;
        }
        for (var e : Texto.CORES_PADRAO.entrySet()) y.set("identidade-visual.cores." + e.getKey(), e.getValue());
        configPrincipal.salvar();
        configPrincipal.recarregar();
        getLogger().info("Identidade visual: a paleta padrão antiga (laranja) foi trocada pela nova, que combina com o logo."
                + " Para voltar, use o modelo \"Clássico (laranja)\" na Identidade visual do configurador.");
    }

    /** As mensagens no idioma escolhido (idiomas/&lt;idioma&gt;.yml). */
    public br.com.cpessencial.core.Idioma idioma() {
        return idioma;
    }

    public ConfigArquivo configPrincipal() {
        return configPrincipal;
    }

    public Cooldowns cooldowns() {
        return cooldowns;
    }

    public TeleporteService teleporte() {
        return teleporte;
    }

    public Collection<Modulo> modulos() {
        return modulos.values();
    }

    @SuppressWarnings("unchecked")
    public <T extends Modulo> T modulo(Class<T> tipo) {
        for (Modulo m : modulos.values()) if (tipo.isInstance(m)) return (T) m;
        return null;
    }
}
