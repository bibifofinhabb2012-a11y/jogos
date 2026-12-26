#!/bin/bash
# Testes do Poco de Bolso que rodam no PC: lógica em Java (precisa do android.jar) e o conector (Node).
cd "$(dirname "$0")/../.." || exit 1
J=$(ls "${ANDROID_HOME:-/opt/android-sdk}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT; falhou=0
if [ -n "$J" ] && command -v javac >/dev/null; then
  mkdir -p "$tmp/f/rikka/shizuku" "$tmp/f/br/pocodebolso/app"
  cp poco-de-bolso/testes/Shizuku.txt "$tmp/f/rikka/shizuku/Shizuku.java"
  echo 'package br.pocodebolso.app; final class R { static final class drawable { static final int bloco = 1, icone = 2; } }' > "$tmp/f/br/pocodebolso/app/R.java"
  javac -encoding UTF-8 -nowarn -proc:none -cp "$J" -d "$tmp/c" poco-de-bolso/app/src/main/java/br/pocodebolso/app/*.java poco-de-bolso/testes/br/pocodebolso/app/*.java $(find "$tmp/f" -name '*.java') 2>&1 | grep -A3 'error:' && falhou=1
  java -cp "$tmp/c:$J" br.pocodebolso.app.TestarLogica 2>/dev/null || falhou=1
else echo "sem android.jar: pulei a lógica em Java"; fi
command -v node >/dev/null && { node poco-de-bolso/testes/testar_conector.mjs || falhou=1; }
exit $falhou
