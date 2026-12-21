#!/bin/bash
# Testa os próprios scripts de _padroes/ferramentas e .claude/hooks num repositório temporário (nunca toca no seu).
# Pega o que só apareceria em produção: script sem modo executável, recusa que não recusa, envio que perde arquivo.
# Uso: testes-ferramentas.sh        Saída 0 = tudo passou; 1 = algum falhou (os nomes aparecem na saída).
RAIZ="$(cd "$(dirname "$0")/../.." && pwd)"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
unset FECHA_EXTRA
total=0; falhas=()
ok() { total=$((total+1)); if [ "$2" = 0 ]; then :; else falhas+=("$1"); fi; }
e() { "$@" >/dev/null 2>&1; echo $?; }   # roda e devolve o código de saída
novo_repo() { # $1 = nome; cria remoto + cópia de trabalho com um app de mentira, na branch claude/t
  local d="$T/$1"; git init -q --bare -b main "$d.git"; git init -q -b main "$d"; cd "$d" || exit 1
  git remote add origin "$d.git"; mkdir -p _padroes app1/app downloads; cp -r "$RAIZ/_padroes/ferramentas" _padroes/
  printf "android {\n versionCode 5\n versionName '1.0'\n}\n" > app1/app/build.gradle
  printf '# app1\n## Estado Atual\nv1\n## Próximo Passo\nx\n' > app1/CONTEXTO.md; echo "nov" > app1/novidades.txt; echo "x=1" > app1/main.js; echo '{"versionCode":5}' > downloads/app1.json
  git add -A; git commit -qm base; git push -q origin main 2>/dev/null; git checkout -q -b claude/t
}

# 1. modos e sintaxe dos scripts reais
cd "$RAIZ" || exit 1
for f in $(git ls-files '.claude/hooks/*.sh' '_padroes/ferramentas/*.sh'); do
  modo=$(git ls-files -s "$f" | cut -d' ' -f1); [ "$modo" = 100755 ]; ok "modo executável no git: $f" $?
  ok "sintaxe: $f" "$(e bash -n "$f")"
done

# 2. barrar-segredos
novo_repo seg; echo 'k = "ghp_'$(printf 'a%.0s' $(seq 1 36))'"' > app1/c.js; git add -A
ok "barrar-segredos barra token" "$([ "$(e bash _padroes/ferramentas/barrar-segredos.sh --staged)" != 0 ] && echo 0 || echo 1)"
git reset -q; rm app1/c.js; touch app1/x.keystore; git add -A
ok "barrar-segredos barra keystore" "$([ "$(e bash _padroes/ferramentas/barrar-segredos.sh --staged)" != 0 ] && echo 0 || echo 1)"
git reset -q; rm app1/x.keystore; echo ok > app1/ok.txt; git add -A
ok "barrar-segredos deixa passar o limpo" "$(e bash _padroes/ferramentas/barrar-segredos.sh --staged)"

# 3. fecha
novo_repo fe; echo "y=2" >> app1/main.js
ok "fecha recusa código sem CONTEXTO.md" "$([ "$(e bash _padroes/ferramentas/fecha.sh app1 msg)" != 0 ] && echo 0 || echo 1)"
echo "v2" >> app1/CONTEXTO.md
ok "fecha comita e envia" "$(e bash _padroes/ferramentas/fecha.sh app1 msg)"
ok "fecha enviou para a branch" "$(git ls-remote --heads origin claude/t | grep -q . && echo 0 || echo 1)"
git checkout -q main; echo z >> app1/CONTEXTO.md
ok "fecha recusa a main" "$([ "$(e bash _padroes/ferramentas/fecha.sh app1 msg)" != 0 ] && echo 0 || echo 1)"

# 4. enxugar-contexto
novo_repo en; python3 - <<'PY'
l=open('app1/CONTEXTO.md').read().split('\n'); i=l.index('## Estado Atual')
l[i+1:i+1]=['Versão %d: %s'%(n,'texto '*150) for n in range(9,0,-1)]
open('app1/CONTEXTO.md','w').write('\n'.join(l))
PY
bash _padroes/ferramentas/enxugar-contexto.sh app1 >/dev/null 2>&1; a=$(wc -c < app1/CONTEXTO.md); bash _padroes/ferramentas/enxugar-contexto.sh app1 >/dev/null 2>&1; b=$(wc -c < app1/CONTEXTO.md)
ok "enxugar reduz o CONTEXTO.md" "$([ "$a" -lt 5000 ] && echo 0 || echo 1)"
ok "enxugar é idempotente" "$([ "$a" = "$b" ] && echo 0 || echo 1)"
ok "enxugar guarda no HISTORICO.md" "$([ -s app1/HISTORICO.md ] && echo 0 || echo 1)"

