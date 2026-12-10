package br.lancador.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.service.voice.VoiceInteractionService;
import android.service.voice.VoiceInteractionSession;
import android.service.voice.VoiceInteractionSessionService;

/**
 * Assistente padrão (1.5): com o Lançador escolhido como app de assistente do Android, segurar o botão de ligar
 * (ou o gesto de assistente do HyperOS) abre o Falar com a assistente, de qualquer lugar.
 */
public class Assistente extends VoiceInteractionService {

    /** O Lançador é o assistente agora? */
    static boolean escolhido(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "voice_interaction_service");
        return s != null && s.startsWith(c.getPackageName() + "/");
    }

    /** Escolhe pelo Shizuku (papel de assistente); devolve false se precisar da tela do Android. Fora da linha principal. */
    static boolean escolher(Context c) {
        if (!Privilegio.pronto()) return false;
        String p = c.getPackageName();
        Privilegio.rodar("cmd role add-role-holder --user 0 android.app.role.ASSISTANT " + p);
        if (!escolhido(c)) {
            Privilegio.rodar("settings put secure assistant " + p + "/" + Assistente.class.getName());
            Privilegio.rodar("settings put secure voice_interaction_service " + p + "/" + Assistente.class.getName());
            Privilegio.rodar("settings put secure voice_recognition_service " + p + "/" + Assistente.Ouvinte.class.getName());
        }
        return escolhido(c);
    }

    /** As sessões: cada uma só abre o Falar com a assistente e some. */
    public static class Sessoes extends VoiceInteractionSessionService {
        @Override public VoiceInteractionSession onNewSession(Bundle b) { return new Sessao(this); }
    }

    static class Sessao extends VoiceInteractionSession {
        Sessao(Context c) { super(c); }
        @Override public void onShow(Bundle args, int flags) {
            super.onShow(args, flags);
            Intent i = new Intent(getContext(), Persona.telaDoAtalho(getContext())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            try { startAssistantActivity(i); } catch (Exception e) { try { getContext().startActivity(i); } catch (Exception x) { /* nada */ } }
            hide();
        }
    }

    /** O Android exige um serviço de reconhecimento junto do assistente; o de verdade continua sendo o do Google. */
    public static class Ouvinte extends android.speech.RecognitionService {
        @Override protected void onStartListening(Intent i, Callback cb) { try { cb.error(android.speech.SpeechRecognizer.ERROR_CLIENT); } catch (Exception e) { /* nada */ } }
        @Override protected void onCancel(Callback cb) {}
        @Override protected void onStopListening(Callback cb) {}
    }
}
