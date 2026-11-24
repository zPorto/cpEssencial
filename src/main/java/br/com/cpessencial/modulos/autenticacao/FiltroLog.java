package br.com.cpessencial.modulos.autenticacao;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;

import java.util.Locale;
import java.util.Set;

/**
 * Tira do console/log as linhas "Fulano issued server command: /login minhasenha".
 * Usa o Log4j do servidor (não faz parte da API do Paper): é instalado com try/catch e,
 * se não der, o módulo só avisa no console. Não dá para remover um filtro do Log4j depois de
 * instalado, então ao desligar o módulo ele só fica inativo.
 */
final class FiltroLog extends AbstractFilter {

    private static FiltroLog instalado;

    /** Comandos (sem a barra, em minúsculas) cujas linhas são escondidas. */
    private volatile Set<String> comandos = Set.of();
    private volatile boolean ativo;

    private FiltroLog() {}

    /** Instala (uma vez por servidor) e atualiza a lista de comandos. */
    static synchronized void instalar(Set<String> comandos) {
        if (instalado == null) {
            instalado = new FiltroLog();
            ((Logger) LogManager.getRootLogger()).addFilter(instalado);
        }
        instalado.comandos = Set.copyOf(comandos);
        instalado.ativo = true;
    }

    static synchronized void desativar() {
        if (instalado != null) instalado.ativo = false;
    }

    private Result decidir(String msg) {
        if (!ativo || msg == null) return Result.NEUTRAL;
        int i = msg.indexOf("issued server command: /");
        if (i < 0) return Result.NEUTRAL;
        String resto = msg.substring(i + "issued server command: /".length()).trim();
        String raiz = resto.split(" ", 2)[0].toLowerCase(Locale.ROOT);
        int dois = raiz.indexOf(':');
        if (dois >= 0) raiz = raiz.substring(dois + 1); // /cpessencial:login
        return comandos.contains(raiz) ? Result.DENY : Result.NEUTRAL;
    }

    @Override
    public Result filter(LogEvent event) {
        return event == null || event.getMessage() == null ? Result.NEUTRAL : decidir(event.getMessage().getFormattedMessage());
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Message msg, Throwable t) {
        return msg == null ? Result.NEUTRAL : decidir(msg.getFormattedMessage());
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, String msg, Object... params) {
        return decidir(msg);
    }

    @Override
    public Result filter(Logger logger, Level level, Marker marker, Object msg, Throwable t) {
        return msg == null ? Result.NEUTRAL : decidir(String.valueOf(msg));
    }
}
