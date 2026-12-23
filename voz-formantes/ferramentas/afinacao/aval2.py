import sys, re, json, difflib, numpy as np
from multiprocessing import Pool
S = '/tmp/claude-0/s/148165151500/scratchpad/'
src = open(S + 'aval.py').read(); ns = {'re': re}
exec(src[src.index('A="""'):src.index('def inicia')], ns)
base = '/home/user/jogos/voz-formantes/ferramentas/amostra.py'
COD = open(base).read().split('frase = "Oi!')[0].replace('pt.preparar(ipa.data)', 'APLICA(pt,vozes); pt.preparar(ipa.data)')
o = open(S + 'otim.py').read(); exec(o[o.index('def aplica'):o.index('def inicia():')])
def inicia(P):
    global F, M
    F = {'__file__': base, 'APLICA': lambda pt, v: aplica(P, pt, v)}
    sys.argv = ['a', S + 'libatual.so']; exec(COD, F)
    from faster_whisper import WhisperModel
    M = WhisperModel('small', device='cpu', compute_type='int8', cpu_threads=1)
def um(t):
    x = np.asarray(F['falar'](t, 'faisca', 1.0), np.float32) / 32768
    seg, _ = M.transcribe(x, language='pt', beam_size=5, temperature=0.0, condition_on_previous_text=False)
    return difflib.SequenceMatcher(None, ns['limpa'](t), ns['limpa'](' '.join(s.text for s in seg)), autojunk=False).ratio()
if __name__ == '__main__':
    frases = ns['A'] + ns['B']
    for nome, P in (('antes', {}), ('depois', json.load(open(S + 'melhor.json')))):
        with Pool(3, inicia, (P,)) as p: r = p.map(um, frases, 1)
        print(nome, 'ajuste', round(100 * np.mean(r[:18]), 1), 'reserva', round(100 * np.mean(r[18:]), 1))
        inicia(P)
        import wave
        som = F['falar']('Oi, eu sou a Faísca.|O rato roeu a roupa do rei de Roma.|Amanhã vai chover muito na cidade.|Você tem três mensagens, quer ouvir?', 'faisca', 1.0)
        with wave.open(S + 'fx/faisca-' + nome + '.wav', 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000); w.writeframes(som.tobytes())
