#!/bin/bash
# Baixa o APK de referência (Editor de áudio e vídeo, Coisas de Cego, v0.08) e confere o hash.
# Uso: bash cena-falada/referencia/baixar-apk-editor.sh [pasta de destino]
# Não guardamos o APK no repositório: ele é de terceiros e não declara licença (o repo é público).
set -e
DEST="${1:-/tmp/apk-editor}"
URL="https://github.com/coisasdecego9-alt/editor-audio-video/releases/download/v0.08/editor-audio-video.apk"
SHA="55222fb327c8f057186a38f52c3cb6918d28715e88039a6d14ff163be9b60ed2"
mkdir -p "$DEST"
curl -sL -o "$DEST/editor-audio-video.apk" "$URL"
GOT=$(sha256sum "$DEST/editor-audio-video.apk" | cut -d' ' -f1)
if [ "$GOT" = "$SHA" ]; then echo "ok: $DEST/editor-audio-video.apk (hash confere)"; else echo "ATENÇÃO: hash diferente ($GOT). O arquivo mudou ou o download falhou."; exit 1; fi
