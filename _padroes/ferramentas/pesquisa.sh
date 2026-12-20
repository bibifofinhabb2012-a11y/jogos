#!/bin/bash
# Memória das pesquisas na web (_padroes/pesquisas.md), para não repetir a mesma busca.
# pesquisa.sh buscar <termo>                         procura no arquivo; avisa se a nota de versão tem mais de 60 dias (refazer a pesquisa)
# pesquisa.sh anotar <tipo> "<tema>" "<resposta>" "<fonte>"   tipo: versao ou fato. Grava com a data de hoje.
cd "$(dirname "$0")/../.." || exit 1
arq=_padroes/pesquisas.md
[ -f "$arq" ] || printf '# Pesquisas na web já feitas\n\nAntes de pesquisar, rode: bash _padroes/ferramentas/pesquisa.sh buscar <termo>. Nota de versão com mais de 60 dias deve ser refeita.\n' > "$arq"
case "$1" in
  buscar)
    [ -n "$2" ] || { echo "uso: pesquisa.sh buscar <termo>" >&2; exit 1; }
    python3 -I - "$arq" "$2" <<'PY'
import sys, re, datetime
arq, termo = sys.argv[1], sys.argv[2].lower()
hoje = datetime.date.today()
blocos = re.split(r"(?m)^(?=## )", open(arq, encoding="utf-8").read())[1:]
achou = False
for b in blocos:
    if termo in b.lower():
        achou = True
        m = re.search(r"Data:\s*(\d{4}-\d{2}-\d{2})", b); t = re.search(r"Tipo:\s*(\w+)", b)
        idade = (hoje - datetime.date.fromisoformat(m.group(1))).days if m else None
        print(b.strip())
        if t and t.group(1) == "versao" and idade is not None and idade > 60:
            print(f"-> VELHA: nota de versão com {idade} dias. Refaça a pesquisa.")
        print()
if not achou: print("Nada anotado sobre isso. Pesquise e depois grave com: pesquisa.sh anotar")
PY
    ;;
  anotar)
    tipo="$2"; tema="$3"; resp="$4"; fonte="$5"
    { [ "$tipo" = versao ] || [ "$tipo" = fato ]; } && [ -n "$tema" ] && [ -n "$resp" ] || { echo "uso: pesquisa.sh anotar <versao|fato> \"tema\" \"resposta\" \"fonte\"" >&2; exit 1; }
    printf '\n## %s\n- Data: %s\n- Tipo: %s\n- Resposta: %s\n- Fonte: %s\n' "$tema" "$(date +%F)" "$tipo" "$resp" "${fonte:-sem fonte}" >> "$arq"
    echo "pesquisa: anotado em $arq."
    ;;
  *) echo "uso: pesquisa.sh buscar <termo> | anotar <versao|fato> \"tema\" \"resposta\" \"fonte\"" >&2; exit 1 ;;
esac
