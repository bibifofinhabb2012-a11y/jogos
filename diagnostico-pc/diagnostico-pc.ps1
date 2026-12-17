# Diagnóstico do PC, versão 2.4.
# Lista os USB conectados com nomes reais e porta, vigia um dispositivo, avisa de alertas,
# mostra a saúde dos discos, gera e compara relatórios e aplica correções de energia.
# Feito para uso com NVDA. Rodar com: powershell -ExecutionPolicy Bypass -File diagnostico-pc.ps1

param([string]$Modo = '')

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName Microsoft.VisualBasic
Add-Type -AssemblyName System.Speech
[System.Windows.Forms.Application]::EnableVisualStyles()
$ErrorActionPreference = 'SilentlyContinue'

if (-not ('FormaDiag' -as [type])) {
  Add-Type -ReferencedAssemblies System.Windows.Forms, System.Drawing -TypeDefinition @'
using System;
using System.Windows.Forms;
public class FormaDiag : Form {
  public event EventHandler MudancaHardware;
  protected override void WndProc(ref Message m) {
    if (m.Msg == 0x0219 && MudancaHardware != null) { MudancaHardware(this, EventArgs.Empty); }
    base.WndProc(ref m);
  }
}
'@
}

# ---------- Estado ----------
$script:pasta = Join-Path $env:APPDATA 'diagnostico-pc'
$script:pastaRel = Join-Path $env:USERPROFILE 'diagnostico-pc-relatorios'
$script:arqConfig = Join-Path $script:pasta 'config.json'
$script:arqRegistro = Join-Path $script:pasta 'registro.log'
[void](New-Item -ItemType Directory -Force -Path $script:pasta)
[void](New-Item -ItemType Directory -Force -Path $script:pastaRel)

$script:caminhoScript = $PSCommandPath
$script:ctrlNum = @{}
$script:ctrlNome = @{}
$script:cachePci = @{}
$script:cacheLocal = @{}
$script:cacheDesc = @{}
$script:cacheParent = @{}
$script:atual = @{}
$script:listaAtual = @()
$script:chaveLista = ''
$script:apelidos = @{}
$script:portas = @{}
$script:vigiado = ''
$script:vigiadoNome = ''
$script:vigiadoPres = $false
$script:vigiadoSaiuEm = $null
$script:quedas = 0
$script:contMud = 0
$script:houveDif = $false
$script:voz = $null
$script:ocupado = $false

$script:fabricantes = @{
  '046D' = 'Logitech'; '045E' = 'Microsoft'; '054C' = 'Sony'; '057E' = 'Nintendo'; '1532' = 'Razer'
  '0781' = 'SanDisk'; '0951' = 'Kingston'; '04E8' = 'Samsung'; '0BDA' = 'Realtek'; '1B1C' = 'Corsair'
  '1038' = 'SteelSeries'; '05AC' = 'Apple'; '8087' = 'Intel'; '2109' = 'VIA Labs'; '3537' = 'GameSir'
}

# ---------- Configuração gravada ----------
function Carregar-Config {
  if (Test-Path $script:arqConfig) {
    $j = Get-Content -Raw -Path $script:arqConfig -Encoding UTF8 | ConvertFrom-Json
    if ($j.apelidos) { foreach ($p in $j.apelidos.PSObject.Properties) { $script:apelidos[$p.Name] = [string]$p.Value } }
    if ($j.portas) { foreach ($p in $j.portas.PSObject.Properties) { $script:portas[$p.Name] = [string]$p.Value } }
    if ($j.vigiado) { $script:vigiado = [string]$j.vigiado }
  }
}

function Salvar-Config {
  $o = @{ apelidos = $script:apelidos; portas = $script:portas; vigiado = $script:vigiado }
  ($o | ConvertTo-Json -Depth 4) | Set-Content -Path $script:arqConfig -Encoding UTF8
}

# ---------- Avisos ----------
function Bipe($f, $ms) { try { [Console]::Beep($f, $ms) } catch { } }

function Falar($texto, $urgente) {
  if ($script:chkVoz -and $script:chkVoz.Checked -and $script:voz) {
    try {
      if ($urgente) { $script:voz.SpeakAsyncCancelAll() }
      [void]$script:voz.SpeakAsync($texto)
    } catch { }
  }
}

function Add-Log($texto) {
  if ($script:lstLog) { $script:lstLog.Items.Insert(0, "$(Get-Date -Format HH:mm:ss), $texto") }
  try { Add-Content -Path $script:arqRegistro -Value "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $texto" -Encoding UTF8 } catch { }
}

function Msg($texto) {
  [void][System.Windows.Forms.MessageBox]::Show($script:form, $texto, 'Diagnóstico do PC')
}

function Mostrar-Resultado($texto) {
  $script:txtRes.Text = $texto
  $script:txtRes.Focus()
}

# ---------- USB ----------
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

function Get-LocalInfo($id) {
  if ($script:cacheLocal.ContainsKey($id)) { return $script:cacheLocal[$id] }
  $o = [pscustomobject]@{ Texto = ''; Hub = 0; Porta = 0 }
  $loc = (Get-PnpDeviceProperty -InstanceId $id -KeyName DEVPKEY_Device_LocationInfo).Data
  if ($loc -match 'Port_#0*(\d+)\.Hub_#0*(\d+)') {
    $o.Porta = [int]$Matches[1]
    $o.Hub = [int]$Matches[2]
    $o.Texto = "porta $($o.Porta) do hub $($o.Hub)"
  }
  $script:cacheLocal[$id] = $o
  return $o
}

function Get-DescBarramento($id) {
  if ($script:cacheDesc.ContainsKey($id)) { return $script:cacheDesc[$id] }
  $d = (Get-PnpDeviceProperty -InstanceId $id -KeyName DEVPKEY_Device_BusReportedDeviceDesc).Data
  $script:cacheDesc[$id] = $d
  return $d
}

function Get-ParentId($id) {
  if ($script:cacheParent.ContainsKey($id)) { return $script:cacheParent[$id] }
  $p = (Get-PnpDeviceProperty -InstanceId $id -KeyName DEVPKEY_Device_Parent).Data
  $script:cacheParent[$id] = $p
  return $p
}

function Get-UsbLista {
  $out = @()
  $ents = Get-CimInstance Win32_PnPEntity | Where-Object { $_.PNPDeviceID -like 'USB\VID_*' -and $_.PNPDeviceID -notlike '*&MI_*' }
  foreach ($e in $ents) {
    $id = $e.PNPDeviceID
    $pci = Get-Pci $id
    $n = 0
    if ($pci -and $script:ctrlNum.ContainsKey($pci)) { $n = $script:ctrlNum[$pci] }
    $loc = Get-LocalInfo $id
    $chave = ''
    $fab = ''
    if ($id -match 'VID_([0-9A-Fa-f]{4})&PID_([0-9A-Fa-f]{4})') {
      $vidv = $Matches[1].ToUpper()
      $pidv = $Matches[2].ToUpper()
      $chave = "VID_$vidv&PID_$pidv"
      if ($script:fabricantes.ContainsKey($vidv)) { $fab = $script:fabricantes[$vidv] }
    }
    $base = Get-DescBarramento $id
    if (-not $base) { $base = $e.Name }
    if (-not $base) { $base = 'Dispositivo sem nome' }
    $apelido = ''
    if ($chave -and $script:apelidos.ContainsKey($chave)) { $apelido = $script:apelidos[$chave] }
    if ($apelido) { $nome = $apelido } else { $nome = $base }
    $pk = ''
    $pn = ''
    if ($n -gt 0 -and $loc.Porta -gt 0) {
      $pk = "c$n-h$($loc.Hub)-p$($loc.Porta)"
      if ($script:portas.ContainsKey($pk)) { $pn = $script:portas[$pk] }
    }
    $parent = Get-ParentId $id
    $textoPorta = ''
    if ($loc.Porta -gt 0) {
      if ($parent -like 'USB\ROOT_HUB*') { $textoPorta = "porta $($loc.Porta)" } else { $textoPorta = "porta $($loc.Porta) de um hub externo" }
    }
    $partes = @($nome)
    if ($apelido) { $partes += $base }
    if ($fab) { $partes += $fab }
    if ($n -gt 0) { $partes += "controlador $n" } else { $partes += 'controlador desconhecido' }
    if ($textoPorta) { $partes += $textoPorta }
    if ($pn) { $partes += "na porta chamada $pn" }
    $out += [pscustomobject]@{
      Id = $id; Chave = $chave; Nome = $nome; Base = $base; Fabricante = $fab; Ctrl = $n
      Local = $textoPorta; PortaChave = $pk; PortaNome = $pn; Linha = ($partes -join ', ')
      ParentId = $parent; PortaNum = $loc.Porta; HubNum = $loc.Hub
    }
  }
  return @($out | Sort-Object Ctrl, Nome)
}

