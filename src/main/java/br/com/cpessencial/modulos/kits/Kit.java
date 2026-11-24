package br.com.cpessencial.modulos.kits;

import br.com.cpessencial.core.Menu;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.logging.Logger;

/**
 * Um kit: itens + como ele aparece no menu + regras de uso (espera, uso único, permissão).
 * Os itens são guardados com fidelidade total (encantamentos, nomes, componentes...) em Base64
 * ({@link ItemStack#serializeAsBytes()}), em dados/kits.yml.
 */
final class Kit {

    String nome;
    String exibicao;
    Material icone = Material.CHEST;
    List<String> descricao = new ArrayList<>();
    List<ItemStack> itens = new ArrayList<>();
    /** Tempo de espera entre usos, em segundos (0 = sem espera). */
    long espera;
    /** Cada jogador só pode pegar uma vez na vida. */
    boolean usoUnico;
    /** null = permissão padrão (cpessencial.kits.kit.&lt;nome&gt;); "" = nenhuma (livre). */
    String permissao;

    Kit(String nome) {
        this.nome = nome;
    }

    /** Permissão que libera o kit ("" = nenhuma além de cpessencial.kits.usar). */
    String permissao() {
        return permissao == null ? KitsModulo.KIT + nome : permissao;
    }

    /** Cópias dos itens (quem recebe nunca mexe nos itens guardados). */
    List<ItemStack> copias() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack it : itens) l.add(it.clone());
        return l;
    }

    // ------------------------------------------------------------------ dados

    void salvar(ConfigurationSection s) {
        s.set("exibicao", exibicao);
        s.set("icone", icone.name());
        s.set("descricao", descricao);
        s.set("espera", espera);
        s.set("uso-unico", usoUnico);
        s.set("permissao", permissao); // null = não grava (usa a padrão)
        List<String> codificados = new ArrayList<>();
        for (ItemStack it : itens) {
            if (it == null || it.getType().isAir()) continue;
            codificados.add(Base64.getEncoder().encodeToString(it.serializeAsBytes()));
        }
        s.set("itens", codificados);
    }

    static Kit carregar(String nome, ConfigurationSection s, Logger log) {
        Kit k = new Kit(nome);
        k.exibicao = s.getString("exibicao", "<primaria>" + nome);
        k.icone = Menu.material(s.getString("icone"), Material.CHEST);
        k.descricao = new ArrayList<>(s.getStringList("descricao"));
        k.espera = Math.max(0, s.getLong("espera", 0));
        k.usoUnico = s.getBoolean("uso-unico", false);
        k.permissao = s.isString("permissao") ? s.getString("permissao") : null;
        int ruins = 0;
        for (String b64 : s.getStringList("itens")) {
            try {
                k.itens.add(ItemStack.deserializeBytes(Base64.getDecoder().decode(b64)));
            } catch (RuntimeException e) {
                ruins++;
            }
        }
        if (ruins > 0) log.warning("Kit '" + nome + "': " + ruins + " item(ns) não puderam ser lidos (dados/kits.yml) e foram ignorados.");
        return k;
    }
}
