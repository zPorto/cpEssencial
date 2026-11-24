package br.com.cpessencial.core;

/**
 * Categoria de um módulo, para organizar as listas (menu do /cpessencial comandos, chat,
 * documentação e configurador). É fixa no código: o usuário vê de onde vem cada comando.
 */
public enum Categoria {
    JOGADOR("Jogador", "green", "Comandos para você mesmo: teleporte e casas, kits, cura, reparo, inventário e itens, tempo de jogo e apelido."),
    MUNDO("Mundo", "aqua", "Mexem no mundo: horário e clima, warps, árvores e entidades."),
    MODERACAO("Moderação", "red", "Ferramentas da equipe para punir, prender e manter a ordem."),
    SERVIDOR("Servidor", "gold", "Login, spawn, ajuda, tutorial, mensagens de entrada/saída, atalhos e o próprio plugin.");

    private final String nome;
    private final String cor;
    private final String descricao;

    Categoria(String nome, String cor, String descricao) {
        this.nome = nome;
        this.cor = cor;
        this.descricao = descricao;
    }

    /** Nome no idioma escolhido (idiomas/<idioma>.yml > categorias.<categoria>.nome). */
    public String nome() {
        return Idioma.t("categorias." + name().toLowerCase(java.util.Locale.ROOT) + ".nome", nome);
    }

    /** Cor MiniMessage (ex.: "green"). */
    public String cor() {
        return cor;
    }

    public String descricao() {
        return Idioma.t("categorias." + name().toLowerCase(java.util.Locale.ROOT) + ".descricao", descricao);
    }

    /** Categoria de cada módulo pelo id (módulos desconhecidos ficam em Servidor). */
    public static Categoria de(String idModulo) {
        return switch (idModulo) {
            case "teleporte", "cura", "reparar", "inventario", "playtime", "nick", "kits" -> JOGADOR;
            case "tempo", "warps", "arvores", "entidades" -> MUNDO;
            case "punicoes", "cadeia" -> MODERACAO;
            default -> SERVIDOR;
        };
    }
}
