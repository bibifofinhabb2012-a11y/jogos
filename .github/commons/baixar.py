"""Baixa as frentes (imagens ímpares: 01, 03, ... 71) de baralhos digitalizados pela BnF no Commons, em 900 px de altura."""
import json, os, time, urllib.parse, urllib.request

API = 'https://commons.wikimedia.org/w/api.php'
UA = 'TarotAcessivelBuild/1.0 (https://github.com/bibifofinhabb2012-a11y/jogos; accessibility app)'
BARALHOS = {
    'lenormand-fr': ('Jeu de cartes divinatoire, dit "Petit Lenormand" - estampe - btv1b10529584r', 74),
    'lenormand-de': ('Die achten Wahrsagekarten des Kartenschlägerin Melle Lenormand in Paris - jeu divinatoire - estampe - Melle Lenormand - btv1b105433047', 74),
}


def pedir(params):
    dados = urllib.parse.urlencode(dict(params, format='json', formatversion='2')).encode()
    for t in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(API, data=dados, headers={'User-Agent': UA}), timeout=60) as r:
                return json.load(r)
        except Exception as e:
            print('erro', e); time.sleep(5 * (t + 1))
    raise SystemExit('sem resposta')


for nome, (base, total) in BARALHOS.items():
    pasta = 'commons-candidatos/baixadas/' + nome
    os.makedirs(pasta, exist_ok=True)
    titulos = ['File:%s (%02d of %d).jpg' % (base, n, total) for n in range(1, 73, 2)]
    for i in range(0, len(titulos), 12):
        r = pedir({'action': 'query', 'titles': '|'.join(titulos[i:i + 12]), 'prop': 'imageinfo', 'iiprop': 'url', 'iiurlheight': 900})
        for p in r['query']['pages']:
            ii = (p.get('imageinfo') or [{}])[0]
            if not ii.get('thumburl'):
                print('faltou', p['title']); continue
            n = (int(p['title'].split('(')[-1].split(' ')[0]) + 1) // 2
            with urllib.request.urlopen(urllib.request.Request(ii['thumburl'], headers={'User-Agent': UA}), timeout=120) as resp:
                open('%s/%02d.jpg' % (pasta, n), 'wb').write(resp.read())
            time.sleep(0.5)
    print(nome, len(os.listdir(pasta)))
