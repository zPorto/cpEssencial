package br.com.cpessencial.modulos.warps;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/** Uma warp salva em dados/warps.yml. */
public final class Warp {

    String nome;           // identificador (minúsculo, usado nos comandos)
    String exibicao;       // nome bonito mostrado no menu/mensagens (aceita cores)
    Material icone;
    List<String> descricao = new ArrayList<>();
    boolean privada;       // exige cpessencial.warps.warp.<nome>
    String mundo;
    double x, y, z;
    float yaw, pitch;
    String criador = "";
    long criadaEm;

    Warp(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    public String exibicao() {
        return exibicao;
    }

    public Location local() {
        World w = Bukkit.getWorld(mundo);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }

    void definirLocal(Location l) {
        mundo = l.getWorld().getName();
        x = l.getX();
        y = l.getY();
        z = l.getZ();
        yaw = l.getYaw();
        pitch = l.getPitch();
    }

    void salvar(ConfigurationSection s) {
        s.set("nome", exibicao);
        s.set("icone", icone.name());
        s.set("descricao", descricao);
        s.set("privada", privada);
        s.set("mundo", mundo);
        s.set("x", x);
        s.set("y", y);
        s.set("z", z);
        s.set("yaw", (double) yaw);
        s.set("pitch", (double) pitch);
        s.set("criador", criador);
        s.set("criada-em", criadaEm);
    }

    static Warp carregar(String nome, ConfigurationSection s) {
        Warp w = new Warp(nome);
        w.exibicao = s.getString("nome", nome);
        Material m = Material.matchMaterial(s.getString("icone", "ENDER_PEARL"));
        w.icone = m != null && m.isItem() ? m : Material.ENDER_PEARL;
        w.descricao = new ArrayList<>(s.getStringList("descricao"));
        w.privada = s.getBoolean("privada", false);
        w.mundo = s.getString("mundo", "world");
        w.x = s.getDouble("x");
        w.y = s.getDouble("y");
        w.z = s.getDouble("z");
        w.yaw = (float) s.getDouble("yaw");
        w.pitch = (float) s.getDouble("pitch");
        w.criador = s.getString("criador", "");
        w.criadaEm = s.getLong("criada-em");
        return w;
    }
}
