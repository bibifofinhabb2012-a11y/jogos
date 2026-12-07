import sys, os, numpy as np
from PIL import Image
from scipy import ndimage as nd
ORIG, SAIDA = sys.argv[1], sys.argv[2]
os.makedirs(SAIDA, exist_ok=True)
NUM = {}
for f in sorted(os.listdir(ORIG)):
    im = np.asarray(Image.open(os.path.join(ORIG, f)).convert('RGB')).astype(float)
    H, W, _ = im.shape
    g = im.mean(2); sat = im.max(2) - im.min(2)
    papel = np.median(g)
    tinta = (g < papel - 50) & (sat < 70)
    r0, r1 = int(.06 * H), int(.44 * H)
    def coluna(a, b, padrao):
        c = tinta[r0:r1, int(a * W):int(b * W)].mean(0)
        return int(a * W) + int(np.argmax(c)) if c.max() > .4 else int(padrao * W)
    bx = coluna(.42, .62, .51); rx = coluna(.88, .99, .95)
    lin = tinta[int(.005 * H):int(.1 * H), bx:rx].mean(1)
    ty = int(.005 * H) + int(np.argmax(lin)) if lin.max() > .4 else int(.05 * H)
    x0, x1, y0, y1 = bx + 2, rx - 7, ty + 7, int(.6 * H)
    reg = tinta[y0:y1, x0:x1]
    # linhas de texto: faixas de linhas com tinta, emendando buracos pequenos
    tem = reg.sum(1) > 0
    tem = nd.binary_closing(tem, structure=np.ones(int(.012 * H)))
    lab, n = nd.label(tem)
    faixas = [np.where(lab == k)[0] for k in range(1, n + 1)]
    # descarta restos da moldura: faixas baixas ou com pouca tinta
    faixas = [fx for fx in faixas if len(fx) >= .01 * H and reg[fx[0]:fx[-1] + 1].sum() > 150]
    if not faixas: print(f, 'sem texto'); Image.fromarray(im.astype(np.uint8)).save(os.path.join(SAIDA, f), quality=92); continue
    bloco = [faixas[0]]
    for fx in faixas[1:]:
        if fx[0] - bloco[-1][-1] < .03 * H: bloco.append(fx)
        else: break
    ya, yb = bloco[0][0], bloco[-1][-1]
    apagar = np.zeros_like(reg)
    comp, m = nd.label(reg, structure=np.ones((3, 3)))
    for k, sl in enumerate(nd.find_objects(comp), 1):
        h = sl[0].stop - sl[0].start; w = sl[1].stop - sl[1].start
        if w > .25 * reg.shape[1] or h > .05 * H: continue  # linhas da moldura
        if sl[0].start >= 0 and sl[0].stop <= max(yb + 3, int(.47 * H) - y0): apagar[sl] |= comp[sl] == k
    NUM[f] = (x0, x1, y0 + ya)
    # marcas de lápis (mais claras que a tinta) no resto da caixa
    lapis = (g[y0:y1, x0:x1] < papel - 22) & (sat[y0:y1, x0:x1] < 60)
    lapis[int(.47 * H) - y0:] = False
    c2, m2 = nd.label(lapis, structure=np.ones((3, 3)))
    for k, sl in enumerate(nd.find_objects(c2), 1):
        h = sl[0].stop - sl[0].start; w = sl[1].stop - sl[1].start
        if (w < .25 * reg.shape[1] and h < .05 * H) or (w < .06 * W and h < .4 * H): apagar[sl] |= c2[sl] == k
    mascara = np.zeros((H, W), bool); mascara[y0:y1, x0:x1] = apagar
    mascara = nd.binary_dilation(mascara, iterations=3)
    peso = (~mascara & ~tinta & ~((g < papel - 22) & (sat < 60))).astype(float)
    viz = np.zeros((H, W), bool); viz[max(0, y0 - 40):y1 + 40, max(0, x0 - 5):x1 + 5] = True
    peso *= viz
    saida = im.copy()
    ruido = nd.gaussian_filter(np.random.default_rng(int(f[:2])).normal(0, 7, (H, W)), 1.0)
    for c in range(3):
        fundo = nd.gaussian_filter(im[:, :, c] * peso, 14) / (nd.gaussian_filter(peso, 14) + 1e-6)
        saida[:, :, c] = np.where(mascara, fundo + ruido, im[:, :, c])
    out = Image.fromarray(np.clip(saida, 0, 255).astype(np.uint8))
    # número da carta de volta, centralizado no alto da caixa, como o impresso
    from PIL import ImageDraw, ImageFont
    d = ImageDraw.Draw(out)
    fonte = ImageFont.truetype('/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf', int(.036 * H))
    t = str(int(f[:2])) + '.'
    x0_, x1_, yt = NUM[f]
    d.text(((x0_ + x1_) / 2, yt), t, font=fonte, fill=(45, 38, 32), anchor='mt')
    out.save(os.path.join(SAIDA, f), quality=92)
print('ok')
