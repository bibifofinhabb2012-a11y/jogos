# Vozes: multiplicadores aplicados sobre cada quadro do motor Klatt.
BASE = {"cb1_mul": 1.4, "cb2_mul": 1.35, "cb3_mul": 1.35, "cf4": 3600, "cf5": 4100, "glottalOpenQuotient": 0.44, "pa6_mul": 1.3, "fricationAmplitude_mul": 0.8}

VOZES = {
	"faisca": ("Faísca", BASE),
	"grave": ("Faísca grave", dict(BASE, voicePitch_mul=0.75, endVoicePitch_mul=0.75, cf1_mul=0.9, cf2_mul=0.92, cf3_mul=0.92, cf4=3400, cf5=3850)),
	"aguda": ("Faísca aguda", dict(BASE, voicePitch_mul=1.7, endVoicePitch_mul=1.7, cf1_mul=1.15, cf2_mul=1.15, cf3_mul=1.12, cf4=3900, cf5=4500)),
}

def aplicar(frame, voz):
	ajustes = VOZES[voz][1]
	for nome, _tipo in frame._fields_:
		if nome in ajustes:
			setattr(frame, nome, ajustes[nome])
		fator = ajustes.get(nome + "_mul")
		if fator is not None:
			setattr(frame, nome, getattr(frame, nome) * fator)
