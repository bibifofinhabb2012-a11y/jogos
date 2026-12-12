# Atendente — contexto
- **O que faz:** bot de atendimento no WhatsApp rodando dentro do celular, sem Termux: perfis importáveis/exportáveis, envios programados, painel em WebView, serviço com notificação. Nome provisório.
- **Tecnologia:** app Android Java (`br.atendente.app`) + programa Node em `bot/` (testes: `npm test`).
- **Integra com:** Lançador/Ágata por `/api/lancador` e dois Intents (ver `_padroes/integracao.md`); modos `robo`/`agata`/`recado`.
- **Arquivos principais:** app `Node.java`, `Servico.java`, `Lancador.java`, `MainActivity.java`; bot `src/index.js`, `whatsapp.js`, `assistente.js`, `db.js`, `envios.js`, `painel/lancador.js`, `painel/app.js`.
- **Fluxos (os dois contam como compilar):** `atendente-apk.yml` (item `atendente-apk`) e `atendente-programa.yml` (`downloads/atendente-programa.zip`).
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
App 1.2; bot 0.3.8 ou mais novo, com modo de atendimento escolhido pelo Lançador. Na branch `claude/eloquent-brahmagupta-fyl7ou` (não compilado, `[skip ci]`): `bot/src/fichas.js` (fichas de clientes com anotações, lista de quem sumiu, resumo do dia falado e aviso diário), rotas novas em `/api/lancador`: `GET /resumo`, `POST /resumo {horario}`, `GET /ficha?nome=`, `POST /anotacao`, `GET /sumidos?dias=`. Testes em `bot/test/fichas.test.js` (49 passando). Nada testado em aparelho.

## Próximo Passo
1. Quando ela mandar compilar: sair o programa novo (`atendente-programa.yml`).
2. Falta o Lançador falar "resumo do dia", "ficha da Ana", "anota na Ana…", "quem sumiu" (usa as rotas acima).
3. Ideias ainda não feitas (CADERNO.md): Comprovante de Pix lido (precisa IA com imagem), Lembrete de consulta com confirmar/cancelar e Lista de espera (precisam de agenda com data e hora, que ainda não existe).
