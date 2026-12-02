package br.com.cpessencial.modulos.eventos;

import br.com.cpessencial.core.Comando;
import br.com.cpessencial.core.Compat;
import br.com.cpessencial.core.Permissoes;
import br.com.cpessencial.core.Texto;
import br.com.cpessencial.modulos.teleporte.TeleporteModulo;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mensagens de morte (parte do módulo Entrada e Saída): uma mensagem por causa de morte, com variações
 * sorteadas, mensagens próprias por mob, a arma do assassino (passe o mouse para ver o item), quem vê
 * (todos, mundo, raio, envolvidos), a mensagem na tela de morte, o local da morte em privado com botão
 * de /voltar e sequências de abates em PvP.
 * Opções em modulos/eventos.yml > configuracoes.mortes; textos em idiomas/&lt;idioma&gt;.yml >
 * opcoes.eventos.mortes (escrever no .yml do módulo vale no lugar do idioma).
 */
final class MensagensDeMorte {

    /** Tipo de dano do Minecraft -> causa usada nas mensagens (mortes.mensagens.&lt;causa&gt;). */
    static final Map<String, String> CAUSAS = Map.ofEntries(
            Map.entry("fall", "queda"), Map.entry("ender_pearl", "queda"),
            Map.entry("falling_anvil", "esmagado"), Map.entry("falling_block", "esmagado"), Map.entry("falling_stalactite", "esmagado"),
            Map.entry("lava", "lava"),
            Map.entry("in_fire", "fogo"), Map.entry("on_fire", "fogo"), Map.entry("campfire", "fogo"), Map.entry("sulfur_cube_hot", "fogo"),
            Map.entry("hot_floor", "magma"),
            Map.entry("drown", "afogamento"), Map.entry("dry_out", "afogamento"),
            Map.entry("explosion", "explosao"), Map.entry("player_explosion", "explosao"), Map.entry("bad_respawn_point", "explosao"),
            Map.entry("fireworks", "explosao"), Map.entry("fireball", "explosao"), Map.entry("unattributed_fireball", "explosao"),
            Map.entry("wind_charge", "explosao"),
            Map.entry("out_of_world", "void"), Map.entry("outside_border", "borda"),
            Map.entry("starve", "fome"),
            Map.entry("in_wall", "sufocamento"), Map.entry("cramming", "sufocamento"),
            Map.entry("lightning_bolt", "raio"),
            Map.entry("magic", "magia"), Map.entry("indirect_magic", "magia"), Map.entry("dragon_breath", "magia"), Map.entry("sonic_boom", "magia"),
            Map.entry("wither", "wither"), Map.entry("wither_skull", "wither"),
            Map.entry("cactus", "espinhos"), Map.entry("sweet_berry_bush", "espinhos"), Map.entry("stalagmite", "espinhos"), Map.entry("thorns", "espinhos"),
            Map.entry("freeze", "congelamento"),
            Map.entry("fly_into_wall", "elytra"),
            Map.entry("generic_kill", "comando"));

    /** Ordem das causas na prévia (/msgeventos testar mortes). */
    private static final List<String> ORDEM = List.of("jogador", "jogador-sem-arma", "mob", "queda", "esmagado", "lava", "fogo",
            "magma", "afogamento", "explosao", "void", "borda", "fome", "sufocamento", "raio", "magia", "wither", "espinhos",
            "congelamento", "elytra", "comando", "generica");

    private final EventosModulo mod;
    /** Abates seguidos de cada jogador (zera quando ele morre). */
    private final Map<UUID, Integer> sequencias = new HashMap<>();

    MensagensDeMorte(EventosModulo mod) {
        this.mod = mod;
    }

    private ConfigurationSection conf() {
        ConfigurationSection s = mod.conf().getConfigurationSection("mortes");
        return s != null ? s : mod.conf().createSection("mortes");
    }

    boolean ligado() {
        return conf().getBoolean("ativado", true);
    }

    /** Variações de uma causa (lista, ou um texto só). Vazio se não houver. */
    private List<String> variacoes(String caminho) {
        ConfigurationSection c = conf();
        if (c.isList(caminho)) return c.getStringList(caminho);
        String s = c.getString(caminho);
        return s == null || s.isEmpty() ? List.of() : List.of(s);
    }

    private static String sortear(List<String> l) {
        return l.get(ThreadLocalRandom.current().nextInt(l.size()));
    }

    // ------------------------------------------------------------------ morte

