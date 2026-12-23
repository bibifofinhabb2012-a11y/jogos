# Faísca: sintetizador de formantes em português, sobre o NV Speech Player (NV Access, GPL 2).
import ctypes
import queue
import re
import threading
from collections import OrderedDict

import config
import nvwave
from logHandler import log
from speech.commands import IndexCommand, PitchCommand
from synthDrivers import _espeak
from synthDriverHandler import SynthDriver, VoiceInfo, synthIndexReached, synthDoneSpeaking

from . import ipa, pt, speechPlayer, vozes

TAXA = 16000
RE_PAUSA = re.compile(r"(?<=[.?!,:;])\s")
pt.preparar(ipa.data)


def fonemas(texto):
	buf = ctypes.create_unicode_buffer(texto)
	ponteiro = ctypes.c_void_p(ctypes.addressof(buf))
	converter = _espeak.espeakDLL.espeak_TextToPhonemes
	converter.restype = ctypes.c_char_p
	partes = []
	while ponteiro:
		parte = converter(ctypes.byref(ponteiro), _espeak.espeakCHARS_WCHAR, 0x36100 + 0x82)
		if parte:
			partes.append(parte.decode("utf8"))
	return pt.ajustar(" ".join(partes)).strip()


class SynthDriver(SynthDriver):
	name = "faisca"
	description = "Faísca (formantes, português)"
	supportedSettings = (
		SynthDriver.VoiceSetting(),
		SynthDriver.RateSetting(),
		SynthDriver.PitchSetting(),
		SynthDriver.InflectionSetting(),
		SynthDriver.VolumeSetting(),
	)
	supportedCommands = {IndexCommand, PitchCommand}
	supportedNotifications = {synthIndexReached, synthDoneSpeaking}

	@classmethod
	def check(cls):
		return True

	def __init__(self):
		super().__init__()
		self._voz = "faisca"
		self._velocidade = 1.0
		self._tom = 50
		self._entonacao = 0.6
		self._volume = 1.0
		_espeak.initialize()
		_espeak.setVoiceByLanguage("pt-br")
		self._motor = speechPlayer.SpeechPlayer(TAXA)
		self._som = nvwave.WavePlayer(
			channels=1,
			samplesPerSec=TAXA,
			bitsPerSample=16,
			outputDevice=config.conf["audio"]["outputDevice"],
		)
		# Uma fila só: texto é preparado e tocado fora da thread principal do NVDA.
		self._fila = queue.Queue()
		self._geracao = 0
		self._trava = threading.Lock()
		self._linha = threading.Thread(target=self._trabalhar, daemon=True)
		self._linha.start()

	def speak(self, sequencia):
		self._fila.put((self._geracao, list(sequencia)))

	def _trabalhar(self):
		while True:
			item = self._fila.get()
			if item is None:
				return
			geracao, sequencia = item
			try:
				self._falar(geracao, sequencia)
			except Exception:
				log.error("Faísca não conseguiu falar", exc_info=True)

	def _enfileirar(self, geracao, *args, **kwargs):
		with self._trava:
			if geracao == self._geracao:
				self._motor.queueFrame(*args, **kwargs)

	def _tocar(self, geracao):
		while geracao == self._geracao:
			dados = self._motor.synthesize(1024)
			indice = self._motor.getLastIndex()
			if not dados:
				return indice
			self._som.feed(ctypes.string_at(dados, dados.length * 2))
		return -1

	def _falar(self, geracao, sequencia):
		ajuste = 0
		for item in sequencia:
			if geracao != self._geracao:
				return
			if isinstance(item, PitchCommand):
				ajuste = item.offset
			elif isinstance(item, IndexCommand):
				# Avisa o NVDA quando o áudio anterior terminar de tocar (leitura contínua).
				self._som.feed(
					b"\0\0",
					onDone=lambda i=item.index: synthIndexReached.notify(synth=self, index=i),
				)
			elif isinstance(item, str):
				self._falarTexto(geracao, item, ajuste)
		if geracao == self._geracao:
			self._som.idle()
			synthDoneSpeaking.notify(synth=self)

	def _falarTexto(self, geracao, texto, ajuste):
		tomBase = 25 + 1.7 * (self._tom + ajuste)
		for trecho in RE_PAUSA.split(texto):
			trecho = trecho.strip()
			if not trecho or geracao != self._geracao:
				continue
			tipo = trecho[-1] if trecho[-1] in ".!?," else None
			sons = fonemas(trecho)
			if not sons:
				continue
			for quadro, duracao, transicao in ipa.generateFramesAndTiming(
				sons, speed=self._velocidade, basePitch=tomBase, inflection=self._entonacao, clauseType=tipo,
			):
				if quadro:
					vozes.aplicar(quadro, self._voz)
					quadro.preFormantGain *= self._volume
				self._enfileirar(geracao, quadro, duracao, transicao)
			pausa = {".": 150, "!": 150, "?": 150, ",": 120}.get(tipo, 40) / self._velocidade
			self._enfileirar(geracao, None, pausa, max(10.0, 10.0 / self._velocidade))
			self._tocar(geracao)

	def cancel(self):
		with self._trava:
			self._geracao += 1
			self._motor.queueFrame(None, 20, 5, purgeQueue=True)
		self._som.stop()

	def pause(self, switch):
		self._som.pause(switch)

	def terminate(self):
		self.cancel()
		self._fila.put(None)
		self._linha.join()
		self._som.close()
		del self._motor
		_espeak.terminate()

	def _get_rate(self):
		import math
		return round(math.log(self._velocidade / 0.25, 2) * 25)

	def _set_rate(self, valor):
		self._velocidade = 0.25 * 2 ** (valor / 25.0)

	def _get_pitch(self):
		return self._tom

	def _set_pitch(self, valor):
		self._tom = valor

	def _get_inflection(self):
		return round(self._entonacao * 100)

	def _set_inflection(self, valor):
		self._entonacao = valor / 100.0

	def _get_volume(self):
		return round(self._volume * 75)

	def _set_volume(self, valor):
		self._volume = valor / 75.0

	def _get_voice(self):
		return self._voz

	def _set_voice(self, voz):
		self._voz = voz if voz in vozes.VOZES else "faisca"

	def _get_language(self):
		return "pt_BR"

	def _getAvailableVoices(self):
		return OrderedDict((i, VoiceInfo(i, nome, "pt_BR")) for i, (nome, _a) in vozes.VOZES.items())
