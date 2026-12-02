import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Confere a organização dos menus (GUIs) do cpEssencial, para todos os tamanhos possíveis, sem precisar de um
 * servidor. Roda em todo build (build.ps1); se algo estiver fora do lugar, o build para.
 *
 * O que é conferido:
 *   - /cpessencial comandos (core/LayoutMenu): de 0 a 6 categorias com 0 a 20 módulos cada. Cada categoria numa linha
 *     nova, com o vidro na 1ª coluna; módulos da esquerda para a direita, sem buracos; nenhum slot repetido ou fora
 *     do baú; rodapé na última linha; setas só quando há mais de uma página; todo módulo aparece uma vez.
 *   - menus de lista (core/Menu.posicoes): de 0 a 28 itens. Dentro da moldura, sem repetir, cada linha
 *     centralizada e preenchida de cima para baixo.
 *   - /cluster (modulos/cluster/MenuCluster): de 0 a 14 grupos. Sem encostar nos botões fixos nem no separador,
 *     dentro da moldura, centralizados.
 *
 * Uso: java -cp <classes do plugin>;<libs do Paper> ferramentas/VerificarMenus.java
 */
public class VerificarMenus {

    static int falhas, casos;

    static void falha(String onde, String o) {
        falhas++;
        if (falhas <= 30) System.out.println("  FALHA " + onde + ": " + o);
    }

    public static void main(String[] a) throws Exception {
        comandos();
        listas();
        cluster();
        vitrine();
        System.out.println(casos + " casos conferidos, " + falhas + " problema(s)");
        if (falhas > 0) System.exit(1);
    }

    // ------------------------------------------------------------------ /cpessencial comandos

    static void comandos() throws Exception {
        Class<?> lm = Class.forName("br.com.cpessencial.core.LayoutMenu");
        Method organizar = lm.getMethod("organizar", List.class);
        List<List<Integer>> combinacoes = new ArrayList<>();
        int[] tamanhos = {0, 1, 2, 5, 7, 8, 9, 15, 16, 17, 20};
        for (int g = 0; g <= 6; g++) {
            for (int t : tamanhos) {
                List<Integer> l = new ArrayList<>();
                for (int i = 0; i < g; i++) l.add(t);
                combinacoes.add(l);
                List<Integer> v = new ArrayList<>();
                for (int i = 0; i < g; i++) v.add((t + i * 3) % 21); // tamanhos variados
                combinacoes.add(v);
            }
        }
        combinacoes.add(List.of(6, 4, 3, 6, 1)); // o cpEssencial de hoje: Jogador, Mundo, Moderação, Servidor, Identidade
        for (List<Integer> tam : combinacoes) {
            casos++;
            String onde = "comandos " + tam;
            @SuppressWarnings("unchecked")
            List<Object> paginas = (List<Object>) organizar.invoke(null, tam);
            if (paginas.isEmpty()) {
                falha(onde, "nenhuma página");
                continue;
            }
            int[] vistos = new int[tam.size()];
            for (int pi = 0; pi < paginas.size(); pi++) {
                Object pg = paginas.get(pi);
                int linhas = (int) pg.getClass().getMethod("linhas").invoke(pg);
                boolean emCima = (boolean) pg.getClass().getMethod("molduraEmCima").invoke(pg);
                int rodape = (int) pg.getClass().getMethod("rodape").invoke(pg);
                int ant = (int) pg.getClass().getMethod("anterior").invoke(pg);
                int prox = (int) pg.getClass().getMethod("proxima").invoke(pg);
                @SuppressWarnings("unchecked")
                List<Object> pos = (List<Object>) pg.getClass().getMethod("posicoes").invoke(pg);
                String op = onde + " pág. " + (pi + 1);
                if (linhas < 3 || linhas > 6) falha(op, "linhas = " + linhas + " (o baú tem de 1 a 6)");
                Set<Integer> usados = new HashSet<>();
                int ultimaLinha = linhas - 1;
                if (rodape / 9 != ultimaLinha) falha(op, "rodapé fora da última linha (slot " + rodape + ")");
                usados.add(rodape);
                if ((ant >= 0) != (pi > 0)) falha(op, "seta anterior errada");
                if ((prox >= 0) != (pi < paginas.size() - 1)) falha(op, "seta próxima errada");
                for (int s : new int[]{ant, prox}) if (s >= 0 && (s / 9 != ultimaLinha || !usados.add(s))) falha(op, "seta no lugar errado: " + s);
                int linhaAnterior = emCima ? 0 : -1;
                int grupoDaLinha = -1, proximaColuna = 0;
                for (Object p : pos) {
                    int g = (int) p.getClass().getMethod("grupo").invoke(p);
                    int it = (int) p.getClass().getMethod("item").invoke(p);
                    int slot = (int) p.getClass().getMethod("slot").invoke(p);
                    int r = slot / 9, c = slot % 9;
                    if (slot < 0 || slot >= linhas * 9) falha(op, "slot " + slot + " fora do baú");
                    if (!usados.add(slot)) falha(op, "slot " + slot + " usado duas vezes");
                    if (r == ultimaLinha) falha(op, "item no rodapé (slot " + slot + ")");
                    if (emCima && r == 0) falha(op, "item na moldura de cima (slot " + slot + ")");
                    if (it < 0) {
                        if (c != 0) falha(op, "vidro da categoria fora da 1ª coluna (slot " + slot + ")");
                        if (r != linhaAnterior + 1) falha(op, "linha pulada ou repetida antes do slot " + slot);
                        linhaAnterior = r;
                        grupoDaLinha = g;
                        proximaColuna = 1;
                    } else {
                        if (g != grupoDaLinha || r != linhaAnterior) falha(op, "módulo fora da linha da sua categoria (slot " + slot + ")");
                        if (c != proximaColuna) falha(op, "buraco na linha antes do slot " + slot);
                        proximaColuna = c + 1;
                        vistos[g]++;
                    }
                }
            }
            for (int g = 0; g < tam.size(); g++) if (vistos[g] != tam.get(g)) falha(onde, "categoria " + g + " mostra " + vistos[g] + " de " + tam.get(g) + " módulos");
        }
    }

