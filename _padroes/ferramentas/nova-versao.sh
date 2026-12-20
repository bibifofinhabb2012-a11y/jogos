#!/bin/bash
# Prepara a versão nova de um app Android: sobe versionCode e versionName e confere o que falta. NÃO comita, NÃO faz push, NÃO compila.
# Uso: nova-versao.sh <app> [versionName]. Sem o nome, soma 1 ao último número (2.38 vira 2.39).
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; novo="$2"; g="$app/app/build.gradle"
[ -f "$g" ] || { echo "nova-versao: $g não existe" >&2; exit 1; }
code=$(grep -E -o 'versionCode[[:space:]]+[0-9]+' "$g" | grep -E -o '[0-9]+$')
nome=$(grep -E -o "versionName[[:space:]]+['\"][^'\"]+['\"]" "$g" | sed -E "s/.*['\"]([^'\"]+)['\"]/\1/")
[ -n "$code" ] && [ -n "$nome" ] || { echo "nova-versao: não achei versionCode/versionName em $g" >&2; exit 1; }
if [ -z "$novo" ]; then novo=$(printf '%s' "$nome" | awk -F. -v OFS=. '{$NF=$NF+1; print}'); fi
sed -i -E "s/(versionCode[[:space:]]+)$code/\1$((code+1))/; s/(versionName[[:space:]]+['\"])$nome(['\"])/\1$novo\2/" "$g"
echo "versão: $nome ($code) -> $novo ($((code+1))) em $g"
[ "$app" = "meu-bebe" ] && [ -f meu-bebe/web/meu-bebe.html ] && { cp meu-bebe/web/meu-bebe.html meu-bebe/app/src/main/assets/index.html; echo "meu-bebe: HTML copiado para assets/index.html"; }
if [ -f "$app/novidades.txt" ]; then
  git diff --quiet -- "$app/novidades.txt" && echo "FALTA: $app/novidades.txt não mudou (escreva as novidades de $novo)."
else echo "aviso: $app não tem novidades.txt"; fi
git diff --quiet -- "$app/CONTEXTO.md" && echo "FALTA: atualizar o Estado Atual em $app/CONTEXTO.md."
[ -f "downloads/$app.json" ] && echo "ok: downloads/$app.json existe (o fluxo reescreve)." || echo "aviso: não há downloads/$app.json (app sem auto-update?)."
[ "$app" = "atendente" ] && echo "atendente: são dois fluxos (atendente-programa.yml e atendente-apk.yml)."
ult=$(git log -1 --format=%H -- "downloads/$app.json" 2>/dev/null)
rascunho=$(git log ${ult:+$ult..HEAD} --format='%s' -- "$app" 2>/dev/null | grep -v -E '^(Merge|.*enxuga o CONTEXTO)' | sed -E 's/ ?\[skip ci\]//; s/^[^:]{1,40}: //' | awk '!v[$0]++' | head -12)
[ -n "$rascunho" ] && { echo "Rascunho das novidades (commits do app desde a última versão publicada; ajuste antes de usar):"; printf '%s\n' "$rascunho" | sed 's/^/- /'; }
echo "Próximo: testar o que der, depois commit sem [skip ci] e push na main (só com ordem direta)."
