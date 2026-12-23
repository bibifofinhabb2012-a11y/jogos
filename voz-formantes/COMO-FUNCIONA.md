# Como o Eloquence soa natural (anotações de estudo)

Observado com o programa rodando (o que entra no sintetizador a cada quadro) e lendo a estrutura do código. Sem código, tabelas ou arquivos dele aqui.

## Arquitetura
- Três camadas: análise do texto, regras fonéticas (escritas na linguagem Delta, com fluxos paralelos de frase, palavra, sílaba e som) e um sintetizador de formantes da família Klatt.
- O arquivo do idioma (PTB.SYN) traz as regras e o próprio sintetizador; o ECI.DLL só coordena.
- O sintetizador recebe um quadro a cada 5 ms: tom, volume, inclinação do espectro, formantes e larguras de banda, ganhos das fricativas.

## O que dá a naturalidade
- Nada pula: formantes andam em rampas longas (75 a 200 ms), atravessando a fronteira entre um som e outro.
- Tom em curva contínua: cai devagar ao longo da frase, sobe na tônica e despenca no fim (termina em cerca de metade do começo). Na pergunta, desce e sobe só na última sílaba.
- A última sílaba antes da pausa é mais longa.
- nh: não fecha a boca. É um "i" nasal que desliza: o segundo formante sobe de 1350 a 2100 e volta, e o volume cai pouco.
- ã: não usa polo/zero nasal. O primeiro formante fica bem largo (270 Hz em vez de 100) e a vogal termina num zumbido curto de boca fechada.
- Volume liga e desliga depressa, mas a voz se apaga aos poucos no fim.

## Ideias ainda não usadas
- Inclinação do espectro por som (mais abafado nos sons de boca fechada).
- Transições com duração própria para cada par de sons, em vez de uma regra geral.
