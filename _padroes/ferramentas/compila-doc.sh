#!/bin/bash
# "Compila doc": envia SÓ documentação e ferramentas da branch de trabalho para a main, com [skip ci] (não dispara build).
# Recusa se a branch tiver algo que não seja documentação (lista o que é). Nunca toca em downloads/.
# Opção --sem-fluxos: manda a documentação e deixa de fora os arquivos de .github/workflows/ (avisa quais).
# Depois alinha a branch de trabalho com a main. Uso: compila-doc.sh   (variável opcional FECHA_EXTRA: linhas finais do commit)
cd "$(dirname "$0")/../.." || exit 1
ramo=$(git branch --show-current)
case "$ramo" in main|master|"") echo "compila-doc: rode na branch de trabalho, não em '$ramo'." >&2; exit 1 ;; esac
git diff --quiet || { echo "compila-doc: há mudança sem commit; rode fecha.sh antes." >&2; exit 1; }
git fetch -q origin main || { echo "compila-doc: não consegui buscar a main." >&2; exit 1; }
mudou=$(git diff --name-status --no-renames origin/main...HEAD | grep -v -E $'\tdownloads/')
[ -z "$mudou" ] && { echo "compila-doc: nada de documentação para enviar."; exit 0; }
if [ "$1" = "--sem-fluxos" ]; then
  fluxos=$(printf '%s\n' "$mudou" | cut -f2 | grep '^\.github/workflows/')
  mudou=$(printf '%s\n' "$mudou" | grep -v -E $'\t\.github/workflows/')
  [ -n "$fluxos" ] && { echo "compila-doc: deixei de fora (não são documentação, só com ordem direta):"; printf '%s\n' "$fluxos"; }
  [ -z "$mudou" ] && { echo "compila-doc: nada de documentação para enviar."; exit 0; }
fi
doc='^(.*\.md|\.gitignore|\.claude/.*|_padroes/.*|.*/diagnosticos/.*)$'
fora=$(printf '%s\n' "$mudou" | cut -f2 | grep -v -E "$doc")
if [ -n "$fora" ]; then echo "compila-doc: recusado, estes arquivos não são documentação (isso é compilar, só com ordem direta):" >&2; printf '%s\n' "$fora" | head -15 >&2; exit 1; fi
conflito=$(comm -12 <(printf '%s\n' "$mudou" | cut -f2 | sort) <(git diff --name-only HEAD...origin/main | sort))
[ -n "$conflito" ] && { echo "compila-doc: a main também mudou estes arquivos, resolva à mão:" >&2; printf '%s\n' "$conflito" >&2; exit 1; }
tmp=$(mktemp -d) && git worktree add -q --detach "$tmp" origin/main || exit 1
trap 'git worktree remove --force "$tmp" 2>/dev/null; rm -f "$push_log"' EXIT
topo=$(git rev-parse HEAD)  # checkout a partir do commit preserva o modo (executável) dos arquivos
while IFS=$'\t' read -r st arq; do
  if [ "$st" = "D" ]; then git -C "$tmp" rm -q --ignore-unmatch -- "$arq"; else git -C "$tmp" checkout "$topo" -- "$arq"; fi
done <<< "$mudou"
n=$(printf '%s\n' "$mudou" | wc -l)
git -C "$tmp" commit -q -m "Documentação: $n arquivos da branch de trabalho [skip ci]" ${FECHA_EXTRA:+-m "$FECHA_EXTRA"} || { echo "compila-doc: o commit falhou." >&2; exit 1; }
bash _padroes/ferramentas/barrar-segredos.sh -C "$tmp" origin/main HEAD || { echo "compila-doc: recusado, segredo no que ia para a main (nada foi enviado)." >&2; exit 1; }
push_log=$(mktemp)
for espera in 0 2 4 8; do
  sleep "$espera"
  if git -C "$tmp" push -q origin HEAD:main 2>"$push_log"; then ok=1; break; fi
  git -C "$tmp" fetch -q origin main && git -C "$tmp" rebase -q origin/main 2>/dev/null || { echo "compila-doc: conflito ao atualizar sobre a main." >&2; exit 1; }
done
[ -n "$ok" ] || { echo "compila-doc: o envio falhou: $(tail -1 "$push_log")" >&2; exit 1; }
git fetch -q origin main
git merge -q --no-edit -X theirs origin/main -m "Alinha com a main [skip ci]" 2>/dev/null || { git merge --abort 2>/dev/null; echo "compila-doc: main atualizada, mas o alinhamento da branch precisa de mão." >&2; exit 1; }
git push -q origin "$ramo" 2>/dev/null
echo "compila-doc: $n arquivos de documentação enviados para a main com [skip ci]; branch $ramo alinhada."
