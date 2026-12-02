import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Atualiza as partes geradas dos READMEs a partir do DOCUMENTACAO.html que o plugin cria no servidor (assim os
 * módulos, comandos, permissões e totais do README nunca ficam diferentes do plugin).
 *
 * No README.md (o de usuário, que o GitHub mostra), troca o que está entre os marcadores:
 *   <!-- gerado:totais -->      ... <!-- /gerado:totais -->       versão e quantidades
 *   <!-- gerado:modulos -->     ... <!-- /gerado:modulos -->      módulos por categoria
 *   <!-- gerado:comandos -->    ... <!-- /gerado:comandos -->     comandos de cada módulo
 *   <!-- gerado:permissoes -->  ... <!-- /gerado:permissoes -->   permissões de cada módulo
 * No README_DEV.md, atualiza a linha "N módulos · N comandos · N permissões" e a versão.
 *
 * Uso (na pasta do projeto, depois de rodar o plugin num servidor, ex.: ferramentas/testar-servidores.ps1):
 *   java -cp ".build/libs/1.21.1/*" ferramentas/GerarReadme.java [caminho do DOCUMENTACAO.html]
 * Sem caminho, usa o DOCUMENTACAO.html mais novo de .build/servidores/.
 */
public class GerarReadme {

    static final Map<String, String> ICONES = Map.ofEntries(
            Map.entry("teleporte", "🧭"), Map.entry("tempo", "☀️"), Map.entry("cura", "❤️"), Map.entry("eventos", "📣"),
            Map.entry("warps", "🌀"), Map.entry("punicoes", "🔨"), Map.entry("inventario", "🎒"), Map.entry("playtime", "⏱️"),
            Map.entry("aliases", "🔗"), Map.entry("cluster", "⛏️"), Map.entry("entidades", "🧹"), Map.entry("spawn", "🏠"),
            Map.entry("cadeia", "🔒"), Map.entry("gestao", "🛡️"), Map.entry("nick", "🏷️"), Map.entry("tutorial", "📖"),
            Map.entry("kits", "🎁"), Map.entry("vitrine", "🖼️"), Map.entry("autenticacao", "🔐"), Map.entry("discord", "💬"), Map.entry("chat", "🗨️"), Map.entry("geral", "⚙️"));
    static final Map<String, String> ICONES_CATEGORIA = Map.of(
            "Jogador", "🧍", "Mundo", "🌍", "Moderação", "🛡️", "Servidor", "🖥️", "Identidade visual", "🎨");

    public static void main(String[] a) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        Path doc = a.length > 0 ? Path.of(a[0]) : maisNovo(raiz.resolve(".build/servidores"));
        if (doc == null || !Files.isRegularFile(doc)) {
            System.err.println("DOCUMENTACAO.html não encontrado. Rode o plugin num servidor (ferramentas/testar-servidores.ps1) ou informe o caminho.");
            System.exit(1);
        }
        JsonObject d = dados(Files.readString(doc, StandardCharsets.UTF_8));
        System.out.println("Lendo " + doc);

        List<JsonObject> modulos = new ArrayList<>();
        JsonObject geral = null;
        for (JsonElement e : d.getAsJsonArray("modulos")) {
            JsonObject m = e.getAsJsonObject();
            if (s(m, "id").equals("geral")) geral = m;
            else modulos.add(m);
        }
        // mesma ordem das categorias (Jogador, Mundo, Moderação, Servidor, Identidade visual) em todas as seções
        List<String> cats = new ArrayList<>();
        for (JsonElement e : d.getAsJsonArray("categorias")) cats.add(s(e.getAsJsonObject(), "nome"));
        modulos.sort(java.util.Comparator.comparingInt(m -> {
            int i = cats.indexOf(s(m, "categoria"));
            return i < 0 ? cats.size() : i;
        }));
        Map<String, String> pacotes = new LinkedHashMap<>();
        for (JsonElement e : d.getAsJsonArray("grupos")) pacotes.put(s(e.getAsJsonObject(), "id"), s(e.getAsJsonObject(), "nome"));

        int comandos = 0;
        for (JsonElement e : d.getAsJsonArray("modulos")) for (JsonElement c : e.getAsJsonObject().getAsJsonArray("comandos")) if (b(c.getAsJsonObject(), "ligado")) comandos++;
        int permissoes = 0;
        for (JsonElement e : d.getAsJsonArray("permissoes")) {
            JsonObject p = e.getAsJsonObject();
            if (!b(p, "curinga") && !s(p, "nome").contains("<")) permissoes++;
        }
        String versao = s(d, "versao");

        // ---- README.md (usuário)
        Path readme = raiz.resolve("README.md");
        String r = Files.readString(readme, StandardCharsets.UTF_8);
        r = trocar(r, "totais", "**Versão " + versao + " · " + modulos.size() + " módulos · " + comandos + " comandos · " + permissoes
                + " permissões · Português e Inglês**");
        r = trocar(r, "modulos", modulos(d, modulos, desligadosPorPadrao(raiz)));
        r = trocar(r, "comandos", comandos(modulos, geral));
        r = trocar(r, "permissoes", permissoes(d, modulos, pacotes));
        Files.writeString(readme, r, StandardCharsets.UTF_8);

