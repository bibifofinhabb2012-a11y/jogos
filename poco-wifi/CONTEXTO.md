# Poco Wifi

Programa para Windows (NVDA): manda e traz arquivos, controla o celular, copia relatório de erro e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Instalação, pareamento e envio confirmados no uso real. Novo, ainda sem teste no PC: trazer arquivos novos (D:\Poco), mandar texto ou link, controle pelo teclado (scrcpy), relatório de erro (D:\Poco\erros) e faxina (desinstalar apps próprios).

## Próximo Passo
Testar os botões novos no PC.
