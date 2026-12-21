# Plano: cache de fala com pré-geração (Orfeu)

Origem da ideia: app "Vozes Coisas de Cego" 1.2 (código original em `referencias/vozes-coisas-de-cego/fonte-original`, classes `CacheFala`, `FrasesComuns` e `PhononEngine`). Reescrever em Java no estilo do Orfeu, sem copiar. Estado: só planejado, nada feito.

## Objetivo
Frases que o leitor de telas fala toda hora saem na hora, sem esperar o Phonon. Medida de sucesso: tempo até começar a falar, numa frase repetida, no Poco X7 Pro.

## Onde encaixa
`Motores.falar` (ramo do Phonon): hoje aplica o dicionário, calcula velocidade e tom, o Phonon gera em quadros, e `Efeitos.aplicar` ajusta cada bloco. O cache guarda o áudio bruto do Phonon (antes dos efeitos), assim mudar velocidade ou tom do TalkBack não invalida nada. `OrfeuTts` não muda.

## Decisões já tomadas
- Só o Phonon no começo; os motores do sherpa ficam de fora (a velocidade deles é aplicada dentro do motor).
- Áudio bruto 24 kHz, 16 bits, mono. Memória até 24 MB (menos usados saem primeiro), disco até 120 MB (mais antigos saem primeiro). Limites ajustáveis.
- Só guarda frase curta: até uns 160 caracteres ou 10 segundos.
- Pré-geração só com o Phonon já carregado; nunca carrega o modelo só para isso.

## Passos
1. Classe `CacheFala.java` (pacote `br.orfeu.app`):
   - chave da frase = modelo + nome da voz + texto depois do `Dicionario.aplicar` + temperatura do Phonon (se o app deixar ajustar);
   - pasta por voz, com versão que inclui tamanho e data do arquivo da voz (trocou o card, o cache dela some);
   - leitura e gravação em PCM 16 bits; gravação em arquivo temporário e renomeada no fim;
   - memória em ordem de uso, com limite; disco com limite e aparagem dos mais antigos;
   - gravação em disco numa thread própria; arquivo corrompido ou de tamanho ímpar é ignorado.
2. Testes de JVM da `CacheFala`: gravar e ler, limite de memória, limite de disco, versão nova apaga a antiga, arquivo corrompido ignorado.
3. Ligar no `Motores.falar` (só ramo do Phonon):
   - antes de gerar, procurar no cache; se achar, passar o áudio por `Efeitos.aplicar` em blocos de 0,25 s (1 s com ajustes) e entregar no mesmo `Pedaco`;
   - se não achar, gerar como hoje e acumular o áudio bruto numa cópia; ao terminar inteiro (sem `parar`, sem erro), gravar no cache, respeitando o limite de tamanho da frase.
4. Lista de frases comuns: `FrasesComuns.java` com a lista em português (papéis e estados do TalkBack, "Toque duas vezes para ativar", navegação, teclado, mensagens, sistema, letras e números) e uma lista curta em inglês para vozes em inglês.
5. Pré-geração em segundo plano (`ScheduledExecutorService` de uma thread, prioridade baixa):
   - roda só se: ajuste ligado, Phonon já carregado, nenhum pedido de fala ativo, última fala há mais de 10 segundos;
   - uma frase por vez, com bandeira própria de abortar (levantada quando chega pedido real), porque `Motores.falar` é `synchronized`; pior caso de espera, uns 1 segundo;
   - opção "só com o carregador ligado" (recomendada);
   - dispara quando o `OrfeuTts` abre e depois de cada troca de voz padrão; sem serviço em primeiro plano.
6. Ajustes na tela (`web/index.html`, `web/orfeu.js`, `Ponte` em `MainActivity`):
   - interruptor "Preparar frases comuns em segundo plano";
   - botão "Preparar agora", com o andamento dito em voz (por exemplo, "37 de 150");
   - botão "Limpar o cache" e uma linha com o tamanho usado;
   - rótulos falados, sem enfeite; valores guardados nas `SharedPreferences` "orfeu".
7. Limpeza: apagar o cache de uma voz quando a voz for apagada (voz de pessoa real).
8. Conferências do repositório: `lint-talkback` nos textos novos, testes de acessibilidade do Orfeu, sintaxe automática.
9. Teste no aparelho (Poco, TalkBack): medir tempo até começar a falar numa frase nova e numa repetida; mudar a velocidade do TalkBack e ver que continua mudando sem regerar; trocar o card da voz e ver o cache dela limpar.
10. Fechamento: subir a versão do Orfeu (`nova-versao`) só quando mandar compilar; atualizar `CONTEXTO.md` (Estado Atual e Próximo Passo).

## Primeira rodada (se for em duas)
Passos 1, 2 e 3: cache sem pré-geração. Já dá o ganho nas frases repetidas. Pré-geração, lista, ajustes e limpeza (passos 4 a 7) ficam para a segunda rodada.

## Riscos
- O Phonon sorteia a cada geração; com cache a mesma frase soa sempre igual (bom para leitor de tela, mas é mudança perceptível).
- 24 MB de cache em memória divide espaço com o modelo; no Poco de 12 GB é tranquilo, por isso o limite é ajustável.
- Cache é áudio de voz de pessoa: apagar junto com a voz.
- O ganho de tempo é estimativa; só a medição no aparelho vale.
