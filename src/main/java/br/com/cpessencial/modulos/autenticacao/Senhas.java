package br.com.cpessencial.modulos.autenticacao;

import org.bukkit.configuration.ConfigurationSection;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * Senhas guardadas com PBKDF2-HMAC-SHA256 e sal aleatório (só com o que já vem no Java).
 * Formato salvo: pbkdf2$iteracoes$sal$hash (sal e hash em Base64). A senha em si nunca é guardada.
 * O cálculo é propositalmente lento (~0,1 s): chame fora da thread principal.
 */
final class Senhas {

    private Senhas() {}

    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final int ITERACOES = 120_000;
    private static final int TAMANHO_SAL = 16;
    private static final int TAMANHO_HASH = 32;

    static String hash(String senha) {
        byte[] sal = new byte[TAMANHO_SAL];
        ALEATORIO.nextBytes(sal);
        byte[] h = pbkdf2(senha, sal, ITERACOES);
        Base64.Encoder b = Base64.getEncoder();
        return "pbkdf2$" + ITERACOES + "$" + b.encodeToString(sal) + "$" + b.encodeToString(h);
    }

    /** true se a senha é a mesma que gerou o hash guardado (comparação em tempo constante). */
    static boolean confere(String senha, String guardado) {
        if (senha == null || guardado == null) return false;
        String[] p = guardado.split("\\$");
        if (p.length != 4 || !p[0].equals("pbkdf2")) return false;
        try {
            int it = Integer.parseInt(p[1]);
            byte[] sal = Base64.getDecoder().decode(p[2]);
            byte[] esperado = Base64.getDecoder().decode(p[3]);
            return MessageDigest.isEqual(esperado, pbkdf2(senha, sal, it));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(String senha, byte[] sal, int iteracoes) {
        PBEKeySpec spec = new PBEKeySpec(senha.toCharArray(), sal, iteracoes, TAMANHO_HASH * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 indisponível neste Java", e);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * Confere as regras de senha (configuracoes.senha). null = senha aceita; senão a chave da mensagem
     * de erro. kv é preenchido com {minimo} e {maximo}.
     */
    static String problema(String senha, String nomeJogador, ConfigurationSection regras) {
        int min = Math.max(1, regras == null ? 6 : regras.getInt("minimo", 6));
        int max = Math.max(min, regras == null ? 32 : regras.getInt("maximo", 32));
        if (senha == null || senha.length() < min) return "senha-curta";
        if (senha.length() > max) return "senha-longa";
        if (senha.chars().anyMatch(Character::isWhitespace)) return "senha-espaco";
        String s = senha.toLowerCase(Locale.ROOT);
        if (nomeJogador != null && s.equals(nomeJogador.toLowerCase(Locale.ROOT))) return "senha-nome";
        if (regras != null) {
            for (String proibida : regras.getStringList("proibidas")) {
                if (s.equals(proibida.toLowerCase(Locale.ROOT))) return "senha-fraca";
            }
        }
        return null;
    }

    /** Código numérico (para e-mail), ex.: "482913". */
    static String codigo(int digitos) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digitos; i++) sb.append(ALEATORIO.nextInt(10));
        return sb.toString();
    }
}
