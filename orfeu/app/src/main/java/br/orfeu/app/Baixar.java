package br.orfeu.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Baixa os motores de voz num serviço com notificação (continua com o app fechado).
 * O andamento vai para a página pelo Ouvinte (MainActivity).
 */
public class Baixar extends Service {
    interface Ouvinte { void andamento(String id, int pct, String estado); }
    static volatile Ouvinte ouvinte;
    static volatile String atual = "";
    static volatile int pctAtual = 0;
    private static final LinkedBlockingQueue<String> fila = new LinkedBlockingQueue<>();
    private Thread trabalhador;

    static void pedir(Context c, String id) {
        if (fila.contains(id) || id.equals(atual)) return;
        fila.add(id);
        Intent i = new Intent(c, Baixar.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static boolean naFila(String id) { return fila.contains(id) || id.equals(atual); }

    private Notification aviso(String texto, int pct) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("baixar", "Baixar vozes", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "baixar") : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Orfeu").setContentText(texto).setOngoing(true);
        if (pct >= 0) b.setProgress(100, pct, false);
        return b.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = aviso("Preparando para baixar", -1);
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, n);
        if (trabalhador == null || !trabalhador.isAlive()) {
            trabalhador = new Thread(this::trabalhar);
            trabalhador.start();
        }
        return START_NOT_STICKY;
    }

