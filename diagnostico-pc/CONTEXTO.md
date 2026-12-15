# diagnostico-pc

Ferramenta para Windows (PowerShell + janela WinForms), feita para uso com NVDA. Não é app Android.

- Arquivo único: `diagnostico-pc.ps1` (salvo em UTF-8 com BOM; manter assim).
- Janela: lista de USB conectados agora (com controlador e porta), histórico de plug/desplug com sons (agudo conecta, grave remove), botão de relatório completo, botão de copiar.
- Relatório: sistema, placa/BIOS, CPU/RAM, vídeo, áudio, controladores USB com driver, USB conectados, energia USB, drivers AMD, rede, discos, dispositivos com erro, eventos de erro dos últimos 14 dias.
- Origem: fone Fifine USB cai ao plugar/desplugar outro USB (Ryzen 5 2600, Gigabyte A320M-H, Windows 11).

## Estado Atual / Próximo Passo
- Versão 1 escrita sem teste em Windows (sem pwsh na sessão). Aguardando feedback da pessoa sobre leitura no NVDA e erros.
- Próximo: ajustar conforme o relatório e o teste real.
