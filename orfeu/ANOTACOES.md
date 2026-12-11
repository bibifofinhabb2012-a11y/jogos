# Orfeu (vozes no aparelho, clonagem e ajustes no estilo do Eloquence)

## Resumo (memória rápida)
- **O que é:** app de vozes (Android e Windows): motores que rodam no aparelho, clonagem instantânea (Pocket, ZipVoice, Phonon pela Gradium), desenhar vozes misturando, ajustes no estilo do Eloquence, estúdio para a voz refinada e mecanismo de voz do Android para o TalkBack.
- **Tecnologia:** página em `orfeu/web/` (a mesma no Android e no Windows); Java em `orfeu/app/`. PC em `orfeu/pc/` (Electron, sherpa-onnx-node, Phonon via koffi).
- **Versão atual:** 0.6. APK no fluxo `orfeu-apk.yml` (`orfeu-apk`), assinado por `VOZ_FRASE` (`downloads/orfeu.apk`); PC no fluxo `orfeu-pc.yml` (release `orfeu-pc`, `downloads/orfeu-pc.json`).
- **Convenções entre apps:** `../CONVENCOES.md`.

Pedido da pessoa (dez/2026): um app que clone vozes e crie vozes, que rode no Android (Poco X7 Pro) e possa ser treinado no computador (Ryzen 5 2600, 16 GB, RX 580 8 GB), com ajustes como os do Eloquence (tom, velocidade, respiração, tamanho da cabeça). Todas as bibliotecas de clonagem instantânea, e a opção de pagar para treinar uma voz refinada. Android e Windows.

## Estrutura

- `web/`: a página (index.html, orfeu.js, estilo.css, frases.txt). A mesma no Android (assets) e no Windows (Electron). A página pede tudo por `Orfeu.pedir(id, ação, json)` e recebe em `orfeuVolta(id, ok, dado)`; eventos em `orfeuEvento(tipo, dado)` (baixar, amostra, erro).
- `app/` (Android, Java puro, pacote `br.orfeu.app`):
  - `OrfeuTts`: mecanismo de voz do Android (TextToSpeechService). TalkBack usa a voz principal; voz principal para inglês à parte. Velocidade e tom do TalkBack somam aos ajustes.
  - `Motores`: carrega um motor por vez (sherpa-onnx ou Phonon), gera por frase (callback) e aplica `Efeitos`.
  - `Efeitos`: os ajustes no estilo do Eloquence, por TD-PSOLA em Java puro: velocidade, tom (semitons), tamanho da cabeça (estica/encolhe cada ciclo: formantes), variação do tom (escala o f0 em torno da média, em log), respiração (ruído agudo por grão), aspereza (jitter e shimmer), pausas (silenceScale do sherpa), volume. Tom por autocorrelação em ~11 kHz. Testado aqui com a saída do Supertonic: +5 semitons deu x1,341, -5 deu x0,756, velocidade 1,6 e 0,7 certas sem mudar o tom, cabeça mexe o timbre sem mexer o tom; ~150 ms para 9 s de fala (no PC daqui).
  - `Catalogo`: motores baixáveis. sherpa-onnx (releases `tts-models` do GitHub): Supertonic 3 (31 línguas, português direto do texto, 10 vozes F1-F5 M1-M5), Piper pt_BR (faber, cadu, jeff, edresson), Kokoro 1.0 int8 (Dora 42, Alex 43, Santa 44), Pocket TTS (clona sem internet, inglês), ZipVoice (clona, zh/en, precisa do texto da amostra e do `vocos_24khz.onnx`). Phonon (Hugging Face `gradium/phonon-31m-en` público; `phonon-40m-pt` e `-multilingual` fechados: pedem o código do Hugging Face da pessoa).
  - `Baixar`: serviço com notificação; `.tar.bz2` aberto com commons-compress; pronto quando existe `.pronto` na pasta `files/modelos/<id>/`.
  - `Phonon`: a libptts_ffi.so pelo JNA (feito a partir do `android/PhononTTS.kt` deles). A .so é compilada no fluxo (Rust + cargo-ndk + NDK do runner) no commit fixo `PHONON_COMMIT`; se não compilar, o APK sai sem o Phonon e a página avisa.
  - `Gradium`: clonar (POST /voices/, espera `embeddings/<uid>/default` ficar `found`, baixa `blob?as_safetensors=1`), listar e baixar vozes da conta (desenhadas no Gradium Studio). Os arquivos ficam em `files/phonon-vozes/` e são copiados para `voices/` de cada Phonon ao carregar.
  - `Mistura`: desenhar voz. Supertonic: acrescenta a mistura no fim do `voice.bin` (cabeçalho de 6 int64; testado aqui: 11 falantes, sid 10 fala). Kokoro: o motor confere o número de vozes e FECHA o app se mudar, então a mistura ocupa as vagas 45 a 53 (vozes chinesas).
  - `Treino`: estúdio de gravação (frases de `web/frases.txt` + as da pessoa), conferência (curta, estourada, barulho), pacote LJSpeech (wavs/ + metadata.csv) para treinar.
  - `Audio`: WAV, gravar (24 kHz), abrir qualquer áudio (MediaCodec: Opus do WhatsApp, MP3, M4A), preparar amostra (tira silêncio, normaliza, até 30 s).
  - `Dicionario`: trocas de pronúncia antes de falar.
