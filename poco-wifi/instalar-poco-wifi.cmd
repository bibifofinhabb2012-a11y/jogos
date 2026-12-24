@echo off
rem Poco Wifi: instala o programa nesta conta do Windows. Pode rodar de novo sem estragar nada.
set "POCO_ORIGEM=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$t=[IO.File]::ReadAllText($env:POCO_ORIGEM,[Text.Encoding]::UTF8); if (-not (Test-Path 'D:\')) { Write-Host 'Nao achei o disco D.'; exit 1 }; $d='D:\PocoWifi'; New-Item -ItemType Directory -Force $d | Out-Null; $s=Join-Path $d 'poco.ps1'; [IO.File]::WriteAllText($s,$t.Substring($t.IndexOf('#:'+'PS')),(New-Object Text.UTF8Encoding $true)); & $s -Instalar"
if errorlevel 1 pause
exit /b
#:PS
# Poco Wifi: manda arquivos e instala apps no celular pela rede, usando o adb.
param(
    [switch]$Instalar,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Arquivos
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$Base = 'D:\PocoWifi'
$Adb = "$Base\platform-tools\adb.exe"
$Guardado = "$Base\endereco.txt"
$Repo = 'bibifofinhabb2012-a11y/jogos'
$Cru = "https://raw.githubusercontent.com/$Repo/main"
$Destino = '/sdcard/Download/'

# ---------- Lógica (testada em testar.ps1) ----------

function Ler-Mdns([string]$texto, [string]$tipo) {
    $r = @()
    foreach ($linha in ($texto -split "`n")) {
        if ($linha -match "_adb-tls-$tipo\._tcp\.?\s+(\d{1,3}(?:\.\d{1,3}){3}:\d+)") { $r += $Matches[1] }
    }
    return , @($r | Select-Object -Unique)
}

# Escolhe o aparelho: primeiro um ligado pela rede, senão o que estiver no cabo.
function Escolher-Aparelho([string]$texto) {
    $todos = @()
    foreach ($linha in ($texto -split "`n")) {
        if ($linha -match '^(\S+)\s+device\b' -and $Matches[1] -notlike 'emulator-*') { $todos += $Matches[1] }
    }
    $rede = @($todos | Where-Object { $_ -match ':\d+$' -or $_ -like '*_adb-tls-connect*' })
    if ($rede.Count) { return $rede[0] }
    if ($todos.Count) { return $todos[0] }
    return $null
}

function Ler-Versao([string]$dumpsys) {
    if ($dumpsys -match 'versionCode=(\d+)') { return [int64]$Matches[1] }
    return $null
}

function Ler-Pacote([string]$gradle) {
    if ($gradle -match "applicationId\s*=?\s*['""]([\w\.]+)['""]") { return $Matches[1] }
    return $null
}

function Explicar([string]$saida) {
    if ($saida -match 'INSTALL_FAILED_USER_RESTRICTED') { return 'O celular recusou. Ligue "Instalar via USB" nas opções do desenvolvedor.' }
    if ($saida -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match') { return 'A assinatura é diferente da do app instalado. Desinstale o app no celular (isso apaga os dados dele) e tente de novo.' }
    if ($saida -match 'INSTALL_FAILED_VERSION_DOWNGRADE') { return 'O celular já tem uma versão mais nova que esta.' }
    if ($saida -match 'INSTALL_FAILED_INSUFFICIENT_STORAGE|No space left') { return 'Falta espaço no celular.' }
    if ($saida -match 'offline|not found|no devices|closed') { return 'A conexão com o celular caiu. Confira a depuração por Wi-Fi e tente de novo.' }
    return $saida.Trim()
}

# ---------- adb ----------

function Rodar([string[]]$argumentos) {
    $antes = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $saida = (& $Adb @argumentos 2>&1 | ForEach-Object { "$_" }) -join "`n"
        return [pscustomobject]@{ Ok = ($LASTEXITCODE -eq 0); Texto = $saida }
    }
    finally { $ErrorActionPreference = $antes }
}

function Baixar-Adb {
    if (Test-Path $Adb) { return }
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $zip = Join-Path $Base 'platform-tools.zip'
    Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip -UseBasicParsing
    Expand-Archive $zip -DestinationPath $Base -Force
    Remove-Item $zip
}

function Ligar-Servidor {
    # Sem redirecionar a saída: o servidor do adb herdaria o canal e o PowerShell ficaria esperando.
    $p = Start-Process $Adb 'start-server' -WindowStyle Hidden -PassThru
    [void]$p.WaitForExit(30000)
}

function Achar-Aparelho {
    return Escolher-Aparelho (Rodar @('devices')).Texto
}

function Conectar {
    Baixar-Adb
    Ligar-Servidor
    $a = Achar-Aparelho
    if ($a) { return $a }
    for ($i = 0; $i -lt 6; $i++) {
        $lista = Ler-Mdns (Rodar @('mdns', 'services')).Texto 'connect'
        if (Test-Path $Guardado) { $lista += (Get-Content $Guardado -TotalCount 1) }
        foreach ($end in $lista) {
            [void](Rodar @('connect', $end))
            $a = Achar-Aparelho
            if ($a) {
                if ($a -match ':\d+$') { Set-Content $Guardado $a }
                return $a
            }
        }
        Start-Sleep -Seconds 1
    }
    return $null
}

$SemCelular = "Não achei o celular.`n`nConfira: celular e computador na mesma rede, e Depuração por Wi-Fi ligada nas opções do desenvolvedor. Se for a primeira vez, use o botão Parear."

# ---------- Janelas e avisos ----------

function Avisar([string]$texto, [string]$icone = 'Information') {
    [void][Windows.Forms.MessageBox]::Show($texto, 'Poco Wifi', 'OK', $icone)
}

function Perguntar([string]$texto) {
    return [Microsoft.VisualBasic.Interaction]::InputBox($texto, 'Poco Wifi', '').Trim()
}

function Enviar([string[]]$caminhos) {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $foram = 0
    $falhas = @()
    foreach ($c in $caminhos) {
        $nome = Split-Path $c -Leaf
        if (-not (Test-Path -LiteralPath $c)) { $falhas += "${nome}: o arquivo não existe."; continue }
        $r = Rodar @('-s', $a, 'push', $c, $Destino)
        if ($r.Ok) { $foram++ } else { $falhas += "${nome}: $(Explicar $r.Texto)" }
    }
    $t = "Enviados: $foram de $($caminhos.Count). Estão na pasta Download do celular."
    if ($falhas.Count) { Avisar ($t + "`n`n" + ($falhas -join "`n")) 'Warning' } else { Avisar $t }
}

function Instalar-Arquivo([string]$aparelho, [string]$apk) {
    $r = Rodar @('-s', $aparelho, 'install', '-r', $apk)
    if ($r.Ok -and $r.Texto -match 'Success') { return $null }
    return (Explicar $r.Texto)
}

# Apps do repositório: cada downloads/<nome>.json com o pacote lido do build.gradle do app.
function Listar-Apps {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $itens = Invoke-RestMethod "https://api.github.com/repos/$Repo/contents/downloads?ref=main" -Headers @{ 'User-Agent' = 'poco-wifi' }
    foreach ($i in $itens) {
        if ($i.name -notlike '*.json') { continue }
        $nome = $i.name -replace '\.json$', ''
        try {
            $info = Invoke-RestMethod "$Cru/downloads/$($i.name)"
            $pacote = Ler-Pacote (Invoke-RestMethod "$Cru/$nome/app/build.gradle")
        }
        catch { continue }
        if ($pacote -and $info.versionCode) { [pscustomobject]@{ Nome = $nome; Pacote = $pacote; Info = $info } }
    }
}

function Baixar-E-Instalar([string]$aparelho, $app) {
    $apk = Join-Path $Base "$($app.Nome).apk"
    try {
        $url = if ($app.Info.apk) { $app.Info.apk } else { "$Cru/downloads/$($app.Nome).apk?v=$($app.Info.versionCode)" }
        Invoke-WebRequest $url -OutFile $apk -UseBasicParsing
        if ($app.Info.sha256 -and (Get-FileHash $apk -Algorithm SHA256).Hash -ne $app.Info.sha256) { return 'O download veio corrompido. Tente de novo.' }
        return (Instalar-Arquivo $aparelho $apk)
    }
    catch { return $_.Exception.Message }
    finally { Remove-Item $apk -ErrorAction SilentlyContinue }
}

function Versao-No-Celular([string]$aparelho, [string]$pacote) {
    return Ler-Versao (Rodar @('-s', $aparelho, 'shell', 'dumpsys', 'package', $pacote)).Texto
}

function Atualizar-Apps {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $linhas = @()
    $falhou = $false
    $apps = @(Listar-Apps)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps no GitHub.' 'Warning'; return }
    foreach ($app in $apps) {
        [Windows.Forms.Application]::DoEvents()
        $atual = Versao-No-Celular $a $app.Pacote
        if ($null -eq $atual -or $atual -ge [int64]$app.Info.versionCode) { continue }
        $erro = Baixar-E-Instalar $a $app
        if ($erro) { $linhas += "$($app.Nome): $erro"; $falhou = $true }
        else { $linhas += "$($app.Nome): atualizado para $($app.Info.versionName)." }
    }
    if (-not $linhas.Count) { Avisar 'Os apps instalados já estão em dia.' }
    elseif ($falhou) { Avisar ($linhas -join "`n") 'Warning' }
    else { Avisar ($linhas -join "`n") }
}

function Instalar-Do-Repo {
    $a = Conectar
    if (-not $a) { Avisar $SemCelular 'Warning'; return }
    $apps = @(Listar-Apps)
    if (-not $apps.Count) { Avisar 'Não consegui ler a lista de apps no GitHub.' 'Warning'; return }
    $j = Nova-Janela 'Escolha o app'
    $lista = New-Object Windows.Forms.ListBox
    $lista.AccessibleName = 'Apps'
    $lista.Width = 420
    $lista.Height = 260
    foreach ($app in $apps) { [void]$lista.Items.Add("$($app.Nome), versão $($app.Info.versionName)") }
    $lista.SelectedIndex = 0
    $ok = Novo-Botao 'Instalar'
    $ok.DialogResult = 'OK'
    $j.AcceptButton = $ok
    $j.Controls[0].Controls.AddRange(@($lista, $ok))
    if ($j.ShowDialog() -ne 'OK') { return }
    $app = $apps[$lista.SelectedIndex]
    $erro = Baixar-E-Instalar $a $app
    if ($erro) { Avisar "$($app.Nome): $erro" 'Warning' } else { Avisar "$($app.Nome) instalado." }
}

function Parear {
    Baixar-Adb
    Ligar-Servidor
    Avisar "No celular: opções do desenvolvedor, Depuração por Wi-Fi, Parear com código.`n`nDeixe essa tela aberta e depois aperte OK aqui."
    $enderecos = Ler-Mdns (Rodar @('mdns', 'services')).Texto 'pairing'
    $end = if ($enderecos.Count -eq 1) { $enderecos[0] } else { Perguntar 'Digite o endereço IP e a porta que aparecem na tela de pareamento. Exemplo: 192.168.0.10:37123' }
    if (-not $end) { return }
    $codigo = Perguntar 'Digite o código de pareamento de 6 números.'
    if (-not $codigo) { return }
    $r = Rodar @('pair', $end, $codigo)
    if ($r.Texto -notmatch 'Successfully paired') { Avisar "Não pareou. $($r.Texto)" 'Warning'; return }
    if (Conectar) { Avisar 'Pareado e conectado.' }
    else { Avisar 'Pareado, mas ainda não conectou. Volte uma tela no celular, confira se a depuração por Wi-Fi está ligada e tente Atualizar.' 'Warning' }
}

function Escolher-Arquivos([string]$titulo, [string]$filtro) {
    $d = New-Object Windows.Forms.OpenFileDialog
    $d.Title = $titulo
    $d.Filter = $filtro
    $d.Multiselect = $true
    if ($d.ShowDialog() -eq 'OK') { return $d.FileNames }
    return @()
}

function Cores {
    if ([Windows.Forms.SystemInformation]::HighContrast) { return $null }
    $claro = (Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize' -ErrorAction SilentlyContinue).AppsUseLightTheme
    if ($claro -eq 0) { return @{ Fundo = '#14171F'; Botao = '#2B5CE6'; Letra = '#FFFFFF'; Texto = '#F1F3F8' } }
    return @{ Fundo = '#F4F6FB'; Botao = '#1E4BC7'; Letra = '#FFFFFF'; Texto = '#14171F' }
}

function Novo-Botao([string]$texto) {
    $b = New-Object Windows.Forms.Button
    $b.Text = $texto
    $b.Width = 420
    $b.Height = 52
    $b.Margin = '0,0,0,10'
    $c = Cores
    if ($c) {
        $b.FlatStyle = 'Flat'
        $b.FlatAppearance.BorderSize = 0
        $b.BackColor = [Drawing.ColorTranslator]::FromHtml($c.Botao)
        $b.ForeColor = [Drawing.ColorTranslator]::FromHtml($c.Letra)
    }
    return $b
}

function Nova-Janela([string]$titulo) {
    $j = New-Object Windows.Forms.Form
    $j.Text = $titulo
    $j.StartPosition = 'CenterScreen'
    $j.FormBorderStyle = 'FixedDialog'
    $j.MaximizeBox = $false
    $j.AutoSize = $true
    $j.AutoSizeMode = 'GrowAndShrink'
    $j.Font = New-Object Drawing.Font('Segoe UI', 12)
    $j.KeyPreview = $true
    $j.Add_KeyDown({ if ($_.KeyCode -eq 'Escape') { $this.Close() } })
    $c = Cores
    if ($c) {
        $j.BackColor = [Drawing.ColorTranslator]::FromHtml($c.Fundo)
        $j.ForeColor = [Drawing.ColorTranslator]::FromHtml($c.Texto)
    }
    $p = New-Object Windows.Forms.FlowLayoutPanel
    $p.FlowDirection = 'TopDown'
    $p.WrapContents = $false
    $p.AutoSize = $true
    $p.Padding = '20,20,20,10'
    $j.Controls.Add($p)
    return $j
}

# Todo botão passa por aqui: som de começo, trava a janela e explica o erro.
function Fazer($janela, [scriptblock]$acao) {
    $janela.Enabled = $false
    [Media.SystemSounds]::Asterisk.Play()
    try { & $acao }
    catch { Avisar "Deu erro: $($_.Exception.Message)" 'Error' }
    finally { $janela.Enabled = $true; $janela.Activate() }
}

function Criar-Atalho([string]$onde, [string]$argumentos) {
    $s = (New-Object -ComObject WScript.Shell).CreateShortcut($onde)
    $s.TargetPath = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
    $s.Arguments = $argumentos
    $s.WorkingDirectory = $Base
    $s.WindowStyle = 7
    $s.Save()
}

if ($env:POCO_TESTE) { return }

Add-Type -AssemblyName System.Windows.Forms, System.Drawing, Microsoft.VisualBasic
[Windows.Forms.Application]::EnableVisualStyles()

try {
    if ($Instalar) {
        $chamada = "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$PSCommandPath`""
        Criar-Atalho (Join-Path ([Environment]::GetFolderPath('Desktop')) 'Poco Wifi.lnk') $chamada
        Criar-Atalho (Join-Path ([Environment]::GetFolderPath('SendTo')) 'Poco Wifi.lnk') $chamada
        Baixar-Adb
        # Versão antiga ficava no disco C: encerra o adb de lá e apaga.
        $velha = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'PocoWifi'
        if (Test-Path $velha) {
            Ligar-Servidor
            [void](Rodar @('kill-server'))
            Remove-Item $velha -Recurse -Force -ErrorAction SilentlyContinue
        }
        Avisar "Instalado no disco D.`n`nAtalho Poco Wifi na área de trabalho. Para mandar um arquivo: selecione, abra o menu de contexto, Enviar para, Poco Wifi.`n`nNa primeira vez, use o botão Parear."
    }
    if ($Arquivos) { Enviar $Arquivos; return }

    $j = Nova-Janela 'Poco Wifi'
    $botoes = @(
        @('&Enviar arquivos para o celular', { $f = @(Escolher-Arquivos 'Arquivos para enviar' 'Todos os arquivos|*.*'); if ($f.Count) { Enviar $f } }),
        @('&Atualizar meus apps', { Atualizar-Apps }),
        @('&Instalar um app do repositório', { Instalar-Do-Repo }),
        @('Instalar um APK do &computador', {
                $f = @(Escolher-Arquivos 'APK para instalar' 'Aplicativo Android|*.apk')
                if (-not $f.Count) { return }
                $a = Conectar
                if (-not $a) { Avisar $SemCelular 'Warning'; return }
                $linhas = foreach ($apk in $f) { $e = Instalar-Arquivo $a $apk; "$(Split-Path $apk -Leaf): $(if ($e) { $e } else { 'instalado.' })" }
                Avisar ($linhas -join "`n")
            }),
        @('&Parear o celular', { Parear })
    )
    foreach ($par in $botoes) {
        $b = Novo-Botao $par[0]
        $b.Tag = $par[1]
        $b.Add_Click({ Fazer $this.FindForm() $this.Tag })
        $j.Controls[0].Controls.Add($b)
    }
    [void]$j.ShowDialog()
}
catch {
    [void][Windows.Forms.MessageBox]::Show("Deu erro: $($_.Exception.Message)", 'Poco Wifi', 'OK', 'Error')
    exit 1
}
