package br.cenafalada.app;

import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.DefaultGainProvider;
import androidx.media3.common.audio.GainProcessor;
import androidx.media3.common.audio.SpeedProvider;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.HslAdjustment;
import androidx.media3.effect.RgbAdjustment;
import androidx.media3.effect.RgbFilter;
import androidx.media3.effect.RgbMatrix;

import org.json.JSONObject;

import java.util.List;

/** Filtros de cor, brilho, contraste, velocidade e o fade do som de cada clipe. */
final class Efeitos {
    private Efeitos() {}

    static void filtros(JSONObject ef, List<Effect> video) {
        switch (ef.optString("filtro", "nenhum")) {
            case "pb": video.add(RgbFilter.createGrayscaleFilter()); break;
            case "sepia": video.add(sepia()); break;
            case "quente": video.add(new RgbAdjustment.Builder().setRedScale(1.12f).setGreenScale(1.03f).setBlueScale(0.85f).build()); break;
            case "frio": video.add(new RgbAdjustment.Builder().setRedScale(0.88f).setGreenScale(1.0f).setBlueScale(1.15f).build()); break;
            case "vivo": video.add(new HslAdjustment.Builder().adjustSaturation(40).build()); break;
            case "suave": video.add(new HslAdjustment.Builder().adjustSaturation(-40).build()); break;
            case "noite": video.add(new RgbAdjustment.Builder().setRedScale(0.7f).setGreenScale(0.85f).setBlueScale(1.2f).build()); video.add(new Brightness(-0.15f)); break;
            default: break;
        }
        int brilho = ef.optInt("brilho", 0), contraste = ef.optInt("contraste", 0);
        if (brilho != 0) video.add(new Brightness(Math.max(-1f, Math.min(1f, brilho / 100f))));
        if (contraste != 0) video.add(new Contrast(Math.max(-1f, Math.min(1f, contraste / 100f))));
    }

    /** Sépia: tons de marrom, como foto antiga. */
    private static RgbMatrix sepia() {
        // matriz 4x4 em ordem de coluna (OpenGL)
        final float[] m = {
                0.393f, 0.349f, 0.272f, 0,
                0.769f, 0.686f, 0.534f, 0,
                0.189f, 0.168f, 0.131f, 0,
                0, 0, 0, 1};
        return (t, hdr) -> m;
    }

    static SpeedProvider velocidade(float v) {
        return new SpeedProvider() {
            @Override public float getSpeed(long timeUs) { return v; }
            @Override public long getNextSpeedChangeTimeUs(long timeUs) { return C.TIME_UNSET; }
        };
    }

    /** Som aumentando na entrada e sumindo na saída, junto com a imagem. */
    static AudioProcessor fade(long entradaMs, long saidaMs, long durMs) {
        DefaultGainProvider.Builder g = new DefaultGainProvider.Builder(1f);
        if (entradaMs > 0) g.addFadeAt(0, entradaMs * 1000, DefaultGainProvider.FADE_IN_LINEAR);
        if (saidaMs > 0) g.addFadeAt(Math.max(0, (durMs - saidaMs) * 1000), saidaMs * 1000, DefaultGainProvider.FADE_OUT_LINEAR);
        return new GainProcessor(g.build());
    }
}
