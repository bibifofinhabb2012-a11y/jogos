# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).

## Estado Atual
Versão 1.29 (Ajustes em categorias).

## Próximo Passo
Plano "Outros oráculos" (só planejado, nada feito; decidido em 13/12/2026). Fases em ordem:
1. **Runas** como baralho embutido: Elder Futhark (24) e Futhark Mais Novo (16), runa em branco desligada. Imagem da carta desenhada por código com fonte Runic (BabelStone). TalkBack lê só o nome ("Fehu, riqueza"), nunca o caractere rúnico (testar no aparelho). Tiragens: uma runa, três runas, Três Nornes; marcar quais tiragens servem a cada baralho (ver bloqueio em `app.js`, função perto da linha 540). Aguardando rascunho dos significados (a pessoa manda; evitar copiar livros).
2. **Ogham** (20 letras das árvores), mesmo molde das runas.
3. **Sim ou não** e **pêndulo** (usa o acelerômetro do `Sacudir`), com som próprio.
4. **Carta do dia** (sorteio uma vez por dia, falada ao abrir).
5. **I Ching**: tela própria (não é baralho). Três moedas, uma linha por toque ou sacudida, fala cada linha; depois hexagrama, texto, linhas mutantes e hexagrama resultante. Imagem de seis traços por código. Textos: Wilhelm tem direito autoral; Legge (1899) provável domínio público (confirmar edição) ou rascunho próprio. Pergunta aberta: começar só com texto do hexagrama ou já com as linhas mutantes.
6. Ideias aprovadas, sem ordem fixa: dados oraculares (reaproveita `dados.js`), Marselha (domínio público), cartomancia com baralho comum de 52 cartas, tarô cigano (36, parente do Lenormand), cartas de afirmação, livro das respostas, oráculo do nome (letras viram runas/ogham), numerologia, sonhos, oráculo por palavra, tiragem combinada, diário de consultas (ligar ao `anotacoes.js`; vale para todos os oráculos), mapa astral e astrologia horária (só bem depois), feng shui/Ba Gua (ferramenta de consulta, fora da lógica do app).
   Recursos transversais aprovados (valem para todos os oráculos; fazer depois de 2-3 oráculos prontos): pergunta guiada, tiragens salvas por tema (amor, trabalho, decisão, mês), leitura resumida em sequência com pausas (áudio para mandar ao consulente), significado combinado por vizinhas (runas/Lenormand), modo estudo (molde em `praticar.js`), calendário lunar falado, roda do ano, fichas de cristais e ervas, mesa com duas pessoas tirando, perfil de oraculista com oráculo preferido (`anima.js`).
   Mais recursos aprovados (fora voz por oraculista e consulta por voz, recusados): som de ambiente por oráculo (desligável; sons via skill `freesound`), tutorial falado de cada oráculo, glossário falado (odu, ættir, hexagrama), exportar consulta em texto e áudio, pesquisa nas consultas antigas, aviso de padrões repetidos, modo atendimento (fila de consulentes; não abrir `atendimento-mago-celular` sem ordem), backup/importação das consultas (necessário depois do diário).
7. **Búzios por último** (ou quando houver tempo): a pessoa sabe jogar e vai conduzir o conteúdo com ajuda da IA. Tradição religiosa: significados e regras vêm dela, não inventar nem copiar de livro. Antes de codar, levantar com ela como joga (16 búzios, odus, leitura).
