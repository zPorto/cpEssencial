package br.com.cpessencial.modulos.tempo;

import br.com.cpessencial.CpEssencial;
import br.com.cpessencial.core.Ctx;
import br.com.cpessencial.core.Falha;
import br.com.cpessencial.core.Modulo;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Tempo;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Comandos simples de horário (/dia, /noite, /tempo) e clima (/sol, /chuva, /tempestade, /clima). */
public final class TempoModulo extends Modulo {

    public TempoModulo(CpEssencial plugin) {
        super(plugin, "tempo", "Tempo e Clima");
    }

    @Override
    protected void registrarComandos() {
        comando("dia", Permissoes.TEMPO_HORARIO, "[mundo|todos]", c -> definirHorario(c, "dia", 0), "dia", "day")
                .descricao("Muda para o dia").sugestoes(c -> c.digitando() == 0 ? mundosETodos(c) : List.of());
        comando("noite", Permissoes.TEMPO_HORARIO, "[mundo|todos]", c -> definirHorario(c, "noite", 0), "noite", "night")
                .descricao("Muda para a noite").sugestoes(c -> c.digitando() == 0 ? mundosETodos(c) : List.of());

        comando("tempo", Permissoes.TEMPO_HORARIO, "<período|HH:MM|ticks|congelar|descongelar> [mundo|todos]", c -> {
            String a = c.argObrigatorio(0).toLowerCase(Locale.ROOT);
            if (a.equals("congelar") || a.equals("descongelar")) {
                c.permissao(Permissoes.TEMPO_CONGELAR);
                boolean congelar = a.equals("congelar");
                List<World> mundos = mundosAlvo(c, 1);
                for (World w : mundos) w.setGameRule(GameRules.ADVANCE_TIME, !congelar);
                c.msg(congelar ? "tempo-congelado" : "tempo-descongelado", "mundo", nomes(mundos));
                return;
            }
            definirHorario(c, a, 1);
        }, "tempo", "horario").descricao("Define o horário do mundo")
                .parte(null, "<período|HH:MM|ticks> [mundo|todos]", "Define o horário do mundo")
                .parte(Permissoes.TEMPO_CONGELAR, "<congelar|descongelar> [mundo|todos]", "Para ou volta a passagem do tempo").sugestoes(c -> {
            if (c.digitando() == 0) {
                List<String> l = new ArrayList<>(periodos().getKeys(false));
                if (c.tem(Permissoes.TEMPO_CONGELAR)) {
                    l.add("congelar");
                    l.add("descongelar");
                }
                return l;
            }
            return c.digitando() == 1 ? mundosETodos(c) : List.of();
        });

        comando("sol", Permissoes.TEMPO_CLIMA, "[duração] [mundo|todos]", c -> definirClima(c, "sol", 0), "sol", "sun")
                .descricao("Deixa o céu limpo").sugestoes(this::sugerirClimaAtalho);
        comando("chuva", Permissoes.TEMPO_CLIMA, "[duração] [mundo|todos]", c -> definirClima(c, "chuva", 0), "chuva", "rain")
                .descricao("Faz chover").sugestoes(this::sugerirClimaAtalho);
        comando("tempestade", Permissoes.TEMPO_CLIMA, "[duração] [mundo|todos]", c -> definirClima(c, "tempestade", 0), "tempestade", "storm")
                .descricao("Faz uma tempestade com raios").sugestoes(this::sugerirClimaAtalho);

        comando("clima", Permissoes.TEMPO_CLIMA, "<sol|chuva|tempestade> [duração] [mundo|todos]",
                c -> definirClima(c, c.argObrigatorio(0).toLowerCase(Locale.ROOT), 1), "clima", "weather")
                .descricao("Define o clima do mundo").sugestoes(c -> switch (c.digitando()) {
                    case 0 -> List.of("sol", "chuva", "tempestade");
                    case 1 -> List.of("10m", "30m", "1h");
                    case 2 -> mundosETodos(c);
                    default -> List.of();
                });
    }

    // ------------------------------------------------------------------ horário

    private ConfigurationSection periodos() {
        ConfigurationSection s = conf().getConfigurationSection("periodos");
        return s != null ? s : conf().createSection("periodos");
    }

