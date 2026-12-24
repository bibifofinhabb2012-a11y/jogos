# Poco Wifi

Programa para Windows (NVDA): manda e traz arquivos, controla o celular, copia relatório de erro e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Diagnóstico confirmado no uso real (o Poco informa Android 17).
Novo, sem teste no PC: tela "apps, permissões e faxina" (detalhes, permissões, parar, segundo plano, desativar, apagar dados, desinstalar; protege leitor, voz, teclado e tela inicial), diagnóstico no Bloco de Notas, limpar cache, e releases do GitHub (Kendra, Orfeu Phonon) na instalação e atualização. Fora: apps do sistema.
Botão novo "o que está aberto agora" (nomes dos apps via scrcpy --list-apps), sem teste no PC.
Instalação, pareamento, envio e relatório de erro confirmados no uso real; o relatório agora filtra o ruído e conta travamentos por app, com data e aviso de erro anterior à versão instalada. Controle pelo teclado confirmado no uso real, com o som do TalkBack saindo no PC. Novo, ainda sem teste no PC: trazer arquivos novos (D:\Poco), mandar texto ou link, controle pelo teclado (scrcpy), e faxina (desinstalar apps próprios).

## Próximo Passo
Ainda só conversa, nada feito. Ideia de quem desenvolve: botões em grupos (Arquivos, Apps, Celular, Filha) e tela de Ajustes que liga e desliga cada função (backup automático começa desligado).
Candidatas aprovadas: ligar/desligar TalkBack (com volta garantida pelo PC), notificações no PC, bloquear anúncios por DNS, achar o celular, gravar tela e captura, celular como microfone/câmera, animações, modo filha, backup, liberar espaço com conferência, guardar APKs, testar apps, tempo de tela, ligar/abrir conversa, alarme e timer, ajustes rápidos.
