# Poco Wifi

Programa para Windows (NVDA): manda e traz arquivos, controla o celular, copia relatório de erro e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Janela principal com grupos abrindo dentro dela. Confirmados no uso real: parear, enviar, controlar, relatório de erro, diagnóstico (o Poco informa Android 17).
Feito em 24/12 e sem teste no PC nem no celular: explorador com caixas de marcar (Enter abre trazendo para D:\Poco), busca e maiores arquivos no mesmo explorador, sincronizar pasta, Segundo Espaço (só investiga), instalação avançada, desinstalar mantendo dados, apps de fábrica (lista fixa), bloquear bancos e lojas (pm suspend), quem gastou bateria, animações, avisos falados (-Acao avisos), duplo clique em APK, atalhos com erro por passo, enviar número para o celular (uma janela com WhatsApp, discador e cancelar), resultado falado pelo NVDA (controllerClient baixado para D:\PocoWifi), sons próprios, bipes de progresso, F1, atualizar pelo botão (baixa desta branch: $Atualizacao).
Também sem teste: TalkBack liga/desliga, modo filha, liberar espaço, devolver tudo, automático, recado falado (app `recado-falado/`).
Fora: espiar arquivo sem trazer (decidido: abrir traz), celular como unidade no Explorador, foto por IA, voz no PC, internet no modo noite, dados internos de apps.

## Próximo Passo
Testar no PC: abrir a janela, voz do NVDA, explorador e atalhos; mandar o erro que aparecer. Depois o resto, grupo a grupo.
