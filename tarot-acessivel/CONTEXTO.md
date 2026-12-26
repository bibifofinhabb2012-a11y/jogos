# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**1.58 (26/12/2026), baralho próprio no conector do Claude, não testada no aparelho:** em Ações do baralho, Deixar disponível no Claude manda nomes, descrições e fotos (700 px, só as novas ou mudadas) para o `anima-conector`; `listar_baralhos`, `sortear_cartas` e `criar_mesa` passam a aceitar o baralho. Fica no servidor até tirar pelo app, apagar o baralho ou trocar o endereço. Teste: `node tarot-acessivel/ferramentas/testar_conector_baralho.js`. Não testado na Cloudflare nem no celular.

**1.57 (26/12/2026), Conector do Claude, não testada no aparelho:** `conector/` (Worker `anima-conector`, MCP em `/mcp/<chave>`; fluxo `anima-conector.yml`) sorteia cartas, cria e apaga o link da mesa e lê e revisa consultas; `web/conector.js` tem o botão Revisar com o Claude na consulta e o ajuste Conector do Claude em Perfil e ajustes. A chave nasce no aparelho (fora da cópia); o conector é sem login, o endereço é o segredo. Testado aqui com `wrangler dev` (os dois servidores) e o app no navegador; não testado na Cloudflare, no celular nem no claude.ai.

**Próximo passo:** instalar a 1.58, mandar um baralho próprio (Ações do baralho) e pedir uma tiragem com ele no Claude; depois testar a revisão com uma consulta inventada.

**1.56 lançada (24/12/2026), não testada no aparelho:** os três itens abaixo (marcados "sem compilar", escritos antes). Testar no celular: sinastria guardada na consulta, e o áudio com o Kendra (gerar, ouvir, mandar com o PDF no WhatsApp, tempo).

**Experimento áudio da leitura com voz do Kendra (24/12/2026), sem compilar:** chave `vozKendra` em Experimentos; `web/audio-kendra.js` + `Voz.java` (pede `synthesizeToFile` ao motor `app.kendra.voz`, junta em .m4a, manda junto com o PDF). Telas: sinastria (sem a lista de contatos no áudio) e arquivo da consulta. Testado no navegador com motor falso; o Java só passou na conferência de tipos. Nunca rodou no celular: tempo de geração e envio de PDF+áudio no WhatsApp por medir.

**Sinastria completa na consulta (24/12/2026), sem compilar:** `sntTextoCompleto` (`web/sinastria.js`) manda para a consulta o mesmo texto do PDF (resumo, temas, o que ajuda, contatos). Era esse o PDF que a pessoa comparou. Conferido no navegador; não testado no celular.

**Mapa na consulta com significados (24/12/2026), sem compilar:** `CS_COLETA.mapa` (`web/consulta-mesa.js`) agora guarda sempre a leitura, como o combo. Conferido no navegador e em `testar_consulta_texto.js`; não testado no celular.

**1.55 lançada (23/12/2026), não testada no aparelho:** Vidavox, Profeta, I Ching em partes e textos do I Ching-VOX no aparelho (parágrafos abaixo, escritos antes de compilar); linhas dos hexagramas 40 a 64 reescritas com palavras próprias. Testar no celular: botão que abre o zip.

**Vidavox em Cálculos (23/12/2026), 1.55:** modo "Dados da sua vida (Vidavox)" em `web/calculos.js` (`clVida`), textos dos signos em `calculos-dados.js`. Também "Assim falou o Profeta" (`clProfecias`, textos sem gênero). Créditos dos dois só em "Como usar e créditos", não no resultado. Corrigido do original: 22 e 23/11 ficavam sem signo, aceitava data impossível ou futura, dia da semana errado antes de 1900, "hortência". Acessibilidade sem falha. Não testado: TalkBack no aparelho.

## Próximo Passo
00. Testar a 1.54 (build do APK terminou bem em 22/12/2026) no Poco com TalkBack: combos (modelos, jogar eu mesmo com a barra do combo, minitelas `comboMini`, lote), nome e preço em Divulgar o combo, Roda de ações (botão nativo, menu de ações, volume na barra; se o menu falhar, ver `RodaAcoes.java`) e as 10 chaves antigas de Experimentos. Bug: `bug tarot-acessivel texto`. `testar-app.sh` já roda acessibilidade, Roda e combo (`TEMPO=1` no teste do combo mostra o tempo por caso). Otimização adiada: o temporizador do `combo.js` pode sair; o do `roda.js` não (atualiza o menu do botão nativo e o volume).
0. Diagnóstico único da 1.37 à 1.49 já está montado (página `diag`); depois dele, o da 1.50 (bloqueio e cópia do diário) e o da 1.51 (descrição da carta).
1. Tudo até a 1.52 foi testado no Poco com TalkBack (palavra do dono, 21/12/2026). Não precisa mais de diagnóstico de teste; bug novo ele relata e vai para o `BUGS.md`.
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: 9b (busca e padrões no diário), mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.
