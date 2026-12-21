#!/bin/bash
# Resolve o tom da conta (persona do "relaxa") sem gastar contexto: imprime só o arquivo da pessoa certa.
# Uso: tom.sh qual <email-da-conta>        imprime o tom, ou um aviso dizendo como inserir
#      tom.sh salvar <nome> "texto"|-      grava _padroes/tom/<nome>.md (use - para ler da entrada padrão)
# Mapa de contas em _padroes/tom/contas.txt (linhas "começo-do-email=nome"; o e-mail inteiro não vai para o repo).
cd "$(dirname "$0")/../.." || exit 1
dir=_padroes/tom
case "$1" in
  qual)
    ini=$(printf '%s' "${2%%@*}" | tr 'A-Z' 'a-z')
    [ -n "$ini" ] || { echo "tom: sem e-mail da conta; fique no tom técnico." ; exit 0; }
    nome=""
    while IFS='=' read -r pref n; do
      case "$pref" in ''|\#*) continue;; esac
      case "$ini" in "$pref"*) nome="$n"; break;; esac
    done < "$dir/contas.txt"
    [ -n "$nome" ] || { echo "tom: conta sem cadastro em $dir/contas.txt; fique no tom técnico. Para cadastrar, acrescente 'começo-do-email=nome' lá e rode: bash _padroes/ferramentas/tom.sh salvar <nome> \"instruções\""; exit 0; }
    if [ -s "$dir/$nome.md" ]; then cat "$dir/$nome.md"
    else echo "tom: sem instruções de tom para '$nome'; fique no tom técnico e avise uma vez que dá para inserir. Para inserir: bash _padroes/ferramentas/tom.sh salvar $nome \"instruções\""; fi ;;
  salvar)
    nome="$2"; texto="$3"
    [ -n "$nome" ] && [ -n "$texto" ] || { echo "uso: tom.sh salvar <nome> \"texto\"|-" >&2; exit 1; }
    case "$nome" in *[!a-z0-9_-]*) echo "tom: nome só com letras minúsculas, números, - e _." >&2; exit 1;; esac
    mkdir -p "$dir"
    if [ "$texto" = "-" ]; then cat > "$dir/$nome.md"; else printf '%s\n' "$texto" > "$dir/$nome.md"; fi
    echo "tom: gravado em $dir/$nome.md ($(wc -c < "$dir/$nome.md") caracteres)." ;;
  *) echo "uso: tom.sh qual <email> | tom.sh salvar <nome> \"texto\"|-" >&2; exit 1 ;;
esac
