#!/bin/bash
# Hook PostToolUse (Edit|Write): confere a sintaxe do arquivo recém-editado. Calado quando está tudo certo.
# Com erro, devolve uma mensagem curta (exit 2) para o Claude consertar na hora. Nunca trava a sessão.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
arq=$(python3 -c 'import json,sys
try: print(json.load(sys.stdin).get("tool_input",{}).get("file_path",""))
except Exception: pass' 2>/dev/null)
[ -n "$arq" ] && [ -f "$arq" ] || exit 0
erro=""
case "$arq" in
  *.js|*.mjs|*.cjs) command -v node >/dev/null && erro=$(timeout 20 node --check "$arq" 2>&1) ;;
  *.py) erro=$(timeout 20 python3 -I -c 'import ast,sys; ast.parse(open(sys.argv[1],encoding="utf-8").read(), sys.argv[1])' "$arq" 2>&1) ;;
  *.json) erro=$(python3 -I -c 'import json,sys; json.load(open(sys.argv[1],encoding="utf-8"))' "$arq" 2>&1) ;;
  *.sh) erro=$(bash -n "$arq" 2>&1) ;;
  *.java)
    if command -v javac >/dev/null; then
      saida=$(timeout 30 javac -proc:none -XDshould-stop.at=PARSE -d "${TMPDIR:-/tmp}/checar-java-$$" "$arq" 2>&1 \
        | grep -v -E '^Picked up|should be declared in a file named')
      rm -rf "${TMPDIR:-/tmp}/checar-java-$$"
      printf '%s' "$saida" | grep -q 'error:' && erro="$saida"
    fi ;;
  */CONTEXTO.md)
    n=$(awk '/^## Estado Atual/{d=1;next} /^## /{d=0} d{t+=length($0)} END{print t+0}' "$arq")
    [ "$n" -gt 5000 ] && erro="Estado Atual do CONTEXTO.md com $n caracteres (limite 5000). Rode: bash _padroes/ferramentas/enxugar-contexto.sh $(dirname "$arq")  (move o excedente para HISTORICO.md, sem perder nada)." ;;
esac
[ -z "$erro" ] && exit 0
{ echo "Erro de sintaxe/limite em $arq:"; printf '%s\n' "$erro" | head -6; } >&2
exit 2
