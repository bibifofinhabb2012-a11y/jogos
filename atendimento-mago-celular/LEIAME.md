# Atendimento do Mago no celular (Termux)

O Atendimento do Mago (programa na branch `atendimento-mago`) roda no Windows, num servidor Linux ou num celular Android, pelo app Termux. Aqui está o instalador para o celular. Ele faz as mesmas perguntas do instalador do Windows e deixa tudo pronto. O programa vem da branch `atendimento-mago`.

## Antes

1. Instale o **F-Droid** (loja de apps livre): no navegador do celular, abra `f-droid.org` e toque em Baixar o F-Droid. O Android pede para permitir instalar apps do navegador: permita.
2. No F-Droid, procure e instale **Termux** e **Termux:Boot**. Não use o Termux da Play Store: aquele é velho e não atualiza.
3. Abra o Termux:Boot uma vez. Só abrir e fechar: é isso que libera o assistente a ligar sozinho quando o celular liga.
4. No Poco (HyperOS): Configurações, Apps, Gerenciar apps, Termux. Em Economia de bateria, escolha **Sem restrições**. Ligue também o **Início automático**. Faça o mesmo com o Termux:Boot. Sem isso, o HyperOS fecha o Termux com a tela desligada e o assistente para de responder.

## Instalar

Abra o Termux, cole a linha abaixo e tecle Enter:

```bash
curl -fsSL https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/friendly-tesla-cr3340/atendimento-mago-celular/termux.sh | bash
```

O instalador pergunta:

- o seu nome, o usuário e a senha do painel (a senha não aparece enquanto você digita);
- o seu WhatsApp;
- o nome e o WhatsApp do Mago;
- os dados do Pix;
- se quer um endereço do painel na internet.

Depois, ele instala o Node.js, baixa o programa, liga o assistente e abre o painel no navegador. Leva uns 10 minutos.

Se a tela do Termux parecer parada, é o download: espere.

## Conectar o WhatsApp (no mesmo celular)

O celular não consegue ler o próprio QR, então use o código:

1. No painel (o navegador abre sozinho em `localhost`), entre com o usuário e a senha.
2. Abra **WhatsApp** no menu do painel. Digite o número do Mago e toque em **Gerar código**.
3. Anote o código de 8 letras. Abra o WhatsApp e toque em Mais opções. Depois: Dispositivos conectados, Conectar dispositivo, Conectar com número de telefone. Digite o código.
4. No painel, abra **Contatos** e marque como pessoais a família e os amigos.

O WhatsApp continua funcionando normal no celular. O assistente entra como um aparelho conectado, como o WhatsApp Web.

## Comandos

Digite no Termux:

- `mago-ligar`: liga o assistente. Pode fechar o Termux depois: a notificação do Termux fica, e ele continua rodando.
- `mago-desligar`: desliga.
- `mago-painel`: abre o painel no navegador.
- `mago-registro`: mostra as últimas linhas do registro, para ver erros.

Com o Termux:Boot, o assistente liga sozinho quando o celular liga. Para atualizar o programa, rode a mesma linha do curl de novo. Pedidos, ajustes, usuários e a conexão do WhatsApp continuam como estão.

Tudo fica em `~/AtendimentoMago`, dentro do Termux. Desinstalar o Termux apaga tudo, inclusive a conexão do WhatsApp.

## Cuidados

- **Use um só.** Ou o Atendimento do Mago, ou o Atendimento dos clientes do Lançador (1.7). Os dois ligados respondem o mesmo cliente duas vezes.
- **Bateria.** O programa fica acordado o tempo todo (`termux-wake-lock`). No Poco isso gasta pouco, mas o celular precisa dormir na tomada de vez em quando.
- **Conexão não oficial.** O programa usa o Baileys, uma conexão com o WhatsApp que não é oficial. O WhatsApp pode desconectar ou, em casos raros, bloquear números que mandam muitas mensagens automáticas. Responder clientes que escreveram primeiro é o uso mais seguro. Não use para mandar mensagens em massa.
- **Painel.** Sem o endereço na internet, o painel só abre neste celular (`localhost`). Com o endereço, o link muda toda vez que o assistente liga de novo. O jeito de entrar de fora é o Mago escrever `painel` na conversa dele com ele mesmo.

## Testado

O instalador foi testado num Linux comum, simulando o Termux (`MAGO_TESTE=1`): perguntas, download, `npm ci`, criação dos usuários, ligar, painel respondendo, desligar e atualizar. No Termux de verdade, falta conferir:

- a versão do Node.js do pacote `nodejs-lts` (precisa ser 22.13 ou mais nova, com `node:sqlite`; se não for, o instalador troca para `nodejs`);
- o `cloudflared` do Termux;
- o Termux:Boot no HyperOS.

As peças do programa não precisam de compilação: o Baileys usa WebAssembly, e o `sharp`, que é opcional, fica de fora no Android.
