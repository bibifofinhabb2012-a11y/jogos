# Anotações

## Resumo
Serviço de acessibilidade que só registra o app escolhido. Senha nunca entra (nem na captura, onde o campo é coberto de preto). Banco, pagamento e teclado são recusados. O PC fala com ele por um provider que só o adb alcança.

## Protocolo do PC
`adb shell content read --uri 'content://br.argus.app.pc/<comando>?p=<base64url UTF-8>'`. Resposta: `OK` ou `ERRO <motivo>`, linhas, `FIM`.
- `estado`: `ligado=`, `teste=`, `versao=`. Se o serviço acabou de ser ligado, espera até 4 s por ele.
- `tela`: `app=<pacote>` e `<n> TAB <tipo> TAB <texto lido e estado> TAB <sim|nao>`. Sem rótulo sai como `(sem rótulo)`.
- `tocar`, `segurar` (número), `escrever` (troca o texto todo do campo com foco), `rolar` (`frente` ou `tras`), `voltar`, `inicio`, `recentes`, `notificacoes`.
- `comecar` (pacote): pode trazer uma linha `aviso=` se o app não apareceu; o teste vale mesmo assim. `marcar` (nota opcional), `terminar` e `ultimo` (`pasta=`; `ultimo` sem relatório responde só `OK` e `FIM`).
- Prazo no PC: use 40 s; o Argus desiste em 30 s.
- Serviço: `br.argus.app/br.argus.app.OlhoService`. Notificação pelo PC: `pm grant br.argus.app android.permission.POST_NOTIFICATIONS`.

## Decisões
- Tela nova: menos de 60 por cento em comum com todas as anteriores, sem contar números. Acima disso é mudança da mesma tela. Até 80 mudanças por tela e 600 mil letras no total.
- A partir do Android 14 a captura é só da janela do app; antes, da tela inteira.
- Alvo pequeno: ignora links e o que está encostado na borda de uma lista que rola.
- `isAccessibilityTool` não é declarado: telas que os apps marcam como sensíveis continuam escondidas do Argus.
- Rascunho em `parcial.txt`: se o Argus for encerrado no meio, o relatório sai com aviso ao ligar de novo.
- Avisos falados saem por evento de anúncio; toast do Argus em segundo plano o Android pode barrar.
- Android abaixo do 10: grava na pasta do próprio app, porque Download exigiria permissão.

## Limites conhecidos
- Banco é reconhecido por pacote e nome; site de banco aberto no navegador não é reconhecido.
- O que se digita em campo comum aparece no relatório; só senha fica de fora.
- Fala feita pelo próprio app em voz (TTS ou som) não é vista, só anúncio e texto da tela.
