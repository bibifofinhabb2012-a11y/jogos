# Lançador Acessível — contexto
- **O que faz:** tela inicial do Android para TalkBack (telas, pastas, docas, mover/soltar por ações do leitor), assistente Ágata (várias IAs), Ajudante (serviço de acessibilidade), Shizuku, Atendimento de clientes.
- **Tecnologia:** Java puro, views nativas, sem WebView. Pacote `br.lancador.app`. Única biblioteca: Shizuku.
- **Integra com:** Atendente (Intents + API local, ver `_padroes/integracao.md`); Mais apps baixa os outros apps.
- **Arquivos principais** (`app/src/main/java/br/lancador/app/`): `MainActivity` (grade, docas), `TelaBase` (telas, foco, falar), `ConfigActivity`, `Assistente`/`IA`, `Ajudante`, `AtendenteApp`, `Secretaria`, `Comandos`, `Visual`.
- **Fluxo:** `lancador-apk.yml`, item `lancador-apk`, `downloads/lancador.apk`. Versão em `app/build.gradle`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje, 15 mil caracteres). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' lancador/HISTORICO.md`).
- **Padrões:** acessibilidade em `_padroes/acessibilidade.md` (este app é a referência).

## Estado Atual
Em código, ainda não compilado nem testado em aparelho (vira 2.29): **Editar esta tela** (ação do título; mostra "linha L, coluna C" em cada item e a casa vazia do fim; tocar num item pega, tocar noutro solta na casa dele; Pronto sai; Voltar também sai) e **fixar item** (ações Fixar neste lugar / Soltar a fixação; item fixo guarda a casa e `Dados.arrumarFixos()` reordena os outros em volta; não se move até soltar a fixação). Com um item pego, a tela mostra as mesmas casas e a ação Trocar de lugar com este. Fora da edição a tela é como antes, sem casas vazias. Tarefa nasceu do relatório `diagnosticos/2.28.md`.

Diagnóstico da 2.28 no aparelho (13/12/2026): 15 funcionaram, 2 com problema (Central do Shizuku confusa; Atendimento de clientes a ajustar), 1 não testado (Respostas automáticas). Bug que continua: em Atualizar, Instalar volta à tela inicial e é preciso tocar de novo. Pedido: grade com lugares vazios e ações de soltar/cancelar ao mover item na tela. Detalhes em `diagnosticos/2.28.md` e `diagnosticos/BUGS.md`.

Versão 2.28 (compilada, não testada em aparelho): reorganização das configurações da Ágata. Tela IA e assistente em 4 blocos (quem é, a IA por trás, o que faz por você, quando você não pode atender). Respostas automáticas ficou com todos os ajustes (recado com horário e áudio, atendimento, Ágata pelo Atendente); a tela Modo ausente e o bloco "Quem responde os clientes" de Mais apps saíram. Escolhas com até 4 opções viram botões de opção na tela (`seletor`); botão Ajuda na barra; Ajuda com assuntos que abrem e fecham; `ferramentas/ajuda-html.py` gera `ajuda.html`. Regras em `_padroes/acessibilidade.md`. Antes: 2.27 (tela Respostas automáticas).

## Próximo Passo
Compilar a 2.29 e testar com TalkBack: Editar esta tela, pegar/soltar na casa, trocar de lugar, fixar e soltar a fixação, fixo depois de tirar/instalar app, e Desfazer. Avisar ao mudar o número de colunas que a casa dos fixos é por posição na lista. Corrigir o bug do Atualizar (Instalar volta à tela inicial). Rever a Central do Shizuku e as telas confusas.
Compilar e testar com TalkBack: as telas IA e assistente, Respostas automáticas e Ajuda; ver se os botões de opção em linha leem "opção, marcada" e se o foco volta ao lugar certo. Depois aplicar nomes curtos nas telas que sobraram. Decidir se o modo ausente ganha aviso de "respondeu a fulano".

Plano de recursos da Ágata (catálogo aprovado, nada implementado ainda): ver `PLANO-AGATA.md`. Começa pela leva 1 do Perguntador mais a janela "Recursos da Ágata"; depois tela Modelos locais e app companheiro "Motor local".
