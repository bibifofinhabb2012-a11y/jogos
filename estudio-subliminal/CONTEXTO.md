# Estúdio Subliminal (pasta `estudio-subliminal`) — contexto
- **O que faz:** cria áudios subliminais: afirmações viram voz (TTS do Android ou voz neural do Gemini) e são misturadas com música enviada, natureza, frequências, binaurais, isocrônicos e ruídos, num arquivo M4A ou WAV em `Música/Subliminais`.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView (`https://estudio.local/`, nada sai para a rede, exceto o Gemini); Java em `app/` (`br.estudiosubliminal.app`). Controles HTML nativos com rótulo e região `#status`.
- **Arquivos principais:** `web/index.html` (interface inteira), `web/motor.js` (mixagem, roda também no Node para teste), `MainActivity`, `Ponte`, `Fala` (TextToSpeech), `Gemini`, `Exportador` (AAC/WAV) em `app/src/main/java/br/estudiosubliminal/app/`.
- **Dados:** projetos em `localStorage['estudio.projetos']`; música e vozes geradas em IndexedDB `estudio`; chave do Gemini só no celular (`estudio.gemini`).
- **Fluxo:** `estudio-subliminal-apk.yml` (item `estudio-subliminal-apk`), `downloads/estudio-subliminal.apk`, o próprio fluxo commita o APK. Versão em `app/build.gradle`.
- **Assinatura fixa** pelo segredo `VOZ_FRASE` (`ferramentas/chave_assinatura.py`, alias `estudio`): versões novas instalam por cima e os projetos ficam. Confira a impressão do certificado (`chave.txt`) como nos outros apps.
- **Limites:** música com mais de uns 30 min pode estourar a memória; AAC corta agudos acima de ~16 kHz (modo silencioso só em WAV).
- **Detalhe:** `ANOTACOES.md` (resumo no começo, depois seções); leia só a seção da tarefa.

## Estado Atual
Versão 1.2.1 (versionCode 4): camada de conversa com duas vozes, voz Gemini, assinatura fixa. Não consta teste no aparelho neste arquivo; ver `ANOTACOES.md`.

## Próximo Passo
Ideias registradas em `ANOTACOES.md`, "Ideias para depois" (gravar a própria voz, reprodutor com timer para dormir, natureza gravada, exportar e importar projetos).
