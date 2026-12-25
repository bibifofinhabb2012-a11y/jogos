# Poco Wifi

Programa para Windows (NVDA): manda e traz arquivos, controla o celular, copia relatório de erro e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Janela principal com grupos abrindo dentro dela. Confirmados no uso real: parear, enviar, controlar, relatório de erro, diagnóstico (o Poco informa Android 17).
Sem teste no PC nem no celular, feito em 24/12: explorador (caixas de marcar, busca, maiores, pastas favoritas, trazer compactado), sincronizar, Segundo Espaço (só investiga), instalação avançada e por link, desinstalar mantendo dados, apps de fábrica, bloquear bancos, modo visita, bateria, animações, avisos falados e de conexão, alerta de armazenamento, duplo clique em APK, atalhos, contatos favoritos, número já preenchido, código de verificação, copiar notificação, copiar do celular (scrcpy sem imagem), rotinas, fila de envio, recado com a voz, repetidos, relatório da semana, álbum de música, procurar comando, favoritos, F1 como manual, guardar e restaurar configuração, voz do NVDA, sons, atualizar pelo botão (baixa desta branch: $Atualizacao).
"Mostrar o armazenamento ao assistente" (25/12, sem teste): pastas, APKs, maiores arquivos e cache, copiado para colar.
"Quem usa a memória" agora copia o relatório da RAM, com os apps em cache (25/12, sem teste).
Apps de fábrica (25/12, resposta do Poco): "Cannot disable system packages" e "only root can delete system app". Sem root, o adb não desliga nem remove app de sistema (MSA, analytics, Facebook, GetApps); os que não são de sistema funcionam. Não insistir; alternativa não feita: appops RUN_ANY_IN_BACKGROUND ignore.
Grupo Caderno (sem teste): ideia vira issue (chave só de Issues, cifrada em D:\PocoWifi), ouvir, buscar, contar, prioridade, lembrete, rascunho de erro, histórico, sorteio. Para passar ao CADERNO.md ("puxa as ideias"): issues abertas só de quem é dono do repo (título "Ideia (App):", "Prioridade:" ou "Erro (App):"), anotar e fechar a issue.
Grupo Técnico (sem teste): memória por app, ligar Shizuku, permissão do MacroDroid, recompilar apps, proteger da economia de bateria, diário de um app (logcat por uid), 60/120 Hz, calor.
Grupo Argus (app `argus/`, 0.1 publicada em downloads): instalar e ligar, ver e tocar na tela, teste de app e relatório em D:\Poco\argus. Protocolo: `content read` em content://br.argus.app.pc.
Instalar o Argus deu INSTALL_FAILED_USER_RESTRICTED com "Instalar via USB" ligado (25/12): agora o APK vai para Download e a instalação é no celular. Sem teste.
Salvar ajustes dava "Tarefa automática: Acesso negado" (25/12): se o Agendador negar, a vigia vira um laço (`vigia-laco.vbs`) pela chave Run do usuário. Sem teste.
Também sem teste: TalkBack liga/desliga, modo filha, liberar espaço, devolver tudo, automático, recado falado.
Os botões "Enviar arquivos" e "Trazer arquivos novos" saíram (o explorador cobre; "Enviar para" do Windows continua).
Fora: espiar arquivo sem trazer, celular como unidade no Explorador, foto por IA, voz no PC, internet no modo noite, dados internos de apps.

Menus reorganizados (25/12, sintaxe e testar.ps1 ok, sem teste no Windows), valendo sobre os nomes de grupo acima: Arquivos, Apps, Celular, Emprestar (junta Filha, visita e bloqueios), Saúde e espaço, Testes (com o Argus), Ideias.

Regra do programa (25/12): tela de relatório já sai copiada (`Escolher-Item` com Fechar, `Abrir-Relatorio`, `Copiar-Relatorio`). Tela nova de relatório usa um deles. Sem teste no Windows.

"Raio X completo do sistema" (Saúde e espaço, 25/12, sem teste): dumpsys, ajustes e logcat em D:\Poco\raiox, zip copiado para colar; bugreport opcional. Contém dados pessoais, nunca no git.

## Próximo Passo
Testar no PC: abrir a janela, voz do NVDA, explorador e atalhos; mandar o erro que aparecer.
