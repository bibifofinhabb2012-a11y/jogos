# Gera klatt/src/eq.h: filtro que corrige o timbre (ganho em dB por frequência, fase mínima, 16 kHz).
import os, sys, numpy as np
PONTOS = [(0,0),(200,2),(400,0),(650,1),(1000,2),(1500,3),(2150,6),(2850,7),(3600,9),(4350,8),(5100,0),(5800,-8),(8000,-18)]
forca = float(sys.argv[1]) if len(sys.argv) > 1 else 1.0
N, TAPS = 1024, 64
f = np.fft.rfftfreq(N, 1/16000)
ganho = np.interp(f, *zip(*PONTOS)) * forca
log = ganho * np.log(10) / 20
cep = np.fft.irfft(log)
janela = np.zeros(N); janela[0] = janela[N//2] = 1; janela[1:N//2] = 2
h = np.fft.irfft(np.exp(np.fft.rfft(cep * janela)))[:TAPS]
h[-16:] *= np.linspace(1, 0, 16)
destino = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "klatt", "src", "eq.h")
with open(destino, "w") as a:
	a.write("// Gerado por ferramentas/equalizador.py\n#define EQ_TAPS %d\nstatic const double EQ[EQ_TAPS]={%s};\n" % (TAPS, ",".join("%.7f" % v for v in h)))
