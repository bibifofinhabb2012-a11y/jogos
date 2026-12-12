# Convenções entre os apps

O que vale para **todos** os apps do repositório, para ficarem parecidos e eu aplicar igual em qualquer um. Cada app tem o seu `ANOTACOES.md` (com um **Resumo** no topo) para o que é só dele. O `CLAUDE.md` da raiz manda acima de tudo; se algo aqui brigar com ele, vale o `CLAUDE.md`.

Quando a pessoa disser "faça no app X o mesmo que no app Y" (por exemplo, "a mesma aparência do Ânima no Atendente"), o caminho é: ler o Y, ver como ele faz, e **portar a ideia** para o X respeitando a tecnologia de cada um (nem sempre dá para copiar o código: o Lançador e o Orfeu são Java nativo; o Ânima, o Estúdio, o Voz Inteira e o Figurinhas são páginas lidas como assets; o Atendente tem um painel em WebView; o Simulador é C++).

## 1. Diretriz: acessível e bonito

- Quem usa é cega, usa **TalkBack** (Android) ou **NVDA** (Windows) e fala **português do Brasil**. Acessibilidade não é extra: **todo elemento funciona só com som e texto**.
- Cada controle tem rótulo. Cada ação é anunciada (nas páginas, uma região `#status` com `aria-live`; no Java nativo, `falar(...)` / anúncio de acessibilidade; no NVDA, o controller client).
- Nativo (Lançador, Orfeu): **views nativas**, porque as ações do TalkBack precisam delas (nada de WebView onde a ação do leitor importa).
- **Bonito também é diretriz** (não só acessível): a pessoa quer que seja agradável de ver e que dê para **controlar tudo o que aparece ou não**. Toda escolha visual deve ter um ajuste (ligar/desligar, trocar), nunca ficar fixa "porque sim".
- Nos textos, **não supor o gênero** de quem usa nem de quem joga.

## 2. Aparência e barras do sistema (padrão)

O padrão nasceu no Lançador 2.8 (`Visual.aplicarBarras`). Vale para qualquer tela de app Android daqui.

- **Ir até as bordas** (edge-to-edge) e deixar as **barras do sistema transparentes**, com o papel/fundo atrás — nunca deixar as faixas opacas padrão (a faixa clara embaixo, atrás de Voltar/Início; a escura em cima). O que tira a faixa opaca:
  - `setDecorFitsSystemWindows(false)` (API 30+; abaixo, flags de layout fullscreen);
  - `statusBarColor` e `navigationBarColor` transparentes (ou um escurecido de leve, se a pessoa escolher);
  - `setStatusBarContrastEnforced(false)` + `setNavigationBarContrastEnforced(false)` (API 29+) — **é isto que apaga a faixa opaca da barra de baixo**;
  - `setSystemBarsAppearance` para os ícones das barras claros (fundo escuro) ou escuros (fundo claro);
  - aplicar o recuo das barras (inset padding) para o conteúdo não ficar embaixo delas.
- Dar **opção**: barras transparentes / escurecidas de leve / escondidas (tela cheia), e ícones claros / escuros / automático.
- **Páginas (web lidas como assets ou WebView):** a Activity que hospeda a WebView faz o mesmo acima; a página usa `<meta name="viewport" content="... viewport-fit=cover">` e respeita `env(safe-area-inset-*)` para não colar nas barras; `<meta name="theme-color">` combinando com o fundo.
- Aparência em **grupos** (Papel de parede, Cores e letras, Ícones, Doca e animações, Barras do sistema…), não uma lista solta. Evitar dois lugares que façam a mesma coisa.

## 3. Ajustes e navegação (padrão)

- Ajustes por **categorias**, cada assunto na sua tela/seção; interruptores dentro do assunto. Nada de telas que repetem as mesmas opções.
- Não repetir "portas" para a mesma coisa (ex.: uma só entrada da assistente no menu; o atalho rápido fica no gesto/botão/bloco).
- Ações destrutivas: ou confirmam, ou se desfazem (um "Desfazer a última mudança"). Preferir desfazer a perguntar toda hora.

