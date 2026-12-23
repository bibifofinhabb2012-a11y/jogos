# Faísca: voz por formantes para NVDA (pt-BR)

Duas versões da mesma voz:
1. `espeak/`: três variantes do eSpeak NG (Faisca, Faisca_grave, Faisca_aguda).
2. `klatt/`: complemento de NVDA sobre o NV Speech Player (NV Access, GPL 2; ver `COPYING.txt`), adaptado para 64 bits e pt-BR. `pt.py` cria as vogais nasais, nh e lh; `vozes.py` define o timbre.

Montar o pacote: `bash voz-formantes/ferramentas/montar.sh <pasta>` (precisa de mingw-w64 e zip). Áudio de amostra no Linux: `ferramentas/amostra.py` (precisa da biblioteca do motor compilada para Linux, com um `windows.h` de mentira).

## Estado Atual / Próximo Passo
- Versão 0.6.0 (só a Klatt): nh virou "i" nasal deslizante; vogais nasais com 1º formante largo e coda nasal (sem polo/zero); melodia em curva contínua; última sílaba alongada. Estudo em `COMO-FUNCIONA.md`.
- A distância MFCC quase não mudou (frases cerca de 80); o julgamento é de ouvido.
- Como se mede: Eloquence `ECI` 6.1 em Wine com tela virtual (xvfb) e sem rede; decompilação com Ghidra, só na área temporária. Nada dele entra no repositório. Ao varrer parâmetros, usar PYTHONDONTWRITEBYTECODE=1.
- De ouvido, as regras de pronúncia do DOSVOX (tradutor fonético) agradaram mais que o eSpeak, mas o timbre segue muito estranho. Teste feito fora do repositório (conversão fonema DOSVOX para IPA); próximo passo: trazer as regras para a Faísca.
- Não testado: instalação e uso no NVDA de verdade (Windows).
- Teste cruzado: de ouvido, "quadros do Eloquence no motor Faísca" foi o mais parecido, então o motor serve e falta nas regras. Fixar um valor medido por som (cópia de teste fora do repositório) não ajudou: cada som muda conforme os vizinhos.
- Ferramenta `ferramentas/copia_voz.py` (+ `COPIAR.cmd`, zip `copia-voz.zip`): cópia-síntese de uma gravação WAV no motor Faísca. Testada no Linux (motor sem equalizador) com eSpeak e com um áudio de 10 s; o `.cmd` não foi testado no Windows.
- Medida de inteligibilidade: transcrever com faster-whisper (modelo small). Cópia da gravação de teste subiu de 0,31 para cerca de 0,85 (original 0,99), sobretudo pela faixa de formantes; com voz do eSpeak fica bem pior (cerca de 0,5). Usar essa medida também nas regras da Faísca.
- "Fanha": estreitadas as larguras dos formantes na cópia (1º em 1,1x, demais 1,2x). A nota do reconhecedor varia bastante entre rodadas, então o julgamento final é de ouvido.
- A cópia agora corrige o relógio (quadro de 5 ms exatos) e acerta o timbre em traços largos a partir da própria gravação: nota do reconhecedor cerca de 0,9. Isso só vale para copiar gravações, não para as regras de texto.
- Motor do Eloquence com as mesmas medidas: estoura, a Faísca foi melhor de ouvido.
- Em andamento: afinação automática das regras pela nota de um reconhecedor de fala (durações de p, t, k, vogais e surdas viraram constantes em pt.py, sem mudar o som ainda).
- Não recriar o Eloquence inteiro (motor e regras) nem montar voz com recortes dele; seguir com regras próprias.
- Próximo: ouvir no NVDA; depois transições por par de sons e inclinação por som. Android (Poco) fica para depois: motor C++ como serviço de TTS.
