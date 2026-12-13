#!/usr/bin/env python3
"""Gera as imagens das runas (web/runas, web/runas-novo) e web/runas-dados.js a partir de RUNAS-RASCUNHO.md.
Uso: python3 ferramentas/gerar_runas.py   (de dentro de tarot-acessivel/)
Fonte do desenho: GNU FreeMono (GPL com exceção de fonte, tem o bloco Runic). Os textos vêm do rascunho revisado."""
import json, os, re, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

AQUI = os.path.dirname(os.path.abspath(__file__))
RAIZ = os.path.dirname(AQUI)
FONTE = '/usr/share/fonts/truetype/freefont/FreeMono.ttf'

ELDER = [  # glifo, nome, apelido vêm do rascunho; aqui só o glifo
    'ᚠ', 'ᚢ', 'ᚦ', 'ᚨ', 'ᚱ', 'ᚲ', 'ᚷ', 'ᚹ', 'ᚺ', 'ᚾ', 'ᛁ', 'ᛃ', 'ᛇ', 'ᛈ', 'ᛉ', 'ᛊ', 'ᛏ', 'ᛒ', 'ᛖ', 'ᛗ', 'ᛚ', 'ᛜ', 'ᛞ', 'ᛟ']
# Futhark Mais Novo: (nome novo, índice da runa do Elder que dá o texto, glifo)
NOVO = [('Fé', 'Fehu', 'ᚠ'), ('Úr', 'Uruz', 'ᚢ'), ('Thurs', 'Thurisaz', 'ᚦ'), ('Óss', 'Ansuz', 'ᚬ'), ('Reið', 'Raidho', 'ᚱ'),
        ('Kaun', 'Kenaz', 'ᚴ'), ('Hagall', 'Hagalaz', 'ᚼ'), ('Nauð', 'Nauthiz', 'ᚾ'), ('Ís', 'Isa', 'ᛁ'), ('Ár', 'Jera', 'ᛅ'),
        ('Sól', 'Sowilo', 'ᛋ'), ('Týr', 'Tiwaz', 'ᛏ'), ('Bjarkan', 'Berkano', 'ᛒ'), ('Maðr', 'Mannaz', 'ᛘ'), ('Lögr', 'Laguz', 'ᛚ'), ('Ýr', 'Algiz', 'ᛦ')]

def ler_estilo(linhas, titulo):
    ini = next(i for i, l in enumerate(linhas) if l.startswith('## ' + titulo))
    fim = next((i for i in range(ini + 1, len(linhas)) if linhas[i].startswith('## ')), len(linhas))
    saida = []
    for l in linhas[ini:fim]:
        m = re.match(r'^(\d+)\. ([^,]+), ([^.]+)\. (.*)$', l.strip())
        if not m: continue
        resto = m.group(4)
        sem = resto.rstrip().endswith('Sem inversão.')
        resto = re.sub(r'\s*Sem inversão\.$', '', resto)
        pe, _, inv = resto.partition(' Invertida: ')
        saida.append({'n': int(m.group(1)), 'nome': m.group(2), 'apelido': m.group(3), 'pe': pe.strip(), 'inv': inv.strip(), 'sem': sem})
    return saida

def fundo(w, h, semente):
    import random
    r = random.Random(semente)
    im = Image.radial_gradient('L').resize((w, h))          # 0 no centro, 255 nas bordas
    base = Image.new('RGB', (w, h), (58, 52, 66))
    escuro = Image.new('RGB', (w, h), (22, 18, 30))
    im = Image.composite(escuro, base, im.point(lambda v: min(255, int(v * 1.1))))
    ruido = Image.effect_noise((w, h), 18).convert('RGB')
    im = Image.blend(im, ruido, 0.10)
    d = ImageDraw.Draw(im)
    for _ in range(40):                                      # riscos finos de pedra
        x, y = r.randrange(w), r.randrange(h); d.line([x, y, x + r.randint(-40, 40), y + r.randint(-40, 40)], fill=(70, 64, 80), width=1)
    return im.filter(ImageFilter.GaussianBlur(0.6))

