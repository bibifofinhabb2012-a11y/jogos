#!/bin/bash
# Fecha uma tarefa de um app: enxuga o CONTEXTO.md (o excedente vai para HISTORICO.md), comita com [skip ci] e envia para a branch de trabalho.
# Uso: fecha.sh <app> "mensagem curta" [--sem-contexto]
# Recusa: branch main (isso é compilar, só com ordem direta) e mudança de código sem CONTEXTO.md (a menos que --sem-contexto).
# Variável opcional FECHA_EXTRA: linhas finais da mensagem (ex.: Co-Authored-By).
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; msg="$2"; flag="$3"
[ -d "$app" ] && [ -n "$msg" ] || { echo "uso: fecha.sh <app> \"mensagem\" [--sem-contexto]" >&2; exit 1; }
ramo=$(git branch --show-current)
case "$ramo" in main|master|"") echo "fecha: recusado, branch '$ramo' (compilar só com ordem direta)." >&2; exit 1 ;; esac
bash _padroes/ferramentas/enxugar-contexto.sh "$app"
git add -- "$app"
if git diff --cached --quiet; then echo "fecha: nada para comitar em $app."; exit 0; fi
bash _padroes/ferramentas/barrar-segredos.sh --staged || { git reset -q -- "$app"; echo "fecha: recusado, tire o segredo do commit." >&2; exit 1; }
if [ "$flag" != "--sem-contexto" ] && [ -f "$app/CONTEXTO.md" ] \
   && git diff --cached --name-only | grep -v -E '\.md$|/diagnosticos/' | grep -q . \
   && ! git diff --cached --name-only | grep -qx "$app/CONTEXTO.md"; then
  git reset -q -- "$app"
  echo "fecha: recusado. Atualize 'Estado Atual / Próximo Passo' em $app/CONTEXTO.md, ou use --sem-contexto." >&2; exit 1
fi
git commit -q -m "$app: $msg [skip ci]" ${FECHA_EXTRA:+-m "$FECHA_EXTRA"} || { echo "fecha: o commit falhou." >&2; exit 1; }
push_log=$(mktemp); trap 'rm -f "$push_log"' EXIT
for espera in 0 2 4 8 16; do
  sleep "$espera"
  if git push -q -u origin "$ramo" 2>"$push_log"; then echo "fecha: $app comitado e enviado para $ramo."; exit 0; fi
  # rejeitado porque o remoto tem commits novos (ex.: APK do fluxo): junta sem reescrever histórico e tenta de novo
  if grep -q -E 'fetch first|non-fast-forward' "$push_log"; then
    git fetch -q origin "$ramo" && git merge -q --no-edit FETCH_HEAD || { echo "fecha: conflito ao juntar com o remoto; resolva à mão." >&2; exit 1; }
  fi
done
echo "fecha: commit feito, mas o envio falhou: $(tail -1 "$push_log")" >&2; exit 1
