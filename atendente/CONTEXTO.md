# Atendente — contexto
- **O que faz:** bot de atendimento no WhatsApp rodando dentro do celular, sem Termux: perfis importáveis/exportáveis, envios programados, painel em WebView, serviço com notificação. Nome provisório.
- **Tecnologia:** app Android Java (`br.atendente.app`) + programa Node em `bot/` (testes: `npm test`).
- **Integra com:** Lançador/Ágata por `/api/lancador` e dois Intents (ver `_padroes/integracao.md`); modos `robo`/`agata`/`recado`.
- **Arquivos principais:** app `Node.java`, `Servico.java`, `Lancador.java`, `MainActivity.java`; bot `src/index.js`, `whatsapp.js`, `assistente.js`, `db.js`, `envios.js`, `painel/lancador.js`, `painel/app.js`.
- **Fluxos (os dois contam como compilar):** `atendente-apk.yml` (item `atendente-apk`) e `atendente-programa.yml` (`downloads/atendente-programa.zip`).
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
App 1.2; bot 0.3.8 ou mais novo, com modo de atendimento escolhido pelo Lançador.

## Próximo Passo
(a preencher)
