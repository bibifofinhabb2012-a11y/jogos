package br.pokemonacessivel;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;

/** O emulador (mGBA) com os scripts do Pokemon Access. Só a linha do jogo chama. */
final class Nucleo {
    static {
        System.loadLibrary("poke");
    }

    static native boolean abrir(String rom, String save, String pasta, String vba, String dados);
    static native void fechar();
    static native void quadro(int teclas);
    static native void comando(String teclas);
    static native byte[] falas();
    static native byte[] sons();
    static native byte[] erro();
    static native int audio(short[] destino, int taxa);
    static native void tela(Bitmap b);
    static native boolean estado(String caminho, boolean gravar);

    static String texto(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
