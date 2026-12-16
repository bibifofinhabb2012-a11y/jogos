package br.lancador.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Process;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * As ações que o Lançador sabe fazer (1.5), as mesmas para Falar com a assistente, para as rotinas e para o agente.
 * Funcionam de qualquer lugar (janela, ajudante, alarme); abrir telas de fora de uma janela só dá com o Ajudante ligado,
 * que o Android deixa abrir apps a qualquer hora.
 */
final class Acoes {
    private Acoes() {}

    interface Saida { void dizer(String t); }

    /** A lista para a IA (Falar com a assistente e rotinas usam a mesma). */
    static final String LISTA = "Ações possíveis (use só estas, com estes campos):\n"
            + "{\"tipo\":\"abrir_app\",\"app\":\"nome do app\"}\n"
            + "{\"tipo\":\"ligar\",\"contato\":\"nome\"} ou {\"tipo\":\"ligar\",\"numero\":\"...\"}\n"
            + "{\"tipo\":\"mensagem\",\"contato\":\"nome\",\"texto\":\"...\",\"app\":\"whatsapp|sms\"} (abre pronta; a pessoa toca em Enviar)\n"
            + "{\"tipo\":\"abrir_conversa\",\"contato\":\"nome\"} ou {\"tipo\":\"abrir_conversa\",\"numero\":\"...\"} (abre a conversa do WhatsApp com a pessoa, sem escrever nada)\n"
            + "{\"tipo\":\"atendente\",\"fazer\":\"estado|hoje|pedidos|situacao|recados|gravar_audios|passa|pagou|assumir|liberar|cancelar|valor|enviar|ligar|desligar|abrir\",\"pedido\":12,\"valor\":200,\"lista\":\"nome da lista\",\"id\":\"normal|chamada|reuniao|fora|dormindo|automatico\",\"horas\":2,\"nome\":\"contato\",\"passa\":true} "
            + "(o app Atendente, que atende os clientes no WhatsApp: estado = como está o atendimento; hoje = pedidos de hoje; pedidos = os que esperam a pessoa; "
            + "pagou = confirmar o pagamento do pedido; assumir = o robô para de responder aquele cliente; liberar = devolve o cliente ao robô; valor = mandar o valor final em reais; "
            + "enviar = mandar agora uma lista de envios, como a carta do dia; ligar ou desligar o atendimento; abrir o app)\n"
            + "{\"tipo\":\"atualizar_lancador\"} (procura a versão nova do Lançador e, se houver, baixa e instala)\n"
            + "{\"tipo\":\"ajustes_android\",\"pagina\":\"wifi|bluetooth|bateria|apps|acessibilidade|som|tela|notificacoes|localizacao|armazenamento|data_hora|idioma|sobre|ajustes\"} (abre essa página dos ajustes do Android)\n"
            + "{\"tipo\":\"ajuste\",\"item\":\"wifi|dados|bluetooth|aviao|localizacao|nfc|economia|lanterna|nao_perturbe|rotacao\",\"ligar\":true}\n"
            + "{\"tipo\":\"brilho\",\"porcento\":50}\n"
            + "{\"tipo\":\"volume\",\"porcento\":50,\"de\":\"midia|toque|alarme|notificacao\"}\n"
            + "{\"tipo\":\"abrir\",\"tela\":\"chegou|resumo_chegou|central|arquivos|procurar|configuracoes|apps|funcoes_ia|organizar|rotinas|camera|audios|memoria|lugares|relatorio|conversa|conversa_voz|agora|ajuda|ajustes_ia|o_que_esta_ligado|notas|nota_braille\"} (conversa: conversa ao vivo pelo Gemini; conversa_voz: conversa falada com a voz escolhida da assistente; agora: hora, tempo, agenda e resumo em cartões grandes; notas: o bloco de notas braille; nota_braille: nota nova já escrevendo em braille)\n"
            + "{\"tipo\":\"ir_para_tela\",\"numero\":1}\n"
            + "{\"tipo\":\"por_na_tela\",\"app\":\"nome\",\"numero\":1}\n"
            + "{\"tipo\":\"procurar\",\"texto\":\"...\"} (apps, contatos, arquivos e ajustes do celular)\n"
            + "{\"tipo\":\"pesquisar_web\",\"texto\":\"...\"}\n"
            + "{\"tipo\":\"alarme\",\"hora\":7,\"minuto\":30,\"texto\":\"...\"}\n"
            + "{\"tipo\":\"timer\",\"segundos\":300,\"texto\":\"...\"}\n"
            + "{\"tipo\":\"evento\",\"titulo\":\"...\",\"inicio\":\"AAAA-MM-DDTHH:MM\"}\n"
            + "{\"tipo\":\"caminho\",\"destino\":\"endereço ou nome de um lugar salvo\",\"modo\":\"a_pe|carro|transporte\"}\n"
            + "{\"tipo\":\"tocar\",\"texto\":\"música, artista ou podcast\"}\n"
            + "{\"tipo\":\"bloquear_tela\"}\n"
            + "{\"tipo\":\"falar\",\"texto\":\"...\"} (o Lançador fala em voz alta)\n"
            + "{\"tipo\":\"ler_notificacoes\",\"app\":\"nome do app ou vazio para todas\",\"resumir\":true} (também 'me resume as notificações', 'o que chegou?')\n"
            + "{\"tipo\":\"resumir_conversa\",\"nome\":\"pessoa ou grupo\"} (pelas notificações que chegaram)\n"
            + "{\"tipo\":\"anotar\",\"texto\":\"...\"} (guarda uma nota no bloco de notas: 'anote comprar pão')\n"
            + "{\"tipo\":\"ler_nota\",\"texto\":\"palavras da nota, ou vazio para a última\"} ('leia a minha última nota', 'leia a nota do mercado')\n"
            + "{\"tipo\":\"lembrar\",\"texto\":\"o que guardar na memória\"}\n"
            + "{\"tipo\":\"esquecer\",\"texto\":\"o que tirar da memória\"}\n"
            + "{\"tipo\":\"onde_estou\"}\n"
            + "{\"tipo\":\"salvar_lugar\",\"nome\":\"...\"} (o lugar onde a pessoa está agora)\n"
            + "{\"tipo\":\"bussola\",\"lugar\":\"nome de um lugar salvo\"} (vibra e fala a direção até lá)\n"
            + "{\"tipo\":\"camera\",\"modo\":\"descrever|texto|procurar|dinheiro|cor|luz|codigo\",\"objeto\":\"o que procurar\"}\n"
            + "{\"tipo\":\"relatorio\",\"de\":\"bateria|espaco\"}\n"
            + "{\"tipo\":\"tarefa\",\"pedido\":\"...\"} (para fazer DENTRO de outro app, com vários toques: o agente usa o app pela pessoa, "
            + "como mandar áudio, ver saldo, pedir corrida, curtir, procurar no app. Use só quando nenhuma ação acima resolve)\n"
            + "{\"tipo\":\"descrever_tela\"} (o que está na tela agora; também 'o que é essa figurinha?': descreve a figurinha em que o leitor parou)\n"
            + "{\"tipo\":\"ler_tela_shizuku\"} (lê o que está escrito na tela pelo Shizuku, sem o serviço de acessibilidade; use quando o Ajudante estiver desligado)\n"
            + "{\"tipo\":\"fechar_app\",\"app\":\"nome\"} (força a parada de um app travado, pelo Shizuku)\n"
            + "{\"tipo\":\"desativar_app\",\"app\":\"nome\"} (desativa um app sem desinstalar, pelo Shizuku)\n"
            + "{\"tipo\":\"abrir_notificacoes\"} (abre a central de notificações)\n"
            + "{\"tipo\":\"abrir_ajustes_rapidos\"} (abre os ajustes rápidos, o painel de atalhos)\n"
            + "{\"tipo\":\"tecla\",\"qual\":\"voltar|inicio|recentes|menu|poder|busca|volume_mais|volume_menos\"} (aperta uma tecla do sistema, pelo Shizuku)\n"
            + "{\"tipo\":\"ajuda\",\"pergunta\":\"...\"} (dúvida sobre como usar o próprio Lançador, os ajustes ou as funções dele: a resposta vem do manual)\n"
            + "{\"tipo\":\"criar_rotina\",\"pedido\":\"...\"} (quando a pessoa pede algo automático: 'quando eu chegar em casa...', 'todo dia às 7...', 'quando o fone conectar...')\n";

