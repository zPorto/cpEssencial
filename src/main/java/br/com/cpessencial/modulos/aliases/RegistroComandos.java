package br.com.cpessencial.modulos.aliases;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Lê o que já está registrado no servidor para descobrir, para cada nome de comando:
 * <ul>
 *   <li>quem é o dono (Minecraft, Paper, Bukkit, commands.yml ou qual plugin);</li>
 *   <li>se ele é um alias nativo de outro comando (ex.: /tp é alias de /teleport no Minecraft).</li>
 * </ul>
 * Fontes: o mapa de comandos do Bukkit (nomes "dono:comando" e aliases declarados) e a árvore
 * Brigadier do servidor (redirecionamentos, como os aliases do próprio Minecraft).
 */
final class RegistroComandos {

    /** O que se sabe sobre um nome de comando. aliasDe = comando principal, se for um alias. */
    record Info(String nome, Set<String> donos, String aliasDe) {}

    private CommandDispatcher<CommandSourceStack> dispatcher;
    private Map<String, Info> cache;

    /** Guardado no registro de comandos (é o único momento em que o Paper entrega a árvore). */
    void definirDispatcher(CommandDispatcher<CommandSourceStack> d) {
        this.dispatcher = d;
        this.cache = null;
    }

    void invalidar() {
        cache = null;
    }

    Info info(String nome) {
        return analisar().get(nome.toLowerCase(Locale.ROOT));
    }

    /** Comando principal (resolve aliases nativos: "tp" -> "teleport"). */
    String principal(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        for (int i = 0; i < 5; i++) { // segue cadeias curtas de aliases
            Info info = analisar().get(n);
            if (info == null || info.aliasDe() == null || info.aliasDe().equals(n)) return n;
            n = info.aliasDe();
        }
        return n;
    }

    /** Todos os nomes que levam ao mesmo comando principal (o próprio nome + aliases nativos). */
    List<String> nomesDe(String comando) {
        String p = principal(comando);
        List<String> l = new ArrayList<>();
        for (Info i : analisar().values()) {
            if (i.nome().equals(p) || p.equals(i.aliasDe())) l.add(i.nome());
        }
        l.sort((a, b) -> a.equals(p) ? -1 : b.equals(p) ? 1 : a.compareTo(b));
        return l;
    }

    Map<String, Info> analisar() {
        if (cache != null) return cache;
        Map<String, Set<String>> donos = new HashMap<>();
        Map<String, String> aliasDe = new HashMap<>();
        Set<String> nomes = new TreeSet<>();

        // 1) mapa de comandos do Bukkit: "minecraft:gamemode", "outroplugin:gm", "gm"...
        for (Map.Entry<String, Command> e : Bukkit.getCommandMap().getKnownCommands().entrySet()) {
            String chave = e.getKey().toLowerCase(Locale.ROOT);
            Command c = e.getValue();
            String base = chave;
            int dois = chave.indexOf(':');
            if (dois >= 0) {
                base = chave.substring(dois + 1);
                donos.computeIfAbsent(base, k -> new TreeSet<>()).add(nomeDono(chave.substring(0, dois)));
            }
            if (base.isEmpty()) continue;
            nomes.add(base);
            if (c == null) continue;
            if (c instanceof PluginIdentifiableCommand pic) {
                donos.computeIfAbsent(base, k -> new TreeSet<>()).add(pic.getPlugin().getName());
            }
            if (c.getClass().getSimpleName().contains("FormattedCommandAlias")) {
                donos.computeIfAbsent(base, k -> new TreeSet<>()).add("commands.yml (Bukkit)");
            }
            String principal = c.getName() == null ? "" : c.getName().toLowerCase(Locale.ROOT);
            if (!principal.isEmpty() && !principal.equals(base) && dois < 0) aliasDe.putIfAbsent(base, principal);
            for (String a : c.getAliases()) {
                String al = a.toLowerCase(Locale.ROOT);
                if (!al.equals(principal)) aliasDe.putIfAbsent(al, principal);
            }
        }

        // 2) árvore Brigadier: pega os redirecionamentos (aliases do Minecraft e de plugins Brigadier)
        if (dispatcher != null) {
            CommandNode<CommandSourceStack> raiz = dispatcher.getRoot();
            for (CommandNode<CommandSourceStack> n : raiz.getChildren()) {
                String nome = n.getName().toLowerCase(Locale.ROOT);
                String base = nome.contains(":") ? nome.substring(nome.indexOf(':') + 1) : nome;
                if (nome.contains(":")) donos.computeIfAbsent(base, k -> new TreeSet<>()).add(nomeDono(nome.substring(0, nome.indexOf(':'))));
                nomes.add(base);
                CommandNode<CommandSourceStack> alvo = n.getRedirect();
                if (alvo != null && alvo != raiz && alvo.getName() != null) {
                    String a = alvo.getName().toLowerCase(Locale.ROOT);
                    String aBase = a.contains(":") ? a.substring(a.indexOf(':') + 1) : a;
                    if (!aBase.equals(base)) aliasDe.putIfAbsent(base, aBase);
                }
            }
        }

        Map<String, Info> r = new HashMap<>();
        for (String n : nomes) {
            Set<String> d = donos.getOrDefault(n, new TreeSet<>());
            // alias sem dono conhecido herda o dono do comando principal
            if (d.isEmpty() && aliasDe.containsKey(n)) d = donos.getOrDefault(aliasDe.get(n), d);
            r.put(n, new Info(n, d, aliasDe.get(n)));
        }
        cache = r;
        return r;
    }

    /** "minecraft" -> "Minecraft", "outroplugin" -> "OutroPlugin" (nome real do plugin), etc. */
    private static String nomeDono(String ns) {
        return switch (ns) {
            case "minecraft" -> "Minecraft";
            case "bukkit" -> "Bukkit";
            case "paper" -> "Paper";
            case "spigot" -> "Spigot";
            default -> {
                for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
                    if (p.getName().equalsIgnoreCase(ns)) yield p.getName();
                }
                yield ns;
            }
        };
    }
}
