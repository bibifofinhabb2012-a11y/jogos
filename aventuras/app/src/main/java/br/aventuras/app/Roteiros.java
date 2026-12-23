package br.aventuras.app;

import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import br.aventuras.app.motor.Roteiro;

/** Os roteiros ScriptVox: os que vieram no APK e os que a pessoa abriu, com os arquivos que cada um lê. */
final class Roteiros {
    static final class Item {
        /** Já com o "roteiro-" da frente. */
        final String id, arquivo, titulo;
        final boolean daPessoa;

        Item(String id, String arquivo, String titulo, boolean daPessoa) {
            this.id = id;
            this.arquivo = arquivo;
            this.titulo = titulo;
            this.daPessoa = daPessoa;
        }

        private String pasta() {
            String p = id.substring("roteiro-".length());
            return daPessoa ? p.substring(0, p.indexOf('-')) : p;
        }
    }

    private static final String BASE = "roteiros";
    private static final int LIMITE_ARQUIVO = 5 << 20, LIMITE_TOTAL = 40 << 20, LIMITE_QUANTOS = 400;

    private Roteiros() {
    }

    private static File pastaDaPessoa(Context c) {
        return new File(c.getFilesDir(), BASE);
    }

    static List<Item> lista(Context c) {
        List<Item> r = new ArrayList<>();
        try (InputStream i = c.getAssets().open(BASE + "/indice.txt")) {
            for (String l : new String(tudo(i), StandardCharsets.UTF_8).split("\n")) {
                String[] p = l.trim().split(";", 3);
                if (p.length == 3) r.add(new Item("roteiro-" + p[0], p[1], p[2], false));
            }
        } catch (IOException e) {
            // APK montado sem os roteiros: a lista fica só com os da pessoa
        }
        File[] pastas = pastaDaPessoa(c).listFiles(File::isDirectory);
        if (pastas == null) return r;
        java.util.Arrays.sort(pastas);
        for (File p : pastas) {
            String[] nomes = p.list((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".pro"));
            if (nomes == null) continue;
            java.util.Arrays.sort(nomes);
            for (int k = 0; k < nomes.length; k++) {
                String t = nomes[k].substring(0, nomes[k].length() - 4).replace('_', ' ').trim();
                r.add(new Item("roteiro-" + p.getName() + "-" + k, nomes[k], t, true));
            }
        }
        return r;
    }

    private static Item acha(Context c, String id) {
        for (Item i : lista(c)) if (i.id.equals(id)) return i;
        throw new IllegalArgumentException("este roteiro não está mais no aparelho");
    }

