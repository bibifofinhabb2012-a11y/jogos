# Bot do WhatsApp do Dobi

Cliente **pessoal** de WhatsApp pela biblioteca **Baileys** (conexão não oficial, o Dobi entra como
um "aparelho conectado", igual ao WhatsApp Web). Roda no **Node do Termux dentro do celular**
(`ServicoBot.java`), como já faz o Atendente. O app Dobi (`NucleoWhatsapp`) conversa com ele por HTTP
só em `127.0.0.1`.

## ⚠️ Aviso

A conexão com o WhatsApp é **NÃO OFICIAL** e **pode fazer o WhatsApp bloquear o número**. O app avisa a
pessoa com todas as letras antes de parear. É preciso ter o **WhatsApp oficial instalado** para conectar
o aparelho (Aparelhos conectados › Conectar com número de telefone). Para quem não quer o risco, o
**Telegram** tem conexão oficial (TDLib) e é o caminho recomendado.

## O que ele faz

- Pareamento por **código** (mais acessível que QR): a pessoa digita o número, o bot pede um código de 8
  letras/números, e ela digita esse código no WhatsApp oficial.
- Lista as conversas recentes (inclui grupos), o histórico recente de cada uma, enviar texto, receber ao
  vivo e **anti-apagar** (quando apagam uma mensagem, ela fica marcada "apagada", sem sumir).

## Rodar e testar

- `npm ci` (ou `npm install`) e `npm start` (precisa de um Node 22+). Variáveis: `PORTA`, `HOST`,
  `PASTA_DADOS`, `LOG`.
- `npm test`: testa o servidor HTTP com um WhatsApp de mentira (não conecta de verdade).
- A conexão real só dá para conferir no celular, com o WhatsApp oficial para parear.

## Peças

- `src/whatsapp.js`: a conexão Baileys, o guardar de conversas/mensagens e o pareamento por código.
- `src/servidor.js`: o servidor HTTP local (`/estado`, `/telefone`, `/conversas`, `/mensagens`,
  `/enviar`, `/sair`, `/eventos` por SSE).
- `src/index.js`: liga os dois e sobe na porta de `PORTA`.
- `src/util.js`: ajudinhas (só dígitos, formatar o código, texto da mensagem).

## Empacotar para o app

`ferramentas/empacotar_programa.sh app/src/main/assets` gera `programa.zip` (com as peças do npm) e
`programa.txt`. O `node_android.py` põe o `libnode.so` e o `cacert.pem`. Tudo no fluxo `dobi-apk.yml`.
