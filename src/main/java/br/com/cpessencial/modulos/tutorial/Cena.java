package br.com.cpessencial.modulos.tutorial;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;

/**
 * Uma cena do /tutorial: onde a câmera fica (posição e direção), como ela chega até ali
 * e o que é mostrado ao jogador (título, mensagem no chat, som).
 *
 * @param ponto            posição e direção da câmera (null se o mundo não estiver carregado)
 * @param deslizar         true = a câmera desliza desde a cena anterior; false = corte seco
 * @param ticksTransicao   duração do deslizamento
 * @param ticksCena        quanto tempo a câmera fica mostrando a cena
 * @param girarGraus       quanto a câmera gira (para os lados) enquanto mostra a cena (0 = parada)
 */
record Cena(String id, Location ponto, boolean deslizar, int ticksTransicao, int ticksCena, double girarGraus,
            String titulo, String subtitulo, List<String> mensagem, String som) {

    /** Altura dos olhos de um jogador em pé (usada para corrigir cenas antigas, salvas na altura dos pés). */
    static final double ALTURA_OLHOS = 1.62;

    static Cena carregar(String id, ConfigurationSection s) {
        Location ponto = lerLocal(s.getConfigurationSection("ponto"));
        if (ponto != null) {
            // cenas criadas antes desta correção guardavam a posição dos PÉS: a câmera ficava rente ao chão
            if (!s.getBoolean("ponto.olhos", false)) ponto.add(0, ALTURA_OLHOS, 0);
            ponto = foraDeBlocos(ponto);
        }
        boolean deslizar = !"corte".equalsIgnoreCase(s.getString("transicao", "deslizar").toLowerCase(Locale.ROOT));
        int transicao = (int) Math.round(Math.max(0, s.getDouble("segundos-transicao", 3)) * 20);
        int cena = (int) Math.round(Math.max(0.5, s.getDouble("segundos-na-cena", 6)) * 20);
        List<String> msg = s.isList("mensagem") ? s.getStringList("mensagem") : List.of(s.getString("mensagem", ""));
        return new Cena(id, ponto, deslizar, transicao, cena, s.getDouble("girar-graus", 0),
                s.getString("titulo", ""), s.getString("subtitulo", ""), msg, s.getString("som", ""));
    }

    static Location lerLocal(ConfigurationSection s) {
        if (s == null) return null;
        World w = Bukkit.getWorld(s.getString("mundo", ""));
        if (w == null) return null;
        return new Location(w, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    /** Se a câmera cair dentro de um bloco sólido, sobe até achar ar (no máximo 4 blocos). */
    static Location foraDeBlocos(Location l) {
        Location r = l.clone();
        for (int i = 0; i < 4 && r.getBlock().getType().isOccluding(); i++) r.add(0, 1, 0);
        return r;
    }

    /** Guarda a posição da câmera: a posição dos OLHOS de quem criou a cena. */
    static void salvarCamera(ConfigurationSection s, Location olhos) {
        salvarLocal(s, olhos);
        s.set("olhos", true);
    }

    static void salvarLocal(ConfigurationSection s, Location l) {
        s.set("mundo", l.getWorld().getName());
        s.set("x", arred(l.getX()));
        s.set("y", arred(l.getY()));
        s.set("z", arred(l.getZ()));
        s.set("yaw", arred(l.getYaw()));
        s.set("pitch", arred(l.getPitch()));
    }

    private static double arred(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
