package br.pocodebolso.app;

import android.media.AudioManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Som, tela, TalkBack, perfis, emprestar, saúde e desfazer. */
final class Celular {
    final MainActivity t;
    Celular(MainActivity t) { this.t = t; }

    private void feito(String e, String certo) { t.redesenhar(); t.falar(e.isEmpty() ? certo : "Não deu: " + e + "."); }

    void pagina() {
        t.abrir("Celular", () -> {
            t.botao("Som", this::som);
            t.botao("Tela", this::tela);
            t.botao("TalkBack e voz", this::voz);
            t.botao("Perfis", this::perfis);
            t.botao("Emprestar o celular", this::emprestar);
            t.botao("Conexões", this::conexoes);
            t.botao("Bateria, memória e temperatura", this::saude);
            t.entrada("Bloqueio de anúncios", Poder.semAnuncios(t) ? "ligado" : "desligado", () -> {
                boolean on = Poder.semAnuncios(t);
                Runnable r = () -> t.fazer(null, () -> Poder.semAnuncios(t, !on), e -> feito(e, on ? "Bloqueio desligado." : "Bloqueio ligado."));
                if (on) r.run(); else t.confirmar("Bloquear anúncios? O celular passa a consultar endereços no serviço AdGuard, que vê quais sites são procurados.", "Bloquear", r);
            });
            t.entrada("Desfazer mudanças", "" + Dados.lista(t, "desfazer").length(), this::desfazer);
        });
    }

    private void som() {
        t.abrir("Som", () -> {
            Object[][] c = {{"Mídia", AudioManager.STREAM_MUSIC}, {"Toque", AudioManager.STREAM_RING}, {"Notificações", AudioManager.STREAM_NOTIFICATION}, {"Alarme", AudioManager.STREAM_ALARM}, {"Ligação", AudioManager.STREAM_VOICE_CALL}, {"Acessibilidade, voz do TalkBack", AudioManager.STREAM_ACCESSIBILITY}};
            for (Object[] x : c) {
                int canal = (Integer) x[1];
                t.entrada((String) x[0], Poder.volume(t, canal) + " por cento", () -> t.perguntar(x[0] + ", de 0 a 100", "" + Poder.volume(t, canal), true, s -> {
                    int n = Math.min(100, numero(s));
                    Runnable r = () -> feito(Poder.volume(t, canal, n), x[0] + " em " + Poder.volume(t, canal) + " por cento.");
                    if (n < 15 && (canal == AudioManager.STREAM_ACCESSIBILITY || (canal == AudioManager.STREAM_MUSIC && Poder.talkback(t)))) t.confirmar("Com " + n + " por cento você pode deixar de ouvir o TalkBack. Mudar assim mesmo?", "Mudar", r); else r.run();
                }));
            }
            boolean d = Poder.naoPerturbe(t);
            t.entrada("Não perturbe", d ? "ligado" : "desligado", () -> t.fazer(null, () -> Poder.naoPerturbe(t, !d), e -> t.h.postDelayed(() -> feito(e, d ? "Não perturbe desligado." : "Não perturbe ligado."), 400)));
            t.secao("Modo do toque");
            int m = ((AudioManager) t.getSystemService(android.content.Context.AUDIO_SERVICE)).getRingerMode();
            int[] ms = {AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT};
            t.opcoes(new String[]{"Com som", "Só vibrar", "Mudo"}, m == ms[0] ? 0 : m == ms[1] ? 1 : 2, k -> feito(Poder.toque(t, ms[k]), "Mudado."));
        });
    }
    static int numero(String s) { try { return Integer.parseInt(s.replaceAll("\\D", "")); } catch (Exception e) { return 0; } }

