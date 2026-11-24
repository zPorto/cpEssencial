package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.core.Texto;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * As telas de registro, login e recuperação de senha: diálogos nativos do Minecraft (com campos de texto),
 * usados tanto antes de entrar no servidor quanto dentro do jogo. Os botões mandam um "clique
 * personalizado" (cpessencial:auth/&lt;acao&gt;) que o {@link Autenticador} recebe.
 * Os textos vêm do idioma (seção autenticacao). Nada aqui é criado no carregamento do plugin.
 */
final class Telas {

    enum Tipo { REGISTRO, LOGIN, RECUPERAR }

    static final String NAMESPACE = "cpessencial";
    static final String PREFIXO_ACAO = "auth/";

    /** Campos dos diálogos (chaves das respostas). */
    static final String CAMPO_SENHA = "senha";
    static final String CAMPO_CONFIRMAR = "confirmar";
    static final String CAMPO_EMAIL = "email";
    static final String CAMPO_CODIGO = "codigo";

    private static final int LARGURA_TEXTO = 320;
    private static final int LARGURA_CAMPO = 260;

    private final AutenticacaoModulo mod;

    Telas(AutenticacaoModulo mod) {
        this.mod = mod;
    }

    /**
     * @param aviso         linha em destaque no topo (erro ou informação), ou null
     * @param podeRecuperar mostra o botão "Esqueci a senha" (a conta tem e-mail e o envio está ligado)
     * @param kv            placeholders dos textos ({jogador}, {segundos}, {email}...)
     */
    Dialog criar(Tipo tipo, Component aviso, boolean podeRecuperar, Object... kv) {
        String base = switch (tipo) {
            case REGISTRO -> "tela-registro";
            case LOGIN -> "tela-login";
            case RECUPERAR -> "tela-recuperar";
        };
        List<DialogBody> corpo = new ArrayList<>();
        if (aviso != null) corpo.add(DialogBody.plainMessage(aviso, LARGURA_TEXTO));
        corpo.add(DialogBody.plainMessage(Texto.componente(mod.bruto(base + "-texto"), kv), LARGURA_TEXTO));

        List<DialogInput> campos = new ArrayList<>();
        List<ActionButton> botoes = new ArrayList<>();
        int maximo = Math.max(8, mod.conf().getInt("senha.maximo", 32));
        switch (tipo) {
            case REGISTRO -> {
                campos.add(campo(CAMPO_SENHA, "campo-senha", maximo));
                campos.add(campo(CAMPO_CONFIRMAR, "campo-confirmar", maximo));
                if (mod.conf().getBoolean("registro.pedir-email", true)) campos.add(campo(CAMPO_EMAIL, "campo-email", 254));
                botoes.add(botao("botao-registrar", "registrar"));
            }
            case LOGIN -> {
                campos.add(campo(CAMPO_SENHA, "campo-senha", maximo));
                botoes.add(botao("botao-entrar", "entrar"));
                if (podeRecuperar) botoes.add(botao("botao-esqueci", "esqueci"));
            }
            case RECUPERAR -> {
                campos.add(campo(CAMPO_CODIGO, "campo-codigo", 12));
                campos.add(campo(CAMPO_SENHA, "campo-nova-senha", maximo));
                campos.add(campo(CAMPO_CONFIRMAR, "campo-confirmar", maximo));
                botoes.add(botao("botao-recuperar", "recuperar"));
                botoes.add(botao("botao-voltar", "voltar"));
            }
        }
        ActionButton sair = botao("botao-sair", "sair");
        DialogBase b = DialogBase.builder(Texto.componente(mod.bruto(base + "-titulo"), kv))
                .canCloseWithEscape(false)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.WAIT_FOR_RESPONSE)
                .body(corpo)
                .inputs(campos)
                .build();
        DialogType t = DialogType.multiAction(botoes).exitAction(sair).columns(1).build();
        return Dialog.create(f -> f.empty().base(b).type(t));
    }

    private DialogInput campo(String chave, String rotulo, int maximo) {
        return DialogInput.text(chave, Texto.componente(mod.bruto(rotulo)))
                .width(LARGURA_CAMPO)
                .maxLength(maximo)
                .build();
    }

    private ActionButton botao(String rotulo, String acao) {
        return ActionButton.builder(Texto.componente(mod.bruto(rotulo)))
                .width(200)
                .action(DialogAction.customClick(Key.key(NAMESPACE, PREFIXO_ACAO + acao), null))
                .build();
    }
}
