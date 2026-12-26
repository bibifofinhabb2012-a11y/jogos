# Poco de Bolso
- **O que faz:** o Poco Wifi no próprio celular, para TalkBack: atualiza os apps do repositório, instala APK, cuida de apps, erros, som, tela, arquivos, comandos e rotinas, com o Shizuku quando precisa do poder do adb. Tem conector do Claude (relatórios e comandos sugeridos).
- **Tecnologia:** Java nativo, uma Activity com pilha de páginas (`Tela.java`), sem serviço de acessibilidade de propósito (bancos). Pacote `br.pocodebolso.app`. Única biblioteca: Shizuku.
- **Arquivos** (`app/src/main/java/br/pocodebolso/app/`): `MainActivity` (início, Shizuku, modo banco), `Tela` e `Visual` (motor das telas), `Shell` (Shizuku), `Poder` (configurações, perfis, banco, TalkBack), `Leitores` (lê as respostas e julga comandos), `Mascara` (esconde dados pessoais), `Atualizador`, `Instalador`, `Apps`, `Erros`, `Celular`, `Arquivos`, `Rotinas`, `Claude`, `Autoteste`, `GuardaService`.
- **Servidor:** `conector/` (Worker `poco-de-bolso-conector`, uma caixa por chave, tudo some em 7 dias).
- **Fluxos:** `poco-de-bolso-apk.yml`, `poco-de-bolso-conector.yml`. **Testes:** `bash poco-de-bolso/testes/testar.sh`.

## Regras do app
- Nenhum comando do Claude roda sem o toque em Executar. Nada vai ao servidor sem prévia.
- `Leitores.perigo`: só passa sem aviso o que `soLe` reconhece como leitura. Comando novo que só lê entra lá, com teste.
- Apps em uso como leitor de tela, voz, teclado ou tela inicial nunca são parados, desligados ou desinstalados (`Apps.protegidos`).
- As versões são lidas pelo commit da main, nunca pelo endereço `main`, que o GitHub guarda por uns minutos.

## Estado Atual
**1.0 (26/12/2026), não testada no aparelho:** tudo escrito de uma vez. Passaram aqui: compilação com o android.jar 35, testes de lógica e do conector. Nada rodou em celular: telas com TalkBack, Shizuku, HyperOS, instalação, modo banco, guarda do TalkBack e blocos.

## Próximo Passo
Instalar, ligar o Shizuku, Dar as permissões de uma vez, rodar o Autoteste e mandar o relatório pelo conector.
