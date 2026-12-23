# Cópia-síntese: mede uma gravação a cada 5 ms e refaz a fala no motor da Faísca.
# Uso: copia_voz.py gravacao.wav [saida.wav] [speechPlayer.dll]
import array, importlib.util, os, sys, wave
import numpy as np
import parselmouth
from parselmouth.praat import call

AQUI = os.path.dirname(os.path.abspath(__file__))
TAXA, PASSO = 16000, 0.005


def motor():
	for pasta in (AQUI, os.path.join(AQUI, "..", "klatt", "synthDrivers", "faisca")):
		caminho = os.path.join(pasta, "speechPlayer.py")
		if os.path.exists(caminho):
			spec = importlib.util.spec_from_file_location("speechPlayer", caminho)
			m = importlib.util.module_from_spec(spec)
			spec.loader.exec_module(m)
			return m
	raise SystemExit("Não achei o speechPlayer.py ao lado deste programa.")


def medir(caminho):
	som = parselmouth.Sound(caminho).convert_to_mono()
	if som.duration < 0.2:
		raise SystemExit("A gravação é curta demais.")
	som = call(som, "Resample", TAXA, 50)
	tom = som.to_pitch(time_step=PASSO, pitch_floor=60, pitch_ceiling=450)
	meio = np.median([v for v in tom.selected_array["frequency"] if v > 0] or [120])
	# faixa onde procurar os formantes: os valores que um reconhecedor de fala entendeu melhor
	teto = 5000 if meio < 165 else 4800
	formantes = som.to_formant_burg(time_step=PASSO, max_number_of_formants=5,
		maximum_formant=teto, window_length=0.035)
	x = som.values[0]
	n = int(som.duration / PASSO)
	tempos = (np.arange(n) + 0.5) * PASSO
	f0 = np.array([tom.get_value_at_time(t) for t in tempos])
	f0 = np.where(np.isfinite(f0), f0, 0)
	meia = int(TAXA * 0.01)
	pedacos = [x[max(0, int(t * TAXA) - meia):int(t * TAXA) + meia] for t in tempos]
	volume = np.array([np.sqrt(np.mean(p ** 2)) if len(p) else 0 for p in pedacos])
	volume /= np.percentile(volume, 98) + 1e-9
	trilhas = []
	for i, reserva in enumerate((500, 1500, 2500, 3500, 4500), 1):
		f = np.array([formantes.get_value_at_time(i, t) for t in tempos])
		b = np.array([formantes.get_bandwidth_at_time(i, t) for t in tempos])
		f = np.where(np.isfinite(f), f, reserva)
		b = np.clip(np.where(np.isfinite(b), b, 200), 60, 700)
		for v in (f, b):
			v[:] = [np.median(v[max(0, k - 1):k + 2]) for k in range(n)]  # tira os pulos
		trilhas.append((f, b))
	chiado = []  # energia por região dos agudos, para os sons sem voz
	for p in pedacos:
		p = np.pad(p, (0, max(0, 2 * meia - len(p))))[:2 * meia]
		e = np.abs(np.fft.rfft(p * np.hanning(len(p)), 512)) ** 2
		f = np.fft.rfftfreq(512, 1 / TAXA)
		chiado.append([np.sqrt(e[(f >= a) & (f < c)].sum()) for a, c in ((800, 1800), (1800, 3000), (3000, 4500), (4500, 8000))])
	return f0, volume, trilhas, np.array(chiado)