# 5. bug e pesquisa
novo_repo bu
bash _padroes/ferramentas/bug.sh app1 "O botão Salvar não fala nada" >/dev/null 2>&1
ok "bug registra" "$(grep -q 'Salvar' app1/diagnosticos/BUGS.md && echo 0 || echo 1)"
ok "bug não duplica" "$(bash _padroes/ferramentas/bug.sh app1 'O botão Salvar não fala nada' 2>&1 | grep -q 'já está' && echo 0 || echo 1)"
bash _padroes/ferramentas/pesquisa.sh anotar versao "lib teste" "1.2.3" "http://x" >/dev/null 2>&1
ok "pesquisa anota e acha" "$(bash _padroes/ferramentas/pesquisa.sh buscar 'lib teste' 2>&1 | grep -q '1.2.3' && echo 0 || echo 1)"
sed -i 's/^- Data: .*/- Data: 2020-01-01/' _padroes/pesquisas.md
ok "pesquisa marca nota velha" "$(bash _padroes/ferramentas/pesquisa.sh buscar 'lib teste' 2>&1 | grep -q 'VELHA' && echo 0 || echo 1)"

# 6. compila-doc: manda doc, recusa código, preserva o modo executável
novo_repo cd; echo "# nota" > NOTA.md; printf '#!/bin/bash\necho oi\n' > _padroes/ferramentas/novo.sh; chmod +x _padroes/ferramentas/novo.sh; git add -A; git commit -qm doc
ok "compila-doc envia documentação" "$(e bash _padroes/ferramentas/compila-doc.sh)"
git fetch -q origin main
ok "compila-doc chegou na main" "$(git show origin/main:NOTA.md >/dev/null 2>&1 && echo 0 || echo 1)"
ok "compila-doc preserva o modo executável" "$([ "$(git ls-tree origin/main _padroes/ferramentas/novo.sh | cut -d' ' -f1)" = 100755 ] && echo 0 || echo 1)"
echo "y=3" >> app1/main.js; git commit -qam codigo
ok "compila-doc recusa código" "$([ "$(e bash _padroes/ferramentas/compila-doc.sh)" != 0 ] && echo 0 || echo 1)"

# 7. compila-app: exige a ordem, exige versão nova, envia só o app
novo_repo ca
ok "compila-app exige --ordem-direta" "$([ "$(e bash _padroes/ferramentas/compila-app.sh app1)" != 0 ] && echo 0 || echo 1)"
echo "y=2" >> app1/main.js; git add -A; git commit -qm c
ok "compila-app recusa versão que não subiu" "$([ "$(e bash _padroes/ferramentas/compila-app.sh app1 --ordem-direta)" != 0 ] && echo 0 || echo 1)"
sed -i "s/versionCode 5/versionCode 6/; s/'1.0'/'1.1'/" app1/app/build.gradle; echo "novidade 1.1" > app1/novidades.txt; echo "v nova" >> app1/CONTEXTO.md; echo "fora" > fora.txt; git add -A; git commit -qm prep
PATH="/usr/bin:/bin:/usr/local/bin:/opt/node22/bin" bash _padroes/ferramentas/compila-app.sh app1 --ordem-direta >/dev/null 2>&1; git fetch -q origin main
ok "compila-app envia o app para a main" "$(git show origin/main:app1/app/build.gradle 2>/dev/null | grep -q "versionCode 6" && echo 0 || echo 1)"
ok "compila-app não leva arquivo de fora do app" "$(git show origin/main:fora.txt >/dev/null 2>&1 && echo 1 || echo 0)"

# 8. nivel-contexto: avisa só ao subir de nível, mostra o tamanho
novo_repo nc
mk() { python3 -I -c 'import json,sys;print(json.dumps({"type":"assistant","message":{"usage":{"input_tokens":1,"cache_creation_input_tokens":0,"cache_read_input_tokens":int(sys.argv[1])}}}))' "$1" > nc.jsonl; }
nc() { echo "{\"transcript_path\":\"$PWD/nc.jsonl\",\"session_id\":\"s$$\"}" | CONTEXTO_LIMITE=1000 CONTEXTO_ESTADO="$PWD" bash _padroes/ferramentas/nivel-contexto.sh; }
mk 300; ok "nivel-contexto calado abaixo do primeiro nível" "$([ -z "$(nc)" ] && echo 0 || echo 1)"
mk 650; ok "nivel-contexto avisa no primeiro nível" "$(nc | grep -q 'chegando perto' && echo 0 || echo 1)"
ok "nivel-contexto não repete o aviso" "$([ -z "$(nc)" ] && echo 0 || echo 1)"
mk 820; ok "nivel-contexto manda fechar sozinho no segundo nível" "$(nc | grep -q "fecha.sh" && echo 0 || echo 1)"
mk 950; ok "nivel-contexto avisa urgente" "$(nc | grep -q 'URGENTE' && echo 0 || echo 1)"
mk 100; nc >/dev/null; mk 700; ok "nivel-contexto volta a avisar depois de compactar" "$(nc | grep -q 'chegando perto' && echo 0 || echo 1)"
ok "nivel-contexto --mostrar" "$(CONTEXTO_LIMITE=1000 bash _padroes/ferramentas/nivel-contexto.sh --mostrar nc.jsonl | grep -q '70%' && echo 0 || echo 1)"

n=${#falhas[@]}
if [ "$n" = 0 ]; then echo "testes-ferramentas: $total testes, todos passaram."; exit 0; fi
echo "testes-ferramentas: $n de $total falharam:"; printf '  - %s\n' "${falhas[@]}"; exit 1
