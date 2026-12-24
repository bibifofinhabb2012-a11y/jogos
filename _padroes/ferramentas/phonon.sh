#!/bin/bash
# Testa cartões de voz do Phonon neste computador. Na 1a vez da sessão monta o Phonon (1 a 2 min).
# uso: bash _padroes/ferramentas/phonon.sh <saida> <cartao.safetensors>... [--tom 1.0] [--semente N] [--temperatura X] [--texto "..."]
# Gera <saida>/<nome do cartão>.wav. --tom é o mesmo controle "Tom" do Kendra (0.5 a 2.0).
set -e
raiz="$(cd "$(dirname "$0")/../.." && pwd)"
c="${PHONON_CACHE:-$HOME/.cache/phonon}"
commit=c1a88c1a00ca6c8ab4bbf9fd103c179a60d1748b   # o mesmo dos fluxos do Orfeu e da Ágata
if [ ! -f "$c/lib/libptts_ffi.so" ]; then
  mkdir -p "$c/lib"
  [ -d "$c/fonte" ] || git clone -q https://github.com/gradium-ai/xn-ptts.git "$c/fonte"
  git -C "$c/fonte" checkout -q "$commit"
  cargo build -q --release --locked -p ptts-ffi --manifest-path "$c/fonte/Cargo.toml"
  cp "$c/fonte/target/release/libptts_ffi.so" "$c/lib/"
  rm -rf "$c/fonte/target"
fi
if [ ! -f "$c/assets/model/model.q8.gguf" ]; then
  cat "$raiz"/referencias/vozes-coisas-de-cego/apk/*.apk.parte* > "$c/modelo.apk"
  unzip -oq "$c/modelo.apk" 'assets/model/*' -d "$c"
  rm "$c/modelo.apk"
fi
exec python3 -I "$raiz/_padroes/ferramentas/phonon.py" "$c" "$@"
