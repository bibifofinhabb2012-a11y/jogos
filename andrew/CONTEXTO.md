# Andrew — contexto
- **O que faz:** ajudante do PC (Windows, NVDA), no estilo do Poco Wifi: roda o comando copiado, vê espaço nos discos, move pasta com desfazer, limpeza, PC pesado, programas e downloads. Nome de O Homem Bicentenário.
- **Arquivo:** `andrew.cmd` (instalador + PowerShell depois de `#:PS`). Instala em `D:\Andrew`, atalho Ctrl+Alt+R.
- **Como funciona:** cada comando ou função é uma tarefa em `D:\Andrew\tarefas\<data>`, com um processo vigia próprio (`andrew.ps1 -Tarefa`), então a janela nunca trava.
- **Cuidados:** apagar pasta só com `cmd /c rmdir` (não segue junção); não mover pasta do Windows, de programa ou principal do usuário.

## Estado Atual
Primeira versão (25/12/2026). No Windows: instalou, abriu e "Espaço nos discos" trouxe os discos e as pastas do usuário; a parte de C:\ ainda não apareceu (falta confirmar se ainda rodava). O resto não foi testado. "PC pesado" e "Programas, ver instalados" funcionaram; acentos quebrados e tabela do winget corrigidos (sem teste).

## Próximo Passo
Instalar no PC, abrir com o NVDA e testar tarefa longa, Tarefas e mover uma pasta pequena.
