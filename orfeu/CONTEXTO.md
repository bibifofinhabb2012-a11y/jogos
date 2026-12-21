# Orfeu — contexto
- **O que faz:** app de vozes (Android e Windows): motores no aparelho, clonagem instantânea (Pocket, ZipVoice, Phonon/Gradium), desenhar vozes, ajustes no estilo Eloquence, estúdio da voz refinada, mecanismo de voz do Android para o TalkBack.
- **Tecnologia:** página `web/` (a mesma no Android e no Windows) em WebView; Java em `app/` (`br.orfeu.app`); Windows em `pc/` (Electron, sherpa-onnx-node, Phonon por koffi).
- **Integra com:** TalkBack e outros apps pelo mecanismo de voz (`OrfeuTts.java`).
- **Arquivos principais:** `web/index.html`, `web/orfeu.js`, `app/src/main/java/br/orfeu/app/MainActivity.java`, `Motores.java`, `OrfeuTts.java`, `Phonon.java`, `Vozes.java`, `Mistura.java`, `Treino.java`.
- **Fluxos:** `orfeu-apk.yml` (item `orfeu-apk`), `orfeu-pc.yml`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.7.

## Próximo Passo
Cache de fala com pré-geração: plano completo em `PLANO-CACHE.md` (passos 1 a 10; começar pelos passos 1 a 3).
