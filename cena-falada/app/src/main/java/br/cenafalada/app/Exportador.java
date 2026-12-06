package br.cenafalada.app;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.OverlaySettings;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import androidx.media3.common.audio.ChannelMixingMatrix;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.Crop;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;

import com.google.common.collect.ImmutableList;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Junta os clipes (cada um com seu corte, volume e textos), põe a música de fundo e grava um MP4
 * (H.264 + AAC) na pasta Filmes/Cena Falada. Progresso por window.exportando(pct),
 * fim por window.exportou(json) ou window.exportErro(motivo).
 */
final class Exportador {
    private final MainActivity tela;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Transformer transformer;
    private File saida;
    private String nomeFinal;

    Exportador(MainActivity tela) { this.tela = tela; }

    void exportar(String json) {
        h.post(() -> {
            try {
                if (transformer != null) throw new Exception("Já tem uma exportação em andamento.");
                JSONObject p = new JSONObject(json);
                comecar(p);
            } catch (Exception e) {
                transformer = null;
                erro("Não consegui começar: " + e.getMessage());
            }
        });
    }

    private void comecar(JSONObject p) throws Exception {
        Composition comp = montar(tela, p, 0);

        depoisDeMontar(p, comp, p.optString("nome", "video").replaceAll("[\\\\/:*?\"<>|]", "-").trim());
    }

