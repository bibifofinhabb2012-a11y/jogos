package br.pocodebolso.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.widget.CheckBox;
import android.widget.EditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Instala APK: pelo Shizuku, sem perguntar e com opções, ou pelo instalador do Android, que pode pedir confirmação. */
final class Instalador {
    final MainActivity t;
    Instalador(MainActivity t) { this.t = t; }

    static final class Opcoes { boolean permissoes, antigo, voltar, teste, loja, soEu = true; }

    static File pasta(Context c) { File p = new File(c.getExternalFilesDir(null), "instalar"); p.mkdirs(); return p; }
    static void limpar(Context c) { apagar(pasta(c)); }
    static void apagar(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) apagar(x); f.delete(); }

    /** Fora da linha principal. Vazio se instalou; senão o motivo. Vários arquivos = partes do mesmo app. */
    static String instalar(Context c, List<File> apks, Opcoes o) {
        if (apks.isEmpty()) return "não há APK para instalar";
        if (Shell.pronto()) {
            String r = peloShizuku(apks, o);
            if (r.isEmpty()) return "";
            // o HyperOS barra o adb quando Instalar via USB está desligado: aí vale o caminho normal
            if (!r.contains("USER_RESTRICTED") && !r.contains("Permission denied") && !r.contains("Unable to open")) return Leitores.explicarInstalacao(r);
        } else if (o != null && (o.permissoes || o.antigo || o.voltar || o.teste || o.loja)) return "essas opções precisam do Shizuku ligado";
        return peloAndroid(c, apks);
    }

    static String opcoesPm(Opcoes o) {
        if (o == null) o = new Opcoes();
        return "-r" + (o.permissoes ? " -g" : "") + (o.antigo ? " --bypass-low-target-sdk-block" : "") + (o.voltar ? " -d" : "") + (o.teste ? " -t" : "")
                + (o.loja ? " -i com.android.vending" : "") + (o.soEu ? " --user 0" : "");
    }

    private static String peloShizuku(List<File> apks, Opcoes o) {
        // o pm não lê /sdcard em todo aparelho: passa por /data/local/tmp, que é do shell
        String d = "/data/local/tmp/pocodebolso";
        StringBuilder s = new StringBuilder("rm -rf " + d + "; mkdir -p " + d + " && ");
        long total = 0;
        for (int i = 0; i < apks.size(); i++) { s.append("cp ").append(Leitores.aspas(apks.get(i).getAbsolutePath())).append(" ").append(d).append("/").append(i).append(".apk && "); total += apks.get(i).length(); }
        if (apks.size() == 1) s.append("pm install ").append(opcoesPm(o)).append(" ").append(d).append("/0.apk");
        else {
            s.append("id=$(pm install-create ").append(opcoesPm(o)).append(" -S ").append(total).append(" | grep -o '\\[[0-9]*\\]' | tr -d '[]') && ");
            for (int i = 0; i < apks.size(); i++) s.append("pm install-write -S ").append(apks.get(i).length()).append(" $id p").append(i).append(".apk ").append(d).append("/").append(i).append(".apk && ");
            s.append("pm install-commit $id");
        }
        s.append("\nrm -rf ").append(d);
        Shell.Saida r = Shell.rodar(s.toString(), 300, 100_000);
        return Pattern.compile("(?m)^Success").matcher(r.texto).find() ? "" : r.texto.isEmpty() ? "falhou sem dizer o motivo" : r.texto;
    }

    private static String peloAndroid(Context c, List<File> apks) {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = -1;
        try {
            if (!c.getPackageManager().canRequestPackageInstalls()) return "falta deixar o Poco de Bolso instalar apps. Está em Shizuku e permissões";
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            id = pi.createSession(p);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                for (int i = 0; i < apks.size(); i++) {
                    File f = apks.get(i);
                    try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("p" + i + ".apk", 0, f.length())) {
                        byte[] b = new byte[65536]; int n;
                        while ((n = in.read(b)) > 0) out.write(b, 0, n);
                        s.fsync(out);
                    }
                }
                CountDownLatch e = new CountDownLatch(1);
                InstalaReceiver.sessao = id; InstalaReceiver.resposta = null; InstalaReceiver.espera = e;
                Intent i = new Intent(c, InstalaReceiver.class).putExtra("sessao", id);
                int f = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(c, id, i, f).getIntentSender());
                if (!e.await(5, TimeUnit.MINUTES)) return "o Android não respondeu em 5 minutos";
                return InstalaReceiver.resposta == null ? "o Android não disse o resultado" : InstalaReceiver.resposta;
            }
        } catch (Exception e) {
            if (id >= 0) try { pi.abandonSession(id); } catch (Exception x) { /* já foi */ }
            return Dados.motivo(e);
        }
    }

    // ---------------------------------------------------------------- arquivos

    static String nomeDe(Context c, Uri u) {
        try (Cursor k = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (k != null && k.moveToFirst() && k.getString(0) != null) return k.getString(0); } catch (Exception e) { /* usa o padrão */ }
        return "app.apk";
    }

    /** Copia o que a pessoa escolheu e abre .apks, .apkm e .xapk nas partes. */
    static List<File> preparar(Context c, List<Uri> us) throws Exception {
        limpar(c);
        List<File> r = new ArrayList<>();
        int n = 0;
        for (Uri u : us) {
            File f = new File(pasta(c), "a" + n++ + ".apk");
            try (InputStream in = c.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(f)) {
                if (in == null) throw new Exception("não consegui abrir o arquivo");
                byte[] b = new byte[65536]; int q;
                while ((q = in.read(b)) > 0) o.write(b, 0, q);
            }
            r.addAll(abrirPacote(c, f, n));
        }
        return r;
    }
    static List<File> abrirPacote(Context c, File f, int n) throws Exception {
        List<File> partes = new ArrayList<>();
        boolean apk = false;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) { apk = z.getEntry("AndroidManifest.xml") != null; } catch (Exception e) { throw new Exception("o arquivo não é um APK, ou está estragado"); }
        if (apk) return Collections.singletonList(f);
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e; int k = 0;
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory() || !e.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) continue;
                File p = new File(pasta(c), "b" + n + "-" + k++ + ".apk"); // nome nosso: o de dentro do zip não vira caminho
                try (OutputStream o = new FileOutputStream(p)) { byte[] b = new byte[65536]; int q; while ((q = z.read(b)) > 0) o.write(b, 0, q); }
                partes.add(p);
            }
        }
        f.delete();
        if (partes.isEmpty()) throw new Exception("não achei nenhum APK dentro do arquivo");
        return partes;
    }

    /** "Nome, versão 1.2, pacote x. No celular: 1.1." */
    static String descrever(Context c, List<File> l) {
        PackageManager pm = c.getPackageManager();
        for (File f : l) {
            PackageInfo i = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
            if (i == null || i.applicationInfo == null) continue;
            i.applicationInfo.sourceDir = i.applicationInfo.publicSourceDir = f.getAbsolutePath();
            String s = pm.getApplicationLabel(i.applicationInfo) + ", versão " + i.versionName + ", pacote " + i.packageName + ".";
            try { s += " No celular está a " + pm.getPackageInfo(i.packageName, 0).versionName + "."; } catch (Exception e) { s += " Ainda não está instalado."; }
            return s + (i.applicationInfo.targetSdkVersion < 24 ? " Foi feito para um Android antigo." : "");
        }
        return "Não consegui ler os dados do APK.";
    }

    // ---------------------------------------------------------------- telas

    void pagina() {
        t.abrir("Instalar APK", () -> {
            t.botao("Escolher arquivos", true, () -> t.escolherArquivos(us -> preparado("Lendo os arquivos.", us)));
            t.texto("Aceita APK, várias partes do mesmo app, .apks, .apkm e .xapk.");
            t.botao("Instalar por link", () -> t.perguntar("Endereço https do APK", "https://", false, this::porLink));
            t.botao("Procurar APKs no celular", this::procurar);
            t.botao("Versões guardadas", this::guardados);
        });
    }
    void preparado(String fala, List<Uri> us) { t.fazer(fala, () -> preparar(t, us), this::opcoes); }

    private void porLink(String url) {
        t.fazer("Baixando.", () -> {
            limpar(t);
            File f = new File(pasta(t), "link.apk");
            Rede.baixar(url, f, p -> t.andamento(p + " por cento."));
            return abrirPacote(t, f, 0);
        }, this::opcoes);
    }

    void opcoes(List<File> apks) {
        final Opcoes o = new Opcoes();
        final String quem = descrever(t, apks);
        t.abrir("Instalar com opções", () -> {
            t.texto(quem);
            if (apks.size() > 1) t.texto("São " + apks.size() + " partes.");
            t.botao("Instalar", true, () -> t.fazer("Instalando.", () -> instalar(t, apks, o), r -> {
                if (r.isEmpty()) { Dados.historico(t, "Instalado: " + quem); limpar(t); t.voltarPagina(); t.falar("Instalado."); } else t.falar("Não instalou: " + r);
            }));
            t.secao("Opções, com Shizuku");
            if (!Shell.pronto()) { t.texto("Shizuku " + Shell.estado(t) + ". Sem ele, a instalação é a comum do Android."); return; }
            t.marca("Já dar todas as permissões que o app pede", o.permissoes, l -> o.permissoes = l);
            t.marca("Aceitar app feito para Android antigo", o.antigo, l -> o.antigo = l);
            t.marca("Aceitar app de teste", o.teste, l -> o.teste = l);
            t.marca("Tentar voltar para uma versão mais velha", o.voltar, l -> o.voltar = l);
            t.marca("Marcar como instalado pela Play Store", o.loja, l -> o.loja = l);
            t.marca("Instalar só no usuário principal", o.soEu, l -> o.soEu = l);
        });
    }

    private void procurar() {
        if (!t.arquivos.temAcesso()) { t.arquivos.pedirAcesso(); return; }
        t.fazer("Procurando.", () -> t.arquivos.listar(f -> f.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(apk|apks|apkm|xapk)")), l -> {
            l.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            t.abrir("APKs no celular", () -> {
                t.texto(l.isEmpty() ? "Nenhum APK." : l.size() + " arquivos, do mais novo ao mais velho.");
                for (File f : l) t.botao(f.getName() + ", " + Leitores.tamanho(f.length()) + ", " + Dados.data(f.lastModified()), () -> doCelular(f));
            });
        });
    }
    private void doCelular(File f) { preparado("Lendo o arquivo.", Collections.singletonList(Uri.fromFile(f))); }

    // ---------------------------------------------------------------- versões guardadas

    static File pastaGuardados(Context c) { File p = new File(c.getExternalFilesDir(null), "apks"); p.mkdirs(); return p; }

    /** Copia o APK instalado (e as partes) para poder voltar depois. Não precisa do Shizuku. */
    static String guardar(Context c, String pacote) {
        try {
            PackageInfo i = c.getPackageManager().getPackageInfo(pacote, 0);
            List<File> l = new ArrayList<>();
            l.add(new File(i.applicationInfo.sourceDir));
            if (i.applicationInfo.splitSourceDirs != null) for (String s : i.applicationInfo.splitSourceDirs) l.add(new File(s));
            String nome = pacote + "_" + String.valueOf(i.versionName).replaceAll("[^\\w.-]", "-");
            File f = new File(pastaGuardados(c), nome + (l.size() == 1 ? ".apk" : ".apks"));
            if (l.size() == 1) copiar(l.get(0), f);
            else try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(f))) {
                z.setLevel(0);
                for (File x : l) { z.putNextEntry(new ZipEntry(x.getName())); try (InputStream in = new FileInputStream(x)) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) z.write(b, 0, n); } z.closeEntry(); }
            }
            File[] todos = pastaGuardados(c).listFiles((d, n) -> n.startsWith(pacote + "_")); // guarda as 3 últimas de cada app
            if (todos != null) { java.util.Arrays.sort(todos, (a, b) -> Long.compare(b.lastModified(), a.lastModified())); for (int k = 3; k < todos.length; k++) todos[k].delete(); }
            return "";
        } catch (Exception e) { return Dados.motivo(e); }
    }
    static void copiar(File de, File para) throws Exception {
        try (InputStream in = new FileInputStream(de); OutputStream o = new FileOutputStream(para)) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
    }

    void guardados() {
        t.abrir("Versões guardadas", () -> {
            File[] l = pastaGuardados(t).listFiles();
            if (l == null || l.length == 0) { t.texto("Nada guardado ainda. Ao atualizar pelo app, a versão de antes fica aqui."); return; }
            t.texto("O Android só volta a versão em app de teste. Nos outros, é preciso desinstalar antes, e isso apaga os dados do app.");
            java.util.Arrays.sort(l, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File f : l) t.botao(f.getName().replaceFirst("\\.apks?$", "") + ", " + Leitores.tamanho(f.length()), () -> t.escolher(f.getName(), new String[]{"Instalar", "Apagar esta cópia"}, k -> {
                if (k == 0) doCelular(f); else { f.delete(); t.redesenhar(); t.falar("Cópia apagada."); }
            }));
        });
    }
}
