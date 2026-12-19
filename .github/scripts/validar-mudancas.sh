#!/bin/bash
# Valida o que mudou entre duas revisões: bash .github/scripts/validar-mudancas.sh <base> <topo>
# Falha (código 1) só se achar segredo no que entrou. Versão sem subir, novidades e CONTEXTO.md viram aviso.
set -u
base="${1:?base}"; topo="${2:-HEAD}"
falhas=0; avisos=0
msg() { printf '%s\n' "$1"; [ -n "${GITHUB_STEP_SUMMARY:-}" ] && printf '%s\n' "$1" >> "$GITHUB_STEP_SUMMARY"; }
aviso() { avisos=$((avisos+1)); msg "AVISO: $1"; [ -n "${GITHUB_ACTIONS:-}" ] && echo "::warning::$1"; }
falha() { falhas=$((falhas+1)); msg "FALHA: $1"; [ -n "${GITHUB_ACTIONS:-}" ] && echo "::error::$1"; }

mudados=$(git diff --name-only --diff-filter=ACMR "$base" "$topo")
[ -z "$mudados" ] && { msg "Nada mudou."; exit 0; }

# 1. segredos: arquivo de chave e texto que parece chave ou token
while IFS= read -r f; do
  case "$f" in
    *.jks|*.keystore|*.p12|*.pfx|.env|*/.env) falha "arquivo de chave ou segredo no repositório: $f. Tire do commit e guarde como segredo do GitHub." ;;
  esac
done <<< "$mudados"
achados=$(git diff -U0 --diff-filter=ACMR "$base" "$topo" -- . ':(exclude).github/scripts/validar-mudancas.sh' \
  | grep -E '^\+[^+]' | grep -E -- '-----BEGIN ([A-Z]+ )?PRIVATE KEY-----|ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{40,}|AKIA[0-9A-Z]{16}|sk-ant-[A-Za-z0-9_-]{20,}|AIza[0-9A-Za-z_-]{35}' | cut -c1-60)
[ -n "$achados" ] && falha "texto que parece chave ou token entrou no código (começo da linha: $(printf '%s' "$achados" | head -1 | cut -c1-30)...). Tire do commit."

# 2. por app: versão, novidades e CONTEXTO.md
for gradle in */app/build.gradle; do
  [ -f "$gradle" ] || continue
  app="${gradle%%/*}"
  codigo=$(printf '%s\n' "$mudados" | grep -E "^$app/(app|web|src)/" | grep -v -E '\.md$' | head -1)
  [ -z "$codigo" ] && continue
  vc() { git show "$1:$gradle" 2>/dev/null | grep -oE 'versionCode +[0-9]+' | grep -oE '[0-9]+' | head -1; }
  antes=$(vc "$base"); depois=$(vc "$topo")
  if [ -n "$antes" ] && [ -n "$depois" ]; then
    if [ "$depois" -le "$antes" ]; then
      aviso "$app: o app mudou mas versionCode continua $depois. Sem subir a versão o aparelho não se atualiza (ignore se ainda não vai compilar)."
    else
      if [ -f "$app/novidades.txt" ] && ! printf '%s\n' "$mudados" | grep -qx "$app/novidades.txt"; then
        aviso "$app: versionCode subiu de $antes para $depois e $app/novidades.txt não mudou."
      fi
    fi
  fi
  if [ -f "$app/CONTEXTO.md" ] && ! printf '%s\n' "$mudados" | grep -qx "$app/CONTEXTO.md"; then
    aviso "$app: mexeu no app e o $app/CONTEXTO.md (Estado Atual / Próximo Passo) não entrou na mudança."
  fi
done

if [ "$falhas" -eq 0 ]; then msg "Validação: sem falhas, $avisos aviso(s)."; else msg "Validação: $falhas falha(s), $avisos aviso(s)."; fi
[ "$falhas" -eq 0 ]
