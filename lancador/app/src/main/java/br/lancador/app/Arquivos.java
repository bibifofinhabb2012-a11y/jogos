package br.lancador.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Um único arquivo para o app da câmera gravar a foto ("Tirar uma foto e descrever"):
 * content://br.lancador.app.arquivos/foto.jpg = cache/foto.jpg. Sem bibliotecas (o FileProvider é do AndroidX).
 */
public class Arquivos extends ContentProvider {
    static final String AUTORIDADE = "br.lancador.app.arquivos";
    static Uri uriDaFoto() { return Uri.parse("content://" + AUTORIDADE + "/foto.jpg"); }

    private File foto() { return new File(getContext().getCacheDir(), "foto.jpg"); }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String modo) throws FileNotFoundException {
        if (!"/foto.jpg".equals(uri.getPath())) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(foto(), ParcelFileDescriptor.parseMode(modo == null ? "r" : modo)
                | (modo != null && modo.contains("w") ? ParcelFileDescriptor.MODE_CREATE : 0));
    }

    @Override
    public Cursor query(Uri uri, String[] colunas, String sel, String[] args, String ordem) {
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{"foto.jpg", foto().length()});
        return c;
    }

    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
