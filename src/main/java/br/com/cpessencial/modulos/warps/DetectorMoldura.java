package br.com.cpessencial.modulos.warps;

import org.bukkit.Axis;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Descobre se o bloco clicado faz parte da moldura de um retângulo vertical (como o portal do Nether).
 * Só faz geometria: o que conta como "vazio" e como "bloco de moldura" vem de fora ({@link Regras}).
 */
final class DetectorMoldura {

    interface Regras {
        /** Espaço livre que pode virar portal (ar). */
        boolean vazio(Block b);

        /** Bloco aceito na moldura. */
        boolean molduraValida(Block b);

        /** Já é miolo de outro portal. */
        boolean emPortal(Block b);

        /** Já é moldura de outro portal. */
        boolean emMoldura(Block b);
    }

    /** Resultado: portal encontrado, ou a chave da mensagem de erro + placeholders extras. */
    record Deteccao(Portal portal, String erro, Object[] kv) {
        static Deteccao erro(String chave, Object... kv) {
            return new Deteccao(null, chave, kv);
        }
    }

    private static final BlockFace[] LADOS_X = {BlockFace.UP, BlockFace.DOWN, BlockFace.EAST, BlockFace.WEST};
    private static final BlockFace[] LADOS_Z = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH};

    private final int larguraMin, larguraMax, alturaMin, alturaMax;
    private final boolean exigirCantos;
    private final Regras regras;

    DetectorMoldura(int larguraMin, int larguraMax, int alturaMin, int alturaMax, boolean exigirCantos, Regras regras) {
        this.larguraMin = larguraMin;
        this.larguraMax = larguraMax;
        this.alturaMin = alturaMin;
        this.alturaMax = alturaMax;
        this.exigirCantos = exigirCantos;
        this.regras = regras;
    }

    /**
     * @param face face do bloco que o jogador clicou. Quem clica de frente na moldura acerta a face
     *             perpendicular ao portal, e isso diz em qual plano procurar (evita achar um "retângulo"
     *             atravessado quando a moldura está num corredor ou sala fechada).
     */
    Deteccao detectar(Block clicado, BlockFace face, String warp, Portal.Tipo tipo) {
        if (regras.emPortal(clicado)) return Deteccao.erro("portal-ja-existe");
        // a face diz qual plano tentar PRIMEIRO; o outro ainda é tentado (ex.: quem clica na face de
        // dentro da coluna lateral, em pé no vão da moldura). Topo/base: tenta os dois e fica com o menor.
        boolean compararAmbos = face != BlockFace.NORTH && face != BlockFace.SOUTH && face != BlockFace.EAST && face != BlockFace.WEST;
        List<Axis> eixos = face == BlockFace.EAST || face == BlockFace.WEST ? List.of(Axis.Z, Axis.X) : List.of(Axis.X, Axis.Z);

        Deteccao achado = null;
        Deteccao melhorErro = Deteccao.erro("portal-moldura-aberta");
        int prioridadeErro = 0;
        for (Axis eixo : eixos) {
            for (BlockFace f : eixo == Axis.X ? LADOS_X : LADOS_Z) {
                Block inicio = clicado.getRelative(f);
                if (!regras.vazio(inicio) || regras.emPortal(inicio)) continue;
                Deteccao d = tentar(inicio, eixo, warp, tipo);
                if (d.portal() != null) {
                    if (!compararAmbos) return d;
                    // os dois planos podem ser válidos: fica com o menor (o portal construído, não a sala)
                    if (achado == null || area(d.portal()) < area(achado.portal())) achado = d;
                    break;
                }
                int pr = switch (d.erro()) {
                    case "portal-moldura-incompleta" -> 4;
                    case "portal-tamanho" -> 3;
                    case "portal-nao-retangulo" -> 2;
                    default -> 1;
                };
                if (pr > prioridadeErro) {
                    melhorErro = d;
                    prioridadeErro = pr;
                }
            }
        }
        if (achado != null) return achado;
        if (prioridadeErro <= 1 && regras.emMoldura(clicado)) return Deteccao.erro("portal-ja-existe");
        return melhorErro;
    }

    private static int area(Portal p) {
        return p.largura() * p.altura();
    }

    /** Preenche o espaço vazio no plano (como um balde de tinta) e confere se é um retângulo emoldurado. */
    private Deteccao tentar(Block inicio, Axis eixo, String warp, Portal.Tipo tipo) {
        int limite = larguraMax * alturaMax;
        BlockFace[] lados = eixo == Axis.X ? LADOS_X : LADOS_Z;
        World w = inicio.getWorld();

        Set<Block> vistos = new HashSet<>();
        Deque<Block> fila = new ArrayDeque<>();
        vistos.add(inicio);
        fila.add(inicio);
        int minX = inicio.getX(), maxX = minX, minY = inicio.getY(), maxY = minY, minZ = inicio.getZ(), maxZ = minZ;
        while (!fila.isEmpty()) {
            Block b = fila.poll();
            minX = Math.min(minX, b.getX());
            maxX = Math.max(maxX, b.getX());
            minY = Math.min(minY, b.getY());
            maxY = Math.max(maxY, b.getY());
            minZ = Math.min(minZ, b.getZ());
            maxZ = Math.max(maxZ, b.getZ());
            for (BlockFace f : lados) {
                Block v = b.getRelative(f);
                if (v.getY() < w.getMinHeight() || v.getY() >= w.getMaxHeight()) return Deteccao.erro("portal-moldura-aberta");
                if (vistos.contains(v) || !regras.vazio(v) || regras.emPortal(v)) continue;
                vistos.add(v);
                if (vistos.size() > limite) return Deteccao.erro("portal-moldura-aberta"); // aberto ou grande demais
                fila.add(v);
            }
        }

        int largura = eixo == Axis.X ? maxX - minX + 1 : maxZ - minZ + 1;
        int altura = maxY - minY + 1;
        if (vistos.size() != largura * altura) return Deteccao.erro("portal-nao-retangulo");
        if (largura < larguraMin || largura > larguraMax || altura < alturaMin || altura > alturaMax) {
            return Deteccao.erro("portal-tamanho", "largura", largura, "altura", altura);
        }

        String id = UUID.randomUUID().toString().substring(0, 8);
        Portal p = new Portal(id, warp, tipo, w.getName(), eixo, minX, minY, minZ, maxX, maxY, maxZ);
        List<Block> conferir = new ArrayList<>(p.moldura(w));
        if (exigirCantos) conferir.addAll(cantos(p, w));
        for (Block b : conferir) {
            if (!regras.molduraValida(b) || regras.emPortal(b)) {
                return Deteccao.erro("portal-moldura-incompleta", "x", b.getX(), "y", b.getY(), "z", b.getZ(),
                        "bloco", b.getType().name().toLowerCase(Locale.ROOT));
            }
        }
        return new Deteccao(p, null, new Object[0]);
    }

    private static List<Block> cantos(Portal p, World w) {
        List<Block> l = new ArrayList<>();
        for (int y : new int[]{p.y1 - 1, p.y2 + 1}) {
            if (p.eixo == Axis.X) {
                l.add(w.getBlockAt(p.x1 - 1, y, p.z1));
                l.add(w.getBlockAt(p.x2 + 1, y, p.z1));
            } else {
                l.add(w.getBlockAt(p.x1, y, p.z1 - 1));
                l.add(w.getBlockAt(p.x1, y, p.z2 + 1));
            }
        }
        return l;
    }
}