def refazer(sp, entrada):
	f0, volume, trilhas, chiado = medir(entrada)
	fala = sp.SpeechPlayer(TAXA)
	ultimo = 120.0
	for k in range(len(f0)):
		q = sp.Frame()
		vozeado = f0[k] > 0
		ultimo = f0[k] if vozeado else ultimo
		q.voicePitch = q.endVoicePitch = ultimo
		forte = float(min(volume[k], 1.2))
		silencio = forte < 0.02
		if vozeado and not silencio:
			q.voiceAmplitude = forte
		elif not silencio:
			q.fricationAmplitude = min(1.5, forte * 3)
			partes = chiado[k] / (chiado[k].max() + 1e-9)
			q.pa3, q.pa4, q.pa5 = (float(v) ** 2 for v in partes[:3])
			q.parallelBypass = float(partes[3])
		for i, (f, b) in enumerate(trilhas, 1):
			setattr(q, "cf%d" % i, f[k]); setattr(q, "pf%d" % i, f[k])
			largura = b[k] * (1.1 if i == 1 else 1.2)  # o 1º formante largo soa fanho
			setattr(q, "cb%d" % i, largura); setattr(q, "pb%d" % i, largura)
		q.cf6 = q.pf6 = 7500; q.cb6 = q.pb6 = 600
		q.cfNP = q.cfN0 = 250; q.cbNP = q.cbN0 = 100
		q.glottalOpenQuotient = 0.3
		q.preFormantGain = 1.0
		q.outputGain = 0.3  # baixo para não estourar; o volume é acertado no fim
		fala.queueFrame(q, 4.875, 4.875)  # o motor soma 2 amostras por quadro: assim dura 5 ms certos
	fala.queueFrame(None, 50, 10)
	som = []
	while True:
		d = fala.synthesize(1024)
		if not d:
			break
		som.extend(d[: d.length])
	som = np.array(som, dtype=float)
	som *= 26000 / (np.abs(som).max() + 1e-9)
	return array.array("h", som.astype(np.int16).tobytes())


def acertar_timbre(caminho, copia):
	"""Aproxima o equilíbrio de graves e agudos da gravação, momento a momento, só em traços largos."""
	original = call(parselmouth.Sound(caminho).convert_to_mono(), "Resample", TAXA, 50).values[0]
	nova = np.asarray(copia, dtype=float) / 32768
	n = min(len(original), len(nova))
	janela, N, H = np.hanning(512), 512, 80

	def espectros(y):
		y = np.pad(y[:n], (N // 2, N))
		return np.array([np.fft.rfft(y[i:i + N] * janela) for i in range(0, len(y) - N, H)])

	def alisar(v, largura, eixo):
		k = np.hanning(largura); k /= k.sum()
		return np.apply_along_axis(lambda a: np.convolve(np.pad(a, largura // 2, mode="edge"), k, "valid")[:len(a)], eixo, v)

	A, B = espectros(original), espectros(nova)
	energia = lambda F: alisar(alisar(np.abs(F) ** 2, 33, 1), 21, 0)
	F = B * np.clip(np.sqrt(energia(A) / (energia(B) + 1e-7)), 1 / 6, 6) ** 0.5
	volume = lambda F: alisar(np.sqrt((np.abs(F) ** 2).sum(1)), 5, 0)
	F *= np.clip(volume(A) / (volume(F) + 1e-6), 0, 6)[:, None]
	y = np.zeros(len(F) * H + N); peso = y.copy()
	for k, f in enumerate(F):
		y[k * H:k * H + N] += np.fft.irfft(f) * janela
		peso[k * H:k * H + N] += janela ** 2
	y = (y / np.maximum(peso, 1e-3))[N // 2:N // 2 + n]
	y *= 26000 / (np.abs(y).max() + 1e-9)
	return array.array("h", y.astype(np.int16).tobytes())


def principal():
	if len(sys.argv) < 2:
		raise SystemExit("Diga qual gravação copiar: copia_voz.py gravacao.wav")
	entrada = sys.argv[1]
	saida = sys.argv[2] if len(sys.argv) > 2 else os.path.splitext(entrada)[0] + "-faisca.wav"
	sp = motor()
	sp.dllPath = os.path.abspath(sys.argv[3] if len(sys.argv) > 3 else os.path.join(AQUI, "speechPlayer.dll"))
	som = acertar_timbre(entrada, refazer(sp, entrada))
	with wave.open(saida, "wb") as w:
		w.setnchannels(1); w.setsampwidth(2); w.setframerate(TAXA); w.writeframes(som.tobytes())
	print("Pronto:", saida)


if __name__ == "__main__":
	principal()
