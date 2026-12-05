package br.vozinteira.app;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/**
 * Caminho do som durante a ligação.
 *
 * O motor de ligação da WebView põe o Android em "modo de comunicação" quando abre o microfone.
 * Nesse modo, com fone Bluetooth de música (A2DP) e sem o canal de chamada do fone (SCO), o Android
 * manda a voz e o TalkBack para o auricular ou o alto-falante. Por isso aqui o modo escolhido é
 * reaplicado sempre que alguém muda (a própria WebView, o TalkBack, outro app).
 *
 * modo: "musica" (modo normal, som como mídia, sai no fone de música), "chamada" (auricular ou
 * viva-voz), "normal" (fora de ligação). fone: usar o microfone do fone Bluetooth, o que obriga o
 * fone a entrar no perfil de chamada (SCO), com som de ligação comum nos dois sentidos.
 */
final class Som {
    private Som() {}

    static volatile String modo = "normal";
    static volatile boolean fone, alto;
    /** quantas vezes outro programa mudou o modo de áudio e foi preciso corrigir */
    static volatile int correcoes;

    private static Context ctx;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static boolean scoMeu, vigiando;
    private static Object ouvinteModo;
    private static AudioDeviceCallback ouvinteDispositivos;

    private static final Runnable guarda = new Runnable() {
        @Override public void run() {
            if (!vigiando) return;
            aplicar(true);
            h.postDelayed(this, 1500);
        }
    };

    static void definir(Context c, String novoModo) {
        ctx = c.getApplicationContext();
        h.post(() -> {
            modo = novoModo;
            if ("normal".equals(novoModo)) { parar(); return; }
            aplicar(false);
            vigiar();
        });
    }

    static void microfoneDoFone(Context c, boolean usar, Runnable depois) {
        ctx = c.getApplicationContext();
        h.post(() -> {
            fone = usar;
            if (!"normal".equals(modo)) aplicar(false);
            // o canal de chamada do fone leva um instante para abrir
            h.postDelayed(depois, usar ? 1800 : 600);
        });
    }

    static void altoFalante(Context c, boolean ligado) {
        ctx = c.getApplicationContext();
        h.post(() -> { alto = ligado; if (!"normal".equals(modo)) aplicar(false); });
    }

    private static AudioManager am() { return ctx == null ? null : (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE); }

    static boolean temFoneBluetooth(Context c) {
        ctx = c.getApplicationContext();
        return acharBluetooth(am()) != null || bluetoothAntigo(am());
    }

