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
Teste real no PC (25/12/2026): LEITURA OK num UV-5R clássico, firmware N5R2407BFB297, cabo CH340 (precisou do driver da WCH). Falta testar gravação no rádio.
Gravação no rádio real (25/12/2026): falhou na saudação depois da leitura (0 de 1 byte). Agora o app espera 3 s, insiste 3 vezes e diz a etapa (antes, no meio ou na conferência). Aguarda novo teste.
Novo (25/12/2026), só família clássica: tela de ajustes (web/ajustes.js, posições conferidas com o CHIRP), rádio virtual com teclado (web/virtual.js), demonstração sem aparelho e, no PC, ouvir pela entrada de áudio (web/extras.js). Nada disso testado no rádio real nem com NVDA. Famílias novas não têm ajustes ainda.
Novo: Revisar o rádio, canais prontos (só escuta) e Arrumar canais (web/canais.js). Conferido com o backup real do rádio (leitura coerente); não testado no aparelho nem com NVDA.
Clássico: VHF pode começar em 118 (pedido do dono, só escuta); abaixo de 136 o app desliga a transmissão em VHF e os canais entram só escuta. Não testado no rádio se ele sintoniza e obedece.
Novo: importar lista de canais em CSV do CHIRP (só escuta por padrão). Testado com as listas de uvrapido.com.br (downloads).
As três listas do uvrapido vêm dentro do app (web/listas.js).
Rádio virtual agora tem varredura, ajuda por menu, visor completo, rádio FM, MONI, botão de gravar, voz própria e gravação dos sons do rádio (web/sons.js; gravados no navegador). Testado só no navegador com microfone e voz falsos. O painel dos sons abre por botão (teste de acessibilidade).
Relato (25/12/2026): no PC com NVDA o virtual não falava nada; por isso a voz própria. Falta confirmar.

## Próximo Passo
Confirmar que o virtual fala no PC e gravar os sons do rádio; depois gravar um canal e um ajuste no rádio real, conferir no aparelho e, se der certo, "compila".
