# Faísca: voz por formantes para NVDA (pt-BR)

Duas versões da mesma voz:
1. `espeak/`: três variantes do eSpeak NG (Faisca, Faisca_grave, Faisca_aguda).
2. `klatt/`: complemento de NVDA sobre o NV Speech Player (NV Access, GPL 2; ver `COPYING.txt`), adaptado para 64 bits e pt-BR. `pt.py` cria as vogais nasais, nh e lh; `vozes.py` define o timbre.

Montar o pacote: `bash voz-formantes/ferramentas/montar.sh <pasta>` (precisa de mingw-w64 e zip). Áudio de amostra no Linux: `ferramentas/amostra.py` (precisa da biblioteca do motor compilada para Linux, com um `windows.h` de mentira).

## Estado Atual / Próximo Passo
- Versão 0.2.0 (só a Klatt): vogais, durações, melodia e timbre ajustados medindo o áudio do Eloquence pt-BR como referência. Nada do motor dele (código ou dados) entra no repositório. Distância acústica (MFCC) caiu de 78 para cerca de 72.
- Áudios gerados no Linux; driver testado só com NVDA simulado.
- Não testado: instalação e uso no NVDA de verdade (Windows).
- Próximo: ouvir e apontar o que soa mal. Melhorias possíveis: fonte glotal melhor no motor C++, consoantes (s, x, r, l) e saída em 22 kHz.
