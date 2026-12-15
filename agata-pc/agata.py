# -*- coding: utf-8 -*-
"""Ágata para PC, janela principal (wxPython: controles nativos que o NVDA lê).
Ouvir: Whisper (faster-whisper, CPU). Pensar: Ollama local. Falar: Piper.
Atalhos: F2 grava e para; Esc para a fala; Enter na caixa de mensagem envia.
Tudo o que der errado vai para log\\app.txt, ao lado deste arquivo."""
import os
import sys
import json
import re
import threading
import queue
import datetime
import traceback

BASE = os.path.dirname(os.path.abspath(__file__))
LOG = os.path.join(BASE, "log", "app.txt")
OLLAMA = "http://127.0.0.1:11434"
SISTEMA = ("Você é a Ágata, assistente pessoal por voz no Windows. Responda sempre em português do Brasil, "
           "em frases curtas e claras, sem listas, sem símbolos e sem emojis, porque a resposta será lida em voz alta. "
           "Não suponha o gênero de quem fala.")


def log(msg):
    try:
        os.makedirs(os.path.dirname(LOG), exist_ok=True)
        with open(LOG, "a", encoding="utf-8") as f:
            f.write(datetime.datetime.now().strftime("%d/%m %H:%M:%S ") + msg + "\n")
    except Exception:
        pass