    // ------------------------------------------------------------------ menus de lista (Menu.posicoes)

    static void listas() throws Exception {
        Class<?> menu = Class.forName("br.com.cpessencial.core.Menu");
        Method linhasPara = menu.getMethod("linhasPara", int.class);
        Method posicoes = menu.getMethod("posicoes", int.class, int.class);
        for (int n = 0; n <= 28; n++) {
            casos++;
            String onde = "lista com " + n + " itens";
            int linhas = (int) linhasPara.invoke(null, n);
            if (linhas < 3 || linhas > 6) falha(onde, "linhas = " + linhas);
            @SuppressWarnings("unchecked")
            List<Integer> s = (List<Integer>) posicoes.invoke(null, n, linhas);
            if (s.size() != n) falha(onde, "só cabem " + s.size());
            conferirCentralizado(onde, s, 1, linhas - 2, Set.of());
        }
    }

    // ------------------------------------------------------------------ /cluster

    static void cluster() throws Exception {
        Class<?> mc = Class.forName("br.com.cpessencial.modulos.cluster.MenuCluster");
        Method linhas = mc.getDeclaredMethod("linhas", int.class);
        Method slots = mc.getDeclaredMethod("slotsDosGrupos", int.class);
        linhas.setAccessible(true);
        slots.setAccessible(true);
        var fBotoes = mc.getDeclaredField("BOTOES");
        fBotoes.setAccessible(true);
        Set<Integer> fixos = new HashSet<>();
        for (int b : (int[]) fBotoes.get(null)) fixos.add(b);
        for (int c = 19; c <= 25; c++) fixos.add(c); // separador
        for (int n = 0; n <= 14; n++) {
            casos++;
            String onde = "/cluster com " + n + " grupos";
            int l = (int) linhas.invoke(null, n);
            if (l < 5 || l > 6) falha(onde, "linhas = " + l);
            @SuppressWarnings("unchecked")
            List<Integer> s = (List<Integer>) slots.invoke(null, n);
            if (s.size() != n) falha(onde, "só cabem " + s.size());
            conferirCentralizado(onde, s, 3, l - 2, fixos);
        }
    }

