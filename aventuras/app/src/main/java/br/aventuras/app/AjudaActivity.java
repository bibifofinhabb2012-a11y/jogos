package br.aventuras.app;

/** Ajuda e créditos. */
public class AjudaActivity extends TelaBase {
    @Override protected void desenha() {
        titulo("Ajuda");
        secao("Como se joga");
        texto("O jogo conta onde você está e o que há por perto. Você responde com um comando curto, em geral um verbo e uma coisa: "
                + "pegar lanterna, abrir porta, ler livro. Pode escrever com ou sem acento.");
        texto("Para andar: norte, sul, leste, oeste, cima, baixo. Vale a primeira letra: N, S, L, O, C, B. Na Caverna Colossal também valem "
                + "nordeste, noroeste, sudeste, sudoeste, ou NE, NO, SE, SO, e nomes de lugares, como casa ou floresta.");
        texto("Outros comandos: olhar, inventário, pontos, ajuda, abandonar. Escreva ajuda dentro do jogo para as dicas do próprio jogo.");
        secao("Jeitos de comandar");
        texto("Escrever: digite e toque em Enviar.");
        texto("Falar: toque em Falar o comando e diga, por exemplo, pegar lanterna.");
        texto("Menu do TalkBack: com o foco no texto do lugar, abra o menu de ações. Aparece só o que está à vista ou com você. "
                + "O botão Ações daqui mostra a mesma lista.");
        texto("Bússola: passe o dedo pelos botões para sentir a vibração de cada direção e dê dois toques para andar.");
        texto("Inclinar: segure o botão Segure e incline, incline o celular para a direção e solte. A frente é o norte, a direita é o leste. "
                + "Com o TalkBack, dê dois toques e segure; ou dê dois toques para começar, incline e dê dois toques de novo para andar. Volte ao meio para desistir.");
        texto("Sacudir o celular repete a última resposta.");
        texto("Fone: tocar ou pausar repete, próxima abre a fala do comando, anterior olha o lugar.");
        secao("Vibração de cada direção");
        texto("Norte, uma curta. Sul, duas curtas. Leste, uma longa. Oeste, duas longas. As diagonais juntam as duas: nordeste é uma curta e uma longa. "
                + "Cima, três que ficam mais fortes. Baixo, três que ficam mais fracas.");
        secao("Roteiros do ScriptVox");
        texto("Cada tecla que o roteiro espera vira um botão com nome. Também dá para escrever a tecla, dizer o número ou uma parte da opção. "
                + "Nos livros-jogo há o botão Voltar uma escolha, desligado no modo clássico, e o Diário mostra os finais já encontrados.");
        texto("Em Abrir outro roteiro, escolha um arquivo .pro, um zip ou uma pasta. Se o roteiro lê outros arquivos, use a pasta ou o zip: "
                + "ele procura pelo nome, ao lado do roteiro. O que só existe no Windows, como abrir programas e internet, é avisado e pulado.");
        secao("Salvar");
        texto("O jogo se guarda sozinho a cada comando. O botão Salvar guarda um ponto com nome, para voltar a ele quando quiser.");
        secao("Créditos");
        texto("Ilha do Pirata: original em BASIC de David Meny, 1985, Menco. Versão em português e em Pascal de Antonio Borges, 2001, "
                + "com contribuições de Paulo Santos Ramos, 2006. Projeto DOSVOX, UFRJ.");
        texto("Caverna Colossal: original de Will Crowther e Don Woods. Versão em C de J. R. Jaeger e Jerry D. Pohl. "
                + "Versão em português e em Pascal de Antonio Borges, 2001. Projeto DOSVOX, UFRJ.");
        texto("Fuga de San Quentin: programa de Yuri Melo, reescrito e adaptado por Antonio Borges. Sonorização e ajustes originais de "
                + "Leondeniz Freitas, Débora e Glauco Férius. Projeto DOSVOX, UFRJ.");
        texto("Leitor de roteiros feito a partir do comportamento do ScriptVox do Projeto DOSVOX. Assalto ao Mestre Arsenal: roteiro de Tiago Melo Casal, "
                + "aventura da revista Dragão Brasil 11. Aventura X-Com: Anderson Alves da Fonseca. Combate CDZ e a ideia do Resta 1: Léo Augusto Tarilonte Junior. "
                + "Pedra, papel ou tesoura: Olivia Jogavox.");
        texto("Os sons são sintetizados pelo próprio aplicativo.");
        String v = "";
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            // o próprio pacote sempre existe
        }
        texto("Versão " + v + ".");
    }
}
