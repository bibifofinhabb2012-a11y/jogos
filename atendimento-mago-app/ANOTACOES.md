# Atendimento do Mago: o app próprio (Android)

O bot do Mago (Node.js, branch `atendimento-mago`, pasta `atendimento-mago/`) rodando dentro de um app, sem Termux.

## Como funciona

- **Node.js:** é o `nodejs-lts` do Termux, para arm64. Precisa do Node 22 ou mais novo, por causa do `node:sqlite`; o nodejs-mobile ainda está no 18.
  - `ferramentas/node_android.py` baixa os pacotes no fluxo do GitHub, porque a sessão do Claude não alcança o packages.termux.dev.
  - O `bin/node` vai para `jniLibs/arm64-v8a/libnode.so`, a única pasta de onde o Android deixa um app rodar um programa.
  - As bibliotecas de que ele precisa vão para a mesma pasta. As que não terminam em `.so` recebem `.so` no fim (por exemplo, `libicuuc.so.76.so`).
  - Também saem dali `assets/node.txt` (a versão) e `assets/cacert.pem` (os certificados).
- **Ao abrir:** `Node.preparar()` abre o `assets/programa.zip` em `files/programa`. Também cria em `files/nodelib` os atalhos com o nome que o node procura (`libicuuc.so.76` → `.../lib/arm64/libicuuc.so.76.so`).
  - Isso é refeito quando muda a versão do app, o programa ou o Node.
  - O node roda com `LD_LIBRARY_PATH=nodelib:pasta-de-bibliotecas`, e também `TZ`, `TMPDIR`, `HOME`, `SSL_CERT_FILE` e `NODE_EXTRA_CA_CERTS`.
  - O gradle tem `useLegacyPackaging true` e `keepDebugSymbols`, e o manifesto `extractNativeLibs="true"`. Assim as bibliotecas ficam como arquivos de verdade, inteiras.
- **Programa:** o fluxo pega a pasta `atendimento-mago` da branch `atendimento-mago` e roda `npm ci --omit=dev`. Tira o `sharp` e o `@img`, que são opcionais e de computador, e também `test/` e `instalador/`.
  - O resultado vira `assets/programa.zip`, com o commit em `programa.txt`.
  - Mudou o bot? Compile o app de novo: suba a versão e escreva as novidades.
- **Dados:** ficam em `files/dados` (`PASTA_DADOS`): banco `mago.db`, conexão do WhatsApp. Não são apagados nas atualizações. O `allowBackup` está desligado, porque a sessão do WhatsApp não deve ir para backup.
- **Serviço (`Servico.java`):** serviço em primeiro plano do tipo `specialUse`. O `dataSync` teria limite de 6 horas no Android 15, e o `specialUse` pode ligar ao ligar o celular.
  - Mantém uma notificação "Mago ligado e atendendo", com o botão Desligar.
  - Segura um wake lock parcial e roda `node src/index.js` na porta 38150, só em 127.0.0.1.
  - Se o programa cair, liga de novo depois de 10 s, esperando mais a cada queda seguida (até 5 min).
  - A saída vai para `files/registro.txt` (até 1 MB).
  - Liga sozinho quando o celular liga e depois de uma atualização, se estava ligado (`Servico$Ligou`).
- **Tela (`MainActivity.java`):**
  - Na primeira vez, pede notificações e depois que o app fique fora da economia de bateria.
  - Mostra um formulário nativo com o que o instalador do Termux perguntava. Ele roda `scripts/usuario.js` (a senha vai em `SENHA_PAINEL`, não na linha de comando) e `scripts/ajustes.js`.
  - Depois mostra o estado do Mago (região viva), os botões Ligar/Desligar, Recarregar e Mais opções, e o painel num WebView em `http://127.0.0.1:38150/`.
  - Mais opções tem Registro, Permissões, Procurar atualização, Refazer a configuração inicial e Sobre.
  - Links que não são do painel (wa.me) abrem fora do app. `http` só é permitido para 127.0.0.1 e localhost (`res/xml/rede.xml`).
- **Atualização (`Atualizar.java`, a mesma do Lançador):** lê `downloads/atendimento-mago.json` a cada 6 h, ao abrir. Mostra o botão "Atualizar para a versão X", baixa, confere o sha256 e a assinatura, e instala pelo PackageInstaller. Só na primeira vez o Android pergunta.

## Compilar

- Fluxo `.github/workflows/atendimento-mago-apk.yml`, item `atendimento-mago-apk`. Roda com push em `atendimento-mago-app/**` ou à mão, na `main`.
- Assinatura fixa derivada do segredo `VOZ_FRASE`, pelo `ferramentas/chave_assinatura.py`, com sal e apelido (`mago`) próprios.
  - Confira a impressão digital em `chave.txt` no artefato.
  - Depois da primeira versão, ponha essa impressão no passo "Pôr o APK em downloads/" do fluxo, como no Lançador, para só a chave de sempre ir para `downloads/`.
- Link direto: `downloads/atendimento-mago.apk`.
- Para conferir o Java aqui: `javac` contra o `android-all.jar`, com um `R` de mentira que só tenha `drawable.ic_notificacao`.

## Riscos ainda não testados no celular

- O node do Termux foi feito para o prefixo `/data/data/com.termux/files/usr`. Os caminhos que importam (temporários e certificados) estão nas variáveis de ambiente, mas algo pode procurar lá.
- Atalhos (symlinks) em `files/` apontando para a pasta de bibliotecas: o SELinux costuma deixar ler, mas só o celular confirma.
- Se o node não abrir, o Registro mostra o erro.

## Para depois

- Importar os dados do Mago como ficha no Atendimento do Lançador (a pessoa disse "vejo isso depois").