def configuracao():
    """config.json (opcional) ao lado deste arquivo: {"modelo": "...", "voz": "caminho.onnx"}"""
    try:
        with open(os.path.join(BASE, "config.json"), encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {}


try:
    import wx
    import requests
    import numpy as np
    import sounddevice as sd
    import winsound
except Exception:
    log("Falta pacote: " + traceback.format_exc())
    raise


def limpar_para_fala(t):
    t = re.sub(r"[*_`#>]+", "", t)
    t = re.sub(r"https?://\S+", "um link", t)
    return t.strip()


class Janela(wx.Frame):
    def __init__(self):
        super().__init__(None, title="Ágata", size=(760, 640))
        self.cfg = configuracao()
        self.historico = []
        self.gravando = False
        self.pedaços = []
        self.stream = None
        self.whisper = None
        self.ocupado = False
        self.ultima_resposta = ""
        self.pasta_tmp = os.path.join(BASE, "tmp")
        os.makedirs(self.pasta_tmp, exist_ok=True)

        p = wx.Panel(self)
        v = wx.BoxSizer(wx.VERTICAL)

        v.Add(wx.StaticText(p, label="Conversa"), 0, wx.ALL, 6)
        self.conversa = wx.TextCtrl(p, style=wx.TE_MULTILINE | wx.TE_READONLY | wx.TE_RICH2)
        v.Add(self.conversa, 1, wx.EXPAND | wx.LEFT | wx.RIGHT, 6)

        v.Add(wx.StaticText(p, label="Mensagem. Enter envia"), 0, wx.ALL, 6)
        self.entrada = wx.TextCtrl(p, style=wx.TE_PROCESS_ENTER)
        v.Add(self.entrada, 0, wx.EXPAND | wx.LEFT | wx.RIGHT, 6)

        linha = wx.BoxSizer(wx.HORIZONTAL)
        self.b_enviar = wx.Button(p, label="&Enviar")
        self.b_falar = wx.Button(p, label="&Falar, tecla F2")
        self.b_repetir = wx.Button(p, label="&Repetir a resposta")
        self.b_parar = wx.Button(p, label="&Parar a fala, tecla Esc")
        for b in (self.b_enviar, self.b_falar, self.b_repetir, self.b_parar):
            linha.Add(b, 0, wx.ALL, 4)
        v.Add(linha, 0, wx.LEFT, 2)

        self.c_voz = wx.CheckBox(p, label="Responder em voz &alta")
        self.c_voz.SetValue(True)
        self.voz_ligada = True
        self.c_voz.Bind(wx.EVT_CHECKBOX, lambda e: setattr(self, "voz_ligada", self.c_voz.GetValue()))
        v.Add(self.c_voz, 0, wx.ALL, 8)

        v.Add(wx.StaticText(p, label="Estado"), 0, wx.ALL, 6)
        self.estado_ctrl = wx.TextCtrl(p, style=wx.TE_READONLY)
        v.Add(self.estado_ctrl, 0, wx.EXPAND | wx.LEFT | wx.RIGHT | wx.BOTTOM, 6)
        p.SetSizer(v)

        self.entrada.Bind(wx.EVT_TEXT_ENTER, lambda e: self.enviar_digitado())
        self.b_enviar.Bind(wx.EVT_BUTTON, lambda e: self.enviar_digitado())
        self.b_falar.Bind(wx.EVT_BUTTON, lambda e: self.alternar_gravacao())
        self.b_repetir.Bind(wx.EVT_BUTTON, lambda e: self.falar(self.ultima_resposta))
        self.b_parar.Bind(wx.EVT_BUTTON, lambda e: self.parar_fala())
        ids = (wx.NewIdRef(), wx.NewIdRef())
        self.Bind(wx.EVT_MENU, lambda e: self.alternar_gravacao(), id=ids[0])
        self.Bind(wx.EVT_MENU, lambda e: self.parar_fala(), id=ids[1])
        self.SetAcceleratorTable(wx.AcceleratorTable([
            wx.AcceleratorEntry(wx.ACCEL_NORMAL, wx.WXK_F2, ids[0]),
            wx.AcceleratorEntry(wx.ACCEL_NORMAL, wx.WXK_ESCAPE, ids[1]),
        ]))
        self.Bind(wx.EVT_CLOSE, self.ao_fechar)

        self.estado("Pronta. Escreva e dê Enter, ou aperte F2 para falar.")
        self.entrada.SetFocus()
        self.Show()
        threading.Thread(target=self._aquecer, daemon=True).start()

    # ---------- utilidades ----------
    def estado(self, texto):
        log("estado: " + texto)
        wx.CallAfter(self.estado_ctrl.SetValue, texto)

    def acrescenta(self, quem, texto):
        def f():
            ini = self.conversa.GetLastPosition()
            self.conversa.AppendText("%s: %s\n" % (quem, texto))
            self._ultimo_ini = ini
        wx.CallAfter(f)

    def bipe(self, f, d=120):
        try:
            winsound.Beep(f, d)
        except Exception:
            pass

    def _aquecer(self):
        """Carrega o Whisper e acorda o Ollama em segundo plano."""
        try:
            self._carrega_whisper()
        except Exception:
            log("whisper: " + traceback.format_exc())
        try:
            self._sintetiza("Pronto.")
        except Exception:
            log("voz: " + traceback.format_exc())
        try:
            requests.get(OLLAMA + "/api/tags", timeout=5)
        except Exception:
            self.estado("O Ollama não está respondendo. Abra o Ollama e tente de novo.")

    def _carrega_whisper(self):
        if self.whisper is None:
            from faster_whisper import WhisperModel
            self.estado("Carregando o reconhecimento de voz.")
            self.whisper = WhisperModel(os.path.join(BASE, "whisper", "small"), device="cpu",
                                        compute_type="int8", cpu_threads=6)
            self.estado("Pronta. Escreva e dê Enter, ou aperte F2 para falar.")
        return self.whisper

    # ---------- gravar e transcrever ----------
    def alternar_gravacao(self):
        if self.ocupado and not self.gravando:
            return
        if not self.gravando:
            self.parar_fala()
            self.pedaços = []
            try:
                self.stream = sd.InputStream(samplerate=16000, channels=1, dtype="float32",
                                             callback=lambda d, n, t, s: self.pedaços.append(d.copy()))
                self.stream.start()
            except Exception:
                log("microfone: " + traceback.format_exc())
                self.estado("Não consegui abrir o microfone.")
                return
            self.gravando = True
            self.b_falar.SetLabel("&Parar de gravar, tecla F2")
            self.bipe(1000)
            self.estado("Gravando. Aperte F2 de novo quando terminar.")
        else:
            self.gravando = False
            try:
                self.stream.stop()
                self.stream.close()
            except Exception:
                pass
            self.b_falar.SetLabel("&Falar, tecla F2")
            self.bipe(600)
            audio = np.concatenate(self.pedaços)[:, 0] if self.pedaços else np.zeros(0, dtype="float32")
            if audio.size < 8000:
                self.estado("Não ouvi nada. Tente de novo.")
                return
            self.ocupado = True
            self.estado("Entendendo o que você disse.")
            threading.Thread(target=self._transcrever, args=(audio,), daemon=True).start()

    def _transcrever(self, audio):
        try:
            m = self._carrega_whisper()
            partes, _ = m.transcribe(audio, language="pt", beam_size=1)
            texto = " ".join(s.text.strip() for s in partes).strip()
        except Exception:
            log("transcrição: " + traceback.format_exc())
            texto = ""
        if not texto:
            self.ocupado = False
            self.estado("Não entendi. Tente de novo.")
            return
        self._responder(texto)

    # ---------- conversar ----------
    def enviar_digitado(self):
        texto = self.entrada.GetValue().strip()
        if not texto or self.ocupado:
            return
        self.entrada.SetValue("")
        self.ocupado = True
        threading.Thread(target=self._responder, args=(texto,), daemon=True).start()

    def _modelo(self):
        if self.cfg.get("modelo"):
            return self.cfg["modelo"]
        r = requests.get(OLLAMA + "/api/tags", timeout=10).json()
        return r["models"][0]["name"]

    @staticmethod
    def _tira_frases(buf, minimo):
        """Separa frases completas do texto que chega aos pedaços. Frases curtas esperam a seguinte."""
        frases, ini = [], 0
        for m in re.finditer(r"[.!?\u2026]+[\"\u201d')]*\s|\n", buf):
            trecho = buf[ini:m.end()].strip()
            if len(trecho) >= minimo:
                frases.append(trecho)
                ini = m.end()
        return frases, buf[ini:]

    def _responder(self, texto):
        self.acrescenta("Você", texto)
        self.estado("Pensando.")
        self.historico.append({"role": "user", "content": texto})
        voz_alta = self.voz_ligada
        falador = None
        resposta, buf = "", ""
        try:
            corpo = {"model": self._modelo(), "stream": True, "keep_alive": "1h",
                     "messages": [{"role": "system", "content": SISTEMA}] + self.historico[-12:],
                     "options": {"num_predict": 300}}
            with requests.post(OLLAMA + "/api/chat", data=json.dumps(corpo).encode("utf-8"),
                               headers={"Content-Type": "application/json; charset=utf-8"},
                               stream=True, timeout=600) as r:
                r.raise_for_status()
                if voz_alta:
                    falador = self.inicia_fala()
                for linha in r.iter_lines():
                    if not linha:
                        continue
                    d = json.loads(linha.decode("utf-8"))
                    pedaco = d.get("message", {}).get("content", "")
                    resposta += pedaco
                    buf += pedaco
                    if falador is not None:
                        frases, buf = self._tira_frases(buf, 20)
                        for f in frases:
                            falador.put(limpar_para_fala(f))
                    if d.get("done"):
                        break
        except Exception:
            log("ollama: " + traceback.format_exc())
            if falador is not None:
                falador.put(None)
            self.ocupado = False
            self.estado("O Ollama não respondeu. Veja se ele está aberto.")
            return
        if falador is not None:
            resto = limpar_para_fala(buf)
            if resto:
                falador.put(resto)
            falador.put(None)
        resposta = resposta.strip()
        self.historico.append({"role": "assistant", "content": resposta})
        self.ultima_resposta = resposta
        self.acrescenta("Ágata", resposta)
        self.ocupado = False
        self.estado("Respondi.")
        if not voz_alta:
            def foco():
                self.conversa.SetInsertionPoint(getattr(self, "_ultimo_ini", 0))
                self.conversa.SetFocus()
            wx.CallAfter(foco)

    # ---------- falar ----------
    def _carrega_voz(self):
        """Mantém a voz Piper carregada na memória (evita 1 a 2 segundos a cada resposta)."""
        if getattr(self, "piper_voz", None) is None:
            from piper import PiperVoice
            onnx = self.cfg.get("voz") or os.path.join(BASE, "vozes", "piper", "pt_BR-faber-medium.onnx")
            self.piper_voz = PiperVoice.load(onnx)
        return self.piper_voz

    def _sintetiza(self, frase):
        v = self._carrega_voz()
        taxa = v.config.sample_rate
        if hasattr(v, "synthesize_stream_raw"):  # piper-tts 1.2
            dados = b"".join(v.synthesize_stream_raw(frase))
            return np.frombuffer(dados, dtype=np.int16), taxa
        partes = [c.audio_int16_array for c in v.synthesize(frase)]  # piper-tts 1.3 ou mais novo
        return (np.concatenate(partes) if partes else np.zeros(0, dtype=np.int16)), taxa

    def parar_fala(self):
        self.geracao = getattr(self, "geracao", 0) + 1
        try:
            sd.stop()
        except Exception:
            pass

    def inicia_fala(self):
        """Abre um fluxo de fala. Devolve uma fila: ponha frases com put(); termine com put(None)."""
        self.parar_fala()
        minha = self.geracao
        textos, audios = queue.Queue(), queue.Queue()

        def produtor():
            try:
                while True:
                    t = textos.get()
                    if t is None or self.geracao != minha:
                        break
                    if t.strip():
                        audios.put(self._sintetiza(t))
            except Exception:
                log("fala (síntese): " + traceback.format_exc())
                self.estado("Não consegui falar em voz alta. A resposta está na conversa.")
            finally:
                audios.put(None)

        def consumidor():
            while True:
                item = audios.get()
                if item is None or self.geracao != minha:
                    return
                audio, taxa = item
                try:
                    sd.play(audio, taxa)
                    sd.wait()
                except Exception:
                    log("fala (som): " + traceback.format_exc())
                    return

        threading.Thread(target=produtor, daemon=True).start()
        threading.Thread(target=consumidor, daemon=True).start()
        return textos

    def falar(self, texto):
        """Repete um texto já pronto."""
        texto = limpar_para_fala(texto or "")
        if not texto:
            return
        q = self.inicia_fala()
        frases, resto = self._tira_frases(texto + " ", 20)
        for f in frases:
            q.put(f)
        if resto.strip():
            q.put(resto.strip())
        q.put(None)

    def ao_fechar(self, e):
        self.parar_fala()
        try:
            if self.stream:
                self.stream.close()
        except Exception:
            pass
        self.Destroy()


def main():
    app = wx.App()
    Janela()
    app.MainLoop()


if __name__ == "__main__":
    try:
        main()
    except Exception:
        log("erro geral: " + traceback.format_exc())
        try:
            import ctypes
            ctypes.windll.user32.MessageBoxW(0, "A Ágata não abriu. Veja o arquivo log\\app.txt na pasta agata-pc.", "Ágata", 0x10)
        except Exception:
            pass