function Atualizar-StatusVigia {
  if (-not $script:lblVigia) { return }
  if ($script:vigiado) {
    if ($script:vigiadoNome) { $nm = $script:vigiadoNome } else { $nm = $script:vigiado }
    if ($script:vigiadoPres) { $st = 'conectado' } else { $st = 'DESCONECTADO' }
    $script:lblVigia.Text = "Dispositivo vigiado: $nm, $st. Quedas nesta sessão: $($script:quedas)."
  } else {
    $script:lblVigia.Text = 'Dispositivo vigiado: nenhum.'
  }
  $script:lblVigia.AccessibleName = $script:lblVigia.Text
}

function Pedir-NomePorta($d) {
  if (-not $d.PortaChave) { Msg 'Não consegui identificar a porta deste dispositivo.'; return }
  $atualNome = ''
  if ($script:portas.ContainsKey($d.PortaChave)) { $atualNome = $script:portas[$d.PortaChave] }
  $r = [Microsoft.VisualBasic.Interaction]::InputBox("Nome para a porta onde está: $($d.Nome), $($d.Local). Exemplo: traseira esquerda de cima. Deixe vazio para não mudar. Digite um traço para remover o nome.", 'Nomear porta', $atualNome)
  if ($r -eq '-') { $script:portas.Remove($d.PortaChave); Salvar-Config }
  elseif ($r) { $script:portas[$d.PortaChave] = $r; Salvar-Config }
}

function Atualizar-Lista($anunciar) {
  $nova = @(Get-UsbLista)
  $mapa = @{}
  foreach ($d in $nova) { $mapa[$d.Id] = $d }
  $novos = @()
  if ($anunciar) {
    foreach ($d in $nova) {
      if (-not $script:atual.ContainsKey($d.Id)) {
        $novos += $d
        $script:houveDif = $true
        Add-Log "Conectado: $($d.Linha)"
        Bipe 1200 150
        Falar "Conectado, $($d.Nome)" $false
      }
    }
    foreach ($k in @($script:atual.Keys)) {
      if (-not $mapa.ContainsKey($k)) {
        $script:houveDif = $true
        Add-Log "Desconectado: $($script:atual[$k].Nome)"
        Bipe 500 150
        Falar "Desconectado, $($script:atual[$k].Nome)" $false
      }
    }
  }
  $script:atual = $mapa

  if ($script:vigiado) {
    $achado = @($nova | Where-Object { $_.Chave -eq $script:vigiado })
    $pres = $achado.Count -gt 0
    if ($pres) { $script:vigiadoNome = $achado[0].Nome }
    if ($anunciar) {
      if ($script:vigiadoPres -and -not $pres) {
        $script:quedas++
        $script:vigiadoSaiuEm = Get-Date
        Add-Log "ALERTA: o dispositivo vigiado saiu: $($script:vigiadoNome)"
        Bipe 900 200; Bipe 900 200; Bipe 900 200
        Falar "Alerta. $($script:vigiadoNome) foi desconectado." $true
      } elseif ((-not $script:vigiadoPres) -and $pres) {
        $seg = ''
        if ($script:vigiadoSaiuEm) { $seg = " depois de $([math]::Round(((Get-Date) - $script:vigiadoSaiuEm).TotalSeconds, 1)) segundos" }
        Add-Log "O dispositivo vigiado voltou$seg."
        Bipe 1500 200
        Falar "$($script:vigiadoNome) voltou." $true
      }
    }
    $script:vigiadoPres = $pres
  }
  Atualizar-StatusVigia

  $chave = ($nova | ForEach-Object { $_.Linha }) -join '|'
  if ($chave -ne $script:chaveLista) {
    $script:chaveLista = $chave
    $script:listaAtual = $nova
    $sel = $script:lstUsb.SelectedIndex
    $script:lstUsb.Items.Clear()
    foreach ($d in $nova) { [void]$script:lstUsb.Items.Add($d.Linha) }
    if ($script:lstUsb.Items.Count -gt 0) {
      if ($sel -lt 0) { $sel = 0 }
      if ($sel -ge $script:lstUsb.Items.Count) { $sel = $script:lstUsb.Items.Count - 1 }
      $script:lstUsb.SelectedIndex = $sel
    }
  } else {
    $script:listaAtual = $nova
  }

  if ($anunciar -and $script:chkPergunta -and $script:chkPergunta.Checked) {
    foreach ($d in $novos) {
      if ($d.PortaChave -and -not $script:portas.ContainsKey($d.PortaChave)) {
        $script:timerPoll.Stop()
        Pedir-NomePorta $d
        $script:timerPoll.Start()
        $script:chaveLista = ''
      }
    }
  }
  return $nova.Count
}

# ---------- Mapa de todas as portas USB ----------
$script:csPortas = @'
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;
using Microsoft.Win32.SafeHandles;
public static class UsbPortas {
  [StructLayout(LayoutKind.Sequential)]
  struct SP_DEVICE_INTERFACE_DATA { public int cbSize; public Guid InterfaceClassGuid; public int Flags; public IntPtr Reserved; }
  [StructLayout(LayoutKind.Sequential)]
  struct SP_DEVINFO_DATA { public int cbSize; public Guid ClassGuid; public int DevInst; public IntPtr Reserved; }
  [DllImport("setupapi.dll", SetLastError = true)]
  static extern IntPtr SetupDiGetClassDevs(ref Guid g, IntPtr e, IntPtr h, int flags);
  [DllImport("setupapi.dll", SetLastError = true)]
  static extern bool SetupDiEnumDeviceInterfaces(IntPtr s, IntPtr di, ref Guid g, int idx, ref SP_DEVICE_INTERFACE_DATA d);
  [DllImport("setupapi.dll", CharSet = CharSet.Auto, SetLastError = true)]
  static extern bool SetupDiGetDeviceInterfaceDetail(IntPtr s, ref SP_DEVICE_INTERFACE_DATA d, IntPtr detail, int size, out int req, ref SP_DEVINFO_DATA di);
  [DllImport("setupapi.dll", CharSet = CharSet.Auto, SetLastError = true)]
  static extern bool SetupDiGetDeviceInstanceId(IntPtr s, ref SP_DEVINFO_DATA di, StringBuilder id, int size, out int req);
  [DllImport("setupapi.dll", SetLastError = true)]
  static extern bool SetupDiDestroyDeviceInfoList(IntPtr s);
  [DllImport("kernel32.dll", CharSet = CharSet.Auto, SetLastError = true)]
  static extern SafeFileHandle CreateFile(string name, uint access, uint share, IntPtr sec, uint disp, uint flags, IntPtr tmpl);
  [DllImport("kernel32.dll", SetLastError = true)]
  static extern bool DeviceIoControl(SafeFileHandle h, uint code, IntPtr inb, int inSize, IntPtr outb, int outSize, out int ret, IntPtr ov);

  static void Zero(IntPtr b, int n) { for (int i = 0; i + 4 <= n; i += 4) Marshal.WriteInt32(b, i, 0); }

