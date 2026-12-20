#!/bin/bash
# Hook PreToolUse (Read): recusa ler arquivo de texto grande de uma vez, para a regra "não leia arquivo inteiro à toa" valer sozinha.
# Passa se o pedido tem offset ou limit, se tem allow_large, se é imagem/PDF, ou se o arquivo tem menos de 30 KB.
entrada=$(cat 2>/dev/null)
info=$(printf '%s' "$entrada" | python3 -I -c 'import json,sys
try:
    i=json.load(sys.stdin).get("tool_input",{})
    print(i.get("file_path","")); print("1" if (i.get("offset") or i.get("limit") or i.get("allow_large") or i.get("pages")) else "0")
except Exception: pass' 2>/dev/null)
arq=$(printf '%s' "$info" | sed -n 1p); livre=$(printf '%s' "$info" | sed -n 2p)
[ -n "$arq" ] && [ -f "$arq" ] && [ "$livre" = "0" ] || exit 0
case "$arq" in *.png|*.jpg|*.jpeg|*.gif|*.webp|*.pdf|*.ipynb) exit 0 ;; esac
tam=$(wc -c < "$arq")
[ "$tam" -lt 30000 ] && exit 0
echo "Arquivo de $((tam/1024)) KB. Procure com Grep (ou no INDICE.md do app) e leia só o trecho: Read com offset e limit. Se precisar mesmo do arquivo inteiro, repita o Read com allow_large: true." >&2
exit 2
