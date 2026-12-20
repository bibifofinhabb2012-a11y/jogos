# Bugs do Linear Video

Formato: descrição, versão em que apareceu, corrigida em, voltou em. Só entra o que tem evidência; causa não achada fica dita como não achada.

## Corrigidos

- **Cursor em HTML (`<input type="range">`) sem precisão sob TalkBack.** Apareceu na 3.3. Não é bug de código: com o TalkBack ligado o toque na barra é exploração de tela e o arrasto chega como um toque só. Resolvido na 3.4 trocando por `SeekBar` nativa (`TelaCursorNativo.java`) e apagando o protótipo em HTML. Voltou em: não voltou.
- **Botões Voltar/Avançar do cursor nunca apareciam.** Apareceu no primeiro protótipo nativo (3.4). Causa: os dois botões dividiam um mesmo objeto de `LayoutParams` (inválido) com largura 0 e peso, e colapsavam. Corrigida na 3.4 (dois botões inteiros, um embaixo do outro). Voltou em: não voltou.
- **`MediaPlayer` ficava mudo depois de mexer na barra.** Apareceu no protótipo nativo (3.4). Causa provável: um `seekTo` por ponto do arrasto, que o deixava em estado de erro, com `catch` vazio escondendo isso. Corrigida na 3.4 trocando por `ExoPlayer`, pulando só depois de o dedo parar e falando os erros. Voltou em: não voltou.
- **Cursor podia passar do fim do áudio** (duração 0 virava barra apontando pra lugar nenhum). Apareceu na 3.4. Corrigida na 3.4 (máximo é a duração real). Voltou em: não voltou.
- **Fim do áudio e erro do tocador eram calados.** Apareceu na 3.4. Corrigida na 3.4 (agora são falados). Voltou em: não voltou.
- **APK de debug não instalava ("app não instalado").** Assinatura de depuração diferente da chave fixa do app instalado. Corrigida na 3.4 (`applicationIdSuffix '.debug'`, instala como app separado). Voltou em: não voltou.

## Sem causa achada

- **Áudio de 1 minuto "tocou" sem som no teste em HTML** (botão virou "Parar" e nada saiu). Apareceu na 3.3. A causa não foi achada lendo o código (`Audio.tocar` devolvia sucesso depois do `start()`), e pode ter sido a tela errada aberta no teste. Na 3.4 o mesmo áudio tocou nas cinco telas reais que usam `A.tocarAudio` (diagnóstico 3.4, itens 1 a 5). Tratar como não reproduzido, não como resolvido.

## Abertos

- **4.0, áudio do YouTube não toca e o pedaço marcado não encaixa.** Relato do Poco. Causa não confirmada; hipótese principal: m4a DASH gravado sem refazer o container (`BaixarYoutube.java`). Conserto escrito em 20/12/2026 (`refazerM4a`), não testado em aparelho. Ver `ANOTACOES.md`, "Linear 4.1", bugs B1 a B4.
- **4.0, interface cheia demais e música separada das faixas.** Decisão de projeto, plano em "Linear 4.1".

- Nenhum com problema confirmado. Pendentes de teste (diagnóstico 3.4, itens 11 a 18): redução de ruído, tirar silêncios, normalizar, volume acima de 100, fades, áudio longo, outros formatos de entrada.
