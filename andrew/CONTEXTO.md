# Andrew — contexto
- **O que faz:** ajudante do PC (Windows, NVDA), no estilo do Poco Wifi: roda o comando copiado, vê espaço nos discos, move pasta com desfazer, limpeza, PC pesado, programas e downloads. Nome de O Homem Bicentenário.
- **Arquivo:** `andrew.cmd` (instalador + PowerShell depois de `#:PS`). Instala em `D:\Andrew`, atalho Ctrl+Alt+R.
- **Como funciona:** cada comando ou função é uma tarefa em `D:\Andrew\tarefas\<data>`, com um processo vigia próprio (`andrew.ps1 -Tarefa`), então a janela nunca trava.
- **Cuidados:** apagar pasta só com `cmd /c rmdir` (não segue junção); não mover pasta do Windows, de programa ou principal do usuário.

## Estado Atual
Primeira versão (25/12/2026). Só a sintaxe foi conferida: nada testado no Windows.

## Próximo Passo
Instalar no PC, abrir com o NVDA e testar tarefa longa, Tarefas e mover uma pasta pequena.
