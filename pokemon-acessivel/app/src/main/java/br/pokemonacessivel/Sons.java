package br.pokemonacessivel;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Os sons dos menus, feitos na hora: clique de item, escolher, voltar, abrir e fim de lista. */
final class Sons {
    private static final int TAXA = 22050;
    private final SoundPool banco = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build();
    private final int item, escolher, voltar, abrir, fim;

    Sons(Context c) {
        item = criar(c, "item", 35, 880);
        escolher = criar(c, "escolher", 70, 660, 990);
        voltar = criar(c, "voltar", 70, 660, 440);
        abrir = criar(c, "abrir", 50, 440, 550, 660);
        fim = criar(c, "fim", 120, 196);
    }

    /** Clique do item: mais grave quanto mais embaixo, para o lado da coluna. */
    void item(int posicao, int total, float lado) {
        float tom = total < 2 ? 1 : 1.6f - posicao * 0.9f / (total - 1);
        banco.play(item, 0.6f * Math.min(1, 1 - lado), 0.6f * Math.min(1, 1 + lado), 1, 0, tom);
    }

    void escolher() {
        tocar(escolher);
    }

    void voltar() {
        tocar(voltar);
    }

    void abrir() {
        tocar(abrir);
    }

    void fim() {
        tocar(fim);
    }

    void soltar() {
        banco.release();
    }

    private void tocar(int som) {
        banco.play(som, 0.7f, 0.7f, 1, 0, 1);
    }

    private int criar(Context c, String nome, int ms, int... notas) {
        int cada = TAXA * ms / 1000, amostras = cada * notas.length;
        ByteBuffer b = ByteBuffer.allocate(44 + amostras * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + amostras * 2).put("WAVEfmt ".getBytes()).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(TAXA).putInt(TAXA * 2).putShort((short) 2)
                .putShort((short) 16).put("data".getBytes()).putInt(amostras * 2);
        for (int n : notas) {
            for (int i = 0; i < cada; i++) {
                double forma = Math.min(1, Math.min(i, cada - i) / 80.0); // sem estalo nas pontas
                b.putShort((short) (Math.sin(2 * Math.PI * n * i / TAXA) * forma * 12000));
            }
        }
        File f = new File(c.getCacheDir(), "som-" + nome + ".wav");
        try (FileOutputStream s = new FileOutputStream(f)) {
            s.write(b.array());
        } catch (IOException e) {
            return 0;
        }
        return banco.load(f.getPath(), 1);
    }
}
