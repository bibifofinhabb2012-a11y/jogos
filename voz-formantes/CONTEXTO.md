# Faísca: voz por formantes para NVDA (pt-BR)

Duas versões da mesma voz:
1. `espeak/`: três variantes do eSpeak NG (Faisca, Faisca_grave, Faisca_aguda).
2. `klatt/`: complemento de NVDA sobre o NV Speech Player (NV Access, GPL 2; ver `COPYING.txt`), adaptado para 64 bits e pt-BR. `pt.py` cria as vogais nasais, nh e lh; `vozes.py` define o timbre.

Montar o pacote: `bash voz-formantes/ferramentas/montar.sh <pasta>` (precisa de mingw-w64 e zip). Áudio de amostra no Linux: `ferramentas/amostra.py` (precisa da biblioteca do motor compilada para Linux, com um `windows.h` de mentira).

## Estado Atual / Próximo Passo
- Versão 0.4.0 (só a Klatt): fonte de voz trocada de dente de serra para pulso glotal (KLGLOTT88), quadros de 5 ms com cada parâmetro deslizando no seu ritmo (formantes devagar, volume depressa). Distância acústica ao Eloquence: 78 (0.1), 69 (0.2), cerca de 64 (0.3). Na 0.4, consoantes ajustadas uma a uma por busca automática (palavras tipo 'assa', 'ala'): média das palavras de 60 para 53. Piores ainda: d de 'dia' (dʒ), ɲ, d, b.
- Ideias vindas do estudo do Eloquence (Wine + interceptação da função de síntese, `ECI` 6.1): quadros de 5 ms, F0 contínuo em declínio, formantes sempre em movimento, 5 formantes em cascata e outros fixos acima. Nenhum código, tabela ou arquivo dele entra no repositório.
- Áudios gerados no Linux; driver testado só com NVDA simulado.
- Não testado: instalação e uso no NVDA de verdade (Windows).
- Próximo: ouvir. Faltam inclinação espectral por som e um motor sem Python no laço se ficar lento.
