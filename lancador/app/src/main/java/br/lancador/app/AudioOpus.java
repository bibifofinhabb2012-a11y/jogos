package br.lancador.app;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Gera a voz da Ágata (o mesmo áudio que ela fala) num arquivo WAV (PCM 16 bits mono), que o Atendente recebe e
 * transforma em mensagem de voz OGG/Opus pelo Baileys (ver atendente/bot/src/opus.js). O Atendente manda como o
 * "áudio" do WhatsApp (a bolinha, ptt).
 *
 * Por que WAV aqui e o OGG/Opus no Atendente: o codificador de Opus do Android (c2.android.opus.encoder) + MediaMuxer
 * variam por aparelho e geravam um OGG que o WhatsApp mostrava mas não tocava (nem no aparelho de quem recebe, nem no
 * de quem manda). Fazer o OGG/Opus no Node (opusscript, Opus puro em JS) sai igual em qualquer aparelho e dá para
 * testar o arquivo fora do celular. Aqui ficou só o PCM cru (WAV), que é simples e sempre o mesmo.
 *
 * gerarAudio escolhe a voz igual ao Respostas.salvarAudio: Gemini ou ElevenLabs viram PCM direto; as outras (voz do
 * Android, Groq, gerada) passam pelo mecanismo do Android gravando um WAV, que a gente relê. Mono.
 */
final class AudioOpus {
    private AudioOpus() {}

    /** true se dá para gerar o áudio da Ágata (agora é só WAV: vale em qualquer versão do Android). */
    static boolean disponivel() {
        return true;
    }

    /**
     * Gera o áudio da fala da Ágata em WAV (PCM 16 bits mono) no arquivo saida. Bloqueia (chame fora da linha
     * principal). Devolve true se deu certo e o arquivo tem conteúdo.
     */
    static boolean gerarAudio(Context c, String texto, File saida) throws Exception {
        int[] taxa = new int[1];
        byte[] pcm = vozParaPcm(c, texto, taxa);
        if (pcm == null || pcm.length < 200) throw new Exception("Não consegui gerar a voz.");
        pcmParaWav(pcm, taxa[0], saida);
        return saida.exists() && saida.length() > 100;
    }

    /** Produz o PCM 16 bits mono da voz escolhida; taxa[0] recebe a taxa de amostragem. */
    private static byte[] vozParaPcm(Context c, String texto, int[] taxa) throws Exception {
        String v = Persona.voz(c);
        if (v.equals("gemini") || v.equals("eleven")) {
            byte[] pcm = Voz.limparFim(Voz.sintetizar(c, texto));
            taxa[0] = 24000;
            return pcm;
        }
        // voz do Android: usa o MESMO mecanismo e velocidade que a Ágata fala (ver Fala.criar), não o TTS padrão
        // do sistema — senão o áudio saía na voz padrão do aparelho (p.ex. Eloquence) em vez da voz escolhida.
        String motor = "sistema".equals(v) ? Persona.prefs(c).getString("motor", "") : "";
        float vel = c.getSharedPreferences("modo_ia", Context.MODE_PRIVATE).getFloat("velocidade_voz", 1.2f);
        File wav = File.createTempFile("agata", ".wav", c.getCacheDir());
        try {
            if (!falarParaWav(c, texto, wav, motor, vel)) {
                // o motor escolhido não deu: tenta o padrão do Android, para não ficar sem áudio
                if (!motor.isEmpty() && falarParaWav(c, texto, wav, "", vel)) return lerWav(wav, taxa);
                throw new Exception("A voz do Android não gravou.");
            }
            return lerWav(wav, taxa);
        } finally {
            wav.delete();
        }
    }

