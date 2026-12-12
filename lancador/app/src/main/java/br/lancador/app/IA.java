package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * IA do lançador, com as chaves da própria pessoa (ficam só no celular, nas preferências "ia").
 * Desde a 2.2, vários serviços ao mesmo tempo, e a pessoa escolhe qual usar para cada coisa (conversa e texto, imagens,
 * áudio). Se o escolhido falhar ou acabar o limite, passa sozinho para o próximo que tem chave:
 *  - Gemini (Google), grátis; também é o único com a conversa ao vivo e a voz natural do Gemini;
 *  - Groq (com Q), grátis e muito rápido, formato da OpenAI; transcreve áudio com o Whisper;
 *  - Claude (Anthropic), pago: Messages API em HTTP puro (o Lançador não usa bibliotecas além da do Shizuku);
 *  - GPT (OpenAI), pago, formato próprio da OpenAI; transcreve áudio;
 *  - Grok (com K, da xAI), pago, formato da OpenAI.
 * Nada de IA da Xiaomi: o HyperAI não tem porta aberta para outros apps.
 */
class IA {
    static final String[] MODELOS = {"gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"};
    static final String[] NOMES_MODELOS = {"Gemini 4 Hydrogen (padrão, grátis)", "Gemini 3.5 Flash-Lite (grátis, mais simples)", "Gemini 3.8 Flash (grátis até o fim de 2026)"};

    static final String DESCREVER = "Você descreve imagens para uma pessoa cega, em português do Brasil. Comece pelo mais importante, em uma frase. "
            + "Depois diga, em frases curtas: quem ou o que aparece, onde está cada coisa (esquerda, direita, em cima, embaixo, perto, longe), cores, expressões, "
            + "e todo texto escrito, palavra por palavra. Se for uma tela de celular ou computador, diga qual app parece ser, o que está na tela e quais botões "
            + "e campos existem, de cima para baixo. Não use markdown, asteriscos nem listas com símbolos. Não suponha o gênero de ninguém: se não der para saber, "
            + "use 'a pessoa'.";
    static final String LER_TEXTO = "Transcreva todo o texto da imagem, em ordem de leitura, sem resumir e sem comentar. Se houver tabelas, leia linha por linha. "
            + "Se não houver texto, diga apenas: Não achei texto nesta imagem. Sem markdown.";
    static final String PERGUNTAR = "Você é um assistente para uma pessoa cega que usa leitor de tela, em português do Brasil. Responda direto, "
            + "em frases curtas, sem markdown, sem asteriscos e sem tabelas. Não suponha o gênero de quem pergunta.";
    static final String PAPEL = "Descreva este papel de parede para uma pessoa cega, em português do Brasil, em até 4 frases: o que mostra, as cores "
            + "e o clima da imagem (calma, alegre, escura...). Sem markdown.";

    // ---------- serviços (2.2; openrouter e personalizado na 2.26) ----------
    static final String[] SERVICOS = {"gemini", "groq", "claude", "openai", "grok", "openrouter", "custom"};
    static final String[] NOMES = {"Gemini", "Groq", "Claude", "GPT", "Grok", "OpenRouter", "Personalizado"};
    static final String[] SOBRE = {"da Google, grátis; também faz a conversa ao vivo e a voz natural",
            "grátis e muito rápido (Groq com Q); também transcreve áudio",
            "da Anthropic, pago; muito bom para conversar e para as tarefas nos apps",
            "da OpenAI, pago; também transcreve áudio",
            "da xAI, pago (Grok com K, outra empresa que não é o Groq)",
            "uma porta para muitos modelos (pagos e grátis) com uma chave só",
            "qualquer serviço compatível com a OpenAI; dá para usar um modelo no seu computador (Ollama) pela rede, de graça e sem internet"};
    static final String[] SITES = {"https://aistudio.google.com/app/apikey", "https://console.groq.com/keys", "https://platform.claude.com/settings/keys",
            "https://platform.openai.com/api-keys", "https://console.x.ai", "https://openrouter.ai/keys", "https://ollama.com/download"};
    /** O que se pede à IA: conversa e texto, imagens, áudio. */
    static final String[] TAREFAS = {"texto", "imagem", "audio"};
    static final String[] NOMES_TAREFAS = {"Conversa e texto", "Imagens e tela", "Áudios"};

