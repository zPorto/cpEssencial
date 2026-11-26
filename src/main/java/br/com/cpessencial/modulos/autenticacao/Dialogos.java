package br.com.cpessencial.modulos.autenticacao;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * As telas de senha (diálogos nativos), disponíveis só no Paper 1.21.8+ ({@link br.com.cpessencial.core.Compat#DIALOGOS}).
 * A implementação ({@code TelasDeDialogo}) fica em src/moderno/java e é criada por reflexão, para que o
 * plugin carregue normalmente nas versões sem a API de diálogos.
 */
interface Dialogos {

    /** Registra os eventos (cliques nas telas e a tela antes de entrar). */
    void ligar(Plugin plugin);

    /** Solta quem está na tela antes de entrar e tira os eventos. */
    void desligar();

    /** Mostra a tela para o jogador que já está no mundo (modo no-jogo). */
    void mostrar(Player p, Telas.Tipo tipo, Component aviso, boolean podeRecuperar, Object... kv);

    void fechar(Player p);
}