- Fonemas: o sherpa-onnx 2.0 tirou o espeak-ng de dentro. Piper, Kokoro e ZipVoice recebem fonemas do `piper-phonemize` (JitPack, `com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1`), como o app de exemplo deles. O Supertonic e o Pocket leem o texto direto.

## Cards de voz do Phonon (0.2)

- O "card" que as pessoas trocam é o `.safetensors` do Gradium Studio ("Download for Phonon"), o mesmo que o app Phonon do iPhone importa. Serve em todos os modelos do Phonon (o `ptts` acha a voz pelo nome do arquivo em `voices/`).
- Android: `VozPhonon.java` confere (8 bytes com o tamanho do cabeçalho + `{`), grava em `files/phonon-vozes/c_<nome>_<x>.safetensors` e cria a voz (`card: true`) no primeiro Phonon baixado (40m pt, multilíngue, 31m; sem nenhum, o 40m pt). Chega pelo Compartilhar (`application/octet-stream`; o WhatsApp manda assim), pelo Abrir com (VIEW) e pelo botão (ação `importarVoz`). Um áudio continua indo para Clonar; um arquivo que não é áudio e parece safetensors vira voz.
- Windows: `importarVoz` no `main.js` com a janela de escolher arquivo.
- A página recebe o evento `voz` e abre Ajustar com a voz nova.

## Orfeu completo (0.3): motores dentro do app (Windows: todos; Android: só o Phonon)

- `ferramentas/juntar-modelos.js <saída>` baixa todos os motores do catálogo (`pc/catalogo.js`) já abertos em `<saída>/<id>/`, com `.pronto`, e escreve `<saída>/indice.json` (lista de arquivos de cada motor). Um motor que falha só fica de fora (aviso no fluxo). `SO=id1,id2` limita, para testar.
- Os Phonon 40m (português e multilíngue) só entram com o segredo `HF_TOKEN` do repositório (código de leitura de uma conta do Hugging Face que aceitou os termos do `gradium/phonon-40m-*`). Sem ele, o completo sai sem os dois, e o app continua baixando-os com o código da pessoa.
- Android: a pessoa não quis o APK grande com tudo; quer só o Phonon dentro. O fluxo monta o APK normal (vai para `downloads/orfeu.apk`) e depois o "Orfeu com Phonon" com `SO=phonon40pt,phonon40multi,phonon31` e `-PorfeuModelos=<pasta que contém modelos/>` (assets). Ele passa de 100 MB e não cabe no git: vai para a release `orfeu-apk` (`orfeu-phonon.apk`). Na primeira abertura, `MainActivity.prepararEmbutidos` põe na fila do `Baixar` cada motor embutido ainda não preparado (uma vez por motor, guardado em `embutidos` nas preferências); o `Baixar` copia dos assets pelo `indice.json` em vez de baixar. Ocupa duas vezes (APK + cópia), mas os motores precisam de caminhos de arquivo de verdade (espeak, Phonon). `ignoreAssetsPattern` foi mudado para não perder arquivos que começam com ponto ou sublinhado.
- Windows: o fluxo monta o instalador normal (pasta `modelos/` vazia) e depois o `Orfeu-completo-instalar.exe` com `modelos/` cheia (extraResources). O programa usa `resources/modelos/<id>` direto, sem copiar (`modeloPasta`): se a pessoa baixar o mesmo motor, a cópia dela em `userData` vale primeiro. O embutido não pode ser apagado (`fixo`). Na primeira abertura, cria as vozes prontas de cada motor embutido uma vez (`embutidos` nas preferências).
- Na tela Baixar vozes: "Já vem com o Orfeu" (Windows), "Já vem no app: é só preparar" e o botão Preparar (Android).

