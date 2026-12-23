# Ajustes do português do Brasil sobre os fonemas do NV Speech Player (que são do inglês).
import re
import unicodedata

from . import ipa, speechPlayer

NASAL = "\u0303"
_NASAIS = {}

# F1, F2 e F3 (Hz) de cada som em português do Brasil, medidos de ouvido eletrônico
# numa voz de referência masculina. As chaves que terminam em "~" são vogais nasais.
FORMANTES = {
	"a": (650, 1230, 2320), "ɐ": (560, 1350, 2400), "ɛ": (510, 1540, 2360), "e": (345, 1880, 2560),
	"i": (260, 2160, 2760), "ɔ": (540, 950, 2360), "o": (425, 800, 2500), "u": (250, 800, 2270),
	"ɪ": (300, 2000, 2650), "ʊ": (310, 850, 2300), "j": (260, 2160, 2900), "w": (270, 700, 2250),
	"ɐ~": (550, 1170, 2360), "a~": (550, 1170, 2360), "e~": (370, 2050, 2520), "i~": (235, 2080, 2430),
	"o~": (380, 820, 2510), "u~": (280, 980, 2580),
	"m": (325, 1080, 2290), "n": (340, 1500, 2580), "ɲ": (205, 2000, 2900), "ʎ": (270, 1740, 2560),
	"l": (330, 1100, 2650),
}
_NASAIS_SONS = {s: s[0] for s in FORMANTES if s.endswith("~")}


# Ajustes de cada consoante, achados por busca automática comparando o som de palavras curtas.
CONSOANTES = {
	"s": {"fricationAmplitude": 0.3, "pa2": 0, "pa4": 0, "parallelBypass": 0.25, "pa6": 1.0},
	"z": {"fricationAmplitude": 1.0, "parallelBypass": 0},
	"ʃ": {"pa3": 0.65, "pa6": 0, "fricationAmplitude": 0.5, "pa4": 0.35},
	"ʒ": {"pa3": 0.65, "pa4": 1.0, "pa5": 0.35, "pa6": 0.65, "voiceAmplitude": 0.3, "cf1": 250, "cf2": 1600, "cf3": 2700, "fricationAmplitude": 0.5, "pa2": 0.15},
	"f": {"fricationAmplitude": 0.3, "pa3": 0, "pa6": 0.65},
	"v": {"parallelBypass": 0.6, "voiceAmplitude": 0.55, "cf2": 900, "fricationAmplitude": 0.75, "pa4": 0},
	"h": {"fricationAmplitude": 0.15, "pa2": 1.0, "pa5": 0.65, "pa6": 1.0, "parallelBypass": 0},
	"ɾ": {"cf1": 450, "cf3": 2300},
	"l": {"cf1": 250, "cf2": 1200, "cf3": 3000},
	"m": {"cf1": 450, "cf2": 900},
	"n": {"cf1": 450, "voiceAmplitude": 0.55},
	"ɲ": {"voiceAmplitude": 0.8, "cf1": 350, "cf3": 2700},
	"p": {"fricationAmplitude": 0.15, "pa2": 0.15, "parallelBypass": 1.0},
	"b": {"cf3": 2300},
	"t": {"fricationAmplitude": 0.15, "pa5": 0.15},
	"k": {"fricationAmplitude": 0.3, "pa2": 1.0, "parallelBypass": 1.0, "pa4": 0},
	"ɡ": {"cf1": 250, "cf2": 1600, "cf3": 2300},
	"t͡ʃ": {"pa6": 0.65, "fricationAmplitude": 0.75, "pa3": 0.15},
	"d͡ʒ": {"fricationAmplitude": 0.05},
}


RE_PAUSA = re.compile(r"(?<=[.?!,:;])[\s|]+|\|")
# Silêncio (ms, velocidade normal) depois de cada pontuação.
PAUSAS = {".": 350, "!": 350, "?": 350, ":": 300, ";": 220, ",": 100, None: 40}


