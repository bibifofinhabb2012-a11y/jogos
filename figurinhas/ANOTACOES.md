# Figurinhas Acessíveis (nome provisório)

## Resumo (memória rápida)
- **O que é:** app Android para criar figurinhas do WhatsApp com descrição para leitor de tela no texto de acessibilidade (foto, GIF, figurinha, quadro ou trecho de vídeo), com pacotes e recebidas descritas; IA com Gemini ou Groq.
- **Tecnologia:** fonte em `figurinhas/web/`, lida direto como assets; pacote `br.figurinhas.app`. App à parte do Orfeu; está em Mais apps do Lançador.
- **Versão atual:** 0.1. APK no fluxo `figurinhas-apk.yml` (`figurinhas-apk`), assinado por `VOZ_FRASE` (`downloads/figurinhas.apk`).
- **Convenções entre apps:** `../CONVENCOES.md`.

App Android separado (pacote `br.figurinhas.app`) para criar figurinhas do WhatsApp com descrição para leitor de tela. A pessoa pediu que fosse um app à parte do Orfeu (que é só mecanismo de voz). Faz parte da "marca" de apps acessíveis; está em Mais apps do Lançador.

## Ideia central

- A descrição NÃO é escrita na imagem: vai no `sticker_accessibility_text` da API oficial de figurinhas de terceiros do WhatsApp. O WhatsApp já fala "figurinha", então a descrição não começa com isso.
- Texto que já está na imagem entra na descrição depois de "Escrito:". Texto que a pessoa escreve na figurinha (opcional) é desenhado e também entra na descrição (`Pacotes.acessivel`).
- Limites do WhatsApp: 125 letras (parada), 255 (animada); 512x512 WebP; parada até 100 KB, animada até 500 KB e 10 s, quadro de pelo menos 8 ms; bandeja PNG 96x96 até 50 KB; 3 a 30 figurinhas por pacote, todas paradas ou todas animadas; 1 a 3 emojis.
- Som nas figurinhas: fica para depois (está no caderno).

## Estrutura

- `web/` é a página (lida direto como assets): `index.html`, `figurinhas.js`, `estilo.css`. Ponte `window.Fig.pedir(id, ação, json)` → `figVolta(id, ok, dado)`; avisos em `figEvento(tipo, dado)`; voltar chama `figVoltar()`.
- Java em `app/src/main/java/br/figurinhas/app/`:
  - `MainActivity`: WebView e ponte; escolher (galeria, câmera, vídeo), compartilhado (SEND e SEND_MULTIPLE, fila), adicionar ao WhatsApp (`com.whatsapp.intent.action.ENABLE_STICKER_PACK`, resultado com `validation_error`), consulta se o pacote já está lá (`sticker_whitelist_check`), pasta das recebidas (SAF, abre em `Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers`).
  - `Rascunho`: a figurinha sendo feita em `cache/rascunho` (tipos parada, animada, importada = WebP animada pronta mantida como está). GIF pelo `Movie` (100 ms por quadro); vídeo pelo `MediaMetadataRetriever` (quadros e trechos a 8 quadros por segundo).
  - `WebP`: comprime até caber; a animada é montada à mão (RIFF/VP8X/ANIM/ANMF) a partir dos quadros comprimidos pelo Android.
  - `Desenho`: enquadrar (inteira ou preencher) e escrever texto branco com contorno preto.
  - `Pacotes`: `files/pacotes/<id>/` com `pacote.json`, `<fig>.webp`, a fonte de cada figurinha (pasta `<fig>/`, para poder mudar depois) e `bandeja.png`. `versao` sobe a cada mudança (`image_data_version`), e o WhatsApp atualiza o pacote sozinho.
  - `Provedor`: o ContentProvider que o WhatsApp lê (autoridade `br.figurinhas.app.figurinhas`, `readPermission="com.whatsapp.sticker.READ"`).
  - `IA`: Gemini ou Groq (chave detectada pelo começo: `AIza` ou `gsk_`); descreve com resposta JSON {descricao, texto_na_imagem, emojis}.
  - `Atualizar`: atualização automática pelo `downloads/figurinhas.json` (igual ao Orfeu).
- APK no fluxo `figurinhas-apk.yml` (item `figurinhas-apk`), assinado pela frase `VOZ_FRASE` (`ferramentas/chave_assinatura.py`, a mesma chave do Orfeu); link direto em `downloads/figurinhas.apk`.

## Para conferir no aparelho (0.1)

- Se o TalkBack lê a descrição dentro do WhatsApp (o WhatsApp lê `sticker_accessibility_text` desde 2023, mas a pessoa ainda não confirmou).
- Se a descrição vai junto quando a figurinha é encaminhada ou mandada para quem não tem o pacote.
- Se a pasta "WhatsApp Stickers" abre direto na escolha de pasta do HyperOS.

## Novidades

### 0.1
Primeira versão: criar de foto, GIF, figurinha, quadro ou trecho de vídeo; compartilhar para o app (várias em fila); descrição pela IA; escrever na figurinha; emojis; pacotes; adicionar ao WhatsApp; recebidas descritas pela IA e trazidas para um pacote.