    // ---------- Groq (1.3) ----------
    static final String GROQ = "https://api.groq.com/openai/v1/";
    /** Modelos conhecidos do Groq; a lista de verdade vem do próprio Groq (Escolher o modelo). */
    static final String[] GROQ_TEXTO = {"openai/gpt-oss-120b", "llama-3.3-70b-versatile", "openai/gpt-oss-20b", "llama-3.1-8b-instant"};
    static final String[] GROQ_VISAO = {"meta-llama/llama-4-scout-17b-16e-instruct", "meta-llama/llama-4-maverick-17b-128e-instruct"};
    static final String GROQ_OUVIR = "whisper-large-v3-turbo";

    // ---------- Claude, GPT e Grok (2.2) ----------
    static final String[] CLAUDE_MODELOS = {"claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"};
    static final String[] CLAUDE_NOMES = {"Claude Opus 5.5 (o melhor)", "Claude Sonnet 5.5 (rápido e bom)", "Claude Haiku 5.5 (o mais barato)"};
    static final String OPENAI = "https://api.openai.com/v1/";
    static final String OPENAI_PADRAO = "gpt-5.6-sol";
    static final String OPENAI_OUVIR = "whisper-1";
    static final String GROK = "https://api.x.ai/v1/";
    static final String GROK_PADRAO = "grok-4.6";
    static final String OPENROUTER = "https://openrouter.ai/api/v1/";
    static final String OPENROUTER_PADRAO = "openrouter/auto";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ia", Context.MODE_PRIVATE); }
    static int indice(String s) { for (int k = 0; k < SERVICOS.length; k++) if (SERVICOS[k].equals(s)) return k; return 0; }
    static String nome(String s) { return NOMES[indice(s)]; }
    static String prefChave(String s) { return s.equals("gemini") ? "chave" : "chave_" + s; }
    static String chaveDe(Context c, String s) { return prefs(c).getString(prefChave(s), "").trim(); }
    static boolean tem(Context c, String s) { return s.equals("custom") ? !baseCustom(c).isEmpty() : !chaveDe(c, s).isEmpty(); }
    /** Esse serviço faz essa tarefa? Todos conversam e veem imagens; áudio só Gemini, Groq e GPT. */
    static boolean faz(String s, String tarefa) { return !tarefa.equals("audio") || s.equals("gemini") || s.equals("groq") || s.equals("openai"); }
    /** Quantos serviços têm chave. */
    static int quantos(Context c) { int n = 0; for (String s : SERVICOS) if (tem(c, s)) n++; return n; }
    /** O escolhido para a tarefa ("auto" = o primeiro com chave). */
    static String escolhido(Context c, String tarefa) { return prefs(c).getString("para_" + tarefa, "auto"); }

    /** A fila para uma tarefa: o escolhido primeiro, depois os outros com chave (a ordem de sempre, com o antigo "provedor" na frente). */
    static List<String> ordem(Context c, String tarefa) {
        List<String> l = new java.util.ArrayList<>();
        String e = escolhido(c, tarefa);
        if (!e.equals("auto") && tem(c, e) && faz(e, tarefa)) l.add(e);
        String antigo = prefs(c).getString("provedor", "gemini");
        if (tarefa.equals("audio")) antigo = "groq"; // o Whisper do Groq é o mais rápido para áudio
        if (tem(c, antigo) && faz(antigo, tarefa) && !l.contains(antigo)) l.add(antigo);
        for (String s : SERVICOS) if (tem(c, s) && faz(s, tarefa) && !l.contains(s)) l.add(s);
        return l;
    }