# Vogal nasal: primeiro formante bem largo e, no fim, um zumbido curto de boca fechada.
NASAL_B1 = 190  # a voz ainda multiplica por 1.4
CODA = {"cf1": 300, "cf2": 1330, "cb1": 140, "cb2": 180, "voiceAmplitude_mul": 0.55, "duracao": 45}
# nh: um "i" nasal que desliza, sem fechar a boca.
NH = {"cf1": 300, "cf2": 2100, "cf3": 2850, "cb1": 75, "voiceAmplitude": 0.75}
JANELA_FORMANTES, JANELA_SUAVE = 110.0, 180.0


def preparar(data):
	"""Acrescenta a data os sons que faltam: vogais nasais, nh e lh."""
	for i, vogal in enumerate("ɐaæeɛioɔuʊɪ"):
		base = data.get("ɐ" if vogal == "æ" else vogal)
		if not base:
			continue
		novo = dict(base)
		novo.update(caNP=0, cb1=NASAL_B1, _isNasal=True)
		chave = chr(0xE000 + i)
		data[chave] = novo
		_NASAIS[vogal] = chave
	data["ɲ"] = dict(data["n"])
	data["ʎ"] = dict(data["l"])
	for som, (f1, f2, f3) in FORMANTES.items():
		if som in _NASAIS_SONS:
			chave = _NASAIS[_NASAIS_SONS[som]]
		else:
			chave = som
		if chave in data:
			data[chave] = dict(data[chave], cf1=f1, cf2=f2, cf3=f3, pf1=f1, pf2=f2, pf3=f3)
	for som, ajustes in CONSOANTES.items():
		if som in data:
			data[som] = dict(data[som], **ajustes)
	for som, valores in data.items():
		valores["_som"] = som
	i = data[_NASAIS["i"]]
	data["ɲ"] = dict(i, _som="ɲ", _isVowel=False, _isSemivowel=True, _suave=True, **NH)
	data["ɲ"].update(pf1=NH["cf1"], pf2=NH["cf2"], pf3=NH["cf3"])


def _codas(lista):
	"""Põe o zumbido nasal depois de cada vogal nasal."""
	nova = []
	for k, f in enumerate(lista):
		nova.append(f)
		seguinte = lista[k + 1] if k + 1 < len(lista) else None
		if f.get("_isNasal") and f.get("_isVowel") and not (seguinte and seguinte.get("_isNasal")):
			coda = dict(f, _isVowel=False, _tonica=False, _coda=True, _suave=True, _som="coda")
			for nome in ("cf1", "cf2", "cb1", "cb2"):
				coda[nome] = coda["p" + nome[1:]] = CODA[nome]
			coda["voiceAmplitude"] = f.get("voiceAmplitude", 1.0) * CODA["voiceAmplitude_mul"]
			nova.append(coda)
	return nova

_TROCAS = str.maketrans({"x": "h", "χ": "h", "ʁ": "h", "y": "ɪ", "r": "ɾ", "æ": "ɐ", "g": "ɡ"})

def ajustar(ipa):
	"""Converte a saída do eSpeak em pt-BR para os sons que o motor conhece."""
	texto = unicodedata.normalize("NFD", ipa)
	for vogal, chave in _NASAIS.items():
		texto = texto.replace(vogal + NASAL, chave)
	return texto.replace(NASAL, "").translate(_TROCAS)


RITMO, TRANSICAO = 0.78, 1.4
# Duração (ms, velocidade normal): silêncio e estouro de p, t, k; vogais; consoantes surdas.
FECHO, ESTOURO, TONICA, ATONA, SURDA = 75, 8, 150, 90, 115


# Quanto esticar ou encurtar cada consoante.
DURACAO = {"z": 0.85, "ʃ": 0.7, "ʒ": 0.85, "f": 0.85, "h": 0.7, "ɾ": 0.7, "l": 0.7, "ɲ": 1.45, "p": 0.85, "b": 0.7, "t": 1.2, "d": 0.7, "k": 0.85, "ɡ": 0.7, "t͡ʃ": 0.7, "d͡ʒ": 1.45, "s": 1.2, "m": 1.2, "n": 1.2}