    private void tela() {
        t.abrir("Tela", () -> {
            String tempo = Poder.ler(t, "system", "screen_off_timeout"), an = Poder.ler(t, "global", "window_animation_scale");
            boolean auto = "1".equals(Poder.ler(t, "system", "screen_brightness_mode")), semAnim = an != null && an.matches("0(\\.0)?");
            t.botao("Brilho", () -> t.perguntar("Brilho, de 1 a 100", "50", true, s -> t.fazer(null, () -> Poder.brilho(t, numero(s)), e -> feito(e, "Brilho mudado."))));
            t.entrada("Brilho automático", auto ? "ligado" : "desligado", () -> t.fazer(null, () -> Poder.definir(t, "system", "screen_brightness_mode", auto ? "0" : "1", "Brilho automático"), e -> feito(e, auto ? "Desligado." : "Ligado.")));
            t.entrada("Apagar a tela", tempo != null && tempo.matches("\\d{4,8}") ? "em " + segundos(Long.parseLong(tempo)) : "", () -> t.perguntar("Minutos até apagar", "5", true, s -> t.fazer(null, () -> Poder.definir(t, "system", "screen_off_timeout", "" + Math.max(1, Math.min(600, numero(s))) * 60000L, "Tempo para a tela apagar"), e -> feito(e, "Mudado."))));
            t.entrada("Animações", semAnim ? "desligadas" : "ligadas", () -> t.fazer(null, () -> {
                String e = "";
                for (String k : new String[]{"window_animation_scale", "transition_animation_scale", "animator_duration_scale"}) if (e.isEmpty()) e = Poder.definir(t, "global", k, semAnim ? "1.0" : "0", "Animação da tela");
                return e;
            }, e -> feito(e, semAnim ? "Animações ligadas." : "Animações desligadas. O celular fica mais ágil.")));
            t.botao("Modo escuro ou claro", () -> t.escolher("Modo", new String[]{"Escuro", "Claro", "Automático"}, k -> t.comando(null, "cmd uimode night " + new String[]{"yes", "no", "auto"}[k], "Mudado.", null)));
            t.botao("60 ou 120 Hz", () -> t.escolher("Taxa da tela", new String[]{"60 Hz, poupa bateria", "120 Hz, mais fluida"}, k -> t.fazer(null, () -> {
                String v = k == 0 ? "60" : "120", e = "";
                for (String c : new String[]{"user_refresh_rate", "peak_refresh_rate", "min_refresh_rate"}) if (e.isEmpty()) e = Poder.definir(t, "system", c, v, "Taxa da tela");
                return e;
            }, e -> feito(e, "Pedi. O HyperOS pode ignorar em alguns apps."))));
        });
    }
    private static String segundos(long ms) { return ms < 60000 ? ms / 1000 + " segundos" : ms / 60000 + (ms / 60000 == 1 ? " minuto" : " minutos"); }

    private void voz() {
        t.abrir("TalkBack e voz", () -> {
            boolean on = Poder.talkback(t), g = Dados.prefs(t).getBoolean("guarda", false);
            t.texto("TalkBack " + (on ? "ligado" : "desligado") + ".");
            if (!on) t.botao("Religar o TalkBack", true, () -> t.fazer(null, () -> Poder.talkback(t, true), e -> feito(e, "TalkBack ligado.")));
            t.marca("Guarda: religar o TalkBack se ele cair", g, l -> {
                if (l && !Poder.seguro(t)) { feito("falta a permissão. Em Shizuku e permissões, toque em Dar as permissões de uma vez", ""); return; }
                if (l && android.os.Build.VERSION.SDK_INT >= 33 && t.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) t.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
                GuardaService.ligar(t, l);
                t.falar(l ? "Guarda ligada. Funciona sem o Shizuku." : "Guarda desligada.");
            });
            t.texto("Se você desligar o TalkBack de propósito com a guarda ligada, ela religa em 4 segundos. Há também o bloco Religar TalkBack para os ajustes rápidos.");
            String v = Poder.ler(t, "secure", "tts_default_rate");
            t.entrada("Velocidade da voz do Android", v == null ? "padrão" : v + " por cento", () -> t.perguntar("Velocidade, 100 é normal", v == null ? "100" : v, true, s -> t.fazer(null, () -> Poder.definir(t, "secure", "tts_default_rate", "" + Math.max(50, Math.min(400, numero(s))), "Velocidade da voz"), e -> feito(e, "Mudada."))));
        });
    }