    static Roteiro abre(Context c, String id) {
        Item i = acha(c, id);
        Map<String, String> m = new HashMap<>();
        try {
            if (i.daPessoa) {
                File[] fs = new File(pastaDaPessoa(c), i.pasta()).listFiles(File::isFile);
                if (fs != null) for (File f : fs) m.put(f.getName(), som(f.getName()) ? "" : texto(Files.readAllBytes(f.toPath())));
            } else {
                AssetManager a = c.getAssets();
                String p = BASE + "/" + i.pasta();
                String[] nomes = a.list(p);
                if (nomes != null) for (String n : nomes) try (InputStream e = a.open(p + "/" + n)) {
                    m.put(n, som(n) ? "" : texto(tudo(e)));
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("não consegui ler o roteiro: " + e.getMessage(), e);
        }
        String t = m.get(i.arquivo);
        if (t == null) throw new IllegalArgumentException("faltou o arquivo " + i.arquivo);
        return new Roteiro(i.id, i.titulo, i.arquivo, t, m);
    }

    /** Um som ao lado de um roteiro aberto pela pessoa, ou nulo. */
    static File som(Context c, String id, String nome) {
        Item i = acha(c, id);
        if (!i.daPessoa) return null;
        File[] fs = new File(pastaDaPessoa(c), i.pasta()).listFiles();
        if (fs != null) for (File f : fs) if (f.getName().equalsIgnoreCase(nome)) return f;
        return null;
    }

    private static boolean som(String n) {
        return n.toLowerCase(Locale.ROOT).matches(".*\\.(wav|mp3|ogg|mid|midi|wma|m4a)");
    }

    /** Os roteiros do DOSVOX são cp1252; os escritos hoje podem ser UTF-8. */
    private static String texto(byte[] b) {
        String t;
        try {
            t = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            t = new String(b, Charset.forName("windows-1252"));
        }
        return t.startsWith("\uFEFF") ? t.substring(1) : t;
    }

    private static byte[] tudo(InputStream i) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = i.read(b)) > 0) {
            o.write(b, 0, n);
            if (o.size() > LIMITE_ARQUIVO) throw new IOException("há um arquivo grande demais, com mais de 5 megabytes");
        }
        return o.toByteArray();
    }

    // ---------------------------------------------------------------- abrir de fora

    /** Um .pro sozinho ou um zip. Devolve quantos roteiros entraram. */
    static int importaArquivo(Context c, Uri u) throws IOException {
        String nome = nome(c, u);
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (InputStream i = c.getContentResolver().openInputStream(u)) {
            if (i == null) throw new IOException("o arquivo não abriu");
            if (nome.toLowerCase(Locale.ROOT).endsWith(".pro")) {
                junta(m, nome, tudo(i));
            } else if (nome.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                // nomes marcados como UTF-8 no zip são lidos como UTF-8 de qualquer jeito
                ZipInputStream z = new ZipInputStream(i, StandardCharsets.ISO_8859_1);
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) if (!e.isDirectory()) junta(m, e.getName(), tudo(z));
            } else {
                throw new IOException("escolha um arquivo .pro ou .zip");
            }
        } catch (RuntimeException e) {
            throw new IOException("o arquivo não abriu: " + e.getMessage(), e);
        }
        return grava(c, m);
    }

    static int importaPasta(Context c, Uri arvore) throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<>();
        Uri filhos = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, DocumentsContract.getTreeDocumentId(arvore));
        try (Cursor q = c.getContentResolver().query(filhos, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            while (q != null && q.moveToNext()) {
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(2))) continue;
                try (InputStream i = c.getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(arvore, q.getString(0)))) {
                    if (i != null) junta(m, q.getString(1), tudo(i));
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("a pasta não abriu: " + e.getMessage(), e);
        }
        return grava(c, m);
    }

    /** Só o nome do arquivo conta: o roteiro procura tudo ao lado dele, e assim nada é gravado fora da pasta. */
    private static void junta(Map<String, byte[]> m, String caminho, byte[] b) throws IOException {
        String n = caminho.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).trim();
        if (n.isEmpty() || n.startsWith(".")) return;
        m.put(n, b);
        long soma = 0;
        for (byte[] x : m.values()) soma += x.length;
        if (soma > LIMITE_TOTAL || m.size() > LIMITE_QUANTOS) throw new IOException("há arquivos demais; escolha só a pasta do roteiro");
    }

    private static int grava(Context c, Map<String, byte[]> m) throws IOException {
        int n = 0;
        for (String k : m.keySet()) if (k.toLowerCase(Locale.ROOT).endsWith(".pro")) n++;
        if (n == 0) throw new IOException("não há nenhum roteiro .pro aí dentro");
        File d = new File(pastaDaPessoa(c), "p" + System.currentTimeMillis());
        if (!d.mkdirs()) throw new IOException("não consegui criar a pasta");
        for (Map.Entry<String, byte[]> e : m.entrySet()) {
            try (FileOutputStream o = new FileOutputStream(new File(d, e.getKey()))) {
                o.write(e.getValue());
            }
        }
        return n;
    }

    private static String nome(Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) return q.getString(0);
        } catch (RuntimeException e) {
            // sem o nome, vale o fim do endereço
        }
        return u.getLastPathSegment() == null ? "" : u.getLastPathSegment();
    }

    /** Tira a pasta inteira que veio junto, com os pontos salvos de cada roteiro dela. */
    static void apaga(Context c, Item x) {
        for (Item i : lista(c)) {
            if (!i.daPessoa || !i.pasta().equals(x.pasta())) continue;
            Guarda.apagaTudo(c, i.id);
            c.getSharedPreferences("finais", Context.MODE_PRIVATE).edit().remove(i.id).apply();
        }
        File d = new File(pastaDaPessoa(c), x.pasta());
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
    }

    // ---------------------------------------------------------------- finais já encontrados

    static Set<String> finaisAchados(Context c, String id) {
        return c.getSharedPreferences("finais", Context.MODE_PRIVATE).getStringSet(id, Collections.emptySet());
    }

    /** Verdadeiro se é novidade. */
    static boolean anotaFinal(Context c, String id, String parte) {
        Set<String> s = new HashSet<>(finaisAchados(c, id));
        if (!s.add(parte)) return false;
        c.getSharedPreferences("finais", Context.MODE_PRIVATE).edit().putStringSet(id, s).apply();
        return true;
    }
}
