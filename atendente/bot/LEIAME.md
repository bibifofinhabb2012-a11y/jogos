# Atendente: o programa do bot

O bot de atendimento no WhatsApp, com painel. Nasceu como o Atendimento do Mago (branch `atendimento-mago`) e virou um bot que serve para vários tipos de atendimento: o que muda de um para outro é o **perfil**. O assistente que conversa com os clientes não usa inteligência artificial: só envia os textos que estão no painel. A IA (Gemini ou Groq, opcional) fica no painel, para ajudar a escrever: revisar textos, sugerir textos para os envios e montar perfis. Nada do que ela escreve sai sem a pessoa aprovar.

Roda dentro do app Atendente (pasta `atendente/`, veja `atendente/ANOTACOES.md`) e também num computador: `npm ci`, depois `npm start` (painel em http://localhost:3000). No computador, crie o primeiro usuário com `SENHA_PAINEL='...' node scripts/usuario.js --nome Nome --usuario login --numero 51999990000` e escolha um modelo com `node scripts/perfil.js usar mago`.

## O que tem aqui

| Arquivo | O que faz |
|---|---|
| `src/assistente.js` | A conversa: menu, roteiro de perguntas, Pix e comprovante, inscrição nos envios, e os comandos de quem atende. |
| `src/envios.js` | Envios programados: carta do dia, previsão por signo, mensagem do dia. |
| `src/perfil.js` | Exportar, conferir e aplicar perfis. |
| `perfis/*.json` | Os modelos prontos: Mago, agendamento, loja, dúvidas e mensagens programadas. |
| `src/ia.js` | IA do painel (Gemini e Groq): revisar, sugerir textos, montar perfil. Páginas em `src/painel/ia.js`. |
| `src/whatsapp.js` | A ligação com o WhatsApp (biblioteca Baileys, conexão não oficial). |
| `src/painel/` | O painel: entrada por link, código ou senha; telas de edição; `extras.js` tem Perfil, Envios e o roteiro; `ia.js`, as páginas da IA; `lancador.js`, a API do Lançador Acessível. |
| `src/db.js` | O banco de dados (um arquivo SQLite, `atendente.db`; um `mago.db` antigo é aberto e atualizado). |
| `src/textos.js` | Os textos originais de todas as mensagens. |
| `scripts/` | Linha de comando: `usuario.js`, `ajustes.js`, `perfil.js`. |
| `test/` | Testes automáticos (`npm test`). |
| `minimo-app.txt` | O versionCode mínimo do app para este programa. Suba quando o programa precisar de algo novo no app. |

## Perfil

Um perfil (arquivo `.json`, formato `atendente-perfil`) guarda:
- nome de quem atende;
- pagamento (Pix antes ou sem pagamento antes);
- roteiro padrão;
- mensagens;
- menu com serviços e preços (e o roteiro próprio de cada serviço);
- palavras de comando e prazos;
- listas de envio com os textos.

Não guarda clientes, pedidos, fotos, inscritos, usuários nem a conexão do WhatsApp. O Pix só vai se pedir. Aplicar um perfil troca mensagens, menu, listas e ajustes. Quem estava inscrito numa lista de mesmo nome continua inscrito.

**Itens do menu:**
- **Menu:** tem outras opções dentro.
- **Serviço:** faz um pedido.
  - Com preço e pagamento "pix": pede o Pix e o comprovante.
  - Preço zero: o pedido vai direto para quem atende (situação "Novo").
  - Sob consulta: o valor vem depois, pelo comando `valor`.
- **Informação pronta:** responde um texto.
- **Inscrição:** entra numa lista de envios. Sem lista, a inscrição tira a pessoa de todas.

**Roteiro:** os passos são nome (completo ou não), nascimento, perguntas livres ("Rótulo: pergunta") e foto. As respostas aparecem no pedido e na mensagem para quem atende, em `{dados}`.

## Envios programados

Cada lista tem horário, dias da semana, modelo da mensagem e a fonte dos textos:
- **fila:** na ordem, cada texto uma vez;
- **sorteio:** um texto por dia, o mesmo para todos;
- **sorteio por pessoa.**

Uma lista pode ser por signo: o cliente diz o signo ou a data de nascimento, e cada texto tem o seu signo.

O envio acontece uma vez por dia, no horário marcado, até 3 horas depois dele (se o celular estava desligado). Espera de 3 a 8 segundos entre uma pessoa e outra. "Sair" (ou "parar") tira a pessoa de todas as listas.

Quem atende só recebe aviso quando precisa agir: faltou texto, falhou o envio, ou a fila está acabando.

## Cuidados

- **Número:** a conexão não é oficial e o WhatsApp pode bloquear o número. Envio programado é envio em massa: só vai para quem pediu, mas listas grandes num número novo aumentam o risco.
- **Cópia de segurança:** a pasta de dados é o backup completo. A subpasta `whatsapp-sessao` é a conexão: quem tiver uma cópia lê e envia mensagens como o número. Guarde como uma senha.
- **Mensagem para mim:** avisos mandados por um aparelho conectado para a conversa "Mensagem para mim" podem chegar sem notificação. Se for assim, preencha em Ajustes um número que recebe os pedidos.
