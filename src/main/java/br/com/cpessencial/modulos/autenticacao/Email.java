package br.com.cpessencial.modulos.autenticacao;

import org.bukkit.configuration.ConfigurationSection;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cliente SMTP mínimo (sem bibliotecas externas): SSL/TLS direto (porta 465), STARTTLS (587) ou sem
 * criptografia, com AUTH LOGIN. Envia um e-mail de texto simples em UTF-8.
 * Bloqueia a thread que chamar: use fora da thread principal.
 */
final class Email {

    /** Endereço simples e sem quebras de linha (evita injeção de cabeçalhos). */
    static final Pattern ENDERECO = Pattern.compile("[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,190}\\.[A-Za-z]{2,24}");

    private final String host;
    private final int porta;
    private final String seguranca;
    private final String usuario;
    private final String senha;
    private final String remetente;
    private final String nomeRemetente;

    Email(ConfigurationSection c, String nomeRemetente) {
        this.host = c.getString("host", "").trim();
        this.porta = c.getInt("porta", 587);
        this.seguranca = c.getString("seguranca", "starttls").trim().toLowerCase(Locale.ROOT);
        this.usuario = c.getString("usuario", "").trim();
        this.senha = c.getString("senha", "");
        String r = c.getString("remetente", "").trim();
        this.remetente = r.isEmpty() ? usuario : r;
        this.nomeRemetente = nomeRemetente == null ? "" : nomeRemetente;
    }

    static boolean valido(String email) {
        return email != null && ENDERECO.matcher(email).matches();
    }

    /** "s***@g***.com" */
    static String mascarar(String email) {
        if (email == null) return "-";
        int a = email.indexOf('@');
        int p = email.lastIndexOf('.');
        if (a < 1 || p < a) return "***";
        return email.charAt(0) + "***@" + email.charAt(a + 1) + "***" + email.substring(p);
    }

    boolean configurado() {
        return !host.isEmpty() && valido(remetente);
    }

    void enviar(String para, String assunto, String corpo) throws IOException {
        if (!valido(para)) throw new IOException("endereço inválido");
        Socket s = null;
        try {
            if (seguranca.equals("ssl") || seguranca.equals("tls")) {
                s = SSLSocketFactory.getDefault().createSocket();
                s.connect(new InetSocketAddress(host, porta), 15_000);
            } else {
                s = new Socket();
                s.connect(new InetSocketAddress(host, porta), 15_000);
            }
            s.setSoTimeout(20_000);
            Conversa c = new Conversa(s);
            c.esperar(220);
            c.comando("EHLO cpessencial", 250);
            if (seguranca.equals("starttls")) {
                c.comando("STARTTLS", 220);
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, porta, true);
                tls.startHandshake();
                s = tls;
                c = new Conversa(s);
                c.comando("EHLO cpessencial", 250);
            }
            if (!usuario.isEmpty()) {
                c.comando("AUTH LOGIN", 334);
                c.comando(b64(usuario), 334);
                c.comandoSecreto(b64(senha), 235);
            }
            c.comando("MAIL FROM:<" + remetente + ">", 250);
            c.comando("RCPT TO:<" + para + ">", 250);
            c.comando("DATA", 354);
            StringBuilder m = new StringBuilder();
            String de = nomeRemetente.isBlank() ? "<" + remetente + ">" : cabecalho(nomeRemetente) + " <" + remetente + ">";
            m.append("From: ").append(de).append("\r\n");
            m.append("To: <").append(para).append(">\r\n");
            m.append("Subject: ").append(cabecalho(assunto)).append("\r\n");
            m.append("Date: ").append(ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)).append("\r\n");
            m.append("Message-ID: <").append(UUID.randomUUID()).append("@cpessencial>\r\n");
            m.append("MIME-Version: 1.0\r\n");
            m.append("Content-Type: text/plain; charset=UTF-8\r\n");
            m.append("Content-Transfer-Encoding: base64\r\n\r\n");
            m.append(Base64.getMimeEncoder().encodeToString(corpo.replace("\r\n", "\n").replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8)));
            m.append("\r\n.");
            c.comando(m.toString(), 250);
            try {
                c.comando("QUIT", 221);
            } catch (IOException ignorado) {
                // alguns servidores fecham a conexão sem responder ao QUIT
            }
        } finally {
            if (s != null) try {
                s.close();
            } catch (IOException ignorado) {
                // nada a fazer
            }
        }
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    /** Texto de cabeçalho com acentos (RFC 2047). */
    private static String cabecalho(String s) {
        String limpo = s.replace("\r", " ").replace("\n", " ");
        return "=?UTF-8?B?" + b64(limpo) + "?=";
    }

    /** Lê e escreve as linhas do protocolo SMTP. */
    private static final class Conversa {
        private final BufferedReader entrada;
        private final OutputStream saida;

        Conversa(Socket s) throws IOException {
            this.entrada = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.saida = s.getOutputStream();
        }

        void comando(String linha, int esperado) throws IOException {
            enviarLinha(linha);
            esperar(esperado);
        }

        /** Igual ao comando(), mas não repete a linha enviada se der erro (é a senha). */
        void comandoSecreto(String linha, int esperado) throws IOException {
            enviarLinha(linha);
            esperar(esperado);
        }

        private void enviarLinha(String linha) throws IOException {
            saida.write((linha + "\r\n").getBytes(StandardCharsets.UTF_8));
            saida.flush();
        }

        /** Lê a resposta (que pode ter várias linhas "250-...") e confere o código. */
        void esperar(int esperado) throws IOException {
            String l;
            String ultima;
            do {
                l = entrada.readLine();
                if (l == null) throw new IOException("o servidor de e-mail fechou a conexão");
                ultima = l;
            } while (l.length() > 3 && l.charAt(3) == '-');
            int codigo;
            try {
                codigo = Integer.parseInt(ultima.substring(0, Math.min(3, ultima.length())));
            } catch (NumberFormatException e) {
                throw new IOException("resposta inesperada do servidor de e-mail: " + ultima);
            }
            // 250 e 251 (RCPT aceito para encaminhar) contam como sucesso
            if (codigo != esperado && !(esperado == 250 && codigo == 251)) {
                throw new IOException("o servidor de e-mail respondeu " + ultima);
            }
        }
    }
}
