# Ágata PC — contexto
- **O que é:** assistente de voz para Windows com IA local (inspirada na Ágata do Lançador), voz própria clonada (da usuária ou com permissão dela), controle por teclado e NVDA.
- **PC alvo:** Ryzen 5 2600, 16 GB de RAM, RX 580 de 8 GB (modificada), Windows 11. Disco C: com defeito e 3 GB livres: **nada no C:**. Tudo em `D:\agata-pc`.
- **Motor de texto:** Ollama já instalado (modelo `mannix/llama3-uncensored`), pasta de modelos movida para `D:\agata-pc\modelos` via `OLLAMA_MODELS`. GPU AMD sem ROCm no Windows: testar Vulkan depois, medir velocidade.
- **Voz:** Whisper (faster-whisper, CPU) para ouvir; Piper pt_BR para falar; XTTS-v2 para clonar (etapa seguinte, roda na CPU). Reserva: voz do Windows.
- **Arquivos:** `instalar.ps1` (instalador idempotente, relatório copiado para a área de transferência).
- **Linguagem do app:** Python em ambiente isolado `D:\agata-pc\venv`.

## Estado Atual
`instalar.ps1` escrito (etapa 1: Ollama na pasta nova, Python, ambiente, Whisper small, voz Piper, teste e aviso falado). Não testado no PC.

## Próximo Passo
Ela roda o instalador e cola o relatório. Depois: app de texto com NVDA, entrada por voz com atalho, saída com Piper, clonagem XTTS, ferramentas (abrir programas, lembretes, e-mail), palavra de ativação.
