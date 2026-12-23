# Ajustes do português do Brasil sobre os fonemas do NV Speech Player (que são do inglês).
import unicodedata

NASAL = "\u0303"
_NASAIS = {}

def preparar(data):
	"""Acrescenta a data os sons que faltam: vogais nasais, nh e lh."""
	for i, vogal in enumerate("ɐaæeɛioɔuʊɪ"):
		base = data.get("ɐ" if vogal == "æ" else vogal)
		if not base:
			continue
		novo = dict(base)
		novo.update(caNP=0.6, cfN0=450, cbN0=100, cbNP=100, _isNasal=True)
		chave = chr(0xE000 + i)
		data[chave] = novo
		_NASAIS[vogal] = chave
	nh = dict(data["n"])
	nh.update(cf1=280, cf2=2100, cf3=2900, pf2=2100, pf3=2900)
	data["ɲ"] = nh
	lh = dict(data["l"])
	lh.update(cf1=280, cf2=1900, cf3=2900, pf2=1900, pf3=2900)
	data["ʎ"] = lh

_TROCAS = str.maketrans({"x": "h", "χ": "h", "ʁ": "h", "y": "ɪ", "r": "ɾ", "æ": "ɐ", "g": "ɡ"})

def ajustar(ipa):
	"""Converte a saída do eSpeak em pt-BR para os sons que o motor conhece."""
	texto = unicodedata.normalize("NFD", ipa)
	for vogal, chave in _NASAIS.items():
		texto = texto.replace(vogal + NASAL, chave)
	return texto.replace(NASAL, "").translate(_TROCAS)
