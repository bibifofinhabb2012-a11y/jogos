import sys, os, json, random, time, numpy as np
from multiprocessing import Pool
S='/tmp/claude-0/s/148165151500/scratchpad/'
exec(open(S+'aval.py').read().split('def inicia')[0])
R='/home/user/jogos/voz-formantes/ferramentas/amostra.py'
CODIGO=open(R).read().split('frase = "Oi!')[0].replace('pt.preparar(ipa.data)','APLICA(pt,vozes); pt.preparar(ipa.data)')
ATUAL=[None,None]
def aplica(P,pt,vozes):
    for k,v in P.items():
        c=k.split('.')
        if c[0]=='pt': setattr(pt,c[1],v)
        elif c[0]=='voz': vozes.BASE[c[1]]=v
        elif c[0]=='dur': pt.DURACAO[c[1]]=v
        elif c[0]=='cons': pt.CONSOANTES.setdefault(c[1],{})[c[2]]=v
        elif c[0]=='coda': pt.CODA[c[1]]=v
        elif c[0]=='nh': pt.NH[c[1]]=v
def inicia():
    global M
    from faster_whisper import WhisperModel
    M=WhisperModel(os.environ.get("MODELO","base"),device="cpu",compute_type="int8",cpu_threads=1)
def carrega(P):
    chave=json.dumps(P,sort_keys=True)
    if ATUAL[0]!=chave:
        for m in [m for m in sys.modules if m.startswith('faisca')]: del sys.modules[m]
        F={'__file__':R,'APLICA':lambda pt,v: aplica(P,pt,v)}
        sys.argv=['a',S+'libatual.so']; exec(CODIGO,F); ATUAL[:]=[chave,F]
    return ATUAL[1]
exec('def prob'+open(S+'aval.py').read().split('def prob')[1].split('def um')[0].replace("def prob(t):","def _p(t,F):").replace("def _p","",1) if False else '')
def prob(a):
    P,t,vel=a
    from faster_whisper.tokenizer import Tokenizer
    F=carrega(P)
    x=np.asarray(F['falar'](t,'faisca',vel),dtype=np.float32); x=x/(np.abs(x).max()+1)*0.8; x=np.pad(x,4000)
    tk=Tokenizer(M.hf_tokenizer,True,task="transcribe",language="pt")
    m=M.feature_extractor(x); n=m.shape[-1]; m=np.pad(m,((0,0),(0,max(0,3000-n))))[:,:3000]
    r=M.model.align(M.encode(m),tk.sot_sequence,[tk.encode(" "+t)],min(n,3000))[0]
    return float(np.mean(np.log(np.maximum(r.text_token_probs,1e-6))))
def base():
    F=carrega({}); pt,vz=F['pt'],F['vozes']; P={}
    for n in 'RITMO TRANSICAO FECHO ESTOURO TONICA ATONA SURDA NASAL_B1 JANELA_FORMANTES JANELA_SUAVE ALONGA_FIM'.split(): P['pt.'+n]=getattr(pt,n)
    for k,v in vz.BASE.items(): P['voz.'+k]=v
    for c in 'p t k b d ɡ f v s z ʃ ʒ h ɾ l ʎ m n ɲ t͡ʃ d͡ʒ j w'.split():
        P['dur.'+c]=pt.DURACAO.get(c,1.0)
        d=F['ipa'].data.get(c,{})
        nomes=['voiceAmplitude','cf1','cf2','cf3']
        if c in 'p t k b d ɡ f v s z ʃ ʒ h t͡ʃ d͡ʒ'.split(): nomes+=['fricationAmplitude','parallelBypass','pa2','pa3','pa4','pa5','pa6']
        if c in ('p','t','k','f','s','ʃ','h'): nomes.remove('voiceAmplitude')
        for n in nomes: P[f'cons.{c}.{n}']=float(d.get(n,1.0 if n=='voiceAmplitude' else 0.0))
    for n,v in pt.CODA.items(): P['coda.'+n]=v
    for n,v in pt.NH.items(): P['nh.'+n]=v
    return P
def variar(k,v):
    n=k.split('.')[-1]
    if n.startswith('pa') and len(n)==3 or n=='parallelBypass': return [min(1,v+0.35),max(0,v-0.35)]
    if n=='fricationAmplitude': return [min(1.5,v*1.5+0.1),v*0.6]
    if n=='voiceAmplitude': return [min(1.3,v+0.25),max(0,v-0.25)]
    if n in ('cf1','cf2','cf3'): return [v*1.18,v*0.85]
    if n in ('cf4','cf5'): return [v*1.08,v*0.92]
    if k.startswith('dur.') or n in ('FECHO','ESTOURO','SURDA'): return [v*1.3,v*0.75]
    return [v*1.2,v*0.83]
if __name__=="__main__":
    random.seed(int(sys.argv[1])); fim=time.time()+float(sys.argv[2])*60
    pool=Pool(4,inicia)
    nota=lambda P,F: float(np.mean(pool.map(prob,[(P,t,1.0) for t in F],1)))
    B0=base(); arq=S+'melhor.json'
    P=dict(B0); 
    if os.path.exists(arq): P.update(json.load(open(arq)))
    atual=nota(P,A); print('inicio',atual,'B',nota(P,B),len(P),flush=True)
    chaves=list(P); aceitos=0; feitos=0
    while time.time()<fim:
        random.shuffle(chaves); chaves.sort(key=lambda k: 0 if k.startswith(("pt.","voz.")) else 1 if k.startswith("dur.") else 2)
        for k in chaves:
            if time.time()>fim: break
            for v in variar(k,P[k]):
                if v==P[k]: continue
                Q=dict(P,**{k:v}); n=nota(Q,A); feitos+=1
                if n>atual+0.012:
                    P,atual=Q,n; aceitos+=1
                    json.dump({k:v for k,v in P.items() if v!=B0[k]},open(arq,'w'),ensure_ascii=False)
                    print(feitos,k,round(v,3),round(n,3),flush=True)
                    if aceitos%10==0: print('   B',round(nota(P,B),3),flush=True)
                    break
    print('fim',feitos,aceitos,'A',atual,'B',nota(P,B))