def _duracoes(sons):
	"""Duração e transição (ms, velocidade normal) de cada som, no ritmo do português."""
	tonica = False
	ultimaVogal = max((i for i, f in enumerate(sons) if f.get("_isVowel")), default=-1)
	for i, f in enumerate(sons):
		if f.get("_syllableStart"):
			tonica = f.get("_stress") == 1
		transicao = 35
		if f.get("_preStopGap"):
			duracao, transicao = FECHO, 8
		elif f.get("_isStop"):
			duracao, transicao = ESTOURO, 1
		elif f.get("_isAfricate"):
			duracao, transicao = 80, 5
		elif f.get("_isVowel"):
			duracao = TONICA if tonica else ATONA
			if i == ultimaVogal and not tonica:
				duracao = 105
			if f.get("_tiedFrom"):
				duracao, transicao = 65, 55
		elif f.get("_isSemivowel") or f.get("_char") in ("j", "w"):
			duracao = 60
		elif f.get("_char") == "ɾ":
			duracao, transicao = 28, 14
		elif f.get("_isNasal") or f.get("_isLiquid"):
			duracao = 80
		elif not f.get("_isVoiced"):
			duracao, transicao = SURDA, 30
		else:
			duracao = 85
		if f.get("_isNasal") and f.get("_isVowel"):
			duracao *= 1.15
		if f.get("_coda"):
			duracao = CODA["duracao"]
		f["_tonica"] = tonica
		duracao *= DURACAO.get(f.get("_som"), 1.0)
		yield duracao * RITMO, transicao * TRANSICAO


def _melodia(sons, duracoes, tom, entonacao, tipo):
	"""Alvos de tom (instante ms, Hz): cai ao longo da frase, sobe nas tônicas, fecha conforme a pontuação."""
	total = sum(d for d, _t in duracoes) or 1
	forca = entonacao / 0.6
	tonicas = [i for i, f in enumerate(sons) if f.get("_tonica") and f.get("_isVowel")]
	nucleo = tonicas[-1] if tonicas else len(sons) - 1
	inicioNucleo = sum(d for d, _t in duracoes[:nucleo])
	exclama = 1.5 if tipo == "!" else 1.0

	def alvo(t, v):
		return (t, tom * (1 + v * forca * exclama))

	alvos = [alvo(0, 0.04)]
	passado = 0
	for i, (f, (duracao, _t)) in enumerate(zip(sons, duracoes)):
		if i in tonicas and i != nucleo:
			base = -0.12 * passado / total
			alvos.append(alvo(passado, base))
			alvos.append(alvo(passado + duracao * 0.7, base + 0.11))
		passado += duracao
	base = -0.12 * inicioNucleo / total
	resto = total - inicioNucleo
	if tipo == "?":
		forma = ((0.0, base - 0.06), (0.35, base - 0.12), (1.0, 0.22))
	elif tipo == ",":
		forma = ((0.0, base), (0.4, base - 0.06), (1.0, 0.04))
	else:
		forma = ((0.0, base + 0.02), (0.25, base + 0.08), (1.0, -0.45))
	alvos += [alvo(inicioNucleo + resto * p, v) for p, v in forma]
	return sorted(alvos)


def _tomEm(alvos, t):
	if t <= alvos[0][0]:
		return alvos[0][1]
	for (t0, v0), (t1, v1) in zip(alvos, alvos[1:]):
		if t <= t1:
			return v0 + (v1 - v0) * (t - t0) / max(1e-6, t1 - t0)
	return alvos[-1][1]


PASSO = 5.0  # ms entre um quadro e outro

# Quanto tempo (ms) cada tipo de parâmetro leva para passar de um som ao seguinte:
# a boca (formantes) se move devagar; o volume liga e desliga depressa.
def _janela(nome, suave=False):
	if nome[:2] in ("cf", "pf"):
		return JANELA_SUAVE if suave else JANELA_FORMANTES
	if nome[:2] in ("cb", "pb", "ca"):
		return 55.0
	return 18.0


