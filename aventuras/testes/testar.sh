#!/bin/bash
# Testa os motores dos dois jogos sem Android: compila com javac e joga até o fim com a pontuação máxima.
# Uso: bash aventuras/testes/testar.sh
raiz="$(cd "$(dirname "$0")/.." && pwd)"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -Xlint:-options -d "$tmp" "$raiz"/app/src/main/java/br/aventuras/app/motor/*.java "$raiz"/testes/br/aventuras/app/motor/*.java 2>&1 | grep -v '^Picked up' && exit 1
java -Droteiros="$raiz/app/src/main/assets/roteiros" -Dmostra="${MOSTRA:-}" -Dfonte="$raiz/app/src/main/java/br/aventuras/app/motor" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$tmp:$raiz/app/src/main/resources" br.aventuras.app.motor.Testes "$@" 2>&1 | grep -v '^Picked up'
exit "${PIPESTATUS[0]}"
