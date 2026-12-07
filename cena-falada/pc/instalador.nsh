; Cena Falada para Windows. O instalador pede administrador uma vez (perMachine) para:
; 1) registrar a câmera virtual "Cena Falada" (softcam.dll, filtro DirectShow; 64 e 32 bits, para programas dos dois tipos);
; 2) liberar no firewall a resposta do celular à busca na rede.
; O registro guarda o caminho da DLL: ela fica em $INSTDIR\resources.
!macro customInit
  nsExec::Exec 'taskkill /IM "Cena Falada.exe" /F /T'
  nsExec::Exec 'taskkill /IM "ponte.exe" /F /T'
  Sleep 1200
!macroend

!macro customInstall
  ExecWait '"$WINDIR\Sysnative\regsvr32.exe" /s "$INSTDIR\resources\softcam.dll"'
  ExecWait '"$WINDIR\SysWOW64\regsvr32.exe" /s "$INSTDIR\resources\x86\softcam.dll"'
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Cena Falada"'
  nsExec::Exec 'netsh advfirewall firewall add rule name="Cena Falada" dir=in action=allow program="$INSTDIR\Cena Falada.exe" enable=yes profile=any'
!macroend

!macro customUnInstall
  nsExec::Exec 'taskkill /IM "ponte.exe" /F /T'
  ExecWait '"$WINDIR\Sysnative\regsvr32.exe" /u /s "$INSTDIR\resources\softcam.dll"'
  ExecWait '"$WINDIR\SysWOW64\regsvr32.exe" /u /s "$INSTDIR\resources\x86\softcam.dll"'
  nsExec::Exec 'netsh advfirewall firewall delete rule name="Cena Falada"'
!macroend
