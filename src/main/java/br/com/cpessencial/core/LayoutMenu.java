package br.com.cpessencial.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Organização de um menu por grupos (ex.: o /cpessencial comandos, com os módulos por categoria), sem depender do
 * servidor: assim o build confere a organização de todos os tamanhos possíveis (ferramentas/VerificarMenus.java).
 * <p>
 * Regras: cada grupo começa numa linha nova, com o vidro do grupo na 1ª coluna e os itens nas outras 8 (o que passar
 * de 8 continua na linha de baixo, de novo com o vidro do grupo). A última linha é o rodapé (ajuda e, se houver
 * mais de uma página, as setas). Com até 4 linhas de grupos, há moldura em cima; com 5, o menu usa as 6 linhas;
 * com mais, vira páginas de 5 linhas (um grupo pode continuar na página seguinte).
 */
public final class LayoutMenu {

    private LayoutMenu() {}

    public static final int COLUNAS = 9;
    /** Itens por linha (a 1ª coluna é o vidro do grupo). */
    public static final int POR_LINHA = 8;

    /** Onde fica uma coisa: grupo (índice), item dentro do grupo (-1 = o vidro do grupo) e o slot. */
    public record Posicao(int grupo, int item, int slot) {}

    /**
     * Uma página do menu.
     *
     * @param anterior slot da seta "anterior" (-1 = não tem)
     * @param proxima  slot da seta "próxima" (-1 = não tem)
     */
    public record Pagina(int linhas, boolean molduraEmCima, List<Posicao> posicoes, int rodape, int anterior, int proxima) {}

    private record Linha(int grupo, int de, int ate) {}

    /** Organiza grupos com estes tamanhos (quantos itens cada um tem). */
    public static List<Pagina> organizar(List<Integer> tamanhos) {
        List<Linha> linhas = new ArrayList<>();
        for (int g = 0; g < tamanhos.size(); g++) {
            int n = Math.max(0, tamanhos.get(g));
            if (n == 0) continue; // grupo vazio não aparece
            for (int de = 0; de < n; de += POR_LINHA) linhas.add(new Linha(g, de, Math.min(n, de + POR_LINHA)));
        }
        List<Pagina> paginas = new ArrayList<>();
        if (linhas.size() <= 4) {
            paginas.add(montar(linhas, true, false, false));
            return paginas;
        }
        if (linhas.size() == 5) {
            paginas.add(montar(linhas, false, false, false));
            return paginas;
        }
        for (int i = 0; i < linhas.size(); i += 5) {
            List<Linha> nesta = linhas.subList(i, Math.min(linhas.size(), i + 5));
            paginas.add(montar(nesta, false, i > 0, i + 5 < linhas.size()));
        }
        return paginas;
    }

    private static Pagina montar(List<Linha> linhas, boolean moldura, boolean temAnterior, boolean temProxima) {
        int primeira = moldura ? 1 : 0;
        int total = Math.max(3, linhas.size() + primeira + 1);
        List<Posicao> pos = new ArrayList<>();
        for (int r = 0; r < linhas.size(); r++) {
            Linha l = linhas.get(r);
            int base = (primeira + r) * COLUNAS;
            pos.add(new Posicao(l.grupo(), -1, base));
            for (int i = l.de(); i < l.ate(); i++) pos.add(new Posicao(l.grupo(), i, base + 1 + (i - l.de())));
        }
        int rodape = (total - 1) * COLUNAS;
        return new Pagina(total, moldura, pos, rodape + 4, temAnterior ? rodape + 3 : -1, temProxima ? rodape + 5 : -1);
    }
}
