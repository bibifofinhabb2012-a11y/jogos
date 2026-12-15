# diagnostico-pc

Ferramenta para Windows (PowerShell + janela WinForms), feita para uso com NVDA. Não é app Android.

- Arquivo único: `diagnostico-pc.ps1` (UTF-8 com BOM; manter assim). Versão 2.4.
- Dados do usuário: `%APPDATA%\diagnostico-pc\config.json` (nomes de dispositivos e portas, dispositivo vigiado) e `registro.log`. Relatórios em `%USERPROFILE%\diagnostico-pc-relatorios`.
- Janela: lista de USB (nome real, fabricante, controlador, porta, nome dado pela pessoa), histórico de plug/desplug, vigia de um dispositivo (3 bipes e voz se cair), detecção instantânea de mudança de hardware (WM_DEVICECHANGE), alertas rápidos, saúde dos discos, relatório completo com resumo de alertas, comparar dois relatórios, aplicar correções de energia (precisa de administrador), copiar resultado.
- Atalhos: Alt+A atualizar, M mapa de portas USB, N nomear dispositivo, O nomear porta, V vigiar, T alertas, S discos, R relatório, P comparar, I correções, C copiar, F fechar, L voz, U perguntar porta.
- Teste local: há pwsh no Linux só para checar sintaxe (`Parser.ParseFile`); a parte de Windows só testa com a pessoa.
- Origem: fone Fifine USB caía ao mexer em outros USB. Causa provável: extensor e pilha de plugues atrás (mau contato). Resolvido pondo o fone direto na frente.

## Estado Atual / Próximo Passo
- Versão 2.4 (v2 mais mapa de todas as portas USB, Alt+M) escrita e com sintaxe checada; C# do mapa compila no Linux, sem teste em Windows. Aguardando feedback de NVDA e de erros.
- Próximo: ajustar conforme o teste real (leitura do NVDA, InputBox, voz, correções).
- 2.2: cada seção do relatório falha sozinha (mostra "ERRO nesta seção"), cada botão mostra caixa de erro e grava em `%APPDATA%\diagnostico-pc\erros.log`. O relatório lê `$script:r`, não o retorno da função (poluição de saída). Cuidado: o arquivo deve ter um único BOM.
- 2.3: Get-Alertas com cada checagem isolada (erro de op_Subtraction vinha de DriverDate da placa de rede, que é texto). Contadores de saúde do disco (Get-StorageReliabilityCounter) exigem administrador: sem eles o veredito é "SEM DADOS", nunca "OK". Alerta de rede gigabit conectada a 100 Mbps. O Windows não informou conector físico por porta (IOCTL 0x220458 devolveu -1), então o mapa não separa portas reais de inexistentes.
- 2.4: console de administrador não funciona com o NVDA dela. O programa pede elevação sozinho (UAC): `Rodar-Elevado` reabre o .ps1 oculto com `-Modo coletar-discos` (grava `discos-admin.json`, cache de 2h, usado pela janela normal) ou `-Modo aplicar-correcoes` (grava `correcoes-resultado.txt`). Alt+S e Alt+I disparam isso. Sem teste em Windows; se o NVDA dela for portátil, pode não ler o prompt de UAC.
- Distribuição: `diagnostico-pc.zip` (ps1 + `abrir-diagnostico.cmd` + `instalar.cmd`). `instalar.cmd` copia para `%LOCALAPPDATA%\DiagnosticoPC` e cria atalhos (área de trabalho com Ctrl+Alt+D, e menu Iniciar). Refazer o zip a cada versão nova do .ps1. Sem teste em Windows.
