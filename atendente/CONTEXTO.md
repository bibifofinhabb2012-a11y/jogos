# Atendente — contexto
- **O que faz:** bot de atendimento no WhatsApp rodando dentro do celular, sem Termux: perfis importáveis/exportáveis, envios programados, painel em WebView, serviço com notificação. Nome provisório (na tela voltou a ser "Atendente" em 25/12/2026; Andrew agora é o app do PC, sem compilar).
- **Tecnologia:** app Android Java (`br.atendente.app`) + programa Node em `bot/` (testes: `npm test`).
- **Integra com:** Lançador/Ágata por `/api/lancador` e dois Intents (ver `_padroes/integracao.md`); modos `robo`/`agata`/`recado`.
- **Arquivos principais:** app `Node.java`, `Servico.java`, `Lancador.java`, `MainActivity.java`; bot `src/index.js`, `whatsapp.js`, `assistente.js`, `db.js`, `envios.js`, `painel/lancador.js`, `painel/app.js`.
- **Fluxos (os dois contam como compilar):** `atendente-apk.yml` (item `atendente-apk`) e `atendente-programa.yml` (`downloads/atendente-programa.zip`).
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
**Situações (bot 0.5.0, 16/12/2026, 82 testes passando, nada testado em aparelho nem no WhatsApp real):** o Atendente é quem responde quando ela não pode ou não quer. `situacoes.js`: Normal, Em chamada, Reunião, Fora, Dormindo, Automático (força o menu do perfil) e as que ela criar; gatilhos: manual (com horas), horário, chamada do WhatsApp (Lançador avisa), Não perturbe, ligação perdida (evento `call` do Baileys). Responde uma vez por pessoa a cada X h (padrão 6) com pausa humana, em áudio gravado pela Ágata (se o texto do áudio bate) ou texto; guarda recados (tabela `recados` + anotação na ficha), urgência (palavras, 3 mensagens em 10 min, 2ª ligação), resumo ao voltar (aviso `Recados`), "quando volta?", "quem sempre passa" (`clientes.ignorado`, só alerta). Transcrição de áudio por IA: DESLIGADA (o áudio sai do celular). Painel: tela Situações. Rotas `/api/lancador/situacao*`. O perfil exporta textos, horários e regras (não áudio nem nomes).
**Independente do Lançador (16/12/2026, 87 testes, não compilado):** tudo das situações funciona só com o painel e o app. Áudio de qualquer voz: na tela Situações, subir arquivo (o navegador converte qualquer formato para WAV, até 30 s) ou gravar; o bot guarda como OGG/Opus (aceita também OGG/Opus pronto). Voz do Gemini (`ia.falar`, DESLIGADA: o texto vai ao Google) por botão. Chamada do WhatsApp e Não perturbe: `Detector.java` no app (acesso às notificações, ligado em Permissões; lê só categoria e pacote) avisa `POST /api/app/gatilho` com código sorteado a cada ligada (`GATILHO_APP`). Gravar pelo microfone no WebView do app provavelmente não funciona (falta permissão); subir arquivo funciona pelo seletor.
Lançador 2.36 (não compilado, opcional): `Situacoes.java`, `Modos.aplicar`, detecção de chamada no `Avisos`.

App 1.3 (compilado 16/12/2026 junto com o bot 0.5.0 e o Lançador 2.36); bot 0.4.0 antes (compilado em 12/12/2026, programa novo pelo `atendente-programa.yml`), com modo de atendimento escolhido pelo Lançador. Tudo em `bot/`, 61 testes passando, nada testado em aparelho:
- `fichas.js`: fichas de clientes, anotações, quem sumiu, resumo do dia (com aviso diário).
- `agenda.js`: horários marcados, lembrete antes (padrão 24 h, sem mandar de madrugada) com resposta 1 confirma / 2 cancela, lista de espera; ao cancelar, o Atendente só avisa quem esperava e oferece depois da aprovação (vale 12 h). Textos novos editáveis no painel (`lembrete_consulta`, `vaga_*`, `consulta_*`).
- Comprovante de Pix lido: `ia.lerComprovante` (só Gemini), começa DESLIGADO (a imagem vai ao Google); só informa valor/data, nunca confirma o pagamento.
- Painel (HTML, `painel/agenda.js`): telas Agenda, Lista de espera (com botão de oferecer e aprovar), Fichas (busca, anotações, quem sumiu) e Resumo e lembretes (horário do resumo, horas do lembrete, dias para sumir, ler comprovante com IA); card "Horários hoje" no início.
- Rotas `/api/lancador`: `/resumo`, `/ficha`, `/anotacao`, `/sumidos`, `/agenda`, `/agenda/proximos`, `/agenda/cancelar`, `/lembrete`, `/espera`, `/espera/sair`, `/vagas`, `/vagas/oferecer`, `/comprovante-ia`.

## Próximo Passo
0. Testar no Poco: situação por voz, chamada do WhatsApp (notificação CATEGORY_CALL + modo do áudio), áudio gravado enviado de verdade, ligação perdida (`call` do Baileys: status timeout/reject). O que quebrar volta no relatório.
1. Quando mandarem compilar: sai pelo `atendente-programa.yml` (programa novo, sem APK).
2. O Lançador ainda não fala nada disso (comandos de voz para as rotas acima); ela vai relatar bugs do Lançador depois.
3. Cliente só entra na agenda/espera se já escreveu para o Atendente (precisa estar em `clientes`).
