# Faísca: voz por formantes para NVDA (pt-BR)

Duas versões da mesma voz:
1. `espeak/`: três variantes do eSpeak NG (Faisca, Faisca_grave, Faisca_aguda).
2. `klatt/`: complemento de NVDA sobre o NV Speech Player (NV Access, GPL 2; ver `COPYING.txt`), adaptado para 64 bits e pt-BR. `pt.py` cria as vogais nasais, nh e lh; `vozes.py` define o timbre.

Montar o pacote: `bash voz-formantes/ferramentas/montar.sh <pasta>` (precisa de mingw-w64 e zip). Áudio de amostra no Linux: `ferramentas/amostra.py` (precisa da biblioteca do motor compilada para Linux, com um `windows.h` de mentira).

## Estado Atual / Próximo Passo
- Versão 0.5.0 (só a Klatt): equalizador de timbre (`ferramentas/equalizador.py` gera `klatt/src/eq.h`) que deixa o espectro médio a 1–2 dB do Eloquence até 4 kHz; pausas por pontuação, vogais nasais mais longas e segunda rodada de ajuste das consoantes.
- A distância MFCC ignora timbre fixo (por isso o equalizador se mede pelo espectro médio). Frases: 95 (0.1), 79 (0.4), cerca de 80 (0.5).
- Como se mede: Eloquence `ECI` 6.1 rodando em Wine com tela virtual (xvfb) e sem rede, como gabarito. Nada dele entra no repositório.
- Áudios gerados no Linux; driver testado só com NVDA simulado.
- Não testado: instalação e uso no NVDA de verdade (Windows).
- Próximo: ouvir no NVDA. Falta melodia (entonação) e coarticulação das consoantes.