    // ------------------------------------------------------------------ /vitrine (prévia)

    /**
     * De 0 a 30 MOTDs: MOTDs em cima, dentro da moldura, com as linhas cheias primeiro e cada linha simétrica em
     * volta do meio (proporcional); uma linha divisória logo abaixo; popup, contagem e manutenção na linha seguinte,
     * também simétricos e sem encostar nas pontas; cabeçalho no meio da moldura de cima e a dica no meio da de baixo;
     * nada repetido nem fora do baú.
     */
    static void vitrine() throws Exception {
        Class<?> v = Class.forName("br.com.cpessencial.modulos.vitrine.VitrineModulo");
        Method linhasM = v.getDeclaredMethod("linhasDeMotds", int.class);
        Method linhasP = v.getDeclaredMethod("linhasDaPrevia", int.class);
        Method motds = v.getDeclaredMethod("slotsDosMotds", int.class);
        Method mais = v.getDeclaredMethod("slotMaisMotds", int.class);
        Method extras = v.getDeclaredMethod("slotsDosExtras", int.class);
        Method dica = v.getDeclaredMethod("slotDaDica", int.class);
        Method divisoria = v.getDeclaredMethod("linhaDivisoria", int.class);
        for (Method m : new Method[]{linhasM, linhasP, motds, mais, extras, dica, divisoria}) m.setAccessible(true);
        var fMax = v.getDeclaredField("MOTDS_NO_MENU");
        var fCab = v.getDeclaredField("SLOT_CABECALHO");
        var fVazio = v.getDeclaredField("SLOT_SEM_MOTD");
        for (var f : new java.lang.reflect.Field[]{fMax, fCab, fVazio}) f.setAccessible(true);
        int max = fMax.getInt(null), cab = fCab.getInt(null), vazio = fVazio.getInt(null);
        for (int n = 0; n <= 30; n++) {
            casos++;
            String onde = "/vitrine com " + n + " MOTDs";
            int lm = (int) linhasM.invoke(null, n), linhas = (int) linhasP.invoke(null, n);
            if (linhas < 5 || linhas > 6) falha(onde, "linhas = " + linhas);
            @SuppressWarnings("unchecked")
            List<Integer> s = (List<Integer>) motds.invoke(null, n);
            if (s.size() != Math.min(n, max)) falha(onde, "mostra " + s.size() + " MOTDs");
            conferirSimetrico(onde, s, 1, lm);
            Set<Integer> usados = new HashSet<>(s);
            int div = (int) divisoria.invoke(null, n);
            if (div != lm + 1) falha(onde, "divisória fora do lugar (linha " + div + ")");
            if (n == 0 && !usados.add(vazio)) falha(onde, "aviso de lista vazia em cima de um MOTD");
            if (n == 0 && vazio / 9 != 1) falha(onde, "aviso de lista vazia fora da linha dos MOTDs");
            if (cab / 9 != 0 || !usados.add(cab)) falha(onde, "cabeçalho fora da moldura de cima");
            int d = (int) dica.invoke(null, n);
            if (d / 9 != linhas - 1 || !usados.add(d)) falha(onde, "dica fora da moldura de baixo");
            int linhaExtras = div + 1;
            if (linhaExtras != linhas - 2) falha(onde, "popup/contagem/manutenção não estão logo acima da moldura de baixo");
            int[] ex = (int[]) extras.invoke(null, n);
            List<Integer> lex = new ArrayList<>();
            for (int e : ex) lex.add(e);
            conferirSimetrico(onde + " (extras)", lex, linhaExtras, linhaExtras);
            for (int e : ex) {
                if (e / 9 != linhaExtras) falha(onde, "popup/contagem/manutenção fora da linha deles (slot " + e + ")");
                if (e % 9 == 0 || e % 9 == 8) falha(onde, "popup/contagem/manutenção na ponta (slot " + e + ")");
                if (!usados.add(e)) falha(onde, "slot " + e + " repetido");
            }
            if (n > max) {
                int m = (int) mais.invoke(null, n);
                if (m / 9 != lm || !usados.add(m)) falha(onde, "aviso \"e mais\" fora do lugar");
            }
            for (int u : usados) if (u < 0 || u >= linhas * 9) falha(onde, "slot " + u + " fora do baú");
        }
    }