        // ---- README_DEV.md (só os totais)
        Path dev = raiz.resolve("README_DEV.md");
        if (Files.isRegularFile(dev)) {
            String t = Files.readString(dev, StandardCharsets.UTF_8);
            t = t.replaceAll("Versão atual: [^ ·*]+ · \\d+ módulos · \\d+ comandos · \\d+ permissões",
                    Matcher.quoteReplacement("Versão atual: " + versao + " · " + modulos.size() + " módulos · " + comandos + " comandos · " + permissoes + " permissões"));
            Files.writeString(dev, t, StandardCharsets.UTF_8);
        }
        System.out.println("README.md e README_DEV.md atualizados: " + modulos.size() + " módulos, " + comandos + " comandos, " + permissoes + " permissões.");
    }

    // ------------------------------------------------------------------ seções

    /** Módulos que vêm desligados numa instalação nova (config.yml do plugin, seção modulos:). */
    static java.util.Set<String> desligadosPorPadrao(Path raiz) throws IOException {
        java.util.Set<String> l = new java.util.HashSet<>();
        Path cfg = raiz.resolve("src/main/resources/config.yml");
        if (!Files.isRegularFile(cfg)) return l;
        boolean dentro = false;
        for (String linha : Files.readAllLines(cfg, StandardCharsets.UTF_8)) {
            if (linha.startsWith("modulos:")) { dentro = true; continue; }
            if (dentro && !linha.isBlank() && !linha.startsWith(" ") && !linha.startsWith("#")) break;
            Matcher m = Pattern.compile("^ {2}([a-z0-9_-]+):\\s*false\\b").matcher(linha);
            if (dentro && m.find()) l.add(m.group(1));
        }
        return l;
    }

    static String modulos(JsonObject d, List<JsonObject> modulos, java.util.Set<String> desligados) {
        StringBuilder sb = new StringBuilder();
        for (JsonElement e : d.getAsJsonArray("categorias")) {
            String cat = s(e.getAsJsonObject(), "nome");
            List<JsonObject> daqui = modulos.stream().filter(m -> s(m, "categoria").equals(cat)).toList();
            if (daqui.isEmpty()) continue;
            sb.append("### ").append(ICONES_CATEGORIA.getOrDefault(cat, "•")).append(' ').append(cat).append("\n\n");
            sb.append("*").append(md(s(e.getAsJsonObject(), "descricao"))).append("*\n\n");
            sb.append("| Módulo | O que faz | Comandos |\n|---|---|---|\n");
            for (JsonObject m : daqui) {
                List<String> cmds = new ArrayList<>();
                for (JsonElement c : m.getAsJsonArray("comandos")) if (b(c.getAsJsonObject(), "ligado")) cmds.add("`/" + s(c.getAsJsonObject(), "nome") + "`");
                String lista = cmds.size() > 6 ? String.join(" ", cmds.subList(0, 6)) + " <sub>+" + (cmds.size() - 6) + "</sub>" : String.join(" ", cmds);
                sb.append("| ").append(ICONES.getOrDefault(s(m, "id"), "•")).append(" **").append(md(s(m, "nome"))).append("**")
                        .append(desligados.contains(s(m, "id")) ? " <sub>(vem desligado)</sub>" : "")
                        .append(" | ").append(md(s(m, "resumo"))).append(" | ").append(lista).append(" |\n");
            }
            sb.append('\n');
        }
        return sb.toString().strip();
    }

    static String comandos(List<JsonObject> modulos, JsonObject geral) {
        StringBuilder sb = new StringBuilder();
        List<JsonObject> todos = new ArrayList<>(modulos);
        if (geral != null) todos.add(geral);
        for (JsonObject m : todos) {
            List<JsonObject> cmds = new ArrayList<>();
            for (JsonElement c : m.getAsJsonArray("comandos")) if (b(c.getAsJsonObject(), "ligado")) cmds.add(c.getAsJsonObject());
            if (cmds.isEmpty()) continue;
            String nome = s(m, "id").equals("geral") ? "Administração do plugin" : s(m, "nome");
            sb.append("<details>\n<summary><b>").append(ICONES.getOrDefault(s(m, "id"), "•")).append(' ').append(html(nome))
                    .append("</b> — ").append(cmds.size()).append(cmds.size() == 1 ? " comando" : " comandos").append("</summary>\n\n");
            sb.append("| Comando | Para que serve | Permissão |\n|---|---|---|\n");
            for (JsonObject c : cmds) {
                String uso = s(c, "uso").isBlank() ? "" : " " + s(c, "uso");
                StringBuilder linha = new StringBuilder("| `/").append(codigo(s(c, "nome") + uso)).append('`');
                JsonArray ap = c.getAsJsonArray("apelidos");
                if (ap != null && !ap.isEmpty()) {
                    List<String> l = new ArrayList<>();
                    for (JsonElement x : ap) l.add("/" + x.getAsString());
                    linha.append("<br><sub>também: ").append(md(String.join(", ", l))).append("</sub>");
                }
                String perm = s(c, "permissao");
                linha.append(" | ").append(md(s(c, "descricao"))).append(" | ").append(perm.isBlank() ? "todos" : "`" + perm + "`").append(" |");
                sb.append(linha).append('\n');
            }
            sb.append("\n</details>\n");
        }
        return sb.toString().strip();
    }

    static String permissoes(JsonObject d, List<JsonObject> modulos, Map<String, String> pacotes) {
        Map<String, List<JsonObject>> porModulo = new LinkedHashMap<>();
        for (JsonElement e : d.getAsJsonArray("permissoes")) {
            JsonObject p = e.getAsJsonObject();
            porModulo.computeIfAbsent(s(p, "modulo"), k -> new ArrayList<>()).add(p);
        }
        StringBuilder sb = new StringBuilder();
        List<String> ordem = new ArrayList<>();
        for (JsonObject m : modulos) ordem.add(s(m, "id"));
        ordem.add("geral");
        for (String id : ordem) {
            List<JsonObject> l = porModulo.get(id);
            if (l == null || l.isEmpty()) continue;
            String nome = id.equals("geral") ? "Gerais" : modulos.stream().filter(m -> s(m, "id").equals(id)).map(m -> s(m, "nome")).findFirst().orElse(id);
            String curinga = l.stream().filter(p -> b(p, "curinga") && s(p, "nome").endsWith(".*")).map(p -> s(p, "nome")).findFirst().orElse(null);
            long reais = l.stream().filter(p -> !b(p, "curinga")).count();
            sb.append("<details>\n<summary><b>").append(ICONES.getOrDefault(id, "•")).append(' ').append(html(nome)).append("</b> — ")
                    .append(reais).append(reais == 1 ? " permissão" : " permissões")
                    .append(curinga != null ? " · tudo do módulo: <code>" + curinga + "</code>" : "").append("</summary>\n\n");
            sb.append("| Permissão | O que libera | A partir do pacote |\n|---|---|---|\n");
            for (JsonObject p : l) {
                if (b(p, "curinga")) continue;
                String g = s(p, "grupo");
                String pacote = g.isBlank() ? "— <sub>(dar à parte)</sub>" : pacotes.getOrDefault(g, g);
                sb.append("| `").append(codigo(s(p, "nome"))).append("` | ").append(md(s(p, "descricao"))).append(" | ").append(pacote).append(" |\n");
            }
            sb.append("\n</details>\n");
        }
        return sb.toString().strip();
    }

    // ------------------------------------------------------------------ utilidades

    /** Troca o conteúdo entre <!-- gerado:nome --> e <!-- /gerado:nome -->. */
    static String trocar(String texto, String nome, String conteudo) {
        Pattern p = Pattern.compile("(<!-- gerado:" + nome + " -->)(.*?)(<!-- /gerado:" + nome + " -->)", Pattern.DOTALL);
        Matcher m = p.matcher(texto);
        if (!m.find()) {
            System.err.println("Aviso: marcador gerado:" + nome + " não está no README.md");
            return texto;
        }
        return m.replaceFirst(Matcher.quoteReplacement(m.group(1) + "\n" + conteudo + "\n" + m.group(3)));
    }

    static JsonObject dados(String html) {
        int i = html.indexOf("const DADOS = ");
        if (i < 0) throw new IllegalStateException("o arquivo não tem os dados da documentação");
        int fim = html.indexOf('\n', i);
        String json = html.substring(i + "const DADOS = ".length(), fim).trim();
        if (json.endsWith(";")) json = json.substring(0, json.length() - 1);
        return JsonParser.parseString(json).getAsJsonObject();
    }

    static Path maisNovo(Path pasta) throws IOException {
        if (!Files.isDirectory(pasta)) return null;
        try (Stream<Path> s = Files.walk(pasta, 4)) {
            return s.filter(p -> p.getFileName().toString().equals("DOCUMENTACAO.html"))
                    .max((x, y) -> Long.compare(x.toFile().lastModified(), y.toFile().lastModified())).orElse(null);
        }
    }

    static String s(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    static boolean b(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && !e.isJsonNull() && e.getAsBoolean();
    }

    /** Texto comum dentro de uma tabela: sem quebrar a tabela nem virar HTML. */
    static String md(String t) {
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("|", "\\|").replace("\n", " ").replace("`", "'");
    }

    /** Texto dentro de `código` numa tabela: só o | precisa de escape. */
    static String codigo(String t) {
        return t.replace("|", "\\|").replace("`", "'");
    }

    static String html(String t) {
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
