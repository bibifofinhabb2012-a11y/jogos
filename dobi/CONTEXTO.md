# Dobi — contexto
- **O que faz:** mensageiro acessível para TalkBack: cliente de Telegram e, bem depois, WhatsApp, ligado à Ágata (ler, resumir, ajudar a responder; avisos falados).
- **Tecnologia:** Java puro, views nativas (sem WebView), pacote `br.dobi.app`. Núcleo trocável (`Nucleo`) e fábrica `Mensageiros`.
- **Integra com:** Lançador/Ágata (avisos de mensagem por notificação); Telegram pelo TDLib; WhatsApp só por biblioteca não oficial (fere os termos, pode derrubar o número).
- **Arquivos principais** (`app/src/main/java/br/dobi/app/`): `MainActivity`, `Mensageiros`, `Nucleo`, `NucleoTdlib`, `NucleoDemo`, `NucleoWhatsapp`, `Config`, `Agata`, `ServicoConexao`.
- **Fluxo:** `dobi-apk.yml`, item `dobi-apk`, `downloads/dobi.apk`. Versão em `app/build.gradle`.
- **Detalhe:** `ANOTACOES.md`. Padrões: `_padroes/acessibilidade.md`.

## Estado Atual
Versão 0.2. Telegram e WhatsApp na arquitetura, mas **não conecta de verdade**: falta a biblioteca nativa do TDLib (`libtdjni.so`) e as chaves `api_id`/`api_hash` (só no aparelho). Sem ela cai na demonstração ("Testar sem internet", código 12345).

## Próximo Passo
Pôr o TDLib no build e conferir o `NucleoTdlib` em aparelho (fase 1, Telegram).