    /**
     * Itens dentro das linhas [primeira, ultima], colunas 1 a 7, sem repetir, de cima para baixo sem linha vazia,
     * linhas cheias (7) antes da última, e cada linha simétrica em volta da coluna do meio (4).
     */
    static void conferirSimetrico(String onde, List<Integer> s, int primeira, int ultima) {
        Set<Integer> usados = new HashSet<>();
        java.util.Map<Integer, Set<Integer>> porLinha = new java.util.TreeMap<>();
        for (int slot : s) {
            int r = slot / 9, c = slot % 9;
            if (r < primeira || r > ultima || c < 1 || c > 7) falha(onde, "slot " + slot + " fora da área dos itens");
            if (!usados.add(slot)) falha(onde, "slot " + slot + " repetido");
            porLinha.computeIfAbsent(r, k -> new HashSet<>()).add(c);
        }
        int esperada = primeira;
        List<Integer> linhas = new ArrayList<>(porLinha.keySet());
        for (int i = 0; i < linhas.size(); i++) {
            int r = linhas.get(i);
            if (r != esperada) falha(onde, "linha " + r + " fora de ordem (linha vazia antes)");
            esperada = r + 1;
            Set<Integer> cols = porLinha.get(r);
            if (i < linhas.size() - 1 && cols.size() != 7) falha(onde, "linha " + r + " incompleta no meio");
            for (int c : cols) if (!cols.contains(8 - c)) falha(onde, "linha " + r + " não é simétrica (coluna " + c + " sem par)");
        }
    }

    /** Itens dentro das linhas [primeira, ultima], colunas 1 a 7, sem repetir, cada linha cheia e centralizada. */
    static void conferirCentralizado(String onde, List<Integer> s, int primeira, int ultima, Set<Integer> proibidos) {
        Set<Integer> usados = new HashSet<>();
        java.util.Map<Integer, List<Integer>> porLinha = new java.util.TreeMap<>();
        for (int slot : s) {
            int r = slot / 9, c = slot % 9;
            if (r < primeira || r > ultima || c < 1 || c > 7) falha(onde, "slot " + slot + " fora da área dos itens");
            if (proibidos.contains(slot)) falha(onde, "slot " + slot + " em cima de um botão fixo");
            if (!usados.add(slot)) falha(onde, "slot " + slot + " repetido");
            porLinha.computeIfAbsent(r, k -> new ArrayList<>()).add(c);
        }
        int esperada = primeira;
        List<Integer> linhas = new ArrayList<>(porLinha.keySet());
        for (int i = 0; i < linhas.size(); i++) {
            int r = linhas.get(i);
            if (r != esperada) falha(onde, "linha " + r + " fora de ordem (linha vazia antes)");
            esperada = r + 1;
            List<Integer> cols = porLinha.get(r);
            if (i < linhas.size() - 1 && cols.size() != 7) falha(onde, "linha " + r + " incompleta no meio da lista");
            int esq = cols.getFirst() - 1, dir = 7 - cols.getLast();
            if (Math.abs(esq - dir) > 1) falha(onde, "linha " + r + " não está centralizada");
            for (int k = 1; k < cols.size(); k++) if (cols.get(k) != cols.get(k - 1) + 1) falha(onde, "buraco na linha " + r);
        }
    }
}
