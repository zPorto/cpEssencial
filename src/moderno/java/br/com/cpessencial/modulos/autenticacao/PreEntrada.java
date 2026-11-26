package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.core.Compat;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Modo "antes-de-entrar": a tela de registro/login aparece enquanto o jogo ainda está conectando
 * (fase de configuração, antes de carregar o mundo). O Paper chama AsyncPlayerConnectionConfigureEvent
 * fora da thread principal e só continua a conexão quando ele termina: aqui esperamos a resposta da
 * tela (botões mandam um clique personalizado, recebido pelo Autenticador) e só liberamos com sucesso.
 */
final class PreEntrada implements Listener {

    private record Resposta(String acao, Map<String, String> campos) {}

    private final AutenticacaoModulo mod;
    private final Autenticador aut;
    private final Contas contas;
    private final TelasDeDialogo telas;
    private final Map<UUID, BlockingQueue<Resposta>> filas = new ConcurrentHashMap<>();

    PreEntrada(AutenticacaoModulo mod, Autenticador aut, Contas contas, TelasDeDialogo telas) {
        this.mod = mod;
        this.aut = aut;
        this.contas = contas;
        this.telas = telas;
    }

    /** Resposta de uma tela (vinda do PlayerCustomClickEvent, de qualquer thread). */
    void resposta(UUID id, String acao, Map<String, String> campos) {
        BlockingQueue<Resposta> f = filas.get(id);
        if (f != null) f.offer(new Resposta(acao, campos));
    }

    /** Solta todos que estavam na tela (ao desligar o módulo). */
    void parar() {
        for (BlockingQueue<Resposta> f : filas.values()) f.offer(new Resposta("desligado", Map.of()));
    }

    @EventHandler
    public void aoConfigurar(AsyncPlayerConnectionConfigureEvent e) {
        if (!mod.pedirSenha() || !mod.modoAntesDeEntrar()) return;
        PlayerConfigurationConnection c = e.getConnection();
        PlayerProfile perfil = c.getProfile();
        UUID id = perfil.getId();
        String nome = perfil.getName();
        if (id == null || nome == null) return;
        if (aut.logado(id)) return; // reconfiguração de quem já está jogando
        InetSocketAddress end = c.getClientAddress();
        String ip = end == null || end.getAddress() == null ? null : end.getAddress().getHostAddress();
        if (aut.minutosDeSessao() > 0 && contas.sessaoValida(nome, ip)) {
            contas.entrou(contas.conta(nome), ip, aut.minutosDeSessao());
            aut.liberar(id, List.of(new Autenticador.Aviso("sessao-restaurada", new Object[]{"jogador", nome})));
            return;
        }
        BlockingQueue<Resposta> fila = new LinkedBlockingQueue<>();
        filas.put(id, fila);
        try {
            fluxo(c, id, nome, ip, fila);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            filas.remove(id);
            try {
                c.getAudience().closeDialog();
            } catch (RuntimeException ignorado) {
                // a conexão já pode ter caído
            }
        }
    }

