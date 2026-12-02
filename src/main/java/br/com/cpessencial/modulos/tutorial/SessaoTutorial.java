package br.com.cpessencial.modulos.tutorial;

import br.com.cpessencial.core.Texto;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.time.Duration;
import java.util.List;

/**
 * Um jogador assistindo o /tutorial.
 *
 * Câmera: o jogador fica no modo espectador "preso" a uma entidade invisível (ItemDisplay) que o plugin
 * move pelos pontos das cenas. O próprio Minecraft suaviza o movimento entre um tick e outro.
 * Se por algum motivo o jogo não prender o jogador à entidade, a sessão passa a mover o próprio
 * jogador (plano B), que funciona sempre, só que um pouco menos suave.
 */
final class SessaoTutorial {

    private final TutorialModulo mod;
    private final Player p;
    private final List<Cena> cenas;
    private final Location origem;
    private final GameMode modoOriginal;
    private final boolean podiaVoar;
    private final boolean voava;

    private Entity camera;
    private boolean planoB;
    private int tentativasPrender;
    private br.com.cpessencial.core.Agenda.Tarefa tarefa;

    private int indice = -1;
    private boolean emTransicao;
    private int tick;
    private Location atual;
    private Location inicioTransicao;

    SessaoTutorial(TutorialModulo mod, Player p, List<Cena> cenas) {
        this.mod = mod;
        this.p = p;
        this.cenas = cenas;
        this.origem = p.getLocation().clone();
        this.modoOriginal = p.getGameMode();
        this.podiaVoar = p.getAllowFlight();
        this.voava = p.isFlying();
    }

    Player jogador() {
        return p;
    }

    Location origem() {
        return origem;
    }

    GameMode modoOriginal() {
        return modoOriginal;
    }

    Entity camera() {
        return camera;
    }

    void iniciar() {
        Location primeira = cenas.getFirst().ponto();
        p.setGameMode(GameMode.SPECTATOR);
        br.com.cpessencial.core.Agenda.teleportar(p, pesPara(primeira), PlayerTeleportEvent.TeleportCause.PLUGIN); // olhos já no ponto da câmera
        criarCamera(primeira);
        atual = primeira.clone();
        tarefa = br.com.cpessencial.core.Agenda.noJogadorRepetir(mod.plugin(), p, this::passo, 1L, 1L); // na thread do jogador (Folia)
        comecarCena(0);
    }

    private void criarCamera(Location l) {
        if (camera != null) camera.remove();
        camera = l.getWorld().spawn(l, ItemDisplay.class, d -> {
            d.setPersistent(false);      // nunca é salva no mundo
            d.setTeleportDuration(1);    // o cliente suaviza o movimento de um tick para o outro
            d.setViewRange(0f);          // não desenha nada (não tem item)
        });
        p.setSpectatorTarget(camera);
        tentativasPrender = 0;
    }

    // ------------------------------------------------------------------ andamento

    private void passo() {
        if (!p.isOnline()) {
            mod.encerrar(this, false);
            return;
        }
        Cena c = cenas.get(indice);
        tick++;
        if (emTransicao) {
            double f = Math.min(1.0, tick / (double) Math.max(1, c.ticksTransicao()));
            if (mod.suavizar()) f = f * f * (3 - 2 * f); // começa e termina devagar
            mover(interpolar(inicioTransicao, c.ponto(), f));
            if (tick >= c.ticksTransicao()) {
                emTransicao = false;
                tick = 0;
                chegouNaCena(c);
            }
        } else {
            if (c.girarGraus() != 0) {
                Location l = c.ponto().clone();
                l.setYaw((float) (c.ponto().getYaw() + c.girarGraus() * tick / (double) c.ticksCena()));
                mover(l);
            }
            if (tick >= c.ticksCena()) {
                if (indice + 1 >= cenas.size()) {
                    mod.encerrar(this, false);
                    return;
                }
                comecarCena(indice + 1);
            }
        }
        manterPreso();
    }

