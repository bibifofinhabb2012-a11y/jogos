# Linear Video (pasta `cena-falada`) — contexto
- **O que faz:** gravador e editor de vídeo acessível; estúdio de áudio (cortar, reduzir ruído, tirar silêncios, normalizar, volume) guardando em Música.
- **Tecnologia:** interface em `web/index.html`; Java com CameraX, Media3 Transformer e ML Kit (`br.cenafalada.app`). Windows em `pc/` (Electron + C++ + softcam).
- **Integra com:** nada de outros apps; atualiza-se por `downloads/cena-falada.json` e `novidades.txt`.
- **Arquivos principais:** `app/src/main/java/br/cenafalada/app/MainActivity.java`, `Gravador.java`, `Exportador.java`, `EstudioAudio.java`, `Audio.java`, `Efeitos.java`; `web/index.html`.
- **Fluxos:** `cena-falada-apk.yml` (item `cena-falada-apk`), `cena-falada-pc.yml`. Nome do app mudou; pasta, pacote e fluxo seguem antigos.
- **Detalhe:** `ANOTACOES.md`. O Android SDK pode ser instalado na sessão para compilar aqui.

## Estado Atual
Versão 3.4: o cursor nativo funciona no Poco X7 Pro (TalkBack), confirmado no aparelho. `TelaCursorNativo.java` (tela própria, sem WebView, aberta por `A.abrirCursorNativo()` na `Ponte.java`; o botão da versão HTML continua ao lado pra comparar): `SeekBar` nativa com passo de 1s ou 5s, botões "Voltar"/"Avançar" como caminho principal, pedacinho de áudio tocado a cada passo quando está parado ("Ouvir ao mover", desligável), esconder/mostrar os botões, e "Diagnóstico do tocador" que fala estado, posição e duração. O cursor em HTML (`<input type="range">`) ficou para trás: sob TalkBack o toque na barra é exploração, não ajuste, então arrastar nunca dá precisão — decidido que edição por cursor é nativa.

## Próximo Passo
Desenhar o menu de ações no ponto do cursor (cortar aqui, colar, inserir foto/vídeo, mesclar com o próximo) por ações personalizadas do TalkBack na própria `SeekBar`, que é o que a tela nativa destravou, e depois levar esse cursor pra dentro de clipe/projeto de verdade (hoje é só áudio solto, protótipo). Separado: investigar por que `A.tocarAudio` não tocou o áudio de 1 minuto no teste HTML (botão mudou pra "Parar" sem som sair).
