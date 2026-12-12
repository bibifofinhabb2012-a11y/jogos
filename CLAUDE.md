# Repositório de jogos acessíveis

Jogos feitos para quem joga com leitor de tela. A pessoa que pede e testa os jogos é cega, usa TalkBack no Android e conversa em português do Brasil. Acessibilidade não é extra: todo elemento precisa funcionar só com som e texto.

Antes de mexer no Meu Bebê, leia `meu-bebe/ANOTACOES.md`: tem a estrutura do jogo, como publicar o APK, as restrições do ambiente, o que já existe e o que ficou combinado para depois.

## Caderno de ideias

A pessoa guarda ideias para depois em `CADERNO.md`.
- "Anote …" (ou "anota", "põe no caderno"): acrescente a ideia lá, com a data e o app, sem fazer nada além de anotar.
- "Mostre as ideias" ou "leia o caderno": mostre o caderno inteiro na tela, organizado por app.
- Quando uma ideia for feita, passe-a para "Feitas", com a versão em que entrou.

## Regras rápidas

- **Memória entre conversas = os arquivos, não o chat.** Antes de mexer num app, leia o `ANOTACOES.md` dele (começa com um **Resumo** curto: o que é, tecnologia, fonte da verdade, versão e fluxo). O que vale para todos os apps (acessível e bonito, aparência e barras do sistema, IA, compilar/assinar, documentação) está em `CONVENCOES.md`, na raiz — leia-o ao começar um app ou ao portar algo de um app para outro ("a mesma aparência do Ânima no Atendente").
- **Nunca compile sem a pessoa mandar.** Compilar = qualquer push que dispare um fluxo de APK ou de Windows (push na `main` ou na pasta do app). Sem a ordem "compile" (ou parecida) na mensagem, faça os commits com `[skip ci]` e não mande para a `main`. Se ela esquecer de mandar, espere: vale só quando ela pedir.
- Repositório de trabalho: `bibifofinhabb2012-a11y/jogos` (o original, público): é nele que se mexe e se envia (`origin`). O `elliphas/apps` (privado, de outra pessoa) é uma cópia: o fluxo "Copiar do repositório original" (`.github/workflows/copiar-do-original.yml`, só roda lá) traz a `main` do original uma vez por dia, às 6h17 de Brasília, e vale a versão do original quando a mesma linha mudou nos dois. Para copiar mudanças em `.github/workflows/`, o fluxo precisa do segredo `COPIA_TOKEN` no `elliphas/apps` (token da conta elliphas com Contents e Workflows em leitura e escrita); sem ele, a cópia falha quando um fluxo muda, e dá para copiar pela sessão do Claude, que envia direto. Para copiar na hora: Actions do `elliphas/apps`, esse fluxo, "Run workflow". Os APKs chegam lá prontos em `downloads/`. Os fluxos de APK só podem ser disparados à mão quando estão na `main`; nas outras branches, rodam com push na pasta do app.
- Fonte da verdade do Meu Bebê: `meu-bebe/web/meu-bebe.html`. Copie para `meu-bebe/app/src/main/assets/index.html` em toda mudança.
- Cada versão nova: suba `versionCode` e `versionName` em `app/build.gradle` do app, faça push na `main` e mande o link da execução do GitHub Actions (item `<app>-apk`).
- Sons novos do Meu Bebê vão em `meu-bebe/sons/` e entram no jogo com `python3 meu-bebe/ferramentas/embutir_sons.py`. Registre autor e licença nos créditos de "Como jogar".
- Nada de chaves, senhas ou keystores no repositório, mesmo sendo privado: o original é público e cópias podem ser abertas.
- Não suponha o gênero de quem joga nos textos.
- Freesound: a rede da sessão do Claude recebe 403 do Freesound (mesmo com acesso completo). A busca roda no GitHub Actions: fluxo "Buscar sons no Freesound" (`.github/workflows/freesound.yml`), que usa o segredo `FREESOUND_API_KEY` do repositório e salva os candidatos na branch `sons-candidatos`, com `creditos.json`. Depois, puxe a branch, passe no classificador e mande para ela só os melhores.

