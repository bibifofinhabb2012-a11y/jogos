# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**Versão 1.38 enviada para compilar em 16/12/2026, sem teste no aparelho** (lista em `DIAG_LISTAS`; a 1.37 é a anterior). Tela inicial por grupos (Oráculos por grupo, Biblioteca) e **Consulentes** (`web/consulentes.js`): ficha, consulta com vários oráculos, predefinições, Guardar na consulta em cada oráculo, caixa Entregar por resultado, arquivo completo e arquivo para entregar (PDF ou texto). Dados: `tarot.consulentes` e `tarot.consultas`; tiragens de cartas ficam em `tarot.historico` com `consultaId` e `consulenteId`. Link ao vivo só nas cartas (servidor `mesa/` não mudou). **Sons por oráculo** (`web/sons-oraculos.js`, Ajustes > Sons dos oráculos e ambiente): efeitos sintetizados, ambiente por oráculo (`CFG.sons`), meu som e meu ambiente por arquivo ou gravação (`som-<oráculo>`, Java `escolherSomDe`/`gravarSomDe` em `Perfis.java` e `Ponte.java`); `economia.js` não suspende o áudio com ambiente tocando. Sons gravados CC0 de dados e ossos em `web/sons/oraculos/`; a moeda do I Ching é de cordas de guzheng sintetizadas.
Versão 1.37 (compilada em 15/12/2026, **sem teste no aparelho**; lista da 1.37 em `DIAG_LISTAS`). Telas na página: Mais oráculos (9 oráculos, PDF, caderno), Oráculos rápidos, Cabala, Cálculos, I Ching, runas, Diagnóstico, **Mapa astral** (Placidus e outros sistemas de casas, asteroides, Lilith, Nó Sul, Parte da Fortuna, Vértice, roda em imagem) e **Sinastria** (contatos, casas cruzadas, composto, roda dupla). Cada recurso é separável: arquivos próprios em `web/` (`mapa*.js`, `sinastria*.js`, `mais-*.js`, `cabala*.js` etc.).
Os textos de Mais oráculos, I Ching (384 linhas), Mapa astral e Sinastria são rascunho próprio e **a pessoa revisa**. Dados da tabela dos asteroides: `python3 ferramentas/gerar_asteroides.py` (precisa de rede). Como tirar cada recurso, o que cada fase fez e os testes de cada versão: `HISTORICO.md`, seção "Versões 1.30 a 1.37".

## Próximo Passo
1. Testar a 1.38 no aparelho com TalkBack (consulentes, caixas de oráculos, PDFs; depois a 1.37: foco nas telas novas, listas de Pessoa 1 e 2, envio e guarda das imagens na galeria, fala dos textos longos).
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: PDF da sinastria, mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.
