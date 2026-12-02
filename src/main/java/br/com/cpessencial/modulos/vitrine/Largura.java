package br.com.cpessencial.modulos.vitrine;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;

import java.text.Normalizer;

/**
 * Largura de um texto na fonte padrão do Minecraft, em pixels da tela (escala 1), para centralizar o MOTD.
 * Cada letra avança a largura do desenho + 1 pixel de espaço (+1 em negrito). A mesma tabela está no
 * configurador (prévia do MOTD), para a prévia bater com o jogo.
 */
final class Largura {

    private Largura() {}

    /** Largura útil das linhas do MOTD na lista de servidores (a entrada tem 305 px; o texto começa depois do ícone). */
    static final int LINHA_DO_MOTD = 270;

    /** Avanço de cada caractere ASCII (sem negrito). */
    static int avanco(int c) {
        if (c > 127) {
            // letras com acento usam o desenho da letra sem acento
            String base = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            if (base.length() == 1 && base.charAt(0) < 128) return avanco(base.charAt(0));
            return 6;
        }
        return switch (c) {
            case ' ' -> 4;
            case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
            case '`', 'l' -> 3;
            case '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}' -> 4;
            case '<', '>', 'f', 'k' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }

    /** Largura de um texto já montado (com as cores e o negrito de cada parte). */
    static int de(Component c) {
        return de(c, false);
    }

    private static int de(Component c, boolean negritoAntes) {
        TextDecoration.State st = c.style().decoration(TextDecoration.BOLD);
        boolean negrito = st == TextDecoration.State.TRUE || (st == TextDecoration.State.NOT_SET && negritoAntes);
        int w = 0;
        if (c instanceof TextComponent t) {
            String s = t.content();
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                i += Character.charCount(cp);
                if (cp == '\n') continue;
                w += avanco(cp) + (negrito ? 1 : 0);
            }
        }
        for (Component filho : c.children()) w += de(filho, negrito);
        return w;
    }

    /** Põe espaços antes do texto para ele ficar no meio de uma linha com a largura dada. */
    static Component centralizar(Component c, int largura) {
        int sobra = largura - de(c);
        int espacos = sobra / 2 / avanco(' ');
        if (espacos <= 0) return c;
        return Component.text(" ".repeat(espacos)).append(c);
    }
}
