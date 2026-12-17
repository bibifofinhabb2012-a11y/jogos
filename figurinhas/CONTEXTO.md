# Figurinhas Acessíveis — contexto
- **O que faz:** cria figurinhas do WhatsApp com descrição para leitor de tela (foto, GIF, figurinha, quadro ou trecho de vídeo), pacotes, recebidas descritas; IA com Gemini ou Groq. Nome provisório.
- **Tecnologia:** página em `web/` lida como assets em WebView; Java em `app/` (`br.figurinhas.app`).
- **Integra com:** WhatsApp (provedor de pacotes); Lançador lista em Mais apps e descreve figurinhas recebidas.
- **Arquivos principais:** `web/index.html`, `web/figurinhas.js`, `app/src/main/java/br/figurinhas/app/MainActivity.java`, `Pacotes.java`, `Provedor.java`, `WebP.java`, `IA.java`.
- **Fluxo:** `figurinhas-apk.yml`, item `figurinhas-apk`, `downloads/figurinhas.apk`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.1. Figurinha com som não existe aqui (limite do WhatsApp para pacotes de terceiros).

## Próximo Passo
(a preencher)
