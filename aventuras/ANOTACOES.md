# Anotações do Aventuras

## Resumo
Motores reescritos em Java a partir de PIRATVOX.DPR, COLCAVE.PAS com ADVPOR1 a 7 e dvscript57.pas. Mantidos os textos e o mapa; corrigidos os defeitos abaixo. Sem atualização automática no app.

## Colossal: defeitos corrigidos
- Líquido da garrafa usava variável sem valor; chaves sumiam ao morrer; linhas de continuação dos objetos perdiam a primeira letra.
- Vocabulário: jusante e passos apontavam para o movimento errado; entrada 65307000 do mapa era 653007000; "o", "no" e "so" sozinhos são direções; terceira palavra é ignorada; "dizer" palavra mágica funciona.
- "Voltar" refeito. Esmeralda com a palavra mágica cai e a viagem continua. LER sem objeto e SUMÁRIO funcionam. REGISTRAR travava.
- Abrir a ostra de novo recriava a pérola; a condição da planta estava invertida; objeto ausente virava "anão" quando havia um perto; olhar podia matar.
- Comando de depuração que mostrava saídas e a lista de palavras saíram.
- A dica da ostra cobra os 10 pontos que anuncia. Conta de pontos para a próxima categoria corrigida.
- O pirata rouba da sala certa; não há anões depois do fechamento; queda no escuro só ao andar.
- Categorias e mensagens 81, 103 e 133 sem supor gênero.
- Anões andam pelas passagens e o machado acerta 67%, como no Crowther e Woods (o Pascal tinha a condição invertida e 33%). O pirata aparece em qualquer sala permitida, como no Pascal.
- Não existe: o sistema de dicas do Fortran (mensagens 18 a 21, 62, 63, 176 a 181), que já faltava no Pascal.

## Pirata: defeitos corrigidos
- Recomeçar zera tudo. "Subir mastro" existe. Pegar cobre os 14 objetos.
- "Nada acontece" depois que o capitão abre; destrancar exige lugar e ferramenta; "ler nota" sem livro; "procurar por X"; pagar e comprar; "ir norte"; cavar na água; baioneta e picareta.
- Descrição curta não impede mais de vencer. O alho só mata no cozinheiro. Coordenadas também por extenso. Insultos e categorias sem gênero.
- Mantido do original: depois das coordenadas certas o alho sai de graça; oeste da sala 14 vai à 20 e oeste da 20 vai à 14.

## San Quentin: defeitos corrigidos
- Lanterna, chave, canivete e guarda podiam ser sorteados nas salas 22 e 23, sem entrada.
- "Pegar" palavra desconhecida respondia como se fosse o guarda.
- A moeda achada no rio não contava no limite de objetos nem era descontada ao perder.
- Com a grade serrada e a serra largada, a cela ainda dizia "Está preso".
- A descrição da sala só se repete ao mudar de sala ou em "olhar"; olhar, inventário, pontos e ajuda não dão a vez ao guarda.

## Roteiros: decisões
- Segue o dvscript 5.7 e aceita o que os roteiros mais novos usam: `função` com parâmetro, `ou` e `e` no `se`, `:=`, `//`, aspas sem fechar.
- "Escreve mudo" não aparece: no DOSVOX ele é só visual. "Tela", "cor", "fundo", "cursor" e "espera" não fazem nada.
- Caminho do Windows vira o nome do arquivo ao lado do roteiro. O que o roteiro grava fica dentro da partida salva, não passa de uma partida para outra.
- Os botões saem das teclas que o roteiro compara depois do "lê"; o nome vem da frase "tecle 1", da tabela em `Correcoes` ou do rótulo do desvio.
- Correções: X-Com (parte 37 desviava para 3945, agora 39; dois rótulos escritos errado; "desvia" para a ajuda, que retorna, virou "chama"; o app responde a arma escolhida e se Kenner Wayne morreu, pela parte 45). Arsenal (a parte 28 mandava ir ao 9 e ao 6, mas as teclas são 1 e 2). CDZ (espaço no "concatena" do chute com salto). Labirinto (dois "se" sem "fim se"). Raciomat (a conta não vem escrita no campo).
- Resta 1 e Soma 15 são nativos: os roteiros deles não são embutidos.

## Visual
- As cenas de `Cena.java` foram conferidas desenhando com uma imitação do Canvas no computador. As telas inteiras não: aqui não há emulador.
