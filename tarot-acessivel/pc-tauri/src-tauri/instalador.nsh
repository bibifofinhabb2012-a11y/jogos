; Ânima para Windows (versão Tauri). O instalador pede administrador (perMachine) para liberar no firewall
; a conversa com o celular pelo Wi-Fi (busca na porta 47831 e conexão na 47830).
!macro NSIS_HOOK_PREINSTALL
  nsExec::Exec 'taskkill /IM "Anima Tauri.exe" /F /T'
  Sleep 800
!macroend

!macro NSIS_HOOK_POSTINSTALL
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Anima Tauri"'
  nsExec::Exec 'netsh advfirewall firewall add rule name="Anima Tauri" dir=in action=allow program="$INSTDIR\Anima Tauri.exe" enable=yes profile=any'
!macroend

!macro NSIS_HOOK_POSTUNINSTALL
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Anima Tauri"'
!macroend
