package br.com.cpessencial.modulos.autenticacao;

import br.com.cpessencial.core.Texto;
import io.papermc.paper.connection.PlayerCommonConnection;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * As telas de registro, login e recuperação de senha: diálogos nativos do Minecraft (com campos de texto),
 * usados tanto antes de entrar no servidor ({@link PreEntrada}) quanto dentro do jogo. Os botões mandam um
 * "clique personalizado" (cpessencial:auth/&lt;acao&gt;), recebido aqui.
 * <p>
 * Fica em src/moderno/java: é compilado contra o Paper 1.21.8 (a API de diálogos não existe antes) e só é
 * carregado, por reflexão, quando o servidor tem diálogos. Os textos vêm do idioma (seção autenticacao).
 */
final class TelasDeDialogo implements Dialogos, Listener {

    private static final int LARGURA_TEXTO = 320;
    private static final int LARGURA_CAMPO = 260;

    private final AutenticacaoModulo mod;
    private final Autenticador aut;
    private final PreEntrada pre;
    private Plugin plugin;

    TelasDeDialogo(AutenticacaoModulo mod, Autenticador aut, Contas contas) {
        this.mod = mod;
        this.aut = aut;
        this.pre = new PreEntrada(mod, aut, contas, this);
    }

    @Override
    public void ligar(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(pre, plugin);
    }

    @Override
    public void desligar() {
        pre.parar();
        HandlerList.unregisterAll(pre);
        HandlerList.unregisterAll(this);
    }

    @Override
    public void mostrar(Player p, Telas.Tipo tipo, Component aviso, boolean podeRecuperar, Object... kv) {
        p.showDialog(criar(tipo, aviso, podeRecuperar, kv));
    }

    @Override
    public void fechar(Player p) {
        p.closeDialog();
    }

    // ------------------------------------------------------------------ respostas

    @EventHandler
    public void aoClicarNaTela(PlayerCustomClickEvent e) {
        Key k = e.getIdentifier();
        if (!Telas.NAMESPACE.equals(k.namespace()) || !k.value().startsWith(Telas.PREFIXO_ACAO)) return;
        String acao = k.value().substring(Telas.PREFIXO_ACAO.length());
        // lê os campos já (a resposta pode não valer depois do evento)
        Map<String, String> campos = new HashMap<>();
        DialogResponseView v = e.getDialogResponseView();
        if (v != null) {
            for (String c : List.of(Telas.CAMPO_SENHA, Telas.CAMPO_CONFIRMAR, Telas.CAMPO_EMAIL, Telas.CAMPO_CODIGO)) {
                String t = v.getText(c);
                if (t != null) campos.put(c, t);
            }
        }
        PlayerCommonConnection con = e.getCommonConnection();
        if (con instanceof PlayerConfigurationConnection cc) {
            pre.resposta(cc.getProfile().getId(), acao, campos);
        } else if (con instanceof PlayerGameConnection gc) {
            Player p = gc.getPlayer();
            if (Bukkit.isPrimaryThread()) aut.respostaNoJogo(p, acao, campos);
            else br.com.cpessencial.core.Agenda.tarefa(plugin, () -> aut.respostaNoJogo(p, acao, campos));
        }
    }

    // ------------------------------------------------------------------ telas

    /**
     * @param aviso         linha em destaque no topo (erro ou informação), ou null
     * @param podeRecuperar mostra o botão "Esqueci a senha" (a conta tem e-mail e o envio está ligado)
     * @param kv            placeholders dos textos ({jogador}, {segundos}, {email}...)
     */
    Dialog criar(Telas.Tipo tipo, Component aviso, boolean podeRecuperar, Object... kv) {
        String base = switch (tipo) {
            case REGISTRO -> "tela-registro";
            case LOGIN -> "tela-login";
            case RECUPERAR -> "tela-recuperar";
        };
        // campo de e-mail (opcional) no registro: aparece quando o envio de e-mail está ligado e configurado
        // (sem envio, o e-mail não serviria para recuperar a senha)
        boolean pedirEmail = tipo == Telas.Tipo.REGISTRO && aut.emailLigado();
        List<DialogBody> corpo = new ArrayList<>();
        if (aviso != null) corpo.add(DialogBody.plainMessage(aviso, LARGURA_TEXTO));
        corpo.add(DialogBody.plainMessage(Texto.componente(mod.bruto(base + "-texto"), kv), LARGURA_TEXTO));
        if (pedirEmail) corpo.add(DialogBody.plainMessage(Texto.componente(mod.bruto("tela-registro-email"), kv), LARGURA_TEXTO));

        List<DialogInput> campos = new ArrayList<>();
        List<ActionButton> botoes = new ArrayList<>();
        int maximo = Math.max(8, mod.conf().getInt("senha.maximo", 32));
        switch (tipo) {
            case REGISTRO -> {
                campos.add(campo(Telas.CAMPO_SENHA, "campo-senha", maximo));
                campos.add(campo(Telas.CAMPO_CONFIRMAR, "campo-confirmar", maximo));
                if (pedirEmail) campos.add(campo(Telas.CAMPO_EMAIL, "campo-email", 254));
                botoes.add(botao("botao-registrar", "registrar"));
            }
            case LOGIN -> {
                campos.add(campo(Telas.CAMPO_SENHA, "campo-senha", maximo));
                botoes.add(botao("botao-entrar", "entrar"));
                if (podeRecuperar) botoes.add(botao("botao-esqueci", "esqueci"));
            }
            case RECUPERAR -> {
                campos.add(campo(Telas.CAMPO_CODIGO, "campo-codigo", 12));
                campos.add(campo(Telas.CAMPO_SENHA, "campo-nova-senha", maximo));
                campos.add(campo(Telas.CAMPO_CONFIRMAR, "campo-confirmar", maximo));
                botoes.add(botao("botao-recuperar", "recuperar"));
                botoes.add(botao("botao-voltar", "voltar"));
            }
        }
        ActionButton sair = botao("botao-sair", "sair");
        DialogBase b = DialogBase.builder(Texto.componente(mod.bruto(base + "-titulo"), kv))
                .canCloseWithEscape(false)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE) // fecha ao clicar: sem "Aguardando o servidor...", que esconde a desconexão
                .body(corpo)
                .inputs(campos)
                .build();
        DialogType t = DialogType.multiAction(botoes).exitAction(sair).columns(1).build();
        return Dialog.create(f -> f.empty().base(b).type(t));
    }

    /**
     * Aviso de tempo esgotado (antes de entrar): mostrado no lugar da tela de senha quando o tempo-limite-segundos
     * acaba, com um botão "Sair". Sem ele, a desconexão só apareceria quando a tela fosse fechada.
     */
    Dialog tempoEsgotado(Object... kv) {
        DialogBase b = DialogBase.builder(Texto.componente(mod.bruto("tela-tempo-titulo"), kv))
                .canCloseWithEscape(false)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE) // fecha ao clicar: sem "Aguardando o servidor...", que esconde a desconexão
                .body(List.of(DialogBody.plainMessage(Texto.componente(mod.bruto("tela-tempo-texto"), kv), LARGURA_TEXTO)))
                .build();
        return Dialog.create(f -> f.empty().base(b).type(DialogType.notice(botao("botao-sair", "sair"))));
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
                .action(DialogAction.customClick(Key.key(Telas.NAMESPACE, Telas.PREFIXO_ACAO + acao), null))
                .build();
    }
}
