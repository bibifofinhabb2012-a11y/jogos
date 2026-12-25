# Rádio Acessível — contexto
- **O que faz:** programa rádios Baofeng pelo cabo: ler, backup, editar canais, desbloquear faixas (só UV-5R clássico), canais de aviação (5RM, 5RH, Mini) e gravar conferindo. Nome provisório.
- **Tecnologia:** página em `web/`, a mesma no PC (Web Serial no Edge/Chrome) e no Android (WebView, `br.radiouv5r.app`, usb-serial-for-android). GPL v3 (protocolo portado do CHIRP).
- **Arquivos principais:** `web/radio.js` (protocolo e memória), `web/porta.js` (cabo), `web/app.js` (telas), `app/src/main/java/br/radiouv5r/app/MainActivity.java`.
- **Testes:** `node radio-uv5r/ferramentas/testar.js` (protocolo) e `node radio-uv5r/ferramentas/testar_tela.js` (telas), ambos com rádio de mentira.
- **PC:** `python3 radio-uv5r/ferramentas/gerar_pc.py` refaz `radio-acessivel-pc.html` depois de mexer em `web/`.
- **Fluxo:** `radio-uv5r-apk.yml`, `downloads/radio-uv5r.apk`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.1 pronta na branch. Ainda não compilada na main (sem APK assinado nem atualização automática). APK de teste, de depuração, entregue na conversa: desinstalar antes de instalar o oficial.
Conferido com o driver do CHIRP nas quatro famílias (leitura e canais). NÃO testado: rádio real, cabo real, TalkBack, NVDA, gravação aceita pelo aparelho.

No PC, o primeiro teste real deu "não respondeu à saudação" (porta tida como COM3, modelo desconhecido). A página agora recusa porta que não é USB, diz o chip do cabo e tem o botão Escolher outra porta.

## Próximo Passo
Testar no rádio real: primeiro só Ler o rádio (não grava nada), ver o modelo anunciado e guardar o backup. Depois gravar um canal. Se der certo, "compila".
