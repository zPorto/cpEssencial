package br.com.cpessencial.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * IDs numéricos antigos do Minecraft (até a 1.12): 1 = pedra, 35:14 = lã vermelha, 50 = creeper, 1 = velocidade...
 * Hoje o jogo usa nomes (minecraft:red_wool), mas muita gente ainda conhece os números.
 * <p>
 * A tabela (docs/ids-antigos.txt) foi gerada uma vez a partir do próprio servidor e vem dentro do .jar: ler não
 * liga o "modo legado" do Bukkit (que pesa e avisa no console). Carregada só no primeiro uso.
 */
public final class IdsAntigos {

    private IdsAntigos() {}

    /** tipo ("item", "entidade", "efeito") -> id de hoje (sem "minecraft:") -> número antigo. */
    private static volatile Map<String, Map<String, String>> porNome;
    /** Números antigos de itens -> id de hoje ("35:14" -> "red_wool"). */
    private static volatile Map<String, String> itemPorNumero;

    private static void carregar() {
        if (porNome != null) return;
        synchronized (IdsAntigos.class) {
            if (porNome != null) return;
            Map<String, Map<String, String>> nomes = new HashMap<>();
            Map<String, String> itens = new HashMap<>();
            try (InputStream in = IdsAntigos.class.getClassLoader().getResourceAsStream("docs/ids-antigos.txt")) {
                if (in != null) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    String linha;
                    while ((linha = r.readLine()) != null) {
                        if (linha.isBlank() || linha.startsWith("#")) continue;
                        int dois = linha.indexOf(':'), igual = linha.indexOf('=');
                        if (dois < 0 || igual < dois) continue;
                        String tipo = linha.substring(0, dois), id = linha.substring(dois + 1, igual), num = linha.substring(igual + 1).trim();
                        nomes.computeIfAbsent(tipo, k -> new HashMap<>()).put(id, num);
                        if (tipo.equals("item")) itens.putIfAbsent(num, id);
                    }
                }
            } catch (IOException ignorado) {
                // sem a tabela: só não mostra os números
            }
            itemPorNumero = itens;
            porNome = nomes;
        }
    }

    /** Número antigo de um id de hoje (ex.: numero("item", "red_wool") = "35:14"), ou null. */
    public static String numero(String tipo, String id) {
        carregar();
        Map<String, String> m = porNome.get(tipo);
        return m == null ? null : m.get(id);
    }

    /** Id de hoje de um número antigo de item ("35:14" ou "35" -> "red_wool" / "white_wool"), ou null. */
    public static String item(String numero) {
        if (numero == null || !numero.matches("\\d{1,4}(:\\d{1,3})?")) return null;
        carregar();
        String n = numero.endsWith(":0") ? numero.substring(0, numero.length() - 2) : numero;
        return itemPorNumero.get(n);
    }
}