    /** O fone Bluetooth está mesmo com o microfone ligado agora? */
    @SuppressWarnings("deprecation")
    static boolean foneAtivo() {
        AudioManager am = am();
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            AudioDeviceInfo d = am.getCommunicationDevice();
            return d != null && ehBluetooth(d);
        }
        return am.isBluetoothScoOn();
    }

    private static boolean ehBluetooth(AudioDeviceInfo d) {
        int t = d.getType();
        return t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || (Build.VERSION.SDK_INT >= 31 && t == AudioDeviceInfo.TYPE_BLE_HEADSET);
    }

    private static AudioDeviceInfo acharBluetooth(AudioManager am) {
        if (am == null || Build.VERSION.SDK_INT < 31) return null;
        for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) if (ehBluetooth(d)) return d;
        return null;
    }

    private static boolean bluetoothAntigo(AudioManager am) {
        if (am == null || Build.VERSION.SDK_INT >= 31) return false;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return true;
        }
        return false;
    }

    private static AudioDeviceInfo acharAltoFalante(AudioManager am) {
        if (Build.VERSION.SDK_INT < 31) return null;
        for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
            if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return d;
        }
        return null;
    }

    /** Põe o som no caminho escolhido. Só mexe no que estiver diferente. */
    @SuppressWarnings("deprecation")
    private static void aplicar(boolean vigia) {
        AudioManager am = am();
        if (am == null) return;
        try {
            AudioDeviceInfo bt = fone ? acharBluetooth(am) : null;
            boolean usarFone = fone && (bt != null || bluetoothAntigo(am));
            int querModo = usarFone || "chamada".equals(modo) ? AudioManager.MODE_IN_COMMUNICATION : AudioManager.MODE_NORMAL;
            if (am.getMode() != querModo) {
                if (vigia) correcoes++;
                am.setMode(querModo);
            }
            if (Build.VERSION.SDK_INT >= 31) {
                AudioDeviceInfo atual = am.getCommunicationDevice();
                if (usarFone) {
                    if (atual == null || atual.getId() != bt.getId()) am.setCommunicationDevice(bt);
                } else if ("chamada".equals(modo) && alto) {
                    AudioDeviceInfo af = acharAltoFalante(am);
                    if (af != null && (atual == null || atual.getId() != af.getId())) am.setCommunicationDevice(af);
                } else if (atual != null && (ehBluetooth(atual) || atual.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)) {
                    am.clearCommunicationDevice();
                }
            } else {
                if (usarFone) {
                    if (!am.isBluetoothScoOn()) { am.startBluetoothSco(); am.setBluetoothScoOn(true); scoMeu = true; }
                } else if (scoMeu) {
                    am.setBluetoothScoOn(false); am.stopBluetoothSco(); scoMeu = false;
                }
                boolean querAlto = "chamada".equals(modo) && alto && !usarFone;
                if (am.isSpeakerphoneOn() != querAlto) am.setSpeakerphoneOn(querAlto);
            }
        } catch (Exception e) { /* o aparelho não deixou; tenta na próxima volta */ }
    }

    private static void vigiar() {
        if (vigiando) return;
        vigiando = true;
        correcoes = 0;
        h.postDelayed(guarda, 1500);
        AudioManager am = am();
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= 31 && ouvinteModo == null) {
            AudioManager.OnModeChangedListener o = m -> { if (vigiando) h.post(() -> aplicar(true)); };
            try { am.addOnModeChangedListener(ctx.getMainExecutor(), o); ouvinteModo = o; } catch (Exception e) { /* sem ouvinte */ }
        }
        if (ouvinteDispositivos == null) {
            ouvinteDispositivos = new AudioDeviceCallback() {
                @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { mudou(); }
                @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { mudou(); }
            };
            am.registerAudioDeviceCallback(ouvinteDispositivos, h);
        }
    }

    /** Fone conectou ou desconectou: reaplica e avisa a página, que reabre o microfone. */
    private static void mudou() {
        if (!vigiando) return;
        h.removeCallbacks(avisar);
        h.postDelayed(avisar, 1500);
    }

    private static final Runnable avisar = () -> {
        if (!vigiando) return;
        aplicar(false);
        h.postDelayed(() -> {
            MainActivity m = MainActivity.atual;
            if (m != null) m.js("window.somMudou && window.somMudou(" + temFoneBluetooth(ctx) + "," + foneAtivo() + ")");
        }, fone ? 1800 : 300);
    };

    @SuppressWarnings("deprecation")
    private static void parar() {
        vigiando = false;
        h.removeCallbacks(guarda);
        h.removeCallbacks(avisar);
        AudioManager am = am();
        if (am == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 31 && ouvinteModo != null) am.removeOnModeChangedListener((AudioManager.OnModeChangedListener) ouvinteModo);
        } catch (Exception e) { /* nada */ }
        ouvinteModo = null;
        try { if (ouvinteDispositivos != null) am.unregisterAudioDeviceCallback(ouvinteDispositivos); } catch (Exception e) { /* nada */ }
        ouvinteDispositivos = null;
        try {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice();
            else {
                if (scoMeu) { am.setBluetoothScoOn(false); am.stopBluetoothSco(); scoMeu = false; }
                am.setSpeakerphoneOn(false);
            }
            am.setMode(AudioManager.MODE_NORMAL);
        } catch (Exception e) { /* nada */ }
        alto = false;
    }
}