    private void fluxo(PlayerConfigurationConnection c, UUID id, String nome, String ip, BlockingQueue<Resposta> fila) throws InterruptedException {
        long fim = System.currentTimeMillis() + aut.tempoLimite() * 1000L;
        int tentativas = 0;
        Telas.Tipo tela = contas.existe(nome) ? Telas.Tipo.LOGIN : Telas.Tipo.REGISTRO;
        Component aviso = null;
        boolean primeira = true;
        while (true) {
            if (!conectado(c)) return;
            long restam = Math.max(0, (fim - System.currentTimeMillis()) / 1000);
            // a tela não conta sozinha (atualizar uma tela aberta apaga o que o jogador digitou): quando ela aparece
            // de novo com um aviso (senha errada, voltar...), mostra o tempo que resta agora
            Component avisoTela = aviso;
            if (!primeira) {
                Component tempo = aut.componente("tela-tempo-restante", "segundos", restam);
                avisoTela = aviso == null ? tempo : aviso.append(Component.newline()).append(tempo);
            }
            primeira = false;
            c.getAudience().showDialog(telas.criar(tela, avisoTela, aut.podeRecuperar(nome), aut.kvTela(nome, restam)));
            Resposta r = null;
            while (r == null) {
                if (!conectado(c)) return;
                long resta = fim - System.currentTimeMillis();
                if (resta <= 0) {
                    tempoEsgotado(c, nome, fila);
                    return;
                }
                r = fila.poll(Math.min(1000, resta), TimeUnit.MILLISECONDS);
            }
            Map<String, String> f = r.campos();
            String senha = f.getOrDefault(Telas.CAMPO_SENHA, "");
            String confirmar = f.getOrDefault(Telas.CAMPO_CONFIRMAR, "");
            Autenticador.Resultado res;
            switch (r.acao()) {
                case "desligado" -> {
                    return; // módulo desligado: deixa entrar
                }
                case "sair" -> {
                    desconectar(c, aut.componente("kick-saiu"));
                    return;
                }
                case "voltar" -> {
                    tela = Telas.Tipo.LOGIN;
                    aviso = null;
                }
                case "registrar" -> {
                    if (contas.existe(nome)) {
                        tela = Telas.Tipo.LOGIN;
                        aviso = aut.componente("ja-registrado");
                        continue;
                    }
                    res = aut.registrar(nome, id, ip, senha, confirmar, f.get(Telas.CAMPO_EMAIL));
                    if (res.certo()) {
                        sucesso(id, "registrado", nome, res);
                        return;
                    }
                    aviso = aut.componente(res);
                }
                case "entrar" -> {
                    res = aut.entrar(nome, ip, senha);
                    if (res.certo()) {
                        sucesso(id, "logado", nome, res);
                        return;
                    }
                    tentativas++;
                    if (tentativas >= aut.tentativasMaximas()) {
                        desconectar(c, aut.componente("kick-tentativas", "tentativas", aut.tentativasMaximas()));
                        return;
                    }
                    aviso = aut.componente(res.erro(), Autenticador.juntar(res.kv(), "restantes", aut.tentativasMaximas() - tentativas));
                }
                case "esqueci" -> {
                    res = aut.pedirCodigo(nome);
                    if (res.certo()) tela = Telas.Tipo.RECUPERAR;
                    aviso = aut.componente(res);
                }
                case "recuperar" -> {
                    res = aut.recuperar(nome, ip, f.get(Telas.CAMPO_CODIGO), senha, confirmar);
                    if (res.certo()) {
                        sucesso(id, "senha-recuperada", nome, res);
                        return;
                    }
                    aviso = aut.componente(res);
                }
                default -> {
                    // ação desconhecida: mostra a mesma tela de novo
                }
            }
        }
    }

    /** Segundos que o aviso de tempo esgotado fica na tela antes de desconectar (se o jogador não clicar em Sair). */
    private static final int SEGUNDOS_NO_AVISO = 20;

    /**
     * O tempo para entrar acabou: troca a tela de senha pelo aviso de tempo esgotado (o jogador vê na hora, mesmo
     * que tenha acabado de clicar em Entrar/Criar conta) e desconecta quando ele clicar em Sair ou depois de alguns
     * segundos. Qualquer resposta que chegar agora (ex.: a senha enviada tarde demais) também só leva para fora.
     */
    private void tempoEsgotado(PlayerConfigurationConnection c, String nome, BlockingQueue<Resposta> fila) throws InterruptedException {
        Component kick = aut.componente("kick-tempo-esgotado", "segundos", aut.tempoLimite());
        try {
            c.getAudience().showDialog(telas.tempoEsgotado(aut.kvTela(nome, 0)));
        } catch (RuntimeException e) {
            desconectar(c, kick);
            return;
        }
        long ate = System.currentTimeMillis() + SEGUNDOS_NO_AVISO * 1000L;
        while (conectado(c)) {
            long resta = ate - System.currentTimeMillis();
            if (resta <= 0 || fila.poll(Math.min(1000, resta), TimeUnit.MILLISECONDS) != null) break;
        }
        desconectar(c, kick);
    }

    /**
     * Desconecta mostrando a mensagem. A tela de senha é fechada ANTES: com ela aberta, o jogo fica em
     * "Aguardando o servidor..." e só mostra a mensagem de desconexão quando a tela é fechada.
     */
    private static void desconectar(PlayerConfigurationConnection c, Component msg) {
        try {
            c.getAudience().closeDialog();
        } catch (RuntimeException ignorado) {
            // a conexão já pode ter caído
        }
        c.disconnect(msg);
    }

    /**
     * A conexão continua aberta? isConnected() não existe no Paper 1.21.8 (existe na 1.21.10); sem ele a espera
     * termina pelo tempo limite (ou quando a tela não consegue mais ser mostrada).
     */
    private static boolean conectado(PlayerConfigurationConnection c) {
        return Compat.metodo(PlayerConfigurationConnection.class, "isConnected").map(m -> {
            try {
                return (Boolean) m.invoke(c);
            } catch (ReflectiveOperationException e) {
                return true;
            }
        }).orElse(true);
    }

    private void sucesso(UUID id, String chave, String nome, Autenticador.Resultado res) {
        List<Autenticador.Aviso> avisos = new ArrayList<>();
        avisos.add(new Autenticador.Aviso(chave, new Object[]{"jogador", nome}));
        if (res.aviso() != null) avisos.add(new Autenticador.Aviso(res.aviso(), res.kv()));
        aut.liberar(id, avisos);
    }
}
