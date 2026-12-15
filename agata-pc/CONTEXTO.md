# Ágata PC — contexto
- **O que é:** assistente de voz para Windows com IA local (inspirada na Ágata do Lançador), voz própria clonada (da usuária ou com permissão dela), controle por teclado e NVDA.
- **PC alvo:** Ryzen 5 2600, 16 GB de RAM, RX 580 de 8 GB (modificada), Windows 11. Disco C: com defeito e 3 GB livres: **nada no C:**. Tudo em `D:\agata-pc`.
- **Motor de texto:** Ollama já instalado (modelo `mannix/llama3-uncensored`), pasta de modelos movida para `D:\agata-pc\modelos` via `OLLAMA_MODELS`. GPU AMD sem ROCm no Windows: testar Vulkan depois, medir velocidade.
- **Voz:** Whisper (faster-whisper, CPU) para ouvir; Piper pt_BR para falar; XTTS-v2 para clonar (etapa seguinte, roda na CPU). Reserva: voz do Windows.
- **Arquivos:** `instalar.ps1` (instalador idempotente, relatório copiado para a área de transferência).
- **Linguagem do app:** Python em ambiente isolado `D:\agata-pc\venv`.

## Estado Atual
- PAUSADO pela usuária (15/12). Phonon toca, mas com "sons estranhos" já no áudio gerado (testado fora da Ágata, pelo tocador do Windows). Não é o tocador nem o pico. Pendente: testar RAYON_NUM_THREADS=1 e recompilar a DLL com x86-64-v2 (workflow agata-phonon, input cpu). Ela vai desinstalar do PC.
- Modo quieto: `python agata.py --teste-phonon` sintetiza sem tocar, grava WAVs em `teste-phonon\` e copia o relatório (pico, saltos entre quadros, chiado) para a área de transferência. Usado para achar os "sons estranhos" do Phonon.
Testado no PC dela: Ollama (23 tokens/s), Python 3.12, pacotes, Whisper (rápido base ou preciso small, escolha na janela), voz Piper Faber, voz Dora (Kokoro), janela wxPython com NVDA, resposta em fluxo (fala a primeira frase enquanto o modelo escreve).
Phonon: modelo `phonon40pt` baixado pelo Orfeu e copiado para `D:\agata-pc\phonon\modelo`. A `ptts_ffi.dll` do Orfeu fecha com 0xc000001d (instrução ilegal) no Ryzen 5 2600; a tarefa `.github/workflows/agata-phonon.yml` (x86-64-v3) compilou e publicou a DLL na release `agata-pc`; o instalador baixa de lá. **Ainda não testado:** instalador novo e a voz clonada (cartão em `D:\agata-pc\vozes\cartoes`). Se ainda der 0xc000001d, rodar a tarefa com `cpu=x86-64-v2`.
O instalador se atualiza sozinho (baixa a versão da `main`, roda e substitui a si mesmo) e cria `D:\agata-pc\atualizar-agata.cmd` (dois cliques). Não rodar duas cópias ao mesmo tempo.

## Próximo Passo
Confirmar a voz Phonon (cartão da amiga). Apagar `.ollama\models` do C: (`-ApagarModelosAntigos`). Ferramentas da Ágata (abrir programas, lembretes, notas, área de transferência), palavra de ativação, testar modelo de texto melhor (Gemma ou Qwen), Whisper na GPU (DirectML) só se precisar.
