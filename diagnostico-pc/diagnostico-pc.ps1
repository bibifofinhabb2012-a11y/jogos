# Diagnóstico do PC: lista os dispositivos USB conectados, avisa quando algo é plugado ou removido
# e gera um relatório completo da máquina. Feito para uso com NVDA.
# Rodar com: powershell -ExecutionPolicy Bypass -File diagnostico-pc.ps1

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()
$ErrorActionPreference = 'SilentlyContinue'

$script:ctrlNum = @{}
$script:ctrlNome = @{}
$script:cachePci = @{}
$script:cacheLocal = @{}
$script:atual = @{}
$script:chaveLista = ''

function Init-Controladores {
  $script:ctrlNum = @{}
  $script:ctrlNome = @{}
  $n = 0
  foreach ($c in (Get-CimInstance Win32_USBController | Sort-Object PNPDeviceID)) {
    $n++
    $script:ctrlNum[$c.PNPDeviceID] = $n
    $script:ctrlNome[$n] = $c.Name
  }
}

function Get-Pci($id) {
  if ($script:cachePci.ContainsKey($id)) { return $script:cachePci[$id] }
  $cur = $id
  $res = $null
  for ($i = 0; $i -lt 10; $i++) {
    $p = (Get-PnpDeviceProperty -InstanceId $cur -KeyName DEVPKEY_Device_Parent).Data
    if (-not $p) { break }
    if ($p -like 'PCI\*') { $res = $p; break }
    $cur = $p
  }
  $script:cachePci[$id] = $res
  return $res
}

function Get-Local($id) {
  if ($script:cacheLocal.ContainsKey($id)) { return $script:cacheLocal[$id] }
  $txt = ''
  $loc = (Get-PnpDeviceProperty -InstanceId $id -KeyName DEVPKEY_Device_LocationInfo).Data
  if ($loc -match 'Port_#0*(\d+)\.Hub_#0*(\d+)') { $txt = "porta $($Matches[1]) do hub $($Matches[2])" }
  $script:cacheLocal[$id] = $txt
  return $txt
}

function Get-UsbLista {
  $out = @()
  $ents = Get-CimInstance Win32_PnPEntity | Where-Object { $_.PNPDeviceID -like 'USB\VID_*' -and $_.PNPDeviceID -notlike '*&MI_*' }
  foreach ($e in $ents) {
    $id = $e.PNPDeviceID
    $pci = Get-Pci $id
    $n = 0
    if ($pci -and $script:ctrlNum.ContainsKey($pci)) { $n = $script:ctrlNum[$pci] }
    $loc = Get-Local $id
    $nome = $e.Name
    if (-not $nome) { $nome = 'Dispositivo sem nome' }
    if ($n -gt 0) { $ctxt = "controlador $n" } else { $ctxt = 'controlador desconhecido' }
    $linha = (@($nome, $ctxt, $loc) | Where-Object { $_ }) -join ', '
    $out += [pscustomobject]@{ Id = $id; Nome = $nome; Ctrl = $n; Local = $loc; Linha = $linha }
  }
  return @($out | Sort-Object Ctrl, Nome)
}

function Add-Log($texto) {
  $script:lstLog.Items.Insert(0, "$(Get-Date -Format HH:mm:ss), $texto")
}

function Atualizar-Lista($anunciar) {
  $nova = @(Get-UsbLista)
  $mapa = @{}
  foreach ($d in $nova) { $mapa[$d.Id] = $d }
  if ($anunciar) {
    foreach ($d in $nova) {
      if (-not $script:atual.ContainsKey($d.Id)) { Add-Log "Conectado: $($d.Linha)"; [Console]::Beep(1200, 150) }
    }
    foreach ($k in @($script:atual.Keys)) {
      if (-not $mapa.ContainsKey($k)) { Add-Log "Desconectado: $($script:atual[$k].Nome)"; [Console]::Beep(500, 150) }
    }
  }
  $script:atual = $mapa
  $chave = ($nova | ForEach-Object { $_.Id }) -join '|'
  if ($chave -ne $script:chaveLista) {
    $script:chaveLista = $chave
    $sel = $script:lstUsb.SelectedIndex
    $script:lstUsb.Items.Clear()
    foreach ($d in $nova) { [void]$script:lstUsb.Items.Add($d.Linha) }
    if ($script:lstUsb.Items.Count -gt 0) {
      if ($sel -lt 0) { $sel = 0 }
      if ($sel -ge $script:lstUsb.Items.Count) { $sel = $script:lstUsb.Items.Count - 1 }
      $script:lstUsb.SelectedIndex = $sel
    }
  }
  return $nova.Count
}