## 4. IA (padrão)

- Serviços aceitos: **Gemini, Groq, Claude, GPT e Grok** (o da xAI, com K; o Groq, com Q, é outro). Várias chaves com **reserva automática** (se uma falha ou fica sem cota, a próxima entra) e escolha de **qual IA para cada tarefa** (conversa, imagem, áudio).
- Chaves **nunca** no repositório. O repositório original é público.

## 5. Compilar, assinar e atualizar (padrão)

- **Nunca compilar sem a pessoa mandar.** Compilar = push que dispara um fluxo de APK/Windows (push na `main` ou na pasta do app). Sem a ordem, commit com `[skip ci]` e **não** mandar para a `main`.
- Repositório de trabalho: `bibifofinhabb2012-a11y/jogos` (`origin`, público). Branch de trabalho conforme o `CLAUDE.md`.
- APKs assinados pela frase do segredo `VOZ_FRASE` (menos o Meu Bebê e o Estúdio, que seguem o que seus fluxos dizem). Link direto de cada um em `downloads/`.
- Apps que se atualizam sozinhos leem um `downloads/<app>.json` (versionCode, versionName, url, sha256, novidades) e mostram as novidades de um `novidades.txt`. Toda versão nova: subir `versionCode` e `versionName`, atualizar as novidades.
- Cada versão nova, testar o que der **aqui** antes (Android: `javac` com os jars da sessão; páginas: Playwright; bot: `npm test`; C++: `--roteiro`).

## 6. Memória e documentação (padrão)

- **A memória entre conversas são os arquivos**, não o chat: `CLAUDE.md` (todos os apps), o `ANOTACOES.md` de cada app (com **Resumo** no topo), este `CONVENCOES.md` e o `CADERNO.md` (ideias). Antes de mexer num app, ler o `ANOTACOES.md` dele.
- Para gastar menos: uma conversa nova por app ou por tarefa; confiar nos arquivos acima para saber o estado de tudo.
- Quando uma ideia do `CADERNO.md` for feita, passá-la para "Feitas" com a versão.

## 7. Operações raras (só quando a tarefa pedir)

- **Cópia no `elliphas/apps`:** é uma cópia privada, de outra pessoa. O fluxo "Copiar do repositório original" (`.github/workflows/copiar-do-original.yml`, só roda lá) traz a `main` do original uma vez por dia, às 6h17 de Brasília, e vale a versão do original quando a mesma linha mudou nos dois. Para copiar mudanças em `.github/workflows/`, o fluxo precisa do segredo `COPIA_TOKEN` no `elliphas/apps` (token da conta elliphas com Contents e Workflows em leitura e escrita); sem ele, a cópia falha quando um fluxo muda, e dá para copiar pela sessão do Claude, que envia direto. Para copiar na hora: Actions do `elliphas/apps`, esse fluxo, "Run workflow". Os APKs chegam lá prontos em `downloads/`.
- **Disparo dos fluxos de APK:** à mão (`workflow_dispatch`) só quando o fluxo está na `main`; nas outras branches, rodam com push na pasta do app.
- **Freesound:** a rede da sessão recebe 403 do Freesound (mesmo com acesso completo). A busca roda no GitHub Actions: fluxo "Buscar sons no Freesound" (`.github/workflows/freesound.yml`), que usa o segredo `FREESOUND_API_KEY` do repositório e salva os candidatos na branch `sons-candidatos`, com `creditos.json`. Depois, puxe a branch, passe no classificador e mande para ela só os melhores.
- **Sons novos do Meu Bebê:** em `meu-bebe/sons/`, embutidos com `python3 meu-bebe/ferramentas/embutir_sons.py`; autor e licença nos créditos de "Como jogar".