## Atualização automática (0.4)

- A página decide (web/orfeu.js, "atualização automática"): ao abrir, `atualizacaoAcabou` (avisa a versão nova e as novidades uma vez) e, 5 s depois, `atualizacaoVerificar`. As respostas chegam pelo evento `atualizacao` (`verificada`, `progresso`, `baixada`, `resultado`). Versão nova: baixa sozinha no Windows sempre e no Android no Wi-Fi ou se tiver menos de 40 MB; instala sozinha quando dá (Windows; Android 12+ depois que o próprio Orfeu instalou uma vez). Senão, cartão "Atualização" no Início. Botão "Procurar atualização" em Mais.
- Android: `Atualizar.java` é a mesma classe do Atendente/Lançador (PackageInstaller, sha256, mesma assinatura). Lê `downloads/orfeu.json`; o Orfeu com Phonon (tem `assets/modelos/indice.json`) usa `apkPhonon`, `tamanhoPhonon` e `sha256Phonon` do mesmo json, que o fluxo escreve a partir do APK com Phonon da release `orfeu-apk`.
- Windows: `main.js` lê `downloads/orfeu-pc.json` (versionCode = número da compilação = fim da versão 0.4.N; rodando do código nunca atualiza), baixa o instalador pequeno com `baixar.js`, confere o sha256, passa os motores de `resources/modelos` para a pasta de dados (para o instalador não apagar) e roda o instalador com `/S --force-run`, fechando o Orfeu.

## Pacotes de vozes e cópia de segurança (0.6, só Android por enquanto)

- `Pacote.java`: arquivo `.orfeu` (zip) com `orfeu.json` (`formato: orfeu-vozes`, `versao: 1`, `completo`, `vozes` com `arquivo`, e na cópia `dicionario`, `padrao`, `padraoEn`), `cards/` (Phonon: clonadas pela Gradium e cards recebidos, de `phonon-vozes/`), `amostras/` (Pocket e ZipVoice) e `misturas/` (o vetor da voz desenhada: `Mistura.extrair`/`inserir`; 1 byte de tipo, 1 = Kokoro, que ocupa uma vaga 45 a 53, 2 = Supertonic, que vai para o fim do voice.bin). Vozes prontas vão só com nome e ajustes. Chaves nunca vão.
- Receber: botão "Trazer vozes (card ou pacote)" ou Compartilhar/abrir com (SEND e VIEW de octet-stream e zip; reconhece pelo nome `.orfeu` ou pelo começo `PK`). `Pacote.abrir` abre em `cache/pacote-recebido/` e devolve a lista; a tela "Vozes recebidas" deixa escolher; `Pacote.trazer` pula ids que já existem, renomeia card com o mesmo nome e outro conteúdo, junta o dicionário sem repetir palavras e, na cópia, põe a voz principal se não houver.
- "Compartilhar esta voz": card do Phonon vai como `.safetensors` com o nome da voz (abre no Phonon do iPhone); as outras, num pacote de uma voz.
- Windows: ainda não (a pessoa quer acertar no celular antes). Os botões não aparecem lá.

## Direção do app
O Orfeu é só mecanismo de voz (talvez vire "Gerenciador de vozes Orfeu"). Funções que não são de voz vão para apps separados: a figurinha com som saiu do Orfeu (commit 1889151 tem o código) e vai virar o Criador de figurinhas acessível.

## Compilar

