package br.lancador.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Conversa ao vivo (1.6): falar com a assistente como numa ligação, pelo Gemini Live (voz natural, dá para
 * interromper no meio). Ela pode fazer coisas no celular durante a conversa (as mesmas ações do Falar com o
 * Lançador) e pesquisar na internet. Com fone, os dois falam ao mesmo tempo; sem fone, o microfone pausa enquanto
 * ela fala (para ela não ouvir a si mesma). O avatar pulsa com a voz (para quem enxerga); o que foi dito fica
 * escrito na lista, sem tirar o foco do leitor.
 */
public class ConversaActivity extends TelaBase {
    private static final int P_MIC = 1;
    private static final String[] VIVO_CONHECIDOS = {"gemini-2.5-flash-native-audio-preview-09-2025", "gemini-live-2.5-flash-preview", "gemini-2.0-flash-live-001"};

    private Soquete ws;
    private AudioRecord mic;
    private AudioTrack alto;
    private final LinkedBlockingQueue<byte[]> tocar = new LinkedBlockingQueue<>();
    private volatile boolean recomecar = false; // interrompida: o próximo pedaço sobe de zero
    private volatile boolean rodando = false, pronto = false, micMudo = false;
    private volatile long falandoAte = 0;
    private boolean comFone = false;
    private int modoAntes = AudioManager.MODE_NORMAL;
    private final StringBuilder ouvido = new StringBuilder(), dito = new StringBuilder();
    private Avatar avatar;
    private android.widget.TextView estado;
    private android.widget.Button botaoMic;
    private final Runnable encerrarFora = this::encerrar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        fixarTitulo("Conversa com " + Persona.nome(this));
        botaoMic = botaoBarra("Silenciar", this::trocarMic);
        botaoBarra("Encerrar", () -> { encerrar(); finish(); });
        avatar = new Avatar(this);
        avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        desenharInicio();
    }

    private void desenharInicio() {
        limpar();
        if (avatar.getParent() != null) ((android.view.ViewGroup) avatar.getParent()).removeView(avatar);
        lista.addView(avatar, 0, new LinearLayout.LayoutParams(-1, dp(170)));
        estado = texto("Conectando…");
        if (IA.chaveGemini(this).isEmpty()) {
            estado.setText("A conversa ao vivo usa o Gemini. Falta a chave do Gemini em Configurações, IA e assistente, Serviços e chaves.");
            linha("Abrir Serviço e chave", null, () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra("secao", "chave")), null);
        }
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { encerrar(); voltarDeslizando(dx); return true; } return false; }

    @Override
    protected void onStart() {
        super.onStart();
        h.removeCallbacks(encerrarFora);
        if (rodando || IA.chaveGemini(this).isEmpty()) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, P_MIC);
        else comecar();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // abriu outro app pela conversa: deixa ela terminar a frase, depois encerra (o Android não deixa o microfone fora da tela)
        if (rodando && !isFinishing()) h.postDelayed(encerrarFora, 4000);
        else encerrar();
    }

    @Override protected void onDestroy() { encerrar(); super.onDestroy(); }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) comecar();
        else estado.setText("Sem o microfone não dá para conversar.");
    }

    private void trocarMic() {
        micMudo = !micMudo;
        botaoMic.setText(micMudo ? "Ligar o microfone" : "Silenciar");
        falar(micMudo ? "Microfone silenciado." : "Microfone ligado.");
    }

    // ---------------------------------------------------------------- Conectar

    private void comecar() {
        if (rodando) return;
        rodando = true;
        pronto = false;
        avatar.estado = 1;
        estado.setText("Conectando…");
        rotear(true);
        rodarFora(() -> {
            List<String> modelos = modelos();
            String erro = "";
            for (String m : modelos) {
                for (boolean busca : new boolean[]{true, false}) {
                    if (!rodando) return;
                    try {
                        if (conectar(m, busca)) return;
                    } catch (Exception e) { erro = e.getMessage(); }
                }
            }
            String fe = erro;
            runOnUiThread(() -> { rodando = false; estado.setText("Não consegui começar a conversa. " + fe); falar("Não consegui começar a conversa."); rotear(false); });
        });
    }

    private List<String> modelos() {
        List<String> l = new ArrayList<>();
        String esc = Persona.prefs(this).getString("modelo_vivo", "");
        if (!esc.isEmpty()) l.add(esc);
        try {
            List<String> nat = new ArrayList<>(), outros = new ArrayList<>();
            for (String[] x : Voz.modelosGemini(this)) {
                if (!x[1].contains("bidiGenerateContent")) continue;
                if (x[0].contains("native-audio")) nat.add(x[0]); else outros.add(x[0]);
            }
            java.util.Collections.sort(nat, java.util.Collections.reverseOrder());
            java.util.Collections.sort(outros, java.util.Collections.reverseOrder());
            for (String m : nat) if (!l.contains(m)) l.add(m);
            for (String m : outros) if (!l.contains(m)) l.add(m);
        } catch (Exception e) { /* usa os conhecidos */ }
        for (String m : VIVO_CONHECIDOS) if (!l.contains(m)) l.add(m);
        return l.size() > 5 ? l.subList(0, 5) : l;
    }

    /** Abre a sessão e espera o "setupComplete". Devolve false se o modelo recusou (para tentar outro). */
    private boolean conectar(String modelo, boolean busca) throws Exception {
        Soquete s = new Soquete("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key="
                + IA.chaveGemini(this));
        final Object trava = new Object();
        final boolean[] fim = {false, false}; // [respondeu, aceitou]
        final String[] motivo = {""};
        Thread leitor = new Thread(() -> s.ler(new Soquete.Ouvinte() {
            @Override public void mensagem(String t) {
                if (!fim[0] && t.contains("setupComplete")) { synchronized (trava) { fim[0] = true; fim[1] = true; trava.notifyAll(); } return; }
                receber(t);
            }
            @Override public void fechou(int cod, String m) {
                synchronized (trava) { if (!fim[0]) { fim[0] = true; motivo[0] = m; trava.notifyAll(); } }
                if (pronto) runOnUiThread(() -> terminou(cod, m));
            }
        }), "conversa");
        leitor.start();
        s.mandar(configuracao(modelo, busca).toString());
        synchronized (trava) { long ate = System.currentTimeMillis() + 15000; while (!fim[0] && System.currentTimeMillis() < ate) trava.wait(500); }
        if (!fim[1]) { s.fechar(); if (!motivo[0].isEmpty()) throw new Exception(motivo[0]); return false; }
        ws = s;
        pronto = true;
        runOnUiThread(() -> { estado.setText("Pode falar."); avatar.estado = 2; });
        iniciarAudio();
        // ela começa cumprimentando
        s.mandar(new JSONObject().put("clientContent", new JSONObject().put("turns", new JSONArray().put(new JSONObject().put("role", "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", "(A pessoa acabou de abrir a conversa. Cumprimente em uma frase curta e natural.)"))))).put("turnComplete", true)).toString());
        return true;
    }

    private JSONObject configuracao(String modelo, boolean busca) throws Exception {
        String memoria = Memoria.paraIA(this), lugares = Lugares.nomes(this);
        String apps = Acoes.listaDeApps(this);
        if (apps.length() > 3000) apps = apps.substring(0, 3000);
        String instr = Persona.instrucao(this) + "\n\nVocê está numa conversa por voz, ao vivo: fale pouco de cada vez (uma a três frases), como numa ligação, "
                + "e deixe a pessoa falar. Agora: " + android.text.format.DateFormat.format("EEEE, dd/MM/yyyy HH:mm", System.currentTimeMillis()) + ".\n"
                + (memoria.isEmpty() ? "" : "Memória da pessoa:\n" + memoria + "\n")
                + (lugares.isEmpty() ? "" : "Lugares salvos: " + lugares + "\n")
                + "Apps do celular: " + apps + "\n\n"
                + "Para fazer algo no celular, chame a ferramenta fazer_no_celular. Antes de mandar mensagem, ligar ou qualquer coisa que não dá para desfazer, "
                + "confirme com a pessoa em voz. Depois diga o resultado. Se a pessoa se despedir, despeça-se.";
        JSONArray tools = new JSONArray();
        tools.put(new JSONObject().put("functionDeclarations", new JSONArray().put(new JSONObject()
                .put("name", "fazer_no_celular")
                .put("description", "Faz ações no celular da pessoa. " + Acoes.LISTA)
                .put("parameters", new JSONObject().put("type", "OBJECT")
                        .put("properties", new JSONObject().put("acoes", new JSONObject().put("type", "STRING")
                                .put("description", "Um array JSON com as ações, em ordem. Ex.: [{\"tipo\":\"abrir_app\",\"app\":\"WhatsApp\"}]")))
                        .put("required", new JSONArray().put("acoes"))))));
        if (busca) tools.put(new JSONObject().put("googleSearch", new JSONObject()));
        return new JSONObject().put("setup", new JSONObject()
                .put("model", "models/" + modelo)
                .put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"))
                        .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", Persona.vozGemini(this))))))
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instr))))
                .put("tools", tools)
                .put("inputAudioTranscription", new JSONObject())
                .put("outputAudioTranscription", new JSONObject()));
    }

    // ---------------------------------------------------------------- Receber

    private void receber(String t) {
        try {
            JSONObject o = new JSONObject(t);
            JSONObject sc = o.optJSONObject("serverContent");
            if (sc != null) {
                if (sc.optBoolean("interrupted")) { tocar.clear(); recomecar = true; AudioTrack a = alto; if (a != null) try { a.pause(); a.flush(); a.play(); } catch (Exception e) { /* nada */ } }
                JSONObject mt = sc.optJSONObject("modelTurn");
                JSONArray ps = mt == null ? null : mt.optJSONArray("parts");
                if (ps != null) for (int k = 0; k < ps.length(); k++) {
                    JSONObject d = ps.getJSONObject(k).optJSONObject("inlineData");
                    if (d != null && d.optString("mimeType").startsWith("audio")) tocar.add(Base64.decode(d.optString("data"), Base64.DEFAULT));
                }
                JSONObject it = sc.optJSONObject("inputTranscription"), ot = sc.optJSONObject("outputTranscription");
                if (it != null) synchronized (ouvido) { ouvido.append(it.optString("text")); }
                if (ot != null) synchronized (dito) { dito.append(ot.optString("text")); }
                if (sc.optBoolean("turnComplete") || sc.optBoolean("generationComplete")) escreverTurno();
            }
            JSONObject tc = o.optJSONObject("toolCall");
            if (tc != null) ferramentas(tc.optJSONArray("functionCalls"));
            if (o.has("goAway")) runOnUiThread(() -> estado.setText("A conversa vai acabar logo (limite de tempo do Gemini)."));
        } catch (Exception e) { /* mensagem que não entendi */ }
    }

    private void escreverTurno() {
        String a, b;
        synchronized (ouvido) { a = ouvido.toString().trim(); ouvido.setLength(0); }
        synchronized (dito) { b = dito.toString().trim(); dito.setLength(0); }
        if (a.isEmpty() && b.isEmpty()) return;
        runOnUiThread(() -> {
            if (!a.isEmpty()) texto("Você: " + a);
            if (!b.isEmpty()) texto(Persona.nome(this) + ": " + b);
        });
    }

    private void ferramentas(JSONArray chamadas) {
        if (chamadas == null) return;
        rodarFora(() -> {
            JSONArray respostas = new JSONArray();
            for (int k = 0; k < chamadas.length(); k++) {
                JSONObject c = chamadas.optJSONObject(k);
                if (c == null) continue;
                StringBuilder r = new StringBuilder();
                try {
                    JSONObject args = c.optJSONObject("args");
                    String txt = args == null ? "[]" : args.optString("acoes", "[]");
                    JSONArray acoes = txt.trim().startsWith("[") ? new JSONArray(txt) : new JSONArray().put(new JSONObject(txt));
                    runOnUiThread(() -> { estado.setText("Fazendo…"); avatar.estado = 3; });
                    boolean saiu = Acoes.fazerTodas(this, acoes, x -> r.append(x).append(' '));
                    if (r.length() == 0) r.append(saiu ? "Feito: abriu na tela." : "Feito.");
                } catch (Exception e) { r.append("Não deu: ").append(e.getMessage()); }
                try {
                    respostas.put(new JSONObject().put("id", c.optString("id")).put("name", c.optString("name"))
                            .put("response", new JSONObject().put("resultado", r.toString().trim())));
                } catch (Exception e) { /* nada */ }
            }
            try { if (ws != null) ws.mandar(new JSONObject().put("toolResponse", new JSONObject().put("functionResponses", respostas)).toString()); }
            catch (Exception e) { /* caiu */ }
            runOnUiThread(() -> { estado.setText("Pode falar."); avatar.estado = 2; });
        });
    }

    private void terminou(int cod, String motivo) {
        if (!rodando) return;
        encerrar();
        estado.setText("A conversa terminou" + (motivo == null || motivo.isEmpty() ? "." : ": " + motivo));
        linha("Conversar de novo", null, this::comecar, null);
        falar("A conversa terminou.");
    }

    // ---------------------------------------------------------------- Som

    private void rotear(boolean ligar) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        if (ligar) {
            comFone = Fala.comFone(this);
            modoAntes = am.getMode();
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            if (!comFone) {
                if (Build.VERSION.SDK_INT >= 31) {
                    for (AudioDeviceInfo d : am.getAvailableCommunicationDevices())
                        if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(d); break; }
                } else setViva(am, true);
            }
        } else {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice(); else setViva(am, false);
            am.setMode(modoAntes);
        }
    }

    @SuppressWarnings("deprecation")
    private static void setViva(AudioManager am, boolean v) { am.setSpeakerphoneOn(v); }

    /** Do último valor até zero em 10 ms (240 amostras), e mais 100 ms de silêncio. */
    static byte[] descer(int de) {
        byte[] r = new byte[240 * 2 + 4800];
        for (int k = 0; k < 240; k++) {
            double x = 1 - (k + 1) / 240.0;
            int v = (int) Math.round(de * x * x);
            r[2 * k] = (byte) v;
            r[2 * k + 1] = (byte) (v >> 8);
        }
        return r;
    }

    /** O começo do pedaço sobe de zero em 5 ms (120 amostras). */
    static void subir(byte[] b) {
        int n = Math.min(120, b.length / 2);
        for (int k = 0; k < n; k++) {
            int v = (short) ((b[2 * k] & 0xff) | (b[2 * k + 1] << 8));
            v = (int) Math.round(v * (k / (double) n));
            b[2 * k] = (byte) v;
            b[2 * k + 1] = (byte) (v >> 8);
        }
    }

    @SuppressWarnings("MissingPermission")
    private void iniciarAudio() {
        int tam = Math.max(AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 6400);
        mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, tam * 2);
        try { if (AcousticEchoCanceler.isAvailable()) { AcousticEchoCanceler e = AcousticEchoCanceler.create(mic.getAudioSessionId()); if (e != null) e.setEnabled(true); } } catch (Exception e) { /* nada */ }
        try { if (NoiseSuppressor.isAvailable()) { NoiseSuppressor n = NoiseSuppressor.create(mic.getAudioSessionId()); if (n != null) n.setEnabled(true); } } catch (Exception e) { /* nada */ }
        alto = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2, 9600))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        alto.play();
        if (Persona.somAntes(this)) tocar.add(Voz.sino());
        // 1.9: sem estalo nem arranhado. Quando a fala acaba (ou a internet atrasa um pedaço), o som não pode cair de
        // repente para zero: o último valor desce até zero em 10 ms e vem um pouco de silêncio; quando volta, sobe em 5 ms.
        Thread falar = new Thread(() -> {
            int ultimo = 0;        // último valor escrito
            boolean calado = true; // o som já desceu até zero
            while (rodando) {
                byte[] b;
                try { b = tocar.poll(80, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return; }
                AudioTrack a = alto;
                if (recomecar) { recomecar = false; calado = true; ultimo = 0; }
                if (b == null) {
                    if (!calado && a != null) {
                        try { a.write(descer(ultimo), 0, 240 * 2 + 4800); } catch (Exception e) { return; }
                        ultimo = 0;
                        calado = true;
                    }
                    if (avatar.estado == 4 && System.currentTimeMillis() > falandoAte) avatar.estado = 2;
                    continue;
                }
                if ((b.length & 1) == 1) b = java.util.Arrays.copyOf(b, b.length - 1);
                if (b.length < 2) continue;
                if (calado) subir(b);
                calado = false;
                ultimo = (short) ((b[b.length - 2] & 0xff) | (b[b.length - 1] << 8));
                falandoAte = System.currentTimeMillis() + b.length / 48 + 500;
                avatar.estado = 4;
                avatar.nivel(nivel(b, b.length));
                if (a != null) try { a.write(b, 0, b.length); } catch (Exception e) { return; }
            }
        }, "conversa-alto");
        falar.start();
        mic.startRecording();
        Thread ouvir = new Thread(() -> {
            byte[] buf = new byte[3200]; // 100 ms
            while (rodando) {
                AudioRecord m = mic;
                if (m == null) return;
                int n = m.read(buf, 0, buf.length);
                if (n <= 0) continue;
                boolean elaFalando = System.currentTimeMillis() < falandoAte;
                if (micMudo || (!comFone && elaFalando)) continue; // sem fone: não ouve a si mesma
                if (!elaFalando) avatar.nivel(nivel(buf, n));
                try {
                    Soquete s = ws;
                    if (s != null && s.aberto()) s.mandar("{\"realtimeInput\":{\"audio\":{\"data\":\"" + Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                            + "\",\"mimeType\":\"audio/pcm;rate=16000\"}}}");
                } catch (Exception e) { return; }
            }
        }, "conversa-mic");
        ouvir.start();
    }

    private static float nivel(byte[] b, int n) {
        long s = 0;
        int q = 0;
        for (int k = 0; k + 1 < n; k += 8) { short v = (short) ((b[k] & 0xff) | (b[k + 1] << 8)); s += (long) v * v; q++; }
        return q == 0 ? 0 : (float) Math.min(1, Math.sqrt(s / (double) q) / 6000);
    }

    private void encerrar() {
        if (!rodando && ws == null && mic == null) return;
        rodando = false;
        pronto = false;
        Soquete s = ws;
        ws = null;
        if (s != null) s.fechar();
        AudioRecord m = mic;
        mic = null;
        if (m != null) try { m.stop(); m.release(); } catch (Exception e) { /* nada */ }
        AudioTrack a = alto;
        alto = null;
        if (a != null) try { a.pause(); a.flush(); a.stop(); a.release(); } catch (Exception e) { /* nada */ }
        tocar.clear();
        rotear(false);
        if (avatar != null) avatar.estado = 0;
    }

    // ---------------------------------------------------------------- Avatar (para quem enxerga)

    /** Um círculo que respira: azul ouvindo, cor viva falando, roxo fazendo algo, cinza parado. */
    static class Avatar extends View {
        volatile int estado = 0; // 0 parado, 1 conectando, 2 ouvindo, 3 fazendo, 4 falando
        private float alvo = 0, atual = 0;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Avatar(Context c) { super(c); }
        void nivel(float n) { alvo = Math.max(alvo * 0.6f, n); }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            long t = System.currentTimeMillis();
            atual += (alvo - atual) * 0.25f;
            alvo *= 0.92f;
            float cx = getWidth() / 2f, cy = getHeight() / 2f, base = Math.min(cx, cy) * 0.55f;
            float resp = (float) Math.sin(t / 700.0) * 0.04f;
            float r = base * (1 + resp + atual * 0.45f);
            int cor;
            switch (estado) {
                case 2: cor = 0xFF4FA3FF; break;
                case 3: cor = 0xFFB07CFF; break;
                case 4: cor = 0xFFFF8FB1; break;
                case 1: cor = 0xFF8899AA; break;
                default: cor = 0xFF556070;
            }
            p.setShader(new RadialGradient(cx, cy, r * 1.6f, new int[]{cor, cor & 0x55FFFFFF, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r * 1.6f, p);
            p.setShader(new RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.2f, new int[]{0xFFFFFFFF, cor}, null, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            postInvalidateOnAnimation();
        }
    }
}