    private void conexoes() {
        t.abrir("Conexões", () -> {
            if (t.precisaShizuku()) return;
            String[][] c = {{"Wi-Fi", "svc wifi enable", "svc wifi disable"}, {"Dados móveis", "svc data enable", "svc data disable"}, {"Bluetooth", "cmd bluetooth_manager enable", "cmd bluetooth_manager disable"}, {"NFC", "svc nfc enable", "svc nfc disable"}, {"Modo avião", "cmd connectivity airplane-mode enable", "cmd connectivity airplane-mode disable"}, {"Economia de bateria", "cmd power set-mode 1", "cmd power set-mode 0"}};
            for (String[] x : c) t.botao(x[0], () -> t.escolher(x[0], new String[]{"Ligar", "Desligar"}, k -> t.comando(null, x[k + 1], x[0] + (k == 0 ? ": ligado." : ": desligado."), null)));
            t.texto("Se o Shizuku foi ligado pela depuração por Wi-Fi, desligar o Wi-Fi costuma manter ele vivo, mas não é garantido.");
        });
    }

    private void saude() {
        t.abrir("Bateria, memória e temperatura", () -> {
            if (t.precisaShizuku()) return;
            t.botao("Como está a bateria", () -> t.fazer(null, () -> Leitores.bateria(Shell.texto("dumpsys battery")), s -> t.falar(s)));
            t.botao("Quem mais gastou desde a carga", () -> t.fazer("Lendo.", () -> {
                Map<Integer, String> u = Apps.uids(t); StringBuilder b = new StringBuilder(); int n = 0;
                for (double[] g : Leitores.gasto(Shell.rodar("dumpsys batterystats --charged", 90, 4_000_000).texto)) { String p = u.get((int) g[0]); if (p == null || g[1] < 1 || n >= 20) continue; b.append(++n).append(". ").append(Apps.nome(t, p)).append(": ").append(Math.round(g[1])).append(" mAh\n"); }
                return n == 0 ? "O celular ainda não mediu nada desde a última carga." : b.toString();
            }, s -> t.resultado("Gasto de bateria", s)));
            t.botao("Quem usa a memória", () -> t.fazer("Lendo.", () -> {
                StringBuilder b = new StringBuilder(); int n = 0;
                for (String[] x : Leitores.memoria(Shell.texto("dumpsys meminfo"))) { if (n++ >= 25) break; String p = x[0].split(":")[0]; b.append(n).append(". ").append(Apps.nome(t, p)).append(x[0].contains(":") ? ", " + x[0].substring(x[0].indexOf(':') + 1) : "").append(": ").append(Leitores.tamanho(Long.parseLong(x[1]) * 1024)).append("\n"); }
                return n == 0 ? "Não consegui ler a memória." : b.toString();
            }, s -> t.resultado("Memória", s)));
            t.botao("Temperatura", () -> t.fazer(null, () -> Shell.texto("dumpsys thermalservice | grep -E 'mValue|Thermal Status' | head -n 40"), s -> t.resultado("Temperatura", s)));
            t.botao("Limpar o cache de todos os apps", () -> t.confirmar("Limpar o cache de todos? Não apaga contas nem arquivos seus.", "Limpar", () -> t.fazer("Limpando.", () -> {
                long a = livre(); Shell.Saida s = Shell.rodar("pm trim-caches 999999999999999", 180, 10000);
                if (!s.erro().isEmpty()) throw new Exception(s.erro());
                Shell.dormir(3000); return Math.max(0, livre() - a);
            }, n -> t.falar("Cache limpo. Liberou " + Leitores.tamanho(n) + ". Livre agora: " + Leitores.tamanho(livre()) + "."))));
        });
    }
    static long livre() { return new android.os.StatFs(android.os.Environment.getDataDirectory().getPath()).getAvailableBytes(); }

