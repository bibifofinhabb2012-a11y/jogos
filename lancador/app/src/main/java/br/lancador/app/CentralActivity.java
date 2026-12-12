package br.lancador.app;

import android.app.AlertDialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.nfc.NfcAdapter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Button;

import java.util.ArrayList;
import java.util.List;

/**
 * Central de controle (1.3): cada linha diz o nome e o estado ("Wi-Fi, ligado, rede Casa"); tocar liga ou desliga,
 * e as ações do TalkBack dão as outras opções. O que o Android deixa qualquer app fazer funciona direto (lanterna,
 * volumes, brilho e rotação depois de uma permissão, Não perturbe depois de outra); o resto (Wi-Fi, dados, avião,
 * Bluetooth, localização, NFC, economia de bateria, bloquear e reiniciar) vai pelo Shizuku, sem root. Sem o Shizuku,
 * a linha abre o painel ou a tela de ajuste certa do Android.
 */
public class CentralActivity extends TelaBase {
    interface Montar { String montar(List<Object[]> acoes); }

    private static class Linha {
        final Montar m; final List<Object[]> acoes = new ArrayList<>(); Button b;
        Linha(Montar m) { this.m = m; }
    }

    private final List<Linha> linhas = new ArrayList<>();
    private AudioManager som;
    private CameraManager cameras;
    private String idLanterna;
    private boolean lanterna;
    private String rede = "";      // nome da rede Wi-Fi (pelo Shizuku)
    private String dadosShizuku = null;

