package br.com.cpessencial.modulos.autenticacao;

/**
 * Tipos e nomes das telas de registro, login e recuperação de senha. As telas em si (diálogos nativos
 * do Minecraft) ficam em {@code TelasDeDialogo}, em src/moderno/java, porque só existem no Paper 1.21.8+.
 * Nas versões sem diálogos, o jogador usa /registrar e /login no chat.
 */
final class Telas {

    private Telas() {}

    enum Tipo { REGISTRO, LOGIN, RECUPERAR }

    static final String NAMESPACE = "cpessencial";
    static final String PREFIXO_ACAO = "auth/";

    /** Campos dos diálogos (chaves das respostas). */
    static final String CAMPO_SENHA = "senha";
    static final String CAMPO_CONFIRMAR = "confirmar";
    static final String CAMPO_EMAIL = "email";
    static final String CAMPO_CODIGO = "codigo";
}
