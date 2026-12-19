package br.tarotacessivel.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.util.Base64;

import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Bloqueio do diário (versão 1.50, fase 9a). Guarda, por perfil, só o hash da senha (PBKDF2 com sal), nunca a senha.
 * O texto do diário continua no localStorage sem cifra: o bloqueio é de acesso dentro do app, não de criptografia.
 *   senha: 4 a 8 dígitos. Sem recuperação.
 *   digital ou rosto: BiometricPrompt do sistema (com o PIN do aparelho como alternativa); a senha continua como reserva.
 *   erros: 5 seguidos travam por 30 segundos, e a cada 5 erros a mais a espera dobra (até 1 hora). Fica guardado no
 *   aparelho, então fechar o app não zera a contagem.
 * Respostas assíncronas: window.autenticou(ok, motivo).
 */
class Cofre {
    private static final int VOLTAS_SHA256 = 120000;
    private static final int VOLTAS_SHA1 = 60000;
    private static final long ESPERA_BASE_MS = 30000L;
    private static final long ESPERA_MAXIMA_MS = 3600000L;

    private final MainActivity tela;
    private final SharedPreferences pref;
    private final SecureRandom sorteio = new SecureRandom();
    private CancellationSignal cancelar;

    Cofre(MainActivity tela) {
        this.tela = tela;
        this.pref = tela.getSharedPreferences("cofre", Context.MODE_PRIVATE);
    }

    private static boolean perfilValido(String perfil) {
        return perfil != null && perfil.matches("[a-z0-9-]{1,40}");
    }

    private static boolean senhaValida(String senha) {
        return senha != null && senha.matches("[0-9]{4,8}");
    }

    private static String algoritmo() {
        return Build.VERSION.SDK_INT >= 26 ? "PBKDF2WithHmacSHA256" : "PBKDF2WithHmacSHA1";
    }

    private static byte[] derivar(String algoritmo, String senha, byte[] sal) throws Exception {
        int voltas = algoritmo.endsWith("SHA256") ? VOLTAS_SHA256 : VOLTAS_SHA1;
        PBEKeySpec espec = new PBEKeySpec(senha.toCharArray(), sal, voltas, 256);
        try {
            return SecretKeyFactory.getInstance(algoritmo).generateSecret(espec).getEncoded();
        } finally {
            espec.clearPassword();
        }
    }

    /** {"tem":bool,"modo":"senha"|"digital","espera":segundos,"erros":n,"biometria":bool} */
    String estado(String perfil) {
        try {
            JSONObject o = new JSONObject();
            boolean tem = perfilValido(perfil) && pref.contains("hash." + perfil);
            o.put("tem", tem);
            o.put("modo", tem ? pref.getString("modo." + perfil, "senha") : "senha");
            o.put("erros", tem ? pref.getInt("erros." + perfil, 0) : 0);
            o.put("espera", tem ? esperaRestante(perfil) : 0);
            o.put("biometria", biometriaDisponivel());
            return o.toString();
        } catch (Exception e) {
            return "{\"tem\":false,\"modo\":\"senha\",\"erros\":0,\"espera\":0,\"biometria\":false}";
        }
    }

    private int esperaRestante(String perfil) {
        long ate = pref.getLong("ate." + perfil, 0);
        long resta = ate - System.currentTimeMillis();
        if (resta <= 0) return 0;
        // relógio mudado para trás: não deixa a espera passar da máxima
        if (resta > ESPERA_MAXIMA_MS) resta = ESPERA_MAXIMA_MS;
        return (int) ((resta + 999) / 1000);
    }

