# Anotações do Poco de Bolso
## Resumo
Decisões que não se veem no código; o estado de hoje está no `CONTEXTO.md`.
- **Permissões dadas uma vez** (`Poder.preparar`): WRITE_SECURE_SETTINGS, WRITE_SETTINGS, Não perturbe e arquivos. Com elas, TalkBack, tela, perfis e modo banco funcionam com o Shizuku desligado.
- **Instalação:** pelo `pm` do Shizuku, copiando para `/data/local/tmp`; se o HyperOS recusar (Instalar via USB desligado), cai no instalador do Android.
- **Diário de um app:** guarda só a hora de início; ao terminar, lê o logcat do uid desde ela. Não limpa o registro.
- **Lixeira:** `PocoDeBolso/Lixeira` no armazenamento, com o caminho de origem guardado no app.
- **Fora de propósito:** espelhar tela e trocar arquivos com o PC (Poco Wifi) e ler a tela de outros apps (Argus, exige acessibilidade).
