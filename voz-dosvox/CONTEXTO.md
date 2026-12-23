# Voz do DOSVOX

Mecanismo de voz (TTS) para Android com a voz de difones do DOSVOX, para o TalkBack. Só para uso de quem desenvolve.

Tecnologia: Java nativo, sem bibliotecas. Arquivos em `app/src/main/java/br/vozdosvox/app/`: `Tradutor` (texto para fonemas, porte do dvTradut.pas), `Montador` (difones, porte do dvinter.pas), `Texto` (números, letras, pausas), `Som` (velocidade, tom, som limpo), `Fala`, `Dados` (carrega o zip), `ServicoVoz`, `MainActivity`.

Fluxo: a pessoa carrega um zip com `difones2.dif/.ind` (e opcionais `difones`, `difones3`), `regras.rgr`, `portug.exc`. Vêm de `winvox\som\difones`. NUNCA pôr esses arquivos no repositório (é público). APK com voz embutida (`app/src/main/assets/voz.zip`, fora do git) é montado só na sessão e entregue em mão, nunca em `downloads/`.

`ServicoVoz` é directBootAware e os dados ficam na área protegida do aparelho: tem que falar na tela de senha.

## Estado Atual
- 0.1: motor conferido contra o protótipo em Python (mesmos bytes em 4498 palavras). APK montado na sessão. Nada testado em aparelho.
- 0.2: ajuste de velocidade no app; APK pessoal com voz embutida, assinado com chave de depuração (desinstalar o 0.1 antes). Na main/downloads segue o 0.1.
- 0.3: timbre (70 a 140%) e gravação de voz própria (`Gravar`, `Aparar`; pedaços da faixa 3 em `minha/`). Só APK pessoal.
- Sem atualização automática.

## Próximo Passo
- Teste no Poco: carregar o zip, ouvir, usar com o TalkBack, reiniciar e conferir a tela de senha.
