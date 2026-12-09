package br.lancador.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/**
 * Entrega arquivos do gerenciador (1.3) a outros apps, para Abrir e Compartilhar:
 * content://br.lancador.app.compartilhar/caminho/dentro/do/armazenamento. Só leitura, e só com a permissão dada
 * na hora para aquele arquivo (grantUriPermissions). Sem bibliotecas: o FileProvider é do AndroidX.
 */
public class Compartilhar extends ContentProvider {
    static final String AUTORIDADE = "br.lancador.app.compartilhar";

    static Uri uri(File f) {
        String raiz = Environment.getExternalStorageDirectory().getAbsolutePath();
        String p = f.getAbsolutePath();
        String rel = p.startsWith(raiz) ? p.substring(raiz.length()) : p;
        Uri.Builder b = new Uri.Builder().scheme("content").authority(AUTORIDADE);
        for (String parte : rel.split("/")) if (!parte.isEmpty()) b.appendPath(parte);
        return b.build();
    }

    static String tipo(String nome) {
        int i = nome.lastIndexOf('.');
        String ext = i < 0 ? "" : nome.substring(i + 1).toLowerCase(Locale.ROOT);
        if (ext.equals("opus")) return "audio/ogg";
        String t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return t == null ? "application/octet-stream" : t;
    }

    private File arquivo(Uri u) throws FileNotFoundException {
        try {
            File raiz = Environment.getExternalStorageDirectory().getCanonicalFile();
            File f = new File(raiz, u.getPath() == null ? "" : u.getPath()).getCanonicalFile();
            if (!f.getPath().startsWith(raiz.getPath())) throw new FileNotFoundException();
            return f;
        } catch (java.io.IOException e) { throw new FileNotFoundException(); }
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String modo) throws FileNotFoundException {
        return ParcelFileDescriptor.open(arquivo(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] colunas, String sel, String[] args, String ordem) {
        try {
            File f = arquivo(uri);
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        } catch (Exception e) { return null; }
    }

    @Override public String getType(Uri uri) { return tipo(uri.getLastPathSegment() == null ? "" : uri.getLastPathSegment()); }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
