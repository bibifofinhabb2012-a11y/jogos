#!/bin/bash
# Compila o motor para Windows 64 bits e monta o pacote: montar.sh <pasta-de-saida>
set -e
raiz="$(cd "$(dirname "$0")/.." && pwd)"
saida="$(mkdir -p "${1:?uso: montar.sh <pasta-de-saida>}" && cd "$1" && pwd)"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/addon" "$tmp/pacote/espeak"
cp -r "$raiz/klatt/synthDrivers" "$raiz/klatt/manifest.ini" "$raiz/COPYING.txt" "$tmp/addon/"
find "$tmp/addon" -name __pycache__ -prune -exec rm -rf {} +
(cd "$raiz/klatt/src" && x86_64-w64-mingw32-g++ -std=gnu++14 -shared -O2 -static -s -w -fpermissive \
	speechPlayer.cpp speechWaveGenerator.cpp frame.cpp speechPlayer.def -lwinmm \
	-o "$tmp/addon/synthDrivers/faisca/speechPlayer.dll")
(cd "$tmp/addon" && zip -qr "$tmp/pacote/faisca.nvda-addon" .)
cp "$raiz"/espeak/* "$tmp/pacote/espeak/"
cp "$raiz"/instalador/* "$raiz/COPYING.txt" "$tmp/pacote/"
rm -f "$saida/faisca-voz.zip"
(cd "$tmp/pacote" && zip -qr "$saida/faisca-voz.zip" .)
echo "$saida/faisca-voz.zip"
mkdir "$tmp/copia"
cp "$raiz/ferramentas/copia_voz.py" "$raiz/ferramentas/COPIAR.cmd" "$raiz/klatt/synthDrivers/faisca/speechPlayer.py" "$raiz/COPYING.txt" "$tmp/copia/"
# a cópia usa o motor sem o equalizador, para não mudar o timbre da gravação
cp -r "$raiz/klatt/src" "$tmp/src-copia"
printf '#define EQ_TAPS 1\nstatic const double EQ[EQ_TAPS]={1.0};\n' > "$tmp/src-copia/eq.h"
(cd "$tmp/src-copia" && x86_64-w64-mingw32-g++ -std=gnu++14 -shared -O2 -static -s -w -fpermissive \
	speechPlayer.cpp speechWaveGenerator.cpp frame.cpp speechPlayer.def -lwinmm \
	-o "$tmp/copia/speechPlayer.dll")
rm -f "$saida/copia-voz.zip"
(cd "$tmp/copia" && zip -qr "$saida/copia-voz.zip" .)
echo "$saida/copia-voz.zip"