    // ---------------------------------------------------------------- Fazer

    /** Faz uma ação. Devolve true se abriu outro app ou janela. */
    static boolean fazer(Context c, JSONObject x, Saida s) throws Exception {
        String tipo = x.optString("tipo");
        switch (tipo) {
            case "abrir_app": {
                ComponentName cn = acharApp(c, x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                ((LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE)).startMainActivity(cn, Process.myUserHandle(), null, null);
                return true;
            }
            case "abrir_conversa": {
                String so = numero(c, x).replaceAll("[^0-9]", "");
                if (so.isEmpty()) throw new Exception("Não achei o número de " + x.optString("contato") + ".");
                if (so.length() <= 11) so = "55" + so;
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + so));
                i.setPackage("com.whatsapp");
                try { abrir(c, i); } catch (Exception e) { i.setPackage("com.whatsapp.w4b"); try { abrir(c, i); } catch (Exception e2) { i.setPackage(null); abrir(c, i); } }
                return true;
            }
            case "atendente":
                s.dizer(AtendenteApp.fazer(c, x));
                return "abrir".equals(x.optString("fazer")) || "ligar".equals(x.optString("fazer")) || "desligar".equals(x.optString("fazer"));
            case "atualizar_lancador":
                s.dizer("Procurando a versão nova do Lançador.");
                abrir(c, new Intent(c, MainActivity.class).putExtra("fazer", "atualizarPedido").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                return true;
            case "ajustes_android": {
                String pg = x.optString("pagina");
                String acao;
                switch (pg) {
                    case "wifi": acao = android.provider.Settings.ACTION_WIFI_SETTINGS; break;
                    case "bluetooth": acao = android.provider.Settings.ACTION_BLUETOOTH_SETTINGS; break;
                    case "bateria": acao = Intent.ACTION_POWER_USAGE_SUMMARY; break;
                    case "apps": acao = android.provider.Settings.ACTION_APPLICATION_SETTINGS; break;
                    case "acessibilidade": acao = android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS; break;
                    case "som": acao = android.provider.Settings.ACTION_SOUND_SETTINGS; break;
                    case "tela": acao = android.provider.Settings.ACTION_DISPLAY_SETTINGS; break;
                    case "notificacoes": acao = "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"; break;
                    case "localizacao": acao = android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS; break;
                    case "armazenamento": acao = android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS; break;
                    case "data_hora": acao = android.provider.Settings.ACTION_DATE_SETTINGS; break;
                    case "idioma": acao = android.provider.Settings.ACTION_LOCALE_SETTINGS; break;
                    case "sobre": acao = android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS; break;
                    default: acao = android.provider.Settings.ACTION_SETTINGS;
                }
                try { abrir(c, new Intent(acao)); } catch (Exception e) { abrir(c, new Intent(android.provider.Settings.ACTION_SETTINGS)); }
                return true;
            }
            case "ligar": {
                String n = numero(c, x);
                abrir(c, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))));
                s.dizer("Toque em Ligar para chamar.");
                return true;
            }
            case "mensagem": {
                String n = numero(c, x), texto = x.optString("texto");
                if ("sms".equals(x.optString("app"))) {
                    abrir(c, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n))).putExtra("sms_body", texto));
                } else {
                    String so = n.replaceAll("[^0-9]", "");
                    if (so.length() <= 11) so = "55" + so; // número do Brasil sem o código do país
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + so + "&text=" + Uri.encode(texto)));
                    i.setPackage("com.whatsapp");
                    try { abrir(c, i); } catch (Exception e) { i.setPackage(null); abrir(c, i); }
                }
                s.dizer("A mensagem está pronta. Confira e toque em Enviar.");
                return true;
            }
            case "ajuste": ajuste(c, x.optString("item"), x.optBoolean("ligar", true), s); return false;
            case "brilho": brilho(c, x.optInt("porcento", 50)); return false;
            case "volume": volume(c, x.optString("de", "midia"), x.optInt("porcento", 50)); return false;
            case "abrir": return abrirTela(c, x.optString("tela"));
            case "ir_para_tela":
                abrir(c, new Intent(c, MainActivity.class).putExtra("fazer", "tela").putExtra("n", x.optInt("numero", 1) - 1));
                return true;
            case "por_na_tela": {
                ComponentName cn = acharApp(c, x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                abrir(c, new Intent(c, MainActivity.class).putExtra("fazer", "porNaTela").putExtra("comp", cn.flattenToString()).putExtra("n", x.optInt("numero", 1) - 1));
                return true;
            }
            case "procurar": abrir(c, new Intent(c, BuscaActivity.class).putExtra("termo", x.optString("texto"))); return true;
            case "pesquisar_web": {
                Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, x.optString("texto"));
                try { abrir(c, i); } catch (Exception e) { abrir(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(x.optString("texto"))))); }
                return true;
            }
            case "alarme":
                abrir(c, new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, x.optInt("hora")).putExtra(AlarmClock.EXTRA_MINUTES, x.optInt("minuto"))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, x.optString("texto")).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return false;
            case "timer":
                abrir(c, new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, Math.max(1, x.optInt("segundos", 60)))
                        .putExtra(AlarmClock.EXTRA_MESSAGE, x.optString("texto")).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return false;
            case "evento": {
                Intent i = new Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
                        .putExtra(android.provider.CalendarContract.Events.TITLE, x.optString("titulo"));
                try {
                    java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT).parse(x.optString("inicio"));
                    if (d != null) i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, d.getTime()).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, d.getTime() + 3600000L);
                } catch (Exception e) { /* sem hora */ }
                abrir(c, i);
                s.dizer("Confira e toque em Salvar.");
                return true;
            }
            case "caminho": {
                String destino = x.optString("destino");
                double[] l = Lugares.coordenadas(c, destino);
                String q = l != null ? l[0] + "," + l[1] : Uri.encode(destino);
                String modo = x.optString("modo");
                String m = "a_pe".equals(modo) ? "w" : "transporte".equals(modo) ? "r" : "d";
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + q + "&mode=" + m));
                try { abrir(c, i); } catch (Exception e) { abrir(c, new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + q))); }
                return true;
            }
            case "tocar": {
                Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY, x.optString("texto"))
                        .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
                abrir(c, i);
                return true;
            }
            case "bloquear_tela":
                if (Ajudante.ativo != null) { Ajudante.ativo.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); return false; }
                if (!Privilegio.pronto()) throw new Exception("Para bloquear a tela, ligue a assistente nos outros apps ou o Shizuku.");
                new Thread(() -> Privilegio.rodar("input keyevent 223")).start();
                return false;
            case "falar": Voz.dizer(c, x.optString("texto")); return false;
            case "ler_notificacoes": {
                List<android.service.notification.StatusBarNotification> l = Avisos.lista();
                String app = x.optString("app").trim();
                if (!app.isEmpty()) {
                    String alvo = simples(app);
                    PackageManager pm = c.getPackageManager();
                    l.removeIf(n -> { try { return !simples(pm.getApplicationLabel(pm.getApplicationInfo(n.getPackageName(), 0)).toString()).contains(alvo); } catch (Exception e) { return true; } });
                }
                if (l.isEmpty()) { s.dizer(app.isEmpty() ? "Nenhuma notificação." : "Nada de " + app + "."); return false; }
                if (x.optBoolean("resumir", true) && !IA.chave(c).isEmpty()) {
                    String r = ModoIA.resumir(c, l);
                    if (app.isEmpty()) Resumo.guardar(c, r); // 2.2: o mesmo resumo vai para o widget e a tela Agora
                    s.dizer(r);
                }
                else s.dizer(ModoIA.textoDasNotificacoes(c, l).replace("- ", "").replace("\n", ". "));
                return false;
            }
            case "resumir_conversa": s.dizer(Anuncios.resumirConversa(c, x.optString("nome"))); return false;
            case "anotar": { String t = x.optString("texto").trim(); if (t.isEmpty()) { s.dizer("O que anotar?"); return false; } Braille.guardar(c, null, t); s.dizer("Anotei."); return false; }
            case "ler_nota": { org.json.JSONObject n = Braille.procurar(c, x.optString("texto")); s.dizer(n == null ? "Não achei essa nota." : n.optString("texto")); return false; }
            case "lembrar": Memoria.guardar(c, x.optString("texto")); s.dizer("Guardei."); return false;
            case "esquecer": s.dizer(Memoria.esquecer(c, x.optString("texto")) ? "Esqueci." : "Não achei isso na memória."); return false;
            case "onde_estou": s.dizer(Lugares.ondeEstou(c)); return false;
            case "salvar_lugar": s.dizer(Lugares.salvarAqui(c, x.optString("nome"))); return false;
            case "bussola": abrir(c, new Intent(c, BussolaActivity.class).putExtra("lugar", x.optString("lugar"))); return true;
            case "camera": abrir(c, new Intent(c, CameraActivity.class).putExtra("modo", x.optString("modo", "descrever")).putExtra("objeto", x.optString("objeto"))); return true;
            case "relatorio": s.dizer("espaco".equals(x.optString("de")) ? Relatorio.espaco(c) : Relatorio.bateria(c)); return false;
            case "tarefa": Agente.comecar(c, x.optString("pedido")); return true;
            case "criar_rotina": abrir(c, new Intent(c, RotinasActivity.class).putExtra("pedido", x.optString("pedido"))); return true;
            case "ajuda": s.dizer(Ajuda.responder(c, x.optString("pergunta"))); return false;
            case "descrever_tela":
                if (Ajudante.ativo == null) {
                    if (Comandos.pronto()) { s.dizer(Comandos.textoDaTela()); return false; }
                    throw new Exception("Para descrever a tela, ligue " + Persona.nome(c) + " nos outros apps, em Configurações, IA e assistente.");
                }
                Ajudante.ativo.descreverFoco();
                return true;
            case "ler_tela_shizuku":
                if (!Comandos.pronto()) throw new Exception("Para ler a tela assim, ligue o Shizuku, na Central.");
                s.dizer(Comandos.textoDaTela());
                return false;
            case "fechar_app": {
                if (!Comandos.pronto()) throw new Exception("Para fechar um app assim, ligue o Shizuku, na Central.");
                ComponentName cn = acharApp(c, x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                final String pk = cn.getPackageName();
                s.dizer("Fechando " + x.optString("app") + ".");
                new Thread(() -> Comandos.forcarParar(pk)).start();
                return false;
            }
            case "desativar_app": {
                if (!Comandos.pronto()) throw new Exception("Para desativar um app assim, ligue o Shizuku, na Central.");
                ComponentName cn = acharApp(c, x.optString("app"));
                if (cn == null) throw new Exception("Não achei o app " + x.optString("app") + ".");
                final String pk = cn.getPackageName();
                s.dizer("Desativando " + x.optString("app") + ".");
                new Thread(() -> Comandos.desativar(pk)).start();
                return false;
            }
            case "abrir_notificacoes":
                if (!Comandos.pronto()) throw new Exception("Para isso, ligue o Shizuku, na Central.");
                new Thread(Comandos::abrirNotificacoes).start();
                return true;
            case "abrir_ajustes_rapidos":
                if (!Comandos.pronto()) throw new Exception("Para isso, ligue o Shizuku, na Central.");
                new Thread(Comandos::abrirAjustesRapidos).start();
                return true;
            case "tecla": {
                if (!Comandos.pronto()) throw new Exception("Para apertar teclas do sistema, ligue o Shizuku, na Central.");
                final String kc = teclaDoNome(x.optString("qual"));
                if (kc == null) throw new Exception("Não conheço a tecla " + x.optString("qual") + ".");
                new Thread(() -> Comandos.tecla(kc)).start();
                return false;
            }
        }
        throw new Exception("Não sei fazer " + tipo + ".");
    }

    /** Faz uma lista de ações em ordem; erros viram fala. Devolve true se alguma abriu outra janela. */
    static boolean fazerTodas(Context c, JSONArray a, Saida s) {
        boolean saiu = false;
        if (a == null) return false;
        for (int k = 0; k < a.length(); k++) {
            JSONObject x = a.optJSONObject(k);
            if (x == null) continue;
            try { saiu |= fazer(c, x, s); } catch (Exception e) { s.dizer(e.getMessage()); }
        }
        return saiu;
    }

    /** Nome falado da tecla do sistema → keycode do {@code input keyevent}. */
    static String teclaDoNome(String q) {
        if (q == null) return null;
        switch (q.trim().toLowerCase()) {
            case "voltar": return "KEYCODE_BACK";
            case "inicio": case "início": case "home": return "KEYCODE_HOME";
            case "recentes": case "apps": return "KEYCODE_APP_SWITCH";
            case "menu": return "KEYCODE_MENU";
            case "poder": case "ligar": return "KEYCODE_POWER";
            case "busca": case "procurar": return "KEYCODE_SEARCH";
            case "volume_mais": case "aumentar": return "KEYCODE_VOLUME_UP";
            case "volume_menos": case "abaixar": return "KEYCODE_VOLUME_DOWN";
            default: return null;
        }
    }

    static void abrir(Context c, Intent i) {
        if (!(c instanceof android.app.Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    static boolean abrirTela(Context c, String t) {
        Intent i;
        switch (t) {
            case "chegou": i = new Intent(c, ChegouActivity.class); break;
            case "resumo_chegou": case "agora": i = new Intent(c, AgoraActivity.class).putExtra("resumir", "resumo_chegou".equals(t)); break;
            case "central": i = new Intent(c, CentralActivity.class); break;
            case "arquivos": i = new Intent(c, ArquivosActivity.class); break;
            case "procurar": i = new Intent(c, BuscaActivity.class); break;
            case "configuracoes": i = new Intent(c, ConfigActivity.class); break;
            case "ajuda": i = new Intent(c, ConfigActivity.class).putExtra("secao", "ajuda"); break;
            case "ajustes_ia": i = new Intent(c, ConfigActivity.class).putExtra("secao", "ia"); break;
            case "o_que_esta_ligado": i = new Intent(c, ConfigActivity.class).putExtra("secao", "ligado"); break;
            case "funcoes_ia": i = new Intent(c, FuncoesIAActivity.class); break;
            case "organizar": i = new Intent(c, OrganizarActivity.class); break;
            case "rotinas": i = new Intent(c, RotinasActivity.class); break;
            case "camera": i = new Intent(c, CameraActivity.class); break;
            case "audios": i = new Intent(c, AudiosActivity.class); break;
            case "memoria": i = new Intent(c, MemoriaActivity.class); break;
            case "notas": i = new Intent(c, NotasActivity.class); break;
            case "nota_braille": i = new Intent(c, NotaActivity.class).putExtra("braille", true); break;
            case "lugares": i = new Intent(c, LugaresActivity.class); break;
            case "relatorio": i = new Intent(c, RelatorioActivity.class); break;
            case "conversa": i = new Intent(c, ConversaActivity.class); break;
            case "conversa_voz": i = new Intent(c, ConversaVozActivity.class); break;
            case "apps": i = new Intent(c, MainActivity.class).putExtra("fazer", "gaveta"); break;
            default: return false;
        }
        abrir(c, i);
        return true;
    }

    // ---------------------------------------------------------------- Apps e contatos

    static List<LauncherActivityInfo> apps(Context c) {
        LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        try { return la.getActivityList(null, Process.myUserHandle()); } catch (Exception e) { return new ArrayList<>(); }
    }

    static String listaDeApps(Context c) {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (LauncherActivityInfo i : apps(c)) { if (n++ > 300) break; s.append(n > 1 ? ", " : "").append(i.getLabel()); }
        return s.toString();
    }

    static String simples(String t) {
        return Normalizer.normalize(t == null ? "" : t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    static ComponentName acharApp(Context c, String nome) {
        String n = simples(nome);
        if (n.isEmpty()) return null;
        ComponentName meio = null;
        for (LauncherActivityInfo i : apps(c)) {
            String l = simples(String.valueOf(i.getLabel()));
            if (l.equals(n)) return i.getComponentName();
            if (meio == null && (l.contains(n) || n.contains(l))) meio = i.getComponentName();
        }
        return meio;
    }

    static String numero(Context c, JSONObject x) throws Exception {
        String n = x.optString("numero").trim();
        if (!n.isEmpty()) return n;
        String nome = x.optString("contato").trim();
        if (nome.isEmpty()) throw new Exception("Faltou para quem.");
        String achado = numeroDe(c, nome);
        if (achado == null) throw new Exception("Não achei " + nome + " nos contatos.");
        return achado;
    }

    /** Número de um contato pelo nome (ou null). */
    static String numeroDe(Context c, String nome) throws Exception {
        if (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            throw new Exception("Permita o Lançador ler os contatos: abra Procurar uma vez e permita.");
        String alvo = simples(nome), achado = null, parecido = null;
        try (Cursor cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                String dn = simples(cur.getString(0));
                if (dn.equals(alvo)) { achado = cur.getString(1); break; }
                if (parecido == null && (dn.startsWith(alvo + " ") || dn.contains(alvo))) parecido = cur.getString(1);
            }
        }
        return achado != null ? achado : parecido;
    }

    /** Nome do contato de um número (ou null). */
    static String nomeDoNumero(Context c, String numero) {
        if (numero == null || numero.isEmpty() || c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null;
        try (Cursor cur = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero)),
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (Exception e) { /* nada */ }
        return null;
    }

    // ---------------------------------------------------------------- Ajustes do celular

    static void ajuste(Context c, String item, boolean ligar, Saida s) throws Exception {
        if ("lanterna".equals(item)) {
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (f != null && f) { cm.setTorchMode(id, ligar); return; }
            }
            throw new Exception("Este celular não tem lanterna.");
        }
        if ("nao_perturbe".equals(item)) {
            android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(ligar ? android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY : android.app.NotificationManager.INTERRUPTION_FILTER_ALL);
                return;
            }
            if (Privilegio.pronto()) { new Thread(() -> Privilegio.rodar("cmd notification set_dnd " + (ligar ? "priority" : "off"))).start(); return; }
            throw new Exception("Falta permitir o Não perturbe ao Lançador: na Central de controle, com o Shizuku, Dar ao Lançador as permissões.");
        }
        if ("rotacao".equals(item)) {
            if (!Settings.System.canWrite(c)) throw new Exception("Falta a permissão de mudar ajustes: na Central, Shizuku, Dar ao Lançador as permissões.");
            Settings.System.putInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, ligar ? 1 : 0);
            return;
        }
        String cmd;
        switch (item) {
            case "wifi": cmd = "svc wifi " + (ligar ? "enable" : "disable"); break;
            case "dados": cmd = "svc data " + (ligar ? "enable" : "disable"); break;
            case "bluetooth": cmd = "cmd bluetooth_manager " + (ligar ? "enable" : "disable"); break;
            case "aviao": cmd = "cmd connectivity airplane-mode " + (ligar ? "enable" : "disable"); break;
            case "localizacao": cmd = "cmd location set-location-enabled " + ligar; break;
            case "nfc": cmd = "svc nfc " + (ligar ? "enable" : "disable"); break;
            case "economia": cmd = "settings put global low_power " + (ligar ? 1 : 0); break;
            default: throw new Exception("Não sei mexer em " + item + ".");
        }
        if (!Privilegio.pronto()) {
            String painel = "wifi".equals(item) ? Settings.Panel.ACTION_WIFI : "nfc".equals(item) ? Settings.Panel.ACTION_NFC
                    : "dados".equals(item) || "aviao".equals(item) ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                    : "bluetooth".equals(item) ? Settings.ACTION_BLUETOOTH_SETTINGS : "localizacao".equals(item) ? Settings.ACTION_LOCATION_SOURCE_SETTINGS : Settings.ACTION_BATTERY_SAVER_SETTINGS;
            try { abrir(c, new Intent(painel)); } catch (Exception e) { /* nada */ }
            throw new Exception("Sem o Shizuku, só dá para abrir o ajuste: troque nele.");
        }
        final String fc = cmd;
        new Thread(() -> {
            Privilegio.Saida r = Privilegio.rodar(fc);
            if (!r.ok()) s.dizer("O Shizuku não conseguiu: " + r.texto);
        }).start();
    }

    static void brilho(Context c, int pct) throws Exception {
        int v = Math.max(1, Math.min(255, Math.round(pct * 2.55f)));
        if (Settings.System.canWrite(c)) {
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, v);
        } else if (Privilegio.pronto()) {
            new Thread(() -> { Privilegio.rodar("settings put system screen_brightness_mode 0"); Privilegio.rodar("settings put system screen_brightness " + v); }).start();
        } else throw new Exception("Falta a permissão de mudar o brilho: abra a Central de controle.");
    }

    static void volume(Context c, String de, int pct) {
        int f = "toque".equals(de) ? AudioManager.STREAM_RING : "alarme".equals(de) ? AudioManager.STREAM_ALARM : "notificacao".equals(de) ? AudioManager.STREAM_NOTIFICATION : AudioManager.STREAM_MUSIC;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        am.setStreamVolume(f, Math.round(am.getStreamMaxVolume(f) * Math.max(0, Math.min(100, pct)) / 100f), 0);
    }
}
