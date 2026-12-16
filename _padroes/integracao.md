# Integração com o bot Atendente

Só o **Lançador** (`br.lancador.app`) fala com o **Atendente** (`br.atendente.app`). Não há `@JavascriptInterface` nem Broadcast neste contrato: são dois Intents, uma API HTTP local e notificações.

Código: `lancador/.../AtendenteApp.java` (lado do Lançador), `atendente/app/.../Lancador.java` (Intents), `atendente/bot/src/painel/lancador.js` (API).

## 1. Ligar (uma vez)
- Lançador abre `startActivityForResult(new Intent("br.atendente.app.LIGAR_LANCADOR").setPackage("br.atendente.app"), 4701)`.
- O Atendente só aceita se `getCallingPackage()` for `br.lancador.app`, pergunta à pessoa e devolve:
  `codigo` (64 hex), `endereco` (`http://127.0.0.1:38150`), `versao`, `texto`, `ligado`.
- O Lançador guarda o código em prefs `atendente`/`codigo`. O Atendente guarda o mesmo em `dados/lancador.json` (`{"token": "..."}`), que o bot relê quando o arquivo muda.
- Desligar: "Desligar do Lançador" no Atendente apaga o código; a API passa a responder 401 e o Lançador pede para ligar de novo.

## 2. Ligar, desligar e perguntar o estado do atendimento
Intent para a tela invisível do Atendente (o Android só liga o serviço com o app na frente):
```java
new Intent("br.atendente.app.COMANDO").setPackage("br.atendente.app")
    .putExtra("codigo", codigo).putExtra("fazer", "ligar")   // "ligar" | "desligar" | "estado"
```
O Lançador abre com `startActivity` e **não espera a resposta**. O Atendente responde por `setResult` (extras `texto` e `ligado`) para quem esperar. Vale só o código; o pacote não é conferido. Sem código certo: `RESULT_CANCELED`, "O Lançador não está ligado ao Atendente".

## 3. API HTTP local
Base: `http://127.0.0.1:38150/api/lancador`. Cabeçalho `Authorization: Bearer <codigo>` em tudo, **menos** `/saude`. Qualquer app do celular alcança o 127.0.0.1, por isso o código é obrigatório. Chamar sempre fora da linha principal. Tempos: `/saude` 700 ms para conectar e 1,5 s para ler; o resto 3 s e 20 s.

| Método e rota | Para quê |
|---|---|
| `GET /saude` | sem código; `{ok, conectado}`; o Lançador usa para deixar o Atendimento dele quieto |
| `GET /estado` | estado do atendimento |
| `POST /api/app/gatilho` | do próprio app (`Detector.java`), não do Lançador: `{tipo, ativa}` com `Bearer` do `GATILHO_APP` (sorteado a cada ligada). Regra: o Atendente nunca depende do Lançador; o Lançador é só um jeito a mais de escolher a situação, gravar áudio e detectar chamada |
| `GET /situacao` | situação atual, lista, `precisam_audio`, `conectado` |
| `POST /situacao` | `{id, horas}` escolhe a situação |
| `POST /situacao/gatilho` | `{tipo: chamada\|nao_perturbe, ativa}`; chamada vale 90 s, o Lançador repete a cada 30 s |
| `GET /situacao/recados?marcar=1` | resumo dos recados (e marca lidos) |
| `POST /situacao/passa` `/definicao` `/remover` `/horarios` `/configurar` | contatos que sempre passam, textos, horários, ajustes (`assistente`) |
| `POST /situacao/audio` | WAV/OGG cru; cabeçalhos `X-Situacao` e `X-Texto` (base64); só vale se o texto for o atual |
| `GET /hoje` | pedidos de hoje |
| `GET /pedidos`, `GET /pedido/:id` | listar e ler pedidos |
| `POST /pedido` | `{acao, id, valor}` (ex.: confirmar pagamento) |
| `POST /enviar` | `{lista}`: enviar mensagens |
| `GET /modo`, `POST /modo` | modo de atendimento `robo` \| `agata` \| `recado` (valida e grava) |
| `GET /perfil` | resumo do perfil para a IA da Ágata (até 2500 caracteres) |
| `POST /ia` | pedido de IA pelo painel |
| `POST /audio` | corpo cru (WAV ou OGG, até 3 MB); o bot converte WAV em OGG/Opus e manda como nota de voz |

Modo `agata` ou `recado`: o bot fica quieto (só anota o contato); quem responde é o Lançador (`Secretaria`), pela notificação do WhatsApp da mesma conta. O modo é guardado nos dois lados (prefs `modo` no Lançador, ajuste `modo_atendimento` no bot) e viaja no export/import do perfil.

## 4. Avisos (Atendente → Lançador)
O bot escreve na saída `@@aviso {"titulo","texto","tipo","pedido"}`; o `Servico` do Atendente transforma em notificação no canal `avisos` ("Pedidos e avisos"). O Lançador lê as notificações (`Avisos`/`Anuncios`) e fala as do Atendente (interruptor `falar`, padrão ligado).

## 5. Atendimento quieto
Com o Atendente de pé (`/saude` responde), o Atendimento do Lançador não responde (prefs `quieto`, padrão ligado), para os dois não responderem o mesmo cliente.

## Regras
- Mudou um contrato (ação, extra, rota, campo)? Mude os dois lados e o bot no mesmo trabalho, e atualize este arquivo.
- Mudança no bot chega por `atendente-programa.yml`; mudança no APK por `atendente-apk.yml`. Os dois contam como compilar.
- Versões mínimas: `modo`, `/perfil` e Secretaria pedem Lançador 2.23 e bot 0.3.8.
