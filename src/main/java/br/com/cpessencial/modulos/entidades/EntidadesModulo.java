package br.com.cpessencial.modulos.entidades;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Controle de entidades: /remover &lt;tipo&gt; [raio|mundo|todos] remove de uma vez mobs, itens no chão,
 * xp, flechas etc. no mundo atual, num raio, em outro mundo ou em todos.
 * Mobs domesticados, com nome, presos na corda ou com alguém montado ficam protegidos (configurável).
 */
public final class EntidadesModulo extends Modulo {

    /** Tipo pedido no comando: id da categoria (ou do tipo do Minecraft) e quais entidades ele pega. */
    private record Alvo(String nome, Predicate<Entity> filtro, boolean categoria) {}

    /** Nome mostrado nas mensagens: o da categoria vem do idioma (entidades-tipo-<categoria>). */
    private String exibicao(Alvo a) {
        return a.categoria() ? br.com.cpessencial.core.Texto.limpo(bruto("entidades-tipo-" + a.nome())) : a.nome();
    }

    /** Categorias (com os nomes em inglês como apelido). */
    private static final Map<String, String> APELIDOS = Map.ofEntries(
            Map.entry("all", "mobs"), Map.entry("hostile", "hostis"), Map.entry("monsters", "hostis"),
            Map.entry("monstros", "hostis"), Map.entry("animals", "passivos"), Map.entry("passive", "passivos"),
            Map.entry("animais", "passivos"), Map.entry("tamed", "domesticados"), Map.entry("named", "nomeados"),
            Map.entry("drops", "itens"), Map.entry("items", "itens"), Map.entry("exp", "xp"),
            Map.entry("arrows", "flechas"), Map.entry("boats", "barcos"), Map.entry("minecarts", "carrinhos"),
            Map.entry("everything", "tudo"));

    static final List<String> CATEGORIAS = List.of(
            "mobs", "hostis", "passivos", "domesticados", "nomeados", "itens", "xp", "flechas", "barcos", "carrinhos", "tudo");

    public EntidadesModulo(CpEssencial plugin) {
        super(plugin, "entidades", "Entidades");
    }

    /** O comando /remover (para saber se o /killall é um nome dele). */
    private br.com.cpessencial.core.Comando cmdRemover;

