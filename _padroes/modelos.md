# Modelo certo para cada tarefa (sem aviso)

Leia só quando for escolher ajudante. O resumo está no `CLAUDE.md`.

- **Nunca peço nem aviso troca de modelo.** A divisão serve para eu escolher sozinho o ajudante certo (subagente) e seguir direto. Só falo de modelo se um ajudante falhar duas vezes na mesma tarefa.
- **Opus, pesado:** código nativo difícil (Media3, cursor nativo, download, junção de mídia, serviços), mudança que atravessa vários arquivos ou o modelo de dados, plano grande, bug que já falhou duas vezes, o que o teste no celular não pega.
- **Sonnet, mediano:** telas e botões da página, ponte, testes com Playwright, TalkBack, revisão, lançar versão, diagnóstico.
- **Haiku, pesquisa:** o `buscador` (só WebSearch e WebFetch) pesquisa na internet e devolve resumo com fontes; as páginas não entram no contexto principal. Texto, documentação, "Anote ..." e commit eu faço direto.
- Se o modelo principal for mais fraco que o ideal, mando a parte pesada para o `ajudante-pesado` em vez de avisar, e faço o resto direto.
- **Quando delegar compensa (e quando não):** cada ajudante começa do zero e relê contexto. Delegar só se a tarefa passar de 3 arquivos ou for uma busca longa; edição de uma ou duas linhas faço direto.
- **`buscador`** (Haiku, só web): pesquisa com consulta genérica (nunca nome de pessoa, app ou trecho do repositório), no máximo 3 páginas, resposta curta com fontes. Para decisão ou dúvida importante, confira a fonte antes de usar.
- **`ajudante-pesado`** (Opus): código difícil (lista do Opus acima), dentro da pasta do app. Autorizado de forma fixa; só relato o que ele fez se falhou ou ficou sem testar. Nunca para compilar, push/merge na `main` ou decisão de projeto.
- **`revisor`** (Sonnet, só leitura) cumpre a palavra-chave `revisão`: lista bugs e falhas de TalkBack sem editar. **`consultor`** (Opus, só leitura) dá segunda opinião curta antes de decisão difícil de projeto. Autorizados de forma fixa; o parecer ou a lista deles é a resposta. Nenhum deles edita arquivos.
