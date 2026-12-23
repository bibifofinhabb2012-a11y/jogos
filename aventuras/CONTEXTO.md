# Aventuras

Jogos de texto do DOSVOX num app só: Ilha do Pirata, Caverna Colossal, Fuga de San Quentin, Resta 1, Soma 15 e um leitor de roteiros ScriptVox (.pro).

Tecnologia: Java nativo, sem bibliotecas. Minha área: `app/src/main/java/br/aventuras/app/`.
- `motor/` é Java puro (sem Android): `Jogo` (base), `Pirata`, `Colossal`, `Roteiro` (leitor .pro), `Correcoes` (consertos aplicados ao carregar um roteiro conhecido), `Tabuleiro`, `Resta1`, `Soma15`, `Partida` (jogo, diário, voltar escolha), `Cofre` (salvar e abrir), `Sintetizador` (todos os sons).
- Telas: `MainActivity`, `JogoActivity`, `TabuleiroActivity`, `DiarioActivity`, `SalvosActivity`, `AjustesActivity`, `AjudaActivity`, base em `TelaBase`. Apoio: `Sons`, `Movimento` (sacudir e inclinar), `Direcao`, `Guarda` (arquivos), `Roteiros` (embutidos e abertos pela pessoa), `Tema`, `Cena` (desenho, escondido do leitor).
- Textos do Colossal: `app/src/main/resources/colossal/`, gerados por `ferramentas/textos_colossal.py`.

Fluxo: comando (digitado, voz, menu do TalkBack, bússola, inclinar, fone) vai para `Partida.comando`, que devolve texto e sons; salva sozinho a cada comando.

NUNCA pôr no repositório os roteiros .pro e os textos deles: têm autoria de outras pessoas e o repositório é público. Eles entram só no APK montado na sessão, em `app/src/main/assets/roteiros/` (fora do git), com `python3 -I aventuras/ferramentas/roteiros.py <pasta dos arquivos> aventuras/app/src/main/assets/roteiros`. O fluxo do GitHub monta sem eles.

Testes: `bash aventuras/testes/testar.sh` (motores, sons, roteiros se estiverem na pasta local).

## Estado Atual
- 0.1 rodou tudo certo no Poco. 0.2 acrescenta a Fuga de San Quentin (`motor/SanQuentin`), não testada em aparelho.
- 0.1: tudo escrito e o APK montado na sessão, assinado com chave de depuração. Testes dos motores passam. 

## Próximo Passo
- Teste do San Quentin no Poco. Depois, decidir se compila na `main` (sairia sem os roteiros embutidos).
- Fora daqui faltam: `aventuras` na lista de Java do hook `testar-apps.sh` e no mapa do `CLAUDE.md`.
