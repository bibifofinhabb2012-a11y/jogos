#!/data/data/com.termux/files/usr/bin/bash
# Instalador do Atendimento do Mago no celular Android, pelo app Termux.
#
# Como usar: abra o Termux, cole a linha abaixo e tecle Enter.
#   curl -fsSL https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/friendly-tesla-cr3340/atendimento-mago-celular/termux.sh | bash
#
# Tudo fica em ~/AtendimentoMago (dentro do Termux). Rodar de novo atualiza o programa e mantém pedidos,
# ajustes, usuários e a conexão do WhatsApp.
# Depois de instalado, três comandos no Termux: mago-ligar, mago-desligar e mago-painel.

set -u
REPO='bibifofinhabb2012-a11y/jogos'
RAMO='atendimento-mago'
BASE="$HOME/AtendimentoMago"
ENTRADA="${MAGO_ENTRADA:-/dev/tty}"   # as respostas vêm do teclado mesmo com o script chegando pelo curl
TESTE="${MAGO_TESTE:-}"               # só para testar fora do Termux: pula o pkg
BIN="${PREFIX:-/usr}/bin"
[ -n "$TESTE" ] && BIN="$BASE/bin"
TOTAL=6

dizer() { echo; echo "$1"; }
passo() { echo; echo "Passo $1 de $TOTAL: $2"; }
erro() { echo; echo "Erro: $1"; echo 'Nada foi apagado. Pode rodar o instalador de novo.'; exit 1; }

perguntar() { # pergunta, padrão
  local r
  while true; do
    if [ -n "$2" ]; then printf '%s [se deixar em branco: %s]: ' "$1" "$2"; else printf '%s: ' "$1"; fi
    IFS= read -r r <&3 || r=''
    r="$(echo "$r" | sed 's/^ *//; s/ *$//')"
    if [ -n "$r" ]; then RESPOSTA="$r"; return; fi
    if [ -n "$2" ]; then RESPOSTA="$2"; return; fi
    echo 'Essa resposta é obrigatória.'
  done
}

sim_ou_nao() {
  local r
  while true; do
    printf '%s Responda s para sim ou n para não: ' "$1"
    IFS= read -r r <&3 || r='n'
    case "$(echo "$r" | tr 'A-Z' 'a-z')" in s*) return 0 ;; n*) return 1 ;; esac
  done
}

