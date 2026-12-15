# Atendimento do Mago no celular (pasta `atendimento-mago-celular`) — contexto
- **O que faz:** instalador do Atendimento do Mago (assistente de WhatsApp com painel, pedidos e Pix) para celular Android, pelo app Termux. Faz as mesmas perguntas do instalador do Windows.
- **Tecnologia:** só shell (`termux.sh`) e documentação. O programa em si (Node.js, Baileys) **não está aqui**: vive na branch `atendimento-mago`, pasta `atendimento-mago/`.
- **Arquivos:** `termux.sh` (instalador, 6 passos, perguntas pelo teclado mesmo via `curl | bash`), `LEIAME.md` (passo a passo para a pessoa, F-Droid, Termux, Termux:Boot, HyperOS no Poco).
- **Comandos criados no celular:** `mago-ligar`, `mago-desligar`, `mago-painel`, `mago-registro`. Tudo fica em `~/AtendimentoMago`; rodar de novo atualiza e mantém pedidos, ajustes, usuários e a conexão do WhatsApp.
- **WhatsApp no mesmo celular:** conecta por código de 8 letras (o celular não lê o próprio QR).
- **Cuidados:** usar só um atendimento (este ou o Atendimento de clientes do Lançador 1.7, senão o cliente recebe duas respostas); Baileys não é oficial (risco de bloqueio, nada de mensagem em massa); bateria com `termux-wake-lock`.
- **Sem fluxo de compilação e sem APK:** é script.
- **Teste:** `MAGO_TESTE=1` roda o `termux.sh` fora do Termux (pula o `pkg`, usa `$BASE/bin`); no Termux real, não testado por aqui.

## Estado Atual
Instalador e `LEIAME.md` prontos. Não foi conferido neste repositório se o programa da branch `atendimento-mago` está em dia.

## Próximo Passo
Sem pendência registrada.
