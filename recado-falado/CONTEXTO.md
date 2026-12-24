# Recado Falado

Appzinho Android (Java, sem bibliotecas): o Poco Wifi manda um texto pelo adb e o celular mostra e fala em volume de alarme, mesmo com o TalkBack desligado.
`am start -n br.recadofalado.app/.RecadoActivity --es b64 <texto em base64>`. A atividade exige a permissão DUMP, que só o adb tem.
Sem atualização própria: instala e atualiza pelo Poco Wifi ("Atualizar meus apps").

## Estado Atual
Versão 0.1, compilada pelo fluxo `recado-falado-apk`. Não testado no celular.

## Próximo Passo
Instalar pelo botão Recado falado do Poco Wifi e mandar um recado.
