; Antes de instalar por cima: fecha o Voz Inteira que estiver aberto (inclusive o que fica perto do relógio).
; Sem isso, o programa antigo segura os arquivos e o novo abre só a janela do antigo.
!macro customInit
  nsExec::Exec 'taskkill /IM "Voz Inteira.exe" /F /T'
  Sleep 1500
!macroend
