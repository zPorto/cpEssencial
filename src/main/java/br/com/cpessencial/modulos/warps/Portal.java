package br.com.cpessencial.modulos.warps;

import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Um portal de warp: um retângulo vertical (como o portal do Nether) preenchido com a textura
 * do Nether ou com água parada. Guarda só o miolo (x1..x2, y1..y2, z1..z2); a moldura é calculada.
 */
final class Portal {

    enum Tipo {
        NETHER, AGUA;

        static Tipo ler(String s) {
            if (s == null) return null;
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "nether", "roxo", "portal" -> NETHER;
                case "agua", "água", "water" -> AGUA;
                default -> null;
            };
        }

        String nome() {
            return this == NETHER ? "nether" : "agua";
        }
    }

    /** Posição de bloco usada como chave nos mapas (rápida de comparar). */
    record Pos(UUID mundo, int x, int y, int z) {
        static Pos de(Block b) {
            return new Pos(b.getWorld().getUID(), b.getX(), b.getY(), b.getZ());
        }
    }

    final String id;
    /** Warp de destino, ou null se o portal executa um comando de teleporte. */
    String warp;
    /**
     * Comando de teleporte executado por quem entra (ex.: "rtp"), ou null se o portal leva a uma warp.
     * Pode ser o nome de um destino de portal-comandos.destinos ou o próprio comando.
     */
    String comando;
    final Tipo tipo;
    final String mundo;
    final Axis eixo; // X = o portal se estende no eixo X (z fixo); Z = se estende no eixo Z (x fixo)
    final int x1, y1, z1, x2, y2, z2;

    Portal(String id, String warp, Tipo tipo, String mundo, Axis eixo, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.id = id;
        this.warp = warp;
        this.tipo = tipo;
        this.mundo = mundo;
        this.eixo = eixo;
        this.x1 = Math.min(x1, x2);
        this.y1 = Math.min(y1, y2);
        this.z1 = Math.min(z1, z2);
        this.x2 = Math.max(x1, x2);
        this.y2 = Math.max(y1, y2);
        this.z2 = Math.max(z1, z2);
    }

    World world() {
        return Bukkit.getWorld(mundo);
    }

    int largura() {
        return eixo == Axis.X ? x2 - x1 + 1 : z2 - z1 + 1;
    }

    int altura() {
        return y2 - y1 + 1;
    }

    /** Blocos do miolo (onde fica a textura/água). */
    List<Block> miolo(World w) {
        List<Block> l = new ArrayList<>();
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) l.add(w.getBlockAt(x, y, z));
        return l;
    }

    /** Blocos da moldura, sem os 4 cantos (como no portal do Nether, os cantos são opcionais). */
    List<Block> moldura(World w) {
        List<Block> l = new ArrayList<>();
        for (int y = y1; y <= y2; y++) {
            l.add(lateral(w, -1, y));
            l.add(lateral(w, +1, y));
        }
        for (int i = 0; i < largura(); i++) {
            l.add(ao(w, i, y1 - 1));
            l.add(ao(w, i, y2 + 1));
        }
        return l;
    }

    /** Coluna da moldura à esquerda (lado = -1) ou à direita (lado = +1) do miolo. */
    private Block lateral(World w, int lado, int y) {
        if (eixo == Axis.X) return w.getBlockAt(lado < 0 ? x1 - 1 : x2 + 1, y, z1);
        return w.getBlockAt(x1, y, lado < 0 ? z1 - 1 : z2 + 1);
    }

    /** Bloco na posição i (0..largura-1) ao longo do portal, na altura y. */
    private Block ao(World w, int i, int y) {
        return eixo == Axis.X ? w.getBlockAt(x1 + i, y, z1) : w.getBlockAt(x1, y, z1 + i);
    }

    /** Bloco que preenche o miolo. */
    BlockData preenchimento() {
        if (tipo == Tipo.AGUA) return Material.WATER.createBlockData();
        return Material.NETHER_PORTAL.createBlockData(d -> ((Orientable) d).setAxis(eixo));
    }

    /** Coloca a textura/água no miolo sem disparar física (senão o Minecraft desfaz). */
    void preencher(World w) {
        BlockData dados = preenchimento();
        for (Block b : miolo(w)) b.setBlockData(dados, false);
    }

    void esvaziar(World w) {
        for (Block b : miolo(w)) {
            if (b.getType() == Material.NETHER_PORTAL || b.getType() == Material.WATER) b.setType(Material.AIR, false);
        }
    }

    // ------------------------------------------------------------------ dados

    boolean ehComando() {
        return comando != null;
    }

    void salvar(ConfigurationSection s) {
        if (comando != null) s.set("comando", comando);
        else s.set("warp", warp);
        s.set("tipo", tipo.nome());
        s.set("mundo", mundo);
        s.set("eixo", eixo.name());
        s.set("de", List.of(x1, y1, z1));
        s.set("ate", List.of(x2, y2, z2));
    }

    static Portal carregar(String id, ConfigurationSection s) {
        List<Integer> de = s.getIntegerList("de");
        List<Integer> ate = s.getIntegerList("ate");
        Tipo tipo = Tipo.ler(s.getString("tipo"));
        String warp = s.getString("warp");
        String comando = s.getString("comando");
        if (de.size() != 3 || ate.size() != 3 || tipo == null || (warp == null && comando == null)) return null;
        Axis eixo = "Z".equalsIgnoreCase(s.getString("eixo")) ? Axis.Z : Axis.X;
        Portal p = new Portal(id, comando != null ? null : warp, tipo, s.getString("mundo", "world"), eixo,
                de.get(0), de.get(1), de.get(2), ate.get(0), ate.get(1), ate.get(2));
        p.comando = comando;
        return p;
    }
}
