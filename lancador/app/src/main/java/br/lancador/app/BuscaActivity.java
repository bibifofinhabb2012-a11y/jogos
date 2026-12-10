package br.lancador.app;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Procurar (1.3): uma busca só para apps, contatos, arquivos, ajustes do Android e funções do próprio Lançador.
 * Os resultados vêm em grupos com título (o TalkBack pula de título em título); cada resultado tem as suas ações.
 */
public class BuscaActivity extends TelaBase {
    private EditText campo;
    private String termo = "";
    private static final int P_CONTATOS = 1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Procurar");
        campo = new EditText(this);
        campo.setHint("Procurar apps, contatos, arquivos, ajustes");
        campo.setContentDescription("Procurar apps, contatos, arquivos e ajustes");
        campo.setSingleLine(true);
        campo.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        campo.setTextColor(0xFFFFFFFF);
        campo.setHintTextColor(0xFFC8CCD8);
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18 * Visual.escalaLetra(this));
        campo.setBackground(redondo(0x33FFFFFF, dp(24)));
        campo.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout pai = (LinearLayout) titulo.getParent();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(56));
        lp.setMargins(dp(12), 0, dp(12), dp(6));
        pai.addView(campo, pai.indexOfChild(titulo) + 1, lp);
        campo.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { termo = s.toString().trim(); h.removeCallbacks(procurar); h.postDelayed(procurar, 450); }
        });
        campo.setOnEditorActionListener((v, a, e) -> { h.removeCallbacks(procurar); procurar.run(); return true; });
        botaoBarra("Fechar", this::finish);
        botaoBarra("Limpar", () -> { campo.setText(""); campo.requestFocus(); });
        String inicial = getIntent().getStringExtra("termo");
        if (inicial != null) campo.setText(inicial);
        texto("Digite o que procura. Os resultados aparecem embaixo, em grupos: Lançador, Apps, Contatos, Ajustes e Arquivos.");
        campo.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }

    static String sem(String s) { return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", ""); }

    private int gerac = 0;
    private final Runnable procurar = () -> {
        String t = termo;
        int g = ++gerac;
        if (t.isEmpty()) { limpar(); return; }
        rodarFora(() -> {
            Resultados r = new Resultados();
            buscarLancador(t, r);
            buscarApps(t, r);
            buscarContatos(t, r);
            buscarAjustes(t, r);
            buscarArquivos(t, r);
            h.post(() -> { if (g == gerac) mostrar(t, r); });
        });
    };

    private static class Item { String texto, falado; Runnable ao; List<Object[]> acoes = new ArrayList<>(); }
    private static class Resultados {
        final List<Item> lanc = new ArrayList<>(), apps = new ArrayList<>(), contatos = new ArrayList<>(), ajustes = new ArrayList<>(), arqs = new ArrayList<>();
        boolean semContatos;
        int total() { return lanc.size() + apps.size() + contatos.size() + ajustes.size() + arqs.size(); }
    }

    private void mostrar(String t, Resultados r) {
        limpar();
        int n = r.total();
        titulo.setContentDescription("Procurar, " + (n == 0 ? "nada" : n == 1 ? "1 resultado" : n + " resultados"));
        grupo("Lançador", r.lanc);
        grupo("Apps", r.apps);
        grupo("Contatos", r.contatos);
        if (r.semContatos) linha("Permitir procurar nos contatos", null, () -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, P_CONTATOS), null);
        grupo("Ajustes", r.ajustes);
        grupo("Arquivos", r.arqs);
        if (n == 0) texto("Nada encontrado com " + t + ".");
        falar(n == 0 ? "Nada encontrado." : n == 1 ? "1 resultado." : n + " resultados.");
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { procurar.run(); }

    private void grupo(String nome, List<Item> l) {
        if (l.isEmpty()) return;
        cabecalho(nome + ", " + l.size());
        for (Item i : l) linha(i.texto, i.falado, i.ao, i.acoes);
    }

    private Item item(String texto, String falado, Runnable ao) {
        Item i = new Item(); i.texto = texto; i.falado = falado; i.ao = ao; return i;
    }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception e) { falar("Não consegui abrir."); }
    }

    // ---------------------------------------------------------------- Fontes

    private void buscarLancador(String t, Resultados r) {
        Object[][] fs = {
                {"Central de controle (Wi-Fi, Bluetooth, lanterna, brilho, volume)", CentralActivity.class},
                {"Arquivos (gerenciador de arquivos)", ArquivosActivity.class},
                {"Conectar ao computador (arquivos pelo Wi-Fi)", ArquivosActivity.class},
                {"O que chegou (notificações)", ChegouActivity.class},
                {"Notas em braille (bloco de notas)", NotasActivity.class},
        };
        String s = sem(t);
        for (Object[] f : fs) if (sem((String) f[0]).contains(s)) {
            Class<?> c = (Class<?>) f[1];
            r.lanc.add(item((String) f[0], null, () -> abrir(new Intent(this, c))));
        }
        // 2.5: as notas que têm a palavra procurada
        for (org.json.JSONObject o : Braille.notas(this)) {
            if (r.lanc.size() >= 20) break;
            if (!sem(o.optString("texto")).contains(s)) continue;
            String id = o.optString("id"), tt = Braille.titulo(o);
            Item i = item("Nota: " + tt, "Nota, " + tt, () -> abrir(new Intent(this, NotaActivity.class).putExtra("id", id)));
            i.acoes.add(acao("Ouvir", () -> falar(o.optString("texto"))));
            r.lanc.add(i);
        }
    }

    private void buscarApps(String t, Resultados r) {
        LauncherApps la = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
        UserManager um = (UserManager) getSystemService(USER_SERVICE);
        String s = sem(t);
        List<UserHandle> us = um != null ? um.getUserProfiles() : java.util.Collections.singletonList(Process.myUserHandle());
        for (UserHandle u : us) {
            for (LauncherActivityInfo a : la.getActivityList(null, u)) {
                String nome = String.valueOf(a.getLabel());
                if (!sem(nome).contains(s)) continue;
                ComponentName cn = a.getComponentName();
                Item i = item(nome, nome + ", app", () -> {
                    try { la.startMainActivity(cn, u, null, null); } catch (Exception e) { falar("Não consegui abrir."); }
                });
                i.acoes.add(acao("Abrir", i.ao));
                i.acoes.add(acao("Informações do app", () -> la.startAppDetailsActivity(cn, u, null, null)));
                r.apps.add(i);
                if (r.apps.size() >= 20) return;
            }
        }
    }

    private void buscarContatos(String t, Resultados r) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) { r.semContatos = true; return; }
        Uri u = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(t));
        try (Cursor c = getContentResolver().query(u, new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.HAS_PHONE_NUMBER}, null, null, null)) {
            while (c != null && c.moveToNext() && r.contatos.size() < 15) {
                long id = c.getLong(0);
                String nome = c.getString(2);
                Uri cu = ContactsContract.Contacts.getLookupUri(id, c.getString(1));
                String tel = c.getInt(3) > 0 ? telefone(id) : null;
                Item i = item(nome + (tel != null ? "\n" + tel : ""), nome + ", contato" + (tel != null ? ", " + tel : ""), () -> abrir(new Intent(Intent.ACTION_VIEW, cu)));
                if (tel != null) {
                    i.acoes.add(acao("Ligar", () -> abrir(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(tel))))));
                    i.acoes.add(acao("Mandar SMS", () -> abrir(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(tel))))));
                    String so = tel.replaceAll("[^0-9]", "");
                    if (so.length() >= 10) i.acoes.add(acao("Abrir no WhatsApp", () -> abrir(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + (so.length() <= 11 ? "55" + so : so))))));
                }
                i.acoes.add(acao("Ver o contato", i.ao));
                r.contatos.add(i);
            }
        } catch (Exception e) { /* sem contatos */ }
    }

    private String telefone(long id) {
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + "=?", new String[]{String.valueOf(id)}, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { /* nada */ }
        return null;
    }

    private void buscarAjustes(String t, Resultados r) {
        Object[][] as = {
                {"Wi-Fi", Settings.ACTION_WIFI_SETTINGS}, {"Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS},
                {"Dados móveis e chip", Settings.ACTION_DATA_ROAMING_SETTINGS}, {"Modo avião", Settings.ACTION_AIRPLANE_MODE_SETTINGS},
                {"Acessibilidade e TalkBack", Settings.ACTION_ACCESSIBILITY_SETTINGS}, {"Tela, brilho e fonte", Settings.ACTION_DISPLAY_SETTINGS},
                {"Som e vibração", Settings.ACTION_SOUND_SETTINGS}, {"Bateria e economia", Settings.ACTION_BATTERY_SAVER_SETTINGS},
                {"Uso da bateria", Intent.ACTION_POWER_USAGE_SUMMARY}, {"Apps", Settings.ACTION_APPLICATION_SETTINGS},
                {"Apps padrão (tela inicial, navegador)", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS},
                {"Armazenamento e memória", Settings.ACTION_INTERNAL_STORAGE_SETTINGS}, {"Localização", Settings.ACTION_LOCATION_SOURCE_SETTINGS},
                {"Segurança, senha e digital", Settings.ACTION_SECURITY_SETTINGS}, {"Privacidade e permissões", Settings.ACTION_PRIVACY_SETTINGS},
                {"Data e hora", Settings.ACTION_DATE_SETTINGS}, {"Idioma e teclado", Settings.ACTION_LOCALE_SETTINGS},
                {"Teclado e ditado", Settings.ACTION_INPUT_METHOD_SETTINGS}, {"Contas e Google", Settings.ACTION_SYNC_SETTINGS},
                {"Sobre o telefone (versão)", Settings.ACTION_DEVICE_INFO_SETTINGS}, {"Opções do desenvolvedor", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS},
                {"Notificações", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"}, {"Não perturbe", "android.settings.ZEN_MODE_SETTINGS"},
                {"NFC e pagamento", Settings.ACTION_NFC_SETTINGS}, {"Ponto de acesso e roteador", "android.settings.TETHER_SETTINGS"},
                {"VPN", Settings.ACTION_VPN_SETTINGS}, {"Usuários", "android.settings.USER_SETTINGS"}, {"Impressão", Settings.ACTION_PRINT_SETTINGS},
                {"Legendas", Settings.ACTION_CAPTIONING_SETTINGS}, {"Ajustes do Android (todos)", Settings.ACTION_SETTINGS},
        };
        String s = sem(t);
        for (Object[] a : as) {
            if (!sem((String) a[0]).contains(s)) continue;
            String acao = (String) a[1];
            r.ajustes.add(item((String) a[0], a[0] + ", ajuste do Android", () -> abrir(new Intent(acao))));
        }
    }

    private void buscarArquivos(String t, Resultados r) {
        if (t.length() < 2) return;
        Uri u = MediaStore.Files.getContentUri("external");
        String[] cols = {MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME, MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED, MediaStore.Files.FileColumns.DATA};
        try (Cursor c = getContentResolver().query(u, cols, MediaStore.Files.FileColumns.DISPLAY_NAME + " LIKE ?", new String[]{"%" + t + "%"},
                MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC")) {
            while (c != null && c.moveToNext() && r.arqs.size() < 25) {
                String nome = c.getString(1), cam = c.getString(4);
                if (nome == null || cam == null) continue;
                File f = new File(cam);
                if (f.isDirectory()) continue;
                String falado = nome + ", " + ArquivosActivity.tipoFalado(nome) + ", " + Formatter.formatShortFileSize(this, c.getLong(2)) + ", na pasta " + (f.getParentFile() == null ? "" : f.getParentFile().getName());
                Item i = item(nome, falado, () -> abrirArquivo(f));
                i.acoes.add(acao("Abrir", i.ao));
                i.acoes.add(acao("Compartilhar", () -> abrir(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(Compartilhar.tipo(nome))
                        .putExtra(Intent.EXTRA_STREAM, Compartilhar.uri(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartilhar " + nome))));
                if (f.getParentFile() != null) i.acoes.add(acao("Abrir a pasta onde está", () -> abrir(new Intent(this, ArquivosActivity.class).putExtra("pasta", f.getParent()))));
                r.arqs.add(i);
            }
        } catch (Exception e) { /* sem acesso */ }
    }

    private void abrirArquivo(File f) {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(Compartilhar.uri(f), Compartilhar.tipo(f.getName())).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        abrir(Intent.createChooser(i, "Abrir " + f.getName() + " com"));
    }
}
