package br.com.cpessencial.modulos.cluster;

import br.com.cpessencial.core.Idioma;
import br.com.cpessencial.core.Menu;
import br.com.cpessencial.core.Texto;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * /cluster: o jogador liga/desliga o Cluster, escolhe como ativa (em pé, agachado ou sempre) e quais grupos
 * quer usar. Com jogador-escolhe: false, o menu só mostra como o servidor deixou.
 */
final class MenuCluster {

    private final ClusterModulo mod;
    private final Player p;

    MenuCluster(ClusterModulo mod, Player p) {
        this.mod = mod;
        this.p = p;
    }

    /** Nome do grupo: o do cluster.yml (nome:) ou o do idioma (interface.cluster.grupos.&lt;id&gt;). */
    static String nomeDoGrupo(ClusterModulo mod, Grupo g) {
        if (g.nome() != null) return g.nome();
        String n = Idioma.t("interface.cluster.grupos." + g.id(), null);
        if (n != null) return n;
        String id = g.id().replace('-', ' ');
        return Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    private String nomeAtivacao(String modo) {
        return mod.bruto("ativacao-" + modo);
    }

    void abrir() {
        List<Grupo> grupos = new ArrayList<>(mod.grupos().values());
        grupos.removeIf(g -> !g.ativado());
        int linhas = linhas(grupos.size());
        Menu m = new Menu(linhas, mod.bruto("menu-titulo"));
        UUID id = p.getUniqueId();
        boolean escolhe = mod.jogadorEscolhe();
        Preferencias pref = mod.preferencias();
        boolean ligado = !escolhe || pref.ligado(id);

        // ligar/desligar
        m.item(11, Menu.criar(ligado ? Material.LIME_DYE : Material.GRAY_DYE, mod.bruto(ligado ? "menu-ligado" : "menu-desligado"),
                mod.linhas(escolhe ? (ligado ? "menu-ligado-lore" : "menu-desligado-lore") : "menu-fixo-lore")), e -> {
            if (!escolhe) return;
            pref.ligar(id, !pref.ligado(id));
            clique();
            abrir();
        });

        // como ativa
        String modo = mod.ativacao(p, null);
        m.item(13, Menu.criar(switch (modo) {
                    case "agachado" -> Material.CHAINMAIL_BOOTS;
                    case "sempre" -> Material.DIAMOND_BOOTS;
                    default -> Material.LEATHER_BOOTS;
                }, mod.bruto("menu-ativacao"),
                mod.linhas(escolhe ? "menu-ativacao-lore" : "menu-fixo-lore"), "modo", Texto.fmt(nomeAtivacao(modo)),
                "explicacao", Texto.fmt(mod.bruto("ativacao-" + modo + "-explicacao"))), e -> {
            if (!escolhe) return;
            String proximo = Ativacao.proximo(modo);
            // o padrão do servidor não fica gravado: assim, se o servidor mudar o padrão, vale o novo
            pref.ativacao(id, proximo.equals(mod.ativacaoPadrao()) ? null : proximo);
            clique();
            abrir();
        });
        esconderAtributos(m, 13);

        // explicação
        m.item(15, Menu.criar(Material.BOOK, mod.bruto("menu-info"), mod.linhas("menu-info-lore"),
                "limite", mod.conf().getInt("limite-de-blocos", 64)));

        // grupos
        List<Integer> slots = slotsDosGrupos(grupos.size());
        for (int i = 0; i < grupos.size() && i < slots.size(); i++) {
            Grupo g = grupos.get(i);
            String nome = nomeDoGrupo(mod, g);
            boolean pode = g.permissao() == null || p.hasPermission(g.permissao());
            if (!pode) {
                m.item(slots.get(i), Menu.criar(Material.BARRIER, mod.bruto("menu-grupo-bloqueado"), mod.linhas("menu-grupo-bloqueado-lore"), "grupo", Texto.fmt(nome)));
                continue;
            }
            boolean meu = !escolhe || !pref.grupoDesligado(id, g.id());
            String ferramenta = g.qualquerFerramenta() ? mod.bruto("menu-qualquer-ferramenta")
                    : g.ferramentas().size() + " " + mod.bruto("menu-ferramentas");
            String ativacaoGrupo = g.ativacao() == null ? mod.bruto("menu-ativacao-sua") : nomeAtivacao(g.ativacao());
            ItemStack it = Menu.criar(g.icone(), mod.bruto(meu ? "menu-grupo-ligado" : "menu-grupo-desligado"),
                    mod.linhas(escolhe ? (meu ? "menu-grupo-ligado-lore" : "menu-grupo-desligado-lore") : "menu-grupo-fixo-lore"),
                    "grupo", Texto.fmt(nome), "blocos", g.blocos().size(), "ferramenta", Texto.fmt(ferramenta),
                    "limite", g.limite(), "ativacao", Texto.fmt(ativacaoGrupo));
            if (meu) it.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            m.item(slots.get(i), it, e -> {
                if (!escolhe) return;
                pref.grupo(id, g.id(), pref.grupoDesligado(id, g.id()));
                clique();
                abrir();
            });
            esconderAtributos(m, slots.get(i));
        }
        if (grupos.isEmpty()) m.item(3 * 9 + 4, Menu.criar(Material.BARRIER, mod.bruto("menu-sem-grupos")));
        m.moldura(Material.GRAY_STAINED_GLASS_PANE);
        // linha separando as opções dos grupos
        for (int c = 1; c <= 7; c++) m.item(18 + c, Menu.criar(Material.LIGHT_GRAY_STAINED_GLASS_PANE, mod.bruto("menu-separador")));
        m.abrir(p);
    }

    /** Botões fixos (ligar, ativação e explicação) na 2ª linha; a 3ª separa dos grupos. */
    static final int[] BOTOES = {11, 13, 15};

    /** Linhas do menu: 2 de cabeçalho + 1 separador + as dos grupos (7 por linha) + a moldura de baixo; até 6. */
    static int linhas(int grupos) {
        return Math.min(6, 4 + Math.max(1, (grupos + 6) / 7));
    }

    /** Slots dos grupos: a partir da 4ª linha, 7 por linha, cada linha centralizada (o build confere). */
    static List<Integer> slotsDosGrupos(int grupos) {
        int linhas = linhas(grupos);
        int cabem = Math.min(grupos, (linhas - 4) * 7);
        List<Integer> l = new ArrayList<>();
        for (int r = 0; r * 7 < cabem; r++) {
            int nesta = Math.min(7, cabem - r * 7);
            int inicio = 1 + (7 - nesta) / 2;
            for (int c = 0; c < nesta; c++) l.add((3 + r) * 9 + inicio + c);
        }
        return l;
    }

    private static void esconderAtributos(Menu m, int slot) {
        ItemStack it = m.getInventory().getItem(slot);
        if (it != null) it.editMeta(meta -> meta.addItemFlags(ItemFlag.values()));
    }

    private void clique() {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }
}
