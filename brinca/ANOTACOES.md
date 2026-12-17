# Brinca

## Resumo (memória rápida)
- **O que é:** app Android acessível para buscar e ouvir/ver vídeos do Pornhub. 3 telas principais: busca, resultados, player; mais favoritos e ajustes.
- **Como funciona:** duas WebViews escondidas (`Site` lê resultados com `web/extrair.js`; o player usa `web/controle.js` sobre o `<video>` da página). A interface é toda nativa.
- **Privacidade:** sem conta, sem envio; histórico e favoritos só em `SharedPreferences`; notificação discreta ("Brinca") por padrão; chacoalhar ou "Silenciar já" pausa e vai para o fundo.
- **Bloqueio:** só `pornhub.com`, `phncdn.com`, `phprcdn.com` (`web/site.json`) carregam; o resto é barrado e listado no relatório.
- **Idade:** confirmação própria na primeira abertura; o cookie de maioridade do site é posto pelo app (`Nav.marcarMaioridade`) e o JS clica no aviso se aparecer.
- **Versão atual:** 0.1. APK `downloads/brinca.apk`, assinado por `VOZ_FRASE`.

## Para conferir no aparelho (0.1)
- Seletores de resultados (`li.pcVideoListItem`, `a[href*=viewkey]`, `.duration`, `.views`) no site real e na versão móvel.
- Se o `<video>` toca sem toque do usuário na WebView e se continua com a tela apagada (serviço de primeiro plano + `MediaSession`).
- Se o site entrega o vídeo em HLS/mp4 que a WebView toca, ou se exige captcha/verificação de idade por região.
- Se o bloqueio por lista de hosts quebra algum servidor de vídeo (aparece em "Endereços bloqueados" no relatório).
- Foco do TalkBack depois de refazer a tela do player (hoje refaz tudo a cada mudança).

## Ideias adiadas
- PIN ou biometria ao abrir; extrator nativo (ExoPlayer) para áudio sem WebView; outros sites.
