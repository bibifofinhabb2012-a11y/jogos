; Ânima para Windows. O instalador pede administrador uma vez (perMachine) para liberar no firewall
; a conversa com o celular pelo Wi-Fi (busca na porta 47831 e conexão na 47830).
!macro customInit
  nsExec::Exec 'taskkill /IM "Anima.exe" /F /T'
  Sleep 1000
!macroend

!macro customInstall
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Anima"'
  nsExec::Exec 'netsh advfirewall firewall add rule name="Anima" dir=in action=allow program="$INSTDIR\Anima.exe" enable=yes profile=any'
!macroend

!macro customUnInstall
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Anima"'
!macroend
