#!/bin/bash
# Roda, sem condição, os testes que valem para um app. Código de saída 0 = passou ou nada a testar; 1 = falhou (motivo na saída).
# Java: compila com o android.jar e só acusa erro NOVO em relação à main. Página: auditoria de acessibilidade. Bot: npm test.
# Uso: testar-app.sh <app>
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; [ -d "$app" ] || { echo "uso: testar-app.sh <app>" >&2; exit 1; }
export NODE_PATH="$(npm root -g 2>/dev/null)${NODE_PATH:+:$NODE_PATH}"
falhou=0
if [ "$app" = "tarot-acessivel" ] && command -v node >/dev/null; then
  saida=$(timeout 120 node tarot-acessivel/ferramentas/testar_acessibilidade.js 2>&1) || { echo "== $app: acessibilidade falhou"; printf '%s\n' "$saida" | head -30; falhou=1; }
  for t in roda combo; do
    saida=$(timeout 90 node "tarot-acessivel/ferramentas/testar_$t.js" 2>&1) || { echo "== $app: teste $t falhou"; printf '%s\n' "$saida" | grep -a -A3 'FALHOU' | cut -c1-200 | head -20; falhou=1; }
  done
elif grep -q "'$app'" _padroes/a11y/apps.js 2>/dev/null && command -v node >/dev/null; then
  saida=$(timeout 120 node _padroes/a11y/rodar.js "$app" 2>&1) || { echo "== $app: acessibilidade falhou"; printf '%s\n' "$saida" | head -30; falhou=1; }
fi
# app com teste próprio (<app>/testes/testar.sh): vale ele, que já compila o Java com o que o app precisa
if [ -f "$app/testes/testar.sh" ]; then
  saida=$(timeout 200 bash "$app/testes/testar.sh" 2>&1) || { echo "== $app: teste próprio falhou"; printf '%s\n' "$saida" | head -30; falhou=1; }
fi
J=$(ls "${ANDROID_HOME:-/opt/android-sdk}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)
src="$app/app/src/main/java"
if [ ! -f "$app/testes/testar.sh" ] && [ -d "$src" ] && [ -n "$J" ] && command -v javac >/dev/null && ! grep -q "'$app'" _padroes/a11y/apps.js 2>/dev/null; then
  X=$(bash _padroes/ferramentas/androidx-jars.sh 2>/dev/null); [ -n "$X" ] && J="$J:$X"
  # "R" é gerado pelo Gradle e não existe aqui: erro só por causa dele não conta
  chaves() { grep -v 'package R does not exist\|symbol: *variable R$' | awk '/error:/{e=$0; sub(/:[0-9]+:/,":",e); getline a; getline b; getline c; if (c ~ /symbol:/) e=e " " c; print e}' | sort -u; }
  tmp=$(mktemp -d); git fetch -q origin main 2>/dev/null
  novos=$(timeout 90 javac -proc:none -nowarn -Xmaxerrs 2000 -cp "$J" -d "$tmp/a" $(find "$src" -name '*.java') 2>&1 | grep -v '^Picked up' | chaves)
  if [ -n "$novos" ] && git worktree add -q --detach "$tmp/b" origin/main 2>/dev/null; then
    antigos=$(cd "$tmp/b" && timeout 90 javac -proc:none -nowarn -Xmaxerrs 2000 -cp "$J" -d "$tmp/o" $(find "$src" -name '*.java' 2>/dev/null) 2>&1 | grep -v '^Picked up' | chaves)
    git worktree remove --force "$tmp/b" 2>/dev/null
    novos=$(comm -23 <(printf '%s\n' "$novos") <(printf '%s\n' "$antigos"))
  fi
  rm -rf "$tmp"
  [ -n "$novos" ] && { echo "== $app: erro novo ao compilar o Java"; printf '%s\n' "$novos" | head -15; falhou=1; }
fi
if [ -d "$app/bot/node_modules" ] && [ -d "$app/bot/test" ]; then
  saida=$(cd "$app/bot" && timeout 120 npm test 2>&1); cod=$?
  # dependência que falta nesta máquina (ex.: express) não é falha do código: pula
  if [ "$cod" != 0 ] && ! printf '%s' "$saida" | grep -q -E 'ERR_MODULE_NOT_FOUND|Cannot find (module|package)'; then echo "== $app/bot: npm test falhou"; printf '%s\n' "$saida" | grep -E 'not ok|fail|Error|expected|actual' | head -15; falhou=1; fi
fi
exit $falhou
