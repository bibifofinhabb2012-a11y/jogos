# Linear Video (pasta `cena-falada`) — contexto
- **O que faz:** gravador e editor de vídeo acessível; estúdio de áudio (cortar, reduzir ruído, tirar silêncios, normalizar, volume) guardando em Música.
- **Tecnologia:** interface em `web/index.html`; Java com CameraX, Media3 Transformer e ML Kit (`br.cenafalada.app`). Windows em `pc/` (Electron + C++ + softcam).
- **Integra com:** nada de outros apps; atualiza-se por `downloads/cena-falada.json` e `novidades.txt`.
- **Arquivos principais:** `app/src/main/java/br/cenafalada/app/MainActivity.java`, `Gravador.java`, `Exportador.java`, `EstudioAudio.java`, `Audio.java`, `Efeitos.java`; `web/index.html`.
- **Fluxos:** `cena-falada-apk.yml` (item `cena-falada-apk`), `cena-falada-pc.yml`. Nome do app mudou; pasta, pacote e fluxo seguem antigos.
- **Detalhe:** `ANOTACOES.md`. O Android SDK pode ser instalado na sessão para compilar aqui.

## Estado Atual
Versão 3.4: o cursor nativo funciona no Poco X7 Pro (TalkBack), confirmado no aparelho. `TelaCursorNativo.java` (tela própria, sem WebView, aberta por `A.abrirCursorNativo()` na `Ponte.java`; o botão da versão HTML continua ao lado pra comparar): `SeekBar` nativa com passo de 1s ou 5s, botões "Voltar"/"Avançar" como caminho principal, pedacinho de áudio tocado a cada passo quando está parado ("Ouvir ao mover", desligável), esconder/mostrar os botões, e "Diagnóstico do tocador" que fala estado, posição e duração. O cursor em HTML (`<input type="range">`) ficou para trás: sob TalkBack o toque na barra é exploração, não ajuste, então arrastar nunca dá precisão — decidido que edição por cursor é nativa.

Também na 3.4: menu de ações no ponto do cursor, por três caminhos (botão "Ações no cursor", toque longo na barra e o menu de ações do TalkBack, por ações personalizadas da `SeekBar`), com "Ouvir daqui" e dois cortes de verdade pelo `EstudioAudio.processar`. O protótipo em HTML foi apagado do `web/index.html` (tela, JS e botão), já que a decisão ficou pelo nativo e manter os dois deixava testar o errado sem perceber. Menu e cortes compilados, não testados em aparelho.

## Próximo Passo
Testar o menu de ações e os dois cortes no Poco X7 Pro — é a primeira vez que o pipeline de codec do `EstudioAudio` roda em aparelho (o próprio arquivo avisa que nunca foi testado), então o corte é o que mais pode falhar. Depois, levar o cursor pra dentro de clipe/projeto de verdade; o caro ali é que o projeto todo vive no JS da WebView, então precisa passar dados pra tela nativa e devolver o resultado. Separado: investigar por que `A.tocarAudio` não tocou o áudio de 1 minuto (o método também é usado pelo "Ouvir" do estúdio de áudio, então conferir se reproduz fora do protótipo que saiu).