    void aoMorrer(PlayerDeathEvent e) {
        if (!ligado()) return;
        Player vitima = e.getPlayer();
        DamageSource fonte = e.getDamageSource();
        Entity causador = fonte.getCausingEntity();
        Player assassino = causador instanceof Player p && p != vitima ? p : null;
        if (assassino == null && vitima.getKiller() != null && vitima.getKiller() != vitima) assassino = vitima.getKiller();

        // qual mensagem
        String causa;
        List<String> opcoes = List.of();
        Component quem = null;
        Component arma = null;
        if (assassino != null) {
            ItemStack mao = assassino.getInventory().getItemInMainHand();
            boolean temArma = mao.getType() != Material.AIR;
            if (temArma) arma = mao.displayName(); // com o item ao passar o mouse
            causa = temArma ? "jogador" : "jogador-sem-arma";
            quem = assassino.displayName();
        } else if (causador instanceof LivingEntity mob && causador != vitima) {
            quem = nomeDoMob(mob);
            causa = "mob";
            opcoes = variacoes("mensagens.mobs." + mob.getType().getKey().getKey());
        } else {
            causa = CAUSAS.getOrDefault(fonte.getDamageType().getKey().getKey(), "generica");
        }
        if (opcoes.isEmpty()) opcoes = variacoes("mensagens." + causa);
        if (opcoes.isEmpty() && causa.equals("jogador-sem-arma")) opcoes = variacoes("mensagens.jogador");
        if (opcoes.isEmpty()) opcoes = variacoes("mensagens.generica");

        // sequências de abates (PvP)
        int seqAntiga = sequencias.getOrDefault(vitima.getUniqueId(), 0);
        sequencias.remove(vitima.getUniqueId());
        int seq = 0;
        if (assassino != null) seq = sequencias.merge(assassino.getUniqueId(), 1, Integer::sum);

        e.deathMessage(null); // a nossa substitui a do Minecraft
        if (opcoes.isEmpty()) return;
        Component msg = montar(sortear(opcoes), vitima, quem, arma, vitima.getLocation(), seq);

        boolean silencioso = vitima.hasPermission(Permissoes.EVENTOS_SILENCIOSO);
        if (!silencioso) {
            enviar(msg, vitima, assassino);
            var gancho = br.com.cpessencial.core.Modulo.aoMorrer; // ex.: o módulo Discord recebe a mesma mensagem
            if (gancho != null) gancho.accept(vitima, msg);
        }
        if (conf().getBoolean("mostrar-na-tela-de-morte", true)) Compat.telaDeMorte(e, msg);
        localDaMorte(vitima);

        if (assassino != null && !silencioso) {
            List<Integer> marcos = conf().getIntegerList("sequencia.anunciar-em");
            if (conf().getBoolean("sequencia.ativado", true) && marcos.contains(seq)) {
                List<String> t = variacoes("mensagens.sequencia");
                if (!t.isEmpty()) enviar(montar(sortear(t), vitima, assassino.displayName(), arma, vitima.getLocation(), seq), vitima, assassino);
            }
            int minimo = marcos.isEmpty() ? Integer.MAX_VALUE : marcos.stream().min(Integer::compare).get();
            if (conf().getBoolean("sequencia.ativado", true) && seqAntiga >= minimo) {
                List<String> t = variacoes("mensagens.sequencia-encerrada");
                if (!t.isEmpty()) enviar(montar(sortear(t), vitima, assassino.displayName(), arma, vitima.getLocation(), seqAntiga), vitima, assassino);
            }
            String som = conf().getString("som-para-quem-matou", "");
            if (som != null && !som.isBlank()) assassino.playSound(assassino.getLocation(), som, 1f, 1f);
        }
    }

    void saiu(UUID jogador) {
        if (conf().getBoolean("sequencia.zerar-ao-sair", true)) sequencias.remove(jogador);
    }

    /** Nome do mob: o nome dado a ele (etiqueta), ou o nome do tipo no idioma de quem lê. */
    private static Component nomeDoMob(LivingEntity mob) {
        Component nome = mob.customName();
        return nome != null ? nome : Component.translatable(mob.getType().translationKey());
    }