    private void definirHorario(Ctx c, String valor, int argMundo) {
        long ticks;
        String nome = valor;
        if (periodos().contains(valor)) {
            ticks = periodos().getLong(valor);
        } else if (valor.matches("\\d{1,2}:\\d{2}")) {
            String[] p = valor.split(":");
            int h = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
            if (h > 23 || m > 59) throw Falha.msg("tempo-invalido", "valor", valor);
            // No Minecraft, 0 ticks = 06:00
            ticks = Math.floorMod((h * 1000L) - 6000L + (m * 1000L / 60L), 24000L);
        } else if (valor.matches("\\d+")) {
            ticks = Long.parseLong(valor) % 24000L;
        } else {
            throw Falha.msg("tempo-invalido", "valor", valor);
        }
        List<World> mundos = mundosAlvo(c, argMundo);
        for (World w : mundos) w.setTime(ticks);
        c.msg("tempo-definido", "periodo", nome, "hora", relogio(ticks), "mundo", nomes(mundos));
    }

    /** Converte ticks do Minecraft para HH:MM. */
    private static String relogio(long ticks) {
        long t = (ticks + 6000) % 24000;
        return String.format("%02d:%02d", t / 1000, (t % 1000) * 60 / 1000);
    }

    // ------------------------------------------------------------------ clima

    private void definirClima(Ctx c, String tipo, int inicio) {
        if (!List.of("sol", "chuva", "tempestade").contains(tipo)) throw Falha.msg("clima-invalido", "valor", tipo);

        // argumentos opcionais em qualquer ordem: duração e/ou mundo
        Duration duracao = null;
        int argMundo = -1;
        for (int i = inicio; i < c.n(); i++) {
            Duration d = Tempo.ler(c.arg(i));
            if (d != null && duracao == null) duracao = d;
            else argMundo = i;
        }
        int ticks = duracao != null ? (int) Math.min(Integer.MAX_VALUE, duracao.toSeconds() * 20) : conf().getInt("clima.duracao-padrao-segundos", 0) * 20;

        List<World> mundos = argMundo >= 0 ? mundosAlvo(c, argMundo) : mundosAlvo(c, c.n());
        for (World w : mundos) {
            switch (tipo) {
                case "sol" -> {
                    w.setStorm(false);
                    w.setThundering(false);
                    if (ticks > 0) w.setClearWeatherDuration(ticks);
                }
                case "chuva" -> {
                    w.setStorm(true);
                    w.setThundering(false);
                    if (ticks > 0) w.setWeatherDuration(ticks);
                }
                default -> {
                    w.setStorm(true);
                    w.setThundering(true);
                    if (ticks > 0) {
                        w.setWeatherDuration(ticks);
                        w.setThunderDuration(ticks);
                    }
                }
            }
        }
        String dur = ticks > 0 ? Tempo.formatar(ticks / 20) : bruto("duracao-natural");
        c.msg("clima-" + tipo, "mundo", nomes(mundos), "duracao", dur);
    }

    private List<String> sugerirClimaAtalho(Ctx c) {
        return switch (c.digitando()) {
            case 0 -> {
                List<String> l = new ArrayList<>(List.of("10m", "30m", "1h"));
                l.addAll(mundosETodos(c));
                yield l;
            }
            case 1 -> mundosETodos(c);
            default -> List.of();
        };
    }

    // ------------------------------------------------------------------ mundos

    /** Mundo(s) que serão afetados: argumento informado, "todos", ou o mundo atual (console = todos). */
    private List<World> mundosAlvo(Ctx c, int i) {
        String a = c.arg(i);
        if (a != null) {
            if (a.equalsIgnoreCase("todos")) return mundosNormais();
            return List.of(c.mundo(i));
        }
        if (c.sender instanceof Player p && !conf().getString("aplicar-em", "mundo-atual").equalsIgnoreCase("todos")) {
            return List.of(p.getWorld());
        }
        return mundosNormais();
    }

    private static List<World> mundosNormais() {
        List<World> l = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) if (w.getEnvironment() == World.Environment.NORMAL) l.add(w);
        return l.isEmpty() ? Bukkit.getWorlds() : l;
    }

    private static String nomes(List<World> mundos) {
        return String.join(", ", mundos.stream().map(World::getName).toList());
    }

    private static List<String> mundosETodos(Ctx c) {
        List<String> l = new ArrayList<>(c.mundos());
        l.add("todos");
        return l;
    }
}
