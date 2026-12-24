# Poco Wifi

Programa para Windows (NVDA): manda arquivos para a pasta Download do celular e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em %LOCALAPPDATA%\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Primeira versão. Testada só a lógica com adb falso. Não testado: Windows, janelas com NVDA, adb de verdade, pareamento, lista de apps no GitHub.

## Próximo Passo
Rodar o instalador no PC, parear o Poco e mandar um arquivo.
