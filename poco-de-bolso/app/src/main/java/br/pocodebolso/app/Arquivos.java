package br.pocodebolso.app;

import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Maiores, repetidos, busca, pastas, compactar e lixeira. Apagar aqui sempre passa pela lixeira. */
final class Arquivos {
    final MainActivity t;
    Arquivos(MainActivity t) { this.t = t; }
    interface Filtro { boolean serve(File f); }

    static File raiz() { return Environment.getExternalStorageDirectory(); }
    static File lixeira() { return new File(raiz(), "PocoDeBolso/Lixeira"); }

    boolean temAcesso() { return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() : t.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == android.content.pm.PackageManager.PERMISSION_GRANTED; }
    void pedirAcesso() {
        if (Build.VERSION.SDK_INT < 30) { t.requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE"}, 2); return; }
        t.confirmar("Para ver os arquivos, preciso da permissão de acesso a todos os arquivos. Abrir a tela dela?", "Abrir", () -> {
            try { t.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + t.getPackageName()))); } catch (Exception e) { t.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
        });
    }

    List<File> listar(Filtro q) {
        List<File> r = new ArrayList<>(); ArrayDeque<File> p = new ArrayDeque<>(); p.add(raiz());
        String lix = lixeira().getPath();
        while (!p.isEmpty()) {
            File[] l = p.poll().listFiles();
            if (l == null) continue;
            for (File f : l) { if (f.isDirectory()) { if (!f.getPath().equals(lix) && !ehLink(f)) p.add(f); } else if (q.serve(f)) r.add(f); }
        }
        return r;
    }
    private static boolean ehLink(File f) { try { return java.nio.file.Files.isSymbolicLink(f.toPath()); } catch (Exception e) { return false; } }
    static String curto(File f) { String p = f.getPath(), r = raiz().getPath() + "/"; return p.startsWith(r) ? p.substring(r.length()) : p; }

    void pagina() {
        t.abrir("Arquivos", () -> {
            if (!temAcesso()) { t.texto("Falta a permissão de acesso aos arquivos."); t.botao("Dar a permissão", true, this::pedirAcesso); return; }
            t.texto("Livre: " + Leitores.tamanho(Celular.livre()) + ".");
            t.botao("Maiores arquivos", () -> t.fazer("Procurando.", () -> { List<File> l = listar(f -> f.length() > 10L << 20); l.sort((a, b) -> Long.compare(b.length(), a.length())); return l; }, l -> lista("Maiores arquivos", l)));
            t.botao("Repetidos", this::repetidos);
            t.botao("Procurar pelo nome", () -> t.perguntar("Parte do nome", "", false, s -> t.fazer("Procurando.", () -> { List<File> l = listar(f -> f.getName().toLowerCase(Locale.ROOT).contains(s.toLowerCase(Locale.ROOT))); l.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified())); return l; }, l -> lista("Arquivos com " + s, l))));
            t.botao("Tamanho das pastas", () -> pastas(raiz()));
            t.botao("Relatório do armazenamento", () -> t.fazer("Montando.", this::relatorio, s -> t.resultado("Armazenamento", s)));
            t.botao("Lixeira", this::verLixeira);
        });
    }
    private void lista(String nome, List<File> l) {
        t.abrir(nome, () -> {
            l.removeIf(f -> !f.exists());
            long s = 0; for (File f : l) s += f.length();
            t.texto(l.isEmpty() ? "Nenhum arquivo." : l.size() + " arquivos, " + Leitores.tamanho(s) + "." + (l.size() > 150 ? " Mostro os 150 primeiros." : ""));
            for (int i = 0; i < Math.min(150, l.size()); i++) { File f = l.get(i); t.entrada(f.getName(), Leitores.tamanho(f.length()) + ", " + Dados.data(f.lastModified()).substring(0, 10) + ", em " + curto(f.getParentFile()), () -> um(f)); }
        });
    }
    private void um(File f) {
        t.escolher(f.getName(), new String[]{"Mandar para a lixeira", "Compactar em zip", "Falar o caminho completo", "Copiar o caminho"}, k -> {
            if (k == 0) t.confirmar("Mandar " + f.getName() + " para a lixeira? Dá para devolver depois.", "Mandar", () -> t.fazer(null, () -> paraLixeira(f), e -> { t.redesenhar(); t.falar(e.isEmpty() ? "Está na lixeira. O espaço só volta quando ela for esvaziada." : "Não deu: " + e); }));
            if (k == 1) t.fazer("Compactando.", () -> compactar(f), z -> t.falar("Pronto: " + z.getName() + ", " + Leitores.tamanho(z.length()) + "."));
            if (k == 2) t.falar(curto(f));
            if (k == 3) t.copiar(f.getPath());
        });
    }

    // ---------------------------------------------------------------- lixeira

    /** O nome guarda de onde veio, para devolver ao mesmo lugar. */
    private String paraLixeira(File f) {
        lixeira().mkdirs();
        try { new File(lixeira(), ".nomedia").createNewFile(); } catch (Exception e) { /* só evita aparecer na galeria */ }
        File d = new File(lixeira(), Long.toString(System.currentTimeMillis(), 36) + "-" + f.getName());
        String de = f.getPath();
        if (!f.renameTo(d)) return "o Android não deixou mover o arquivo";
        Dados.juntar(t, "lixeira", Dados.obj("arq", d.getName(), "de", de), 5000);
        return "";
    }
    private String origem(String arq) { for (org.json.JSONObject o : Dados.objetos(t, "lixeira")) if (arq.equals(o.optString("arq"))) return o.optString("de"); return null; }
    private void verLixeira() {
        t.abrir("Lixeira", () -> {
            File[] l = lixeira().listFiles((d, n) -> !n.startsWith("."));
            if (l == null || l.length == 0) { t.texto("Vazia."); return; }
            long s = 0; for (File f : l) s += f.length();
            t.texto(l.length + " arquivos, " + Leitores.tamanho(s) + ".");
            t.botao("Esvaziar a lixeira", () -> t.confirmar("Apagar de vez " + l.length + " arquivos? Não dá para desfazer.", "Apagar", () -> { int n = 0; for (File f : l) if (f.delete()) n++; Dados.guardar(t, "lixeira", new org.json.JSONArray()); t.redesenhar(); t.falar(n + " apagados."); }));
            for (File f : l) { String de = origem(f.getName()); t.entrada(f.getName().replaceFirst("^[^-]*-", ""), Leitores.tamanho(f.length()), () -> t.escolher(f.getName().replaceFirst("^[^-]*-", ""), new String[]{"Devolver ao lugar", "Apagar de vez"}, k -> {
                if (k == 1) { t.confirmar("Apagar de vez? Não dá para desfazer.", "Apagar", () -> { f.delete(); t.redesenhar(); t.falar("Apagado."); }); return; }
                File d = de == null ? new File(raiz(), "Download/" + f.getName()) : new File(de);
                if (d.exists()) { t.falar("Já existe um arquivo com esse nome no lugar. Não troquei."); return; }
                if (d.getParentFile() != null) d.getParentFile().mkdirs();
                boolean ok = f.renameTo(d); t.redesenhar(); t.falar(ok ? "Devolvido para " + curto(d.getParentFile()) + "." : "O Android não deixou devolver.");
            })); }
        });
    }

    // ---------------------------------------------------------------- repetidos

    static String assinatura(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) d.update(b, 0, n); }
        return Rede.hex(d.digest());
    }
    /** Grupos de arquivos idênticos byte a byte, o mais velho primeiro. */
    static List<List<File>> agrupar(List<File> l) {
        Map<Long, List<File>> t = new LinkedHashMap<>(); Map<String, List<File>> h = new LinkedHashMap<>();
        for (File f : l) t.computeIfAbsent(f.length(), k -> new ArrayList<>()).add(f);
        for (List<File> g : t.values()) if (g.size() > 1) for (File f : g) try { h.computeIfAbsent(assinatura(f), k -> new ArrayList<>()).add(f); } catch (Exception e) { /* não deu para ler */ }
        List<List<File>> r = new ArrayList<>();
        for (List<File> g : h.values()) if (g.size() > 1) { g.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified())); r.add(g); }
        r.sort((a, b) -> Long.compare(b.get(0).length() * (b.size() - 1), a.get(0).length() * (a.size() - 1)));
        return r;
    }
    private void repetidos() {
        String android = new File(raiz(), "Android").getPath() + "/";
        t.fazer("Comparando os arquivos. Pode demorar.", () -> agrupar(listar(f -> f.length() > 100_000 && !f.getPath().startsWith(android))), g -> t.abrir("Repetidos", () -> {
            for (List<File> x : g) x.removeIf(f -> !f.exists());
            g.removeIf(x -> x.size() < 2);
            long s = 0; int n = 0; for (List<File> x : g) { s += x.get(0).length() * (x.size() - 1); n += x.size() - 1; }
            if (g.isEmpty()) { t.texto("Nenhum repetido."); return; }
            final int total = n;
            t.texto(n + " cópias sobrando, " + Leitores.tamanho(s) + ". Fica sempre o mais antigo de cada grupo. A pasta Android, dos apps, ficou de fora.");
            t.botao("Mandar todas as cópias para a lixeira", true, () -> t.confirmar("Mandar " + total + " cópias para a lixeira? Fica um arquivo de cada.", "Mandar", () -> t.fazer("Movendo.", () -> { int q = 0; for (List<File> x : g) for (int i = 1; i < x.size(); i++) if (paraLixeira(x.get(i)).isEmpty()) q++; return q; }, q -> { t.redesenhar(); t.falar(q + " na lixeira."); })));
            for (int i = 0; i < Math.min(80, g.size()); i++) { List<File> x = g.get(i); t.entrada(x.get(0).getName(), x.size() + " iguais de " + Leitores.tamanho(x.get(0).length()), () -> lista("Iguais", new ArrayList<>(x))); }
        }));
    }

    // ---------------------------------------------------------------- pastas, zip, relatório

    private static long somar(File d) { long s = 0; File[] l = d.listFiles(); if (l != null) for (File f : l) s += f.isDirectory() ? (ehLink(f) ? 0 : somar(f)) : f.length(); return s; }
    private void pastas(File d) {
        t.fazer("Somando.", () -> { List<Object[]> r = new ArrayList<>(); File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isDirectory()) r.add(new Object[]{f, somar(f)}); r.sort((a, b) -> Long.compare((Long) b[1], (Long) a[1])); return r; }, l -> t.abrir(d.equals(raiz()) ? "Pastas" : d.getName(), () -> {
            if (!d.equals(raiz())) t.botao("Compactar esta pasta em zip", () -> t.fazer("Compactando.", () -> compactar(d), z -> t.falar("Pronto: " + z.getName() + ", na pasta PocoDeBolso.")));
            File[] fs = d.listFiles(File::isFile);
            if (fs != null && fs.length > 0) t.entrada("Arquivos soltos aqui", "" + fs.length, () -> { List<File> x = new ArrayList<>(java.util.Arrays.asList(fs)); x.sort((a, b) -> Long.compare(b.length(), a.length())); lista("Arquivos em " + d.getName(), x); });
            if (l.isEmpty()) t.texto("Sem pastas dentro.");
            for (Object[] x : l) t.entrada(((File) x[0]).getName(), Leitores.tamanho((Long) x[1]), () -> pastas((File) x[0]));
        }));
    }
    File compactar(File f) throws Exception {
        File p = new File(raiz(), "PocoDeBolso"); p.mkdirs();
        File z = new File(p, f.getName().replaceFirst("\\.[^.]{1,5}$", "") + "-" + Erros.instante() + ".zip");
        try (ZipOutputStream o = new ZipOutputStream(new FileOutputStream(z))) { por(o, f, f.getName(), z); } catch (Exception e) { z.delete(); throw e; }
        return z;
    }
    private static void por(ZipOutputStream o, File f, String nome, File fora) throws Exception {
        if (f.equals(fora) || ehLink(f)) return;
        if (f.isDirectory()) { File[] l = f.listFiles(); if (l != null) for (File x : l) por(o, x, nome + "/" + x.getName(), fora); return; }
        o.putNextEntry(new ZipEntry(nome));
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
        o.closeEntry();
    }
    private String relatorio() {
        List<File> l = listar(f -> true); long s = 0; Map<String, long[]> p = new LinkedHashMap<>();
        for (File f : l) { s += f.length(); String c = curto(f); int i = c.indexOf('/'); long[] x = p.computeIfAbsent(i < 0 ? "(solto na raiz)" : c.substring(0, i), k -> new long[2]); x[0] += f.length(); x[1]++; }
        StringBuilder b = new StringBuilder("Livre: " + Leitores.tamanho(Celular.livre()) + ". Arquivos: " + l.size() + ", " + Leitores.tamanho(s) + ".\n\nMaiores pastas:\n");
        List<Map.Entry<String, long[]>> ps = new ArrayList<>(p.entrySet()); ps.sort((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0]));
        for (int i = 0; i < Math.min(20, ps.size()); i++) b.append(ps.get(i).getKey()).append(": ").append(Leitores.tamanho(ps.get(i).getValue()[0])).append(", ").append(ps.get(i).getValue()[1]).append(" arquivos\n");
        l.sort((x, y) -> Long.compare(y.length(), x.length()));
        b.append("\nTrinta maiores arquivos:\n");
        for (int i = 0; i < Math.min(30, l.size()); i++) b.append(Leitores.tamanho(l.get(i).length())).append(": ").append(curto(l.get(i))).append("\n");
        return b.toString();
    }

    /** Grava em Downloads sem precisar de permissão. Devolve o nome. */
    String salvarTexto(String titulo, String s) throws Exception {
        String n = titulo.replaceAll("[^\\p{L}\\d _.-]", "").trim() + "-" + Erros.instante() + ".txt";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues(); v.put(MediaStore.MediaColumns.DISPLAY_NAME, n); v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            Uri u = t.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new Exception("o Android não criou o arquivo");
            try (OutputStream o = t.getContentResolver().openOutputStream(u)) { if (o == null) throw new Exception("não consegui gravar"); o.write(s.getBytes(StandardCharsets.UTF_8)); }
        } else Dados.escrever(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), n), s);
        return n;
    }
}
