# Linear Video (pasta `cena-falada`) — contexto
- **O que faz:** gravador e editor de vídeo acessível; estúdio de áudio (cortar, reduzir ruído, tirar silêncios, normalizar, volume) guardando em Música.
- **Tecnologia:** interface em `web/index.html`; Java com CameraX, Media3 Transformer e ML Kit (`br.cenafalada.app`). Windows em `pc/` (Electron + C++ + softcam).
- **Integra com:** nada de outros apps; atualiza-se por `downloads/cena-falada.json` e `novidades.txt`.
- **Arquivos principais:** `app/src/main/java/br/cenafalada/app/MainActivity.java`, `Gravador.java`, `Exportador.java`, `EstudioAudio.java`, `Audio.java`, `Efeitos.java`; `web/index.html`.
- **Fluxos:** `cena-falada-apk.yml` (item `cena-falada-apk`), `cena-falada-pc.yml`. Nome do app mudou; pasta, pacote e fluxo seguem antigos.
- **Detalhe:** `ANOTACOES.md`. O Android SDK pode ser instalado na sessão para compilar aqui.

## Estado Atual
Versão 3.3: estúdio de áudio (3.2) + tela de teste "Teste: cursor de áudio" (Mais, no início), protótipo com `<input type="range">` ligado a `A.tocarAudio`/`A.pularAudio`, para testar se arrastar o cursor com áudio tocando (TalkBack) dá precisão suficiente para editar no celular — ideia: timeline de mídia por cursor+ações, pensando em como tratar fotos/vídeos num projeto (cortar, colar, mesclar) de um jeito mais intuitivo que o atual. Plano completo em `ANOTACOES.md`, "Ideias para depois".

## Próximo Passo
Testar a tela de teste no Poco X7 Pro (TalkBack) e ver se o arrasto com áudio ficou preciso. Se sim, desenhar o cursor "pegar como se pegasse na mão" (ações personalizadas + drag-and-drop acessível) para fotos/vídeos dentro de um clipe/projeto. Se não, pensar o fluxo de edição fina só para o PC (`pc/`) e deixar o celular para ações grosseiras.