    static String provedor(Context c) { List<String> l = ordem(c, "texto"); return l.isEmpty() ? prefs(c).getString("provedor", "gemini") : l.get(0); }
    static boolean eGroq(Context c) { return "groq".equals(provedor(c)); }
    static String chaveGroq(Context c) { return chaveDe(c, "groq"); }
    static String modeloGroq(Context c) { return prefs(c).getString("modelo_groq", GROQ_TEXTO[0]); }
    static String modeloGroqVisao(Context c) { return prefs(c).getString("modelo_groq_visao", GROQ_VISAO[0]); }
    static String modeloClaude(Context c) { return prefs(c).getString("modelo_claude", CLAUDE_MODELOS[0]); }
    static String modeloOpenai(Context c) { return prefs(c).getString("modelo_openai", OPENAI_PADRAO); }
    static String modeloGrok(Context c) { return prefs(c).getString("modelo_grok", GROK_PADRAO); }
    static String modeloOpenrouter(Context c) { return prefs(c).getString("modelo_openrouter", OPENROUTER_PADRAO); }
    static String modeloCustom(Context c) { return prefs(c).getString("modelo_custom", "").trim(); }
    /** Endereço do serviço personalizado (compatível com a OpenAI), sempre com barra no fim. Ex.: http://192.168.0.10:11434/v1/ */
    static String baseCustom(Context c) {
        String b = prefs(c).getString("base_custom", "").trim();
        if (!b.isEmpty() && !b.endsWith("/")) b += "/";
        return b;
    }
    /** Tem alguma IA para texto (chave ou modelo local)? */
    static boolean temTexto(Context c) { return !chave(c).isEmpty() || IaLocal.temModelo(c); }
    /** A chave do primeiro serviço de texto (vazia = nenhuma IA na internet). */
    static String chave(Context c) { List<String> l = ordem(c, "texto"); return l.isEmpty() ? "" : chaveDe(c, l.get(0)); }
    static String chaveGemini(Context c) { return chaveDe(c, "gemini"); }
    static String nomeServico(Context c) { return nome(provedor(c)); }
    /** Para a tela: "Gemini" ou "Gemini e mais 2". */
    static String resumoServicos(Context c) {
        int n = quantos(c);
        if (n == 0) return "falta a chave";
        return nomeServico(c) + (n > 1 ? " e mais " + (n - 1) : "");
    }

    /** Descobre o serviço pelo começo da chave colada (null = não sei). */
    static String servicoDaChave(String k) {
        k = k.trim();
        if (k.startsWith("AIza")) return "gemini";
        if (k.startsWith("gsk_")) return "groq";
        if (k.startsWith("sk-ant-")) return "claude";
        if (k.startsWith("xai-")) return "grok";
        if (k.startsWith("sk-")) return "openai";
        return null;
    }

    static final String CAMINHO_CHAVES = "Configurações, IA e assistente, Serviços e chaves";

    /** Pergunta à IA. partes: String, Bitmap ou Dado (áudio). Chamar fora da linha principal. Passa para o próximo serviço se um falhar. */
    static String perguntar(Context c, List<Object> partes, String instrucoes) throws Exception {
        // 1.5: IA local no celular (só texto), sem internet ou quando a pessoa escolhe "sempre"
        if (IaLocal.deveUsar(c, partes)) return IaLocal.perguntar(c, partes, instrucoes);
        String tarefa = "texto";
        for (Object o : partes) { if (o instanceof Dado) tarefa = "audio"; else if (o instanceof Bitmap && tarefa.equals("texto")) tarefa = "imagem"; }
        List<String> fila = ordem(c, tarefa);
        // um áudio junto da pergunta (não é transcrição): só o Gemini ouve assim
        if (tarefa.equals("audio")) { fila = new java.util.ArrayList<>(); if (tem(c, "gemini")) fila.add("gemini"); }
        try {
            if (fila.isEmpty()) throw new Exception(tarefa.equals("audio") ? "Para perguntar sobre um áudio, falta a chave do Gemini. " + CAMINHO_CHAVES + "."
                    : "Falta a chave da IA. " + CAMINHO_CHAVES + ".");
            Exception primeiro = null;
            for (String s : fila) {
                try { return com(c, s, partes, instrucoes); }
                catch (Exception e) {
                    if (primeiro == null) primeiro = e;
                    if (e instanceof java.io.IOException || "Sem internet.".equals(e.getMessage())) break; // sem internet, os outros também não vão
                }
            }
            throw fila.size() > 1 ? new Exception(primeiro.getMessage() + " Tentei também " + juntar(fila.subList(1, fila.size())) + ".") : primeiro;
        } catch (Exception e) {
            // a internet caiu no meio: tenta o modelo local, se tiver
            boolean soTexto = true;
            for (Object o : partes) if (!(o instanceof String)) soTexto = false;
            if (soTexto && IaLocal.temModelo(c) && !"nunca".equals(IaLocal.uso(c)) && (e instanceof java.io.IOException || IaLocal.semInternet(c)))
                return IaLocal.perguntar(c, partes, instrucoes);
            throw e;
        }
    }

