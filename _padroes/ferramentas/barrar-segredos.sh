#!/bin/bash
# Barra chave, senha e keystore antes de qualquer envio (o repositório é público). Mesmos padrões do validar-mudancas, mais alguns.
# Uso: barrar-segredos.sh --staged            (olha o que está no índice do git, em cima da pasta atual)
#      barrar-segredos.sh [-C pasta] <base> <topo>   (olha o que mudou de <base> até <topo>)
# Saída 0 = limpo; 1 = achou (mostra arquivo e o começo mascarado, nunca o valor inteiro).
dir="."; [ "$1" = "-C" ] && { dir="$2"; shift 2; }
if [ "$1" = "--staged" ]; then
  nomes=$(git -C "$dir" diff --cached --name-only); diff=$(git -C "$dir" diff --cached -U0)
else
  nomes=$(git -C "$dir" diff --name-only "$1" "${2:-HEAD}"); diff=$(git -C "$dir" diff -U0 "$1" "${2:-HEAD}")
fi
achou=0
while IFS= read -r f; do
  case "$f" in *.jks|*.keystore|*.p12|*.pfx|.env|*/.env|*.pem|*/id_rsa|id_rsa) echo "BARRADO: arquivo de chave ou segredo: $f. Guarde como segredo do GitHub, não no repositório." >&2; achou=1 ;; esac
done <<< "$nomes"
padrao='-----BEGIN ([A-Z]+ )?PRIVATE KEY-----|ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{40,}|AKIA[0-9A-Z]{16}|sk-ant-[A-Za-z0-9_-]{20,}|sk-[A-Za-z0-9]{32,}|AIza[0-9A-Za-z_-]{35}|gsk_[A-Za-z0-9]{30,}|xai-[A-Za-z0-9]{30,}|[0-9]{8,10}:[A-Za-z0-9_-]{35}'
arq=""
while IFS= read -r l; do
  case "$l" in "+++ b/"*) arq="${l#+++ b/}"; continue ;; esac
  case "$l" in "+"*) ;; *) continue ;; esac
  if printf '%s' "$l" | grep -q -E -- "$padrao"; then
    ini=$(printf '%s' "$l" | grep -o -E -- "$padrao" | head -1 | cut -c1-6)
    echo "BARRADO: texto que parece chave ou token em $arq (começa com '$ini...'). Tire do commit." >&2; achou=1
  fi
done <<< "$diff"
exit $achou