function Get-Relatorio {
  $script:r = New-Object System.Collections.Generic.List[string]
  function Lin($t) { $script:r.Add([string]$t) }
  function Sec($t) { $script:r.Add(''); $script:r.Add("== $t ==") }

  Lin "Relatório de diagnóstico do PC, gerado em $(Get-Date)"

  Sec 'Sistema'
  $os = Get-CimInstance Win32_OperatingSystem
  Lin "Windows: $($os.Caption) versão $($os.Version) build $($os.BuildNumber) $($os.OSArchitecture)"
  Lin "Ligado desde: $($os.LastBootUpTime)"
  $fs = (Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power').HiberbootEnabled
  Lin "Inicialização rápida (HiberbootEnabled, 1 = ligada): $fs"

  Sec 'Placa-mãe e BIOS'
  $bb = Get-CimInstance Win32_BaseBoard
  $bi = Get-CimInstance Win32_BIOS
  Lin "Placa: $($bb.Manufacturer) $($bb.Product) versão $($bb.Version)"
  Lin "BIOS: $($bi.Manufacturer) $($bi.SMBIOSBIOSVersion) data $($bi.ReleaseDate)"

  Sec 'Processador e memória'
  foreach ($c in (Get-CimInstance Win32_Processor)) { Lin "$($c.Name) | $($c.NumberOfCores) núcleos | $($c.NumberOfLogicalProcessors) threads" }
  $ram = [math]::Round($os.TotalVisibleMemorySize / 1MB, 1)
  Lin "Memória total: $ram GB"

  Sec 'Vídeo'
  foreach ($v in (Get-CimInstance Win32_VideoController)) { Lin "$($v.Name) | driver $($v.DriverVersion) de $($v.DriverDate)" }

  Sec 'Áudio (placas e dispositivos)'
  foreach ($s in (Get-CimInstance Win32_SoundDevice)) { Lin "$($s.Name) | status $($s.Status)" }
  foreach ($a in (Get-PnpDevice -Class AudioEndpoint -PresentOnly)) { Lin "Saída ou entrada ativa: $($a.FriendlyName) | $($a.Status)" }

  $drv = @{}
  foreach ($d in (Get-CimInstance Win32_PnPSignedDriver)) { if ($d.DeviceID) { $drv[$d.DeviceID] = $d } }

  Sec 'Controladores USB'
  foreach ($c in (Get-CimInstance Win32_USBController | Sort-Object PNPDeviceID)) {
    $dv = $drv[$c.PNPDeviceID]
    Lin "Controlador $($script:ctrlNum[$c.PNPDeviceID]): $($c.Name) | $($c.PNPDeviceID) | driver $($dv.DriverVersion) de $($dv.DriverDate) | status $($c.Status)"
  }

  Sec 'Dispositivos USB conectados agora'
  foreach ($d in (Get-UsbLista)) {
    $dv = $drv[$d.Id]
    Lin "$($d.Linha) | $($d.Id) | driver $($dv.DriverProviderName) $($dv.DriverVersion)"
  }

  Sec 'Energia e USB'
  Lin ((powercfg /getactivescheme) -join ' ')
  foreach ($l in (powercfg /query SCHEME_CURRENT 2a737441-1930-4402-8d77-b2bebba308a3 48e6b7a6-50f5-4782-a5d4-53bb8f07e226)) {
    if ($l.Trim()) { Lin $l.Trim() }
  }
  Lin 'Permitir que o computador desligue o dispositivo para economizar energia (Enable=True significa permitido):'
  foreach ($m in (Get-CimInstance -Namespace 'root\wmi' -ClassName MSPower_DeviceEnable | Where-Object { $_.InstanceName -like 'USB*' })) {
    Lin "$($m.InstanceName) Enable=$($m.Enable)"
  }

  Sec 'Drivers AMD (chipset e outros)'
  foreach ($d in ($drv.Values | Where-Object { $_.DriverProviderName -match 'Advanced Micro Devices|AMD' } | Sort-Object DeviceName | Select-Object -First 40)) {
    Lin "$($d.DeviceName) | $($d.DriverVersion) | $($d.DriverDate)"
  }

  Sec 'Rede (placas físicas)'
  foreach ($a in (Get-NetAdapter -Physical)) {
    Lin "$($a.Name) | $($a.InterfaceDescription) | $($a.Status) | $($a.LinkSpeed) | driver $($a.DriverVersionString) $($a.DriverDate)"
  }

  Sec 'Discos'
  foreach ($p in (Get-PhysicalDisk)) {
    $gb = [math]::Round($p.Size / 1GB)
    Lin "$($p.FriendlyName) | $($p.MediaType) | $gb GB | saúde $($p.HealthStatus)"
  }

  Sec 'Dispositivos com problema no Gerenciador de Dispositivos'
  $ruins = @(Get-CimInstance Win32_PnPEntity | Where-Object { $_.ConfigManagerErrorCode -ne 0 })
  if ($ruins.Count -eq 0) { Lin 'Nenhum.' } else { foreach ($x in $ruins) { Lin "$($x.Name) | código de erro $($x.ConfigManagerErrorCode)" } }

  Sec 'Erros e avisos do sistema nos últimos 14 dias (USB, driver, energia, hardware)'
  $evs = @(Get-WinEvent -FilterHashtable @{ LogName = 'System'; Level = 1, 2, 3; StartTime = (Get-Date).AddDays(-14) } -MaxEvents 800 |
    Where-Object { $_.ProviderName -match 'USB|PnP|WHEA|Power|Audio|disk|Display|nvlddmkm|amdkmdag|NDIS|Kernel' } |
    Select-Object -First 60)
  if ($evs.Count -eq 0) { Lin 'Nenhum evento encontrado.' }
  foreach ($e in $evs) {
    $m = ([string]$e.Message) -replace '\s+', ' '
    if ($m.Length -gt 220) { $m = $m.Substring(0, 220) }
    Lin "$($e.TimeCreated) | $($e.ProviderName) | id $($e.Id) | $m"
  }

  return ($script:r -join "`r`n")
}

# ---------- Janela ----------
$form = New-Object System.Windows.Forms.Form
$form.Text = 'Diagnóstico do PC'
$form.Size = New-Object System.Drawing.Size(780, 830)
$form.StartPosition = 'CenterScreen'
$form.Font = New-Object System.Drawing.Font('Segoe UI', 11)
$form.KeyPreview = $true

function Novo-Rotulo($texto, $x, $y, $tab) {
  $l = New-Object System.Windows.Forms.Label
  $l.Text = $texto
  $l.Location = New-Object System.Drawing.Point($x, $y)
  $l.Size = New-Object System.Drawing.Size(730, 26)
  $l.TabIndex = $tab
  $l.AccessibleName = $texto
  $form.Controls.Add($l)
  return $l
}

function Novo-Botao($texto, $x, $y, $w, $tab) {
  $b = New-Object System.Windows.Forms.Button
  $b.Text = $texto
  $b.Location = New-Object System.Drawing.Point($x, $y)
  $b.Size = New-Object System.Drawing.Size($w, 38)
  $b.TabIndex = $tab
  $b.AccessibleName = $texto
  $form.Controls.Add($b)
  return $b
}

[void](Novo-Rotulo 'Dispositivos USB conectados agora:' 10 10 0)
$script:lstUsb = New-Object System.Windows.Forms.ListBox
$script:lstUsb.Location = New-Object System.Drawing.Point(10, 38)
$script:lstUsb.Size = New-Object System.Drawing.Size(745, 200)
$script:lstUsb.HorizontalScrollbar = $true
$script:lstUsb.TabIndex = 1
$script:lstUsb.AccessibleName = 'Lista de dispositivos USB conectados agora'
$form.Controls.Add($script:lstUsb)

[void](Novo-Rotulo 'Histórico de conexões e desconexões, mais recente primeiro:' 10 248 2)
$script:lstLog = New-Object System.Windows.Forms.ListBox
$script:lstLog.Location = New-Object System.Drawing.Point(10, 276)
$script:lstLog.Size = New-Object System.Drawing.Size(745, 130)
$script:lstLog.HorizontalScrollbar = $true
$script:lstLog.TabIndex = 3
$script:lstLog.AccessibleName = 'Histórico de conexões e desconexões'
$form.Controls.Add($script:lstLog)

$btnAtu = Novo-Botao 'Atualizar lista' 10 418 170 4
$btnRel = Novo-Botao 'Gerar relatório completo' 190 418 250 5
$btnCop = Novo-Botao 'Copiar relatório' 450 418 170 6
$btnFechar = Novo-Botao 'Fechar' 630 418 125 7
$form.CancelButton = $btnFechar

[void](Novo-Rotulo 'Texto do relatório:' 10 468 8)
$txtRel = New-Object System.Windows.Forms.TextBox
$txtRel.Multiline = $true
$txtRel.ReadOnly = $true
$txtRel.ScrollBars = 'Both'
$txtRel.WordWrap = $false
$txtRel.Location = New-Object System.Drawing.Point(10, 496)
$txtRel.Size = New-Object System.Drawing.Size(745, 285)
$txtRel.TabIndex = 9
$txtRel.AccessibleName = 'Texto do relatório'
$form.Controls.Add($txtRel)

$timer = New-Object System.Windows.Forms.Timer
$timer.Interval = 2000
$timer.Add_Tick({ [void](Atualizar-Lista $true) })

$btnAtu.Add_Click({
  $n = Atualizar-Lista $true
  [void][System.Windows.Forms.MessageBox]::Show($form, "Lista atualizada. $n dispositivos USB conectados.", 'Diagnóstico do PC')
})

$btnRel.Add_Click({
  $btnRel.Enabled = $false
  $btnRel.Text = 'Gerando, aguarde'
  $form.Cursor = [System.Windows.Forms.Cursors]::WaitCursor
  [Console]::Beep(800, 120)
  $timer.Stop()
  $form.Refresh()
  $texto = Get-Relatorio
  $txtRel.Text = $texto
  $pasta = [Environment]::GetFolderPath('Desktop')
  if (-not $pasta -or -not (Test-Path $pasta)) { $pasta = $env:USERPROFILE }
  $arq = Join-Path $pasta ("Relatorio-PC-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".txt")
  [System.IO.File]::WriteAllText($arq, $texto, (New-Object System.Text.UTF8Encoding($true)))
  $form.Cursor = [System.Windows.Forms.Cursors]::Default
  $btnRel.Text = 'Gerar relatório completo'
  $btnRel.Enabled = $true
  $timer.Start()
  [Console]::Beep(1000, 120)
  [void][System.Windows.Forms.MessageBox]::Show($form, "Relatório pronto e salvo em $arq. Use o botão Copiar relatório e cole na conversa.", 'Diagnóstico do PC')
  $txtRel.Focus()
})

$btnCop.Add_Click({
  if ($txtRel.Text.Length -eq 0) {
    [void][System.Windows.Forms.MessageBox]::Show($form, 'Ainda não há relatório. Use primeiro o botão Gerar relatório completo.', 'Diagnóstico do PC')
  } else {
    [System.Windows.Forms.Clipboard]::SetText($txtRel.Text)
    [void][System.Windows.Forms.MessageBox]::Show($form, 'Relatório copiado. Agora é só colar na conversa.', 'Diagnóstico do PC')
  }
})

$btnFechar.Add_Click({ $form.Close() })
$form.Add_FormClosing({ $timer.Stop() })

$form.Add_Shown({
  Init-Controladores
  [void](Atualizar-Lista $false)
  Add-Log 'Monitoramento iniciado. Plugue ou desplugue dispositivos e ouça os sons: agudo é conectado, grave é removido.'
  $timer.Start()
  $script:lstUsb.Focus()
})

[void]$form.ShowDialog()
