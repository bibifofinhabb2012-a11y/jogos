package br.dobi.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * O Node.js dentro do app, para o bot do WhatsApp (dobi/bot). Reaproveita o jeito do Atendente:
 * o programa node vem do Termux (ferramentas/node_android.py) e fica na pasta de bibliotecas como libnode.so
 * (a única pasta de onde o Android deixa um app rodar um programa). As libs que o node procura por um nome que
 * não termina em .so ganharam .so no fim; aqui o app cria, na pasta nodelib, atalhos com o nome certo.
 * O bot (com as peças do npm) vem em assets/programa.zip e é aberto em files/programa.
 * Os dados (conexão do WhatsApp) ficam em files/dados e não são apagados nas atualizações.
 *
 * AVISO: o WhatsApp por Baileys é NÃO OFICIAL e pode derrubar o número. O app avisa antes de parear.
 */
final class Node {
    private Node() {}

    static final int PORTA = 38170; // diferente do Atendente (38150), para os dois coexistirem
    static final String ENDERECO = "http://127.0.0.1:" + PORTA;

    static File programa(Context c) { return new File(c.getFilesDir(), "programa"); }
    static File dados(Context c) { return new File(c.getFilesDir(), "dados"); }
    static File links(Context c) { return new File(c.getFilesDir(), "nodelib"); }
    static File registro(Context c) { return new File(c.getFilesDir(), "registro-whatsapp.txt"); }
    static File certificados(Context c) { return new File(c.getFilesDir(), "cacert.pem"); }
    static String pastaLibs(Context c) { return c.getApplicationInfo().nativeLibraryDir; }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("dobi", Context.MODE_PRIVATE); }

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

    /** true se o Node.js (libnode.so) veio dentro do app (só no APK do fluxo, nunca compilando aqui na máquina). */
    static boolean disponivel(Context c) { return new File(pastaLibs(c), "libnode.so").exists(); }

    /** Abre o programa e cria os atalhos das bibliotecas, se esta versão do app ainda não fez isso. */
    static synchronized void preparar(Context c) throws Exception {
        long codigo = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        String versao = codigo + "|" + asset(c, "programa.txt") + "|" + versaoDoNode(c) + "|" + pastaLibs(c);
        File prog = programa(c);
        if (versao.equals(prefs(c).getString("preparadoWhatsapp", "")) && new File(prog, "src/index.js").exists() && links(c).isDirectory()) return;

        apagar(prog);
        File tmp = new File(c.getFilesDir(), "programa.tmp");
        apagar(tmp);
        tmp.mkdirs();
        String base = tmp.getCanonicalPath() + File.separator;
        try (ZipInputStream z = new ZipInputStream(c.getAssets().open("programa.zip"))) {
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
        if (!new File(tmp, "src/index.js").exists()) throw new Exception("o programa do WhatsApp não veio inteiro.");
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
                try { java.nio.file.Files.deleteIfExists(destino.toPath()); } catch (Exception e) { destino.delete(); }
                Os.symlink(f.getAbsolutePath(), destino.getAbsolutePath());
            }
        }
        dados(c).mkdirs();
        prefs(c).edit().putString("preparadoWhatsapp", versao).apply();
    }

    static void apagar(File f) {
        if (f == null) return;
        java.nio.file.Path path = f.toPath();
        boolean link = java.nio.file.Files.isSymbolicLink(path);
        // f.exists() segue o symlink: um atalho pendurado (alvo sumiu depois de atualizar) daria "não existe"
        // e não seria apagado, e o próximo symlink falharia com EEXIST.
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
        env.put("SSL_CERT_FILE", certificados(c).getAbsolutePath());
        env.put("NODE_EXTRA_CA_CERTS", certificados(c).getAbsolutePath());
        env.put("TZ", TimeZone.getDefault().getID());
        env.put("LANG", "pt_BR.UTF-8");
        return pb;
    }
}
