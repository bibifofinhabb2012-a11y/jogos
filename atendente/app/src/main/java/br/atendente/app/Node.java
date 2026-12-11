package br.atendente.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * O Node.js dentro do app. O programa node veio do Termux (ferramentas/node_android.py) e fica na pasta de
 * bibliotecas do app como libnode.so: é a única pasta de onde o Android deixa um app rodar um programa.
 * As bibliotecas que o node procura por um nome que não termina em .so (libicuuc.so.76) foram guardadas com .so no fim;
 * aqui o app cria, na pasta nodelib, um atalho com o nome que o node procura.
 * O programa do atendimento (atendente/bot, com as peças do npm) vem no assets/programa.zip e é aberto em files/programa.
 * Um programa mais novo pode chegar depois, sem APK novo (ProgramaNovo): fica em files/programa-baixado.zip.
 * Os dados (banco, conexão do WhatsApp, fotos) ficam em files/dados e não são apagados nas atualizações.
 */
final class Node {
    private Node() {}

    static final int PORTA = 38150;
    static final String ENDERECO = "http://127.0.0.1:" + PORTA;

    static File programa(Context c) { return new File(c.getFilesDir(), "programa"); }
    static File dados(Context c) { return new File(c.getFilesDir(), "dados"); }
    static File links(Context c) { return new File(c.getFilesDir(), "nodelib"); }
    static File registro(Context c) { return new File(c.getFilesDir(), "registro.txt"); }
    static File certificados(Context c) { return new File(c.getFilesDir(), "cacert.pem"); }
    static String pastaLibs(Context c) { return c.getApplicationInfo().nativeLibraryDir; }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("atendente", Context.MODE_PRIVATE); }

    static String asset(Context c, String nome) {
        try (InputStream in = c.getAssets().open(nome)) {
            return new String(ler(in), StandardCharsets.UTF_8).trim();
        } catch (Exception e) { return ""; }
    }

    private static byte[] ler(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[1 << 16];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toByteArray();
    }

    static String versaoDoNode(Context c) { return asset(c, "node.txt"); }

    // ---------- de onde vem o programa: o que veio no app ou o baixado depois (ProgramaNovo) ----------
    static File baixadoZip(Context c) { return new File(c.getFilesDir(), "programa-baixado.zip"); }
    static File baixadoTxt(Context c) { return new File(c.getFilesDir(), "programa-baixado.txt"); }

    /** "1733700000-abc1234" -> 1733700000 (segundos do commit: maior = mais novo). */
    static long numero(String versao) {
        try { return Long.parseLong(versao.trim().split("-")[0]); } catch (Exception e) { return 0; }
    }

    static String versaoBaixada(Context c) {
        try { return new String(java.nio.file.Files.readAllBytes(baixadoTxt(c).toPath()), StandardCharsets.UTF_8).trim(); }
        catch (Exception e) { return ""; }
    }

    /** Usa o baixado só se for mais novo que o que veio no app (um APK novo traz um programa mais novo). */
    static boolean usaBaixado(Context c) {
        return baixadoZip(c).exists() && numero(versaoBaixada(c)) > numero(asset(c, "programa.txt"));
    }

    /** A versão do programa em uso. */
    static String versaoPrograma(Context c) { return usaBaixado(c) ? versaoBaixada(c) : asset(c, "programa.txt"); }

    /** O programa baixado deu problema: volta para o que veio no app e não baixa essa versão de novo. */
    static synchronized void descartarBaixado(Context c) {
        String v = versaoBaixada(c);
        if (!v.isEmpty()) prefs(c).edit().putString("programaRuim", v).apply();
        baixadoZip(c).delete();
        baixadoTxt(c).delete();
    }

    /** Abre o programa e cria os atalhos das bibliotecas, se esta versão do app ainda não fez isso. */
    static synchronized void preparar(Context c) throws Exception {
        long codigo = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        boolean baixado = usaBaixado(c);
        String versao = codigo + "|" + versaoPrograma(c) + "|" + versaoDoNode(c) + "|" + pastaLibs(c);
        File prog = programa(c);
        if (versao.equals(prefs(c).getString("preparado", "")) && new File(prog, "src/index.js").exists() && links(c).isDirectory()) return;

        apagar(prog);
        File tmp = new File(c.getFilesDir(), "programa.tmp");
        apagar(tmp);
        tmp.mkdirs();
        String base = tmp.getCanonicalPath() + File.separator;
        try (ZipInputStream z = new ZipInputStream(baixado ? new java.io.FileInputStream(baixadoZip(c)) : c.getAssets().open("programa.zip"))) {
            ZipEntry e;
            byte[] b = new byte[1 << 16];
            while ((e = z.getNextEntry()) != null) {
                File f = new File(tmp, e.getName());
                if (!f.getCanonicalPath().startsWith(base)) continue; // nada fora da pasta
                if (e.isDirectory()) { f.mkdirs(); continue; }
                File pai = f.getParentFile();
                if (pai != null) pai.mkdirs();
                try (OutputStream o = new FileOutputStream(f)) { int n; while ((n = z.read(b)) > 0) o.write(b, 0, n); }
            }
        }
        if (!new File(tmp, "src/index.js").exists()) { if (baixado) descartarBaixado(c); throw new Exception("o programa do atendimento não veio inteiro."); }
        if (!tmp.renameTo(prog)) throw new Exception("não consegui guardar o programa.");

        try (InputStream in = c.getAssets().open("cacert.pem"); OutputStream o = new FileOutputStream(certificados(c))) { o.write(ler(in)); }

        File l = links(c);
        apagar(l);
        l.mkdirs();
        Pattern p = Pattern.compile("^(lib.+\\.so\\.[0-9.]+)\\.so$");
        File[] fs = new File(pastaLibs(c)).listFiles();
        if (fs == null || !new File(pastaLibs(c), "libnode.so").exists()) throw new Exception("o Node.js não veio dentro do app.");
        for (File f : fs) {
            Matcher m = p.matcher(f.getName());
            if (m.matches()) {
                File destino = new File(l, m.group(1));
                try { java.nio.file.Files.deleteIfExists(destino.toPath()); } catch (Exception e) { destino.delete(); } // idempotente: nunca EEXIST
                Os.symlink(f.getAbsolutePath(), destino.getAbsolutePath());
            }
        }
        dados(c).mkdirs();
        prefs(c).edit().putString("preparado", versao).apply();
    }

    static void apagar(File f) {
        if (f == null) return;
        java.nio.file.Path path = f.toPath();
        boolean link = java.nio.file.Files.isSymbolicLink(path);
        // Cuidado: f.exists() segue o symlink, então um atalho pendurado (alvo sumiu, p.ex. depois de
        // atualizar o app) daria "não existe" e não seria apagado — e o próximo symlink falharia com EEXIST.
        if (!link && !f.exists()) return;
        if (!link && f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File x : fs) apagar(x);
        }
        try { java.nio.file.Files.deleteIfExists(path); } catch (Exception e) { f.delete(); }
    }

    /** O comando node com o ambiente certo, rodando na pasta do programa. */
    static ProcessBuilder comando(Context c, String... args) {
        List<String> l = new ArrayList<>();
        l.add(new File(pastaLibs(c), "libnode.so").getAbsolutePath());
        l.add("--disable-warning=ExperimentalWarning");
        l.addAll(Arrays.asList(args));
        ProcessBuilder pb = new ProcessBuilder(l);
        pb.directory(programa(c));
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("LD_LIBRARY_PATH", links(c).getAbsolutePath() + ":" + pastaLibs(c));
        env.put("HOME", c.getFilesDir().getAbsolutePath());
        env.put("TMPDIR", c.getCacheDir().getAbsolutePath());
        env.put("PASTA_DADOS", dados(c).getAbsolutePath());
        env.put("PORTA", String.valueOf(PORTA));
        env.put("HOST", "127.0.0.1");
        env.put("ENDERECO_PUBLICO", "http://localhost:" + PORTA);
        env.put("SSL_CERT_FILE", certificados(c).getAbsolutePath());
        env.put("NODE_EXTRA_CA_CERTS", certificados(c).getAbsolutePath());
        env.put("TZ", TimeZone.getDefault().getID()); // o Android não tem /etc/localtime: sem isso, "hoje" seria no horário de Londres
        env.put("FUSO", TimeZone.getDefault().getID()); // o fuso dos envios programados e das datas do painel
        env.put("LANG", "pt_BR.UTF-8");
        return pb;
    }

    /** Roda um script do programa (criar usuário, ajustes) e espera. Devolve a saída; erro se não deu certo. */
    static String rodar(Context c, Map<String, String> extra, String... args) throws Exception {
        preparar(c);
        ProcessBuilder pb = comando(c, args);
        if (extra != null) pb.environment().putAll(extra);
        Process p = pb.start();
        StringBuilder s = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String linha;
            while ((linha = r.readLine()) != null) s.append(linha).append('\n');
        }
        if (!p.waitFor(90, TimeUnit.SECONDS)) { p.destroy(); throw new Exception("o programa demorou demais."); }
        if (p.exitValue() != 0) throw new Exception(s.toString().trim().isEmpty() ? "o programa saiu com erro " + p.exitValue() : s.toString().trim());
        return s.toString().trim();
    }
}