    private void desfazer() {
        t.abrir("Desfazer mudanças", () -> {
            JSONArray l = Dados.lista(t, "desfazer");
            if (l.length() == 0) { t.texto("Nada para desfazer."); return; }
            t.botao("Desfazer a última", true, () -> desfazer(0));
            for (int i = 0; i < l.length(); i++) { final int k = i; JSONObject o = l.optJSONObject(i); t.entrada(o.optString("descricao"), o.optString("quando"), () -> t.confirmar("Desfazer: " + o.optString("descricao") + "?", "Desfazer", () -> desfazer(k))); }
        });
    }
    private void desfazer(int i) { t.fazer(null, () -> Poder.desfazer(t, i), e -> feito(e, "Desfeito.")); }

    // ---------------------------------------------------------------- perfis

    private void perfis() {
        t.abrir("Perfis", () -> {
            JSONArray l = Poder.perfis(t);
            String a = Dados.prefs(t).getString("perfil_nome", null);
            if (a != null) { t.texto("Ligado: " + a + "."); t.botao("Voltar ao que era antes", true, this::voltar); }
            for (int i = 0; i < l.length(); i++) { final int k = i; JSONObject p = l.optJSONObject(i); t.botao(p.optString("nome"), () -> perfil(k)); }
            t.botao("Criar um perfil com os ajustes de agora", () -> t.perguntar("Nome do perfil", "", false, n -> { JSONArray x = Poder.perfis(t); x.put(Poder.deAgora(t, n)); Dados.guardar(t, "perfis", x); feito("", "Perfil " + n + " criado.")  ; }));
        });
    }
    void voltar() { t.fazer("Voltando.", () -> Poder.voltar(t), e -> feito(e, "De volta como estava.")); }
    private void salvar(int k, JSONObject p) { JSONArray l = Poder.perfis(t); try { l.put(k, p); } catch (Exception e) { /* índice da lista */ } Dados.guardar(t, "perfis", l); }
    private void perfil(int k) {
        JSONObject p = Poder.perfis(t).optJSONObject(k);
        if (p == null) return;
        t.abrir(p.optString("nome"), () -> {
            t.botao("Ligar este perfil", true, () -> t.fazer("Ligando.", () -> Poder.ativar(t, p), e -> t.falar(e.isEmpty() ? p.optString("nome") + " ligado." : "Ligado em parte: " + e)));
            t.secao("O que ele muda");
            num(k, p, "midia", "Volume de mídia", " por cento"); num(k, p, "brilho", "Brilho", " por cento"); num(k, p, "tela", "Apagar a tela", " minutos");
            esc(k, p, "toque", "Toque", new String[]{"", "normal", "vibrar", "mudo"}, new String[]{"não muda", "com som", "só vibrar", "mudo"});
            esc(k, p, "dnd", "Não perturbe", new String[]{"", "sim", "nao"}, new String[]{"não muda", "ligar", "desligar"});
            JSONArray es = p.optJSONArray("esconder");
            t.entrada("Apps que somem", "" + (es == null ? 0 : es.length()), () -> escolherApps("Apps que somem neste perfil", es, null, x -> { try { p.put("esconder", x); } catch (Exception e) { /* chave fixa */ } salvar(k, p); }));
            t.botao("Apagar este perfil", () -> t.confirmar("Apagar o perfil?", "Apagar", () -> { Dados.tirar(t, "perfis", k); t.voltarPagina(); t.falar("Apagado."); }));
        });
    }
    private void num(int k, JSONObject p, String c, String nome, String un) {
        int v = p.optInt(c, -1);
        t.entrada(nome, v < 0 ? "não muda" : v + un, () -> t.perguntar(nome + ", 999 para não mudar", v < 0 ? "50" : "" + v, true, s -> { int n = numero(s); try { p.put(c, n == 999 ? -1 : c.equals("tela") ? Math.max(1, Math.min(600, n)) : Math.min(100, n)); } catch (Exception e) { /* chave fixa */ } salvar(k, p); t.redesenhar(); }));
    }
    private void esc(int k, JSONObject p, String c, String nome, String[] vs, String[] ns) {
        int a = 0; for (int i = 0; i < vs.length; i++) if (vs[i].equals(p.optString(c))) a = i;
        t.entrada(nome, ns[a], () -> t.escolher(nome, ns, i -> { try { p.put(c, vs[i]); } catch (Exception e) { /* chave fixa */ } salvar(k, p); t.redesenhar(); }));
    }
    interface Combina { boolean com(String pacote); }
    private void escolherApps(String nome, JSONArray atuais, Combina padrao, Tela.Aceita<JSONArray> ao) {
        t.fazer("Lendo os apps.", () -> Apps.mexiveis(t), l -> {
            boolean[] m = new boolean[l.size()];
            String s = atuais == null ? "" : atuais.toString();
            for (int i = 0; i < m.length; i++) m[i] = padrao != null ? padrao.com(l.get(i).pacote) : s.contains("\"" + l.get(i).pacote + "\"");
            t.marcarVarios(nome, "Marcado some da tela inicial até voltar. Os dados ficam.", Tela.nomes(l), m, "Pronto", q -> { JSONArray r = new JSONArray(); for (int i = 0; i < q.length; i++) if (q[i]) r.put(l.get(i).pacote); t.voltarPagina(); ao.aceitar(r); t.redesenhar(); });
        });
    }

