package br.lancador.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Agora (2.2): hora, tempo, próximo compromisso, resumo do que chegou e bateria, em cartões grandes de vidro no tom do
 * papel de parede. Cada cartão é um item só para o leitor de tela (rótulo e valor juntos); tocar abre o detalhe.
 * Abre pela ação do título "Agora", pelos Widgets nas Configurações ou pedindo à assistente ("o que tem pra agora?").
 */
public class AgoraActivity extends TelaBase {
    private static final int P_AGENDA = 1;

    /** Um cartão: rótulo pequeno em cima, valor grande embaixo. */
    private final class Cartao {
        final LinearLayout v;
        final TextView valor;
        final String rotulo;
        Cartao(String rotulo, float tamanho, Runnable ao) {
            this.rotulo = rotulo;
            v = new LinearLayout(AgoraActivity.this);
            v.setOrientation(LinearLayout.VERTICAL);
            v.setPadding(dp(20), dp(16), dp(20), dp(18));
            v.setBackground(Visual.vidro(Visual.tingir(AgoraActivity.this, 0x66182040), dp(28), dp(1)));
            v.setFocusable(true);
            v.setClickable(ao != null);
            if (ao != null) v.setOnClickListener(x -> ao.run());
            TextView r = new TextView(AgoraActivity.this);
            r.setText(rotulo.toUpperCase(java.util.Locale.ROOT));
            r.setTextColor(Visual.destaque(AgoraActivity.this));
            r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12 * Visual.escalaLetra(AgoraActivity.this));
            r.setLetterSpacing(0.12f);
            r.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            valor = new TextView(AgoraActivity.this);
            valor.setTextColor(Color.WHITE);
            valor.setTextSize(TypedValue.COMPLEX_UNIT_SP, tamanho * Visual.escalaLetra(AgoraActivity.this));
            valor.setPadding(0, dp(6), 0, 0);
            valor.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            v.addView(r);
            v.addView(valor);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(dp(6), dp(6), dp(6), dp(8));
            lista.addView(v, lp);
        }
        void por(String t) {
            valor.setText(t);
            v.setContentDescription(rotulo + ": " + t);
        }
    }

    private Cartao hora, tempo, agenda, resumo, bateria;

    /** 2.3: os cartões que a pessoa escolhe em Configurações, Tela inicial e tela Agora (todos ligados no começo). */
    static final String[][] CARTOES = {{"hora", "Hora e data"}, {"tempo", "Tempo"}, {"agenda", "Próximo compromisso"}, {"resumo", "Resumo do que chegou"}, {"bateria", "Bateria"}};
    static boolean mostra(android.content.Context c, String id) { return Widgets.prefs(c).getBoolean("agora_" + id, true); }

    private final Runnable relogio = new Runnable() {
        @Override public void run() { porHora(); h.postDelayed(this, 30000); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Agora");
        botaoBarra("Atualizar o resumo", this::atualizarResumo);
        botaoBarra("Voltar", this::finish);
        if (Avatar.mostrarAgora(this)) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            int tam = dp(88);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(tam, tam);
            lp.gravity = android.view.Gravity.CENTER_HORIZONTAL; lp.topMargin = dp(8); lp.bottomMargin = dp(2);
            iv.setLayoutParams(lp);
            iv.setImageBitmap(Avatar.bitmap(this, tam, Avatar.FELIZ));
            iv.setContentDescription(Persona.nome(this) + ". " + Avatar.descrever(this));
            lista.addView(iv);
        }
        hora = new Cartao("Hora", 44, null);
        hora.valor.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        tempo = new Cartao("Tempo", 20, this::verTempo);
        agenda = new Cartao("Próximo compromisso", 20, this::abrirAgenda);
        resumo = new Cartao("Resumo de " + Persona.nome(this), 18, () -> Resumo.mostrar(this, this::porResumo));
        bateria = new Cartao("Bateria", 18, () -> startActivity(new Intent(this, CentralActivity.class)));
        if (getIntent().getBooleanExtra("resumir", false) && b == null) h.postDelayed(this::atualizarResumo, 300);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hora.v.setVisibility(mostra(this, "hora") ? View.VISIBLE : View.GONE);
        tempo.v.setVisibility(mostra(this, "tempo") ? View.VISIBLE : View.GONE);
        agenda.v.setVisibility(mostra(this, "agenda") ? View.VISIBLE : View.GONE);
        resumo.v.setVisibility(mostra(this, "resumo") ? View.VISIBLE : View.GONE);
        bateria.v.setVisibility(mostra(this, "bateria") ? View.VISIBLE : View.GONE);
        h.removeCallbacks(relogio);
        relogio.run();
        porTempo();
        porAgenda();
        porResumo();
        bateria.por(Widgets.bateria(this, false).replaceFirst("^Bateria, ", ""));
    }

    @Override protected void onPause() { super.onPause(); h.removeCallbacks(relogio); }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0 || dy != 0) { finish(); return true; } return false; }

    private void porHora() {
        long agora = System.currentTimeMillis();
        String hh = DateFormat.is24HourFormat(this) ? DateFormat.format("HH:mm", agora).toString() : DateFormat.format("h:mm", agora).toString();
        hora.por(hh + "\n" + DateFormat.format("EEEE, d 'de' MMMM", agora));
        hora.v.setContentDescription("Hora: " + hh + ", " + DateFormat.format("EEEE, d 'de' MMMM", agora));
    }

    private void porTempo() {
        String g = Widgets.tempoGuardado(this);
        tempo.por(g.isEmpty() ? "Buscando…" : g.replaceFirst("^Tempo,? ?", ""));
        if (!g.isEmpty() && !Widgets.tempoVelho(this)) return;
        rodarFora(() -> {
            String r;
            try { r = Widgets.baixarTempo(this); } catch (Exception e) { r = g.isEmpty() ? "Sem o tempo: " + e.getMessage() : g; }
            String fr = r.replaceFirst("^Tempo,? ?", "");
            h.post(() -> tempo.por(fr));
        });
    }

    private void porAgenda() {
        if (!Widgets.temAgenda(this)) { agenda.por("Toque para permitir ler o calendário."); return; }
        rodarFora(() -> {
            String a = Widgets.agenda(this).replaceFirst("^Agenda: ", "");
            int k = a.indexOf("; ");
            String primeiro = k > 0 ? a.substring(0, k) + "." : a;
            primeiro = primeiro.isEmpty() ? primeiro : Character.toUpperCase(primeiro.charAt(0)) + primeiro.substring(1);
            String fp = primeiro;
            h.post(() -> agenda.por(fp));
        });
    }

    private void porResumo() {
        String t = Resumo.guardado(this);
        if (Resumo.fazendo) resumo.por(Persona.nome(this) + " está resumindo…");
        else if (t.isEmpty()) resumo.por(IA.temTexto(this) ? "Toque em Atualizar o resumo, embaixo." : "Precisa de uma chave de IA, em " + IA.CAMINHO_CHAVES + ".");
        else resumo.por(t + " (" + Resumo.idade(this) + ")");
    }

    private void atualizarResumo() {
        falar(Persona.nome(this) + " está resumindo…");
        Resumo.atualizar(this, (t, ok) -> { porResumo(); falar(t); });
        porResumo();
    }

    private void verTempo() {
        String p = Widgets.previsaoGuardada(this);
        new AlertDialog.Builder(this).setTitle("Previsão do tempo").setMessage(p.isEmpty() ? "Ainda sem previsão." : p).setPositiveButton("Fechar", null).show();
    }

    private void abrirAgenda() {
        if (!Widgets.temAgenda(this)) { requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, P_AGENDA); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())); }
        catch (Exception e) { falar("Não achei o app de agenda."); }
    }

    @Override
    public void onRequestPermissionsResult(int p, String[] ps, int[] r) {
        super.onRequestPermissionsResult(p, ps, r);
        if (p == P_AGENDA) porAgenda();
    }
}
