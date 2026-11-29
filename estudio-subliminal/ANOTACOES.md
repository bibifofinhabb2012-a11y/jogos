# Estúdio Subliminal: anotações do projeto

App Android para criar áudios subliminais: afirmações digitadas viram voz (TextToSpeech do Android), misturadas com música enviada, natureza, frequências, batidas binaurais, tons isocrônicos e ruídos, e gravadas num arquivo só. Quem usa é cega e usa TalkBack: tudo é controle HTML nativo, com rótulo, e cada ação é anunciada na região `#status`.

## Onde está cada coisa

- `web/index.html`: a interface inteira (telas, formulários das camadas, armazenamento, prévia, exportação). Fonte da verdade.
- `web/motor.js`: o motor de mixagem, sem nada de tela. Gera amostra por amostra, em blocos, sempre do início ao fim: o mesmo motor toca a prévia (ScriptProcessor) e grava a exportação. Roda no Node para testes (`module.exports` no fim).
- O app lê `web/` direto como assets (`sourceSets` em `app/build.gradle`): não há cópia a fazer.
- `app/src/main/java/br/estudiosubliminal/app/`:
  - `MainActivity.java`: WebView servida em `https://estudio.local/` (interceptada, nada sai para a rede) para a página ter origem própria e poder usar IndexedDB; seletor de arquivo de áudio; botão voltar (`voltarAndroid`); não pausa a WebView durante a exportação.
  - `Ponte.java`: o objeto `window.Android`.
  - `Fala.java`: TextToSpeech. `sintetizar(id, texto, voz, vel, tom)` gera WAV com `synthesizeToFile` e responde por `window.vozPronta(id, base64)` ou `window.vozErro(id, motivo)`. `vozes()` lista as vozes instaladas. `falar()` testa a voz em voz alta.
  - `Exportador.java`: recebe PCM 16 bits estéreo intercalado em base64 (blocos de 2 s), codifica em M4A (AAC 192 kbps, MediaCodec + MediaMuxer) ou WAV, e publica em `Música/Subliminais` (MediaStore no Android 10+, pasta pública com permissão no 9 e anteriores). Depois abre no reprodutor ou compartilha.

## Dados

- Projetos em `localStorage['estudio.projetos']`: `{id, nome, duracaoMin (número ou 'musica'), fadeEntrada, fadeSaida, volumeGeral, afirmacoes (texto, uma por linha), camadas: [...]}`.
- Camadas: `{id, tipo, ativa, volume (dB), ...}`. Tipos e campos padrão em `TIPOS`; os formulários saem de `CAMPOS` (tipos de campo: sel, vol, num, bool, predef, voz, arquivo).
- IndexedDB `estudio`: loja `arquivos` (música enviada, `{nome, blob}`) e `vozes` (WAV de cada frase, chave `voz|velocidade|tom|frase`). As vozes já geradas não são pedidas de novo.

## Camadas do motor

- `voz`: frases normalizadas por volume médio, aparadas, opcionalmente invertidas, aceleradas (reamostragem com filtro) e, no modo silencioso, passadas por passa-baixa de 3 kHz e moduladas numa portadora de 18,5 kHz (banda lateral dupla, 15,5 a 21,5 kHz). Cópias sobrepostas defasadas por fração do ciclo, espalhadas no estéreo.
- `arquivo`: música decodificada (decodeAudioData, reamostrada para 44,1 kHz), em laço com emenda de 50 ms.
- `tom`, `binaural` (base no ouvido esquerdo, base + diferença no direito), `isocronico` (pulso de meio ciclo com rampas suaves).
- `ruido`: branco, rosa (Paul Kellet), marrom.
- `natureza`: chuva, mar, riacho, vento, fogueira, todos sintetizados (filtros, ruídos, derivas lentas e eventos curtos). São aproximações; se ela quiser gravações de verdade, dá para buscar no Freesound pelo fluxo já existente e embutir.
- Mistura com fade de entrada e saída quadráticos e limitador suave acima de 0,8.

## Publicar

1. Mude `web/`. Teste no Chromium com um `window.Android` de mentira (voz falsa devolvendo WAV, exportador contando bytes).
2. Suba `versionCode` e `versionName` em `app/build.gradle` (última: versionCode 1, versão 1.0).
3. Push. O fluxo `.github/workflows/estudio-subliminal-apk.yml` compila; o APK fica no item `estudio-subliminal-apk`.
4. Mesma limitação do Meu Bebê: chave de depuração nova a cada compilação, então para atualizar é preciso desinstalar antes. Os projetos ficam no app e se perdem ao desinstalar; os áudios já gravados em Música/Subliminais ficam.

## Limites conhecidos

- Música muito longa (mais de uns 30 minutos) é decodificada inteira na memória e pode estourar em celular fraco.
- A exportação roda na página: a tela fica ligada durante a gravação; trocar de app pode deixar mais lento.
- O AAC do Android corta parte dos agudos acima de uns 16 kHz: modo silencioso só em WAV (a tela já avisa e escolhe WAV).

## Ideias para depois

- Gravar as afirmações com a própria voz pelo microfone.
- Reprodutor dentro do app que toque com a tela apagada (serviço em primeiro plano), com timer para dormir.
- Gravações reais de natureza (Freesound) no lugar das sintetizadas, ou ao lado delas.
- Converter as afirmações entre primeira pessoa e segunda pessoa.
- Exportar e importar projetos como texto, para não perder ao reinstalar.
