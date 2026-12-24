# Poco Wifi

Programa para Windows (NVDA): manda arquivos para a pasta Download do celular e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Funcionando no PC e no Poco (instalação e pareamento confirmados no uso real). Não testado: envio com a tela bloqueada.

## Próximo Passo
Escolher o que acrescentar (trazer arquivos do celular, relatório de erro dos apps, scrcpy).
