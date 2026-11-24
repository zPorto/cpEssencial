package br.com.cpessencial.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

/** Guarda e lê posições (mundo, x, y, z, yaw, pitch) nos arquivos .yml. */
public final class Locais {

    private Locais() {}

    public static void salvar(ConfigurationSection s, Location l) {
        s.set("mundo", l.getWorld().getName());
        s.set("x", arred(l.getX()));
        s.set("y", arred(l.getY()));
        s.set("z", arred(l.getZ()));
        s.set("yaw", arred(l.getYaw()));
        s.set("pitch", arred(l.getPitch()));
    }

    /** null se a seção não existir ou o mundo não estiver carregado. */
    public static Location ler(ConfigurationSection s) {
        if (s == null) return null;
        World w = Bukkit.getWorld(s.getString("mundo", ""));
        if (w == null) return null;
        return new Location(w, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    /** "world 120, 64, -30" */
    public static String texto(Location l) {
        if (l == null || l.getWorld() == null) return "?";
        return l.getWorld().getName() + " " + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ();
    }

    /** Texto a partir da seção, mesmo com o mundo descarregado. */
    public static String texto(ConfigurationSection s) {
        if (s == null) return "?";
        return s.getString("mundo", "?") + " " + (int) Math.floor(s.getDouble("x")) + ", " + (int) Math.floor(s.getDouble("y"))
                + ", " + (int) Math.floor(s.getDouble("z"));
    }

    private static double arred(double v) {
        return Math.round(v * 100) / 100.0;
    }

    public static String normalizar(String nome) {
        return nome.toLowerCase(Locale.ROOT);
    }
}
