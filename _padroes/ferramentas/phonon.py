# Parte de fala do phonon.sh. O tom repete o AudioProcessor.kt do Vozes Coisas de Cego / Kendra:
# WSOLA estica o tempo por 1/tom e a releitura linear volta à duração, subindo ou descendo o tom.
import argparse, array, ctypes as C, math, os, shutil, sys, wave

def wsola(x, ratio):
    n, hs, tol = 576, 288, 288
    jan = [0.5 - 0.5 * math.cos(2 * math.pi * (i + 0.5) / n) for i in range(n)]
    real, x = len(x), x + [0.0] * (tol + n + hs)
    saida, cauda, anterior, nominal = [], None, -1, 0.0
    while nominal < real:
        if anterior < 0:
            ini = 0
        else:
            centro, t = int(nominal), anterior + hs
            alvo = x[t:t + hs:2]
            def nota(s):
                trecho = x[s:s + hs:2]
                return math.sumprod(trecho, alvo) / math.sqrt(1e-3 + math.sumprod(trecho, trecho)) - 1e-6 * abs(s - centro)
            ini = max(range(max(centro - tol, 0), centro + tol + 1), key=nota)
        saida += x[ini:ini + hs] if cauda is None else [cauda[i] + jan[i] * x[ini + i] for i in range(hs)]
        cauda = [jan[hs + i] * x[ini + hs + i] for i in range(hs)]
        anterior, nominal = ini, nominal + ratio * hs
    return saida + (cauda or [])

def mudar_tom(x, tom):
    if abs(tom - 1) < 0.01:
        return x
    y, pos, saida = wsola(x, 1 / tom), 0.0, []
    while int(pos) + 1 < len(y):
        i = int(pos); f = pos - i
        saida.append(y[i] * (1 - f) + y[i + 1] * f)
        pos += tom
    return saida

p = argparse.ArgumentParser()
p.add_argument("cache"); p.add_argument("saida"); p.add_argument("cartoes", nargs="+")
p.add_argument("--tom", type=float, default=1.0)
p.add_argument("--semente", type=int)
p.add_argument("--temperatura", type=float)
p.add_argument("--texto", default="Oi! Que tal este tom para mim? Hoje o dia está lindo, e a gente tem muito jogo para terminar.")
a = p.parse_args()

lib = C.CDLL(os.path.join(a.cache, "lib", "libptts_ffi.so"))
modelo = os.path.join(a.cache, "assets", "model")
Quadro = C.CFUNCTYPE(C.c_bool, C.POINTER(C.c_float), C.c_size_t, C.c_void_p)
class Res(C.Structure):
    _fields_ = [("frames", C.c_uint32), ("samples", C.c_size_t), ("ttfa", C.c_double), ("total", C.c_double)]
for nome, ret, args in (("new", C.c_void_p, [C.c_char_p, C.c_uint32, C.c_char_p]),
                        ("set_voice", C.c_bool, [C.c_void_p, C.c_char_p]),
                        ("set_seed", None, [C.c_void_p, C.c_uint64]),
                        ("set_temperature", C.c_bool, [C.c_void_p, C.c_float]),
                        ("speak", C.c_bool, [C.c_void_p, C.c_char_p, Quadro, C.c_void_p, C.POINTER(Res)]),
                        ("last_error", C.c_char_p, [C.c_void_p])):
    f = getattr(lib, "ptts_" + nome); f.restype = ret; f.argtypes = args

vozes = []
for i, cartao in enumerate(a.cartoes):
    interno = f"teste{i}"
    shutil.copyfile(cartao, os.path.join(modelo, "voices", interno + ".safetensors"))
    vozes.append((interno, os.path.splitext(os.path.basename(cartao))[0]))
h = lib.ptts_new(modelo.encode(), 0, b"pt")
if not h:
    sys.exit("Phonon não abriu: " + str(lib.ptts_last_error(None)))
if a.temperatura is not None:
    lib.ptts_set_temperature(h, a.temperatura)
os.makedirs(a.saida, exist_ok=True)
for interno, nome in vozes:
    pcm = []
    def quadro(dados, n, _):
        pcm.extend(dados[:n]); return True
    if not lib.ptts_set_voice(h, interno.encode()):
        sys.exit(f"{nome}: cartão recusado: {lib.ptts_last_error(h)}")
    if a.semente is not None:
        lib.ptts_set_seed(h, a.semente)
    if not lib.ptts_speak(h, a.texto.encode(), Quadro(quadro), None, C.byref(Res())):
        sys.exit(f"{nome}: falha ao falar: {lib.ptts_last_error(h)}")
    som = array.array("h", (int(max(-1.0, min(1.0, v)) * 32767) for v in mudar_tom(pcm, a.tom)))
    destino = os.path.join(a.saida, nome + ".wav")
    with wave.open(destino, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000); w.writeframes(som.tobytes())
    print(destino, f"{len(som) / 24000:.1f} s")