def desenhar(glifo, caminho, semente):
    w, h = 400, 600
    im = fundo(w, h, semente)
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([14, 14, w - 15, h - 15], radius=26, outline=(212, 175, 55), width=3)
    d.rounded_rectangle([26, 26, w - 27, h - 27], radius=20, outline=(120, 100, 40), width=1)
    f = ImageFont.truetype(FONTE, 400)
    cx, cy = w // 2, h // 2
    box = d.textbbox((0, 0), glifo, font=f)
    x = cx - (box[0] + box[2]) / 2; y = cy - (box[1] + box[3]) / 2
    luz = Image.new('RGB', (w, h), (0, 0, 0)); dl = ImageDraw.Draw(luz)
    dl.text((x, y), glifo, font=f, fill=(255, 214, 110))
    brilho = luz.filter(ImageFilter.GaussianBlur(14))
    im = Image.composite(Image.blend(im, brilho, 0.6), im, brilho.convert('L').point(lambda v: 255 if v > 8 else 0))
    d = ImageDraw.Draw(im)
    d.text((x + 3, y + 4), glifo, font=f, fill=(10, 8, 14), stroke_width=3, stroke_fill=(10, 8, 14))
    d.text((x, y), glifo, font=f, fill=(246, 226, 160), stroke_width=3, stroke_fill=(246, 226, 160))
    im.save(caminho, 'JPEG', quality=88)

def main():
    linhas = open(os.path.join(RAIZ, 'RUNAS-RASCUNHO.md'), encoding='utf-8').read().split('\n')
    curto, poet = ler_estilo(linhas, 'Estilo 1'), ler_estilo(linhas, 'Estilo 2')
    assert len(curto) == 24 and len(poet) == 24, (len(curto), len(poet))
    elder = []
    for i in range(24):
        c, p = curto[i], poet[i]
        assert c['nome'] == p['nome'] and c['sem'] == p['sem'] and c['n'] == i + 1
        assert c['sem'] == (not c['inv']) and (p['sem'] == (not p['inv'])), c['nome']
        elder.append({'id': 'r%02d' % (i + 1), 'nome': c['nome'], 'apelido': c['apelido'], 'sem': c['sem'],
                      'curto': [c['pe'], c['inv']], 'poetico': [p['pe'], p['inv']]})
    por_nome = {e['nome']: e for e in elder}
    novo = []
    for i, (nn, ref, g) in enumerate(NOVO):
        e = por_nome[ref]
        novo.append({'id': 'n%02d' % (i + 1), 'nome': nn, 'apelido': e['apelido'], 'sem': e['sem'], 'curto': e['curto'], 'poetico': e['poetico']})
    for sub in ('runas', 'runas-novo'): os.makedirs(os.path.join(RAIZ, 'web', sub), exist_ok=True)
    for i, e in enumerate(elder): desenhar(ELDER[i], os.path.join(RAIZ, 'web', 'runas', e['id'] + '.jpg'), i)
    for i, e in enumerate(novo): desenhar(NOVO[i][2], os.path.join(RAIZ, 'web', 'runas-novo', e['id'] + '.jpg'), 100 + i)
    with open(os.path.join(RAIZ, 'web', 'runas-dados.js'), 'w', encoding='utf-8') as f:
        f.write('// Gerado por ferramentas/gerar_runas.py a partir de RUNAS-RASCUNHO.md. Não editar à mão: mude o rascunho e rode o script.\n')
        f.write("'use strict';\n// [nome, apelido, semInversão, [curto em pé, curto invertida], [poético em pé, poético invertida]]\n")
        for nome, lista in (('RUNAS_ELDER', elder), ('RUNAS_NOVO', novo)):
            f.write('const %s = [\n' % nome)
            for e in lista:
                f.write('  [%s],\n' % ', '.join(json.dumps(x, ensure_ascii=False) for x in (e['id'], e['nome'], e['apelido'], e['sem'], e['curto'], e['poetico'])))
            f.write('];\n')
    print('ok', len(elder), len(novo))
main()