    /**
     * Usa o mecanismo de voz do Android para gravar o texto num WAV. Espera terminar.
     * motor: pacote do mecanismo escolhido para a Ágata ("" = o padrão do sistema); vel: velocidade da fala.
     */
    private static boolean falarParaWav(Context c, String texto, File wav, String motor, float vel) throws Exception {
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        final boolean[] ok = {false};
        final android.speech.tts.TextToSpeech[] t = new android.speech.tts.TextToSpeech[1];
        android.speech.tts.TextToSpeech.OnInitListener init = st -> {
            if (st != android.speech.tts.TextToSpeech.SUCCESS) { pronto.countDown(); return; }
            t[0].setLanguage(new java.util.Locale("pt", "BR"));
            try { t[0].setSpeechRate(vel); } catch (Exception e) { /* mantém o padrão */ }
            t[0].setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { ok[0] = true; pronto.countDown(); }
                @Override public void onError(String id) { pronto.countDown(); }
            });
            String limitado = texto.length() > 3900 ? texto.substring(0, 3900) : texto;
            if (t[0].synthesizeToFile(limitado, null, wav, "agata") != android.speech.tts.TextToSpeech.SUCCESS) pronto.countDown();
        };
        t[0] = (motor == null || motor.isEmpty())
                ? new android.speech.tts.TextToSpeech(c.getApplicationContext(), init)
                : new android.speech.tts.TextToSpeech(c.getApplicationContext(), init, motor);
        try { pronto.await(30, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* segue */ }
        try { t[0].shutdown(); } catch (Exception e) { /* já era */ }
        return ok[0] && wav.exists() && wav.length() > 100;
    }

    /** Lê um WAV PCM 16 bits; taxa[0] recebe a taxa. Mistura para mono se vier estéreo. */
    private static byte[] lerWav(File wav, int[] taxa) throws Exception {
        byte[] todo;
        try (FileInputStream in = new FileInputStream(wav)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            todo = bo.toByteArray();
        }
        if (todo.length < 44) throw new Exception("WAV curto demais.");
        ByteBuffer bb = ByteBuffer.wrap(todo).order(ByteOrder.LITTLE_ENDIAN);
        int canais = bb.getShort(22) & 0xffff;
        taxa[0] = bb.getInt(24);
        // acha o pedaço "data"
        int pos = 12;
        int ini = 44, tam = todo.length - 44;
        while (pos + 8 <= todo.length) {
            int id = bb.getInt(pos);
            int t = bb.getInt(pos + 4);
            if (id == 0x61746164) { ini = pos + 8; tam = Math.min(t, todo.length - ini); break; } // "data"
            pos += 8 + t + (t & 1);
        }
        if (canais <= 1) {
            byte[] mono = new byte[tam];
            System.arraycopy(todo, ini, mono, 0, tam);
            return mono;
        }
        // estéreo -> mono (média dos canais)
        int amostras = tam / (2 * canais);
        byte[] mono = new byte[amostras * 2];
        ByteBuffer src = ByteBuffer.wrap(todo, ini, tam).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer dst = ByteBuffer.wrap(mono).order(ByteOrder.LITTLE_ENDIAN);
        for (int k = 0; k < amostras; k++) {
            int soma = 0;
            for (int ch = 0; ch < canais; ch++) soma += src.getShort();
            dst.putShort((short) (soma / canais));
        }
        return mono;
    }

    /** Escreve o PCM (16 bits, mono) num WAV com cabeçalho RIFF. */
    static void pcmParaWav(byte[] pcm, int taxa, File saida) throws Exception {
        if (saida.exists()) saida.delete();
        int canais = 1, bits = 16;
        int blocoBytes = canais * bits / 8;
        int bytesPorSeg = taxa * blocoBytes;
        ByteBuffer cab = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        cab.put("RIFF".getBytes("US-ASCII"));
        cab.putInt(36 + pcm.length);
        cab.put("WAVE".getBytes("US-ASCII"));
        cab.put("fmt ".getBytes("US-ASCII"));
        cab.putInt(16); // tamanho do fmt
        cab.putShort((short) 1); // PCM
        cab.putShort((short) canais);
        cab.putInt(taxa);
        cab.putInt(bytesPorSeg);
        cab.putShort((short) blocoBytes);
        cab.putShort((short) bits);
        cab.put("data".getBytes("US-ASCII"));
        cab.putInt(pcm.length);
        try (FileOutputStream out = new FileOutputStream(saida)) {
            out.write(cab.array());
            out.write(pcm);
        }
    }
}
