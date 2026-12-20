#!/bin/bash
# Gera <app>/INDICE.md: arquivos com número de linhas e, para código, as assinaturas (classe, método, função) com a linha.
# Uso: indice.sh <app> [arquivo-de-saída]. Sem data dentro, então só muda quando o código muda (idempotente).
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; saida="${2:-$app/INDICE.md}"
[ -d "$app" ] || { echo "indice: pasta '$app' não existe" >&2; exit 1; }
{
echo "# Índice de $app (gerado por _padroes/ferramentas/indice.sh; não edite à mão)"
echo "Use com Grep: procure o nome aqui e leia só o trecho da linha indicada."
git ls-files "$app" | grep -v -E '(^|/)(INDICE\.md|gradlew(\.bat)?|.*\.(png|jpg|jpeg|gif|webp|ogg|mp3|wav|m4a|mp4|apk|jar|zip|ico|ttf|otf|keystore|lock|min\.js))$|/gradle/wrapper/|/sons/|/node_modules/' | while read -r f; do
  [ -f "$f" ] || continue
  n=$(wc -l < "$f")
  echo; echo "## ${f#$app/} ($n linhas)"
  case "$f" in
    *.java|*.kt) grep -n -E '^\s*((public|private|protected|static|final|abstract|synchronized)\s+)*(class|interface|enum|record)\s+\w+|^\s*((public|private|protected|static|final|abstract|synchronized)\s+)+[]A-Za-z_<>[, .?]+\s+\w+\s*\([^;=]*\)\s*(throws [A-Za-z., ]+)?\{?\s*$' "$f" ;;
    *.js|*.mjs) grep -n -E '^\s*(async\s+)?function\s*\*?\s*\w+|^\s*(const|let|var)\s+\w+\s*=\s*(async\s*)?(\([^)]*\)|\w+)\s*=>|^\s*class\s+\w+' "$f" ;;
    *.py) grep -n -E '^\s*(async\s+)?(def|class)\s+\w+' "$f" ;;
    *.ps1) grep -n -E '^\s*function\s+[\w-]+' "$f" ;;
    *.cpp|*.h|*.hpp|*.cc) grep -n -E '^[A-Za-z_][A-Za-z0-9_:<>*&, ]+\s+[\w:~]+\s*\([^;]*\)\s*(const)?\s*\{?\s*$|^\s*(class|struct)\s+\w+' "$f" ;;
    *.html) grep -n -o -E '<(h[1-3]|section|script|button)[^>]*id="[^"]+"|<title>[^<]*' "$f" | head -60 ;;
    *.gradle|*.yml|*.sh) : ;;
  esac | cut -c1-140 | head -250
done
} > "$saida"
echo "indice: $saida ($(wc -l < "$saida") linhas)"
