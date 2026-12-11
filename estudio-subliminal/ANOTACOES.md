# Estúdio Subliminal: anotações do projeto

## Resumo (memória rápida)
- **O que é:** app Android para criar áudios subliminais: afirmações viram voz (TTS do Android), misturadas com música, natureza, frequências, batidas binaurais, tons isocrônicos e ruídos, num arquivo só.
- **Tecnologia:** fonte em `estudio-subliminal/web/`, lida direto como assets; controles HTML nativos com rótulo e região `#status`.
- **Versão atual:** 1.2.1. APK no fluxo `estudio-subliminal-apk.yml` (`estudio-subliminal-apk`).
- **Convenções entre apps:** `../CONVENCOES.md`.

App Android para criar áudios subliminais: afirmações digitadas viram voz (TextToSpeech do Android), misturadas com música enviada, natureza, frequências, batidas binaurais, tons isocrônicos e ruídos, e gravadas num arquivo só. Quem usa é cega e usa TalkBack: tudo é controle HTML nativo, com rótulo, e cada ação é anunciada na região `#status`.

## Onde está cada coisa

- `web/index.html`: a interface inteira (telas, formulários das camadas, armazenamento, prévia, exportação). Fonte da verdade.
- `web/motor.js`: o motor de mixagem, sem nada de tela. Gera amostra por amostra, em blocos, sempre do início ao fim: o mesmo motor toca a prévia (ScriptProcessor) e grava a exportação. Roda no Node para testes (`module.exports` no fim).
- O app lê `web/` direto como assets (`sourceSets` em `app/build.gradle`): não há cópia a fazer.
- `app/src/main/java/br/estudiosubliminal/app/`:
  - `MainActivity.java`: WebView servida em `https://estudio.local/` (interceptada, nada sai para a rede) para a página ter origem própria e poder usar IndexedDB; seletor de arquivo de áudio; botão voltar (`voltarAndroid`); não pausa a WebView durante a exportação.
  - `Ponte.java`: o objeto `window.Android`.
  - `Fala.java`: TextToSpeech. `sintetizar(id, texto, voz, vel, tom)` gera WAV com `synthesizeToFile` e responde por `window.vozPronta(id, base64)` ou `window.vozErro(id, motivo)`. `vozes()` lista as vozes instaladas. `falar()` testa a voz em voz alta.
  - `Gemini.java`: voz neural do Gemini pela API Interactions (`POST https://generativelanguage.googleapis.com/v1beta/interactions`, chave no cabeçalho `x-goog-api-key`, modelo `gemini-3.8-flash-tts` ou `gemini-3.8-flash-lite-tts`, `response_format` WAV 24 kHz mono, `generation_config.speech_config: [{voice}]`, estilo em `annotations: [{type: speech_metadata, style}]`, que não é lido em voz alta). Procura o áudio em `steps[].content[]` do tipo audio; aceita também o formato antigo `candidates[].content.parts[].inlineData`. Erro 429 vira `LIMITE:segundos:` e a página espera e tenta de novo (até 5 vezes; espera maior que 5 minutos é tratada como cota do dia).
  - `Exportador.java`: recebe PCM 16 bits estéreo intercalado em base64 (blocos de 2 s), codifica em M4A (AAC 192 kbps, MediaCodec + MediaMuxer) ou WAV, e publica em `Música/Subliminais` (MediaStore no Android 10+, pasta pública com permissão no 9 e anteriores). Depois abre no reprodutor ou compartilha.

## Dados

- Projetos em `localStorage['estudio.projetos']`: `{id, nome, duracaoMin (número ou 'musica'), fadeEntrada, fadeSaida, volumeGeral, afirmacoes (texto, uma por linha), camadas: [...]}`.
- Camadas: `{id, tipo, ativa, vol (porcentagem 0 a 100, de 5 em 5), ...}`. O ganho é quadrático (`ganhoPct`: 50% ≈ −12 dB, 25% ≈ −24 dB). Volume geral em `volGeral` (0 a 150). Projetos da 1.0 (em dB, campo `volume`) são convertidos ao abrir.
- O Motor aplica o volume de cada camada a cada bloco, lendo a camada ao vivo (`projeto.origem`), com rampa dentro do bloco: mexer no controle durante a prévia muda o som na hora.
- Camada de músicas: `arquivos: [{id, nome, dur}]` tocados em sequência, com `transicao` em segundos (cruzamento de mesma potência) e `repetir` para voltar ao primeiro. Duração "igual à música" = a lista mais longa sem repetir.
- Voz: `fonte` 'android' ou 'gemini' (`vozGemini`, `estiloGemini` em inglês, `sotaque` acrescenta "Brazilian Portuguese accent"). Chave e modelo do Gemini em `localStorage['estudio.gemini']`, só no celular. Tipos e campos padrão em `TIPOS`; os formulários saem de `CAMPOS` (tipos de campo: sel, vol, num, bool, predef, voz, arquivo).
- IndexedDB `estudio`: loja `arquivos` (música enviada, `{nome, blob}`) e `vozes` (WAV de cada frase, chave `voz|velocidade|tom|frase`). As vozes já geradas não são pedidas de novo.

