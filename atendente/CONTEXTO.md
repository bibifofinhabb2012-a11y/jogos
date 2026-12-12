# Atendente — contexto
- **O que faz:** bot de atendimento no WhatsApp rodando dentro do celular, sem Termux: perfis importáveis/exportáveis, envios programados, painel em WebView, serviço com notificação. Nome provisório.
- **Tecnologia:** app Android Java (`br.atendente.app`) + programa Node em `bot/` (testes: `npm test`).
- **Integra com:** Lançador/Ágata por `/api/lancador` e dois Intents (ver `_padroes/integracao.md`); modos `robo`/`agata`/`recado`.
- **Arquivos principais:** app `Node.java`, `Servico.java`, `Lancador.java`, `MainActivity.java`; bot `src/index.js`, `whatsapp.js`, `assistente.js`, `db.js`, `envios.js`, `painel/lancador.js`, `painel/app.js`.
- **Fluxos (os dois contam como compilar):** `atendente-apk.yml` (item `atendente-apk`) e `atendente-programa.yml` (`downloads/atendente-programa.zip`).
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
App 1.2; bot 0.3.8 ou mais novo, com modo de atendimento escolhido pelo Lançador. Na branch `claude/eloquent-brahmagupta-fyl7ou` (não compilado, `[skip ci]`), tudo em `bot/`, 61 testes passando, nada testado em aparelho:
- `fichas.js`: fichas de clientes, anotações, quem sumiu, resumo do dia (com aviso diário).
- `agenda.js`: horários marcados, lembrete antes (padrão 24 h, sem mandar de madrugada) com resposta 1 confirma / 2 cancela, lista de espera; ao cancelar, o Atendente só avisa quem esperava e oferece depois da aprovação (vale 12 h). Textos novos editáveis no painel (`lembrete_consulta`, `vaga_*`, `consulta_*`).
- Comprovante de Pix lido: `ia.lerComprovante` (só Gemini), começa DESLIGADO (a imagem vai ao Google); só informa valor/data, nunca confirma o pagamento.
- Painel (HTML, `painel/agenda.js`): telas Agenda, Lista de espera (com botão de oferecer e aprovar), Fichas (busca, anotações, quem sumiu) e Resumo e lembretes (horário do resumo, horas do lembrete, dias para sumir, ler comprovante com IA); card "Horários hoje" no início.
- Rotas `/api/lancador`: `/resumo`, `/ficha`, `/anotacao`, `/sumidos`, `/agenda`, `/agenda/proximos`, `/agenda/cancelar`, `/lembrete`, `/espera`, `/espera/sair`, `/vagas`, `/vagas/oferecer`, `/comprovante-ia`.

## Próximo Passo
1. Quando mandarem compilar: sai pelo `atendente-programa.yml` (programa novo, sem APK).
2. O Lançador ainda não fala nada disso (comandos de voz para as rotas acima); ela vai relatar bugs do Lançador depois.
3. Cliente só entra na agenda/espera se já escreveu para o Atendente (precisa estar em `clientes`).
