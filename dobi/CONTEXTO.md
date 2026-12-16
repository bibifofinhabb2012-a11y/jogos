# Dobi — contexto
- **O que faz:** mensageiro acessível para TalkBack: cliente de Telegram e WhatsApp, ligado à Ágata (ler, resumir, ajudar a responder; avisos falados).
- **Tecnologia:** Java puro, views nativas (sem WebView), pacote `br.dobi.app`. Núcleo trocável (`Nucleo`) e fábrica `Mensageiros`.
- **Integra com:** Lançador/Ágata (avisos de mensagem por notificação); Telegram pelo TDLib; WhatsApp só por biblioteca não oficial (fere os termos, pode derrubar o número).
- **Arquivos principais** (`app/src/main/java/br/dobi/app/`): `MainActivity`, `Mensageiros`, `Nucleo`, `NucleoTdlib`, `NucleoDemo`, `NucleoWhatsapp`, `Config`, `Agata`, `ServicoConexao`.
- **Fluxo:** `dobi-apk.yml`, item `dobi-apk`, `downloads/dobi.apk`. Versão em `app/build.gradle`.
- **Detalhe:** `ANOTACOES.md`. Padrões: `_padroes/acessibilidade.md`.

## Estado Atual
Versão 0.5 (0.4 + histórico e anti-apagar do Telegram e pedido de bateria; 0.4 = 0.3 + gravar/enviar nota de voz no WhatsApp: `Gravador`, tela de revisar, `POST /audio/:id`; não testado em aparelho). WhatsApp: ponte Node.js + Baileys (`bot/`, porta 38160, token) dentro do app; entrada por código de pareamento; lê/recebe/envia texto, guarda apagadas. TDLib: compilado no CI (`tdlib-android.yml` → release `tdlib-android`) e embutido pelo `dobi-apk.yml`. **Nada rodou ainda em aparelho** (Baileys, TDLib por reflexão); testes só da ponte (`npm test`) e `javac`. Telegram precisa das chaves `api_id`/`api_hash` coladas no app. Trazidos da branch `claude/friendly-tesla-cr3340` (12/12/2026): histórico do Telegram (`GetChatHistory`), anti-apagar do Telegram, avisos de login extra (e-mail, registro) e pedido de isenção de bateria na abertura.

## Próximo Passo
Testar em aparelho: pareamento do WhatsApp e login do Telegram; corrigir o que aparecer. Depois: ouvir nota de voz recebida, nota de voz no Telegram.
**Portar da branch `claude/friendly-tesla-cr3340`** (só isto; o resto da branch já está na main ou foi superado): `ServicoBot.java` (reinício do Node com espera crescente de 10 s a 5 min, receiver de `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED`, WakeLock, saída em `files/registro-whatsapp.txt`) e a permissão `RECEIVE_BOOT_COMPLETED`. Hoje, na main, se o Node morrer ou o celular reiniciar, o WhatsApp só volta ao abrir o app. Adaptar ao `NucleoWhatsapp`/`ServicoConexao`, sem trazer `whatsapp.js`/`util.js`.