    /** O projeto inteiro como a Media3 entende. maxLado > 0 diminui o tamanho (prévia na tela, mais leve). */
    static Composition montar(android.content.Context tela, JSONObject p, int maxLado) throws Exception {
        JSONArray clipes = p.getJSONArray("clipes");
        if (clipes.length() == 0) throw new Exception("O projeto não tem clipes.");
        int[] tam = tamanho(p, clipes.getJSONObject(0));
        if (maxLado > 0 && Math.max(tam[0], tam[1]) > maxLado) {
            float f = (float) maxLado / Math.max(tam[0], tam[1]);
            tam = new int[]{Math.round(tam[0] * f) & ~1, Math.round(tam[1] * f) & ~1};
        }
        int w = tam[0], hh = tam[1];

        JSONObject fundo = p.optJSONObject("fundo");
        String tipoFundo = fundo == null ? "nenhum" : fundo.optString("tipo", "nenhum");
        Bitmap fonteFundo = imagemDoFundo(tela, fundo);
        boolean fundoVideo = "video".equals(tipoFundo);

        List<EditedMediaItem> itens = new ArrayList<>();
        for (int i = 0; i < clipes.length(); i++) {
            JSONObject c = clipes.getJSONObject(i);
            long ini = c.optLong("ini"), fim = c.optLong("fim");
            long dur = Math.max(1, fim - ini);
            JSONObject ef = c.optJSONObject("efeitos");
            if (ef == null) ef = new JSONObject();
            if (c.optBoolean("imagem")) {
                // foto no meio do vídeo: imagem parada pelo tempo escolhido, sem som próprio (a música segue por baixo)
                MediaItem foto = new MediaItem.Builder().setUri(Midia.uri(c.getString("uri"))).setImageDurationMs(dur).build();
                itens.add(new EditedMediaItem.Builder(foto).setFrameRate(30)
                        .setEffects(new Effects(new ArrayList<>(), efeitosDeImagem(c, w, hh, tipoFundo, fonteFundo, null))).build());
                continue;
            }
            MediaItem mi = new MediaItem.Builder().setUri(Midia.uri(c.getString("uri")))
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(ini).setEndPositionMs(fim > ini ? fim : C.TIME_END_OF_SOURCE).build())
                    .build();
            List<Effect> video = efeitosDeImagem(c, w, hh, tipoFundo, fonteFundo, null);
            List<AudioProcessor> audio = new ArrayList<>();
            long entrada = Math.min(ef.optLong("entrada", 0), dur / 2), saidaMs = Math.min(ef.optLong("saida", 0), dur / 2);
            if (entrada > 0 || saidaMs > 0) audio.add(Efeitos.fade(entrada, saidaMs, dur));
            audio.add(volume(c.optInt("volume", 100) / 100f));
            // velocidade por último, para os tempos dos efeitos serem os do clipe original
            float vel = (float) ef.optDouble("velocidade", 1.0);
            if (Math.abs(vel - 1f) > 0.01f) {
                android.util.Pair<AudioProcessor, Effect> par = Effects.createExperimentalSpeedChangingEffect(Efeitos.velocidade(vel));
                audio.add(par.first);
                video.add(par.second);
            }
            itens.add(new EditedMediaItem.Builder(mi).setEffects(new Effects(audio, video)).build());
        }
        List<EditedMediaItemSequence> seqs = new ArrayList<>();
        seqs.add(new EditedMediaItemSequence.Builder(itens).experimentalSetForceAudioTrack(true).build());
        // vídeo de fundo: camada de baixo, repetindo, sem som; aparece onde a pessoa foi recortada
        if (fundoVideo) {
            List<Effect> vf = new ArrayList<>();
            vf.add(Presentation.createForWidthAndHeight(w, hh, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            EditedMediaItem bg = new EditedMediaItem.Builder(MediaItem.fromUri(Midia.uri(fundo.getString("arquivo"))))
                    .setRemoveAudio(true)
                    .setEffects(new Effects(new ArrayList<>(), vf))
                    .build();
            seqs.add(new EditedMediaItemSequence.Builder(bg).setIsLooping(true).build());
        }

        JSONObject m = p.optJSONObject("musica");
        if (m != null && m.optString("uri").length() > 0) {
            List<AudioProcessor> av = new ArrayList<>();
            av.add(volume(m.optInt("volume", 30) / 100f));
            EditedMediaItem musica = new EditedMediaItem.Builder(MediaItem.fromUri(Midia.uri(m.getString("uri"))))
                    .setRemoveVideo(true)
                    .setEffects(new Effects(av, new ArrayList<>()))
                    .build();
            seqs.add(new EditedMediaItemSequence.Builder(musica).setIsLooping(true).build());
        }
        return new Composition.Builder(seqs).build();
    }

    private void depoisDeMontar(JSONObject p, Composition comp, String nome) {
        if (nome.isEmpty()) nome = "video";
        nomeFinal = nome + ".mp4";
        saida = new File(tela.getCacheDir(), "exportando.mp4");
        if (saida.exists()) saida.delete();

        transformer = new Transformer.Builder(tela)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition c, ExportResult r) { terminou(r); }
                    @Override public void onError(Composition c, ExportResult r, ExportException e) {
                        transformer = null;
                        erro("A exportação falhou: " + e.getMessage() + (e.getCause() != null ? " (" + e.getCause().getMessage() + ")" : ""));
                    }
                })
                .build();
        tela.manterTela(true);
        transformer.start(comp, saida.getAbsolutePath());
        acompanhar();
    }

    /**
     * Efeitos de imagem de um clipe, na ordem: zoom, fundo, máscara, cor, tamanho final, textos e escurecer.
     * Na exportação relogio é null e os textos contam o tempo pelos quadros. Na prévia (tocador),
     * relogio dá a posição atual do clipe em ms, porque quem assiste pula para frente e para trás.
     */
    static List<Effect> efeitosDeImagem(JSONObject c, int w, int hh, String tipoFundo, Bitmap fonteFundo, java.util.function.LongSupplier relogio) throws Exception {
        long ini = c.optLong("ini"), fim = c.optLong("fim");
        long dur = Math.max(1, fim - ini);
        JSONObject ef = c.optJSONObject("efeitos");
        if (ef == null) ef = new JSONObject();
        List<Effect> video = new ArrayList<>();
        // zoom: corta as bordas, mantendo o centro
        float zoom = ef.optInt("zoom", 100) / 100f;
        if (zoom > 1.01f) video.add(new Crop(-1 / zoom, 1 / zoom, -1 / zoom, 1 / zoom));
        // foto parada: movimento lento
        if (c.optBoolean("imagem")) { Movimento mv = Movimento.de(c.optString("movimento", "aproximar"), dur); if (mv != null) video.add(mv); }
        // fundo atrás da pessoa
        if (tipoFundo != null && !"nenhum".equals(tipoFundo) && c.optBoolean("fundo", true)) {
            if ("desfocar".equals(tipoFundo)) video.add(Fundo.efeito("desfocar", null));
            else if ("video".equals(tipoFundo)) video.add(Fundo.efeito("transparente", null));
            else if (fonteFundo != null) {
                int cw = Math.max(1, c.optInt("largura", w)), ch = Math.max(1, c.optInt("altura", hh));
                float f = 720f / Math.max(cw, ch);
                video.add(Fundo.efeito("imagem", Fundo.preencher(fonteFundo, Math.max(2, Math.round(cw * f)), Math.max(2, Math.round(ch * f)))));
            }
        }
        // máscara de bicho e acessório: depois do fundo (para as orelhas não serem apagadas), antes da cor
        String bicho = ef.optString("mascara", "nenhuma"), acessorio = ef.optString("acessorio", "nenhum");
        if (Mascara.temAlgo(bicho, acessorio)) video.add(Mascara.efeito(bicho, acessorio));
        Efeitos.filtros(ef, video);
        video.add(Presentation.createForWidthAndHeight(w, hh, Presentation.LAYOUT_SCALE_TO_FIT));
        ImmutableList.Builder<TextureOverlay> ov = ImmutableList.builder();
        boolean temOverlay = false;
        JSONArray textos = c.optJSONArray("textos");
        if (textos != null) for (int k = 0; k < textos.length(); k++) { ov.add(new TextoNaTela(textos.getJSONObject(k), w, hh, relogio)); temOverlay = true; }
        // escurecer na entrada e na saída
        long entrada = Math.min(ef.optLong("entrada", 0), dur / 2), saidaMs = Math.min(ef.optLong("saida", 0), dur / 2);
        if (entrada > 0 || saidaMs > 0) { ov.add(new Escurecer(entrada, saidaMs, dur, w, hh, relogio)); temOverlay = true; }
        if (temOverlay) video.add(new OverlayEffect(ov.build()));
        return video;
    }

    /** Imagem do fundo do projeto (cor ou foto), ou null. */
    static Bitmap imagemDoFundo(android.content.Context ctx, JSONObject fundo) throws Exception {
        String tipo = fundo == null ? "nenhum" : fundo.optString("tipo", "nenhum");
        if ("imagem".equals(tipo)) return abrirImagem(ctx, fundo.getString("arquivo"));
        if ("cor".equals(tipo)) return Fundo.cor(Color.parseColor(fundo.optString("cor", "#00a050")), 64, 64);
        return null;
    }

    /** Tamanho final: o formato escolhido, ou o do primeiro clipe, na altura pedida (números pares). */
    static int[] tamanho(JSONObject p, JSONObject primeiro) {
        int alt = p.optInt("altura", 1080);
        String f = p.optString("formato", "original");
        int w, hh;
        switch (f) {
            case "vertical": w = alt; hh = alt * 16 / 9; break;
            case "horizontal": w = alt * 16 / 9; hh = alt; break;
            case "quadrado": w = alt; hh = alt; break;
            default: {
                int lw = Math.max(1, primeiro.optInt("largura", 1080)), lh = Math.max(1, primeiro.optInt("altura", 1920));
                // "altura" = o lado menor, como 720p e 1080p
                if (lw <= lh) { w = alt; hh = Math.round((float) alt * lh / lw); }
                else { hh = alt; w = Math.round((float) alt * lw / lh); }
            }
        }
        return new int[]{w & ~1, hh & ~1};
    }

    private static Bitmap abrirImagem(android.content.Context tela, String caminho) throws Exception {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = tela.getContentResolver().openInputStream(Midia.uri(caminho))) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
        int amostra = 1;
        while (Math.max(o.outWidth, o.outHeight) / amostra > 2048) amostra *= 2;
        o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = amostra;
        try (InputStream in = tela.getContentResolver().openInputStream(Midia.uri(caminho))) {
            Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
            if (b == null) throw new Exception("não consegui abrir a imagem do fundo");
            return b;
        }
    }

    static ChannelMixingAudioProcessor volume(float v) {
        ChannelMixingAudioProcessor p = new ChannelMixingAudioProcessor();
        for (int ent = 1; ent <= 2; ent++) p.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(ent, 2).scaleBy(v));
        return p;
    }

    private void acompanhar() {
        ProgressHolder ph = new ProgressHolder();
        h.postDelayed(new Runnable() {
            int ultimo = -1;
            @Override public void run() {
                if (transformer == null) return;
                if (transformer.getProgress(ph) == Transformer.PROGRESS_STATE_AVAILABLE && ph.progress != ultimo) {
                    ultimo = ph.progress;
                    tela.js("window.exportando && window.exportando(" + ph.progress + ")");
                }
                h.postDelayed(this, 500);
            }
        }, 500);
    }

    void cancelar() {
        h.post(() -> {
            if (transformer != null) { transformer.cancel(); transformer = null; }
            tela.manterTela(false);
            if (saida != null) saida.delete();
        });
    }

    private void terminou(ExportResult r) {
        transformer = null;
        new Thread(() -> {
            try {
                Uri u = guardarNaGaleria(saida, nomeFinal);
                saida.delete();
                JSONObject o = new JSONObject().put("uri", u.toString()).put("nome", nomeFinal)
                        .put("duracao", r.durationMs).put("bytes", r.fileSizeBytes);
                tela.manterTela(false);
                tela.js("window.exportou && window.exportou(" + JSONObject.quote(o.toString()) + ")");
            } catch (Exception e) {
                erro("O vídeo ficou pronto, mas não consegui pôr na galeria: " + e.getMessage());
            }
        }).start();
    }

    private Uri guardarNaGaleria(File f, String nome) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, nome);
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Cena Falada");
            v.put(MediaStore.Video.Media.IS_PENDING, 1);
            colecao = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Cena Falada");
            if (!pasta.exists()) pasta.mkdirs();
            v.put(MediaStore.Video.Media.DATA, new File(pasta, nome).getAbsolutePath());
            colecao = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        }
        Uri u = tela.getContentResolver().insert(colecao, v);
        if (u == null) throw new Exception("o Android não criou o arquivo");
        try (InputStream in = new FileInputStream(f); OutputStream out = tela.getContentResolver().openOutputStream(u)) {
            if (out == null) throw new Exception("o Android não abriu o arquivo");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues fim = new ContentValues();
            fim.put(MediaStore.Video.Media.IS_PENDING, 0);
            tela.getContentResolver().update(u, fim, null, null);
        }
        return u;
    }

    private void erro(String motivo) {
        tela.manterTela(false);
        tela.js("window.exportErro && window.exportErro(" + JSONObject.quote(motivo) + ")");
    }

    /** Tela preta que some no começo e aparece no fim do clipe. */
    static final class Escurecer extends BitmapOverlay {
        private final Bitmap preto;
        private final long entradaUs, saidaUs, durUs;
        private final java.util.function.LongSupplier relogio;
        private long baseUs = C.TIME_UNSET;

        Escurecer(long entradaMs, long saidaMs, long durMs, int w, int h, java.util.function.LongSupplier relogio) {
            this.relogio = relogio;
            preto = Bitmap.createBitmap(Math.max(2, w), Math.max(2, h), Bitmap.Config.ARGB_8888);
            preto.eraseColor(Color.BLACK);
            entradaUs = entradaMs * 1000; saidaUs = saidaMs * 1000; durUs = durMs * 1000;
        }

        @Override public Bitmap getBitmap(long t) { return preto; }

        @Override public OverlaySettings getOverlaySettings(long t) {
            if (baseUs == C.TIME_UNSET) baseUs = t;
            long rel = relogio != null ? relogio.getAsLong() * 1000 : t - baseUs;
            float a = 0;
            if (entradaUs > 0 && rel < entradaUs) a = 1f - (float) rel / entradaUs;
            if (saidaUs > 0 && rel > durUs - saidaUs) a = Math.max(a, Math.min(1f, (float) (rel - (durUs - saidaUs)) / saidaUs));
            return new StaticOverlaySettings.Builder().setAlphaScale(Math.max(0f, Math.min(1f, a))).build();
        }
    }

    /**
     * Um texto na tela: aparece de `ini` até `ini + dur` (ms contados do começo do clipe), no topo, centro ou base,
     * branco com contorno e fundo escuro, quebrando linha para caber em 90% da largura.
     * O tempo é medido a partir do primeiro quadro que este clipe desenha, seja qual for a contagem da biblioteca.
     */
    static final class TextoNaTela extends BitmapOverlay {
        private final Bitmap imagem;
        private final long iniUs, fimUs;
        private final OverlaySettings visivel, escondido;
        private final java.util.function.LongSupplier relogio;
        private long baseUs = C.TIME_UNSET;

        TextoNaTela(JSONObject t, int w, int h, java.util.function.LongSupplier relogio) {
            this.relogio = relogio;
            String texto = t.optString("texto", "");
            iniUs = t.optLong("ini") * 1000;
            long dur = t.optLong("dur", 3000);
            fimUs = dur <= 0 ? Long.MAX_VALUE : iniUs + dur * 1000;
            String tam = t.optString("tamanho", "medio");
            float fonte = h * Math.min(w, h) / (float) Math.max(w, h) * ("grande".equals(tam) ? 0.085f : "pequeno".equals(tam) ? 0.045f : 0.062f);
            fonte = Math.max(18, Math.min(fonte, w * 0.09f));
            TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setTextSize(fonte);
            tp.setColor(Color.WHITE);
            tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            int larguraMax = (int) (w * 0.9f);
            StaticLayout lay = layout(texto, tp, larguraMax);
            int lw = 0;
            for (int i = 0; i < lay.getLineCount(); i++) lw = Math.max(lw, (int) Math.ceil(lay.getLineWidth(i)));
            lay = layout(texto, tp, Math.max(1, lw));
            int pad = (int) (fonte * 0.35f);
            imagem = Bitmap.createBitmap(lw + 2 * pad, lay.getHeight() + 2 * pad, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(imagem);
            Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
            fundo.setColor(Color.argb(150, 0, 0, 0));
            cv.drawRoundRect(new RectF(0, 0, imagem.getWidth(), imagem.getHeight()), pad, pad, fundo);
            cv.translate(pad, pad);
            // contorno preto e depois o texto branco: lê bem em qualquer fundo
            TextPaint contorno = new TextPaint(tp);
            contorno.setStyle(Paint.Style.STROKE);
            contorno.setStrokeWidth(fonte * 0.08f);
            contorno.setColor(Color.BLACK);
            layout(texto, contorno, Math.max(1, lw)).draw(cv);
            lay.draw(cv);

            String pos = t.optString("posicao", "base");
            float y = "topo".equals(pos) ? 0.8f : "centro".equals(pos) ? 0f : -0.8f;
            float ancora = "topo".equals(pos) ? 1f : "centro".equals(pos) ? 0f : -1f;
            visivel = new StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0, y).setOverlayFrameAnchor(0, ancora).build();
            escondido = new StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0, y).setOverlayFrameAnchor(0, ancora).setAlphaScale(0f).build();
        }

        private static StaticLayout layout(String s, TextPaint tp, int largura) {
            if (Build.VERSION.SDK_INT >= 23) {
                return StaticLayout.Builder.obtain(s, 0, s.length(), tp, largura).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
            }
            return new StaticLayout(s, tp, largura, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
        }

        private boolean aparece(long t) {
            if (baseUs == C.TIME_UNSET) baseUs = t;
            long rel = relogio != null ? relogio.getAsLong() * 1000 : t - baseUs;
            return rel >= iniUs && rel < fimUs;
        }

        @Override public Bitmap getBitmap(long t) { return imagem; }

        @Override public OverlaySettings getOverlaySettings(long t) { return aparece(t) ? visivel : escondido; }
    }
}
