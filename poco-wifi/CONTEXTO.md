# Poco Wifi

Programa para Windows (NVDA): manda e traz arquivos, controla o celular, copia relatório de erro e instala ou atualiza APKs pela rede, com o adb (depuração por Wi-Fi).

- `instalar-poco-wifi.cmd`: arquivo único (instalador e programa em PowerShell). Instala em D:\PocoWifi, baixa o platform-tools e cria atalhos na área de trabalho e em "Enviar para".
- `testar.ps1`: testa a lógica com adb falso (`pwsh poco-wifi/testar.ps1`).
- Lista de apps: `downloads/*.json` do GitHub, pacote lido de `<nome>/app/build.gradle`; app cuja pasta tem outro nome fica de fora.

## Estado Atual
Janela principal em grupos (Arquivos, Apps, Celular, Filha, Ajustes, Parear). Tudo que é automático começa desligado e roda pela tarefa agendada PocoWifiVigia (15 min). Confirmados no uso real: parear, enviar, controlar, relatório de erro, diagnóstico (o Poco informa Android 17).
Sem teste no PC nem no celular: todo o resto, principalmente TalkBack liga/desliga, modo filha, liberar espaço (apaga só depois de conferir md5), devolver tudo, Ajustes e automático.
Recado falado usa o app `recado-falado/` (sem teste). Fora: descrever foto por IA (serviço pago), comando por voz no PC, desligar internet no modo noite (derrubaria o adb), restaurar dados internos de apps, apps do sistema.

## Próximo Passo
Testar grupo a grupo, começando por TalkBack e notificações.
