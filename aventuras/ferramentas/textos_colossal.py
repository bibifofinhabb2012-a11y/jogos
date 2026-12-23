"""Converte os textos e o mapa do Colossal do DOSVOX (cp1252) para os recursos do app (UTF-8), corrigindo erros de digitação.

Uso: python3 -I textos_colossal.py <pasta dos ADVPOR1..7.TXT> <COLCAVE.PAS> <pasta de saída>
Cada correção precisa bater com o original: se não bater, o script para e diz qual foi.
"""
import re, sys
from pathlib import Path

NOMES = {1: "lugares", 2: "curtos", 3: "objetos", 4: "mensagens", 5: "avaliacao", 6: "palavras", 7: "extras"}

CORRIGIR = {
    1: [
        ("se extende", "se estende"), ("maquedame", "macadame"), ("Você está no extremidade", "Você está na extremidade"),
        ("Você está no beira", "Você está na beira"), ("com um coluna laranja", "com uma coluna laranja"),
        ("norte/sul segredo", "norte/sul secreto"), ("considerávelmente", "consideravelmente"),
        ("Se você você descer não pode ser capaz para voltar para cima", "Se você descer, pode não ser capaz de voltar para cima"),
        ("var dar", "vai dar"), ("fluxo dágua", "fluxo d'água"), ("de um imensa", "de uma imensa"), ("cobrem as paredes. Um passagem", "cobrem as paredes. Uma passagem"),
        ("Uma luz tímida pode ser visto", "Uma luz tímida pode ser vista"), ("para para cima", "para cima"),
        ("extremidado", "extremidade"), ("distingüidos", "distinguidos"), ("cinqüenta", "cinquenta"),
        ("cada um contém", "cada uma contém"), ("está um grade", "está uma grade"), ("castata", "cascata"),
        ("mas o único bit está", "mas o único grande está"), ("estendem para cima bem mais", "se estendem para cima bem mais"),
        ("para você para seguir por ela", "para você seguir por ela"),
        ("muito alto para cima para\nque", "alto demais para\nque"), ("de um muito longo corredor", "de um corredor muito longo"),
    ],
    2: [
        ("é de muito pequena para você para proseguir", "é pequena demais para você prosseguir"), ("maquedame", "macadame"),
        ("um cova", "uma cova"), ("considerávelmente", "consideravelmente"), ("var dar", "vai dar"), ("fluxo dágua", "fluxo d'água"),
        ("de um imensa", "de uma imensa"), ("Você está no cobertor", "Você está na coberta"), ("apertado norte sul", "apertado norte/sul"),
        ("Rei da Montanha", "rei da montanha"), ("rei de montanha", "rei da montanha"),
    ],
    3: [
        ("vime pequeno jogada", "vime pequena jogada"), ("Porta rustica", "Porta rústica"), ("*Fissure", "*Fissura"),
        ('do "Espeleologista Hoje" revista aqui', 'da revista "Espeleologista Hoje" aqui'), ("garrafa da água", "garrafa de água"),
        ("insiste que em você jogue para ele\n algum tesouro antes poder", "insiste em que você jogue para ele\n algum tesouro antes de poder"),
        ("Há a gentil urso", "Há um gentil urso"), ("Há a urso", "Há um urso"), ("mensagem rabiscado", "mensagem rabiscada"),
    ],
    4: [
        ("benvindo à Aventura", "boas-vindas à Aventura"), ("Bem-vindo à Aventura!", "Boas-vindas à Aventura!"),
        ("apareceu vindo um canto", "apareceu vindo de um canto"), ("eu não me é permitido", "não me é permitido"),
        ("prosseguir que você provável cairá", "prosseguir, você provavelmente cairá"), ("quando você aproxima\n", "quando você se aproxima\n"),
        ("Já era trancado.", "Já estava trancada."), ("é agora desligada", "está agora desligada"),
        ("Existe nenhum modo de passar pelo o urso", "Não existe nenhum modo de passar pelo urso"),
        ("Atacando a serpente tanto não funciona quando é muito perigoso.", "Atacar a serpente não funciona e, além disso, é muito perigoso."),
        ("algumas das palavras eu conheço", "algumas das palavras que eu conheço"), ("o jogo que você pode", "o jogo, você pode"),
        ("normalmente consegue você para a\ncasa se estiver qualquer lugar", "normalmente leva você para a\ncasa se estiver em qualquer lugar"),
        ("sair um quarto", "sair de um quarto"), ("acabou\natrás na passagem", "acabou\nde volta na passagem"),
        ("não pode enter sem", "não pode entrar sem"), ("imensos carvalho árvores de maple", "imensos carvalhos e bordos"),
        ("a visibilidade de ano é", "a visibilidade é"), ("mas viagem é bastante", "mas a viagem é bastante"),
        ("Oh meu querido, você", "Puxa vida, você"), ("reincarnar", "reencarnar"), ("algo der erra.....", "algo der errado....."),
        ("onde fiz que eu ponha minha", "onde foi que eu pus minha"), ("Eu acredito o que você quer", "Eu acredito que o que você quer"),
        ("Além isso", "Além disso"), ("Você é muito bobo, anões", "Que bobagem, anões"), ("Sua garrafa já é cheia", "Sua garrafa já está cheia"),
        ("bastante completamente enferrujadas agora e não moverão", "completamente enferrujadas agora e não se moverão"),
        ("Você iria melhor solicitar um inventário e deixar algo", "Seria melhor solicitar um inventário e deixar algo"),
        ("--- STRAIN! ---", "--- FORÇA! ---"), ("--- WRENCH! ---", "--- TRANCO! ---"), ("bivalvulares", "bivalves"),
        ("Ele prontamente estala", "Ela prontamente estala"), ("vendo como como está", "vendo como está"),
        ("está por aqui perto aqui em algum lugar", "está por aqui perto em algum lugar"),
        ('(or "pausar" or "salvar")', '(ou "pausar" ou "salvar")'), ("os créditos completo", "os créditos completos"),
        ("que eu nunca para exiba", "que eu nunca exiba"), ("você não achou eles\ntodos ainda", "você não achou\ntodos eles ainda"),
        ("muito alto para você para alcançar", "muito alto para você alcançar"), ("desapare em", "desaparece em"),
        ('suficiente.".', 'suficiente".'), ("Enquanto que você", "Enquanto você"), ("amarras de ponte", "amarras da ponte"),
        ("alarga um grito agudo surpreso", "dá um grito agudo de surpresa"), ("desiste de perseguição", "desiste da perseguição"),
        ("precisa ajudar para", "precisa de ajuda para"), ("É melhor ir para buscar", "É melhor ir buscar"), ('"Esto não', '"Este não'),
        ("iste parece com", "isto parece"), ("dizer que que eu", "dizer que eu"), ("Devia prosseguir", "Deseja prosseguir"),
        ("levam o aventureiro conquistador\npara fora", "levam você em triunfo\npara fora"),
    ],
    5: [  # avaliações sem supor gênero
        ("Você é obviamente um amador.  Melhor", "Sua pontuação ainda é de nível amador. Melhor"),
        ("qualifica você como um aventureiro da classe noviço", "coloca você na classe iniciante da aventura"),
        ('a avaliação: "aventureiro junior"', "a classe júnior da aventura"),
        ('Você pode agora considerar você mesmo um "aventureiro sênior"', "Você alcançou a classe sênior da aventura"),
        ('o estado de "aspirante a mestre aventureiro" .', "o estado de aspirante à maestria da aventura."),
        ("coloca você como mestre aventureiro classe c", "coloca você na maestria da aventura, classe C"),
        ("coloca você como mestre aventureiro classe b", "coloca você na maestria da aventura, classe B"),
        ("coloca você como mestre aventureiro classe a", "coloca você na maestria da aventura, classe A"),
        ("Todos os aventureiros rendem tributo a você, grande mestre aventureiro!", "Toda a gente da aventura rende tributo a você, lenda da Caverna Colossal!"),
    ],
    6: [
        ("jusante      M 4", "jusante      M 5"),    # rio abaixo é 5 no mapa; com 4 levava rio acima
        ("passos       M 45", "passos       M 34"),  # 45 é norte
        ("extingüir", "extinguir"), ("tranqüilizar", "tranquilizar"),
    ],
    7: [("' o que?'", "' o quê?'"), ("'O que faz que você quer fazer com '", "'O que você quer fazer com '"), (" pontos mais.'", " pontos a mais.'"), ("atingem  você", "atingem você")],
}