    private void trabalhar() {
        String id;
        while ((id = fila.poll()) != null) {
            atual = id;
            Catalogo.Modelo m = Catalogo.achar(id);
            try {
                if (m == null) throw new Exception("motor desconhecido");
                baixarModelo(m);
                Vozes.criarProntas(this, m);
                avisar(id, 100, "pronto");
            } catch (Exception e) {
                avisar(id, -1, "erro: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
            }
            atual = "";
        }
        stopForeground(true);
        stopSelf();
    }

    private void avisar(String id, int pct, String estado) {
        pctAtual = pct;
        Ouvinte o = ouvinte;
        if (o != null) o.andamento(id, pct, estado);
        Catalogo.Modelo m = Catalogo.achar(id);
        String nome = m == null ? id : m.nome;
        getSystemService(NotificationManager.class).notify(1, aviso(nome + ": " + (pct >= 0 && pct < 100 ? pct + "%" : estado), pct >= 0 && pct < 100 ? pct : -1));
    }

    private void baixarModelo(Catalogo.Modelo m) throws Exception {
        File destino = Modelos.pasta(this, m);
        File tmp = new File(Modelos.raiz(this), m.id + ".parcial");
        Modelos.apagar(tmp);
        tmp.mkdirs();
        if (Modelos.embutido(this, m)) {
            copiarDoApp(m, tmp);
            Modelos.apagar(destino);
            if (!tmp.renameTo(destino)) throw new Exception("não consegui guardar o motor");
        } else if (m.pacote != null) {
            File pac = new File(getCacheDir(), m.id + ".tar.bz2");
            baixar(m.pacote, pac, null, m.id, 0, m.extra != null ? 85 : 90);
            avisar(m.id, m.extra != null ? 85 : 90, "abrindo o pacote");
            extrair(pac, tmp);
            pac.delete();
            File dentro = new File(tmp, m.pasta);
            if (!dentro.isDirectory()) throw new Exception("o pacote veio diferente do esperado");
            if (m.extra != null) {
                String nome = m.extra.substring(m.extra.lastIndexOf('/') + 1);
                baixar(m.extra, new File(dentro, nome), null, m.id, 85, 99);
            }
            Modelos.apagar(destino);
            if (!dentro.renameTo(destino)) throw new Exception("não consegui guardar o motor");
            Modelos.apagar(tmp);
        } else {
            String token = getSharedPreferences("orfeu", 0).getString("hf_token", "");
            if (m.precisaToken && token.isEmpty()) throw new Exception("falta o código de acesso do Hugging Face (Chaves)");
            int n = m.arquivosHf.length;
            for (int k = 0; k < n; k++) {
                String a = m.arquivosHf[k];
                baixar(Catalogo.HF + m.repoHf + "/resolve/main/" + a, new File(tmp, a), token.isEmpty() ? null : token, m.id, k * 100 / n, (k + 1) * 100 / n - 1);
            }
            new File(tmp, "voices").mkdirs();
            Modelos.apagar(destino);
            if (!tmp.renameTo(destino)) throw new Exception("não consegui guardar o motor");
        }
        new File(destino, ".pronto").createNewFile();
    }

    /** Orfeu completo: copia o motor de dentro do APK, sem internet. */
    private void copiarDoApp(Catalogo.Modelo m, File para) throws Exception {
        org.json.JSONArray l = Modelos.arquivosEmbutidos(this, m);
        String base = para.getCanonicalPath() + File.separator;
        byte[] b = new byte[1 << 16];
        long ultimoAviso = 0;
        for (int k = 0; k < l.length(); k++) {
            String a = l.getString(k);
            File f = new File(para, a);
            if (!f.getCanonicalPath().startsWith(base)) continue;
            f.getParentFile().mkdirs();
            try (InputStream in = getAssets().open("modelos/" + m.id + "/" + a); OutputStream o = new FileOutputStream(f)) {
                int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
            }
            long agora = System.currentTimeMillis();
            if (agora - ultimoAviso > 1000) { ultimoAviso = agora; avisar(m.id, k * 99 / l.length(), "preparando"); }
        }
        if (m.pacote == null) new File(para, "voices").mkdirs();
    }

    /** Baixa um arquivo, falando o andamento entre de% e ate%. */
    private void baixar(String url, File para, String token, String id, int de, int ate) throws Exception {
        HttpURLConnection c = null;
        for (int salto = 0; salto < 6; salto++) {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setInstanceFollowRedirects(false);
            if (token != null && url.startsWith(Catalogo.HF)) c.setRequestProperty("Authorization", "Bearer " + token);
            int cod = c.getResponseCode();
            if (cod >= 300 && cod < 400) { url = new URL(new URL(url), c.getHeaderField("Location")).toString(); c.disconnect(); continue; }
            if (cod == 401 || cod == 403) throw new Exception(token == null ? "este motor pede o código de acesso do Hugging Face" : "o Hugging Face recusou: aceite os termos na página do modelo (gradium/phonon-40m) e confira o código");
            if (cod != 200) throw new Exception("o servidor respondeu " + cod);
            break;
        }
        long total = c.getContentLengthLong(), lido = 0;
        long ultimoAviso = 0;
        try (InputStream in = new BufferedInputStream(c.getInputStream(), 1 << 16); OutputStream out = new FileOutputStream(para)) {
            byte[] b = new byte[1 << 16];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
                lido += n;
                long agora = System.currentTimeMillis();
                if (total > 0 && agora - ultimoAviso > 1000) {
                    ultimoAviso = agora;
                    avisar(id, de + (int) ((ate - de) * lido / total), "baixando");
                }
            }
        } finally { c.disconnect(); }
        if (total > 0 && lido < total) throw new Exception("o download parou no meio; tente de novo");
    }

    private static void extrair(File pac, File para) throws Exception {
        String base = para.getCanonicalPath() + File.separator;
        try (TarArchiveInputStream t = new TarArchiveInputStream(new BZip2CompressorInputStream(new BufferedInputStream(new FileInputStream(pac), 1 << 16)))) {
            TarArchiveEntry e;
            byte[] b = new byte[1 << 16];
            while ((e = t.getNextEntry()) != null) {
                File f = new File(para, e.getName());
                if (!f.getCanonicalPath().startsWith(base)) continue; // nada fora da pasta
                if (e.isDirectory()) { f.mkdirs(); continue; }
                if (e.isSymbolicLink() || e.isLink()) continue;
                f.getParentFile().mkdirs();
                try (OutputStream o = new FileOutputStream(f)) { int n; while ((n = t.read(b)) > 0) o.write(b, 0, n); }
            }
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
