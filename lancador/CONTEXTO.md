# Lançador Acessível — contexto
- **O que faz:** tela inicial do Android para TalkBack (telas, pastas, docas, mover/soltar por ações do leitor), assistente Ágata (várias IAs), Ajudante (serviço de acessibilidade), Shizuku, Atendimento de clientes.
- **Tecnologia:** Java puro, views nativas, sem WebView. Pacote `br.lancador.app`. Única biblioteca: Shizuku.
- **Integra com:** Atendente (Intents + API local, ver `_padroes/integracao.md`); Mais apps baixa os outros apps.
- **Arquivos principais** (`app/src/main/java/br/lancador/app/`): `MainActivity` (grade, docas), `TelaBase` (telas, foco, falar), `ConfigActivity`, `Assistente`/`IA`, `Ajudante`, `AtendenteApp`, `Secretaria`, `Comandos`, `Visual`.
- **Fluxo:** `lancador-apk.yml`, item `lancador-apk`, `downloads/lancador.apk`. Versão em `app/build.gradle`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje, 15 mil caracteres). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' lancador/HISTORICO.md`).
- **Padrões:** acessibilidade em `_padroes/acessibilidade.md` (este app é a referência).

## Estado Atual
Versão 2.27: tela central `RespostasActivity` (Configurações, Respostas automáticas) mostra quem responde sozinho (Ausente, Atendimento, Atendente/Secretaria) e deixa escolher uma forma; as outras desligam. Não testada em aparelho. Antes: 2.26 (IAs OpenRouter e Personalizada, busca nos ajustes, emoji nas notas, calar ao gravar voz).

## Próximo Passo
Testar a tela em aparelho com TalkBack; pôr um aviso de "respondeu a fulano" opcional; decidir se o modo ausente deve ter horário.
