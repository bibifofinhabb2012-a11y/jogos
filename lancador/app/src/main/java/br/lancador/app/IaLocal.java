package br.lancador.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import java.io.File;
import java.util.List;

/**
 * IA local (1.5): um modelo pequeno (Gemma, Qwen...) rodando no próprio celular, sem internet, pelo MediaPipe
 * LLM Inference. A pessoa escolhe o arquivo .task do modelo (baixado do Hugging Face, por exemplo
 * litert-community). Só texto: imagens e áudios continuam indo para o Gemini ou o Groq.
 * Uso (pref "ia_local"): "nunca", "sem_internet" (padrão quando tem modelo) ou "sempre" (tudo de texto fica no celular).
 * Chamado por reflexão, para o Lançador funcionar mesmo se a biblioteca faltar.
 */
final class IaLocal {
    private IaLocal() {}

    private static Object llm;
    private static String carregado = "";

    static File arquivo(Context c) {
        // 1.8: o modelo baixado pelo próprio Lançador fica na pasta do app no armazenamento (cabe vários GB)
        String p = IA.prefs(c).getString("ia_local_caminho", "");
        if (!p.isEmpty() && new File(p).exists()) return new File(p);
        return new File(c.getFilesDir(), "modelo-local.task");
    }

    // ---------------------------------------------------------------- Baixar o modelo (1.8)

    /** Modelos para baixar: {nome falado, repositório no Hugging Face}. Os arquivos são achados na hora, pelo site. */
    static final String[][] CATALOGO = {
            {"Qwen 2.5 de 1,5 bilhão: o melhor em português, uns 1,6 gigabyte", "litert-community/Qwen2.5-1.5B-Instruct"},
            {"Qwen 2.5 de meio bilhão: mais rápido e mais simples, uns 600 megabytes", "litert-community/Qwen2.5-0.5B-Instruct"},
            {"Gemma 3 de 1 bilhão, do Google: uns 550 megabytes. Precisa aceitar a licença no site do Hugging Face e de um token", "litert-community/Gemma3-1B-IT"},
    };

    static String tokenHf(Context c) { return IA.prefs(c).getString("hf_token", "").trim(); }

    /** O melhor .task do repositório para o celular: {nome, tamanho}. Prefere contexto de 4096, depois 2048, depois o menor. */
    static Object[] escolherArquivo(Context c, String repo) throws Exception {
        java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https://huggingface.co/api/models/" + repo + "/tree/main").openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        if (!tokenHf(c).isEmpty()) h.setRequestProperty("Authorization", "Bearer " + tokenHf(c));
        int cod = h.getResponseCode();
        if (cod == 401 || cod == 403) throw new Exception("este modelo pede conta no Hugging Face: aceite a licença na página dele e ponha o seu token aqui.");
        if (cod >= 400) throw new Exception("o Hugging Face respondeu erro " + cod + ".");
        StringBuilder sb = new StringBuilder();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(h.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
            String l; while ((l = r.readLine()) != null) sb.append(l);
        }
        org.json.JSONArray a = new org.json.JSONArray(sb.toString());
        Object[] melhor = null;
        int notaMelhor = -1;
        for (int k = 0; k < a.length(); k++) {
            org.json.JSONObject o = a.getJSONObject(k);
            String nome = o.optString("path");
            String min = nome.toLowerCase(java.util.Locale.ROOT);
            if (!min.endsWith(".task") || min.contains("web")) continue;
            long tam = o.optLong("size");
            org.json.JSONObject lfs = o.optJSONObject("lfs");
            if (lfs != null && lfs.optLong("size") > 0) tam = lfs.optLong("size");
            int nota = min.contains("ekv4096") ? 3 : min.contains("ekv2048") ? 2 : 1;
            if (melhor == null || nota > notaMelhor || nota == notaMelhor && tam < (Long) melhor[1]) { melhor = new Object[]{nome, tam}; notaMelhor = nota; }
        }
        if (melhor == null) throw new Exception("não achei um arquivo .task nesse modelo.");
        return melhor;
    }

    private static File pastaModelos(Context c) {
        File f = c.getExternalFilesDir(null);
        return f != null ? f : c.getFilesDir();
    }

