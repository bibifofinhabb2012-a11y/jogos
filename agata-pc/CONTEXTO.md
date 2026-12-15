# Ágata PC — contexto
- **O que é:** assistente de voz para Windows com IA local (inspirada na Ágata do Lançador), voz própria clonada (da usuária ou com permissão dela), controle por teclado e NVDA.
- **PC alvo:** Ryzen 5 2600, 16 GB de RAM, RX 580 de 8 GB (modificada), Windows 11. Disco C: com defeito e 3 GB livres: **nada no C:**. Tudo em `D:\agata-pc`.
- **Motor de texto:** Ollama já instalado (modelo `mannix/llama3-uncensored`), pasta de modelos movida para `D:\agata-pc\modelos` via `OLLAMA_MODELS`. GPU AMD sem ROCm no Windows: testar Vulkan depois, medir velocidade.
- **Voz:** Whisper (faster-whisper, CPU) para ouvir; Piper pt_BR para falar; XTTS-v2 para clonar (etapa seguinte, roda na CPU). Reserva: voz do Windows.
- **Arquivos:** `instalar.ps1` (instalador idempotente, relatório copiado para a área de transferência).
- **Linguagem do app:** Python em ambiente isolado `D:\agata-pc\venv`.

## Estado Atual
Instalação base testada no PC dela (Ollama na pasta nova a 23 tokens/s, Python 3.12, pacotes, Whisper small, voz Piper). `agata.py` (janela wxPython: F2 grava, Esc para a fala, Enter envia; Whisper, Ollama, Piper) e etapa 6 do instalador escritos, **ainda não testados no PC**. Atalho: `D:\agata-pc\iniciar-agata.cmd`. Erros do app vão para `log\app.txt`.
Não rodar duas cópias do instalador ao mesmo tempo (atrapalham uma à outra).

## Próximo Passo
Ela roda o instalador de novo e abre `iniciar-agata.cmd`; testar com NVDA (foco, leitura da conversa, F2, voz). Depois: apagar `.ollama\models` do C: (`-ApagarModelosAntigos`), clonagem de voz XTTS com o áudio dela em `vozes\minha-voz`, ferramentas (abrir programas, lembretes, e-mail), palavra de ativação, testar Vulkan no Ollama.