  public static string[] Listar() {
    List<string> res = new List<string>();
    Guid g = new Guid("f18a0e88-c30c-11d0-8815-00a0c906bed8");
    IntPtr set = SetupDiGetClassDevs(ref g, IntPtr.Zero, IntPtr.Zero, 0x12);
    if (set == new IntPtr(-1)) return res.ToArray();
    try {
      for (int i = 0; ; i++) {
        SP_DEVICE_INTERFACE_DATA di = new SP_DEVICE_INTERFACE_DATA();
        di.cbSize = Marshal.SizeOf(typeof(SP_DEVICE_INTERFACE_DATA));
        if (!SetupDiEnumDeviceInterfaces(set, IntPtr.Zero, ref g, i, ref di)) break;
        SP_DEVINFO_DATA dd = new SP_DEVINFO_DATA();
        dd.cbSize = Marshal.SizeOf(typeof(SP_DEVINFO_DATA));
        int req = 0;
        SetupDiGetDeviceInterfaceDetail(set, ref di, IntPtr.Zero, 0, out req, ref dd);
        if (req <= 0) continue;
        IntPtr buf = Marshal.AllocHGlobal(req);
        try {
          Marshal.WriteInt32(buf, IntPtr.Size == 8 ? 8 : 6);
          int req2 = 0;
          if (!SetupDiGetDeviceInterfaceDetail(set, ref di, buf, req, out req2, ref dd)) continue;
          string path = Marshal.PtrToStringAuto(new IntPtr(buf.ToInt64() + 4));
          StringBuilder sb = new StringBuilder(512);
          int r3 = 0;
          SetupDiGetDeviceInstanceId(set, ref dd, sb, 512, out r3);
          Sondar(path, sb.ToString(), res);
        } finally { Marshal.FreeHGlobal(buf); }
      }
    } finally { SetupDiDestroyDeviceInfoList(set); }
    return res.ToArray();
  }

  static void Sondar(string path, string inst, List<string> res) {
    SafeFileHandle h = CreateFile(path, 0x40000000, 2, IntPtr.Zero, 3, 0, IntPtr.Zero);
    if (h.IsInvalid) { h.Dispose(); return; }
    IntPtr buf = Marshal.AllocHGlobal(4096);
    try {
      Zero(buf, 4096);
      int ret = 0;
      if (!DeviceIoControl(h, 0x220408, buf, 4096, buf, 4096, out ret, IntPtr.Zero)) return;
      int n = Marshal.ReadByte(buf, 6);
      for (int p = 1; p <= n; p++) {
        Zero(buf, 4096);
        Marshal.WriteInt32(buf, 0, p);
        int status = -1, speed = -1, hub = 0;
        if (DeviceIoControl(h, 0x220448, buf, 4096, buf, 4096, out ret, IntPtr.Zero)) {
          speed = Marshal.ReadByte(buf, 23);
          hub = Marshal.ReadByte(buf, 24);
          status = Marshal.ReadInt32(buf, 31);
        }
        int user = -1;
        Zero(buf, 4096);
        Marshal.WriteInt32(buf, 0, p);
        if (DeviceIoControl(h, 0x220458, buf, 4096, buf, 4096, out ret, IntPtr.Zero)) {
          user = Marshal.ReadInt32(buf, 8) & 1;
        }
        res.Add(inst + "|" + p + "|" + status + "|" + speed + "|" + user + "|" + hub);
      }
    } finally { Marshal.FreeHGlobal(buf); h.Dispose(); }
  }
}
'@

function Get-MapaPortas {
  if (-not ('UsbPortas' -as [type])) {
    try { Add-Type -TypeDefinition $script:csPortas } catch { return @("Não consegui preparar a leitura das portas: $($_.Exception.Message)") }
  }
  $brutas = @([UsbPortas]::Listar())
  if ($brutas.Count -eq 0) { return @('O Windows não devolveu a lista de portas USB neste PC.') }
  $portas = @()
  foreach ($l in $brutas) {
    $f = $l -split '\|'
    $portas += [pscustomobject]@{ Hub = $f[0]; Porta = [int]$f[1]; Status = [int]$f[2]; Vel = [int]$f[3]; User = [int]$f[4]; EhHub = [int]$f[5] }
  }
  $usb = @(Get-UsbLista)
  $estados = @{
    0 = 'livre'; 1 = 'em uso'; 2 = 'dispositivo falhou ao iniciar'; 3 = 'falha geral do dispositivo'
    4 = 'dispositivo causou sobrecorrente'; 5 = 'dispositivo sem energia suficiente'; 6 = 'sem banda suficiente'
    7 = 'hub aninhado demais'; 8 = 'dispositivo em hub antigo'; 9 = 'dispositivo iniciando'; 10 = 'dispositivo reiniciando'
  }
  $vels = @{ 0 = 'baixa velocidade, USB 1'; 1 = 'velocidade total, USB 1.1'; 2 = 'alta velocidade, USB 2.0'; 3 = 'super velocidade, USB 3' }
  $linhas = @()
  foreach ($hub in ($portas | ForEach-Object { $_.Hub } | Select-Object -Unique)) {
    $ps = @($portas | Where-Object { $_.Hub -eq $hub } | Sort-Object Porta)
    $pci = Get-Pci $hub
    $n = 0
    if ($pci -and $script:ctrlNum.ContainsKey($pci)) { $n = $script:ctrlNum[$pci] }
    $raiz = $hub -like 'USB\ROOT_HUB*'
    $noHub = @($usb | Where-Object { $_.ParentId -eq $hub })
    $hubNum = 0
    if ($noHub.Count -gt 0) { $hubNum = $noHub[0].HubNum }
    $emUso = @($ps | Where-Object { $_.Status -eq 1 }).Count
    $livres = @($ps | Where-Object { $_.Status -eq 0 -and $_.User -ne 0 }).Count
    $internas = @($ps | Where-Object { $_.User -eq 0 }).Count
    if ($raiz) { $quem = "Controlador $n, $($script:ctrlNome[$n])" } else { $quem = "Hub externo ligado ao controlador $n" }
    $linhas += ''
    $conhecido = @($ps | Where-Object { $_.User -ge 0 }).Count -gt 0
    if ($conhecido) {
      $linhas += "$quem. $($ps.Count) portas lidas: $emUso em uso, $livres livres em conectores acessíveis, $internas marcadas pelo Windows como internas ou sem conector."
    } else {
      $livresTotal = @($ps | Where-Object { $_.Status -eq 0 }).Count
      $linhas += "$quem. $($ps.Count) portas lidas: $emUso em uso, $livresTotal livres. O Windows não informou quais delas têm conector físico, então parte das livres pode não existir na caixa. Use Nomear porta para marcar as reais."
    }
    foreach ($p in $ps) {
      $est = 'estado desconhecido'
      if ($estados.ContainsKey($p.Status)) { $est = $estados[$p.Status] }
      $t = "Porta $($p.Porta): $est"
      $d = @($noHub | Where-Object { $_.PortaNum -eq $p.Porta })
      if ($d.Count -gt 0) { $t += ", $($d[0].Nome)" }
      if ($p.Status -ne 0 -and $vels.ContainsKey($p.Vel)) { $t += ", $($vels[$p.Vel])" }
      if ($p.EhHub -eq 1) { $t += ', é um hub' }
      if ($n -gt 0 -and $hubNum -gt 0) {
        $chave = "c$n-h$hubNum-p$($p.Porta)"
        if ($script:portas.ContainsKey($chave)) { $t += ", porta chamada $($script:portas[$chave])" }
      }
      if ($p.User -eq 0) { $t += ', interna ou sem conector' }
      $linhas += $t
    }
  }
  return $linhas
}

# ---------- Discos ----------
function Ler-DiscosAdmin {
  $arq = Join-Path $script:pasta 'discos-admin.json'
  if (-not (Test-Path $arq)) { return $null }
  $f = Get-Item $arq
  if (((Get-Date) - $f.LastWriteTime).TotalHours -gt 2) { return $null }
  $j = Get-Content -Raw -Path $arq -Encoding UTF8 | ConvertFrom-Json
  return @($j)
}