## Os apps

Antes de mexer em qualquer um, leia o `ANOTACOES.md` dele (o Resumo no topo diz tudo: versão, tecnologia, fluxo, o que falta). APKs assinados pela frase `VOZ_FRASE` (exceto onde o `ANOTACOES.md` disser outra coisa); link direto em `downloads/`.

- **Meu Bebê** (`meu-bebe/`): o jogo original; página em `web/`, item `meu-bebe-apk`.
- **Simulador de Vida** (`simulador-de-vida/`): computador, C++; compila para Windows no fluxo `simulador-windows.yml` (item `simulador-de-vida-windows`); aqui, testa-se com `--roteiro`.
- **Estúdio Subliminal** (`estudio-subliminal/`): criar áudios subliminais; fonte em `web/` (lida como assets); item `estudio-subliminal-apk`.
- **Voz Inteira** (`voz-inteira/`): ligação de voz com som cru (Opus até 510 kbps); item `voz-inteira-apk`; assinatura fixa derivada de `VOZ_FRASE` (confira `chave.txt` no artefato antes de publicar); Windows em `pc/` (fluxo `voz-inteira-pc.yml`) e servidor de nomes em `nomes/` (Cloudflare, segredo `CLOUDFLARE_API_TOKEN`).
- **Linear Video**, antes Cena Falada (`cena-falada/`; nome mudou na 2.7, pasta, pacote, fluxo e programa de Windows seguem com o antigo): gravador e editor de vídeo e áudio, Android com Java (CameraX, Media3, ML Kit) e interface em `web/`; atualiza-se sozinho por `downloads/cena-falada.json`; item `cena-falada-apk`; Windows em `pc/` (fluxo `cena-falada-pc.yml`, release `cena-falada-pc`). O Android SDK pode ser instalado na sessão para compilar aqui.
- **Ânima**, antes Tarot Acessível (`tarot-acessivel/`; nome mudou na 1.8, pasta, pacote e fluxo seguem com o antigo): tarot virtual; fonte em `web/`; item `tarot-acessivel-apk`; mesa para o consulente em `mesa/` (fluxo `anima-mesa.yml`, segredo `CLOUDFLARE_API_TOKEN`); Windows em `pc/` (fluxo `anima-pc.yml`) e versão de teste em `pc-tauri/` (`anima-pc-tauri.yml`), separada até ser aprovada.
- **Lançador Acessível** (`lancador/`): tela inicial do Android para TalkBack, com a assistente Ágata, o Ajudante, o Shizuku e o Atendimento; Java puro, sem WebView (as ações do TalkBack precisam de views nativas); item `lancador-apk`. O `ANOTACOES.md` dele é grande: leia o Resumo e vá ao assunto que a tarefa pede.
- **Atendente** (`atendente/`; nome provisório: quando a pessoa disser "Atendente", é este): bot de atendimento no WhatsApp rodando no celular, com painel em WebView; o bot em `bot/` (`npm test`); item `atendente-apk`; mudanças no bot chegam pelo fluxo `atendente-programa.yml` (`downloads/atendente-programa.zip`). **Os dois fluxos contam como compilar.**
- **Orfeu** (`orfeu/`): app de vozes (Android e Windows); página em `web/`, Java em `app/`; item `orfeu-apk`; Windows em `pc/` (fluxo `orfeu-pc.yml`, release `orfeu-pc`).
- **Figurinhas Acessíveis** (`figurinhas/`; nome provisório): figurinhas do WhatsApp com descrição para leitor de tela; fonte em `web/`; item `figurinhas-apk`.
- **Dobi** (`dobi/`): mensageiro acessível (Telegram e, bem depois, WhatsApp) ligado à Ágata; Java puro, views nativas, pacote `br.dobi.app`; item `dobi-apk`. **Ainda não conecta de verdade** (falta a biblioteca nativa do TDLib e as chaves); sem ela cai na demonstração. O WhatsApp é fase 2, por biblioteca não oficial que fere os termos e pode derrubar o número: só o aviso por ora.