    /**
     * Texto da mensagem com as variáveis. {jogador}, {assassino}, {mob} e {arma} entram como componentes:
     * o apelido colorido (/nick), o nome do mob no idioma de cada jogador e a arma com o item ao passar o mouse.
     */
    private Component montar(String modelo, Player vitima, Component quem, Component arma, Location l, int seq) {
        Component c = Texto.componente(modelo, "mundo", l.getWorld() == null ? "?" : l.getWorld().getName(),
                "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ(), "sequencia", seq);
        Component semNome = Component.text("?");
        c = trocar(c, "{jogador}", vitima.displayName());
        c = trocar(c, "{assassino}", quem != null ? quem : semNome);
        c = trocar(c, "{mob}", quem != null ? quem : semNome);
        c = trocar(c, "{arma}", arma != null ? arma : Texto.componente(mod.bruto("es-morte-sem-arma")));
        return c;
    }

    private static Component trocar(Component c, String marcador, Component valor) {
        return c.replaceText(b -> b.matchLiteral(marcador).replacement(valor));
    }

    /** Quem recebe a mensagem (mortes.quem-ve) e o console. */
    private void enviar(Component msg, Player vitima, Player assassino) {
        String modo = conf().getString("quem-ve", "todos");
        double raio = conf().getDouble("raio", 100);
        List<Player> alvos = new ArrayList<>();
        switch (modo == null ? "todos" : modo) {
            case "ninguem" -> { }
            case "envolvidos" -> {
                alvos.add(vitima);
                if (assassino != null) alvos.add(assassino);
            }
            case "mundo" -> alvos.addAll(vitima.getWorld().getPlayers());
            case "raio" -> {
                for (Player p : vitima.getWorld().getPlayers()) {
                    if (p.getLocation().distanceSquared(vitima.getLocation()) <= raio * raio) alvos.add(p);
                }
            }
            default -> alvos.addAll(Bukkit.getOnlinePlayers());
        }
        for (Player p : alvos) p.sendMessage(msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    /** Mensagem só para quem morreu: onde foi, com botão de /voltar (se ele puder usar). */
    private void localDaMorte(Player vitima) {
        if (!conf().getBoolean("local-da-morte", true)) return;
        String modelo = conf().getString("mensagens.local", "");
        if (modelo == null || modelo.isEmpty()) return;
        Location l = vitima.getLocation();
        vitima.sendMessage(Texto.componente(modelo, "mundo", l.getWorld() == null ? "?" : l.getWorld().getName(),
                "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ(), "voltar", botaoVoltar(vitima)));
    }

    /** Botão [voltar] que roda o /voltar (com o nome configurado), ou nada se o jogador não puder voltar. */
    private Texto.Formatado botaoVoltar(Player p) {
        TeleporteModulo tp = mod.plugin().modulo(TeleporteModulo.class);
        if (tp == null || !tp.ativo() || !p.hasPermission(Permissoes.VOLTAR) || !p.hasPermission(Permissoes.VOLTAR_MORTE)) return Texto.fmt("");
        for (Comando c : tp.comandos()) {
            if (!c.id().equals("voltar")) continue;
            List<String> nomes = tp.apelidos(c);
            if (nomes.isEmpty()) return Texto.fmt("");
            String botao = conf().getString("mensagens.botao-voltar", "");
            return Texto.fmt(botao == null ? "" : botao.replace("{comando}", "/" + nomes.getFirst()));
        }
        return Texto.fmt("");
    }

    // ------------------------------------------------------------------ prévia

    /** /msgeventos testar mortes: uma variação de cada causa, com você como vítima e assassino. */
    void previa(Player p) {
        mod.separador(p);
        mod.msg(p, "es-mortes-previa");
        ItemStack mao = p.getInventory().getItemInMainHand();
        Component arma = mao.getType() == Material.AIR ? null : mao.displayName();
        Component zumbi = Component.translatable(EntityType.ZOMBIE.translationKey());
        for (String causa : ORDEM) {
            List<String> v = variacoes("mensagens." + causa);
            if (v.isEmpty()) continue;
            Component quem = causa.startsWith("jogador") ? p.displayName() : causa.equals("mob") ? zumbi : null;
            p.sendMessage(Texto.componente(mod.bruto("es-mortes-previa-linha"), "causa", causa, "variacoes", v.size())
                    .append(montar(v.getFirst(), p, quem, arma, p.getLocation(), 3)));
        }
        ConfigurationSection mobs = conf().getConfigurationSection("mensagens.mobs");
        if (mobs != null && !mobs.getKeys(false).isEmpty()) {
            mod.msg(p, "es-mortes-previa-mobs", "mobs", String.join(", ", mobs.getKeys(false)));
        }
        mod.separador(p);
    }
}