    private static String juntar(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < l.size(); k++) sb.append(k == 0 ? "" : k == l.size() - 1 ? " e " : ", ").append(nome(l.get(k)));
        return sb.toString();
    }

    /** Pergunta a um serviço só. */
    static String com(Context c, String s, List<Object> partes, String instrucoes) throws Exception {
        switch (s) {
            case "groq": return groq(c, partes, instrucoes);
            case "claude": return claude(c, partes, instrucoes);
            case "openai": return compat(c, "openai", partes, instrucoes);
            case "grok": return compat(c, "grok", partes, instrucoes);
            case "openrouter": return compat(c, "openrouter", partes, instrucoes);
            case "custom": return compat(c, "custom", partes, instrucoes);
            default: return gemini(c, partes, instrucoes);
        }
    }

    /** Bytes com tipo (áudio para transcrever). */
    static class Dado { final String mime; final byte[] b; Dado(String mime, byte[] b) { this.mime = mime; this.b = b; } }
    static String modelo(Context c) { return prefs(c).getString("modelo", MODELOS[0]); }

    /** Lê uma imagem de content:// já reduzida (o lado maior até max px), girada certo. */
    static Bitmap imagem(Context c, Uri u, int max) throws Exception {
        try {
            ImageDecoder.Source s = ImageDecoder.createSource(c.getContentResolver(), u);
            return ImageDecoder.decodeBitmap(s, (dec, info, src) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float esc = Math.min(1f, max / (float) Math.max(w, h));
                dec.setTargetSize(Math.max(1, Math.round(w * esc)), Math.max(1, Math.round(h * esc)));
                dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Exception e) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
            int k = 1;
            while (Math.max(o.outWidth, o.outHeight) / k > max * 2) k *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = k;
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) throw new Exception("não consegui abrir esta imagem.");
            return b;
        }
    }

    static Bitmap reduzir(Bitmap b, int max) {
        int w = b.getWidth(), h = b.getHeight();
        float esc = Math.min(1f, max / (float) Math.max(w, h));
        if (esc >= 1f) return b;
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * esc)), Math.max(1, Math.round(h * esc)), true);
    }

    /** Erro que vale tentar de novo, ou com outro modelo (Gemini sobrecarregado, fora do ar, limite do modelo). */
    static class Passageiro extends Exception { final int cod; Passageiro(int cod, String m) { super(m); this.cod = cod; } }

    /**
     * partes: String (texto) ou Bitmap (vai como JPEG). Chamar fora da linha principal.
     * Erro 503 (o Gemini sobrecarregado, comum no plano grátis), 500, 504 e 429: espera e tenta de novo;
     * se o modelo escolhido continuar sem responder, tenta os outros modelos da lista (cada um tem fila e limite próprios).
     */
    static String gemini(Context c, List<Object> partes, String instrucoes) throws Exception {
        String chave = chaveGemini(c), modelo = modelo(c);
        if (chave.isEmpty()) throw new Exception("Falta a chave do Gemini. " + CAMINHO_CHAVES + ".");
        JSONObject corpo = corpo(partes, instrucoes);
        java.util.List<String> fila = new java.util.ArrayList<>();
        fila.add(modelo.trim());
        for (String m : MODELOS) if (!fila.contains(m)) fila.add(m);
        Passageiro ultimo = null;
        for (int k = 0; k < fila.size(); k++) {
            for (int t = 0; t < (k == 0 ? 3 : 2); t++) {
                try { return pedir(chave, fila.get(k), corpo); }
                catch (Passageiro e) {
                    ultimo = e;
                    if (e.cod == 404 || e.cod == 429) break; // este modelo não serve agora: vai para o próximo
                    Thread.sleep(t == 0 ? 1500 : 4000);
                }
            }
        }
        if (ultimo != null && ultimo.cod == 429) throw new Exception("O Gemini pediu para esperar (limite do plano grátis, em todos os modelos). Tente daqui a um minuto.");
        if (ultimo != null && ultimo.cod == 404) throw new Exception("Nenhum modelo do Gemini foi encontrado. Confira o modelo em " + CAMINHO_CHAVES + ", Gemini.");
        throw new Exception("O Gemini está sobrecarregado agora (erro " + (ultimo == null ? 503 : ultimo.cod) + ", do lado da Google, não da sua chave). "
                + "Tentei de novo e com os outros modelos. Espere alguns minutos e tente outra vez.");
    }

    private static JSONObject corpo(List<Object> partes, String instrucoes) throws Exception {
        JSONArray ps = new JSONArray();
        for (Object o : partes) {
            if (o instanceof Bitmap) {
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                ((Bitmap) o).compress(Bitmap.CompressFormat.JPEG, 80, jpg);
                ps.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))));
            } else if (o instanceof Dado) {
                ps.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", ((Dado) o).mime)
                        .put("data", Base64.encodeToString(((Dado) o).b, Base64.NO_WRAP))));
            } else ps.put(new JSONObject().put("text", String.valueOf(o)));
        }
        return new JSONObject()
                .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instrucoes))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", ps)));
    }

    private static String pedir(String chave, String modelo, JSONObject corpo) throws Exception {
        String end = "https://generativelanguage.googleapis.com/v1beta/models/" + modelo.trim() + ":generateContent";
        HttpURLConnection h = (HttpURLConnection) new URL(end).openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(20000);
        h.setReadTimeout(120000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        h.setRequestProperty("x-goog-api-key", chave);
        try (OutputStream out = h.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = h.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 429 || cod == 404 || cod == 500 || cod == 502 || cod == 503 || cod == 504) throw new Passageiro(cod, mensagem(resp));
        if (cod == 400 && resp.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida. Confira se colou a chave inteira.");
        if (cod == 403) throw new Exception("O Gemini recusou a chave (erro 403): " + mensagem(resp));
        if (cod >= 400) throw new Exception("O Gemini respondeu com erro " + cod + ": " + mensagem(resp));
        JSONObject r = new JSONObject(resp);
        JSONArray cand = r.optJSONArray("candidates");
        if (cand == null || cand.length() == 0) {
            JSONObject fb = r.optJSONObject("promptFeedback");
            throw new Exception("O Gemini não respondeu" + (fb != null ? " (" + fb.optString("blockReason") + ")" : "") + ".");
        }
        JSONObject cont = cand.getJSONObject(0).optJSONObject("content");
        JSONArray rp = cont == null ? null : cont.optJSONArray("parts");
        StringBuilder sb = new StringBuilder();
        if (rp != null) for (int i = 0; i < rp.length(); i++) {
            JSONObject p = rp.optJSONObject(i);
            if (p != null && !p.optBoolean("thought") && p.has("text")) sb.append(p.optString("text"));
        }
        String t = sb.toString().replace("*", "").replace("#", "").trim();
        if (t.isEmpty()) throw new Exception("O Gemini respondeu vazio. Tente de novo.");
        return t;
    }

    // ---------------------------------------------------------------- Groq

    /** Chat no formato da OpenAI. Com imagem, usa o modelo de imagem escolhido; erro passageiro tenta de novo e outros modelos. */
    static String groq(Context c, List<Object> partes, String instrucoes) throws Exception {
        String chave = chaveGroq(c);
        if (chave.isEmpty()) throw new Exception("Falta a chave do Groq. " + CAMINHO_CHAVES + ".");
        boolean temImagem = false;
        for (Object o : partes) if (o instanceof Bitmap) temImagem = true;
        JSONArray msgs = mensagensCompat(partes, instrucoes, "Groq");
        java.util.List<String> fila = new java.util.ArrayList<>();
        fila.add(temImagem ? modeloGroqVisao(c) : modeloGroq(c));
        for (String m : temImagem ? GROQ_VISAO : GROQ_TEXTO) if (!fila.contains(m)) fila.add(m);
        Passageiro ultimo = null;
        for (int k = 0; k < fila.size(); k++) {
            for (int t = 0; t < (k == 0 ? 3 : 1); t++) {
                try { return pedirGroq(chave, fila.get(k), msgs); }
                catch (Passageiro e) {
                    ultimo = e;
                    if (e.cod == 404 || e.cod == 400 || e.cod == 429) break;
                    Thread.sleep(t == 0 ? 1200 : 3000);
                }
            }
        }
        if (ultimo != null && ultimo.cod == 429) throw new Exception("O Groq pediu para esperar (limite de uso por minuto). Tente daqui a um minuto.");
        throw new Exception("O Groq não respondeu" + (ultimo != null ? " (erro " + ultimo.cod + ": " + ultimo.getMessage() + ")" : "") + ". Tente de novo em instantes.");
    }

    private static String textoDe(JSONArray conteudo) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < conteudo.length(); i++) { JSONObject p = conteudo.optJSONObject(i); if (p != null) sb.append(sb.length() > 0 ? "\n\n" : "").append(p.optString("text")); }
        return sb.toString();
    }

    private static HttpURLConnection abrirGroq(String chave, String caminho) throws Exception { return abrir(GROQ, chave, caminho); }

    private static HttpURLConnection abrir(String base, String chave, String caminho) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(base + caminho).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(180000);
        h.setRequestProperty("Authorization", "Bearer " + chave);
        return h;
    }

    private static String pedirGroq(String chave, String modelo, JSONArray msgs) throws Exception { return pedirCompat(GROQ, "Groq", "gsk_", chave, modelo, msgs, true); }

    /** Chat no formato da OpenAI (Groq, OpenAI, xAI). Modelos que pensam (GPT 5 em diante) não aceitam temperature. */
    private static String pedirCompat(String base, String nome, String comeco, String chave, String modelo, JSONArray msgs, boolean temperatura) throws Exception {
        HttpURLConnection h = abrir(base, chave, "chat/completions");
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        JSONObject corpo = new JSONObject().put("model", modelo).put("messages", msgs);
        if (temperatura) corpo.put("temperature", 0.4);
        try (OutputStream out = h.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = h.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 401) throw new Exception("O " + nome + " não aceitou a chave. Confira se colou a chave inteira (começa com " + comeco + ").");
        if (cod == 429 || cod == 404 || cod == 400 || cod >= 500) throw new Passageiro(cod, mensagem(resp));
        if (cod >= 400) throw new Exception("O " + nome + " respondeu com erro " + cod + ": " + mensagem(resp));
        JSONArray esc = new JSONObject(resp).optJSONArray("choices");
        JSONObject m = esc == null || esc.length() == 0 ? null : esc.getJSONObject(0).optJSONObject("message");
        String t = m == null ? "" : m.optString("content", "");
        t = t.replaceAll("(?s)<think>.*?</think>", "").replace("*", "").replace("#", "").trim();
        if (t.isEmpty()) throw new Exception("O " + nome + " respondeu vazio. Tente de novo.");
        return t;
    }

    /** Mensagens no formato da OpenAI: texto, imagens em JPEG (data URL). Áudio não vai por aqui. */
    private static JSONArray mensagensCompat(List<Object> partes, String instrucoes, String nome) throws Exception {
        boolean temImagem = false;
        JSONArray conteudo = new JSONArray();
        for (Object o : partes) {
            if (o instanceof Bitmap) {
                temImagem = true;
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                reduzir((Bitmap) o, 1280).compress(Bitmap.CompressFormat.JPEG, 80, jpg);
                conteudo.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject()
                        .put("url", "data:image/jpeg;base64," + Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))));
            } else if (o instanceof Dado) {
                throw new Exception("O " + nome + " não ouve áudio por aqui.");
            } else conteudo.put(new JSONObject().put("type", "text").put("text", String.valueOf(o)));
        }
        return new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", instrucoes))
                .put(new JSONObject().put("role", "user").put("content", temImagem ? conteudo : textoDe(conteudo)));
    }

    /** Serviços no formato da OpenAI (GPT, Grok, OpenRouter, Personalizado): o mesmo modelo para texto e imagem. Erro passageiro: espera e tenta mais uma vez. */
    static String compat(Context c, String s, List<Object> partes, String instrucoes) throws Exception {
        String nome = nome(s), chave = chaveDe(c, s);
        String base, modelo, comeco;
        switch (s) {
            case "openai": base = OPENAI; modelo = modeloOpenai(c); comeco = "sk-"; break;
            case "grok": base = GROK; modelo = modeloGrok(c); comeco = "xai-"; break;
            case "openrouter": base = OPENROUTER; modelo = modeloOpenrouter(c); comeco = "sk-or-"; break;
            case "custom": base = baseCustom(c); modelo = modeloCustom(c); comeco = ""; break;
            default: base = OPENAI; modelo = modeloOpenai(c); comeco = "sk-"; break;
        }
        // o personalizado (ex.: Ollama) pode não pedir chave; os outros precisam
        if (chave.isEmpty() && !s.equals("custom")) throw new Exception("Falta a chave do " + nome + ". " + CAMINHO_CHAVES + ".");
        if (s.equals("custom") && base.isEmpty()) throw new Exception("Falta o endereço do serviço personalizado. " + CAMINHO_CHAVES + ", " + nome + ".");
        if (modelo.isEmpty()) throw new Exception("Falta escolher o modelo do " + nome + ". " + CAMINHO_CHAVES + ", " + nome + ".");
        JSONArray msgs = mensagensCompat(partes, instrucoes, nome);
        Passageiro ultimo = null;
        for (int t = 0; t < 2; t++) {
            try { return pedirCompat(base, nome, comeco, chave, modelo, msgs, false); }
            catch (Passageiro e) {
                ultimo = e;
                if (e.cod == 404 || e.cod == 400) break;
                Thread.sleep(2000);
            }
        }
        if (ultimo.cod == 429) throw new Exception("O " + nome + " pediu para esperar (limite de uso ou sem crédito na conta).");
        if (ultimo.cod == 404) throw new Exception("O " + nome + " não achou o modelo " + modelo + ". Escolha outro em " + CAMINHO_CHAVES + ", " + nome + ".");
        throw new Exception("O " + nome + " não respondeu (erro " + ultimo.cod + ": " + ultimo.getMessage() + ").");
    }

    // ---------------------------------------------------------------- Claude (2.2)

    /**
     * Claude pela Messages API (HTTP puro). O Opus 5.5 sempre pensa; o esforço "low" deixa a resposta rápida, boa para o celular.
     * Com "fallbacks" (beta), se o modelo recusar por engano, a própria Anthropic tenta outro modelo.
     */
    static String claude(Context c, List<Object> partes, String instrucoes) throws Exception {
        String chave = chaveDe(c, "claude");
        if (chave.isEmpty()) throw new Exception("Falta a chave do Claude. " + CAMINHO_CHAVES + ".");
        JSONArray conteudo = new JSONArray();
        for (Object o : partes) {
            if (o instanceof Bitmap) {
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                reduzir((Bitmap) o, 1568).compress(Bitmap.CompressFormat.JPEG, 80, jpg);
                conteudo.put(new JSONObject().put("type", "image").put("source", new JSONObject().put("type", "base64")
                        .put("media_type", "image/jpeg").put("data", Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))));
            } else if (o instanceof Dado) throw new Exception("O Claude não ouve áudio.");
            else conteudo.put(new JSONObject().put("type", "text").put("text", String.valueOf(o)));
        }
        String modelo = modeloClaude(c);
        JSONObject corpo = new JSONObject().put("model", modelo).put("max_tokens", 16000).put("system", instrucoes)
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", conteudo)))
                .put("output_config", new JSONObject().put("effort", "low"))
                .put("fallbacks", "default");
        Passageiro ultimo = null;
        for (int t = 0; t < 3; t++) {
            try { return pedirClaude(chave, corpo); }
            catch (Passageiro e) {
                ultimo = e;
                if (e.cod == 404 || e.cod == 400 || e.cod == 429) break;
                Thread.sleep(t == 0 ? 1500 : 4000);
            }
        }
        if (ultimo.cod == 429) throw new Exception("O Claude pediu para esperar (limite de uso ou sem crédito na conta).");
        if (ultimo.cod == 404) throw new Exception("O Claude não achou o modelo " + modelo + ". Escolha outro em " + CAMINHO_CHAVES + ", Claude.");
        throw new Exception("O Claude não respondeu (erro " + ultimo.cod + ": " + ultimo.getMessage() + ").");
    }

    private static String pedirClaude(String chave, JSONObject corpo) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(180000);
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        h.setRequestProperty("x-api-key", chave);
        h.setRequestProperty("anthropic-version", "2023-06-01");
        h.setRequestProperty("anthropic-beta", "server-side-fallback-2026-07-01");
        try (OutputStream out = h.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = h.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 401) throw new Exception("O Claude não aceitou a chave. Confira se colou a chave inteira (começa com sk-ant-).");
        if (cod == 400 && resp.contains("credit")) throw new Exception("A conta do Claude está sem crédito. Ponha crédito no site da Anthropic.");
        if (cod == 429 || cod == 404 || cod == 400 || cod == 529 || cod >= 500) throw new Passageiro(cod, mensagem(resp));
        if (cod >= 400) throw new Exception("O Claude respondeu com erro " + cod + ": " + mensagem(resp));
        JSONObject r = new JSONObject(resp);
        if ("refusal".equals(r.optString("stop_reason"))) throw new Exception("O Claude não quis responder a esse pedido.");
        JSONArray cont = r.optJSONArray("content");
        StringBuilder sb = new StringBuilder();
        if (cont != null) for (int i = 0; i < cont.length(); i++) {
            JSONObject b = cont.optJSONObject(i);
            if (b != null && "text".equals(b.optString("type"))) sb.append(b.optString("text"));
        }
        String t = sb.toString().replace("*", "").replace("#", "").trim();
        if (t.isEmpty()) throw new Exception("O Claude respondeu vazio. Tente de novo.");
        return t;
    }

    /** Lista de modelos que a chave do Groq pode usar (para escolher). */
    static List<String> modelosDoGroq(Context c) throws Exception { return modelosDe(c, "groq"); }

    /** Lista de modelos que a chave pode usar (Groq, GPT ou Grok), para escolher. */
    static List<String> modelosDe(Context c, String s) throws Exception {
        HttpURLConnection h = abrir(s.equals("openai") ? OPENAI : s.equals("grok") ? GROK : GROQ, chaveDe(c, s), "models");
        int cod = h.getResponseCode();
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        if (cod >= 400) throw new Exception("O " + nome(s) + " respondeu com erro " + cod + ": " + mensagem(resp));
        List<String> r = new java.util.ArrayList<>();
        JSONArray d = new JSONObject(resp).optJSONArray("data");
        if (d != null) for (int i = 0; i < d.length(); i++) { JSONObject o = d.optJSONObject(i); if (o != null && o.optBoolean("active", true)) r.add(o.optString("id")); }
        java.util.Collections.sort(r);
        return r;
    }

    // ---------------------------------------------------------------- Transcrever áudio

    /**
     * Transcreve um áudio (mensagem de voz do WhatsApp, gravação...). Com a chave do Groq: Whisper (rápido, até 25 MB).
     * Só com a do Gemini: o Gemini ouve o áudio (até uns 15 MB).
     */
    static String transcrever(Context c, Uri u, String mime) throws Exception {
        byte[] b;
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            if (in == null) throw new Exception("não consegui abrir o áudio.");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); if (o.size() > 25 << 20) throw new Exception("o áudio é grande demais (até 25 MB)."); }
            b = o.toByteArray();
        }
        if (mime == null || mime.isEmpty() || mime.equals("audio/*")) mime = "audio/ogg";
        List<String> fila = ordem(c, "audio");
        if (fila.isEmpty()) throw new Exception("Falta uma chave do Gemini, do Groq ou da OpenAI para ouvir áudio. " + CAMINHO_CHAVES + ".");
        Exception primeiro = null;
        for (String s : fila) {
            try {
                if (s.equals("groq")) return whisper(GROQ, chaveGroq(c), GROQ_OUVIR, "Groq", b, mime);
                if (s.equals("openai")) return whisper(OPENAI, chaveDe(c, "openai"), OPENAI_OUVIR, "GPT", b, mime);
                if (b.length > 15 << 20) throw new Exception("o áudio é grande demais para o Gemini (até 15 MB). Com a chave do Groq vai até 25 MB.");
                List<Object> p = new java.util.ArrayList<>();
                p.add(new Dado(mime, b));
                p.add("Transcreva este áudio palavra por palavra, em português do Brasil se for em português. Só a transcrição, sem comentar.");
                return gemini(c, p, "Você transcreve áudios para uma pessoa cega. Sem markdown.");
            } catch (Exception e) {
                if (primeiro == null) primeiro = e;
                if ("Sem internet.".equals(e.getMessage())) break;
            }
        }
        throw primeiro;
    }

    private static String whisper(String base, String chave, String modelo, String nome, byte[] audio, String mime) throws Exception {
        String limite = "----lancador" + System.nanoTime();
        HttpURLConnection h = abrir(base, chave, "audio/transcriptions");
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + limite);
        String ext = mime.contains("mpeg") ? "mp3" : mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") ? "m4a" : mime.contains("wav") ? "wav" : mime.contains("webm") ? "webm" : mime.contains("flac") ? "flac" : "ogg";
        try (OutputStream out = h.getOutputStream()) {
            String[][] campos = {{"model", modelo}, {"language", "pt"}, {"response_format", "json"}};
            for (String[] f : campos) out.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio." + ext + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(audio);
            out.write(("\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        int cod;
        try { cod = h.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 401) throw new Exception("O " + nome + " não aceitou a chave.");
        if (cod >= 400) throw new Exception("O " + nome + " não transcreveu (erro " + cod + "): " + mensagem(resp));
        String t = new JSONObject(resp).optString("text", "").trim();
        return t.isEmpty() ? "Não ouvi fala neste áudio." : t;
    }

    private static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    private static String mensagem(String resposta) {
        try {
            JSONObject e = new JSONObject(resposta).optJSONObject("error");
            if (e != null) return e.optString("message", resposta);
        } catch (Exception ignorado) { /* não é JSON */ }
        return resposta.length() > 300 ? resposta.substring(0, 300) : resposta;
    }
}