    private final CameraManager.TorchCallback ouvinteLanterna = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean ligada) {
            if (id.equals(idLanterna)) { lanterna = ligada; atualizar(); }
        }
    };
    private final BroadcastReceiver mudancas = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { h.removeCallbacks(atualizarJa); h.postDelayed(atualizarJa, 300); }
    };
    private final Runnable atualizarJa = this::atualizar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Central de controle");
        som = (AudioManager) getSystemService(AUDIO_SERVICE);
        cameras = (CameraManager) getSystemService(CAMERA_SERVICE);
        try {
            for (String id : cameras.getCameraIdList()) {
                Boolean f = cameras.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (f != null && f) { idLanterna = id; break; }
            }
            cameras.registerTorchCallback(ouvinteLanterna, h);
        } catch (Exception e) { idLanterna = null; }
        montarLinhas();
        botaoBarra("Fechar", this::finish);
        botaoBarra("Ajustes do Android", () -> abrir(new Intent(Settings.ACTION_SETTINGS)));
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        f.addAction(LocationManager.PROVIDERS_CHANGED_ACTION);
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction("android.media.VOLUME_CHANGED_ACTION");
        f.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        f.addAction(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(mudancas, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(mudancas, f);
        ouvinteShizuku = Privilegio.ouvir(() -> h.post(() -> { atualizar(); lerPeloShizuku(); }));
        h.postDelayed(this::focarTitulo, 200);
    }

    private Object ouvinteShizuku;

    @Override protected void onResume() { super.onResume(); atualizar(); lerPeloShizuku(); }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(mudancas); } catch (Exception e) { /* nada */ }
        try { cameras.unregisterTorchCallback(ouvinteLanterna); } catch (Exception e) { /* nada */ }
        Privilegio.pararDeOuvir(ouvinteShizuku);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dy < 0) { finish(); overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out); return true; } return false; }

    private void nova(Montar m) { linhas.add(new Linha(m)); }

    private void montarLinhas() {
        limpar();
        linhas.clear();
        nova(this::linhaShizuku);
        nova(this::linhaLanterna);
        nova(this::linhaWifi);
        nova(this::linhaDados);
        nova(this::linhaAviao);
        nova(this::linhaBluetooth);
        nova(this::linhaLocal);
        nova(this::linhaNfc);
        nova(this::linhaRoteador);
        nova(this::linhaBrilho);
        nova(this::linhaGirar);
        nova(this::linhaNaoPerturbe);
        nova(this::linhaModoSom);
        nova(a -> linhaVolume(a, AudioManager.STREAM_MUSIC, "Volume da mídia"));
        nova(a -> linhaVolume(a, AudioManager.STREAM_RING, "Volume do toque"));
        nova(a -> linhaVolume(a, AudioManager.STREAM_NOTIFICATION, "Volume das notificações"));
        nova(a -> linhaVolume(a, AudioManager.STREAM_ALARM, "Volume do alarme"));
        nova(a -> linhaVolume(a, AudioManager.STREAM_VOICE_CALL, "Volume da chamada"));
        nova(a -> linhaVolume(a, AudioManager.STREAM_ACCESSIBILITY, "Volume do leitor de tela"));
        nova(this::linhaEconomia);
        nova(this::linhaBateria);
        nova(this::linhaTempoTela);
        nova(this::linhaPaineis);
        nova(this::linhaBloquear);
        nova(this::linhaReiniciar);
        for (Linha l : linhas) {
            String t = l.m.montar(l.acoes);
            l.b = linha(t, null, () -> { if (!l.acoes.isEmpty()) ((Runnable) l.acoes.get(0)[1]).run(); }, l.acoes);
        }
        // 2.2: vieram da tela da assistente
        linha("Bateria e espaço: relatório", null, () -> startActivity(new Intent(this, RelatorioActivity.class)), null);
        linha("Bússola", null, () -> startActivity(new Intent(this, BussolaActivity.class)), null);
        linhasDev();
    }

    /** 2.8: poder de desenvolvedor pelo Shizuku. Só aparece com o Shizuku pronto. */
    private void linhasDev() {
        if (!podeShizuku()) return;
        cabecalho("Poder de desenvolvedor (Shizuku)");
        boolean atendente = instalado("br.atendente.app");
        if (atendente) {
            linha("Manter o Atendente vivo em segundo plano", bateriaIsenta("br.atendente.app") ? "a bateria já não o mata" : "a bateria ainda pode matá-lo",
                    () -> rodarFora(() -> {
                        Privilegio.Saida s = Comandos.manterVivo("br.atendente.app");
                        h.post(() -> { falar(s.ok() ? "Pronto: o Atendente não vai ser morto pela bateria." : "Não deu: " + s.texto); atualizar(); });
                    }), null);
        }
        if (instalado("br.orfeu.app")) {
            linha("Manter o Orfeu vivo em segundo plano", bateriaIsenta("br.orfeu.app") ? "a bateria já não o mata" : "evita o motor de voz ser morto e ter de reabrir",
                    () -> rodarFora(() -> {
                        Privilegio.Saida s = Comandos.manterVivo("br.orfeu.app");
                        h.post(() -> { falar(s.ok() ? "Pronto: o Orfeu não vai ser morto pela bateria." : "Não deu: " + s.texto); atualizar(); });
                    }), null);
            linha("Pôr o Orfeu como voz do sistema", null,
                    () -> rodarFora(() -> {
                        Privilegio.Saida s = Comandos.vozDoSistema("br.orfeu.app");
                        h.post(() -> falar(s.ok() ? "Pronto: o Orfeu é a voz do sistema. Confira no leitor de tela." : "Não deu: " + s.texto));
                    }), null);
        }
        linha("Abrir a central de notificações", null,
                () -> rodarFora(() -> Comandos.abrirNotificacoes()), null);
        linha("Abrir os ajustes rápidos", null,
                () -> rodarFora(() -> Comandos.abrirAjustesRapidos()), null);
        linha("Relatório de erros para o desenvolvedor", null, this::relatorioErros, null);
    }

    private boolean instalado(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    /** Esse app já está fora da otimização de bateria (não vai ser morto quando o celular dorme)? */
    private boolean bateriaIsenta(String pkg) {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(pkg);
        } catch (Exception e) { return false; }
    }

    /** Lê o log do sistema pelo Shizuku e abre para compartilhar com o desenvolvedor. */
    private void relatorioErros() {
        falar("Lendo o relatório.");
        rodarFora(() -> {
            String log = Comandos.log();
            h.post(() -> {
                String texto = log == null || log.isEmpty() ? "O log veio vazio." : log;
                new AlertDialog.Builder(this).setTitle("Relatório de erros")
                        .setMessage(texto.length() > 4000 ? texto.substring(texto.length() - 4000) : texto)
                        .setPositiveButton("Compartilhar", (d, k) -> {
                            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
                            startActivity(Intent.createChooser(i, "Enviar o relatório"));
                        })
                        .setNegativeButton("Fechar", null).show();
            });
        });
    }

    /** Lê de novo o estado de tudo e troca só o texto das linhas (o foco do leitor de tela fica onde está). */
    private void atualizar() {
        for (Linha l : linhas) {
            l.acoes.clear();
            String t = l.m.montar(l.acoes);
            if (l.b != null && !t.contentEquals(l.b.getText())) l.b.setText(t);
        }
    }

    private void depois() { h.postDelayed(atualizarJa, 900); h.postDelayed(atualizarJa, 2500); }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception e) { falar("Este celular não tem essa tela de ajuste."); }
    }

    private boolean podeShizuku() { return Privilegio.pronto(); }

    /** Roda pelo Shizuku, fala o resultado e atualiza. */
    private void shizuku(String cmd, String feito) {
        rodarFora(() -> {
            Privilegio.Saida s = Privilegio.rodar(cmd);
            h.post(() -> {
                if (s.ok() && !s.texto.toLowerCase().contains("exception") && !s.texto.toLowerCase().contains("unknown")) falar(feito);
                else falar("Não deu certo: " + (s.texto.isEmpty() ? "erro " + s.cod : s.texto));
                lerPeloShizuku();
                depois();
            });
        });
    }

    /** O que só o Shizuku consegue ler: nome da rede e estado dos dados móveis. */
    private void lerPeloShizuku() {
        if (!podeShizuku()) return;
        rodarFora(() -> {
            Privilegio.Saida w = Privilegio.rodar("cmd wifi status 2>/dev/null | grep -i -m1 'connected to'");
            String r = "";
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"([^\"]+)\"").matcher(w.texto);
            if (m.find()) r = m.group(1);
            Privilegio.Saida dd = Privilegio.rodar("settings get global mobile_data");
            String fr = r, fd = dd.ok() ? dd.texto.trim() : null;
            h.post(() -> { rede = fr; dadosShizuku = fd; atualizar(); });
        });
    }

    private String semShizuku() { return " (para ligar e desligar daqui, use o Shizuku: primeira linha)"; }

    // ---------------------------------------------------------------- Linhas

    private String linhaShizuku(List<Object[]> a) {
        String e = Privilegio.estado(this);
        if (!Privilegio.instalado(this)) {
            a.add(acao("Como instalar e ligar o Shizuku", this::ajudaShizuku));
            a.add(acao("Abrir o Shizuku na loja", () -> Privilegio.abrirShizuku(this)));
        } else if (!Privilegio.rodando()) {
            a.add(acao("Abrir o Shizuku para iniciar", () -> Privilegio.abrirShizuku(this)));
            a.add(acao("Como ligar o Shizuku", this::ajudaShizuku));
        } else if (!Privilegio.permitido()) {
            a.add(acao("Permitir o Lançador no Shizuku", () -> Privilegio.pedir(ok -> h.post(() -> {
                falar(ok ? "Pronto: o Lançador pode usar o Shizuku." : "O Shizuku não permitiu.");
                atualizar(); lerPeloShizuku();
            }))));
        } else {
            a.add(acao("Dar ao Lançador as permissões de brilho, rotação, Não perturbe e notificações (libera a configuração restrita)", this::darPermissoes));
            a.add(acao("Sobre o Shizuku", this::ajudaShizuku));
        }
        return e;
    }

    private void ajudaShizuku() {
        new AlertDialog.Builder(this).setTitle("Shizuku")
                .setMessage("O Shizuku é um app gratuito que dá a outros apps o poder do modo de depuração do Android, sem root. Com ele, a Central liga e desliga Wi-Fi, dados móveis, modo avião, Bluetooth, localização, NFC e economia de bateria, bloqueia e reinicia o celular.\n\n"
                        + "Como ligar (uma vez, e de novo a cada reinício do celular):\n"
                        + "1. Instale o Shizuku pela Play Store.\n"
                        + "2. Nos Ajustes do Android, Sobre o telefone, toque 7 vezes em Número da versão (no HyperOS, Versão do SO) para ligar as Opções do desenvolvedor.\n"
                        + "3. Em Opções do desenvolvedor, ligue Depuração por Wi-Fi (o celular precisa estar num Wi-Fi).\n"
                        + "4. Abra o Shizuku, toque em Parear, e siga as instruções: ele mostra uma notificação onde você digita o código de pareamento que aparece em Depuração por Wi-Fi, Parear dispositivo com código.\n"
                        + "5. No Shizuku, toque em Iniciar.\n"
                        + "6. Volte aqui e toque em Permitir o Lançador no Shizuku.")
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Abrir o Shizuku", (x, k) -> Privilegio.abrirShizuku(this)).show();
    }

    /** Pelo Shizuku, o Lançador ganha Mudar ajustes do sistema e acesso ao Não perturbe, sem a pessoa procurar telas. */
    private void darPermissoes() {
        rodarFora(() -> {
            Privilegio.Saida a = Privilegio.rodar("appops set " + getPackageName() + " WRITE_SETTINGS allow");
            Privilegio.Saida b = Privilegio.rodar("cmd notification allow_dnd " + getPackageName());
            // Android 13+: libera a "configuração restrita" (app de fora da loja) e já dá o Acesso a notificações
            Privilegio.rodar("appops set " + getPackageName() + " ACCESS_RESTRICTED_SETTINGS allow");
            Privilegio.rodar("cmd notification allow_listener " + getPackageName() + "/" + Avisos.class.getName());
            h.post(() -> {
                falar(a.ok() && b.ok() ? "Permissões dadas: brilho, rotação, Não perturbe e notificações." : "Uma das permissões não foi: " + a.texto + " " + b.texto);
                atualizar();
            });
        });
    }

    private String linhaLanterna(List<Object[]> a) {
        if (idLanterna == null) return "Lanterna: este celular não tem";
        a.add(acao(lanterna ? "Desligar a lanterna" : "Ligar a lanterna", () -> {
            try { cameras.setTorchMode(idLanterna, !lanterna); } catch (Exception e) { falar("A câmera está em uso; não deu para mexer na lanterna."); }
        }));
        return "Lanterna, " + (lanterna ? "ligada" : "desligada");
    }

    private String linhaWifi(List<Object[]> a) {
        WifiManager w = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        boolean lig = w != null && w.isWifiEnabled();
        boolean conectado = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            conectado = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Exception e) { /* nada */ }
        if (podeShizuku()) a.add(acao(lig ? "Desligar o Wi-Fi" : "Ligar o Wi-Fi", () -> shizuku("svc wifi " + (lig ? "disable" : "enable"), lig ? "Wi-Fi desligado." : "Wi-Fi ligado.")));
        if (Build.VERSION.SDK_INT >= 29) a.add(acao("Painel do Wi-Fi (escolher a rede)", () -> abrir(new Intent(Settings.Panel.ACTION_WIFI))));
        a.add(acao("Ajustes do Wi-Fi", () -> abrir(new Intent(Settings.ACTION_WIFI_SETTINGS))));
        String s = "Wi-Fi, " + (lig ? "ligado" : "desligado");
        if (lig) s += conectado ? (rede.isEmpty() ? ", conectado" : ", rede " + rede) : ", sem rede";
        return s + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaDados(List<Object[]> a) {
        String v = dadosShizuku != null ? dadosShizuku : String.valueOf(Settings.Global.getInt(getContentResolver(), "mobile_data", -1));
        boolean lig = "1".equals(v);
        boolean sabe = "1".equals(v) || "0".equals(v);
        if (podeShizuku()) a.add(acao(lig ? "Desligar os dados móveis" : "Ligar os dados móveis", () -> shizuku("svc data " + (lig ? "disable" : "enable"), lig ? "Dados móveis desligados." : "Dados móveis ligados.")));
        if (Build.VERSION.SDK_INT >= 29) a.add(acao("Painel de internet", () -> abrir(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))));
        a.add(acao("Ajustes de dados móveis", () -> abrir(new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))));
        return "Dados móveis" + (sabe ? (lig ? ", ligados" : ", desligados") : "") + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaAviao(List<Object[]> a) {
        boolean lig = Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
        if (podeShizuku()) a.add(acao(lig ? "Desligar o modo avião" : "Ligar o modo avião", () -> shizuku("cmd connectivity airplane-mode " + (lig ? "disable" : "enable"), lig ? "Modo avião desligado." : "Modo avião ligado.")));
        a.add(acao("Ajustes do modo avião", () -> abrir(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))));
        return "Modo avião, " + (lig ? "ligado" : "desligado") + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaBluetooth(List<Object[]> a) {
        boolean lig = Settings.Global.getInt(getContentResolver(), "bluetooth_on", 0) != 0;
        String cmd = Build.VERSION.SDK_INT >= 33 ? "cmd bluetooth_manager " : "svc bluetooth ";
        if (podeShizuku()) a.add(acao(lig ? "Desligar o Bluetooth" : "Ligar o Bluetooth", () -> shizuku(cmd + (lig ? "disable" : "enable"), lig ? "Bluetooth desligado." : "Bluetooth ligado.")));
        a.add(acao("Ajustes do Bluetooth (parear aparelhos)", () -> abrir(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
        return "Bluetooth, " + (lig ? "ligado" : "desligado") + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaLocal(List<Object[]> a) {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        boolean lig = lm != null && (Build.VERSION.SDK_INT >= 28 ? lm.isLocationEnabled() : lm.isProviderEnabled(LocationManager.GPS_PROVIDER));
        if (podeShizuku()) a.add(acao(lig ? "Desligar a localização" : "Ligar a localização", () -> shizuku("cmd location set-location-enabled " + !lig, lig ? "Localização desligada." : "Localização ligada.")));
        a.add(acao("Ajustes de localização", () -> abrir(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))));
        return "Localização, " + (lig ? "ligada" : "desligada") + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaNfc(List<Object[]> a) {
        NfcAdapter n = NfcAdapter.getDefaultAdapter(this);
        if (n == null) return "NFC: este celular não tem";
        boolean lig = n.isEnabled();
        if (podeShizuku()) a.add(acao(lig ? "Desligar o NFC" : "Ligar o NFC", () -> shizuku("svc nfc " + (lig ? "disable" : "enable"), lig ? "NFC desligado." : "NFC ligado.")));
        if (Build.VERSION.SDK_INT >= 29) a.add(acao("Painel do NFC", () -> abrir(new Intent(Settings.Panel.ACTION_NFC))));
        return "NFC (pagamento por aproximação), " + (lig ? "ligado" : "desligado") + (podeShizuku() ? "" : semShizuku());
    }

    /** 2.7: ponto de acesso (roteador): abre a página e a assistente toca no interruptor; volta sozinha. */
    private String linhaRoteador(List<Object[]> a) {
        a.add(acao("Ligar ou desligar o ponto de acesso", () -> {
            if (Ajudante.ativo == null) { falar("Para ligar sozinho, " + Persona.nosOutrosApps(this).toLowerCase(java.util.Locale.ROOT) + " precisa estar ligada. Abrindo a página do ponto de acesso."); abrirRoteador(); return; }
            abrirRoteador();
            Ajudante.tocarInterruptor(new String[]{"ponto de acesso", "hotspot", "roteador", "hotspot portátil"}, r ->
                    Voz.dizer(this, r == null ? "Não achei o interruptor. A página do ponto de acesso está aberta." : "Ponto de acesso " + r + "."));
        }));
        a.add(acao("Ajustes do ponto de acesso (nome e senha)", this::abrirRoteador));
        return "Ponto de acesso (roteador)" + (Ajudante.ativo == null ? ": para ligar sozinho, precisa " + Persona.nosOutrosApps(this).toLowerCase(java.util.Locale.ROOT) : "");
    }

    private void abrirRoteador() {
        // a página só do Wi-Fi (onde fica o interruptor); senão a de roteador e ancoragem
        String[] telas = {"com.android.settings.Settings$WifiTetherSettingsActivity", "com.android.settings.wifi.tether.WifiTetherSettingsActivity", "com.android.settings.TetherSettings"};
        for (String t : telas) { try { startActivity(new Intent().setClassName("com.android.settings", t)); return; } catch (Exception e) { /* próxima */ } }
        abrir(new Intent("android.settings.TETHER_SETTINGS"));
    }

    private boolean podeEscrever() { return Settings.System.canWrite(this); }

    private void pedirEscrever() {
        if (podeShizuku()) { darPermissoes(); return; }
        falar("Ligue Permitir mudar ajustes do sistema para o Lançador e volte.");
        abrir(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + getPackageName())));
    }

    private String linhaBrilho(List<Object[]> a) {
        int v = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        boolean auto = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1;
        int pct = Math.round(v * 100f / 255f);
        if (!podeEscrever()) {
            a.add(acao("Permitir que o Lançador mude o brilho", this::pedirEscrever));
            return "Brilho, " + (auto ? "automático" : pct + " por cento") + ". Falta permitir para mudar daqui";
        }
        a.add(acao("Escolher o brilho", () -> {
            String[] ns = {"10 por cento", "25 por cento", "40 por cento", "55 por cento", "70 por cento", "85 por cento", "100 por cento"};
            int[] vs = {10, 25, 40, 55, 70, 85, 100};
            new AlertDialog.Builder(this).setTitle("Brilho").setItems(ns, (x, k) -> brilho(vs[k])).show();
        }));
        a.add(acao("Mais claro", () -> brilho(Math.min(100, pct + 10))));
        a.add(acao("Mais escuro", () -> brilho(Math.max(1, pct - 10))));
        a.add(acao(auto ? "Desligar o brilho automático" : "Ligar o brilho automático", () -> {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, auto ? 0 : 1);
            falar(auto ? "Brilho automático desligado." : "Brilho automático ligado."); atualizar();
        }));
        return "Brilho, " + pct + " por cento" + (auto ? ", automático" : "");
    }

    private void brilho(int pct) {
        try {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.round(pct * 255f / 100f)));
            falar("Brilho " + pct + " por cento.");
        } catch (Exception e) { falar("Não deu para mudar o brilho."); }
        atualizar();
    }

    private String linhaGirar(List<Object[]> a) {
        boolean lig = Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
        if (!podeEscrever()) {
            a.add(acao("Permitir que o Lançador mude a rotação", this::pedirEscrever));
            return "Girar a tela sozinha, " + (lig ? "ligado" : "desligado") + ". Falta permitir para mudar daqui";
        }
        a.add(acao(lig ? "Travar a tela em pé" : "Deixar a tela girar sozinha", () -> {
            Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, lig ? 0 : 1);
            falar(lig ? "Tela travada." : "A tela gira sozinha."); atualizar();
        }));
        return "Girar a tela sozinha, " + (lig ? "ligado" : "desligado");
    }

    private String linhaNaoPerturbe(List<Object[]> a) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        int f = nm.getCurrentInterruptionFilter();
        boolean lig = f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
        String modo = f == NotificationManager.INTERRUPTION_FILTER_NONE ? "silêncio total" : f == NotificationManager.INTERRUPTION_FILTER_ALARMS ? "só alarmes" : f == NotificationManager.INTERRUPTION_FILTER_PRIORITY ? "só prioridade" : "";
        if (!nm.isNotificationPolicyAccessGranted()) {
            a.add(acao("Permitir que o Lançador mude o Não perturbe", () -> {
                if (podeShizuku()) darPermissoes();
                else { falar("Ligue o Lançador na lista e volte."); abrir(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }
            }));
            return "Não perturbe, " + (lig ? "ligado, " + modo : "desligado") + ". Falta permitir para mudar daqui";
        }
        a.add(acao(lig ? "Desligar o Não perturbe" : "Ligar o Não perturbe (só prioridade)", () -> {
            nm.setInterruptionFilter(lig ? NotificationManager.INTERRUPTION_FILTER_ALL : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            falar(lig ? "Não perturbe desligado." : "Não perturbe ligado."); atualizar();
        }));
        a.add(acao("Só alarmes", () -> { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS); falar("Não perturbe: só alarmes."); atualizar(); }));
        a.add(acao("Silêncio total", () -> { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE); falar("Não perturbe: silêncio total."); atualizar(); }));
        return "Não perturbe, " + (lig ? "ligado, " + modo : "desligado");
    }

    private String linhaModoSom(List<Object[]> a) {
        int m = som.getRingerMode();
        String[] nomes = {"silencioso", "vibrar", "com som"};
        a.add(acao("Com som", () -> modoSom(AudioManager.RINGER_MODE_NORMAL)));
        a.add(acao("Vibrar", () -> modoSom(AudioManager.RINGER_MODE_VIBRATE)));
        a.add(acao("Silencioso", () -> modoSom(AudioManager.RINGER_MODE_SILENT)));
        // tocar: alterna entre som e vibrar
        a.add(0, acao(m == AudioManager.RINGER_MODE_NORMAL ? "Trocar para vibrar" : "Trocar para com som", () -> modoSom(m == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL)));
        return "Modo do toque, " + nomes[Math.max(0, Math.min(2, m))];
    }

    private void modoSom(int m) {
        try { som.setRingerMode(m); falar(m == 2 ? "Com som." : m == 1 ? "Vibrar." : "Silencioso."); }
        catch (SecurityException e) { falar("Para o modo silencioso, o Android pede a permissão do Não perturbe (linha Não perturbe)."); }
        atualizar();
    }

    private String linhaVolume(List<Object[]> a, int fluxo, String nome) {
        int v, max;
        try { v = som.getStreamVolume(fluxo); max = som.getStreamMaxVolume(fluxo); } catch (Exception e) { return nome + ": não disponível"; }
        int pct = max == 0 ? 0 : Math.round(v * 100f / max);
        a.add(acao("Escolher o volume", () -> {
            String[] ns = new String[max + 1];
            for (int k = 0; k <= max; k++) ns[k] = k == 0 ? "Mudo" : Math.round(k * 100f / max) + " por cento";
            new AlertDialog.Builder(this).setTitle(nome).setItems(ns, (x, k) -> volume(fluxo, k, max)).show();
        }));
        a.add(acao("Aumentar", () -> volume(fluxo, Math.min(max, v + 1), max)));
        a.add(acao("Diminuir", () -> volume(fluxo, Math.max(0, v - 1), max)));
        return nome + ", " + (v == 0 ? "mudo" : pct + " por cento");
    }

    private void volume(int fluxo, int v, int max) {
        try {
            som.setStreamVolume(fluxo, v, 0);
            falar(v == 0 ? "Mudo." : Math.round(v * 100f / max) + " por cento.");
        } catch (SecurityException e) { falar("O Android não deixou: com o Não perturbe ligado, ele pede a permissão do Não perturbe."); }
        atualizar();
    }

    private String linhaEconomia(List<Object[]> a) {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean lig = pm.isPowerSaveMode();
        if (podeShizuku()) a.add(acao(lig ? "Desligar a economia de bateria" : "Ligar a economia de bateria", () -> shizuku("settings put global low_power " + (lig ? 0 : 1), lig ? "Economia de bateria desligada." : "Economia de bateria ligada.")));
        a.add(acao("Ajustes da economia de bateria", () -> abrir(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))));
        return "Economia de bateria, " + (lig ? "ligada" : "desligada") + (podeShizuku() ? "" : semShizuku());
    }

    private String linhaBateria(List<Object[]> a) {
        a.add(acao("Uso da bateria por app", () -> abrir(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY))));
        return Widgets.bateria(this, true);
    }

    private String linhaTempoTela(List<Object[]> a) {
        int ms = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        String atual = ms >= 60000 ? (ms / 60000) + (ms >= 120000 ? " minutos" : " minuto") : (ms / 1000) + " segundos";
        if (!podeEscrever()) {
            a.add(acao("Permitir que o Lançador mude o tempo da tela", this::pedirEscrever));
            return "A tela apaga depois de " + atual;
        }
        a.add(acao("Escolher o tempo", () -> {
            String[] ns = {"15 segundos", "30 segundos", "1 minuto", "2 minutos", "5 minutos", "10 minutos", "30 minutos"};
            int[] vs = {15000, 30000, 60000, 120000, 300000, 600000, 1800000};
            new AlertDialog.Builder(this).setTitle("Apagar a tela depois de").setItems(ns, (x, k) -> {
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, vs[k]);
                falar("A tela apaga depois de " + ns[k] + "."); atualizar();
            }).show();
        }));
        return "A tela apaga depois de " + atual;
    }

    private String linhaPaineis(List<Object[]> a) {
        if (Build.VERSION.SDK_INT >= 29) {
            a.add(acao("Painel de volume", () -> abrir(new Intent(Settings.Panel.ACTION_VOLUME))));
            a.add(acao("Painel de internet", () -> abrir(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))));
        }
        a.add(acao("Acessibilidade", () -> abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        a.add(acao("Tela", () -> abrir(new Intent(Settings.ACTION_DISPLAY_SETTINGS))));
        a.add(acao("Som", () -> abrir(new Intent(Settings.ACTION_SOUND_SETTINGS))));
        a.add(acao("Notificações", () -> abrir(new Intent(Build.VERSION.SDK_INT >= 26 ? "android.settings.ALL_APPS_NOTIFICATION_SETTINGS" : Settings.ACTION_SETTINGS))));
        a.add(acao("Armazenamento", () -> abrir(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))));
        a.add(acao("Apps", () -> abrir(new Intent(Settings.ACTION_APPLICATION_SETTINGS))));
        a.add(acao("Ponto de acesso (roteador)", () -> abrir(new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"))));
        return "Painéis e telas de ajuste: Volume, Internet, Acessibilidade, Tela, Som e outros";
    }

    private String linhaBloquear(List<Object[]> a) {
        if (!podeShizuku()) return "Bloquear a tela: precisa do Shizuku";
        a.add(acao("Bloquear a tela agora", () -> shizuku("input keyevent 223", "Tela bloqueada.")));
        return "Bloquear a tela agora";
    }

    private String linhaReiniciar(List<Object[]> a) {
        if (!podeShizuku()) return "Reiniciar ou desligar: precisa do Shizuku";
        a.add(acao("Reiniciar o celular", () -> confirmar("Reiniciar o celular?", "O celular desliga e liga de novo. Depois, é preciso ligar o Shizuku outra vez.", "Reiniciar",
                () -> shizuku("svc power reboot", "Reiniciando."))));
        a.add(acao("Desligar o celular", () -> confirmar("Desligar o celular?", "O celular vai desligar.", "Desligar",
                () -> shizuku("svc power shutdown", "Desligando."))));
        return "Reiniciar ou desligar o celular";
    }
}
