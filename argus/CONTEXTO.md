# Argus

App Android (Java nativo, sem bibliotecas) que serve de olhos para testar outros apps: anota as telas, acha problemas de acessibilidade, captura imagem e gera um relatório para mandar ao assistente. Também obedece ao Poco Wifi pelo adb. Nome provisório.
Sem atualização própria: instala e atualiza pelo Poco Wifi.

## Arquivos (`app/src/main/java/br/argus/app/`)
- `OlhoService`: serviço de acessibilidade; eventos, teste, captura, toques, notificação e botão de acessibilidade.
- `Leitor`: árvore de acessibilidade vira lista de `Item`, na ordem de leitura. `Analise`: regras de problemas e comparação de telas. `Teste`: o relatório. `Restritos`: apps de banco e pagamento. Os três últimos e `Item` não usam Android e rodam no PC.
- `Pasta`: grava em Download/Argus e guarda o último. `PcProvider`: comandos do PC.
- Telas: `MainActivity`, `EscolherActivity`, `RelatorioActivity`, `MenuActivity` (botão de acessibilidade), `Visual`.
- Fluxo: `argus-apk.yml`.

## Estado Atual
Versão 0.1 compilada e publicada em downloads/argus.apk, ainda não instalada. Antes passaram aqui: recursos e manifesto (aapt2), Java (javac e d8, API 35) e as regras puras. Nada foi testado em celular.
- 0.1 no Poco (25/12): instalou e testou; uma leitura de tela falhou e "limpar tudo" nos recentes desligou o serviço. 0.2 (na branch, sem compilar) tenta corrigir os dois.

## Próximo Passo
Instalar pelo Poco Wifi, ligar na acessibilidade e fazer um teste completo. Conferir no HyperOS: abrir o app e o menu a partir do serviço, a fala dos avisos pelo TalkBack e a captura.