## Camadas do motor

- `conversa` (desde a 1.2): duas vozes, cada uma com fonte, voz, velocidade e altura próprias (campos com A e B no fim do nome; `falante(c, 'A')` monta o objeto igual ao da camada de voz, e as gravações ficam no mesmo cache). Falas em `falasA` e respostas em `falasB`, uma por linha, pareadas pela ordem. O motor intercala: fala da primeira voz, `pausaResposta`, resposta da segunda, `pausaPar`, e repete o ciclo. `lados`: separado (primeira à esquerda), invertido ou centro. Os recursos chegam como `vozes[id] = {a: [...], b: [...]}`. Campo novo de formulário: `texto` (textarea).
- `voz`: frases normalizadas por volume médio, aparadas, opcionalmente invertidas, aceleradas (reamostragem com filtro) e, no modo silencioso, passadas por passa-baixa de 3 kHz e moduladas numa portadora de 18,5 kHz (banda lateral dupla, 15,5 a 21,5 kHz). Cópias sobrepostas defasadas por fração do ciclo, espalhadas no estéreo.
- `arquivo`: lista de músicas decodificadas (decodeAudioData, reamostradas para 44,1 kHz), uma depois da outra, com transição; um arquivo só em laço tem emenda mínima de 50 ms.
- `tom`, `binaural` (base no ouvido esquerdo, base + diferença no direito), `isocronico` (pulso de meio ciclo com rampas suaves).
- `ruido`: branco, rosa (Paul Kellet), marrom.
- `natureza`: chuva, mar, riacho, vento, fogueira, todos sintetizados (filtros, ruídos, derivas lentas e eventos curtos). São aproximações; se ela quiser gravações de verdade, dá para buscar no Freesound pelo fluxo já existente e embutir.
- Mistura com fade de entrada e saída quadráticos e limitador suave acima de 0,8.

## Publicar

1. Mude `web/`. Teste no Chromium com um `window.Android` de mentira (voz falsa devolvendo WAV, exportador contando bytes).
2. Suba `versionCode` e `versionName` em `app/build.gradle` (última: versionCode 4, versão 1.2.1).
3. Push. Desde a 1.2 o próprio fluxo põe o APK em `downloads/estudio-subliminal.apk` e faz o commit (a sessão do Claude não consegue baixar artefatos do Actions). Mande o link direto `https://github.com/bibifofinhabb2012-a11y/jogos/raw/<branch>/downloads/estudio-subliminal.apk`. O fluxo `.github/workflows/estudio-subliminal-apk.yml` compila; o APK fica no item `estudio-subliminal-apk`.
4. Desde a 1.2.1 a assinatura é fixa, derivada do segredo `VOZ_FRASE` (`ferramentas/chave_assinatura.py`, sal `estudio-subliminal-assinatura-1`, alias `estudio`), como no Ânima e no Linear Video: as versões novas instalam por cima e os projetos ficam. A impressão do certificado sai em `chave.txt` no log e no artefato; anote-a aqui e passe a conferir no fluxo, como os outros apps. Quem tinha a 1.2 ou anterior (chave de depuração) precisa desinstalar uma última vez.

## Limites conhecidos

- Música muito longa (mais de uns 30 minutos) é decodificada inteira na memória e pode estourar em celular fraco.
- A exportação roda na página: a tela fica ligada durante a gravação; trocar de app pode deixar mais lento.
- O AAC do Android corta parte dos agudos acima de uns 16 kHz: modo silencioso só em WAV (a tela já avisa e escolhe WAV).

## Ideias para depois

- Gravar as afirmações com a própria voz pelo microfone.
- Reprodutor dentro do app que toque com a tela apagada (serviço em primeiro plano), com timer para dormir.
- Gravações reais de natureza (Freesound) no lugar das sintetizadas, ou ao lado delas.
- Converter as afirmações entre primeira pessoa e segunda pessoa.
- Escolher o motor de voz do Android dentro do app (para usar o SherpaTTS, vozes neurais Piper sem internet, sem mudar o motor do TalkBack).
- ElevenLabs como terceira fonte de voz.
- Gemini em lote: várias frases num pedido só, separadas por pausas e cortadas pelo silêncio, para gastar menos da cota grátis.
- Exportar e importar projetos como texto, para não perder ao reinstalar.
