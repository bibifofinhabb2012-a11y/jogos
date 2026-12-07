"""Procura cartas de Lenormand no Wikimedia Commons e guarda a lista e miniaturas em commons-candidatos/.

A rede da sessão do Claude recebe 429 do Wikimedia; daqui (GitHub Actions) funciona.
"""
import json, os, re, time, urllib.parse, urllib.request

API = 'https://commons.wikimedia.org/w/api.php'
UA = 'TarotAcessivelBuild/1.0 (https://github.com/bibifofinhabb2012-a11y/jogos; accessibility app)'
SAIDA = 'commons-candidatos'
BUSCA = os.environ.get('BUSCA', 'Lenormand')


def pedir(params):
    params = dict(params, format='json', formatversion='2')
    dados = urllib.parse.urlencode(params).encode()
    for tentativa in range(5):
        try:
            req = urllib.request.Request(API, data=dados, headers={'User-Agent': UA})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.load(r)
        except Exception as e:
            print('erro', e); time.sleep(5 * (tentativa + 1))
    raise SystemExit('Wikimedia não respondeu')


def baixar(url, destino):
    req = urllib.request.Request(url, headers={'User-Agent': UA})
    with urllib.request.urlopen(req, timeout=120) as r, open(destino, 'wb') as f:
        f.write(r.read())


os.makedirs(SAIDA + '/miniaturas', exist_ok=True)

# categorias com o termo
cats = set()
for termo in [BUSCA, BUSCA + ' cards', BUSCA + ' deck']:
    r = pedir({'action': 'query', 'list': 'search', 'srsearch': termo, 'srnamespace': 14, 'srlimit': 100})
    cats.update(x['title'] for x in r['query']['search'])
print('todas as categorias:', sorted(cats))
cats = {c for c in cats if re.search(r'card|deck|karte|cartoman|jeu|spiel|oracle|wahrsag|tarot', c, re.I)}
print('categorias de cartas:', sorted(cats))

arquivos = {}
for cat in sorted(cats):
    cont = {}
    while True:
        r = pedir(dict({'action': 'query', 'list': 'categorymembers', 'cmtitle': cat, 'cmtype': 'file', 'cmlimit': 500}, **cont))
        for m in r['query']['categorymembers']:
            arquivos.setdefault(m['title'], set()).add(cat)
        if 'continue' not in r: break
        cont = r['continue']
# busca solta por arquivos
for termo in [BUSCA + ' card', 'Mlle ' + BUSCA, 'Petit ' + BUSCA, BUSCA + ' Karte']:
    r = pedir({'action': 'query', 'list': 'search', 'srsearch': termo, 'srnamespace': 6, 'srlimit': 200})
    for x in r['query']['search']:
        arquivos.setdefault(x['title'], set()).add('(busca)')
print(len(arquivos), 'arquivos')

lista = []
titulos = sorted(arquivos)
for i in range(0, len(titulos), 20):
    lote = titulos[i:i + 20]
    r = pedir({'action': 'query', 'titles': '|'.join(lote), 'prop': 'imageinfo', 'iiprop': 'url|size|extmetadata', 'iiurlwidth': 260})
    for p in r['query']['pages']:
        ii = (p.get('imageinfo') or [{}])[0]
        md = ii.get('extmetadata', {})
        val = lambda k: re.sub('<[^>]+>', '', str(md.get(k, {}).get('value', '')))[:300]
        lista.append({'titulo': p['title'], 'categorias': sorted(arquivos[p['title']]), 'url': ii.get('url'), 'mini': ii.get('thumburl'),
                      'w': ii.get('width'), 'h': ii.get('height'), 'licenca': val('LicenseShortName'), 'autor': val('Artist'),
                      'data': val('DateTimeOriginal'), 'descricao': val('ImageDescription')})
    time.sleep(1)

for n, a in enumerate(lista):
    a['arquivo_mini'] = 'miniaturas/%04d.jpg' % n
    if a['mini'] and n < 900:
        try: baixar(a['mini'], SAIDA + '/' + a['arquivo_mini'])
        except Exception as e: print('miniatura falhou', a['titulo'], e)
        time.sleep(0.3)

with open(SAIDA + '/lista.json', 'w') as f:
    json.dump(lista, f, ensure_ascii=False, indent=1)
print('pronto', len(lista))
