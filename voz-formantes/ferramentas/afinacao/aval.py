# aval.py: quanto o reconhecedor entende a Faísca. Uso: aval.py lib.so [ajustes.py] [--erros]
import sys, re, difflib, types, array, os, numpy as np
from multiprocessing import Pool
S='/tmp/claude-0/s/148165151500/scratchpad/'
A="""O menino comprou um pão na padaria.
Amanhã vai chover muito na cidade.
Você tem três mensagens novas.
O cachorro correu atrás do gato preto.
Minha mãe fez um bolo de chocolate.
A bateria do celular está quase acabando.
Ela mora perto da praia desde criança.
O banco fecha às quatro horas da tarde.
Preciso marcar uma consulta com o médico.
As crianças brincam no quintal da vizinha.
Aquele filme foi muito engraçado.
Abra as configurações do telefone.
O ônibus passou lotado hoje cedo.
Nós vamos viajar no fim do ano.
Coloque o leite dentro da geladeira.
O trabalho ficou pronto ontem à noite.
Quanto custa esse par de sapatos?
Ninguém sabe onde ele guardou a chave.""".split('\n')
B="""A professora explicou a lição com calma.
Hoje o sol nasceu bem bonito.
Ligue para o João depois do almoço.
A janela do quarto ficou aberta.
Ele gosta de ouvir música antes de dormir.
O senhor pode me ajudar, por favor?
Faltam cinco minutos para começar o jogo.
O computador travou de novo.
Comprei frutas e verduras na feira.
A reunião foi adiada para sexta.
Meu irmão trabalha como motorista.
Feche a porta quando sair de casa.
O arquivo foi salvo com sucesso.
Está fazendo muito frio lá fora.
Ela escreveu uma carta para a avó.
Qual é o nome daquela rua?
O preço da gasolina subiu outra vez.
Vamos almoçar juntos no domingo.""".split('\n')
limpa=lambda t:' '.join(re.sub(r'[^\w ]','',t.lower()).split())
def inicia(lib,ajustes):
    global F,M
    os.environ['TAXA']='16000'
    src=open('/home/user/jogos/voz-formantes/ferramentas/amostra.py').read().split('frase = "Oi!')[0]
    F={'__file__':'/home/user/jogos/voz-formantes/ferramentas/amostra.py'}
    sys.argv=['a',lib]; exec(src,F)
    if ajustes: exec(open(ajustes).read(),F)
    from faster_whisper import WhisperModel
    M=WhisperModel("small",device="cpu",compute_type="int8",cpu_threads=1)
def prob(t):
    from faster_whisper.tokenizer import Tokenizer
    x=np.asarray(F['falar'](t,'faisca',float(os.environ.get('VEL','1'))),dtype=np.float32); x=x/(np.abs(x).max()+1)*0.8
    x=np.pad(x,4000)
    tk=Tokenizer(M.hf_tokenizer,True,task="transcribe",language="pt")
    m=M.feature_extractor(x); n=m.shape[-1]
    m=np.pad(m,((0,0),(0,max(0,3000-n))))[:,:3000]
    r=M.model.align(M.encode(m),tk.sot_sequence,[tk.encode(" "+t)],min(n,3000))[0]
    return float(np.mean(np.log(np.maximum(r.text_token_probs,1e-6))))
def um(t):
    x=np.asarray(F['falar'](t,'faisca',float(os.environ.get('VEL','1'))),dtype=np.float32); x=x/(np.abs(x).max()+1)*0.8
    x=np.pad(x,4000)
    seg,_=M.transcribe(x,language="pt",beam_size=5,temperature=0.0,condition_on_previous_text=False,without_timestamps=True)
    o=' '.join(s.text for s in seg)
    a,b=limpa(t),limpa(o)
    return difflib.SequenceMatcher(None,a,b,autojunk=False).ratio(),t,o
if __name__=="__main__":
    aj=next((a for a in sys.argv[2:] if a.endswith('.py')),None)
    if '--p' in sys.argv:
        with Pool(4,inicia,(sys.argv[1],aj)) as p: r=p.map(prob,A+B,1)
        print(round(float(np.mean(r[:18])),3),round(float(np.mean(r[18:])),3)); sys.exit()
    with Pool(4,inicia,(sys.argv[1],aj)) as p: r=p.map(um,A+(B if '--b' in sys.argv else []),1)
    for nome,parte in (('A',r[:18]),('B',r[18:])):
        if parte: print(nome,round(float(np.mean([x[0] for x in parte])),3),end='  ')
    print()
    if '--erros' in sys.argv:
        for n,t,o in r: print(round(n,2),t,'=>',o)
