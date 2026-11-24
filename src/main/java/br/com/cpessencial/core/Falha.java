package br.com.cpessencial.core;

/**
 * Interrompe a execução de um comando enviando uma mensagem ao jogador.
 * Usada para deixar o código dos comandos limpo (sem vários if/return).
 */
public final class Falha extends RuntimeException {

    private final String chave;
    private final Object[] kv;
    private final boolean uso;
    private final String usoEspecifico;

    private Falha(String chave, boolean uso, String usoEspecifico, Object... kv) {
        super(chave, null, false, false);
        this.chave = chave;
        this.kv = kv;
        this.uso = uso;
        this.usoEspecifico = usoEspecifico;
    }

    public static Falha msg(String chave, Object... kv) {
        return new Falha(chave, false, null, kv);
    }

    /** Mostra a sintaxe geral do comando. */
    public static Falha uso() {
        return new Falha("uso", true, null);
    }

    /**
     * Mostra a sintaxe de um subcomando específico (sem o nome do comando), para que os parâmetros
     * obrigatórios e opcionais DAQUELE subcomando apareçam com as cores certas.
     * Ex.: Falha.uso("cena posicionar &lt;numero&gt;") em /tutorial.
     */
    public static Falha uso(String especifico) {
        return new Falha("uso", true, especifico);
    }

    public String chave() {
        return chave;
    }

    public Object[] kv() {
        return kv;
    }

    public boolean isUso() {
        return uso;
    }

    /** Sintaxe do subcomando, ou null para usar a sintaxe geral do comando. */
    public String usoEspecifico() {
        return usoEspecifico;
    }
}
