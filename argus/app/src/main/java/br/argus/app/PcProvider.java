package br.argus.app;

import android.accessibilityservice.AccessibilityService;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Comandos do PC: adb shell content read --uri 'content://br.argus.app.pc/COMANDO?p=BASE64URL'.
 * Resposta: OK ou ERRO motivo, as linhas do comando, e FIM.
 */
public final class PcProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String modo) throws FileNotFoundException {
        int quem = Binder.getCallingUid();
        if (quem != 2000 && quem != 0) throw new SecurityException("só o adb fala com o Argus");
        if (!"r".equals(modo)) throw new FileNotFoundException("só leitura");
        long identidade = Binder.clearCallingIdentity();
        try {
            String r;
            try { r = "OK\n" + responder(uri); }
            catch (Falha e) { r = "ERRO " + Analise.limpo(e.getMessage()) + "\n"; }
            catch (RuntimeException e) { r = "ERRO erro interno do Argus: " + Analise.limpo(e.toString()) + "\n"; }
            byte[] b = (r + "FIM\n").getBytes(StandardCharsets.UTF_8);
            ParcelFileDescriptor[] cano = ParcelFileDescriptor.createPipe();
            new Thread(() -> {
                try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(cano[1])) { o.write(b); }
                catch (IOException e) { /* o PC desistiu de ler */ }
            }, "argus-pc").start();
            return cano[0];
        } catch (IOException e) {
            throw new FileNotFoundException(String.valueOf(e.getMessage()));
        } finally { Binder.restoreCallingIdentity(identidade); }
    }

    private String responder(Uri uri) throws Falha {
        Context c = getContext();
        String comando = uri.getLastPathSegment() == null ? "" : uri.getLastPathSegment();
        String p = parametro(uri);
        switch (comando) {
            case "estado": {
                boolean ligado = true;
                try { OlhoService.esperar(c); } catch (Falha e) { ligado = false; }
                return "ligado=" + (ligado ? "sim" : "nao") + "\nteste=" + OlhoService.emTeste + "\nversao=" + OlhoService.versao(c) + "\n";
            }
            case "ultimo":
                return Pasta.temUltimo(c) ? "pasta=" + Pasta.caminho(c, Pasta.prefs(c).getString("pasta", "")) + "\n" : "";
            case "tela": case "tocar": case "segurar": case "escrever": case "rolar": case "voltar": case "inicio":
            case "recentes": case "notificacoes": case "comecar": case "marcar": case "terminar":
                break;
            default: throw new Falha("comando desconhecido: " + comando);
        }
        OlhoService s = OlhoService.esperar(c);
        return s.naMesa(() -> {
            switch (comando) {
                case "tela": return s.tela();
                case "tocar": case "segurar": s.tocar(numero(p), comando.equals("segurar")); return "";
                case "escrever": s.escrever(p); return "";
                case "rolar": {
                    String d = Restritos.semAcento(p).trim();
                    if (!d.equals("frente") && !d.equals("tras")) throw new Falha("diga frente ou tras");
                    s.rolar(d.equals("frente"));
                    return "";
                }
                case "voltar": s.global(AccessibilityService.GLOBAL_ACTION_BACK); return "";
                case "inicio": s.global(AccessibilityService.GLOBAL_ACTION_HOME); return "";
                case "recentes": s.global(AccessibilityService.GLOBAL_ACTION_RECENTS); return "";
                case "notificacoes": s.global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); return "";
                case "comecar": {
                    if (p.trim().isEmpty()) throw new Falha("faltou o pacote do app");
                    String aviso = s.comecar(p.trim());
                    return aviso.isEmpty() ? "" : "aviso=" + aviso + "\n";
                }
                case "marcar": s.marcar(p, false); return "";
                default: return "pasta=" + s.terminar() + "\n";
            }
        });
    }

    private static String parametro(Uri uri) throws Falha {
        String p = uri.getQueryParameter("p");
        if (p == null || p.isEmpty()) return "";
        try { return new String(Base64.getUrlDecoder().decode(p), StandardCharsets.UTF_8); }
        catch (IllegalArgumentException e) { throw new Falha("o parâmetro não está em base64url"); }
    }

    private static int numero(String p) throws Falha {
        try { return Integer.parseInt(p.trim()); }
        catch (NumberFormatException e) { throw new Falha("faltou o número do elemento"); }
    }

    @Override public String getType(Uri uri) { return "text/plain"; }
    @Override public Cursor query(Uri u, String[] a, String b, String[] c, String d) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