def _segmentos(lista, duracoes, velocidade):
	"""Um dicionário de parâmetros por som. No silêncio antes de p, t, k a boca já se arruma."""
	segmentos = []
	for f, (duracao, transicao) in zip(lista, duracoes):
		valores = {k: v for k, v in f.items() if not k.startswith("_") and not isinstance(v, bool)}
		segmentos.append([duracao / velocidade, valores, f.get("_silence", False), f.get("_isStop", False), f.get("_suave", False)])
	for i, seg in enumerate(segmentos):
		if seg[2] and i + 1 < len(segmentos):
			boca = {k: v for k, v in segmentos[i + 1][1].items() if k[:2] in ("cf", "cb", "pf", "pb")}
			seg[1] = boca
	return segmentos


def _valor(segmentos, inicios, i, nome, t):
	"""Valor do parâmetro no instante t, dentro do som i, suavizado nas bordas."""
	duracao, valores, _silencio, oclusiva, suave = segmentos[i]
	amplitude = nome[:2] not in ("cf", "cb", "pf", "pb")
	aqui = valores.get(nome, 0.0)
	for j, borda in ((i - 1, inicios[i]), (i + 1, inicios[i] + duracao)):
		if not 0 <= j < len(segmentos):
			continue
		outra, vizinhos, _s, vizinhaOclusiva, vizinhaSuave = segmentos[j]
		if amplitude and (oclusiva or vizinhaOclusiva):
			continue  # o estouro de p, t, k é instantâneo
		if (suave or vizinhaSuave) and nome[:2] in ("cf", "pf"):
			meia = min(JANELA_SUAVE / 2.0, duracao * 0.9, outra * 0.9)  # deslize longo
		else:
			meia = min(_janela(nome), duracao, outra) / 2.0
		distancia = abs(t - borda)
		if distancia < meia:
			la = vizinhos.get(nome, 0.0 if amplitude else aqui)
			peso = 0.5 - 0.5 * distancia / meia
			return aqui + (la - aqui) * peso
	return aqui


# A última vogal antes da pausa é esticada (quanto, por tipo de frase).
ALONGA_FIM = 1.25


def quadros(sons, velocidade, tom, entonacao, tipo):
	"""Transforma os fonemas em quadros do motor: (quadro, duração ms, transição ms)."""
	lista = [f for f in ipa.IPAToPhonemes(sons) if not f.get("_postStopAspiration")]
	if not lista:
		return
	ipa.correctHPhonemes(lista)
	lista = _codas(lista)
	duracoes = list(_duracoes(lista))
	finais = [k for k, f in enumerate(lista) if f.get("_isVowel")]
	if finais and tipo:
		for k in range(finais[-1], len(lista)):
			duracoes[k] = (duracoes[k][0] * ALONGA_FIM, duracoes[k][1])
	alvos = _melodia(lista, duracoes, tom, entonacao, tipo)
	segmentos = _segmentos(lista, duracoes, velocidade)
	inicios, total = [], 0.0
	for seg in segmentos:
		inicios.append(total)
		total += seg[0]
	nomes = {k for seg in segmentos for k in seg[1]}
	i, t = 0, 0.0
	while t < total:
		while i + 1 < len(segmentos) and t >= inicios[i + 1]:
			i += 1
		duracao, valores = segmentos[i][0], segmentos[i][1]
		quadro = speechPlayer.Frame()
		for nome in nomes:
			setattr(quadro, nome, _valor(segmentos, inicios, i, nome, t))
		quadro.voicePitch = quadro.endVoicePitch = _tomEm(alvos, t * velocidade)
		quadro.preFormantGain = min(1.0, (t + PASSO) / 15.0, (total - t) / 20.0)
		quadro.outputGain = 2.0
		quadro.vibratoPitchOffset, quadro.vibratoSpeed = 0.12, 5.5  # tremor leve, menos máquina
		yield quadro, PASSO, PASSO
		t += PASSO
