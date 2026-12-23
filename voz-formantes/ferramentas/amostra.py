# Gera um WAV com as vozes Faísca (Klatt) no Linux: amostra.py <libspeechPlayer.so> <saida.wav>
import ctypes, importlib, os, sys, types, wave, array

aqui = os.path.dirname(os.path.abspath(__file__))
pacote = types.ModuleType("faisca")
pacote.__path__ = [os.path.join(aqui, "..", "klatt", "synthDrivers", "faisca")]
sys.modules["faisca"] = pacote
sp = importlib.import_module("faisca.speechPlayer")
sp.dllPath = os.path.abspath(sys.argv[1])
ipa, pt, vozes = (importlib.import_module("faisca." + n) for n in ("ipa", "pt", "vozes"))
pt.preparar(ipa.data)

TAXA = int(os.environ.get("TAXA", "16000"))
e = ctypes.CDLL("libespeak-ng.so.1")
e.espeak_Initialize(2, 0, None, 0x8000)
e.espeak_SetVoiceByName(b"pt-br")
e.espeak_TextToPhonemes.restype = ctypes.c_char_p

def fonemas(t):
	b = ctypes.create_unicode_buffer(t)
	p = ctypes.c_void_p(ctypes.addressof(b))
	o = []
	while p:
		r = e.espeak_TextToPhonemes(ctypes.byref(p), 3, 0x36100 + 0x82)
		if r:
			o.append(r.decode())
	return pt.ajustar(" ".join(o)).strip()

def falar(texto, voz, velocidade=1.0):
	motor = sp.SpeechPlayer(TAXA)
	for trecho in pt.RE_PAUSA.split(texto):
		sinal = trecho[-1] if trecho[-1] in pt.PAUSAS else None
		tipo = "," if sinal in (",", ":", ";") else sinal
		for q, dur, fade in pt.quadros(fonemas(trecho), velocidade, 120, 0.6, tipo):
			if q:
				vozes.aplicar(q, voz)
			motor.queueFrame(q, dur, fade)
		motor.queueFrame(None, pt.PAUSAS[sinal] / velocidade, 10)
	som = array.array("h")
	while True:
		d = motor.synthesize(1024)
		if not d:
			return som
		som.extend(d[: d.length])

frase = "Oi! Eu sou a voz %s.|O rato roeu a roupa do rei de Roma.|Amanhã não, João: mamãe põe pães.|Você tem três mensagens, quer ouvir?"
tudo = array.array("h")
for ident, (nome, _a) in vozes.VOZES.items():
	som = falar(frase % nome, ident)
	print(nome, "segundos", round(len(som) / TAXA, 1), "pico", max(map(abs, som)))
	tudo += som + array.array("h", [0] * 12000)
tudo += falar("Agora mais rápido.|O rato roeu a roupa do rei de Roma, e a rainha, de raiva, roeu o resto.", "faisca", 2.0)
with wave.open(sys.argv[2], "wb") as w:
	w.setnchannels(1); w.setsampwidth(2); w.setframerate(TAXA); w.writeframes(tudo.tobytes())
