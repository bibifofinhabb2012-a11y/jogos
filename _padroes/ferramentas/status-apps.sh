#!/bin/bash
# Panorama de todos os apps, uma frase por app: versão no código x publicada na main, último build, tamanho do CONTEXTO.md e se falta teste.
# Uso: status-apps.sh [--salvar arquivo]. Precisa de git; o último build precisa de gh (sem ele, essa parte sai como "sem consulta").
cd "$(dirname "$0")/../.." || exit 1
git fetch -q origin main 2>/dev/null
repo=$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')
saida=""
for pasta in */; do
  app="${pasta%/}"; [ -f "$app/CONTEXTO.md" ] || continue
  linha="$app:"
  g="$app/app/build.gradle"
  if [ -f "$g" ]; then
    cod=$(grep -E -o 'versionCode[[:space:]]+[0-9]+' "$g" | grep -E -o '[0-9]+$')
    nome=$(grep -E -o "versionName[[:space:]]+['\"][^'\"]+['\"]" "$g" | sed -E "s/.*['\"]([^'\"]+)['\"]/\1/")
    pub=$(git show "origin/main:downloads/$app.json" 2>/dev/null | python3 -I -c 'import json,sys
try: print(json.load(sys.stdin).get("versionCode",""))
except Exception: print("")')
    if [ -z "$pub" ]; then estado="sem json publicado"
    elif [ "$pub" = "$cod" ]; then estado="publicada, igual"
    elif [ "$pub" -lt "$cod" ] 2>/dev/null; then estado="FALTA COMPILAR (publicada é a de código $pub)"
    else estado="publicada de código $pub"; fi
    linha="$linha versão $nome (código $cod), $estado."
    wf=$(ls .github/workflows/$app-apk.yml 2>/dev/null | head -1)
    if [ -n "$wf" ] && command -v gh >/dev/null; then
      r=$(gh api "repos/$repo/actions/workflows/$(basename "$wf")/runs?per_page=1&branch=main" --jq '.workflow_runs[0] | (.conclusion // .status) + " em " + (.created_at[0:10])' 2>/dev/null)
      linha="$linha Último build: ${r:-sem consulta}."
    fi
  else linha="$linha sem projeto Android."; fi
  tam=$(wc -c < "$app/CONTEXTO.md")
  linha="$linha CONTEXTO.md com $tam bytes."
  awk '/^## Estado Atual/{d=1;next} /^## /{d=0} d && NF{print; exit}' "$app/CONTEXTO.md" | grep -q -i -E 'não testad|nada testado|sem Poco|sem teste|sem aparelho|ainda sem teste' && linha="$linha Falta teste em aparelho."
  saida="$saida$linha"$'\n'
done
printf '%s' "$saida"
[ "$1" = "--salvar" ] && [ -n "$2" ] && { printf 'Status dos apps em %s\n%s' "$(date +%F)" "$saida" > "$2"; echo "salvo em $2"; }
exit 0