    /** Liga o bloqueio (ou troca a senha). modo: "senha" ou "digital". */
    boolean definir(String perfil, String senha, String modo) {
        if (!perfilValido(perfil) || !senhaValida(senha)) return false;
        if (!"digital".equals(modo)) modo = "senha";
        try {
            byte[] sal = new byte[16];
            sorteio.nextBytes(sal);
            String alg = algoritmo();
            byte[] hash = derivar(alg, senha, sal);
            pref.edit()
                    .putString("hash." + perfil, Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putString("sal." + perfil, Base64.encodeToString(sal, Base64.NO_WRAP))
                    .putString("alg." + perfil, alg)
                    .putString("modo." + perfil, modo)
                    .putInt("erros." + perfil, 0)
                    .putLong("ate." + perfil, 0)
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Muda só o modo (senha ou digital) sem pedir a senha de novo. Só vale se já há bloqueio. */
    boolean mudarModo(String perfil, String modo) {
        if (!perfilValido(perfil) || !pref.contains("hash." + perfil)) return false;
        pref.edit().putString("modo." + perfil, "digital".equals(modo) ? "digital" : "senha").apply();
        return true;
    }

    /** {"ok":bool,"erros":n,"restam":n,"espera":segundos} */
    String verificar(String perfil, String senha) {
        try {
            JSONObject o = new JSONObject();
            if (!perfilValido(perfil) || !pref.contains("hash." + perfil)) {
                o.put("ok", true); o.put("erros", 0); o.put("restam", 5); o.put("espera", 0);
                return o.toString();
            }
            int espera = esperaRestante(perfil);
            if (espera > 0) {
                o.put("ok", false); o.put("erros", pref.getInt("erros." + perfil, 0)); o.put("restam", 0); o.put("espera", espera);
                return o.toString();
            }
            boolean certa = false;
            if (senha != null && senha.length() <= 64) {
                byte[] sal = Base64.decode(pref.getString("sal." + perfil, ""), Base64.NO_WRAP);
                byte[] guardado = Base64.decode(pref.getString("hash." + perfil, ""), Base64.NO_WRAP);
                byte[] feito = derivar(pref.getString("alg." + perfil, algoritmo()), senha, sal);
                certa = MessageDigest.isEqual(guardado, feito);
            }
            int erros = pref.getInt("erros." + perfil, 0);
            if (certa) {
                pref.edit().putInt("erros." + perfil, 0).putLong("ate." + perfil, 0).apply();
                o.put("ok", true); o.put("erros", 0); o.put("restam", 5); o.put("espera", 0);
                return o.toString();
            }
            erros++;
            SharedPreferences.Editor ed = pref.edit().putInt("erros." + perfil, erros);
            int novaEspera = 0;
            if (erros % 5 == 0) {
                long ms = ESPERA_BASE_MS << Math.min(erros / 5 - 1, 7);
                if (ms > ESPERA_MAXIMA_MS) ms = ESPERA_MAXIMA_MS;
                ed.putLong("ate." + perfil, System.currentTimeMillis() + ms);
                novaEspera = (int) (ms / 1000);
            }
            ed.apply();
            o.put("ok", false); o.put("erros", erros); o.put("restam", novaEspera > 0 ? 0 : 5 - (erros % 5)); o.put("espera", novaEspera);
            return o.toString();
        } catch (Exception e) {
            return "{\"ok\":false,\"erros\":0,\"restam\":0,\"espera\":0,\"falha\":true}";
        }
    }

    /** Tira o bloqueio sem pedir a senha. A página só chama depois de pedir a senha certa ou de apagar o diário. */
    void limpar(String perfil) {
        if (!perfilValido(perfil)) return;
        pref.edit().remove("hash." + perfil).remove("sal." + perfil).remove("alg." + perfil).remove("modo." + perfil)
                .remove("erros." + perfil).remove("ate." + perfil).apply();
    }

    boolean biometriaDisponivel() {
        if (Build.VERSION.SDK_INT < 30) return false;
        try {
            BiometricManager m = tela.getSystemService(BiometricManager.class);
            if (m == null) return false;
            int r = m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            return r == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Exception e) {
            return false;
        }
    }

    /** Abre o aviso do sistema. Resposta: window.autenticou(ok, motivo). */
    void autenticar() {
        tela.runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT < 30 || !biometriaDisponivel()) {
                tela.js("window.autenticou && window.autenticou(false,'o aparelho não tem digital, rosto ou PIN configurado')");
                return;
            }
            try {
                if (cancelar != null) cancelar.cancel();
                cancelar = new CancellationSignal();
                BiometricPrompt p = new BiometricPrompt.Builder(tela)
                        .setTitle("Abrir o diário")
                        .setSubtitle("Use a digital, o rosto ou o PIN do aparelho")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                        .build();
                p.authenticate(cancelar, tela.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        tela.js("window.autenticou && window.autenticou(true,'')");
                    }
                    @Override public void onAuthenticationError(int codigo, CharSequence msg) {
                        tela.js("window.autenticou && window.autenticou(false," + JSONObject.quote(String.valueOf(msg)) + ")");
                    }
                });
            } catch (Exception e) {
                tela.js("window.autenticou && window.autenticou(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }
}
