package br.figurinhas.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;

/**
 * O provedor de figurinhas que o WhatsApp lê, no formato do app de exemplo oficial (github.com/WhatsApp/stickers):
 *   <autoridade>/metadata, /metadata/<pacote>, /stickers/<pacote>, /stickers_asset/<pacote>/<arquivo>.
 * O texto de acessibilidade de cada figurinha vai na coluna sticker_accessibility_text: é o que o leitor de tela lê.
 * Só o WhatsApp lê (android:readPermission="com.whatsapp.sticker.READ" no manifesto).
 */
public class Provedor extends ContentProvider {
    static final String AUTORIDADE = "br.figurinhas.app.figurinhas";

    @Override public boolean onCreate() { return true; }

    private static final String[] COLUNAS_PACOTE = {
            "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
            "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email", "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website", "image_data_version",
            "whatsapp_will_not_cache_stickers", "animated_sticker_pack"};

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        List<String> s = uri.getPathSegments();
        if (s.isEmpty()) throw new IllegalArgumentException("Unknown URI: " + uri);
        try {
            if (s.get(0).equals("metadata")) {
                MatrixCursor cur = new MatrixCursor(COLUNAS_PACOTE);
                for (JSONObject p : Pacotes.todos(getContext())) {
                    if (s.size() > 1 && !s.get(1).equals(p.getString("id"))) continue;
                    cur.addRow(new Object[]{p.getString("id"), p.getString("nome"), p.optString("autor"), "bandeja.png",
                            "", "", "", "", "", "", String.valueOf(p.optInt("versao", 1)), 0, p.optBoolean("animado") ? 1 : 0});
                }
                return cur;
            }
            if (s.get(0).equals("stickers") && s.size() > 1) {
                MatrixCursor cur = new MatrixCursor(new String[]{"sticker_file_name", "sticker_emoji", "sticker_accessibility_text"});
                JSONObject p = Pacotes.ler(getContext(), s.get(1));
                JSONArray fs = p.getJSONArray("figurinhas");
                for (int i = 0; i < fs.length(); i++) {
                    JSONObject f = fs.getJSONObject(i);
                    JSONArray em = f.optJSONArray("emojis");
                    StringBuilder e = new StringBuilder();
                    if (em != null) for (int k = 0; k < em.length(); k++) { if (k > 0) e.append(','); e.append(em.getString(k)); }
                    cur.addRow(new Object[]{f.getString("id") + ".webp", e.toString(), Pacotes.acessivel(f.optString("descricao"), f.optString("escrito"))});
                }
                return cur;
            }
        } catch (Exception e) {
            return new MatrixCursor(COLUNAS_PACOTE);
        }
        throw new IllegalArgumentException("Unknown URI: " + uri);
    }

    @Override
    public AssetFileDescriptor openAssetFile(Uri uri, String mode) {
        List<String> s = uri.getPathSegments();
        if (s.size() != 3 || !s.get(0).equals("stickers_asset")) return null;
        String nome = s.get(2);
        if (!nome.matches("[A-Za-z0-9_.-]+\\.(webp|png)")) return null;
        try {
            File f = new File(Pacotes.pasta(getContext(), s.get(1)), nome);
            if (!f.exists()) return null;
            return new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH);
        } catch (Exception e) { return null; }
    }

    @Override
    public String getType(Uri uri) {
        List<String> s = uri.getPathSegments();
        if (s.isEmpty()) return null;
        switch (s.get(0)) {
            case "metadata": return (s.size() > 1 ? "vnd.android.cursor.item/vnd." : "vnd.android.cursor.dir/vnd.") + AUTORIDADE + ".metadata";
            case "stickers": return "vnd.android.cursor.dir/vnd." + AUTORIDADE + ".stickers";
            case "stickers_asset": return s.size() == 3 && s.get(2).endsWith(".png") ? "image/png" : "image/webp";
            default: return null;
        }
    }

    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String sel, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String sel, String[] args) { throw new UnsupportedOperationException(); }
}
