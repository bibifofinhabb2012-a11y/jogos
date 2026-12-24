# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**Sinastria completa na consulta (24/12/2026), sem compilar:** `sntTextoCompleto` (`web/sinastria.js`) manda para a consulta o mesmo texto do PDF (resumo, temas, o que ajuda, contatos). Era esse o PDF que a pessoa comparou. Conferido no navegador; não testado no celular.

**Mapa na consulta com significados (24/12/2026), sem compilar:** `CS_COLETA.mapa` (`web/consulta-mesa.js`) agora guarda sempre a leitura, como o combo. Conferido no navegador e em `testar_consulta_texto.js`; não testado no celular.

**1.55 lançada (23/12/2026), não testada no aparelho:** Vidavox, Profeta, I Ching em partes e textos do I Ching-VOX no aparelho (parágrafos abaixo, escritos antes de compilar); linhas dos hexagramas 40 a 64 reescritas com palavras próprias. Testar no celular: botão que abre o zip.

**Vidavox em Cálculos (23/12/2026), 1.55:** modo "Dados da sua vida (Vidavox)" em `web/calculos.js` (`clVida`), textos dos signos em `calculos-dados.js`. Também "Assim falou o Profeta" (`clProfecias`, textos sem gênero). Créditos dos dois só em "Como usar e créditos", não no resultado. Corrigido do original: 22 e 23/11 ficavam sem signo, aceitava data impossível ou futura, dia da semana errado antes de 1900, "hortência". Acessibilidade sem falha. Não testado: TalkBack no aparelho.

**I Ching em partes, experimental (23/12/2026), 1.55:** caixa "Leitura em partes (experimental)" na tela do I Ching, desligada de fábrica (`CFG.icPartes`): botões Situação, Conselhos, Para onde vai e Ouvir tudo, dica de leitura e texto próprio quando as 6 linhas mudam nos hexagramas 1 e 2. Ideias do I Ching-VOX (DOSVOX); textos dele não foram copiados. Testado no navegador; não testado com TalkBack.

**Textos do I Ching-VOX no aparelho (23/12/2026), 1.55:** `web/iching-livro.js` lê o zip da própria pessoa (ICH1 a ICH64) e guarda só no aparelho (IndexedDB, fora da cópia e da sincronização); aparece na leitura em partes. NUNCA pôr esses textos no repo nem no app (tradução da Editora Pensamento, com direitos). `MainActivity` ganhou `onShowFileChooser` (não compilado). Cinco textos nossos corrigidos (hexagramas 47 e 54; linhas 40.5, 41.6, 61.3). Testado no navegador com o zip; não testado no celular.
**Combos com modelos, jogar eu mesmo, minitelas e lote, compilados na 1.54 (22/12/2026), não testados no aparelho:** o combo deixou de jogar cartas e I Ching sozinho. Cada combo é um modelo (3 prontos: Combo completo, Todos jogando eu mesmo, Tudo automático; mais os que você cria em Criar combo novo, guardados em `CFG.combo.modelos`) com, para cada oráculo, Automático, Jogar eu mesmo ou Pular; o que sai de dados (mapa, numerologia, maia, chinês, biorritmo, runas, cabala, lua) só é automático ou pula. Jogar eu mesmo abre a tela real do oráculo com a pergunta preenchida e a barra do combo (Terminei, Pular, Pausar; Voltar também pausa); o resultado entra na consulta pelo auto-guardar de sempre. Nova chave `comboMini` em Experimentos troca isso por minitelas dentro do combo (Jogar, Jogar de novo, Guardar e seguir). Lote: várias pessoas só com perguntas (até 30 e até 5 perguntas cada, rascunho em `tarot.combo.lote`); os automáticos de todos saem primeiro e depois o combo para em cada jogada, pessoa por pessoa. Teste: `testar_combo.js` (18 passam; acessibilidade 53 telas sem falha). Não testado: TalkBack nas telas e na barra do combo, foco depois de abrir a tela real, lote grande no aparelho.

## Próximo Passo
00. Testar a 1.54 (build do APK terminou bem em 22/12/2026) no Poco com TalkBack: combos (modelos, jogar eu mesmo com a barra do combo, minitelas `comboMini`, lote), nome e preço em Divulgar o combo, Roda de ações (botão nativo, menu de ações, volume na barra; se o menu falhar, ver `RodaAcoes.java`) e as 10 chaves antigas de Experimentos. Bug: `bug tarot-acessivel texto`. `testar-app.sh` já roda acessibilidade, Roda e combo (`TEMPO=1` no teste do combo mostra o tempo por caso). Otimização adiada: o temporizador do `combo.js` pode sair; o do `roda.js` não (atualiza o menu do botão nativo e o volume).
0. Diagnóstico único da 1.37 à 1.49 já está montado (página `diag`); depois dele, o da 1.50 (bloqueio e cópia do diário) e o da 1.51 (descrição da carta).
1. Tudo até a 1.52 foi testado no Poco com TalkBack (palavra do dono, 21/12/2026). Não precisa mais de diagnóstico de teste; bug novo ele relata e vai para o `BUGS.md`.
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: 9b (busca e padrões no diário), mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.
