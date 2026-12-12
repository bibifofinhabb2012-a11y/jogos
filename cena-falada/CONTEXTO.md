# Linear Video (pasta `cena-falada`) — contexto
- **O que faz:** gravador e editor de vídeo acessível; estúdio de áudio (cortar, reduzir ruído, tirar silêncios, normalizar, volume) guardando em Música.
- **Tecnologia:** interface em `web/index.html`; Java com CameraX, Media3 Transformer e ML Kit (`br.cenafalada.app`). Windows em `pc/` (Electron + C++ + softcam).
- **Integra com:** nada de outros apps; atualiza-se por `downloads/cena-falada.json` e `novidades.txt`.
- **Arquivos principais:** `app/src/main/java/br/cenafalada/app/MainActivity.java`, `Gravador.java`, `Exportador.java`, `EstudioAudio.java`, `Audio.java`, `Efeitos.java`; `web/index.html`.
- **Fluxos:** `cena-falada-apk.yml` (item `cena-falada-apk`), `cena-falada-pc.yml`. Nome do app mudou; pasta, pacote e fluxo seguem antigos.
- **Detalhe:** `ANOTACOES.md`. O Android SDK pode ser instalado na sessão para compilar aqui.

## Estado Atual
Versão 3.2 (estúdio de áudio).

## Próximo Passo
(a preencher)