function Get-DiscosSaude {
  if (-not (Test-Admin)) { $cache = Ler-DiscosAdmin; if ($cache) { return $cache } }
  $lido = ''
  if (Test-Admin) { $lido = (Get-Date).ToString('HH:mm') }
  $res = @()
  foreach ($pd in (Get-PhysicalDisk)) {
    $rc = $pd | Get-StorageReliabilityCounter
    $num = $pd.DeviceId
    $letras = ''
    if ($num -match '^\d+$') {
      $letras = (Get-Partition -DiskNumber ([int]$num) | Where-Object { $_.DriveLetter } | ForEach-Object { "$($_.DriveLetter):" }) -join ' '
    }
    $motivos = @()
    $nivel = 0
    $semDados = ($null -eq $rc) -or (($null -eq $rc.ReadErrorsTotal) -and ($null -eq $rc.Wear) -and ($null -eq $rc.Temperature) -and ($null -eq $rc.PowerOnHours))
    $ehUsb = ([string]$pd.BusType -eq 'USB')
    if ($pd.HealthStatus -ne 'Healthy') { $motivos += "saúde pelo Windows: $($pd.HealthStatus)"; $nivel = 2 }
    if ($rc.ReadErrorsUncorrected -gt 0) { $motivos += "$($rc.ReadErrorsUncorrected) erros de leitura não corrigidos"; $nivel = 2 }
    if ($rc.ReadErrorsTotal -gt 0) {
      $motivos += "$($rc.ReadErrorsTotal) erros de leitura"
      if ($rc.ReadErrorsTotal -gt 100) { $nivel = 2 } elseif ($nivel -lt 1) { $nivel = 1 }
    }
    if ($rc.WriteErrorsTotal -gt 0) {
      $motivos += "$($rc.WriteErrorsTotal) erros de escrita"
      if ($nivel -lt 1) { $nivel = 1 }
    }
    if ($rc.Wear -ge 90) { $motivos += "desgaste $($rc.Wear) por cento"; $nivel = 2 }
    elseif ($rc.Wear -ge 70) { $motivos += "desgaste $($rc.Wear) por cento"; if ($nivel -lt 1) { $nivel = 1 } }
    if ($rc.Temperature -ge 70) { $motivos += "temperatura $($rc.Temperature) graus"; $nivel = 2 }
    elseif ($rc.Temperature -ge 60) { $motivos += "temperatura $($rc.Temperature) graus"; if ($nivel -lt 1) { $nivel = 1 } }
    $ver = @('OK', 'ATENÇÃO', 'PROBLEMA')[$nivel]
    if ($semDados -and $nivel -eq 0) {
      if ($ehUsb) { $ver = 'sem dados (disco USB)' } else { $ver = 'SEM DADOS'; $motivos += 'o Windows não deu os contadores de saúde; use o botão Saúde dos discos, Alt mais S, que pede permissão de administrador' }
    }
    $res += [pscustomobject]@{
      Num = $num; Nome = ($pd.FriendlyName -replace '\s+', ' ').Trim(); Letras = $letras; Tipo = $pd.MediaType
      Saude = $pd.HealthStatus; Desgaste = $rc.Wear; Temp = $rc.Temperature; Horas = $rc.PowerOnHours
      ErrLeitura = $rc.ReadErrorsTotal; ErrEscrita = $rc.WriteErrorsTotal
      Veredito = $ver; Motivos = ($motivos -join '; '); LidoEm = $lido
    }
  }
  return @($res)
}

function Dado($x) { if ($null -eq $x -or [string]$x -eq '') { return 'sem dado' } else { return $x } }

function Format-DiscosSaude($discos) {
  if ($null -eq $discos -or @($discos).Count -eq 0) { $discos = @(Get-DiscosSaude) }
  $linhas = @()
  foreach ($d in $discos) {
    $l = "Disco $($d.Num), $($d.Nome), unidades $($d.Letras): $($d.Veredito)."
    if ($d.Motivos) { $l += " Motivos: $($d.Motivos)." }
    $l += " Dados: tipo $($d.Tipo), saúde $($d.Saude), desgaste $(Dado $d.Desgaste), temperatura $(Dado $d.Temp), horas ligado $(Dado $d.Horas), erros de leitura $(Dado $d.ErrLeitura), erros de escrita $(Dado $d.ErrEscrita)."
    if ($d.LidoEm) { $l += " Dados lidos como administrador às $($d.LidoEm)." }
    $linhas += $l
  }
  if ($linhas.Count -eq 0) { $linhas += 'Nenhum disco encontrado.' }
  return $linhas
}

# ---------- Eventos ----------
function Get-EventosAgrupados($filtro, $regex, $max) {
  $evs = @(Get-WinEvent -FilterHashtable $filtro -MaxEvents 5000 | Where-Object { $_.ProviderName -match $regex })
  $linhas = @()
  $grupos = $evs | Group-Object { "$($_.ProviderName)|$($_.Id)" } | Sort-Object Count -Descending | Select-Object -First $max
  foreach ($g in $grupos) {
    $tempos = @($g.Group | ForEach-Object { $_.TimeCreated } | Sort-Object)
    $ex = ([string]$g.Group[0].Message) -replace '\s+', ' '
    if ($ex.Length -gt 160) { $ex = $ex.Substring(0, 160) }
    $linhas += "Evento: $($g.Group[0].ProviderName), id $($g.Group[0].Id), $($g.Count) vezes, de $($tempos[0]) a $($tempos[-1]). Exemplo: $ex"
  }
  return $linhas
}