    private void comecarCena(int i) {
        indice = i;
        tick = 0;
        Cena c = cenas.get(i);
        boolean mesmoMundo = atual != null && atual.getWorld() == c.ponto().getWorld();
        if (i == 0 || !c.deslizar() || c.ticksTransicao() <= 0 || !mesmoMundo) {
            emTransicao = false;
            mover(c.ponto().clone());
            chegouNaCena(c);
        } else {
            emTransicao = true;
            inicioTransicao = atual.clone();
        }
    }

    private void chegouNaCena(Cena c) {
        Object[] ph = {"jogador", p.getName(), "cena", indice + 1, "cenas", cenas.size()};
        if (!c.titulo().isEmpty() || !c.subtitulo().isEmpty()) {
            p.showTitle(Title.title(Texto.componente(c.titulo(), ph), Texto.componente(c.subtitulo(), ph),
                    Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(Math.max(1000, c.ticksCena() * 50L - 800)), Duration.ofMillis(400))));
        }
        String texto = String.join("\n", c.mensagem());
        if (!texto.isBlank()) p.sendMessage(Texto.componente(texto, ph));
        if (c.som() != null && !c.som().isBlank()) p.playSound(p.getLocation(), c.som(), 1f, 1f);
        String dica = mod.dicaPular();
        if (!dica.isBlank()) p.sendActionBar(Texto.componente(dica, ph));
    }

    // ------------------------------------------------------------------ câmera

    private void mover(Location l) {
        if (atual != null && atual.getWorld() != l.getWorld()) {
            // mudou de mundo: corte seco, recria a câmera no outro mundo
            p.setSpectatorTarget(null);
            br.com.cpessencial.core.Agenda.teleportar(p, pesPara(l), PlayerTeleportEvent.TeleportCause.PLUGIN);
            if (!planoB) criarCamera(l);
            atual = l.clone();
            return;
        }
        atual = l.clone();
        if (planoB) br.com.cpessencial.core.Agenda.teleportar(p, pesPara(l), PlayerTeleportEvent.TeleportCause.PLUGIN);
        else if (camera != null && camera.isValid()) br.com.cpessencial.core.Agenda.teleportar(camera, l);
    }

    /** No plano B quem se move é o jogador: os pés vão abaixo do ponto para os OLHOS ficarem no ponto da câmera. */
    private Location pesPara(Location olhos) {
        return olhos.clone().subtract(0, p.getEyeHeight(), 0);
    }

    /** Garante que o jogador continua preso à câmera; se o jogo não deixar, passa para o plano B. */
    private void manterPreso() {
        if (planoB || camera == null) return;
        if (p.getSpectatorTarget() == camera) return;
        if (++tentativasPrender <= 5) {
            if (p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
            p.setSpectatorTarget(camera);
            return;
        }
        planoB = true;
        camera.remove();
        camera = null;
        mod.plugin().getLogger().info("Tutorial: câmera presa não funcionou para " + p.getName() + "; usando o modo de teleporte.");
        br.com.cpessencial.core.Agenda.teleportar(p, pesPara(atual), PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    private static Location interpolar(Location a, Location b, double f) {
        double yaw = a.getYaw() + angulo(a.getYaw(), b.getYaw()) * f;
        return new Location(b.getWorld(),
                a.getX() + (b.getX() - a.getX()) * f,
                a.getY() + (b.getY() - a.getY()) * f,
                a.getZ() + (b.getZ() - a.getZ()) * f,
                (float) yaw,
                (float) (a.getPitch() + (b.getPitch() - a.getPitch()) * f));
    }

    /** Menor diferença entre dois ângulos (para a câmera não dar a volta inteira). */
    private static double angulo(double de, double para) {
        double d = (para - de) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    // ------------------------------------------------------------------ fim

    /** Para a câmera e devolve o jogador ao normal (chamado pelo módulo). */
    void desfazer(Location destino) {
        if (tarefa != null) tarefa.cancel();
        if (p.getSpectatorTarget() != null) p.setSpectatorTarget(null);
        if (camera != null) camera.remove();
        camera = null;
        p.setGameMode(modoOriginal);
        br.com.cpessencial.core.Agenda.teleportar(p, destino, PlayerTeleportEvent.TeleportCause.PLUGIN);
        p.setAllowFlight(podiaVoar);
        if (podiaVoar) p.setFlying(voava);
    }
}