    /** Começa a baixar (pelo DownloadManager do Android: continua com o Lançador fechado e mostra o progresso). */
    static void baixar(Context c, String repo, String nome) {
        android.app.DownloadManager dm = (android.app.DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        File destino = new File(pastaModelos(c), "modelo-baixando.task");
        destino.delete();
        android.app.DownloadManager.Request r = new android.app.DownloadManager.Request(android.net.Uri.parse("https://huggingface.co/" + repo + "/resolve/main/" + nome))
                .setTitle("Modelo de IA local").setDescription(nome)
                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(android.net.Uri.fromFile(destino));
        if (!tokenHf(c).isEmpty()) r.addRequestHeader("Authorization", "Bearer " + tokenHf(c));
        long id = dm.enqueue(r);
        IA.prefs(c).edit().putLong("baixando_id", id).putString("baixando_nome", nome).apply();
    }

    static boolean baixando(Context c) { return IA.prefs(c).getLong("baixando_id", -1) >= 0; }

    static void cancelarDownload(Context c) {
        long id = IA.prefs(c).getLong("baixando_id", -1);
        if (id >= 0) try { ((android.app.DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE)).remove(id); } catch (Exception e) { /* nada */ }
        IA.prefs(c).edit().remove("baixando_id").remove("baixando_nome").apply();
        new File(pastaModelos(c), "modelo-baixando.task").delete();
    }

    /** Como está o download. Quando terminou, instala e devolve o aviso; vazio se não tem download. */
    static synchronized String conferirDownload(Context c) {
        long id = IA.prefs(c).getLong("baixando_id", -1);
        if (id < 0) return "";
        android.app.DownloadManager dm = (android.app.DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        try (android.database.Cursor q = dm.query(new android.app.DownloadManager.Query().setFilterById(id))) {
            if (q == null || !q.moveToFirst()) { cancelarDownload(c); return "O download sumiu. Tente de novo."; }
            int st = q.getInt(q.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS));
            long feito = q.getLong(q.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            long total = q.getLong(q.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            if (st == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                fechar();
                File baixado = new File(pastaModelos(c), "modelo-baixando.task");
                File fim = new File(pastaModelos(c), "modelo-local.task");
                if (baixado.length() < 1_000_000) { cancelarDownload(c); return "O download veio vazio. Tente de novo."; }
                fim.delete();
                if (!baixado.renameTo(fim)) { cancelarDownload(c); return "Não consegui guardar o modelo."; }
                new File(c.getFilesDir(), "modelo-local.task").delete();
                String nome = IA.prefs(c).getString("baixando_nome", "");
                IA.prefs(c).edit().putString("ia_local_caminho", fim.getPath()).putString("ia_local_nome", nome).remove("baixando_id").remove("baixando_nome").apply();
                return "Modelo de IA local baixado e instalado. Já funciona sem internet.";
            }
            if (st == android.app.DownloadManager.STATUS_FAILED) {
                int motivo = q.getInt(q.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_REASON));
                cancelarDownload(c);
                return motivo == 401 || motivo == 403 ? "O download foi recusado: este modelo pede a licença aceita no Hugging Face e o token." : "O download falhou (código " + motivo + "). Tente de novo, de preferência no Wi-Fi.";
            }
            String pc = total > 0 ? Math.round(feito * 100.0 / total) + " por cento" : Relatorio.tamanho(feito);
            if (st == android.app.DownloadManager.STATUS_PAUSED) return "Download pausado em " + pc + ": esperando a internet ou o Wi-Fi.";
            if (st == android.app.DownloadManager.STATUS_PENDING) return "Download na fila.";
            return "Baixando o modelo: " + pc + (total > 0 ? " de " + Relatorio.tamanho(total) : "") + ".";
        } catch (Exception e) { return "Não consegui ver o download: " + e.getMessage(); }
    }

    /** O Android avisa que um download terminou. */
    public static class Pronto extends android.content.BroadcastReceiver {
        @Override public void onReceive(Context c, android.content.Intent i) {
            long id = i.getLongExtra(android.app.DownloadManager.EXTRA_DOWNLOAD_ID, -2);
            if (id != IA.prefs(c).getLong("baixando_id", -1)) return;
            PendingResult pr = goAsync();
            new Thread(() -> { String r = conferirDownload(c); if (!r.isEmpty()) Fala.falar(c, r); pr.finish(); }).start();
        }
    }
    static boolean temModelo(Context c) { return arquivo(c).length() > 1_000_000; }
    static String uso(Context c) { return IA.prefs(c).getString("ia_local", "sem_internet"); }

    static boolean semInternet(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return nc == null || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    /** Usar o modelo local para este pedido? Só texto, com modelo, e conforme o uso escolhido. */
    static boolean deveUsar(Context c, List<Object> partes) {
        if (!temModelo(c)) return false;
        for (Object o : partes) if (!(o instanceof String)) return false;
        String u = uso(c);
        if (u.equals("sempre")) return true;
        if (u.equals("sem_internet")) return semInternet(c) || IA.chave(c).isEmpty();
        return false;
    }

    static synchronized String perguntar(Context c, List<Object> partes, String instrucoes) throws Exception {
        StringBuilder t = new StringBuilder();
        for (Object o : partes) t.append(o).append('\n');
        String nome = IA.prefs(c).getString("ia_local_nome", "").toLowerCase();
        String prompt;
        if (nome.contains("qwen")) prompt = "<|im_start|>system\n" + instrucoes + "<|im_end|>\n<|im_start|>user\n" + t + "<|im_end|>\n<|im_start|>assistant\n";
        else if (nome.contains("phi")) prompt = "<|system|>\n" + instrucoes + "<|end|>\n<|user|>\n" + t + "<|end|>\n<|assistant|>\n";
        else if (nome.contains("llama")) prompt = "<|start_header_id|>system<|end_header_id|>\n\n" + instrucoes + "<|eot_id|><|start_header_id|>user<|end_header_id|>\n\n" + t
                + "<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n";
        else prompt = "<start_of_turn>user\n" + instrucoes + "\n\n" + t + "<end_of_turn>\n<start_of_turn>model\n";
        Object m = carregar(c);
        Object r = m.getClass().getMethod("generateResponse", String.class).invoke(m, prompt);
        return r == null ? "" : r.toString().replace("<end_of_turn>", "").replace("<|im_end|>", "").trim();
    }

    private static Object carregar(Context c) throws Exception {
        File f = arquivo(c);
        String chave = f.getPath() + f.length() + f.lastModified();
        if (llm != null && chave.equals(carregado)) return llm;
        fechar();
        try {
            Class<?> k = Class.forName("com.google.mediapipe.tasks.genai.llminference.LlmInference");
            Class<?> ko = Class.forName("com.google.mediapipe.tasks.genai.llminference.LlmInference$LlmInferenceOptions");
            Class<?> kb = Class.forName("com.google.mediapipe.tasks.genai.llminference.LlmInference$LlmInferenceOptions$Builder");
            Object b = ko.getMethod("builder").invoke(null);
            kb.getMethod("setModelPath", String.class).invoke(b, f.getPath());
            try { kb.getMethod("setMaxTokens", int.class).invoke(b, 2048); } catch (NoSuchMethodException e) { /* versão sem isso */ }
            Object op = kb.getMethod("build").invoke(b);
            llm = k.getMethod("createFromOptions", Context.class, ko).invoke(null, c.getApplicationContext(), op);
            carregado = chave;
            return llm;
        } catch (ClassNotFoundException e) {
            throw new Exception("a biblioteca da IA local não veio nesta versão.");
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable x = e.getCause() == null ? e : e.getCause();
            throw new Exception("o modelo local não abriu (" + x.getMessage() + "). Confira se o arquivo é um .task do MediaPipe para celular.");
        }
    }

    static synchronized void fechar() {
        if (llm != null) try { llm.getClass().getMethod("close").invoke(llm); } catch (Exception e) { /* nada */ }
        llm = null;
        carregado = "";
    }

    /** Copia o modelo escolhido para dentro do app (são centenas de MB: fora da linha principal). */
    static void instalar(Context c, android.net.Uri u, String nome) throws Exception {
        fechar();
        File tmp = new File(c.getFilesDir(), "modelo-local.tmp");
        try (java.io.InputStream in = c.getContentResolver().openInputStream(u); java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
            if (in == null) throw new Exception("não consegui abrir o arquivo.");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (tmp.length() < 1_000_000) { tmp.delete(); throw new Exception("o arquivo é pequeno demais para ser um modelo."); }
        File f = arquivo(c);
        f.delete();
        if (!tmp.renameTo(f)) throw new Exception("não consegui guardar o modelo.");
        IA.prefs(c).edit().putString("ia_local_nome", nome == null ? "" : nome).remove("ia_local_caminho").apply();
    }

    static void apagar(Context c) {
        fechar();
        arquivo(c).delete();
        new File(c.getFilesDir(), "modelo-local.task").delete();
        IA.prefs(c).edit().remove("ia_local_nome").remove("ia_local_caminho").apply();
    }

    /** Teste rápido. */
    static String testar(Context c) throws Exception {
        List<Object> p = new java.util.ArrayList<>();
        p.add("Diga olá em uma frase curta.");
        long t0 = System.currentTimeMillis();
        String r = perguntar(c, p, "Responda em português do Brasil.");
        return r + " (" + (System.currentTimeMillis() - t0) / 1000 + " segundos)";
    }
}
