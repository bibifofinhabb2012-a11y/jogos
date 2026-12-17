# Bugs do Lançador

Um item por seção. Campos: descrição, versão em que apareceu, corrigido em, voltou em.
Relatórios por versão em `diagnosticos/<versão>.md`.

## Atualizar: Instalar volta para a tela inicial
- **Descrição:** na tela de atualização, depois de checar a versão, tocar em Instalar volta para a tela inicial; é preciso entrar de novo e tocar em Instalar outra vez. Ela chama de "o mesmo bug de checar versão".
- **Apareceu em:** antes da 2.28 (aparece de novo no relatório da 2.28; versão exata de origem não registrada).
- **Corrigido em:** 2.30, em código, ainda sem teste no aparelho. Procurar e Instalar passaram a acontecer na própria tela Atualizações, sem abrir a tela inicial.
- **Voltou em:** —
- **Para olhar no código:** `ConfigActivity.atualizarAgora` e `ouvinteAt`; `Atualizar` aceita qualquer `Activity`.

## Telas e botões que levam a outras telas ficam confusos
- **Descrição:** observação geral: alguns botões levam a telas confusas. Só a Central de controle do Shizuku foi citada pelo nome.
- **Apareceu em:** 2.28 (relatório).
- **Corrigido em:** ainda não.

## Central de controle do Shizuku confusa
- **Descrição:** marcada com problema na 2.28; nota: "confuso, tenho que mexer depois".
- **Apareceu em:** 2.28 (relatório).
- **Corrigido em:** ainda não.

## Atendimento de clientes pelo Atendente precisa de ajustes
- **Descrição:** funciona, mas ainda precisa ajustar.
- **Apareceu em:** 2.28 (relatório).
- **Corrigido em:** ainda não.

# Pedidos que saíram do diagnóstico (não são bugs)

## Mover item na tela com grade de lugares vazios, como na doca
- **Situação:** feito em código para a 2.29 (Editar esta tela, casas, trocar de lugar, fixar), ainda sem compilar nem testar.
- **Pedido (2.28, item 13):** hoje as ações de pegar item funcionam, mas a tela não mostra a grade com lugares vazios como a doca. Ideia dela: lugares falados como "coluna 1, linha 1, vazio", com ações de soltar o app aqui e cancelar o movimento, para editar telas rápido.

## Pendente de teste
- Item 6 da 2.28: tela Respostas automáticas com todos os ajustes (recado com horário e áudio, atendimento, Ágata pelo Atendente).
