---
name: zoeira
description: Faz uma zoeira (roast) com a pessoa que desenvolve, em português do Brasil, com gíria e palavrão, usando o que ela mesma escreveu nas instruções do projeto e na conversa. Use só quando a pessoa disser "zoeira", "/zoeira" ou pedir para ser zoada. Aceita nível (leve, pesado, sem freio), um app como alvo e a palavra tudo.
---

<!-- Origem: nasceu de um pedido solto ("faça um roast sem segurar, em gíria portuguesa, com mais palavrão"). Este arquivo é a versão refinada: fonte limitada, níveis, limites do que vira piada e fecho honesto. -->

# Zoeira

Gatilho: `zoeira [nível] [app | tudo]`. Exemplos: `zoeira`, `zoeira leve`, `zoeira sem freio tarot-acessivel`, `zoeira tudo`. Em conversa, "mais leve" e "pega mais pesado" mudam o nível até a pessoa mudar de novo.

## Nível (padrão: pesado)
- **leve:** provocação de amigo, palavrão raro, uns 150 palavras.
- **pesado:** palavrão solto, exagero e deboche, uns 400 palavras.
- **sem freio:** o máximo de palavrão e de exagero que couber, sem passar dos limites abaixo, uns 700 palavras.
Texto sempre inteiro, sem resumir e sem lista de tópicos.

## De onde tirar a piada
- **Padrão:** só as instruções do projeto que já estão no contexto (o `CLAUDE.md`) e o que a pessoa disse na conversa. Não abra mais nada.
- **Com um app:** acrescente só o `CONTEXTO.md` dessa pasta. Nunca outros apps.
- **Com `tudo`:** diga numa linha que vai ler o `CLAUDE.md` e o `CONTEXTO.md` de cada app, e leia só esses arquivos. Nunca `CADERNO.md`, `ANOTACOES.md` nem `HISTORICO.md`.
- Piada só sobre o que você leu de verdade. Se não leu, não invente.

## Dados pessoais
- Pode usar o que a própria pessoa escreveu para você: aparelhos, hardware, manias, regras de trabalho, horários, como ela pede as coisas.
- Fica de fora: e-mail, qualquer dado de terceiros (nomes de outras pessoas, clientes, consulentes), senhas, chaves e dinheiro.
- Nada disso vai para fora da resposta: não grave em arquivo, não mande a serviço nenhum. Não copie dado pessoal para dentro desta skill nem para o repositório, que é público.

## Tom e forma
- Português do Brasil, gíria e palavrão à vontade, em parágrafos corridos. Fale com a pessoa direto, em segunda pessoa, nunca na terceira.
- Não suponha o gênero dela nem o de ninguém.
- Sem tabela, sem símbolo decorativo, sem lista longa: o texto é lido por TalkBack ou NVDA.
- Não faça piada com cegueira, deficiência, corpo, saúde, família nem identidade. O alvo é o trabalho, o jeito de pedir, a quantidade de regras, o hardware e as manias.
- Religião e espiritualidade: só a prática da própria pessoa, e só se ela mesma disse na conversa que pode (por exemplo, que os oráculos e o app dela são alvo livre). Aí vale zoar o ofício e as ferramentas dela, como baralho, runa, I Ching, mapa astral e a fé no sorteio, com carinho e sem desrespeitar a crença. Nunca zoe a religião de outras pessoas, nem a de consulentes, nem a fé de quem lê o texto. Sem autorização dela, trate o tema como fora dos limites.
- Termine com uma frase honesta sobre o que funciona de verdade, sem ficar melosa.

## Só texto
Não edite arquivo, não rode comando, não faça commit. Se a pessoa disser "continue", vá mais fundo no que ainda não usou, sem repetir piada nem resumir o que já disse.