    /**
     * /killall sem nada = /killall mobs (só pelo nome killall: o /remover continua pedindo o tipo). Só compara o
     * texto do comando digitado, sem custo para os outros comandos.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoDigitarComando(PlayerCommandPreprocessEvent e) {
        String r = killallSemTipo(e.getMessage());
        if (r != null) e.setMessage(r);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void aoDigitarNoConsole(ServerCommandEvent e) {
        String r = killallSemTipo(e.getCommand());
        if (r != null) e.setCommand(r);
    }

    private String killallSemTipo(String linha) {
        if (linha.length() > 24) return null;
        String t = linha.strip();
        String nome = (t.startsWith("/") ? t.substring(1) : t).toLowerCase(Locale.ROOT);
        if (nome.startsWith("cpessencial:")) nome = nome.substring("cpessencial:".length());
        if (!nome.equals("killall") || cmdRemover == null || !apelidos(cmdRemover).contains("killall")) return null;
        return t + " mobs";
    }

    @Override
    protected void registrarComandos() {
        cmdRemover = comando("remover", Permissoes.ENTIDADES_REMOVER, "<tipo> [raio|mundo|todos]", this::remover, "remover", "eliminar", "killall")
                .descricao("Remove todas as entidades de um tipo (mobs, itens no chão, xp...) no mundo")
                .sugestoes(c -> switch (c.digitando()) {
                    case 0 -> {
                        List<String> l = new ArrayList<>(CATEGORIAS);
                        for (EntityType t : EntityType.values()) {
                            if (t != EntityType.PLAYER && t != EntityType.UNKNOWN && t.isAlive()) l.add(t.getKey().getKey());
                        }
                        yield l;
                    }
                    case 1 -> {
                        List<String> l = new ArrayList<>(List.of("10", "50", "100", "todos"));
                        l.addAll(c.mundos());
                        yield l;
                    }
                    default -> List.of();
                });
    }

    private void remover(Ctx c) {
        String pedido = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
        Alvo alvo = alvo(pedido);
        if (alvo == null) throw Falha.msg("entidades-tipo-invalido", "valor", pedido);

        // onde: raio (número, só no jogo), um mundo, "todos" ou (sem nada) o mundo atual
        List<World> mundos;
        Location centro = null;
        double raio = 0;
        String onde = c.arg(1);
        if (onde == null) {
            mundos = c.sender instanceof Player p ? List.of(p.getWorld()) : Bukkit.getWorlds();
        } else if (onde.equalsIgnoreCase("todos") || onde.equalsIgnoreCase("all")) {
            mundos = Bukkit.getWorlds();
        } else if (onde.matches("\\d+(\\.\\d+)?")) {
            Player p = c.jogador();
            raio = c.decimal(1);
            int max = conf().getInt("raio-maximo", 0);
            if (max > 0 && raio > max) throw Falha.msg("entidades-raio-grande", "maximo", max);
            centro = p.getLocation();
            mundos = List.of(p.getWorld());
        } else {
            mundos = List.of(c.mundo(1));
        }

        Protecao prot = protecao();
        double raio2 = raio * raio;
        if (br.com.cpessencial.core.Agenda.FOLIA) {
            removerNoFolia(c, alvo, prot, mundos, centro, raio, raio2);
            return;
        }
        Map<String, Integer> porTipo = new LinkedHashMap<>();
        int total = 0;
        for (World w : mundos) {
            for (Entity e : w.getEntities()) {
                if (e instanceof Player || !e.isValid()) continue;
                if (centro != null && e.getLocation().distanceSquared(centro) > raio2) continue;
                if (!alvo.filtro().test(e) || protegido(e, alvo, prot)) continue;
                e.remove();
                total++;
                porTipo.merge(e.getType().getKey().getKey(), 1, Integer::sum);
            }
        }

        relatar(c, alvo, mundos, centro, raio, total, porTipo);
    }

    /**
     * Folia: cada entidade só pode ser lida e removida na thread da região dela. Cada uma é conferida na sua thread, e o
     * resultado sai quando todas responderem.
     */
    private void removerNoFolia(Ctx c, Alvo alvo, Protecao prot, List<World> mundos, Location centro, double raio, double raio2) {
        java.util.concurrent.atomic.AtomicInteger total = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger faltam = new java.util.concurrent.atomic.AtomicInteger(1);
        Map<String, Integer> porTipo = new java.util.concurrent.ConcurrentHashMap<>();
        Runnable umaMenos = () -> {
            if (faltam.decrementAndGet() == 0) {
                br.com.cpessencial.core.Agenda.tarefa(plugin, () -> relatar(c, alvo, mundos, centro, raio, total.get(), new LinkedHashMap<>(porTipo)));
            }
        };
        for (World w : mundos) {
            for (Entity e : w.getEntities()) {
                if (e instanceof Player) continue;
                faltam.incrementAndGet();
                var t = e.getScheduler().run(plugin, x -> {
                    try {
                        if (!e.isValid()) return;
                        if (centro != null && (e.getWorld() != centro.getWorld() || e.getLocation().distanceSquared(centro) > raio2)) return;
                        if (!alvo.filtro().test(e) || protegido(e, alvo, prot)) return;
                        e.remove();
                        total.incrementAndGet();
                        porTipo.merge(e.getType().getKey().getKey(), 1, Integer::sum);
                    } finally {
                        umaMenos.run();
                    }
                }, umaMenos);
                if (t == null) umaMenos.run();
            }
        }
        umaMenos.run();
    }

    private void relatar(Ctx c, Alvo alvo, List<World> mundos, Location centro, double raio, int total, Map<String, Integer> porTipo) {
        String lugar = br.com.cpessencial.core.Texto.limpo(centro != null
                ? bruto("entidades-lugar-raio").replace("{raio}", formatar(raio))
                : mundos.size() == 1 ? bruto("entidades-lugar-mundo").replace("{mundo}", mundos.getFirst().getName())
                : bruto("entidades-lugar-todos"));
        if (total == 0) {
            c.msg("entidades-nada", "tipo", exibicao(alvo), "lugar", lugar);
            return;
        }
        c.msg("entidades-removidas", "quantidade", total, "tipo", exibicao(alvo), "lugar", lugar, "detalhes", detalhes(porTipo));
        if (conf().getBoolean("registrar-no-console", true)) {
            plugin.getLogger().info(c.sender.getName() + " removeu " + total + " entidade(s) (" + alvo.nome() + ") " + lugar + ": " + detalhes(porTipo));
        }
    }

