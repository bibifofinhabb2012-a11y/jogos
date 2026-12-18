# Linear Video (pasta `cena-falada`) — contexto
- **O que faz:** gravador e editor de vídeo acessível; estúdio de áudio (cortar, reduzir ruído, tirar silêncios, normalizar, volume) guardando em Música.
- **Tecnologia:** interface em `web/index.html`; Java com CameraX, Media3 Transformer e ML Kit (`br.cenafalada.app`). Windows em `pc/` (Electron + C++ + softcam).
- **Integra com:** nada de outros apps; atualiza-se por `downloads/cena-falada.json` e `novidades.txt`.
- **Arquivos principais:** `app/src/main/java/br/cenafalada/app/MainActivity.java`, `Gravador.java`, `Exportador.java`, `EstudioAudio.java`, `Audio.java`, `Efeitos.java`; `web/index.html`.
- **Fluxos:** `cena-falada-apk.yml` (item `cena-falada-apk`), `cena-falada-pc.yml`. Nome do app mudou; pasta, pacote e fluxo seguem antigos.
- **Detalhe:** `ANOTACOES.md`. O Android SDK pode ser instalado na sessão para compilar aqui.

## Estado Atual
Versão 3.3 testada no Poco X7 Pro (TalkBack): o cursor em HTML (`<input type="range">`, tela "Teste: cursor de áudio") não ficou preciso — toque explora proporcional à posição, não ajusta por passo fixo, e às vezes nem tocava o áudio (bug separado na ponte `A.tocarAudio`, não investigado ainda). Por isso, 3.4 criou um segundo protótipo 100% nativo (`TelaCursorNativo.java`, sem WebView): `SeekBar` com passo configurável (1s/5s, botão "Passo"), anúncio curto a cada passo (fala só o valor novo, não repete "controle deslizante" — override de `performAccessibilityAction` na `SeekBar`, não testado ainda em TalkBack de verdade), botões "Voltar"/"Avançar" com passo igual ao da barra e botão pra esconder/mostrar esses botões. Entrada: botão novo na tela inicial ("Teste: cursor de áudio, versão nativa") chama `A.abrirCursorNativo()` (`Ponte.java`). Botão antigo (versão HTML) continua ali pra comparar. Compilado (debug) e mandado pra ela instalar e testar; nada rodou no aparelho ainda.

## Próximo Passo
Testar a versão nativa no Poco X7 Pro (TalkBack): se o arrasto por passo ficou preciso e o anúncio ficou curto (só o valor, sem repetir "controle deslizante" toda hora). Se sim, desenhar o cursor "pegar como se pegasse na mão" (ações personalizadas + drag-and-drop acessível) pra fotos/vídeos dentro de um clipe/projeto, usando essa `SeekBar` nativa como base. Se o anúncio continuar repetindo o nome do controle, investigar outro jeito de suprimir isso. Separado: investigar por que `A.tocarAudio` não tocou o áudio de 1 minuto no teste HTML (botão mudou pra "Parar" sem som sair).
