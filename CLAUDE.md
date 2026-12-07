# Repositório de jogos acessíveis

Jogos feitos para quem joga com leitor de tela. A pessoa que pede e testa os jogos é cega, usa TalkBack no Android e conversa em português do Brasil. Acessibilidade não é extra: todo elemento precisa funcionar só com som e texto.

Antes de mexer no Meu Bebê, leia `meu-bebe/ANOTACOES.md`: tem a estrutura do jogo, como publicar o APK, as restrições do ambiente, o que já existe e o que ficou combinado para depois.

## Regras rápidas

- Repositório de trabalho: `bibifofinhabb2012-a11y/jogos` (o original, público): é nele que se mexe e se envia (`origin`). O `elliphas/apps` (privado, de outra pessoa) é uma cópia: o fluxo "Copiar do repositório original" (`.github/workflows/copiar-do-original.yml`, só roda lá) traz a `main` do original uma vez por dia, às 6h17 de Brasília, e vale a versão do original quando a mesma linha mudou nos dois. Para copiar na hora: Actions do `elliphas/apps`, esse fluxo, "Run workflow". Os APKs chegam lá prontos em `downloads/`. Os fluxos de APK só podem ser disparados à mão quando estão na `main`; nas outras branches, rodam com push na pasta do app.
- Fonte da verdade do Meu Bebê: `meu-bebe/web/meu-bebe.html`. Copie para `meu-bebe/app/src/main/assets/index.html` em toda mudança.
- Cada versão nova: suba `versionCode` e `versionName` em `meu-bebe/app/build.gradle`, faça push na `main` e mande o link da execução do GitHub Actions (item `meu-bebe-apk`).
- Sons novos vão em `meu-bebe/sons/` e entram no jogo com `python3 meu-bebe/ferramentas/embutir_sons.py`. Registre autor e licença nos créditos de "Como jogar".
- Nada de chaves, senhas ou keystores no repositório, mesmo sendo privado: o original é público e cópias podem ser abertas.
- Não suponha o gênero de quem joga nos textos.
- Freesound: a rede da sessão do Claude recebe 403 do Freesound (mesmo com acesso completo). A busca roda no GitHub Actions: fluxo "Buscar sons no Freesound" (`.github/workflows/freesound.yml`), que usa o segredo `FREESOUND_API_KEY` do repositório e salva os candidatos na branch `sons-candidatos`, com `creditos.json`. Depois, puxe a branch, passe no classificador e mande para ela só os melhores.
- Simulador de Vida (computador, C++): antes de mexer, leia `simulador-de-vida/ANOTACOES.md`. Compila para Windows no fluxo `simulador-windows.yml` (item `simulador-de-vida-windows`); aqui, testa-se com `--roteiro`.
- Estúdio Subliminal (app Android de criar subliminais): antes de mexer, leia `estudio-subliminal/ANOTACOES.md`. A fonte é `estudio-subliminal/web/` (o app lê direto como assets). APK no fluxo `estudio-subliminal-apk.yml` (item `estudio-subliminal-apk`).
- Voz Inteira (app Android de ligação de voz com som cru, Opus até 510 kbps): antes de mexer, leia `voz-inteira/ANOTACOES.md`. Fonte em `voz-inteira/web/` (lida direto como assets). APK no fluxo `voz-inteira-apk.yml` (item `voz-inteira-apk`); ela baixa pelo link direto em `downloads/`. Assinatura fixa derivada do segredo `VOZ_FRASE`: confira `chave.txt` no artefato antes de publicar. Versão de Windows em `voz-inteira/pc/` (Electron + captura de som em C++), fluxo `voz-inteira-pc.yml`, que publica sozinho na release `voz-inteira-pc`. Servidor de nomes de usuário em `voz-inteira/nomes/` (Cloudflare Worker + Durable Object), fluxo `voz-inteira-nomes.yml`, segredo `CLOUDFLARE_API_TOKEN`.
- Cena Falada (gravador e editor de vídeo acessível, Android): antes de mexer, leia `cena-falada/ANOTACOES.md`. Fonte da interface em `cena-falada/web/`; Java com CameraX, Media3 Transformer e ML Kit. APK no fluxo `cena-falada-apk.yml` (item `cena-falada-apk`), assinado pela frase `VOZ_FRASE`; link direto em `downloads/cena-falada.apk`. O Android SDK pode ser instalado na sessão para compilar aqui (veja as anotações).
