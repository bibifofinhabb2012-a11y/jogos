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

    static File arquivo(Context c) { return new File(c.getFilesDir(), "modelo-local.task"); }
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
        IA.prefs(c).edit().putString("ia_local_nome", nome == null ? "" : nome).apply();
    }

    static void apagar(Context c) { fechar(); arquivo(c).delete(); IA.prefs(c).edit().remove("ia_local_nome").apply(); }

    /** Teste rápido. */
    static String testar(Context c) throws Exception {
        List<Object> p = new java.util.ArrayList<>();
        p.add("Diga olá em uma frase curta.");
        long t0 = System.currentTimeMillis();
        String r = perguntar(c, p, "Responda em português do Brasil.");
        return r + " (" + (System.currentTimeMillis() - t0) / 1000 + " segundos)";
    }
}
