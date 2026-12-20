#!/bin/bash
# COMPILA um app: envia SÓ a pasta dele da branch de trabalho para a main, sem [skip ci] (o push dispara o fluxo de build), e devolve o link da execução.
# Só com ordem direta de compilar: exige o segundo argumento --ordem-direta. Use depois de nova-versao.sh e de escrever novidades e CONTEXTO.md.
# Uso: compila-app.sh <app> --ordem-direta      (variável opcional FECHA_EXTRA: linhas finais do commit)
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"
[ -n "$app" ] && [ -d "$app" ] || { echo "uso: compila-app.sh <app> --ordem-direta" >&2; exit 1; }
[ "$2" = "--ordem-direta" ] || { echo "compila-app: compilar só com ordem direta. Confirme passando --ordem-direta." >&2; exit 1; }
ramo=$(git branch --show-current)
case "$ramo" in main|master|"") echo "compila-app: rode na branch de trabalho, não em '$ramo'." >&2; exit 1 ;; esac
[ -z "$(git status --porcelain -- "$app")" ] || { echo "compila-app: há mudança sem commit em $app; rode fecha.sh antes." >&2; exit 1; }
git fetch -q origin main || { echo "compila-app: não consegui buscar a main." >&2; exit 1; }
gradle="$app/app/build.gradle"
cod_novo=$(git show "HEAD:$gradle" 2>/dev/null | grep -E -o 'versionCode[[:space:]]+[0-9]+' | grep -E -o '[0-9]+$')
cod_main=$(git show "origin/main:$gradle" 2>/dev/null | grep -E -o 'versionCode[[:space:]]+[0-9]+' | grep -E -o '[0-9]+$')
nome=$(git show "HEAD:$gradle" 2>/dev/null | grep -E -o "versionName[[:space:]]+['\"][^'\"]+['\"]" | sed -E "s/.*['\"]([^'\"]+)['\"]/\1/")
[ -n "$cod_novo" ] || { echo "compila-app: não achei versionCode em $gradle." >&2; exit 1; }
[ "${cod_main:-0}" -lt "$cod_novo" ] || { echo "compila-app: a versão não subiu (código $cod_novo igual ao da main). Rode nova-versao.sh antes." >&2; exit 1; }
mudou=$(git diff --name-status --no-renames origin/main...HEAD -- "$app")
[ -n "$mudou" ] || { echo "compila-app: nada novo em $app." >&2; exit 1; }
falta=""
[ -f "$app/novidades.txt" ] && ! printf '%s\n' "$mudou" | cut -f2 | grep -qx "$app/novidades.txt" && falta="$falta novidades.txt"
printf '%s\n' "$mudou" | cut -f2 | grep -qx "$app/CONTEXTO.md" || falta="$falta CONTEXTO.md"
[ -z "$falta" ] || { echo "compila-app: faltou mudar:$falta (escreva e rode fecha.sh)." >&2; exit 1; }
conflito=$(comm -12 <(printf '%s\n' "$mudou" | cut -f2 | sort) <(git diff --name-only HEAD...origin/main -- "$app" | sort))
[ -z "$conflito" ] || { echo "compila-app: a main também mudou estes arquivos, resolva à mão:" >&2; printf '%s\n' "$conflito" >&2; exit 1; }
echo "compila-app: rodando os testes de $app antes de enviar..."
testes=$(bash _padroes/ferramentas/testar-app.sh "$app" 2>&1) || { echo "compila-app: recusado, o teste falhou (nada foi enviado):" >&2; printf '%s\n' "$testes" | head -25 >&2; exit 1; }
resumo=$(head -1 "$app/novidades.txt" 2>/dev/null | cut -c1-90)
tmp=$(mktemp -d) && git worktree add -q --detach "$tmp" origin/main || exit 1
trap 'git worktree remove --force "$tmp" 2>/dev/null' EXIT
topo=$(git rev-parse HEAD)  # checkout a partir do commit preserva o modo (executável) dos arquivos
while IFS=$'\t' read -r st arq; do
  if [ "$st" = "D" ]; then git -C "$tmp" rm -q --ignore-unmatch -- "$arq"; else git -C "$tmp" checkout "$topo" -- "$arq"; fi
done <<< "$mudou"
git -C "$tmp" commit -q -m "$app $nome${resumo:+: $resumo}" ${FECHA_EXTRA:+-m "$FECHA_EXTRA"} || { echo "compila-app: o commit falhou." >&2; exit 1; }
bash _padroes/ferramentas/barrar-segredos.sh -C "$tmp" origin/main HEAD || { echo "compila-app: recusado, segredo no que ia para a main (nada foi enviado)." >&2; exit 1; }
for espera in 0 2 4 8; do
  sleep "$espera"
  if git -C "$tmp" push -q origin HEAD:main 2>"$tmp.push"; then ok=1; break; fi
  git -C "$tmp" fetch -q origin main && git -C "$tmp" rebase -q origin/main 2>/dev/null || { echo "compila-app: conflito ao atualizar sobre a main." >&2; exit 1; }
done
[ -n "$ok" ] || { echo "compila-app: o envio falhou: $(tail -1 "$tmp.push")" >&2; exit 1; }
sha=$(git -C "$tmp" rev-parse HEAD)
git fetch -q origin main
git merge -q --no-edit -X theirs origin/main -m "Alinha com a main [skip ci]" 2>/dev/null || git merge --abort 2>/dev/null
git push -q origin "$ramo" 2>/dev/null
repo=$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')
echo "compila-app: $app $nome enviado para a main ($sha); o fluxo de build foi disparado."
for i in 1 2 3 4 5 6; do
  links=$(gh api "repos/$repo/actions/runs?head_sha=$sha&per_page=10" --jq '.workflow_runs[] | .name + ": " + .html_url' 2>/dev/null)
  [ -n "$links" ] && { printf '%s\n' "$links"; exit 0; }
  sleep 5
done
echo "Execução ainda não apareceu; veja em https://github.com/$repo/actions"