- Fluxo `orfeu-apk.yml` (item `orfeu-apk`): baixa o `sherpa-onnx-<versão>.aar` para `app/libs/`, compila o Phonon, assina com `VOZ_FRASE`, põe `downloads/orfeu.apk` e `downloads/orfeu.json`.
- Aqui na sessão: o JitPack, o dl.google.com e o Hugging Face são bloqueados; o código Java foi conferido com javac (android-all.jar + jars do Gradle + stubs de FileProvider e piper-phonemize). Os motores do sherpa foram testados aqui pelo pacote Python `sherpa-onnx` 2.0.4 (Supertonic em português e Pocket clonando funcionaram; Piper e Kokoro precisam dos fonemas).

## Windows (`pc/`)

- Electron 33. A mesma página (`web/` copiada para `pc/web` no fluxo). `preload.js` faz o `window.Orfeu` (contextIsolation desligado, só página local), toca o som na janela (Web Audio), grava o microfone (24 kHz) e abre qualquer áudio (decodeAudioData); `main.js` tem as mesmas ações do MainActivity; `motor.js` roda numa thread (worker) com o sherpa-onnx-node 2.0.4 e o Phonon; `efeitos.js` é o Efeitos.java em JS; `catalogo.js` é o Catalogo.java.
- Dados em `%APPDATA%/Orfeu` (prefs.json, vozes.json, modelos/, phonon-vozes/, clones/, amostras/, treino/).
- O Electron proíbe "external buffers": o `generate` do sherpa vai com `enableExternalBuffer: false`.
- Downloads em `pc/baixar.js` (sem Electron): `fetch` com conferência do tamanho e retomada (Range), 4 tentativas. O `.tar.bz2` abre com o `tar.exe` do Windows (System32, tem bzip2); se falhar, em JS (unbzip2-stream + tar). Na 0.1 e 0.2, no Windows da pessoa, deu "crc32 do not match" no Supertonic e "I'm a monkey..." (mensagem de dado corrompido do unbzip2-stream) no Kokoro. Causa achada aqui: dentro do programa Electron, o `fetch` reaproveita a memória de cada pedaço enquanto a gravação ainda espera, e o arquivo saía do mesmo tamanho mas com trechos trocados. Correção: copiar cada pedaço (`Buffer.from`) antes de gravar. Reproduzido e conferido aqui com o Electron numa tela virtual (falhava sempre; depois, 3 de 3 certos). Cada motor baixa ao mesmo tempo (sem fila). O fluxo roda `pc/teste-baixar.js` num Windows de verdade: baixa o Piper Edresson e o Phonon 31m, abre e faz o Phonon falar.
- Phonon: `ptts_ffi.dll` compilada no fluxo (cargo, `-p ptts-ffi`) e chamada pelo koffi. Fonemas: `piper_phonemize_exe.exe` da release 2023.11.14-4 do piper-phonemize (com o espeak-ng-data), um processo por língua que fica aberto; o programa junta as frases numa lista só, então o Orfeu manda uma frase por linha.
- Fluxo `orfeu-pc.yml` (item `orfeu-windows`), release `orfeu-pc`, `downloads/orfeu-pc.json`.
- Testado aqui no Linux com o Electron numa tela virtual (Playwright): estado, catálogo, vozes, ouvir, misturar Supertonic, estúdio, dicionário.
- Treino: o guia (`web/como-treinar.txt`) vai dentro do pacote exportado. A RX 580 não serve para treinar o Piper (o ROCm atual não aceita a gfx803); placa alugada ou NVIDIA.

## Ideias combinadas para as próximas versões

- Windows: voz para o NVDA (complemento que chama o Orfeu), trazer a voz treinada (.onnx + .onnx.json, gerar tokens.txt), conversor de voz (RVC) com DirectML na RX 580, atualização sozinha pelo `downloads/orfeu-pc.json`.
- Conversor de voz (RVC) no celular: qualquer voz vira a voz clonada.
- Voz refinada: treinar Piper a partir do pt_BR faber medium com o pacote do estúdio; a voz volta como motor `vits` (o Orfeu já sabe usar).
- Mais estilos por voz (calma, animada), comparação A/B, livros e documentos para áudio, autorização gravada de quem empresta a voz.
- Ficar na lista de Apps que complementam o Lançador.
