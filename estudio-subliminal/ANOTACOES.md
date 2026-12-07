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

- `voz`: frases normalizadas por volume médio, aparadas, opcionalmente invertidas, aceleradas (reamostragem com filtro) e, no modo silencioso, passadas por passa-baixa de 3 kHz e moduladas numa portadora de 18,5 kHz (banda lateral dupla, 15,5 a 21,5 kHz). Cópias sobrepostas defasadas por fração do ciclo, espalhadas no estéreo.
- `arquivo`: lista de músicas decodificadas (decodeAudioData, reamostradas para 44,1 kHz), uma depois da outra, com transição; um arquivo só em laço tem emenda mínima de 50 ms.
- `tom`, `binaural` (base no ouvido esquerdo, base + diferença no direito), `isocronico` (pulso de meio ciclo com rampas suaves).
- `ruido`: branco, rosa (Paul Kellet), marrom.
- `natureza`: chuva, mar, riacho, vento, fogueira, todos sintetizados (filtros, ruídos, derivas lentas e eventos curtos). São aproximações; se ela quiser gravações de verdade, dá para buscar no Freesound pelo fluxo já existente e embutir.
- Mistura com fade de entrada e saída quadráticos e limitador suave acima de 0,8.

## Publicar

1. Mude `web/`. Teste no Chromium com um `window.Android` de mentira (voz falsa devolvendo WAV, exportador contando bytes).
2. Suba `versionCode` e `versionName` em `app/build.gradle` (última: versionCode 2, versão 1.1).
3. Push. Como ela não consegue baixar o artefato do Actions pelo celular, baixe o APK (actions_get download_workflow_run_artifact), ponha em `downloads/estudio-subliminal.apk`, faça push e mande o link direto `https://github.com/bibifofinhabb2012-a11y/jogos/raw/<branch>/downloads/estudio-subliminal.apk`. O fluxo `.github/workflows/estudio-subliminal-apk.yml` compila; o APK fica no item `estudio-subliminal-apk`.
4. Desde a 1.3, assinatura fixa derivada do segredo `VOZ_FRASE` (`ferramentas/chave_assinatura.py`, sal próprio do Estúdio): as versões novas instalam por cima, sem apagar os projetos. Confira `chave.txt` no artefato antes de publicar; a impressão digital tem de ser sempre a mesma. Da 1.2 ou anterior para a 1.3 foi preciso desinstalar uma vez.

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

## Versão de Windows (pasta `pc/`)

- Electron com a mesma página (`web/` é copiada para `pc/web` na compilação e servida em `app://estudio/`, para o IndexedDB ter origem). `preload.js` monta o mesmo objeto `window.Android`, com `plataforma() = 'pc'`; a página usa `noPc` para mudar textos, mostrar a ajuda `.so-pc` e oferecer a voz do NVDA. No Android nada muda (`Android.plataforma` não existe lá).
- `pc/vozes/voz.cpp` (MSVC, C++/WinRT), compilado em 64 bits (`voz.exe`) e 32 bits (`voz32.exe`, só para as vozes SAPI de 32 bits):
  - `listar`: vozes SAPI 5 (tokens) e OneCore (WinRT `SpeechSynthesizer::AllVoices`). Na página, o nome da voz é `onecore|id`, `sapi64|id` ou `sapi32|id`; `exibir` dá o nome de verdade (Maria, Daniel...).
  - `sapi` / `onecore`: fala para WAV. Velocidade e altura da página (0,5 a 3; 0,6 a 1,5) convertidas em `main.js` (`sapiVel`, `sapiTom`) ou passadas direto (OneCore aceita 0,5 a 6 e 0 a 2).
  - `nvda`: usa o `nvdaControllerClient.dll` (LGPL, baixado no fluxo, versão 2025.3, licença junto). Cala o NVDA, liga a captura por programa (`PROCESS_LOOPBACK_MODE_INCLUDE_TARGET_PROCESS_TREE`, pid por `nvdaController_getProcessId` ou pela lista de processos), manda `speakSsml` síncrono (NVDA 2024.1+; sabe quando acaba) ou `speakText` (mais velhos; espera 1,2 s de silêncio). Grava 48 kHz mono, corta o silêncio do começo e do fim. Sem som em 12 s: erro.
  - `m4a`: WAV para AAC 192 kbps com Media Foundation.
- Na página, a voz do NVDA tem a chave `nvda|nvdaVez|frase` (o botão "Gravar as frases de novo" muda `nvdaVez`). Enquanto o NVDA grava, `anunciar` fica segurado (`segurarAvisos`), senão a fala do aviso entraria na gravação; antes, um aviso e 5 s de espera.
- Gemini: o mesmo pedido do `Gemini.java`, refeito no `main.js` com `net.fetch`.
- Arquivo final: `Música\Subliminais` do Windows. `exportarTerminar` devolve uma promessa no PC (a página usa `await`, que no Android não muda nada).
- Fluxo `.github/workflows/estudio-subliminal-pc.yml`, publica sozinho na release `estudio-subliminal-pc` (`EstudioSubliminal-instalar.exe`). Versão = `versionName` do Android + número da compilação.
- Não testado aqui: o wine desta sessão não roda; o `voz.exe` só é compilado e testado no Windows.
- Os projetos do celular e do computador são separados (cada um guarda os seus). Exportar e importar projetos continua nas ideias para depois.

## Versão 1.2 — Várias listas de afirmações

- Camada de voz com `propria: true` usa `c.afirmacoes` (texto, uma por linha); as outras usam `P.afirmacoes`. `frasesDe(p, c)` decide. O motor não mudou (já recebia as vozes por camada em `rec.vozes[c.id]`).
- Adicionar uma camada de voz quando já existe outra: a nova vem com `propria` e texto vazio, vai toda para a direita (a primeira, se estava no centro, vai toda para a esquerda), e a tela volta ao projeto com o foco no campo novo (`#afirmacoes-extras`, um textarea por camada própria). Na tela da camada: caixa "Esta camada tem afirmações próprias" e o mesmo texto.
- Afirmações prontas: com camadas próprias, aparece "Acrescentar em" (`#modelo-destino`).
- APK 1.2 não publicado ainda: a assinatura é de depuração, instalar por cima exige desinstalar e apaga os projetos. Pendente a decisão dela de passar para a assinatura fixa (`VOZ_FRASE`, como o Tarot) e desligar o `allowBackup`.

## Versão 1.3 — Assinatura fixa e sem backup

- Assinatura fixa (veja Publicar). Impressão digital SHA-256: `418b36cada6a06aff30538ba6e768de816fff0a9219f61c74792366ecaa3dad5`.
- `allowBackup="false"`, `fullBackupContent="false"` e `dataExtractionRules` (`res/xml/sem_backup.xml`) excluindo tudo da nuvem e da transferência entre aparelhos: os projetos são material de cliente e ficam só no celular, a pedido dela.