    /** Converte o que foi digitado em um tipo: categoria (mobs, itens...) ou um tipo do Minecraft (zombie...). */
    private Alvo alvo(String pedido) {
        String cat = APELIDOS.getOrDefault(pedido, pedido);
        Predicate<Entity> mob = e -> e instanceof Mob;
        return switch (cat) {
            case "mobs" -> new Alvo("mobs", mob, true);
            case "hostis" -> new Alvo("hostis", e -> e instanceof Mob && e instanceof Enemy, true);
            case "passivos" -> new Alvo("passivos", e -> e instanceof Mob && !(e instanceof Enemy), true);
            case "domesticados" -> new Alvo("domesticados", e -> e instanceof Tameable t && t.isTamed(), true);
            case "nomeados" -> new Alvo("nomeados", e -> e instanceof Mob && e.customName() != null, true);
            case "itens" -> new Alvo("itens", e -> e instanceof Item, true);
            case "xp" -> new Alvo("xp", e -> e instanceof ExperienceOrb, true);
            case "flechas" -> new Alvo("flechas", e -> e instanceof AbstractArrow, true);
            case "barcos" -> new Alvo("barcos", e -> e instanceof Boat, true);
            case "carrinhos" -> new Alvo("carrinhos", e -> e instanceof Minecart, true);
            case "tudo" -> new Alvo("tudo",
                    e -> e instanceof Mob || e instanceof Item || e instanceof ExperienceOrb || e instanceof AbstractArrow, true);
            default -> {
                EntityType t = tipo(pedido);
                if (t == null) yield null;
                yield new Alvo(t.getKey().getKey(), e -> e.getType() == t, false);
            }
        };
    }

    private static EntityType tipo(String nome) {
        String n = nome.replace("minecraft:", "");
        for (EntityType t : EntityType.values()) {
            if (t == EntityType.PLAYER || t == EntityType.UNKNOWN) continue;
            if (t.getKey().getKey().equalsIgnoreCase(n) || t.name().equalsIgnoreCase(n)) return t;
        }
        return null;
    }

    /**
     * Proteções do arquivo entidades.yml. Pedir a própria categoria (domesticados, nomeados) ignora a
     * proteção dela; os tipos de "tipos-protegidos" só saem quando pedidos pelo nome (ex.: /remover villager).
     */
    /** As proteções do entidades.yml, lidas uma vez por comando (e não uma vez por entidade). */
    private record Protecao(boolean domesticados, boolean comNome, boolean corda, boolean montado, java.util.Set<EntityType> tipos) {}

    private Protecao protecao() {
        java.util.Set<EntityType> tipos = java.util.EnumSet.noneOf(EntityType.class);
        for (String s : conf().getStringList("tipos-protegidos")) {
            EntityType t = tipo(s.trim());
            if (t != null) tipos.add(t);
        }
        return new Protecao(conf().getBoolean("proteger.domesticados", true), conf().getBoolean("proteger.com-nome", true),
                conf().getBoolean("proteger.presos-na-corda", true), conf().getBoolean("proteger.com-alguem-montado", true), tipos);
    }

    private boolean protegido(Entity e, Alvo alvo, Protecao p) {
        boolean pediuDomesticados = alvo.nome().equals("domesticados");
        boolean pediuNomeados = alvo.nome().equals("nomeados");
        if (!pediuDomesticados && p.domesticados() && e instanceof Tameable t && t.isTamed()) return true;
        if (!pediuNomeados && p.comNome() && e instanceof Mob && e.customName() != null) return true;
        if (p.corda() && e instanceof Mob m && m.isLeashed()) return true;
        if (p.montado()) {
            for (Entity q : e.getPassengers()) if (q instanceof Player) return true;
        }
        return alvo.categoria() && p.tipos().contains(e.getType());
    }

    private static String detalhes(Map<String, Integer> porTipo) {
        List<String> l = new ArrayList<>();
        porTipo.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
                .forEach(e -> l.add(e.getValue() + " " + e.getKey()));
        if (porTipo.size() > 8) l.add("…");
        return String.join(", ", l);
    }

    private static String formatar(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }
}