# Palavras que faltavam: movimentos do mapa sem palavra nenhuma, sinônimos e formas curtas.
NOVAS = """
# acrescentadas neste app
caverna      M 67
leito        M 16
gigantesco   M 27
macadame     M 18
ponte        M 41
trepar       M 56
b            M 30
derramar     V 13
despejar     V 13
apanhar      V 01
agarrar      V 01
botar        V 02
por          V 02
apagar       V 08
dar          V 17
arremessar   V 17
i            V 20
agitar       V 09
tesouros     O 55
mensagens    O 36
"""


def main():
    origem, cave, saida = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
    saida.mkdir(parents=True, exist_ok=True)
    falhas = []
    for n, nome in NOMES.items():
        arq = [p for p in origem.iterdir() if p.name.upper().endswith(f"ADVPOR{n}.TXT")]
        t = arq[0].read_bytes().decode("cp1252").replace("\r\n", "\n").replace("\x1a", "")
        for de, para in CORRIGIR[n]:
            if para is None:
                continue
            if de not in t:
                falhas.append((n, de))
            t = t.replace(de, para)
        if n == 6:
            t = t.rstrip("\n") + "\n" + NOVAS
        (saida / f"{nome}.txt").write_text(t.rstrip("\n") + "\n", encoding="utf-8")
    if falhas:
        sys.exit("Correções que não bateram: " + repr(falhas))
    pas = cave.read_bytes().decode("cp1252")
    pas = pas[pas.index("cave: array"):]
    pas = re.sub(r"'\s*\+\s*'", "", pas)
    linhas = re.findall(r"'([0-9,]+)'", pas)
    assert len(linhas) == 140, len(linhas)
    linhas = [l.replace("65307000", "653007000").strip(",") for l in linhas]  # faltava um zero no original
    (saida / "mapa.txt").write_text("\n".join(linhas) + "\n", encoding="utf-8")
    print("ok")


main()