perguntar_telefone() {
  local d
  while true; do
    printf '%s Com DDD, por exemplo 51 99999 0000: ' "$1"
    IFS= read -r d <&3 || d=''
    d="$(echo "$d" | tr -cd '0-9')"
    if [ ${#d} -eq 10 ] || [ ${#d} -eq 11 ]; then d="55$d"; fi
    if [ ${#d} -eq 12 ] || [ ${#d} -eq 13 ]; then TELEFONE="$d"; return; fi
    echo 'Número inválido. Escreva o DDD e o número, só com algarismos.'
  done
}

perguntar_senha() {
  local a b
  while true; do
    printf 'Crie uma senha para o painel, com pelo menos 8 caracteres. Ela não aparece enquanto você digita: '
    IFS= read -rs a <&3 || a=''; echo
    printf 'Digite a mesma senha de novo: '
    IFS= read -rs b <&3 || b=''; echo
    if [ ${#a} -lt 8 ]; then echo 'A senha tem menos de 8 caracteres. Tente de novo.'; continue; fi
    if [ "$a" != "$b" ]; then echo 'As duas senhas ficaram diferentes. Tente de novo.'; continue; fi
    SENHA="$a"; return
  done
}

porta_livre() {
  for p in 3000 3010 3020 3030 3040; do
    if ! (exec 3<>"/dev/tcp/127.0.0.1/$p") 2>/dev/null; then echo "$p"; return; fi
  done
  echo 3000
}

baixar() { # url, destino
  for i in 1 2 3; do
    curl -fsSL --connect-timeout 30 --retry 2 -o "$2" "$1" && return 0
    echo "O download falhou. Tentando de novo, tentativa $((i + 1)) de 3."
    sleep $((3 * i))
  done
  return 1
}

# ------------------------------------------------------------------
echo 'Instalador do Atendimento do Mago para o celular.'
if [ -z "$TESTE" ] && [ ! -d /data/data/com.termux ]; then erro 'Este instalador é para o app Termux, no Android.'; fi
exec 3< "$ENTRADA" || erro 'Não consegui ler o teclado. Baixe o instalador e rode com: bash termux.sh'

CONFIG="$BASE/config.txt"
ATUALIZANDO=''
if [ -f "$CONFIG" ]; then
  ATUALIZANDO=1
  dizer 'O Atendimento do Mago já está instalado neste celular. Vou atualizar o programa.'
  echo 'Pedidos, ajustes, usuários e a conexão do WhatsApp continuam como estão.'
  [ -f "$BASE/parar.sh" ] && bash "$BASE/parar.sh" >/dev/null 2>&1
else
  echo 'Vou fazer algumas perguntas, depois baixo e configuro tudo sozinho. Leva uns 10 minutos.'
fi
mkdir -p "$BASE/dados" "$BIN"

# ---------- perguntas (só na primeira instalação) ----------
if [ -z "$ATUALIZANDO" ]; then
  passo 1 'perguntas'
  dizer 'Primeiro, quem vai cuidar do painel.'
  perguntar 'Seu nome' ''; NOME="$RESPOSTA"
  perguntar 'Escolha um nome de usuário para entrar no painel, sem espaços' "$(echo "${NOME%% *}" | tr 'A-Z' 'a-z')"; USUARIO="$(echo "$RESPOSTA" | tr -d ' ' | tr 'A-Z' 'a-z')"
  perguntar_senha
  perguntar_telefone 'Seu número de WhatsApp, para receber links de acesso ao painel.'; TEL="$TELEFONE"

  dizer 'Agora, o Mago.'
  perguntar 'Nome do Mago' 'Mago'; NOME_MAGO="$RESPOSTA"
  perguntar_telefone 'Número do WhatsApp do Mago, o mesmo que vai atender os clientes.'; TEL_MAGO="$TELEFONE"

  dizer 'Dados do Pix que o cliente vai receber. Dá para mudar depois no painel.'
  perguntar 'Tipo de chave Pix: CPF, celular, e-mail ou aleatória' 'CPF'; PIX_TIPO="$RESPOSTA"
  perguntar 'Chave Pix' ''; PIX_CHAVE="$RESPOSTA"
  perguntar 'Nome do titular da conta' ''; PIX_TITULAR="$RESPOSTA"
  perguntar 'Banco' ''; PIX_BANCO="$RESPOSTA"

  dizer 'O painel abre no navegador deste celular. Quer abrir também de outros aparelhos, fora de casa?'
  echo 'Se sim, eu crio um endereço seguro na internet para o painel, de graça, pelo serviço Cloudflare.'
  if sim_ou_nao 'Criar o endereço na internet?'; then TUNEL=1; else TUNEL=0; fi
  PORTA="$(porta_livre)"
else
  passo 1 'lendo a configuração'
  . "$CONFIG"
fi

# ---------- pacotes do Termux ----------
passo 2 'instalando o Node.js, que roda o programa'
if [ -z "$TESTE" ]; then
  echo 'Atualizando a lista do Termux. Se aparecer uma pergunta, tecle Enter.'
  yes '' | pkg update -y -o Dpkg::Options::=--force-confnew >/dev/null 2>&1 || true
  pacotes='nodejs-lts curl tar termux-tools'
  [ "${TUNEL:-0}" = 1 ] && pacotes="$pacotes cloudflared"
  pkg install -y $pacotes || erro 'Não consegui instalar os pacotes. Confira a internet e rode o instalador de novo.'
fi
command -v node >/dev/null || erro 'O Node.js não foi instalado.'
MAIOR="$(node -p 'process.versions.node.split(".")[0]')"
MENOR="$(node -p 'process.versions.node.split(".")[1]')"
if [ "$MAIOR" -lt 22 ] || { [ "$MAIOR" -eq 22 ] && [ "$MENOR" -lt 13 ]; }; then
  [ -z "$TESTE" ] && pkg install -y nodejs >/dev/null 2>&1
fi
if ! node --disable-warning=ExperimentalWarning -e 'require("node:sqlite")' 2>/dev/null; then
  [ -z "$TESTE" ] && { echo 'Trocando para a versão mais nova do Node.js.'; pkg install -y nodejs >/dev/null 2>&1; }
  node --disable-warning=ExperimentalWarning -e 'require("node:sqlite")' 2>/dev/null || erro "Este Node.js ($(node --version)) não tem o banco de dados embutido. Rode pkg upgrade e o instalador de novo."
fi
echo "Node.js $(node --version)."

# ---------- programa ----------
passo 3 'baixando o programa do assistente'
TEMP="$(mktemp -d "${TMPDIR:-/tmp}/mago.XXXXXX")"
baixar "https://codeload.github.com/$REPO/tar.gz/refs/heads/$RAMO" "$TEMP/programa.tar.gz" || erro 'Não consegui baixar o programa. Confira a internet.'
mkdir -p "$TEMP/programa"
tar -xzf "$TEMP/programa.tar.gz" -C "$TEMP/programa" --strip-components=2 --wildcards '*/atendimento-mago/*' || erro 'O pacote baixado está estragado. Rode de novo.'
[ -f "$TEMP/programa/package.json" ] || erro 'O pacote baixado não tem o programa. Avise quem fez o instalador.'
rm -rf "$BASE/programa"
mv "$TEMP/programa" "$BASE/programa"
rm -rf "$TEMP"
echo 'Instalando as peças do programa. Pode levar alguns minutos, a tela fica parada enquanto isso.'
( cd "$BASE/programa" && npm ci --omit=dev --no-audit --no-fund --loglevel=error ) || erro 'A instalação das peças do programa falhou. Rode o instalador de novo.'

# ---------- configuração ----------
passo 4 'configurando'
export PASTA_DADOS="$BASE/dados"
SCRIPTS="$BASE/programa/scripts"
if [ -z "$ATUALIZANDO" ]; then
  SENHA_PAINEL="$SENHA" node --disable-warning=ExperimentalWarning "$SCRIPTS/usuario.js" --nome "$NOME" --usuario "$USUARIO" --numero "$TEL" || erro 'Não consegui criar o seu usuário do painel.'
  SENHA=''
  node --disable-warning=ExperimentalWarning "$SCRIPTS/usuario.js" --nome "$NOME_MAGO" --numero "$TEL_MAGO" || erro 'Não consegui criar o usuário do Mago.'
  node --disable-warning=ExperimentalWarning "$SCRIPTS/ajustes.js" "pix_tipo=$PIX_TIPO" "pix_chave=$PIX_CHAVE" "pix_titular=$PIX_TITULAR" "pix_banco=$PIX_BANCO" || erro 'Não consegui salvar a configuração.'
  printf 'PORTA=%s\nTUNEL=%s\nUSUARIO=%s\n' "$PORTA" "$TUNEL" "$USUARIO" > "$CONFIG"
fi

# iniciar.sh: liga o programa e o mantém ligado; se cair, liga de novo em 10 segundos.
cat > "$BASE/iniciar.sh" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
BASE="$HOME/AtendimentoMago"
. "$BASE/config.txt"
REG="$BASE/registro.txt"
echo $$ > "$BASE/ligado.pid"
command -v termux-wake-lock >/dev/null && termux-wake-lock
export PASTA_DADOS="$BASE/dados" PORTA="$PORTA" HOST=127.0.0.1
escrever() { echo "$(date '+%d/%m %H:%M:%S') $1" >> "$REG"; }
while true; do
  [ -f "$REG" ] && [ "$(wc -c < "$REG")" -gt 5000000 ] && mv -f "$REG" "$BASE/registro-antigo.txt"
  TPID=''
  export ENDERECO_PUBLICO="http://localhost:$PORTA"
  if [ "$TUNEL" = 1 ] && command -v cloudflared >/dev/null; then
    escrever 'Criando o endereço do painel na internet.'
    rm -f "$BASE/tunel.txt"
    cloudflared tunnel --no-autoupdate --url "http://127.0.0.1:$PORTA" > "$BASE/tunel.txt" 2>&1 &
    TPID=$!
    for i in $(seq 1 60); do
      sleep 1
      URL="$(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "$BASE/tunel.txt" 2>/dev/null | head -n 1)"
      [ -n "$URL" ] && { export ENDERECO_PUBLICO="$URL"; break; }
      kill -0 "$TPID" 2>/dev/null || break
    done
  fi
  echo "$ENDERECO_PUBLICO" > "$BASE/endereco-do-painel.txt"
  escrever "Endereço do painel: $ENDERECO_PUBLICO"
  node --disable-warning=ExperimentalWarning "$BASE/programa/src/index.js" >> "$REG" 2>&1 &
  echo $! > "$BASE/node.pid"
  wait $!
  [ -n "$TPID" ] && kill "$TPID" 2>/dev/null
  [ -f "$BASE/parado" ] && break
  escrever 'O assistente parou. Ligando de novo em 10 segundos.'
  sleep 10
done
rm -f "$BASE/ligado.pid" "$BASE/node.pid"
command -v termux-wake-unlock >/dev/null && termux-wake-unlock
FIM

cat > "$BASE/parar.sh" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
BASE="$HOME/AtendimentoMago"
touch "$BASE/parado"
for f in ligado.pid node.pid; do [ -f "$BASE/$f" ] && kill "$(cat "$BASE/$f")" 2>/dev/null; done
pkill -f "cloudflared tunnel --no-autoupdate" 2>/dev/null
sleep 1
rm -f "$BASE/ligado.pid" "$BASE/node.pid"
command -v termux-wake-unlock >/dev/null && termux-wake-unlock
echo 'Atendimento do Mago desligado. Para ligar de novo: mago-ligar'
FIM

cat > "$BIN/mago-ligar" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
BASE="$HOME/AtendimentoMago"
if [ -f "$BASE/ligado.pid" ] && kill -0 "$(cat "$BASE/ligado.pid")" 2>/dev/null; then echo 'O Atendimento do Mago já está ligado.'; exit 0; fi
rm -f "$BASE/parado"
nohup bash "$BASE/iniciar.sh" >/dev/null 2>&1 &
echo 'Atendimento do Mago ligado. Pode fechar o Termux: ele continua rodando (a notificação do Termux fica lá).'
FIM
cat > "$BIN/mago-desligar" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
bash "$HOME/AtendimentoMago/parar.sh"
FIM
cat > "$BIN/mago-painel" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
. "$HOME/AtendimentoMago/config.txt"
U="http://localhost:$PORTA/entrar"
echo "Abrindo o painel: $U"
command -v termux-open-url >/dev/null && termux-open-url "$U"
FIM
cat > "$BIN/mago-registro" <<'FIM'
#!/data/data/com.termux/files/usr/bin/bash
tail -n 30 "$HOME/AtendimentoMago/registro.txt"
FIM
chmod +x "$BASE/iniciar.sh" "$BASE/parar.sh" "$BIN/mago-ligar" "$BIN/mago-desligar" "$BIN/mago-painel" "$BIN/mago-registro"

# Ligar sozinho quando o celular liga (precisa do app Termux:Boot) e atalhos do Termux:Widget.
mkdir -p "$HOME/.termux/boot" "$HOME/.shortcuts"
printf '#!/data/data/com.termux/files/usr/bin/bash\ntermux-wake-lock\nrm -f "$HOME/AtendimentoMago/parado"\nbash "$HOME/AtendimentoMago/iniciar.sh"\n' > "$HOME/.termux/boot/atendimento-mago"
cp "$BIN/mago-ligar" "$HOME/.shortcuts/Mago ligar"
cp "$BIN/mago-desligar" "$HOME/.shortcuts/Mago desligar"
cp "$BIN/mago-painel" "$HOME/.shortcuts/Mago painel"
chmod +x "$HOME/.termux/boot/atendimento-mago" "$HOME/.shortcuts/"*

# ---------- ligar ----------
passo 5 'ligando o assistente'
. "$CONFIG"
bash "$BIN/mago-ligar" >/dev/null
OK=''
for i in $(seq 1 120); do
  sleep 1
  if curl -fs -o /dev/null "http://127.0.0.1:$PORTA/entrar"; then OK=1; break; fi
done
[ -n "$OK" ] || erro "O assistente não ligou. Veja o registro com o comando mago-registro."
dizer 'Pronto! O Atendimento do Mago está ligado.'

passo 6 'o que falta'
if [ -n "$ATUALIZANDO" ]; then echo 'Programa atualizado.'; exit 0; fi
echo "1. Vou abrir o painel no navegador. Entre com o usuário $USUARIO e a senha que você criou."
echo '2. No menu do painel, abra WhatsApp. Digite o número do Mago e escolha Gerar código. Não use o QR: o celular não lê o próprio QR.'
echo '3. Copie ou decore o código de 8 letras. Abra o WhatsApp do Mago: Mais opções, Dispositivos conectados, Conectar dispositivo, Conectar com número de telefone, e digite o código.'
echo '4. No painel, abra Contatos e marque como pessoais a família e os amigos, para eles não receberem o menu.'
echo
echo 'Comandos que ficaram no Termux: mago-ligar, mago-desligar, mago-painel e mago-registro.'
echo 'Com o app Termux:Boot instalado e aberto uma vez, o assistente liga sozinho quando o celular liga.'
echo 'Importante no Poco: Configurações, Apps, Termux, Economia de bateria, Sem restrições; e ligar Início automático.'
[ -z "$TESTE" ] && command -v termux-open-url >/dev/null && termux-open-url "http://localhost:$PORTA/entrar"
exit 0