# ---------- Alertas ----------
function Test-Admin {
  return ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Checar($nome, $bloco) {
  try { $null = & $bloco } catch { Registrar-Erro "Alerta $nome" $_ }
}

function Get-Alertas($discos) {
  if ($null -eq $discos -or @($discos).Count -eq 0) { $discos = @(Get-DiscosSaude) }
  $script:alertas = New-Object System.Collections.Generic.List[string]
  $script:discosA = $discos

  Checar 'discos' {
    $sem = 0
    foreach ($d in $script:discosA) {
      if ($d.Veredito -eq 'SEM DADOS') { $sem++ }
      elseif ($d.Veredito -eq 'ATENÇÃO' -or $d.Veredito -eq 'PROBLEMA') { $script:alertas.Add("Disco $($d.Num) $($d.Nome) ($($d.Letras)): $($d.Veredito). $($d.Motivos)") }
    }
    if ($sem -gt 0) { $script:alertas.Add("Não consegui ler a saúde detalhada de $sem disco(s): erros de leitura, desgaste e temperatura. Use o botão Saúde dos discos, Alt mais S, que pede a permissão de administrador, e gere de novo.") }
  }
  Checar 'avisos de disco' {
    $ev7 = @(Get-WinEvent -FilterHashtable @{ LogName = 'System'; ProviderName = 'disk'; Id = 7; StartTime = (Get-Date).AddDays(-14) })
    if ($ev7.Count -gt 0) { $script:alertas.Add("O Windows registrou $($ev7.Count) avisos de setor defeituoso em disco nos últimos 14 dias.") }
  }
  Checar 'inicialização rápida' {
    $fs = (Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power').HiberbootEnabled
    if ($fs -eq 1) { $script:alertas.Add('Inicialização rápida está ligada. O desligar não reinicia o USB de verdade.') }
  }
  Checar 'suspensão seletiva' {
    $sus = powercfg /query SCHEME_CURRENT 2a737441-1930-4402-8d77-b2bebba308a3 48e6b7a6-50f5-4782-a5d4-53bb8f07e226 | Out-String
    $m = [regex]::Matches($sus, '0x[0-9a-fA-F]{8}')
    if ($m.Count -ge 2) {
      if ([Convert]::ToInt32($m[0].Value.Substring(2), 16) -ne 0) { $script:alertas.Add('Suspensão seletiva USB está ativada na tomada.') }
      if ([Convert]::ToInt32($m[1].Value.Substring(2), 16) -ne 0) { $script:alertas.Add('Suspensão seletiva USB está ativada na bateria.') }
    }
  }
  Checar 'hubs USB' {
    $hubs = @(Get-CimInstance -Namespace 'root\wmi' -ClassName MSPower_DeviceEnable | Where-Object { $_.InstanceName -like 'USB\ROOT_HUB*' -and $_.Enable })
    if ($hubs.Count -gt 0) { $script:alertas.Add("$($hubs.Count) hubs USB raiz podem ser desligados pelo Windows para economizar energia.") }
  }
  Checar 'BIOS' {
    $bi = Get-CimInstance Win32_BIOS
    if ($bi.ReleaseDate) {
      $rd = [datetime]$bi.ReleaseDate
      $anos = [math]::Round(((Get-Date) - $rd).TotalDays / 365, 1)
      if ($anos -ge 2) { $script:alertas.Add("A BIOS tem $anos anos (versão $($bi.SMBIOSBIOSVersion)). Veja se o fabricante lançou atualização.") }
    }
  }
  Checar 'tempo ligado' {
    $os = Get-CimInstance Win32_OperatingSystem
    if ($os.LastBootUpTime) {
      $lb = [datetime]$os.LastBootUpTime
      $dias = [math]::Floor(((Get-Date) - $lb).TotalDays)
      if ($dias -ge 7) { $script:alertas.Add("O PC está ligado há $dias dias sem reiniciar.") }
    }
  }
  Checar 'dispositivos com erro' {
    $ruins = @(Get-CimInstance Win32_PnPEntity | Where-Object { $_.ConfigManagerErrorCode -ne 0 -and $_.ConfigManagerErrorCode -ne 24 -and $_.ConfigManagerErrorCode -ne 45 })
    foreach ($x in $ruins) { $script:alertas.Add("Dispositivo com erro no Gerenciador: $($x.Name), código $($x.ConfigManagerErrorCode).") }
  }
  Checar 'espaço do C' {
    $c = Get-PSDrive C
    if ($c -and ($c.Used + $c.Free) -gt 0) {
      $pct = [math]::Round(100 * $c.Free / ($c.Used + $c.Free))
      if ($pct -lt 15) { $script:alertas.Add("O disco C tem só $pct por cento livre.") }
    }
  }
  Checar 'rede' {
    foreach ($n in (Get-NetAdapter -Physical)) {
      $dd = [datetime]::MinValue
      if ([datetime]::TryParse([string]$n.DriverDate, [System.Globalization.CultureInfo]::InvariantCulture, [System.Globalization.DateTimeStyles]::None, [ref]$dd)) {
        if (((Get-Date) - $dd).TotalDays -gt 1095) { $script:alertas.Add("O driver da placa de rede $($n.InterfaceDescription) é de $($dd.Year).") }
      }
      if ($n.Status -eq 'Up' -and ([string]$n.InterfaceDescription) -match 'GbE|Gigabit' -and ([string]$n.LinkSpeed) -match '^\s*(10|100) Mbps') {
        $script:alertas.Add("A placa de rede é gigabit mas está conectada a $($n.LinkSpeed). Cabo ou conector de rede pode estar com mau contato.")
      }
    }
  }
  return $script:alertas
}

# ---------- Relatório ----------
function Registrar-Erro($onde, $erro) {
  try {
    $msg = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $onde, $($erro.Exception.Message), linha $($erro.InvocationInfo.ScriptLineNumber)"
    Add-Content -Path (Join-Path $script:pasta 'erros.log') -Value $msg -Encoding UTF8
  } catch { }
}

function Lin($t) { $script:r.Add([string]$t) }
function Sec($t) { $script:r.Add(''); $script:r.Add("== $t ==") }
function Secao($titulo, $bloco) {
  Sec $titulo
  try { $null = & $bloco } catch {
    Lin "ERRO nesta seção: $($_.Exception.Message)"
    Registrar-Erro "Seção $titulo" $_
  }
}

function Get-Relatorio {
  $script:r = New-Object System.Collections.Generic.List[string]
  $script:discosRel = @()
  $script:drv = @{}
  $script:usbRel = @()
  Lin "Relatório de diagnóstico do PC versão 2.4, gerado em $(Get-Date)"
  if (Test-Admin) { Lin 'Executando como administrador: sim.' } else { Lin 'Executando como administrador: não. Se a saúde dos discos estiver sem dados, use antes o botão Saúde dos discos, Alt mais S.' }

  Secao 'ALERTAS' {
    $script:discosRel = @(Get-DiscosSaude)
    $al = @(Get-Alertas $script:discosRel)
    if ($al.Count -eq 0) { Lin 'Nenhum alerta.' } else { foreach ($x in $al) { Lin "ALERTA: $x" } }
  }

  Secao 'Saúde dos discos' {
    foreach ($l in (Format-DiscosSaude $script:discosRel)) { Lin $l }
  }

  Secao 'Sistema' {
    $os = Get-CimInstance Win32_OperatingSystem
    Lin "Windows: $($os.Caption) versão $($os.Version) build $($os.BuildNumber) $($os.OSArchitecture)"
    Lin "Ligado desde: $($os.LastBootUpTime)"
    $fs = (Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power').HiberbootEnabled
    Lin "Inicialização rápida (HiberbootEnabled, 1 = ligada): $fs"
  }

  Secao 'Placa-mãe e BIOS' {
    $bb = Get-CimInstance Win32_BaseBoard
    $bi = Get-CimInstance Win32_BIOS
    Lin "Placa: $($bb.Manufacturer) $($bb.Product) versão $($bb.Version)"
    Lin "BIOS: $($bi.Manufacturer) $($bi.SMBIOSBIOSVersion) data $($bi.ReleaseDate)"
  }

  Secao 'Processador e memória' {
    foreach ($c in (Get-CimInstance Win32_Processor)) { Lin "$(([string]$c.Name).Trim()) | $($c.NumberOfCores) núcleos | $($c.NumberOfLogicalProcessors) threads" }
    $os2 = Get-CimInstance Win32_OperatingSystem
    $ram = [math]::Round($os2.TotalVisibleMemorySize / 1MB, 1)
    Lin "Memória total: $ram GB"
  }

  Secao 'Vídeo' {
    foreach ($v in (Get-CimInstance Win32_VideoController)) { Lin "$($v.Name) | driver $($v.DriverVersion) de $($v.DriverDate)" }
  }

  Secao 'Áudio (placas e dispositivos)' {
    foreach ($s2 in (Get-CimInstance Win32_SoundDevice)) { Lin "$($s2.Name) | status $($s2.Status)" }
    foreach ($a2 in (Get-PnpDevice -Class AudioEndpoint -PresentOnly)) { Lin "Saída ou entrada ativa: $($a2.FriendlyName) | $($a2.Status)" }
  }

  try {
    foreach ($d in (Get-CimInstance Win32_PnPSignedDriver)) { if ($d.DeviceID) { $script:drv[$d.DeviceID] = $d } }
  } catch { Registrar-Erro 'Drivers assinados' $_ }

  Secao 'Controladores USB' {
    foreach ($c in (Get-CimInstance Win32_USBController | Sort-Object PNPDeviceID)) {
      $dv = $script:drv[$c.PNPDeviceID]
      Lin "Controlador $($script:ctrlNum[$c.PNPDeviceID]): $($c.Name) | $($c.PNPDeviceID) | driver $($dv.DriverVersion) de $($dv.DriverDate) | status $($c.Status)"
    }
  }

  Secao 'Dispositivos USB conectados agora' {
    $script:usbRel = @(Get-UsbLista)
    foreach ($d in $script:usbRel) {
      $dv = $script:drv[$d.Id]
      Lin "$($d.Linha) | $($d.Id) | driver $($dv.DriverProviderName) $($dv.DriverVersion)"
    }
  }

  Secao 'Todas as portas USB, em uso e livres' {
    foreach ($l in (Get-MapaPortas)) { Lin $l }
  }

  Secao 'Mapa de portas nomeadas' {
    if ($script:portas.Count -eq 0) { Lin 'Nenhuma porta nomeada ainda.' }
    foreach ($k in ($script:portas.Keys | Sort-Object)) {
      $quem = @($script:usbRel | Where-Object { $_.PortaChave -eq $k })
      if ($quem.Count -gt 0) { $ocup = ($quem | ForEach-Object { $_.Nome }) -join ', ' } else { $ocup = 'vazia agora' }
      Lin "Porta $($script:portas[$k]) ($k): $ocup"
    }
  }

  Secao 'Energia e USB' {
    Lin ((powercfg /getactivescheme) -join ' ')
    foreach ($l in (powercfg /query SCHEME_CURRENT 2a737441-1930-4402-8d77-b2bebba308a3 48e6b7a6-50f5-4782-a5d4-53bb8f07e226)) {
      if ($l.Trim()) { Lin $l.Trim() }
    }
    Lin 'Permitir que o computador desligue o dispositivo para economizar energia (Enable=True significa permitido):'
    foreach ($m in (Get-CimInstance -Namespace 'root\wmi' -ClassName MSPower_DeviceEnable | Where-Object { $_.InstanceName -like 'USB*' })) {
      Lin "$($m.InstanceName) Enable=$($m.Enable)"
    }
  }

  Secao 'Drivers AMD (chipset e outros)' {
    foreach ($d in ($script:drv.Values | Where-Object { $_.DriverProviderName -match 'Advanced Micro Devices|AMD' } | Sort-Object DeviceName | Select-Object -First 40)) {
      Lin "$($d.DeviceName) | $($d.DriverVersion) | $($d.DriverDate)"
    }
  }

  Secao 'Rede (placas físicas)' {
    foreach ($a3 in (Get-NetAdapter -Physical)) {
      Lin "$($a3.Name) | $($a3.InterfaceDescription) | $($a3.Status) | $($a3.LinkSpeed) | driver $($a3.DriverVersionString) $($a3.DriverDate)"
    }
  }

  Secao 'Dispositivos com problema no Gerenciador de Dispositivos' {
    $ruins = @(Get-CimInstance Win32_PnPEntity | Where-Object { $_.ConfigManagerErrorCode -ne 0 })
    if ($ruins.Count -eq 0) { Lin 'Nenhum.' } else { foreach ($x in $ruins) { Lin "$($x.Name) | código de erro $($x.ConfigManagerErrorCode)" } }
  }

  Secao 'Erros e avisos do sistema nos últimos 14 dias, agrupados' {
    $g1 = @(Get-EventosAgrupados @{ LogName = 'System'; Level = 1, 2, 3; StartTime = (Get-Date).AddDays(-14) } 'USB|PnP|WHEA|Power|Audio|disk|Display|nvlddmkm|amdkmdag|NDIS|Kernel' 40)
    if ($g1.Count -eq 0) { Lin 'Nenhum evento encontrado.' } else { foreach ($x in $g1) { Lin $x } }
  }

  Secao 'Atividade de USB e áudio nas últimas 24 horas, agrupada' {
    $g2 = @(Get-EventosAgrupados @{ LogName = 'System'; StartTime = (Get-Date).AddHours(-24) } 'USB|Kernel-PnP|DriverFrameworks|Audio' 30)
    if ($g2.Count -eq 0) { Lin 'Nenhum evento encontrado.' } else { foreach ($x in $g2) { Lin $x } }
  }

  Secao 'Registro do monitor, últimas 40 linhas' {
    $reg = @()
    if (Test-Path $script:arqRegistro) { $reg = @(Get-Content -Path $script:arqRegistro -Tail 40 -Encoding UTF8) }
    if ($reg.Count -eq 0) { Lin 'Vazio.' } else { foreach ($x in $reg) { Lin "Registro: $x" } }
  }

  return $null
}

function Comparar-Relatorios {
  $arqs = @(Get-ChildItem -Path $script:pastaRel -Filter 'Relatorio-PC-*.txt' | Sort-Object Name -Descending)
  if ($arqs.Count -lt 2) { return 'É preciso ter pelo menos dois relatórios salvos para comparar. Gere outro relatório depois de mudar alguma coisa.' }
  $filtro = { $_ -and $_ -notmatch '^(Relatório de diagnóstico|Ligado desde|Evento:|Registro:|\d{2}/\d{2}/\d{4})' -and $_ -notmatch 'ligado há' }
  $novo = @(Get-Content -Path $arqs[0].FullName -Encoding UTF8 | Where-Object $filtro)
  $velho = @(Get-Content -Path $arqs[1].FullName -Encoding UTF8 | Where-Object $filtro)
  $dif = @(Compare-Object -ReferenceObject $velho -DifferenceObject $novo)
  $sai = @($dif | Where-Object { $_.SideIndicator -eq '<=' } | ForEach-Object { $_.InputObject })
  $ent = @($dif | Where-Object { $_.SideIndicator -eq '=>' } | ForEach-Object { $_.InputObject })
  $t = New-Object System.Collections.Generic.List[string]
  $t.Add("Comparação entre o relatório anterior ($($arqs[1].Name)) e o mais recente ($($arqs[0].Name)).")
  $t.Add('')
  $t.Add("Apareceu no relatório novo: $($ent.Count) linhas.")
  foreach ($x in $ent) { $t.Add("NOVO: $x") }
  $t.Add('')
  $t.Add("Sumiu do relatório anterior: $($sai.Count) linhas.")
  foreach ($x in $sai) { $t.Add("SUMIU: $x") }
  if ($dif.Count -eq 0) { $t.Add(''); $t.Add('Nenhuma diferença relevante.') }
  return ($t -join "`r`n")
}

function Executar-Correcoes {
  $t = New-Object System.Collections.Generic.List[string]
  $ErrorActionPreference = 'Stop'
  try {
    Set-ItemProperty -Path 'HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power' -Name HiberbootEnabled -Value 0
    $t.Add('Inicialização rápida: desligada.')
  } catch { $t.Add("Inicialização rápida: falhou, $($_.Exception.Message)") }
  try {
    powercfg /setacvalueindex SCHEME_CURRENT 2a737441-1930-4402-8d77-b2bebba308a3 48e6b7a6-50f5-4782-a5d4-53bb8f07e226 0
    powercfg /setdcvalueindex SCHEME_CURRENT 2a737441-1930-4402-8d77-b2bebba308a3 48e6b7a6-50f5-4782-a5d4-53bb8f07e226 0
    powercfg /setactive SCHEME_CURRENT
    $t.Add('Suspensão seletiva USB: desligada no plano atual.')
  } catch { $t.Add("Suspensão seletiva USB: falhou, $($_.Exception.Message)") }
  $cont = 0
  $falhas = 0
  foreach ($i in (Get-CimInstance -Namespace 'root\wmi' -ClassName MSPower_DeviceEnable | Where-Object { $_.InstanceName -like 'USB*' -and $_.Enable })) {
    try { Set-CimInstance -InputObject $i -Property @{ Enable = $false }; $cont++ } catch { $falhas++ }
  }
  $t.Add("Economia de energia dos dispositivos USB: desligada em $cont dispositivos, $falhas falhas.")
  $ErrorActionPreference = 'SilentlyContinue'
  $t.Add('')
  $t.Add('Reinicie o PC pelo menu Reiniciar para tudo valer. Depois gere um novo relatório e use Comparar relatórios para conferir.')
  return ($t -join "`r`n")
}

function Rodar-Elevado($modo) {
  try {
    $argumentos = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', ('"' + $script:caminhoScript + '"'), '-Modo', $modo)
    $p = Start-Process -FilePath 'powershell.exe' -Verb RunAs -WindowStyle Hidden -Wait -PassThru -ArgumentList $argumentos
    return $true
  } catch { return $false }
}

function Aplicar-Correcoes {
  $conf = [System.Windows.Forms.MessageBox]::Show($script:form, 'Vou desligar a inicialização rápida, desligar a suspensão seletiva USB do plano de energia atual e impedir que o Windows desligue os dispositivos USB para economizar energia. O Windows vai abrir uma janela pedindo permissão de administrador: escolha Sim nela. Confirma?', 'Aplicar correções', 'YesNo')
  if ($conf -ne 'Yes') { return 'Cancelado. Nada foi alterado.' }
  if (Test-Admin) { return (Executar-Correcoes) }
  $arq = Join-Path $script:pasta 'correcoes-resultado.txt'
  Remove-Item -Path $arq -ErrorAction SilentlyContinue
  if (-not (Rodar-Elevado 'aplicar-correcoes')) { return 'A permissão de administrador foi recusada ou falhou. Nada foi alterado.' }
  if (Test-Path $arq) { return (Get-Content -Raw -Path $arq -Encoding UTF8) }
  return 'A parte de administrador terminou, mas não deixou resultado. Gere um relatório novo e veja se os alertas sumiram.'
}

# Modos usados quando o programa se reabre sozinho com permissão de administrador, sem janela.
if ($Modo -eq 'coletar-discos') {
  $d = @(Get-DiscosSaude)
  ConvertTo-Json -InputObject $d -Depth 4 | Set-Content -Path (Join-Path $script:pasta 'discos-admin.json') -Encoding UTF8
  exit
}
if ($Modo -eq 'aplicar-correcoes') {
  (Executar-Correcoes) | Set-Content -Path (Join-Path $script:pasta 'correcoes-resultado.txt') -Encoding UTF8
  exit
}

# ---------- Janela ----------
$script:form = New-Object FormaDiag
$form = $script:form
$form.Text = 'Diagnóstico do PC, versão 2.4'
$form.ClientSize = New-Object System.Drawing.Size(780, 900)
$form.StartPosition = 'CenterScreen'
$form.Font = New-Object System.Drawing.Font('Segoe UI', 11)

$script:tab = 0
function Prox-Tab { $script:tab++; return $script:tab }

function Novo-Rotulo($texto, $y) {
  $l = New-Object System.Windows.Forms.Label
  $l.Text = $texto
  $l.Location = New-Object System.Drawing.Point(10, $y)
  $l.Size = New-Object System.Drawing.Size(755, 26)
  $l.TabIndex = (Prox-Tab)
  $l.AccessibleName = $texto
  $form.Controls.Add($l)
  return $l
}

function Novo-Botao($texto, $acc, $pai) {
  $b = New-Object System.Windows.Forms.Button
  $b.Text = $texto
  $b.Size = New-Object System.Drawing.Size(175, 40)
  $b.TabIndex = (Prox-Tab)
  $b.AccessibleName = $acc
  $pai.Controls.Add($b)
  return $b
}

function Nova-Lista($y, $h, $acc) {
  $l = New-Object System.Windows.Forms.ListBox
  $l.Location = New-Object System.Drawing.Point(10, $y)
  $l.Size = New-Object System.Drawing.Size(755, $h)
  $l.HorizontalScrollbar = $true
  $l.TabIndex = (Prox-Tab)
  $l.AccessibleName = $acc
  $form.Controls.Add($l)
  return $l
}

[void](Novo-Rotulo 'Dispositivos USB conectados agora:' 8)
$script:lstUsb = Nova-Lista 36 150 'Lista de dispositivos USB conectados agora'

[void](Novo-Rotulo 'Histórico de conexões e desconexões, mais recente primeiro:' 194)
$script:lstLog = Nova-Lista 222 110 'Histórico de conexões e desconexões'

$script:lblVigia = Novo-Rotulo 'Dispositivo vigiado: nenhum.' 340

$script:chkVoz = New-Object System.Windows.Forms.CheckBox
$script:chkVoz.Text = 'Fa&lar eventos em voz alta'
$script:chkVoz.Checked = $true
$script:chkVoz.Location = New-Object System.Drawing.Point(10, 368)
$script:chkVoz.Size = New-Object System.Drawing.Size(755, 28)
$script:chkVoz.TabIndex = (Prox-Tab)
$script:chkVoz.AccessibleName = 'Falar eventos em voz alta'
$form.Controls.Add($script:chkVoz)

$script:chkPergunta = New-Object System.Windows.Forms.CheckBox
$script:chkPergunta.Text = 'Perg&untar o nome da porta ao conectar em porta sem nome'
$script:chkPergunta.Checked = $false
$script:chkPergunta.Location = New-Object System.Drawing.Point(10, 398)
$script:chkPergunta.Size = New-Object System.Drawing.Size(755, 28)
$script:chkPergunta.TabIndex = (Prox-Tab)
$script:chkPergunta.AccessibleName = 'Perguntar o nome da porta ao conectar em porta sem nome'
$form.Controls.Add($script:chkPergunta)

$painel = New-Object System.Windows.Forms.FlowLayoutPanel
$painel.Location = New-Object System.Drawing.Point(10, 432)
$painel.Size = New-Object System.Drawing.Size(760, 190)
$painel.WrapContents = $true
$painel.TabStop = $false
$form.Controls.Add($painel)

$btnAtu = Novo-Botao '&Atualizar lista' 'Atualizar lista' $painel
$btnMapa = Novo-Botao '&Mapa de portas USB' 'Mapa de todas as portas USB' $painel
$btnNomD = Novo-Botao '&Nomear dispositivo' 'Nomear dispositivo selecionado' $painel
$btnNomP = Novo-Botao 'Nomear p&orta' 'Nomear a porta do dispositivo selecionado' $painel
$btnVig = Novo-Botao '&Vigiar dispositivo' 'Vigiar ou parar de vigiar o dispositivo selecionado' $painel
$btnAle = Novo-Botao 'Aler&tas rápidos' 'Alertas rápidos' $painel
$btnDis = Novo-Botao '&Saúde dos discos' 'Saúde dos discos' $painel
$btnRel = Novo-Botao '&Relatório completo' 'Gerar relatório completo' $painel
$btnCmp = Novo-Botao 'Com&parar relatórios' 'Comparar os dois últimos relatórios' $painel
$btnCor = Novo-Botao 'Apl&icar correções' 'Aplicar correções de energia' $painel
$btnCop = Novo-Botao '&Copiar resultado' 'Copiar o texto do resultado' $painel
$btnFechar = Novo-Botao '&Fechar' 'Fechar' $painel
$form.CancelButton = $btnFechar

[void](Novo-Rotulo 'Texto do resultado (relatório, alertas, discos ou comparação):' 630)
$script:txtRes = New-Object System.Windows.Forms.TextBox
$script:txtRes.Multiline = $true
$script:txtRes.ReadOnly = $true
$script:txtRes.ScrollBars = 'Both'
$script:txtRes.WordWrap = $false
$script:txtRes.Location = New-Object System.Drawing.Point(10, 658)
$script:txtRes.Size = New-Object System.Drawing.Size(755, 232)
$script:txtRes.TabIndex = (Prox-Tab)
$script:txtRes.AccessibleName = 'Texto do resultado'
$form.Controls.Add($script:txtRes)

# ---------- Timers ----------
$script:timerPoll = New-Object System.Windows.Forms.Timer
$script:timerPoll.Interval = 3000
$script:timerPoll.Add_Tick({ if (-not $script:ocupado) { [void](Atualizar-Lista $true) } })

$script:timerReav = New-Object System.Windows.Forms.Timer
$script:timerReav.Interval = 400
$script:timerReav.Add_Tick({
  $script:timerReav.Stop()
  if ($script:ocupado) { return }
  $ev = $script:contMud
  $script:contMud = 0
  $script:houveDif = $false
  [void](Atualizar-Lista $true)
  if ((-not $script:houveDif) -and $ev -ge 2) {
    Add-Log "Mudança rápida de hardware detectada, $ev avisos do Windows, sem diferença na lista. Pode ter sido uma queda e volta rápida de algum dispositivo."
    Bipe 900 100
  }
})

$form.add_MudancaHardware({
  $script:contMud++
  $script:timerReav.Stop()
  $script:timerReav.Start()
})

# ---------- Botões ----------
function Selecionado {
  $i = $script:lstUsb.SelectedIndex
  if ($i -lt 0 -or $i -ge $script:listaAtual.Count) { Msg 'Selecione primeiro um dispositivo na lista de USB.'; return $null }
  return $script:listaAtual[$i]
}

function Rodar-Ocupado($acao) {
  $script:ocupado = $true
  $btnAtu.Enabled = $false
  $form.Cursor = [System.Windows.Forms.Cursors]::WaitCursor
  Bipe 800 120
  $form.Refresh()
  $res = $null
  try { $res = & $acao } finally {
    $form.Cursor = [System.Windows.Forms.Cursors]::Default
    $btnAtu.Enabled = $true
    $script:ocupado = $false
  }
  Bipe 1000 120
  return $res
}

function Executar($nome, $bloco) {
  try { $null = & $bloco } catch {
    Registrar-Erro $nome $_
    $script:ocupado = $false
    $form.Cursor = [System.Windows.Forms.Cursors]::Default
    $btnAtu.Enabled = $true
    Msg "Deu erro em $nome. $($_.Exception.Message). O erro foi gravado em $(Join-Path $script:pasta 'erros.log')."
  }
}

$btnAtu.Add_Click({ Executar 'Atualizar lista' {
  $n = Atualizar-Lista $true
  Msg "Lista atualizada. $n dispositivos USB conectados."
} })

$btnMapa.Add_Click({ Executar 'Mapa de portas USB' {
  $t = Rodar-Ocupado { (Get-MapaPortas) -join "`r`n" }
  Mostrar-Resultado $t
  Msg 'Mapa de portas pronto. O foco foi para o texto do resultado.'
} })

$btnNomD.Add_Click({ Executar 'Nomear dispositivo' {
  $d = Selecionado
  if (-not $d) { return }
  if (-not $d.Chave) { Msg 'Não consegui identificar este dispositivo.'; return }
  $atualNome = ''
  if ($script:apelidos.ContainsKey($d.Chave)) { $atualNome = $script:apelidos[$d.Chave] }
  $r = [Microsoft.VisualBasic.Interaction]::InputBox("Nome para este dispositivo: $($d.Base). Exemplo: meu fone. Deixe vazio para não mudar. Digite um traço para remover o nome.", 'Nomear dispositivo', $atualNome)
  if ($r -eq '-') { $script:apelidos.Remove($d.Chave); Salvar-Config }
  elseif ($r) { $script:apelidos[$d.Chave] = $r; Salvar-Config }
  $script:chaveLista = ''
  [void](Atualizar-Lista $false)
} })

$btnNomP.Add_Click({ Executar 'Nomear porta' {
  $d = Selecionado
  if (-not $d) { return }
  Pedir-NomePorta $d
  $script:chaveLista = ''
  [void](Atualizar-Lista $false)
} })

$btnVig.Add_Click({ Executar 'Vigiar dispositivo' {
  $d = Selecionado
  if (-not $d) { return }
  if ($script:vigiado -and $script:vigiado -eq $d.Chave) {
    $script:vigiado = ''
    $script:vigiadoNome = ''
    Salvar-Config
    Atualizar-StatusVigia
    Add-Log "Parei de vigiar $($d.Nome)."
    Msg "Parei de vigiar $($d.Nome)."
    return
  }
  if (-not $d.Chave) { Msg 'Não consegui identificar este dispositivo.'; return }
  $script:vigiado = $d.Chave
  $script:vigiadoNome = $d.Nome
  $script:vigiadoPres = $true
  $script:quedas = 0
  Salvar-Config
  Atualizar-StatusVigia
  Add-Log "Vigiando $($d.Nome). Se ele sumir, você ouve três bipes e a voz avisa."
  Msg "Vigiando $($d.Nome). Se ele sumir, você ouve três bipes e a voz avisa."
} })

$btnAle.Add_Click({ Executar 'Alertas rápidos' {
  $t = Rodar-Ocupado { $a = @(Get-Alertas); if ($a.Count -eq 0) { 'Nenhum alerta.' } else { (($a | ForEach-Object { "ALERTA: $_" }) -join "`r`n") } }
  Mostrar-Resultado $t
  Msg 'Alertas prontos. O foco foi para o texto do resultado.'
} })

$btnDis.Add_Click({ Executar 'Saúde dos discos' {
  if ((-not (Test-Admin)) -and (-not (Ler-DiscosAdmin))) {
    $r = [System.Windows.Forms.MessageBox]::Show($form, 'Para ler erros de leitura, desgaste e temperatura dos discos o Windows exige permissão de administrador. Vou pedir essa permissão agora: vai abrir uma janela do Windows e você escolhe Sim. Continuar? Se escolher Não, mostro só o que dá sem administrador.', 'Saúde dos discos', 'YesNo')
    if ($r -eq 'Yes') {
      if (-not (Rodar-Elevado 'coletar-discos')) { Msg 'A permissão foi recusada ou falhou. Vou mostrar o que dá sem administrador.' }
    }
  }
  $t = Rodar-Ocupado { (Format-DiscosSaude) -join "`r`n" }
  Mostrar-Resultado $t
  Msg 'Saúde dos discos pronta. O foco foi para o texto do resultado.'
} })

$btnRel.Add_Click({ Executar 'Gerar relatório' {
  Falar 'Gerando o relatório. Pode levar até um minuto.' $true
  $null = Rodar-Ocupado { Get-Relatorio }
  $texto = ($script:r -join "`r`n")
  $arq = Join-Path $script:pastaRel ("Relatorio-PC-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".txt")
  [System.IO.File]::WriteAllText($arq, $texto, (New-Object System.Text.UTF8Encoding($true)))
  Mostrar-Resultado $texto
  Msg "Relatório pronto, com $($script:r.Count) linhas, salvo em $arq. Use o botão Copiar resultado e cole na conversa."
} })

$btnCmp.Add_Click({ Executar 'Comparar relatórios' {
  $t = Rodar-Ocupado { Comparar-Relatorios }
  Mostrar-Resultado $t
  Msg 'Comparação pronta. O foco foi para o texto do resultado.'
} })

$btnCor.Add_Click({ Executar 'Aplicar correções' {
  $t = Rodar-Ocupado { Aplicar-Correcoes }
  Mostrar-Resultado $t
  Msg 'Terminei. O foco foi para o texto do resultado.'
} })

$btnCop.Add_Click({ Executar 'Copiar resultado' {
  if ($script:txtRes.Text.Length -eq 0) {
    Msg 'Ainda não há resultado. Use primeiro um dos botões de relatório, alertas ou discos.'
  } else {
    [System.Windows.Forms.Clipboard]::SetText($script:txtRes.Text)
    Msg 'Resultado copiado. Agora é só colar na conversa.'
  }
} })

$btnFechar.Add_Click({ $form.Close() })

$form.Add_FormClosing({
  $script:timerPoll.Stop()
  $script:timerReav.Stop()
  Salvar-Config
  if ($script:voz) { try { $script:voz.Dispose() } catch { } }
})

$form.Add_Shown({
  Carregar-Config
  try {
    $script:voz = New-Object System.Speech.Synthesis.SpeechSynthesizer
    try {
      $script:voz.SelectVoiceByHints([System.Speech.Synthesis.VoiceGender]::NotSet, [System.Speech.Synthesis.VoiceAge]::NotSet, 0, (New-Object System.Globalization.CultureInfo 'pt-BR'))
    } catch { }
  } catch { $script:voz = $null }
  Init-Controladores
  [void](Atualizar-Lista $false)
  if ($script:vigiado) {
    $ach = @($script:listaAtual | Where-Object { $_.Chave -eq $script:vigiado })
    if ($ach.Count -gt 0) { $script:vigiadoNome = $ach[0].Nome; $script:vigiadoPres = $true } else { $script:vigiadoPres = $false }
    Atualizar-StatusVigia
  }
  Add-Log 'Monitoramento iniciado. Som agudo é dispositivo conectado, som grave é dispositivo removido.'
  $script:timerPoll.Start()
  $script:lstUsb.Focus()
})

[void]$form.ShowDialog()
