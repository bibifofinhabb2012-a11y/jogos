package br.lancador.app;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Falar com o Lançador (1.4): a pessoa fala (ou escreve) o que quer, a IA transforma em ações do próprio Lançador
 * (abrir app, mandar mensagem, ligar, Wi-Fi, Bluetooth, lanterna, brilho, volume, alarme, ir para uma tela, pôr app numa tela...)
 * e o Lançador faz. Perguntas comuns são respondidas na tela. Mensagens e ligações abrem prontas, e a pessoa confirma no app.
 */
public class ComandoActivity extends TelaBase {
    private static final int P_VOZ = 1, P_CONTATOS = 2;

    static final String INSTR = "Você é o comando de voz de um lançador de Android para uma pessoa cega, em português do Brasil. "
            + "Transforme o pedido em ações. Responda SÓ com um JSON: {\"fala\":\"frase curta dizendo o que vai fazer, ou a resposta se for uma pergunta\",\"acoes\":[...]}.\n"
            + "Ações possíveis (use só estas, com estes campos):\n"
            + "{\"tipo\":\"abrir_app\",\"app\":\"nome do app\"}\n"
            + "{\"tipo\":\"ligar\",\"contato\":\"nome\"} ou {\"tipo\":\"ligar\",\"numero\":\"...\"}\n"
            + "{\"tipo\":\"mensagem\",\"contato\":\"nome\",\"texto\":\"...\",\"app\":\"whatsapp|sms\"}\n"
            + "{\"tipo\":\"ajuste\",\"item\":\"wifi|dados|bluetooth|aviao|localizacao|nfc|economia|lanterna|nao_perturbe|rotacao\",\"ligar\":true}\n"
            + "{\"tipo\":\"brilho\",\"porcento\":50}\n"
            + "{\"tipo\":\"volume\",\"porcento\":50,\"de\":\"midia|toque|alarme|notificacao\"}\n"
            + "{\"tipo\":\"abrir\",\"tela\":\"chegou|resumo_chegou|central|arquivos|procurar|configuracoes|apps|funcoes_ia|organizar\"}\n"
            + "{\"tipo\":\"ir_para_tela\",\"numero\":1}\n"
            + "{\"tipo\":\"por_na_tela\",\"app\":\"nome\",\"numero\":1}\n"
            + "{\"tipo\":\"procurar\",\"texto\":\"...\"} (apps, contatos, arquivos e ajustes do celular)\n"
            + "{\"tipo\":\"pesquisar_web\",\"texto\":\"...\"}\n"
            + "{\"tipo\":\"alarme\",\"hora\":7,\"minuto\":30,\"texto\":\"...\"}\n"
            + "{\"tipo\":\"timer\",\"segundos\":300,\"texto\":\"...\"}\n"
            + "{\"tipo\":\"evento\",\"titulo\":\"...\",\"inicio\":\"AAAA-MM-DDTHH:MM\"}\n"
            + "{\"tipo\":\"caminho\",\"destino\":\"...\",\"modo\":\"a_pe|carro|transporte\"}\n"
            + "{\"tipo\":\"tocar\",\"texto\":\"música, artista ou podcast\"}\n"
            + "{\"tipo\":\"bloquear_tela\"}\n"
            + "Várias ações podem vir em ordem. Se for só uma pergunta ou conversa, responda em \"fala\" e deixe \"acoes\" vazio. "
            + "Se faltar algo essencial (por exemplo, para quem mandar), pergunte em \"fala\" sem ações. Use o nome do app como aparece na lista. "
            + "Não suponha o gênero de quem fala.";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Falar com o Lançador");
        botaoBarra("Falar", this::ouvir);
        botaoBarra("Escrever", () -> pedirTexto("O que você quer?", "", this::executar));
        botaoBarra("Fechar", this::finish);
        texto("Fale o que quer, por exemplo: abre o WhatsApp; manda mensagem para a Ana dizendo que chego às 8; liga o Bluetooth; "
                + "lanterna; volume em 60 por cento; alarme às 6 e meia; põe o Spotify na tela 2; como chego na padaria a pé. Perguntas também.");
        if (IA.chave(this).isEmpty()) {
            texto("Falta a chave da IA. Toque em Configurações, Funções de IA, Serviço e chave.");
            linha("Abrir Serviço e chave da IA", null, () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave")), null);
            return;
        }
        String t = getIntent().getStringExtra("texto");
        if (t != null && !t.isEmpty()) executar(t);
        else if (b == null) h.postDelayed(this::ouvir, 400);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dy != 0 || dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void ouvir() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "O que você quer?");
        try { startActivityForResult(i, P_VOZ); } catch (Exception e) { falar("Este celular não tem reconhecimento de voz. Use Escrever."); }
    }

    @Override
    protected void onActivityResult(int p, int r, Intent d) {
        super.onActivityResult(p, r, d);
        if (p != P_VOZ || r != RESULT_OK || d == null) return;
        ArrayList<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (l == null || l.isEmpty()) { falar("Não entendi. Toque em Falar."); return; }
        executar(l.get(0));
    }

    private void executar(String pedido) {
        limpar();
        cabecalho("Você disse");
        texto(pedido);
        falar("Pensando…");
        String apps = listaDeApps();
        int telas = Dados.ler(this).telas.size();
        rodarFora(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add("Agora: " + android.text.format.DateFormat.format("EEEE, yyyy-MM-dd HH:mm", System.currentTimeMillis())
                        + ". O Lançador tem " + telas + (telas == 1 ? " tela" : " telas") + ". Shizuku " + (Privilegio.pronto() ? "ligado" : "desligado")
                        + ".\nApps instalados: " + apps + "\n\nPedido: " + pedido);
                JSONObject o = ModoIA.json(IA.perguntar(this, partes, INSTR));
                h.post(() -> fazer(o));
            } catch (Exception e) {
                h.post(() -> { cabecalho("Não deu"); focar(texto(e.getMessage() == null ? "Erro." : e.getMessage())); falar("Não deu: " + e.getMessage()); });
            }
        });
    }

    private void fazer(JSONObject o) {
        String fala = o.optString("fala");
        JSONArray a = o.optJSONArray("acoes");
        cabecalho(a == null || a.length() == 0 ? "Resposta" : "Fazendo");
        android.widget.TextView t = texto(fala.isEmpty() ? "Pronto." : fala);
        boolean saiu = false;
        StringBuilder problemas = new StringBuilder();
        if (a != null) for (int k = 0; k < a.length(); k++) {
            JSONObject x = a.optJSONObject(k);
            if (x == null) continue;
            try { saiu |= acao(x); } catch (Exception e) { problemas.append(e.getMessage()).append(' '); }
        }
        if (problemas.length() > 0) { cabecalho("Não deu certo"); texto(problemas.toString().trim()); }
        if (problemas.length() > 0) falar(fala + " " + problemas);
        else if (saiu) { if (!fala.isEmpty()) falar(fala); h.postDelayed(this::finish, 1500); }
        else { focar(t); falar(fala.isEmpty() ? "Pronto." : fala); }
    }

    /** Faz uma ação. Devolve true se abriu outro app (aí esta tela fecha sozinha). */
    private boolean acao(JSONObject x) throws Exception {
        String tipo = x.optString("tipo");
        switch (tipo) {
            case "abrir_app": {
                ComponentName cn = acharApp(x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                ((LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).startMainActivity(cn, Process.myUserHandle(), null, null);
                return true;
            }
            case "ligar": {
                String n = numero(x);
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))));
                falar("Toque em Ligar para chamar.");
                return true;
            }
            case "mensagem": {
                String n = numero(x), texto = x.optString("texto");
                if ("sms".equals(x.optString("app"))) {
                    startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n))).putExtra("sms_body", texto));
                } else {
                    String so = n.replaceAll("[^0-9]", "");
                    if (so.length() <= 11) so = "55" + so; // número do Brasil sem o código do país
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + so + "&text=" + Uri.encode(texto)));
                    i.setPackage("com.whatsapp");
                    try { startActivity(i); } catch (Exception e) { i.setPackage(null); startActivity(i); }
                }
                falar("A mensagem está pronta. Confira e toque em Enviar.");
                return true;
            }
            case "ajuste": ajuste(x.optString("item"), x.optBoolean("ligar", true)); return false;
            case "brilho": brilho(x.optInt("porcento", 50)); return false;
            case "volume": volume(x.optString("de", "midia"), x.optInt("porcento", 50)); return false;
            case "abrir": return abrirTela(x.optString("tela"));
            case "ir_para_tela":
                startActivity(new Intent(this, MainActivity.class).putExtra("fazer", "tela").putExtra("n", x.optInt("numero", 1) - 1));
                return true;
            case "por_na_tela": {
                ComponentName cn = acharApp(x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                startActivity(new Intent(this, MainActivity.class).putExtra("fazer", "porNaTela").putExtra("comp", cn.flattenToString()).putExtra("n", x.optInt("numero", 1) - 1));
                return true;
            }
            case "procurar": startActivity(new Intent(this, BuscaActivity.class).putExtra("termo", x.optString("texto"))); return true;
            case "pesquisar_web": {
                Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, x.optString("texto"));
                try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(x.optString("texto"))))); }
                return true;
            }
            case "alarme":
                startActivity(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, x.optInt("hora")).putExtra(AlarmClock.EXTRA_MINUTES, x.optInt("minuto"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, x.optString("texto")).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return false;
            case "timer":
                startActivity(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Math.max(1, x.optInt("segundos", 60)))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, x.optString("texto")).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return false;
            case "evento": {
                Intent i = new Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
                        .putExtra(android.provider.CalendarContract.Events.TITLE, x.optString("titulo"));
                try {
                    java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT).parse(x.optString("inicio"));
                    if (d != null) i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, d.getTime()).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, d.getTime() + 3600000L);
                } catch (Exception e) { /* sem hora */ }
                startActivity(i);
                falar("Confira e toque em Salvar.");
                return true;
            }
            case "caminho": {
                String modo = x.optString("modo");
                String m = "a_pe".equals(modo) ? "w" : "transporte".equals(modo) ? "r" : "d";
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(x.optString("destino")) + "&mode=" + m));
                try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(x.optString("destino"))))); }
                return true;
            }
            case "tocar": {
                Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY, x.optString("texto"))
                        .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
                startActivity(i);
                return true;
            }
            case "bloquear_tela":
                if (!Privilegio.pronto()) throw new Exception("Para bloquear a tela, ligue o Shizuku.");
                rodarFora(() -> Privilegio.rodar("input keyevent 223"));
                return true;
        }
        throw new Exception("Não sei fazer " + tipo + ".");
    }

    private boolean abrirTela(String t) {
        Intent i;
        switch (t) {
            case "chegou": i = new Intent(this, ChegouActivity.class); break;
            case "resumo_chegou": i = new Intent(this, ChegouActivity.class).putExtra("resumir", true); break;
            case "central": i = new Intent(this, CentralActivity.class); break;
            case "arquivos": i = new Intent(this, ArquivosActivity.class); break;
            case "procurar": i = new Intent(this, BuscaActivity.class); break;
            case "configuracoes": i = new Intent(this, ConfigActivity.class); break;
            case "funcoes_ia": i = new Intent(this, FuncoesIAActivity.class); break;
            case "organizar": i = new Intent(this, OrganizarActivity.class); break;
            case "apps": i = new Intent(this, MainActivity.class).putExtra("fazer", "gaveta"); break;
            default: return false;
        }
        startActivity(i);
        return true;
    }

    // ---------------------------------------------------------------- Apps e contatos

    private List<LauncherActivityInfo> apps() {
        LauncherApps la = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
        try { return la.getActivityList(null, Process.myUserHandle()); } catch (Exception e) { return new ArrayList<>(); }
    }

    private String listaDeApps() {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (LauncherActivityInfo i : apps()) { if (n++ > 300) break; s.append(n > 1 ? ", " : "").append(i.getLabel()); }
        return s.toString();
    }

    static String simples(String t) {
        return Normalizer.normalize(t == null ? "" : t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private ComponentName acharApp(String nome) {
        String n = simples(nome);
        if (n.isEmpty()) return null;
        ComponentName meio = null;
        for (LauncherActivityInfo i : apps()) {
            String l = simples(String.valueOf(i.getLabel()));
            if (l.equals(n)) return i.getComponentName();
            if (meio == null && (l.contains(n) || n.contains(l))) meio = i.getComponentName();
        }
        return meio;
    }

    private String numero(JSONObject x) throws Exception {
        String n = x.optString("numero").trim();
        if (!n.isEmpty()) return n;
        String nome = x.optString("contato").trim();
        if (nome.isEmpty()) throw new Exception("Faltou para quem.");
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS}, P_CONTATOS);
            throw new Exception("Permita o Lançador ler os contatos e peça de novo.");
        }
        String alvo = simples(nome), achado = null, parecido = null;
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String dn = simples(c.getString(0));
                if (dn.equals(alvo)) { achado = c.getString(1); break; }
                if (parecido == null && (dn.startsWith(alvo + " ") || dn.contains(alvo))) parecido = c.getString(1);
            }
        }
        if (achado == null) achado = parecido;
        if (achado == null) throw new Exception("Não achei " + nome + " nos contatos.");
        return achado;
    }

    // ---------------------------------------------------------------- Ajustes do celular

    private void ajuste(String item, boolean ligar) throws Exception {
        if ("lanterna".equals(item)) {
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (f != null && f) { cm.setTorchMode(id, ligar); return; }
            }
            throw new Exception("Este celular não tem lanterna.");
        }
        if ("nao_perturbe".equals(item)) {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (!nm.isNotificationPolicyAccessGranted()) { abrirAjuste(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS); throw new Exception("Falta permitir o Não perturbe ao Lançador; ou use a Central com o Shizuku."); }
            nm.setInterruptionFilter(ligar ? android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY : android.app.NotificationManager.INTERRUPTION_FILTER_ALL);
            return;
        }
        if ("rotacao".equals(item)) {
            if (!Settings.System.canWrite(this)) throw new Exception("Falta a permissão de mudar ajustes: na Central, Shizuku, Dar ao Lançador as permissões.");
            Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, ligar ? 1 : 0);
            return;
        }
        String cmd;
        switch (item) {
            case "wifi": cmd = "svc wifi " + (ligar ? "enable" : "disable"); break;
            case "dados": cmd = "svc data " + (ligar ? "enable" : "disable"); break;
            case "bluetooth": cmd = "cmd bluetooth_manager " + (ligar ? "enable" : "disable"); break;
            case "aviao": cmd = "cmd connectivity airplane-mode " + (ligar ? "enable" : "disable"); break;
            case "localizacao": cmd = "cmd location set-location-enabled " + ligar; break;
            case "nfc": cmd = "svc nfc " + (ligar ? "enable" : "disable"); break;
            case "economia": cmd = "settings put global low_power " + (ligar ? 1 : 0); break;
            default: throw new Exception("Não sei mexer em " + item + ".");
        }
        if (!Privilegio.pronto()) {
            // sem o Shizuku, o Android só deixa abrir o painel do ajuste
            String painel = "wifi".equals(item) ? Settings.Panel.ACTION_WIFI : "nfc".equals(item) ? Settings.Panel.ACTION_NFC
                    : "dados".equals(item) || "aviao".equals(item) ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                    : "bluetooth".equals(item) ? Settings.ACTION_BLUETOOTH_SETTINGS : "localizacao".equals(item) ? Settings.ACTION_LOCATION_SOURCE_SETTINGS : Settings.ACTION_BATTERY_SAVER_SETTINGS;
            abrirAjuste(painel);
            throw new Exception("Sem o Shizuku, só dá para abrir o ajuste: troque nele.");
        }
        final String fc = cmd;
        rodarFora(() -> {
            Privilegio.Saida s = Privilegio.rodar(fc);
            if (!s.ok()) h.post(() -> falar("O Shizuku não conseguiu: " + s.texto));
        });
    }

    private void abrirAjuste(String acao) { try { startActivity(new Intent(acao)); } catch (Exception e) { /* nada */ } }

    private void brilho(int pct) throws Exception {
        int v = Math.max(1, Math.min(255, Math.round(pct * 2.55f)));
        if (Settings.System.canWrite(this)) {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, v);
        } else if (Privilegio.pronto()) {
            rodarFora(() -> { Privilegio.rodar("settings put system screen_brightness_mode 0"); Privilegio.rodar("settings put system screen_brightness " + v); });
        } else throw new Exception("Falta a permissão de mudar o brilho: abra a Central de controle.");
    }

    private void volume(String de, int pct) {
        int f = "toque".equals(de) ? AudioManager.STREAM_RING : "alarme".equals(de) ? AudioManager.STREAM_ALARM : "notificacao".equals(de) ? AudioManager.STREAM_NOTIFICATION : AudioManager.STREAM_MUSIC;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.setStreamVolume(f, Math.round(am.getStreamMaxVolume(f) * Math.max(0, Math.min(100, pct)) / 100f), 0);
    }
}
