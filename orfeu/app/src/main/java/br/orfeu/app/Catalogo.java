package br.orfeu.app;

import java.util.ArrayList;
import java.util.List;

/**
 * Os motores de voz que o Orfeu sabe baixar e usar. Cada um vira uma ou mais vozes.
 * Tudo roda no celular depois de baixado; só o Phonon pede a internet para clonar (Gradium).
 */
final class Catalogo {
    static final String SHERPA = "https://github.com/k2-fsa/sherpa-onnx/releases/download/";
    static final String HF = "https://huggingface.co/";

    /** Um motor (modelo) baixável. */
    static final class Modelo {
        final String id, nome, motor, descricao;
        /** pacote .tar.bz2 do sherpa-onnx (pasta de dentro = pasta), ou arquivos soltos do Hugging Face. */
        String pacote, pasta, repoHf;
        String[] arquivosHf;
        boolean precisaToken, clona, precisaTextoDaAmostra, fonemas;
        String extra; // arquivo a mais (vocoder do ZipVoice)
        int mb;
        /** Vozes prontas do modelo: nome e número (sid) ou nome do Phonon. */
        final List<String[]> vozes = new ArrayList<>();
        String lingua = "pt-br";

        Modelo(String id, String nome, String motor, String descricao) { this.id = id; this.nome = nome; this.motor = motor; this.descricao = descricao; }
        Modelo voz(String nome, String sid) { vozes.add(new String[]{nome, sid}); return this; }
    }

    static final List<Modelo> TODOS = new ArrayList<>();

    static {
        Modelo m;
        m = new Modelo("supertonic3", "Supertonic 3", "supertonic",
                "10 vozes, 31 línguas, português direto do texto. Rápido e natural. Bom para começar.");
        m.pacote = SHERPA + "tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2";
        m.pasta = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"; m.mb = 140; m.lingua = "pt";
        String[] st = {"Feminina 1", "Feminina 2", "Feminina 3", "Feminina 4", "Feminina 5", "Masculina 1", "Masculina 2", "Masculina 3", "Masculina 4", "Masculina 5"};
        for (int k = 0; k < st.length; k++) m.voz("Supertonic " + st[k], String.valueOf(k));
        TODOS.add(m);

        for (String[] p : new String[][]{{"faber", "medium", "Faber, masculina"}, {"cadu", "medium", "Cadu, masculina"}, {"jeff", "medium", "Jeff, masculina"}, {"edresson", "low", "Edresson, masculina, leve"}}) {
            m = new Modelo("piper-" + p[0], "Piper " + p[2], "vits",
                    "Voz Piper do Brasil. Leve e rápida, ótima para o TalkBack. É o tipo de voz que dá para treinar com a sua voz.");
            m.pasta = "vits-piper-pt_BR-" + p[0] + "-" + p[1];
            m.pacote = SHERPA + "tts-models/" + m.pasta + ".tar.bz2";
            m.mb = p[1].equals("low") ? 30 : 65; m.fonemas = true;
            m.voz("Piper " + p[2].split(",")[0], "0");
            TODOS.add(m);
        }

        m = new Modelo("kokoro", "Kokoro 1.0", "kokoro",
                "Voz muito natural. Tem Dora (feminina), Alex e Santa (masculinas) em português, e dá para misturar vozes.");
        m.pasta = "kokoro-int8-multi-lang-v1_0";
        m.pacote = SHERPA + "tts-models/" + m.pasta + ".tar.bz2";
        m.mb = 180; m.fonemas = true;
        m.voz("Kokoro Dora", "42").voz("Kokoro Alex", "43").voz("Kokoro Santa", "44");
        TODOS.add(m);

        m = new Modelo("pocket", "Pocket TTS (clona sem internet)", "pocket",
                "Clona uma voz com poucos segundos de áudio, sem internet. Foi treinado em inglês: em português sai com sotaque.");
        m.pasta = "sherpa-onnx-pocket-tts-int8-2026-01-26";
        m.pacote = SHERPA + "tts-models/" + m.pasta + ".tar.bz2";
        m.mb = 195; m.clona = true; m.lingua = "en";
        TODOS.add(m);

        m = new Modelo("zipvoice", "ZipVoice (clona sem internet)", "zipvoice",
                "Clona com poucos segundos de áudio e o texto do que foi falado. Treinado em chinês e inglês.");
        m.pasta = "sherpa-onnx-zipvoice-distill-int8-zh-en-emilia";
        m.pacote = SHERPA + "tts-models/" + m.pasta + ".tar.bz2";
        m.extra = SHERPA + "vocoder-models/vocos_24khz.onnx";
        m.mb = 130; m.clona = true; m.precisaTextoDaAmostra = true; m.fonemas = true; m.lingua = "en";
        TODOS.add(m);

        String[] arqs = {"config.json", "tokenizer.json", "model.q8.gguf", "default-voice.safetensors"};
        m = new Modelo("phonon31", "Phonon 31m (inglês)", "phonon",
                "O modelo do app Phonon do iPhone. Pequeno e muito rápido. Este é só em inglês e não pede conta.");
        m.repoHf = "gradium/phonon-31m-en"; m.arquivosHf = arqs; m.mb = 40; m.lingua = "en"; m.clona = true;
        m.voz("Phonon padrão (inglês)", "default");
        TODOS.add(m);

        m = new Modelo("phonon40pt", "Phonon 40m português", "phonon",
                "Phonon em português, com clonagem pela Gradium (10 segundos de áudio). Pede o código de acesso do Hugging Face, de graça.");
        m.repoHf = "gradium/phonon-40m-pt"; m.arquivosHf = arqs; m.mb = 50; m.precisaToken = true; m.lingua = "pt"; m.clona = true;
        m.voz("Phonon português", "default");
        TODOS.add(m);

        m = new Modelo("phonon40multi", "Phonon 40m multilíngue", "phonon",
                "Phonon com português, inglês, espanhol, francês e alemão num modelo só. Pede o código do Hugging Face.");
        m.repoHf = "gradium/phonon-40m-multilingual"; m.arquivosHf = arqs; m.mb = 55; m.precisaToken = true; m.lingua = "pt"; m.clona = true;
        m.voz("Phonon multilíngue", "default");
        TODOS.add(m);
    }

    static Modelo achar(String id) {
        for (Modelo m : TODOS) if (m.id.equals(id)) return m;
        return null;
    }

    private Catalogo() {}
}
