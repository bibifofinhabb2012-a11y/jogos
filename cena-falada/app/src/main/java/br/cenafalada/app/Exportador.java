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
import androidx.media3.common.audio.DefaultGainProvider;
import androidx.media3.common.audio.GainProcessor;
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
 * Junta os clipes (cada um com seu corte, volume e textos), coloca a música de fundo e grava um MP4
 * (H.264 + AAC) na pasta Filmes/Linear Video. Progresso por window.exportando(pct),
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
    /**
     * Na prévia (CompositionPlayer) toda mídia de vídeo ou som precisa dizer a duração inteira, antes do corte;
     * sem isso a soma da sequência vira -9223372036854775807 (TIME_UNSET) e o tocador recusa com IllegalStateException.
     * Na exportação não precisa (a Transformer mede sozinha), então só mede quando maxLado > 0.
     */
    private static EditedMediaItem.Builder comDuracao(EditedMediaItem.Builder b, android.content.Context tela, String uri, boolean previa) {
        if (!previa) return b;
        try {
            long ms = Midia.info(tela, Midia.uri(uri)).optLong("duracao", 0);
            if (ms > 0) b.setDurationUs(ms * 1000);
        } catch (Exception e) { /* sem medida: deixa como estava */ }
        return b;
    }

    static Composition montar(android.content.Context tela, JSONObject p, int maxLado) throws Exception {
        final boolean previa = maxLado > 0;
        JSONArray clipes = p.getJSONArray("clipes");
        if (clipes.length() == 0) throw new Exception("O projeto não tem cenas.");
        int[] tam = tamanho(p, clipes.getJSONObject(0));
        if (maxLado > 0 && Math.max(tam[0], tam[1]) > maxLado) {
            float f = (float) maxLado / Math.max(tam[0], tam[1]);
            tam = new int[]{Math.round(tam[0] * f) & ~1, Math.round(tam[1] * f) & ~1};
        }
        int w = tam[0], hh = tam[1];

        JSONObject fundo = p.optJSONObject("fundo");
        String tipoFundo = fundo == null ? "nenhum" : fundo.optString("tipo", "nenhum");
        Bitmap fonteFundo = imagemDoFundo(tela, fundo);
        boolean fundoVideo = "video".equals(tipoFundo) && fundo.optString("arquivo").length() > 0;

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
                        .setEffects(new Effects(new ArrayList<>(), efeitosDeImagem(tela, c, i > 0 ? clipes.getJSONObject(i - 1) : null, w, hh, tipoFundo, fonteFundo, null))).build());
                continue;
            }
            MediaItem mi = new MediaItem.Builder().setUri(Midia.uri(c.getString("uri")))
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(ini).setEndPositionMs(fim > ini ? fim : C.TIME_END_OF_SOURCE).build())
                    .build();
            List<Effect> video = efeitosDeImagem(tela, c, i > 0 ? clipes.getJSONObject(i - 1) : null, w, hh, tipoFundo, fonteFundo, null);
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
            itens.add(comDuracao(new EditedMediaItem.Builder(mi), tela, c.getString("uri"), previa).setEffects(new Effects(audio, video)).build());
        }
        List<EditedMediaItemSequence> seqs = new ArrayList<>();
        seqs.add(new EditedMediaItemSequence.Builder(itens).experimentalSetForceAudioTrack(true).build());
        // vídeo de fundo: camada de baixo, repetindo, sem som; aparece onde a pessoa foi recortada
        if (fundoVideo) {
            List<Effect> vf = new ArrayList<>();
            vf.add(Presentation.createForWidthAndHeight(w, hh, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            EditedMediaItem bg = comDuracao(new EditedMediaItem.Builder(MediaItem.fromUri(Midia.uri(fundo.getString("arquivo")))), tela, fundo.getString("arquivo"), previa)
                    .setRemoveAudio(true)
                    .setEffects(new Effects(new ArrayList<>(), vf))
                    .build();
            seqs.add(new EditedMediaItemSequence.Builder(bg).setIsLooping(true).build());
        }

        // 4.1: na página a música e a narração viraram faixas. Enquanto a faixa delas está como veio (um trecho do
        // começo), a página ainda manda "musica" e "narracao" por aqui, para manter o abaixar e o sumir no fim
        // (e porque a exportação do PC só mistura estas duas). Mexida, a faixa vem em "faixas", sem envelope.
        JSONObject m = p.optJSONObject("musica");
        if (m != null && m.optString("uri").length() > 0) {
            List<AudioProcessor> av = new ArrayList<>();
            AudioProcessor env = envelope(m);
            if (env != null) av.add(env);
            av.add(volume(m.optInt("volume", 30) / 100f));
            long iniMusica = Math.max(0, m.optLong("ini", 0));
            MediaItem.Builder mb = new MediaItem.Builder().setUri(Midia.uri(m.getString("uri")));
            if (iniMusica > 0) mb.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(iniMusica).build());
            EditedMediaItem musica = comDuracao(new EditedMediaItem.Builder(mb.build()), tela, m.getString("uri"), previa)
                    .setRemoveVideo(true)
                    .setEffects(new Effects(av, new ArrayList<>()))
                    .build();
            seqs.add(new EditedMediaItemSequence.Builder(musica).setIsLooping(true).build());
        }
        // narração: a voz gravada por cima de tudo, do começo do vídeo, sem repetir
        JSONObject nr = p.optJSONObject("narracao");
        if (nr != null && nr.optString("uri").length() > 0) {
            List<AudioProcessor> an = new ArrayList<>();
            an.add(volume(nr.optInt("volume", 100) / 100f));
            long a = Math.max(0, nr.optLong("ini", 0)), b = nr.optLong("fim", 0);
            MediaItem.ClippingConfiguration.Builder cb = new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(a);
            if (b > a) cb.setEndPositionMs(b);
            EditedMediaItem voz = comDuracao(new EditedMediaItem.Builder(new MediaItem.Builder().setUri(Midia.uri(nr.getString("uri"))).setClippingConfiguration(cb.build()).build()), tela, nr.getString("uri"), previa)
                    .setRemoveVideo(true)
                    .setEffects(new Effects(an, new ArrayList<>()))
                    .build();
            seqs.add(new EditedMediaItemSequence.Builder(voz).build());
        }
        // faixas de áudio (3.6; 4.1 até 6, música e narração mexidas entram aqui): cada uma numa sequência própria, com espera até o momento em que entra.
        // "Repetir" vira cópias do trecho até o fim do vídeo (ate), sem setIsLooping: assim a espera não se repete
        // e a faixa nunca deixa o vídeo mais comprido.
        JSONArray fx = p.optJSONArray("faixas");
        if (fx != null) for (int k = 0; k < fx.length() && k < 6; k++) {
            JSONObject f = fx.optJSONObject(k);
            if (f == null) continue;                       // item estragado no projeto: pula, não derruba a exportação
            // 4.0: a faixa é uma lista de trechos (cada um aponta para um áudio do projeto e diz onde entra).
            // Vira uma sequência só: espera, trecho, espera, trecho... A página já mandou em ordem, sem sobrepor,
            // e com "ocupa" = quanto tempo do vídeo o trecho cobre (com repetir, as cópias enchem até o próximo).
            JSONArray trs = f.optJSONArray("trechos");
            if (trs != null) {
                float volF = f.optInt("volume", 100) / 100f;
                EditedMediaItemSequence.Builder sb = new EditedMediaItemSequence.Builder();
                long agora = 0; int nItens = 0; boolean primeiro = true;
                for (int t = 0; t < trs.length() && nItens < 400; t++) {
                    JSONObject tr = trs.optJSONObject(t);
                    if (tr == null) continue;
                    String turi = tr.optString("uri");
                    long a = Math.max(0, tr.optLong("ini", 0)), b = tr.optLong("fim", 0);
                    long entra = Math.max(agora, tr.optLong("entra", 0)), ocupa = tr.optLong("ocupa", 0);
                    // nunca passa do fim do vídeo, mesmo se a página mandar trechos sobrepostos (entra empurrado por "agora")
                    long ateF = f.optLong("ate", 0);
                    if (ateF > 0) ocupa = Math.min(ocupa, ateF - entra);
                    long len = b - a;
                    if (turi.isEmpty() || len <= 20 || ocupa <= 20) continue;
                    if (entra > agora) {
                        sb.addGap((entra - agora) * 1000);
                        // a Media3 exige forçar a trilha de som quando a sequência começa com um vazio
                        if (primeiro) sb.experimentalSetForceAudioTrack(true);
                    }
                    primeiro = false;
                    long falta = ocupa;
                    while (falta > 20 && nItens < 400) {
                        long d = Math.min(len, falta);
                        List<AudioProcessor> af = new ArrayList<>();
                        af.add(volume(volF));
                        MediaItem.ClippingConfiguration cc = new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(a).setEndPositionMs(a + d).build();
                        sb.addItem(comDuracao(new EditedMediaItem.Builder(new MediaItem.Builder().setUri(Midia.uri(turi)).setClippingConfiguration(cc).build()), tela, turi, previa)
                                .setRemoveVideo(true)
                                .setEffects(new Effects(af, new ArrayList<>()))
                                .build());
                        falta -= d; nItens++;
                    }
                    agora = entra + ocupa;
                }
                if (nItens > 0) seqs.add(sb.build());
                continue;
            }
            if (f.optString("uri").isEmpty()) continue;
            long a = Math.max(0, f.optLong("ini", 0)), b = f.optLong("fim", 0);
            long entra = Math.max(0, f.optLong("entra", 0)), ate = f.optLong("ate", 0);
            long trecho = b > a ? b - a : 0;
            if (trecho <= 0 || (ate > 0 && entra >= ate)) continue;
            long livre = ate > 0 ? ate - entra : trecho;
            List<EditedMediaItem> pedacos = new ArrayList<>();
            long falta = f.optBoolean("repetir") ? livre : Math.min(trecho, livre);
            while (falta > 20 && pedacos.size() < 200) {
                long d = Math.min(trecho, falta);
                List<AudioProcessor> af = new ArrayList<>();
                af.add(volume(f.optInt("volume", 100) / 100f));
                MediaItem.ClippingConfiguration cc = new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(a).setEndPositionMs(a + d).build();
                pedacos.add(comDuracao(new EditedMediaItem.Builder(new MediaItem.Builder().setUri(Midia.uri(f.getString("uri"))).setClippingConfiguration(cc).build()), tela, f.getString("uri"), previa)
                        .setRemoveVideo(true)
                        .setEffects(new Effects(af, new ArrayList<>()))
                        .build());
                falta -= d;
            }
            if (pedacos.isEmpty()) continue;
            EditedMediaItemSequence.Builder sb = new EditedMediaItemSequence.Builder();
            // espera no começo: a Media3 exige forçar a trilha de som quando a sequência começa com um vazio
            if (entra > 0) sb.addGap(entra * 1000).experimentalSetForceAudioTrack(true);
            sb.addItems(pedacos);
            seqs.add(sb.build());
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
        ServicoExportar.ligar(tela);
        transformer.start(comp, saida.getAbsolutePath());
        acompanhar();
    }

    /**
     * Efeitos de imagem de um clipe, na ordem: zoom, fundo, máscara, cor, tamanho final, textos e escurecer.
     * Na exportação relogio é null e os textos contam o tempo pelos quadros. Na prévia (tocador),
     * relogio dá a posição atual do clipe em ms, porque quem assiste pula para frente e para trás.
     */
    static List<Effect> efeitosDeImagem(android.content.Context ctx, JSONObject c, JSONObject anterior, int w, int hh, String tipoFundo, Bitmap fonteFundo, java.util.function.LongSupplier relogio) throws Exception {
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
        // pulo de zoom nas batidas da música
        Pulso pulso = Pulso.de(ef.optJSONArray("pulso"), ef.optInt("forcaPulso", 6), relogio);
        if (pulso != null) video.add(pulso);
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
        // transição: a última imagem do clipe anterior sai por cima do começo deste (embaixo dos textos)
        Passagem passagem = Passagem.de(ctx, c, anterior, w, hh, relogio);
        if (passagem != null) { ov.add(passagem); temOverlay = true; }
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

    /**
     * Volume da música ao longo do vídeo: mais baixa nos trechos de "abaixar" ([[ms, ms], ...], tempo do vídeo pronto,
     * para ouvir quem fala) e sumindo no fim ("fim", ms do vídeo, com "sumir" ms de duração). null se não muda nada.
     */
    static AudioProcessor envelope(JSONObject m) {
        JSONArray ab = m.optJSONArray("abaixar");
        long fim = m.optLong("fim", 0), sumir = m.optLong("sumir", 0);
        if ((ab == null || ab.length() == 0) && (fim <= 0 || sumir <= 0)) return null;
        final float baixo = (float) Math.max(0.05, Math.min(1, m.optDouble("nivelAbaixado", 0.25)));
        final long rampa = Math.max(1_000L, Math.min(10_000L, m.optLong("rampa", 350))) * 1000L; // µs para descer e para subir (0,001 a 10 s)
        DefaultGainProvider.Builder g = new DefaultGainProvider.Builder(1f);
        if (ab != null) for (int i = 0; i < ab.length(); i++) {
            JSONArray par = ab.optJSONArray(i);
            if (par == null || par.length() < 2) continue;
            long a = par.optLong(0) * 1000, b = par.optLong(1) * 1000;
            long ini = Math.max(0, a - rampa), dur = Math.max(2, b + rampa - ini);
            final long sobe = Math.max(1, a - ini), desce = rampa;
            final long total = dur;
            g.addFadeAt(ini, dur, (idx, n) -> {
                // idx/n é a fração do trecho; converte para µs dentro do trecho
                double us = (double) idx / n * total;
                if (us < sobe) return (float) (1 - (1 - baixo) * us / sobe);
                if (us > total - desce) return (float) (baixo + (1 - baixo) * (us - (total - desce)) / desce);
                return baixo;
            });
        }
        if (fim > 0 && sumir > 0) {
            long ini = Math.max(0, (fim - sumir) * 1000);
            g.addFadeAt(ini, Math.max(2, sumir * 1000), DefaultGainProvider.FADE_OUT_LINEAR);
            // depois do fim, silêncio (se a música repetir além do vídeo)
            g.addFadeAt(fim * 1000, 3_600_000_000L, (idx, n) -> 0f);
        }
        return new GainProcessor(g.build());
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
                    if (ph.progress / 5 != ultimo / 5) ServicoExportar.progresso(tela, ph.progress);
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
            ServicoExportar.desligar(tela);
            if (saida != null) saida.delete();
        });
    }

    private void terminou(ExportResult r) {
        transformer = null;
        ServicoExportar.desligar(tela);
        new Thread(() -> {
            try {
                Uri u = guardarNaGaleria(saida, nomeFinal);
                saida.delete();
                JSONObject o = new JSONObject().put("uri", u.toString()).put("nome", nomeFinal)
                        .put("duracao", r.durationMs).put("bytes", r.fileSizeBytes);
                tela.manterTela(false);
                tela.js("window.exportou && window.exportou(" + JSONObject.quote(o.toString()) + ")");
            } catch (Exception e) {
                erro("O vídeo ficou pronto, mas não consegui colocar na galeria: " + e.getMessage());
            }
        }).start();
    }

    private Uri guardarNaGaleria(File f, String nome) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, nome);
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Linear Video");
            v.put(MediaStore.Video.Media.IS_PENDING, 1);
            colecao = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Linear Video");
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
        ServicoExportar.desligar(tela);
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
}
