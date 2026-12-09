#!/usr/bin/env bash
# Empacota o bot (atendente/bot) com as peças do npm num zip para o app: programa.zip e programa.txt.
# programa.txt = "<segundos do último commit do bot>-<commit>": o app compara o número para saber qual é mais novo.
# Uso: ferramentas/empacotar_programa.sh pasta-de-saida
set -euo pipefail
saida="$(realpath -m "$1")"
raiz="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cp -r "$raiz/bot" "$tmp/bot"
cd "$tmp/bot"
rm -rf node_modules dados
npm ci --omit=dev --no-audit --no-fund --ignore-scripts
# sharp (fotos) é opcional e tem partes nativas de computador; os testes não vão para o celular
rm -rf node_modules/sharp node_modules/@img test
test -f src/index.js
mkdir -p "$saida"
rm -f "$saida/programa.zip"
# datas fixas: o mesmo código dá o mesmo zip
find . -exec touch -h -d '2020-01-01 00:00:00' {} +
find . -type f | LC_ALL=C sort | zip -q -X -9 "$saida/programa.zip" -@
cd "$raiz"
versao="$(git log -1 --format=%ct -- bot 2>/dev/null || date +%s)-$(git log -1 --format=%h -- bot 2>/dev/null || echo local)"
echo "$versao" > "$saida/programa.txt"
echo "Programa $versao: $(du -h "$saida/programa.zip" | cut -f1)"