    // ---------------------------------------------------------------- emprestar

    private final boolean[] op = {true, false, true, true, false};
    private void emprestar() {
        t.abrir("Emprestar o celular", () -> {
            if (Dados.prefs(t).getBoolean("emprestado", false)) {
                t.texto("O celular está no modo emprestado.");
                t.botao("Pegar de volta", true, this::pegar);
                return;
            }
            if (t.precisaShizuku()) return;
            String[] n = {"Desligar o TalkBack", "Bloquear anúncios", "Volume no meio", "Esconder bancos e lojas", "Esconder galeria, mensagens e redes"};
            for (int i = 0; i < n.length; i++) { final int k = i; t.marca(n[i], op[i], l -> op[k] = l); }
            t.texto("Para religar o TalkBack, use o bloco Religar TalkBack nos ajustes rápidos, o atalho das teclas de volume ou volte aqui em Pegar de volta. Quem estiver com o celular ainda consegue mexer nos ajustes.");
            t.botao("Emprestar", true, () -> {
                if (!op[3] && !op[4]) { emprestarAgora(new JSONArray()); return; }
                escolherApps("Confira o que vai sumir", null, p -> (op[3] && Leitores.bancoOuLoja(p)) || (op[4] && Leitores.particular(p)), this::emprestarAgora);
            });
        });
    }
    private void emprestarAgora(JSONArray some) {
        t.fazer("Preparando.", () -> {
            List<String> e = new ArrayList<>();
            boolean dns = op[1] && !Poder.semAnuncios(t);
            Dados.prefs(t).edit().putBoolean("emprestado", true).putBoolean("emp_talkback", op[0] && Poder.talkback(t)).putBoolean("emp_dns", dns).apply();
            e.add(Poder.ativar(t, Dados.obj("nome", "Emprestado", "midia", op[2] ? 50 : -1, "toque", "", "dnd", "", "brilho", -1, "tela", -1, "esconder", some)));
            if (dns) e.add(Poder.semAnuncios(t, true));
            if (op[0]) { t.andamento("Pronto para emprestar. O TalkBack vai desligar agora."); Shell.dormir(4000); e.add(Poder.talkback(t, false)); } // por último: até aqui a pessoa ouve tudo
            e.removeIf(String::isEmpty);
            return String.join("; ", e);
        }, e -> feito(e, "Pronto para emprestar."));
    }
    private void pegar() {
        t.fazer("Voltando.", () -> {
            List<String> e = new ArrayList<>(); android.content.SharedPreferences p = Dados.prefs(t);
            if (p.getBoolean("emp_talkback", true)) e.add(Poder.talkback(t, true)); // primeiro o leitor de tela
            if (p.getBoolean("emp_dns", false)) e.add(Poder.semAnuncios(t, false));
            e.add(Poder.voltar(t));
            e.removeIf(String::isEmpty);
            if (e.isEmpty()) p.edit().remove("emprestado").remove("emp_talkback").remove("emp_dns").apply();
            return String.join("; ", e);
        }, e -> feito(e, "De volta como estava."));
    }
}
