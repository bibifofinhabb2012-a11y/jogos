@echo off
rem Andrew: instala o programa em D:\Andrew e o atalho Ctrl+Alt+R. Pode rodar de novo sem estragar nada.
set "AN_ORIGEM=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$t=[IO.File]::ReadAllText($env:AN_ORIGEM,[Text.Encoding]::UTF8); $d='D:\Andrew'; New-Item -ItemType Directory -Force $d | Out-Null; $s=Join-Path $d 'andrew.ps1'; [IO.File]::WriteAllText($s,$t.Substring($t.IndexOf('#:'+'PS')),(New-Object Text.UTF8Encoding $true)); & $s -Instalar"
exit /b
#:PS
param([switch]$Instalar, [string]$Tarefa)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
$Pasta = $PSScriptRoot
$Tarefas = "$Pasta\tarefas"; $Movimentos = "$Pasta\movimentos"
Add-Type -AssemblyName System.Drawing, Microsoft.VisualBasic
$voz = New-Object -ComObject SAPI.SpVoice
$utf8 = New-Object Text.UTF8Encoding $true
$UrlCmd = 'https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/friendly-tesla-cr3340/andrew/andrew.cmd'
$UrlNvda = 'https://download.nvaccess.org/releases/2025.1/nvda_2025.1_controllerClient.zip'
$HashNvda = '0e25f6ba9f10db4e5538aa4e731a4c7016cbf26c428ea9bfa10e0f5564feb0d0'
$Dll = "$Pasta\nvdaControllerClient.dll"
$Favoritos = "$Pasta\favoritos"; $Historico = "$Pasta\historico"; $ArqAjustes = "$Pasta\ajustes.json"

$aj = @{ aviso = '30 segundos'; voz = 'Voz do Windows'; velocidade = 0; volume = 100; resultado = 'Bloco de Notas e área de transferência'; lerFim = $false; limite = 0 }
if (Test-Path $ArqAjustes) {
    try { $lido = Get-Content $ArqAjustes -Raw -Encoding UTF8 | ConvertFrom-Json; foreach ($k in @($aj.Keys)) { if ($null -ne $lido.$k) { $aj[$k] = $lido.$k } } } catch { }
}

$script:nvda = $false
function Ligar-Nvda {
    if (-not (Test-Path $Dll)) { return $false }
    if (-not ('RcNvda' -as [type])) {
        Add-Type -TypeDefinition ('using System.Runtime.InteropServices; public static class RcNvda { ' +
            '[DllImport(@"' + $Dll + '")] public static extern int nvdaController_testIfRunning(); ' +
            '[DllImport(@"' + $Dll + '", CharSet = CharSet.Unicode)] public static extern int nvdaController_speakText(string t); }')
    }
    [RcNvda]::nvdaController_testIfRunning() -eq 0
}
# Fala pela voz escolhida; sem NVDA aberto, cai na voz do Windows. Em "Só bipes" toca um bipe.
function Falar($t) {
    try {
        if ($aj.voz -eq 'Só bipes') { [Console]::Beep(880, 200); return }
        if ($aj.voz -eq 'Voz do NVDA' -and (Ligar-Nvda)) { [void][RcNvda]::nvdaController_speakText("$t"); return }
        $voz.Rate = [int]$aj.velocidade; $voz.Volume = [int]$aj.volume
        [void]$voz.Speak("$t", 1)
    } catch { }
}
# "45 segundos", "7 minutos", "10 min" ou "desligado" viram segundos; 0 não avisa.
function Segundos($texto) {
    if ("$texto" -notmatch '(\d+)') { return 0 }
    $n = [int]$Matches[1]
    if ("$texto" -match 'min') { $n * 60 } else { $n }
}
# O que o comando parece fazer. É só um alerta: não pega tudo.
function Alertas($c) {
    $regras = @(
        @('apaga arquivos', '(?i)Remove-Item|Clear-Content|Format-Volume|\b(rm|del|rmdir|rd|erase)\s|/MIR\b|/PURGE\b'),
        @('move arquivos', '(?i)\bMove-Item|/MOVE?\b|\b(mv|move)\s'),
        @('instala ou desinstala', '(?i)\b(winget|choco|scoop|pip|npm)\s+(un)?install|msiexec|\b(Un)?Install-'),
        @('baixa da internet', '(?i)\b(curl|wget|iwr|irm)(\.exe)?\s|Invoke-WebRequest|Invoke-RestMethod|DownloadFile|DownloadString|Start-BitsTransfer'),
        @('roda código montado na hora', '(?i)\biex\b|Invoke-Expression|-EncodedCommand'),
        @('desliga ou reinicia o PC', '(?i)Stop-Computer|Restart-Computer|\bshutdown(\.exe)?\s'),
        @('mexe no registro ou nas variáveis do Windows', '(?i)Set-ItemProperty|\breg(\.exe)?\s+(add|delete|import)|SetEnvironmentVariable|\bsetx\s')
    )
    @($regras | Where-Object { $c -match $_[1] } | ForEach-Object { $_[0] })
}
function Perguntar($t) {
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    [Windows.Forms.MessageBox]::Show($dono, $t, 'Andrew', 'YesNo', 'Question', 'Button2') -eq 'Yes'
}
function Avisar($t) {
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    [void][Windows.Forms.MessageBox]::Show($dono, $t, 'Andrew')
}
function Janela($titulo, $largura, $altura) {
    New-Object Windows.Forms.Form -Property @{ Text = $titulo; ClientSize = New-Object Drawing.Size($largura, $altura); StartPosition = 'CenterScreen'; TopMost = $true; FormBorderStyle = 'FixedDialog'; MaximizeBox = $false; Font = New-Object Drawing.Font('Segoe UI', 11) }
}
# O rótulo vem antes do controle na ordem de tabulação, que é como o leitor de tela dá o nome a ele.
function Por($janela, $controle, $x, $y, $l, $a) {
    $controle.SetBounds($x, $y, $l, $a); $controle.TabIndex = $janela.Controls.Count; $janela.Controls.Add($controle); $controle
}
function Rotulo($janela, $texto, $y) { [void](Por $janela (New-Object Windows.Forms.Label -Property @{ Text = $texto }) 12 $y 560 24) }
function Botao($janela, $texto, $x, $y, $l, $acao) {
    $b = Por $janela (New-Object Windows.Forms.Button -Property @{ Text = $texto }) $x $y $l 34
    if ($acao) { $b.Add_Click($acao) }
    $b
}
function Caixa($janela, $rotulo, $itens, $valor, $y, [switch]$Livre) {
    Rotulo $janela $rotulo $y
    $c = New-Object Windows.Forms.ComboBox
    if (-not $Livre) { $c.DropDownStyle = 'DropDownList' }
    [void]$c.Items.AddRange($itens)
    if ($Livre) { $c.Text = $valor } else { $c.SelectedIndex = [Math]::Max(0, [array]::IndexOf($itens, $valor)) }
    Por $janela $c 12 ($y + 24) 560 30
}
function Numero($janela, $rotulo, $min, $max, $valor, $y) {
    Rotulo $janela $rotulo $y
    $n = New-Object Windows.Forms.NumericUpDown -Property @{ Minimum = $min; Maximum = $max; AccessibleName = $rotulo }
    $n.Value = [Math]::Min($max, [Math]::Max($min, [int]$valor))
    Por $janela $n 12 ($y + 24) 120 30
}

function Atualizar-Andrew {
    if (-not (Perguntar 'Baixar a versão nova do Andrew, do seu repositório no GitHub, e instalar?')) { return }
    $f = "$env:TEMP\andrew.cmd"
    & curl.exe -fsSL -o $f $UrlCmd
    if ($LASTEXITCODE) { Avisar 'Não consegui baixar. Confira a internet.'; return }
    & $f
}

function Ajustes {
    $j = Janela 'Ajustes do Andrew' 584 520
    $aviso = Caixa $j 'Avisar que ainda está trabalhando a cada (pode digitar, por exemplo 45 segundos ou 7 minutos)' @('15 segundos', '30 segundos', '60 segundos', '5 minutos', '10 minutos', '15 minutos', 'desligado') $aj.aviso 8 -Livre
    $tipoVoz = Caixa $j 'Voz' @('Voz do Windows', 'Voz do NVDA', 'Só bipes') $aj.voz 68
    $vel = Numero $j 'Velocidade da voz do Windows, de menos 10 a 10' -10 10 $aj.velocidade 128
    $vol = Numero $j 'Volume da voz do Windows, de 0 a 100' 0 100 $aj.volume 188
    $res = Caixa $j 'Onde vai o resultado' @('Bloco de Notas e área de transferência', 'Só área de transferência', 'Só Bloco de Notas') $aj.resultado 248
    $fim = Por $j (New-Object Windows.Forms.CheckBox -Property @{ Text = 'Falar as últimas linhas do resultado ao terminar'; Checked = [bool]$aj.lerFim }) 12 310 560 28
    $lim = Numero $j 'Perguntar se continua depois de quantos minutos (0 nunca pergunta)' 0 1440 $aj.limite 346
    $guardar = {
        $aj.aviso = $aviso.Text; $aj.voz = $tipoVoz.Text; $aj.velocidade = [int]$vel.Value; $aj.volume = [int]$vol.Value
        $aj.resultado = $res.Text; $aj.lerFim = $fim.Checked; $aj.limite = [int]$lim.Value
    }
    [void](Botao $j 'Testar a voz' 12 420 180 { . $guardar; Falar 'Esta é a voz dos avisos. Ainda trabalhando, 5 minutos.' })
    [void](Botao $j 'Atualizar o Andrew' 200 420 180 { Atualizar-Andrew })
    $ok = Botao $j 'Salvar' 12 470 180 $null; $ok.DialogResult = 'OK'; $j.AcceptButton = $ok
    $nao = Botao $j 'Cancelar' 200 470 180 $null; $nao.DialogResult = 'Cancel'; $j.CancelButton = $nao
    $antes = $aj.Clone()
    if ($j.ShowDialog() -eq 'OK') { . $guardar; [IO.File]::WriteAllText($ArqAjustes, ($aj | ConvertTo-Json), $utf8) }
    else { foreach ($k in @($antes.Keys)) { $aj[$k] = $antes[$k] } }
    $j.Dispose()
}

# Devolve o texto do favorito escolhido, ou nada.
function Escolher-Favorito {
    $j = Janela 'Favoritos' 584 340
    Rotulo $j 'Comandos salvos' 8
    $lista = Por $j (New-Object Windows.Forms.ListBox) 12 34 560 240
    foreach ($f in @(Get-ChildItem $Favoritos -Filter *.ps1 | Sort-Object Name)) { [void]$lista.Items.Add($f.BaseName) }
    if ($lista.Items.Count) { $lista.SelectedIndex = 0 }
    $usar = Botao $j 'Usar' 12 290 180 $null; $usar.DialogResult = 'OK'; $j.AcceptButton = $usar
    [void](Botao $j 'Apagar' 200 290 180 {
        $nome = $lista.SelectedItem
        if ($nome -and (Perguntar "Apagar o favorito $nome?")) { Remove-Item -LiteralPath "$Favoritos\$nome.ps1"; $lista.Items.Remove($nome) }
    })
    $volta = Botao $j 'Voltar' 388 290 180 $null; $volta.DialogResult = 'Cancel'; $j.CancelButton = $volta
    $r = $j.ShowDialog(); $nome = $lista.SelectedItem; $j.Dispose()
    if ($r -eq 'OK' -and $nome) { "$(Get-Content -LiteralPath "$Favoritos\$nome.ps1" -Raw -Encoding UTF8)".Trim() }
}

# ---------- Tarefas: cada comando roda num processo separado, a janela nunca espera ----------
# O envoltório guarda tudo o que o comando mostra, inclusive o que ele mandaria para a área de transferência.
$Envoltorio = @'
$ProgressPreference = 'SilentlyContinue'
$script:saida = "$PSScriptRoot\saida.txt"
function Set-Clipboard { param([Parameter(ValueFromPipeline)]$Value) process { "$Value" | Out-File $script:saida -Append -Encoding utf8 } }
function clip { $input | Out-File $script:saida -Append -Encoding utf8 }
# O winget escreve em UTF-8; sem isto os acentos chegam quebrados.
if ((Get-Content "$PSScriptRoot\comando.ps1" -Raw) -match '\bwinget\b') { [Console]::OutputEncoding = [Text.Encoding]::UTF8 }
$Error.Clear()
try { & "$PSScriptRoot\comando.ps1" *>&1 | Out-File $script:saida -Append -Encoding utf8 -Width 300 }
catch { "ERRO: $($_.Exception.Message)" | Out-File $script:saida -Append -Encoding utf8 }
if ($Error.Count -or $LASTEXITCODE -ge 8) { Set-Content "$PSScriptRoot\erro.txt" 'sim' }
$(if ($Error.Count) { "`r`nErros: $($Error.Count)"; $Error | ForEach-Object { "$_" } }) | Out-File $script:saida -Append -Encoding utf8
'@

function Argumentos($extra) { "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Pasta\andrew.ps1`" $extra" }

function Nova-Tarefa($nome, $comando, [switch]$Admin, $Depois = 'Não fazer nada') {
    $dir = "$Tarefas\$(Get-Date -Format 'yyyy-MM-dd_HH-mm-ss_fff')"
    New-Item -ItemType Directory -Force $dir | Out-Null
    [IO.File]::WriteAllText("$dir\comando.ps1", $comando, $utf8)
    [IO.File]::WriteAllText("$dir\envoltorio.ps1", $Envoltorio, $utf8)
    [IO.File]::WriteAllText("$dir\info.json", (@{ nome = $nome; admin = [bool]$Admin; depois = $Depois } | ConvertTo-Json), $utf8)
    $v = Start-Process powershell.exe (Argumentos "-Tarefa `"$dir`"") -WindowStyle Hidden -PassThru
    Set-Content "$dir\vigia.txt" $v.Id
    Falar "Começando: $nome"
    # Guarda só as 50 tarefas terminadas mais novas.
    Get-ChildItem $Tarefas -Directory | Sort-Object Name -Descending | Select-Object -Skip 50 |
        Where-Object { Test-Path "$($_.FullName)\resultado.txt" } | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
}

function Listar-Tarefas {
    foreach ($d in @(Get-ChildItem $Tarefas -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 20)) {
        $info = Get-Content "$($d.FullName)\info.json" -Raw -Encoding UTF8 | ConvertFrom-Json
        $vigia = "$(Get-Content "$($d.FullName)\vigia.txt" -ErrorAction SilentlyContinue)"
        $vivo = $vigia -and (Get-Process -Id ([int]$vigia) -ErrorAction SilentlyContinue | Where-Object ProcessName -eq 'powershell')
        $estado = if (Test-Path "$($d.FullName)\resultado.txt") { if (Test-Path "$($d.FullName)\erro.txt") { 'Com erro' } else { 'Terminou' } }
            elseif ($vivo) { "Rodando há $([int]((Get-Date) - $d.CreationTime).TotalMinutes) minutos" } else { 'Interrompida' }
        [pscustomobject]@{ dir = $d.FullName; vigia = $vigia; rodando = ($estado -like 'Rodando*'); texto = "$($info.nome). $estado" }
    }
}

# Roda escondido, um por tarefa: fala o andamento, entrega o resultado e faz o que foi pedido para o fim.
function Vigiar($dir) {
    $info = Get-Content "$dir\info.json" -Raw -Encoding UTF8 | ConvertFrom-Json
    $como = @{ FilePath = 'powershell.exe'; ArgumentList = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -STA -File `"$dir\envoltorio.ps1`""; WindowStyle = 'Hidden'; PassThru = $true }
    if ($info.admin) { $como.Verb = 'RunAs' }
    $p = Start-Process @como
    $inicio = Get-Date; $cada = Segundos $aj.aviso; $proximo = $cada
    $limite = [int]$aj.limite * 60; $teto = $limite; $parado = $false
    while (-not $p.WaitForExit(1000)) {
        $s = [int]((Get-Date) - $inicio).TotalSeconds
        if ($cada -and $s -ge $proximo) {
            $t = if ($s -lt 120) { "$s segundos" } else { "$([int][math]::Floor($s / 60)) minutos" }
            Falar "$($info.nome): ainda trabalhando, $t"
            $proximo += $cada
        }
        if ($limite -and $s -ge $teto) {
            if (Perguntar "$($info.nome) já passou de $([int][math]::Floor($s / 60)) minutos. Continuar esperando? Escolher Não para a tarefa.") { $teto = [int]((Get-Date) - $inicio).TotalSeconds + $limite }
            elseif (-not $p.HasExited) {
                & taskkill.exe /T /F /PID $p.Id | Out-Null
                if ($LASTEXITCODE) { Avisar 'Não consegui parar. Comando de administrador só para pelo Gerenciador de Tarefas.'; $limite = 0 } else { $parado = $true }
            }
        }
    }
    $texto = "$(Get-Content "$dir\saida.txt" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)".Trim()
    if (-not $texto) { $texto = 'Terminou sem mostrar nada e sem erro.' }
    if ($parado) { $texto = "Parado por você antes de terminar.`r`n$texto"; Set-Content "$dir\erro.txt" 'sim' }
    $deuErro = Test-Path "$dir\erro.txt"
    $comando = Get-Content "$dir\comando.ps1" -Raw -Encoding UTF8
    if ($deuErro) { $texto = "$texto`r`n`r`nComando que rodou:`r`n$comando" }
    [IO.File]::WriteAllText("$dir\resultado.txt", $texto, $utf8)
    [IO.File]::WriteAllText("$Pasta\resultado.txt", $texto, $utf8)
    [IO.File]::WriteAllText("$Historico\$(Split-Path $dir -Leaf).txt", "$($info.nome)`r`n`r`n$texto`r`n`r`nComando:`r`n$comando", $utf8)
    Get-ChildItem $Historico -Filter *.txt | Sort-Object Name -Descending | Select-Object -Skip 50 | Remove-Item
    $copiar = $aj.resultado -ne 'Só Bloco de Notas'
    if ($copiar) { [Windows.Forms.Clipboard]::SetText($texto) }
    if ($aj.resultado -ne 'Só área de transferência') { Start-Process notepad.exe "`"$dir\resultado.txt`"" }
    $fala = "$($info.nome): $(if ($deuErro) { 'terminou com erro.' } else { 'terminou.' })"
    if ($copiar) { $fala += ' O resultado está copiado.' }
    if ($aj.lerFim) { $fala += ' Fim do resultado: ' + ((@($texto -split '\r?\n' | Where-Object { $_.Trim() }) | Select-Object -Last 3) -join '. ') }
    Falar $fala
    $outras = @(Listar-Tarefas | Where-Object rodando).Count
    $aviso = if ($outras) { " Atenção: ainda tem tarefa rodando, $outras no total." } else { '' }
    if ($info.depois -eq 'Suspender o PC') {
        Start-Sleep 8
        if (Perguntar "Suspender o PC agora?$aviso") { [void][Windows.Forms.Application]::SetSuspendState('Suspend', $false, $false) }
    }
    elseif ($info.depois -eq 'Desligar o PC') {
        if (-not $outras -or (Perguntar "Desligar o PC em dois minutos?$aviso")) {
            & shutdown.exe /s /t 120
            Falar 'O PC desliga em dois minutos.'
            if (Perguntar 'O PC desliga em dois minutos. Cancelar o desligamento?') { & shutdown.exe /a; Falar 'Desligamento cancelado' }
        }
    }
    [void]$voz.WaitUntilDone(30000)
}

function Janela-Tarefas {
    $j = Janela 'Tarefas do Andrew' 584 340
    Rotulo $j 'Tarefas, a mais nova primeiro' 8
    $lista = Por $j (New-Object Windows.Forms.ListBox) 12 34 560 240
    $itens = @{ t = @() }
    $encher = {
        $itens.t = @(Listar-Tarefas); $lista.Items.Clear()
        foreach ($t in $itens.t) { [void]$lista.Items.Add($t.texto) }
        if ($lista.Items.Count) { $lista.SelectedIndex = 0 }
    }
    $ver = Botao $j 'Ver resultado' 12 290 135 {
        if ($lista.SelectedIndex -lt 0) { return }
        $t = $itens.t[$lista.SelectedIndex]
        $arq = if (Test-Path "$($t.dir)\resultado.txt") { "$($t.dir)\resultado.txt" } else { "$($t.dir)\saida.txt" }
        if (Test-Path $arq) { Start-Process notepad.exe "`"$arq`"" } else { Avisar 'Ainda não há nada escrito.' }
    }
    $j.AcceptButton = $ver
    [void](Botao $j 'Parar' 154 290 135 {
        if ($lista.SelectedIndex -lt 0) { return }
        $t = $itens.t[$lista.SelectedIndex]
        if (-not $t.rodando) { Avisar 'Essa tarefa não está rodando.'; return }
        if (Perguntar 'Parar essa tarefa?') {
            $antes = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            & taskkill.exe /T /F /PID $t.vigia | Out-Null
            $ErrorActionPreference = $antes
            Falar 'Parada'; & $encher
        }
    })
    [void](Botao $j 'Atualizar lista' 296 290 135 { & $encher })
    $volta = Botao $j 'Voltar' 438 290 134 $null; $volta.DialogResult = 'Cancel'; $j.CancelButton = $volta
    $j.Add_Shown({ & $encher; $j.Activate() })
    [void]$j.ShowDialog(); $j.Dispose()
}
# ---------- Funções prontas: viram comandos, então também não travam a janela ----------
function Aspas($t) { "'" + ($t -replace "'", "''") + "'" }

$Medidas = @'
function Gb($b) { if ($b -ge 1GB) { "$([math]::Round($b / 1GB, 1)) GB" } else { "$([math]::Round($b / 1MB)) MB" } }
function Tamanho($p) { [long](Get-ChildItem -LiteralPath $p -Recurse -File -Force -ErrorAction Ignore | Measure-Object Length -Sum).Sum }
function Maiores($raiz, $quantas) {
    if (-not (Test-Path -LiteralPath $raiz)) { return }
    ""; "Maiores pastas em ${raiz}:"
    Get-ChildItem -LiteralPath $raiz -Directory -Force -ErrorAction Ignore | Where-Object { -not ($_.Attributes -band [IO.FileAttributes]::ReparsePoint) } |
        ForEach-Object { [pscustomobject]@{ n = $_.Name; t = Tamanho $_.FullName } } | Sort-Object t -Descending | Select-Object -First $quantas |
        ForEach-Object { "$($_.n): $(Gb $_.t)" }
}
'@

$CmdEspaco = @'
foreach ($d in Get-CimInstance Win32_LogicalDisk -Filter 'DriveType=3') { "Disco $($d.DeviceID) livre $(Gb $d.FreeSpace) de $(Gb $d.Size)" }
Maiores $env:USERPROFILE 10
Maiores $env:LOCALAPPDATA 8
Maiores $env:APPDATA 8
Maiores 'C:\' 8
Maiores 'D:\' 10
'@

$CmdVerLimpeza = @'
$ontem = (Get-Date).AddDays(-1)
$t = [long](Get-ChildItem $env:TEMP -Recurse -File -Force -ErrorAction Ignore | Where-Object LastWriteTime -lt $ontem | Measure-Object Length -Sum).Sum
"Temporários com mais de um dia: $(Gb $t)"
$lixo = @((New-Object -ComObject Shell.Application).Namespace(10).Items())
"Lixeira: $($lixo.Count) itens, $(Gb ([long]($lixo | Measure-Object Size -Sum).Sum))"
"Para apagar, use o botão Limpar agora."
'@

# rmdir do cmd não segue atalho de pasta; o Remove-Item do PowerShell antigo pode seguir e apagar o destino.
$CmdLimpar = @'
$ontem = (Get-Date).AddDays(-1); $n = 0
foreach ($i in @(Get-ChildItem $env:TEMP -Force -ErrorAction Ignore | Where-Object LastWriteTime -lt $ontem)) {
    if ($i.PSIsContainer) { cmd.exe /c rmdir /s /q "$($i.FullName)" 2>$null } else { Remove-Item -LiteralPath $i.FullName -Force -ErrorAction Ignore }
    if (-not (Test-Path -LiteralPath $i.FullName)) { $n++ }
}
"Temporários apagados: $n. Os que estavam em uso ficaram."
try { Clear-RecycleBin -Force -ErrorAction Stop; 'Lixeira esvaziada.' } catch { 'A lixeira já estava vazia ou não deixou esvaziar.'; $Error.Clear() }
$global:LASTEXITCODE = 0
'@

$CmdPesado = @'
$so = Get-CimInstance Win32_OperatingSystem
"Memória livre: $(Gb ($so.FreePhysicalMemory * 1KB)) de $(Gb ($so.TotalVisibleMemorySize * 1KB))"
""; "Quem mais usa memória agora:"
Get-Process | Group-Object ProcessName | ForEach-Object { [pscustomobject]@{ n = $_.Name; m = ($_.Group | Measure-Object WorkingSet64 -Sum).Sum } } |
    Sort-Object m -Descending | Select-Object -First 15 | ForEach-Object { "$($_.n): $(Gb $_.m)" }
""; "Abre junto com o Windows:"
Get-CimInstance Win32_StartupCommand | Sort-Object Name | ForEach-Object { $_.Name }
'@

$CmdDownloads = @'
$d = (New-Object -ComObject Shell.Application).Namespace('shell:Downloads').Self.Path
$todos = @(Get-ChildItem -LiteralPath $d -File -Force -ErrorAction Ignore | Where-Object Name -ne 'desktop.ini')
"Pasta $d, $($todos.Count) arquivos soltos, $(Gb ([long]($todos | Measure-Object Length -Sum).Sum))"
""; "Os maiores:"
$todos | Sort-Object Length -Descending | Select-Object -First 15 | ForEach-Object { "$($_.Name): $(Gb $_.Length)" }
$velhos = @($todos | Where-Object LastWriteTime -lt (Get-Date).AddDays(-90))
""; "Parados há mais de 90 dias: $($velhos.Count), $(Gb ([long]($velhos | Measure-Object Length -Sum).Sum))"
$velhos | Sort-Object LastWriteTime | ForEach-Object { $_.Name }
'@

# Move os downloads parados para o D, numa pasta própria; o registro permite desfazer.
$CmdVelhosParaD = @'
$d = (New-Object -ComObject Shell.Application).Namespace('shell:Downloads').Self.Path
$para = "D:\Downloads-antigos\$(Get-Date -Format 'yyyy-MM-dd_HH-mm')"
$velhos = @(Get-ChildItem -LiteralPath $d -File -Force | Where-Object { $_.Name -ne 'desktop.ini' -and $_.LastWriteTime -lt (Get-Date).AddDays(-90) })
if (-not $velhos.Count) { 'Não há nada parado há mais de 90 dias.'; return }
New-Item -ItemType Directory -Force $para | Out-Null
$feitos = @(foreach ($f in $velhos) { try { Move-Item -LiteralPath $f.FullName -Destination $para; $f.Name } catch { "Não movi $($f.Name): $($_.Exception.Message)" | Write-Host } })
@{ tipo = 'downloads'; origem = $d; destino = $para; arquivos = $feitos; data = "$(Get-Date -Format 'dd/MM HH:mm')" } | ConvertTo-Json |
    Out-File "$movimentos\$(Get-Date -Format 'yyyy-MM-dd_HH-mm-ss').json" -Encoding utf8
"Movidos $($feitos.Count) arquivos para $para. Dá para desfazer em Mover pasta, Movimentos feitos."
'@

$CmdMover = @'
if (-not (Test-Path -LiteralPath $origem -PathType Container)) { "Não achei $origem."; return }
if (Test-Path -LiteralPath $destino) { "Já existe $destino. Escolha outro lugar. Não mexi em nada."; return }
$antigo = "$origem.antigo"
if (Test-Path -LiteralPath $antigo) { "Já existe $antigo. Não mexi em nada."; return }
function Contar($p) { $m = Get-ChildItem -LiteralPath $p -Recurse -File -Force -ErrorAction Ignore | Measure-Object Length -Sum; @{ n = $m.Count; b = [long]$m.Sum } }
$antes = Contar $origem
$livre = (Get-PSDrive ($destino.Substring(0, 1))).Free
if ($livre -lt $antes.b + 1GB) { "Falta espaço. Precisa de $(Gb $antes.b) mais 1 GB de folga."; return }
# Renomear primeiro: se a pasta estiver em uso, falha aqui, antes de copiar qualquer coisa.
try { Rename-Item -LiteralPath $origem (Split-Path $antigo -Leaf) } catch { "A pasta está em uso. Feche o programa que usa ela e tente de novo."; return }
& robocopy.exe $antigo $destino /E /R:1 /W:1 /NFL /NDL /NJH /NJS /NP | Out-Null
$codigo = $LASTEXITCODE; $global:LASTEXITCODE = 0
$depois = Contar $destino
if ($codigo -ge 8 -or $depois.n -lt $antes.n -or $depois.b -lt $antes.b) {
    Rename-Item -LiteralPath $antigo (Split-Path $origem -Leaf)
    "A cópia falhou (robocopy $codigo). A pasta voltou como estava. Ficou uma cópia incompleta em $destino."; return
}
if ($juncao) { New-Item -ItemType Junction -Path $origem -Target $destino | Out-Null }
@{ tipo = 'pasta'; origem = $origem; destino = $destino; juncao = $juncao; data = "$(Get-Date -Format 'dd/MM HH:mm')" } | ConvertTo-Json |
    Out-File "$movimentos\$(Get-Date -Format 'yyyy-MM-dd_HH-mm-ss').json" -Encoding utf8
"Pronto: $($depois.n) arquivos, $(Gb $depois.b), agora em $destino."
"A cópia antiga ainda ocupa espaço em $antigo. Teste e depois apague em Movimentos feitos."
'@

$CmdDesfazer = @'
$m = Get-Content -LiteralPath $registro -Raw -Encoding UTF8 | ConvertFrom-Json
if ($m.tipo -eq 'downloads') {
    foreach ($n in @($m.arquivos)) {
        if (Test-Path -LiteralPath (Join-Path $m.origem $n)) { "Já existe $n na origem, deixei no D." }
        else { Move-Item -LiteralPath (Join-Path $m.destino $n) -Destination $m.origem }
    }
    Remove-Item -LiteralPath $registro; 'Arquivos de volta.'; return
}
$antigo = "$($m.origem).antigo"
$o = Get-Item -LiteralPath $m.origem -Force -ErrorAction Ignore
if ($o -and $o.LinkType -eq 'Junction') { [IO.Directory]::Delete($m.origem) }
elseif ($o) { "Existe uma pasta de verdade em $($m.origem). Não mexi em nada."; return }
if (Test-Path -LiteralPath $antigo) { Rename-Item -LiteralPath $antigo (Split-Path $m.origem -Leaf) }
# Traz do D o que mudou desde a mudança.
& robocopy.exe $m.destino $m.origem /E /R:1 /W:1 /NFL /NDL /NJH /NJS /NP | Out-Null
$codigo = $LASTEXITCODE; $global:LASTEXITCODE = 0
if ($codigo -ge 8) { "A volta falhou (robocopy $codigo). Os arquivos continuam em $($m.destino)."; return }
Remove-Item -LiteralPath $registro
"Voltou para $($m.origem). A cópia em $($m.destino) ficou lá."
'@

$CmdApagarAntigo = @'
$m = Get-Content -LiteralPath $registro -Raw -Encoding UTF8 | ConvertFrom-Json
$antigo = "$($m.origem).antigo"
if (-not (Test-Path -LiteralPath $antigo)) { 'Não há cópia antiga. Nada a fazer.'; return }
if (-not (Test-Path -LiteralPath $m.destino)) { "Não achei $($m.destino). Não apaguei nada."; return }
cmd.exe /c rmdir /s /q "$antigo"
if (Test-Path -LiteralPath $antigo) { 'Não consegui apagar tudo. Feche o programa que usa a pasta e tente de novo.' } else { 'Cópia antiga apagada.' }
'@

# Um programa por linha, sem tabela: o leitor de tela lê nome e versão direto.
$CmdInstalados = @'
$chaves = 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*'
$l = @(Get-ItemProperty $chaves -ErrorAction Ignore | Where-Object { $_.DisplayName -and -not $_.SystemComponent } | Sort-Object DisplayName -Unique)
"$($l.Count) programas instalados. Os da loja do Windows não entram."
$l | ForEach-Object { "$($_.DisplayName), versão $($_.DisplayVersion)" }
'@

# A tabela do winget vira uma linha por programa, com as colunas separadas por vírgula.
$CmdAtualizacoes = @'
winget upgrade --accept-source-agreements | ForEach-Object {
    $l = "$_".Trim()
    if ($l.Length -gt 3 -and $l -notmatch '^[-\\|/ ]+$' -and $l -match '\w') { $l -replace '\s{2,}', ', ' }
}
$global:LASTEXITCODE = 0
'@

# Motivo para não mover, ou nada. Pastas do sistema e as principais do usuário quebram o Windows.
function Proibida($p) {
    $p = $p.TrimEnd('\')
    $exatas = @($env:USERPROFILE, $env:APPDATA, $env:LOCALAPPDATA, "$env:USERPROFILE\AppData", "$env:USERPROFILE\AppData\LocalLow", "$env:SystemDrive\Users", $Pasta) +
        @('Desktop', 'MyDocuments', 'MyPictures', 'MyMusic', 'MyVideos' | ForEach-Object { [Environment]::GetFolderPath($_) })
    if ($p -match '^[A-Za-z]:$') { return 'é um disco inteiro' }
    if ($exatas -contains $p) { return 'é uma pasta principal do Windows ou do Andrew' }
    foreach ($r in @($env:SystemRoot, $env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:ProgramData, "$env:LOCALAPPDATA\Microsoft", "$env:APPDATA\Microsoft", $Pasta)) {
        if ($r -and ($p -eq $r -or $p -like "$r\*")) { return 'é pasta do Windows, de programa instalado ou do Andrew' }
    }
}

function Escolher-Pasta($titulo) {
    $d = New-Object Windows.Forms.FolderBrowserDialog -Property @{ Description = $titulo; ShowNewFolderButton = $true }
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    if ($d.ShowDialog($dono) -eq 'OK') { $d.SelectedPath }
}

function Mover-Pasta {
    $origem = Escolher-Pasta 'Qual pasta você quer mover?'
    if (-not $origem) { return }
    if ((Get-Item -LiteralPath $origem -Force).LinkType) { Avisar 'Essa pasta já é um atalho para outro lugar.'; return }
    $motivo = Proibida $origem
    if ($motivo) { Avisar "Não movo essa pasta: $motivo."; return }
    $para = Escolher-Pasta 'Para dentro de qual pasta?'
    if (-not $para) { return }
    $destino = Join-Path $para (Split-Path $origem -Leaf)
    if ("$destino\" -like "$($origem.TrimEnd('\'))\*") { Avisar 'O destino fica dentro da própria pasta.'; return }
    if (-not (Perguntar "Mover $origem para $destino? Feche antes os programas que usam essa pasta.")) { return }
    $juncao = Perguntar 'Deixar um atalho de pasta no lugar antigo, para os programas continuarem achando os arquivos? Recomendo Sim.'
    $cab = "`$origem = $(Aspas $origem)`r`n`$destino = $(Aspas $destino)`r`n`$juncao = `$$juncao`r`n`$movimentos = $(Aspas $Movimentos)`r`n"
    Nova-Tarefa "Mover $(Split-Path $origem -Leaf)" ($cab + $Medidas + "`r`n" + $CmdMover)
}

function Janela-Movimentos {
    $j = Janela 'Movimentos feitos' 584 340
    Rotulo $j 'O que o Andrew moveu' 8
    $lista = Por $j (New-Object Windows.Forms.ListBox) 12 34 560 240
    $itens = @{ a = @(Get-ChildItem $Movimentos -Filter *.json | Sort-Object Name -Descending) }
    foreach ($a in $itens.a) { $m = Get-Content $a.FullName -Raw -Encoding UTF8 | ConvertFrom-Json; [void]$lista.Items.Add("$($m.data). $($m.origem) para $($m.destino)") }
    if ($lista.Items.Count) { $lista.SelectedIndex = 0 }
    $rodar = {
        param($pergunta, $nome, $cmd)
        if ($lista.SelectedIndex -lt 0 -or -not (Perguntar $pergunta)) { return }
        Nova-Tarefa $nome ("`$registro = $(Aspas $itens.a[$lista.SelectedIndex].FullName)`r`n" + $cmd)
        $j.Close()
    }
    [void](Botao $j 'Desfazer' 12 290 180 { & $rodar 'Desfazer esse movimento?' 'Desfazer movimento' $CmdDesfazer })
    [void](Botao $j 'Apagar a cópia antiga' 200 290 180 { & $rodar 'Apagar de vez a cópia antiga? Só faça isso se o programa já funcionou.' 'Apagar cópia antiga' $CmdApagarAntigo })
    $volta = Botao $j 'Voltar' 388 290 184 $null; $volta.DialogResult = 'Cancel'; $j.CancelButton = $volta
    [void]$j.ShowDialog(); $j.Dispose()
}

# Menu simples: cada item é um nome e uma ação. Enter abre o escolhido.
function Menu-De($titulo, $itens) {
    $j = Janela $titulo 584 340
    Rotulo $j 'Escolha e aperte Enter' 8
    $lista = Por $j (New-Object Windows.Forms.ListBox) 12 34 560 240
    foreach ($i in $itens) { [void]$lista.Items.Add($i[0]) }
    $lista.SelectedIndex = 0
    $ok = Botao $j 'Abrir' 12 290 180 $null; $ok.DialogResult = 'OK'; $j.AcceptButton = $ok
    $volta = Botao $j 'Voltar' 200 290 180 $null; $volta.DialogResult = 'Cancel'; $j.CancelButton = $volta
    $r = $j.ShowDialog(); $n = $lista.SelectedIndex; $j.Dispose()
    if ($r -eq 'OK' -and $n -ge 0) { & $itens[$n][1] }
}

function Pronta($nome, $cmd) { Nova-Tarefa $nome ($Medidas + "`r`n" + $cmd) }

function Menu-Mover {
    Menu-De 'Mover pasta' @(
        @('Mover uma pasta', { Mover-Pasta }),
        @('Movimentos feitos: desfazer ou apagar a cópia antiga', { Janela-Movimentos })
    )
}
function Menu-Limpeza {
    Menu-De 'Limpeza' @(
        @('Ver o que dá para limpar', { Pronta 'Medir limpeza' $CmdVerLimpeza }),
        @('Limpar agora: temporários e lixeira', { if (Perguntar 'Apagar os temporários com mais de um dia e esvaziar a lixeira? A lixeira não volta.') { Pronta 'Limpeza' $CmdLimpar } })
    )
}
function Menu-Downloads {
    Menu-De 'Downloads' @(
        @('Ver os grandes e os parados', { Pronta 'Ver downloads' $CmdDownloads }),
        @('Mandar para o D os parados há mais de 90 dias', { if (Perguntar 'Mover para D:\Downloads-antigos os downloads parados há mais de 90 dias?') { Nova-Tarefa 'Downloads antigos para o D' ("`$movimentos = $(Aspas $Movimentos)`r`n" + $Medidas + "`r`n" + $CmdVelhosParaD) } })
    )
}

function Desinstalar-Programa {
    $chaves = 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*'
    $nomes = @(Get-ItemProperty $chaves -ErrorAction SilentlyContinue | Where-Object { $_.DisplayName -and -not $_.SystemComponent } | ForEach-Object DisplayName | Sort-Object -Unique)
    $itens = @($nomes | ForEach-Object { , @($_, [scriptblock]::Create("Desinstalar $(Aspas $_)")) })
    if ($itens.Count) { Menu-De 'Programas instalados. Digite as primeiras letras para achar' $itens }
}
function Desinstalar($nome) {
    if (-not (Perguntar "Desinstalar $nome?")) { return }
    Nova-Tarefa "Desinstalar $nome" "winget uninstall --name $(Aspas $nome) --exact --accept-source-agreements`r`nif (`$LASTEXITCODE) { 'Não desinstalou por aqui. Use a tela de aplicativos do Windows, no menu Programas.'; Set-Content `"`$PSScriptRoot\erro.txt`" 'sim' }"
}
function Menu-Programas {
    Menu-De 'Programas' @(
        @('Ver instalados', { Nova-Tarefa 'Programas instalados' $CmdInstalados }),
        @('Ver o que tem atualização', { Nova-Tarefa 'Ver atualizações' $CmdAtualizacoes }),
        @('Atualizar tudo', { if (Perguntar 'Atualizar todos os programas? Feche o que estiver aberto. O Windows pode pedir permissão.') { Nova-Tarefa 'Atualizar programas' 'winget upgrade --all --silent --accept-source-agreements --accept-package-agreements' } }),
        @('Desinstalar um programa', { Desinstalar-Programa }),
        @('Abrir a tela de aplicativos do Windows', { Start-Process 'ms-settings:appsfeatures' })
    )
}
# ---------- Janela principal ----------
function Principal($inicial) {
    $j = Janela 'Andrew' 584 600
    Rotulo $j 'Atenção' 8
    $alerta = Por $j (New-Object Windows.Forms.TextBox -Property @{ ReadOnly = $true; Multiline = $true }) 12 32 560 48
    Rotulo $j 'Comando. Só rode se você sabe de onde ele veio.' 90
    $caixa = Por $j (New-Object Windows.Forms.TextBox -Property @{ ReadOnly = $true; Multiline = $true; ScrollBars = 'Vertical' }) 12 114 560 110
    $admin = Por $j (New-Object Windows.Forms.CheckBox -Property @{ Text = 'Rodar como administrador' }) 12 232 560 28
    $depois = Caixa $j 'Quando terminar (vale só desta vez)' @('Não fazer nada', 'Suspender o PC', 'Desligar o PC') 'Não fazer nada' 262
    $atual = @{ c = $inicial }
    $rodar = Botao $j 'Rodar' 12 330 180 $null
    $mostrar = {
        param($c)
        $atual.c = $c
        $caixa.Text = ($c -replace '\r?\n', "`r`n")
        $a = @(Alertas $c)
        $alerta.Text = if (-not $c) { 'Nada para rodar. Copie um comando ou escolha um favorito. As funções do Andrew estão nos botões.' } elseif ($a.Count) { "Este comando parece: $($a -join '; ')." } else { 'Não vi nada que apague, mova ou instale. Isso não é garantia.' }
        $rodar.Enabled = [bool]$c
        # Com alerta, Enter não roda; sem alerta, Enter roda.
        $j.AcceptButton = if ($a.Count -or -not $c) { $null } else { $rodar }
        $j.ActiveControl = if ($a.Count -or -not $c) { $alerta } else { $rodar }
    }
    $rodar.Add_Click({
        if (-not $atual.c) { return }
        [IO.File]::WriteAllText("$Pasta\ultimo-comando.ps1", $atual.c, $utf8)
        $nome = @($atual.c -split '\r?\n')[0]; if ($nome.Length -gt 50) { $nome = 'comando copiado' }
        Nova-Tarefa $nome $atual.c -Admin:$admin.Checked -Depois $depois.Text
        $admin.Checked = $false; $depois.SelectedIndex = 0
        & $mostrar ''
    })
    [void](Botao $j 'Colar de novo' 200 330 180 { & $mostrar (Ler-Copiado) })
    [void](Botao $j 'Tarefas' 388 330 184 { Janela-Tarefas })
    [void](Botao $j 'Favoritos' 12 370 180 { $c = Escolher-Favorito; if ($c) { & $mostrar $c } })
    [void](Botao $j 'Salvar como favorito' 200 370 180 {
        if (-not $atual.c) { return }
        $nome = ([Microsoft.VisualBasic.Interaction]::InputBox('Nome do favorito', 'Salvar como favorito') -replace '[\\/:*?"<>|\[\]]', ' ').Trim()
        if (-not $nome) { return }
        if ((Test-Path -LiteralPath "$Favoritos\$nome.ps1") -and -not (Perguntar "Já existe $nome. Trocar?")) { return }
        [IO.File]::WriteAllText("$Favoritos\$nome.ps1", $atual.c, $utf8); Falar "Salvo como $nome"
    })
    [void](Botao $j 'Repetir o último' 388 370 184 {
        $c = "$(Get-Content "$Pasta\ultimo-comando.ps1" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)".Trim()
        if ($c) { & $mostrar $c } else { Avisar 'Ainda não há último comando.' }
    })
    [void](Botao $j 'Espaço nos discos' 12 420 180 { Pronta 'Espaço nos discos' $CmdEspaco })
    [void](Botao $j 'Mover pasta' 200 420 180 { Menu-Mover })
    [void](Botao $j 'Limpeza' 388 420 184 { Menu-Limpeza })
    [void](Botao $j 'PC pesado' 12 460 180 { Pronta 'PC pesado' $CmdPesado })
    [void](Botao $j 'Programas' 200 460 180 { Menu-Programas })
    [void](Botao $j 'Downloads' 388 460 184 { Menu-Downloads })
    [void](Botao $j 'Ajustes' 12 510 180 { Ajustes })
    [void](Botao $j 'Abrir o histórico' 200 510 180 { Start-Process explorer.exe "`"$Historico`"" })
    $fechar = Botao $j 'Fechar' 388 510 184 $null; $fechar.DialogResult = 'Cancel'; $j.CancelButton = $fechar
    $j.Add_Shown({ & $mostrar $atual.c; $j.Activate() })
    [void]$j.ShowDialog(); $j.Dispose()
}

# Texto copiado que pode ser comando: sem as cercas do chat, e nunca o próprio resultado.
function Ler-Copiado {
    $c = ("$([Windows.Forms.Clipboard]::GetText())" -replace '(?m)^\s*```.*$', '').Trim()
    $ultimo = "$(Get-Content "$Pasta\resultado.txt" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)"
    if ($ultimo -and ($c -replace '\r', '') -eq ($ultimo -replace '\r', '').Trim()) { return '' }
    $c
}

try {
    New-Item -ItemType Directory -Force $Favoritos, $Historico, $Tarefas, $Movimentos | Out-Null
    if ($Tarefa) { Vigiar $Tarefa; return }
    if ($Instalar) {
        # Traz favoritos, histórico e ajustes do atalho antigo, sem passar por cima do que já existe.
        $velha = 'D:\RodarCopiado'
        if (Test-Path $velha) {
            foreach ($a in @(Get-ChildItem "$velha\favoritos", "$velha\historico" -File -ErrorAction SilentlyContinue)) {
                $d = "$Pasta\$($a.Directory.Name)\$($a.Name)"; if (-not (Test-Path -LiteralPath $d)) { Copy-Item -LiteralPath $a.FullName $d }
            }
            foreach ($n in 'ajustes.json', 'nvdaControllerClient.dll', 'nvdaControllerClient-licenca.txt') {
                if ((Test-Path "$velha\$n") -and -not (Test-Path "$Pasta\$n")) { Copy-Item "$velha\$n" $Pasta }
            }
        }
        if (-not (Test-Path $Dll)) {
            try {
                $zip = "$env:TEMP\nvdacc.zip"; & curl.exe -fsSL -o $zip $UrlNvda
                if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $HashNvda) { throw 'arquivo diferente do esperado' }
                $tmp = "$env:TEMP\nvdacc"; Expand-Archive $zip $tmp -Force
                Copy-Item "$tmp\$(if ([IntPtr]::Size -eq 8) { 'x64' } else { 'x86' })\nvdaControllerClient.dll" $Dll
                Copy-Item "$tmp\license.txt" "$Pasta\nvdaControllerClient-licenca.txt" -ErrorAction SilentlyContinue
            } catch { Avisar "A voz do NVDA não foi baixada ($($_.Exception.Message)). O resto funciona com a voz do Windows." }
        }
        $area = [Environment]::GetFolderPath('Desktop')
        $atalho = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path $area 'Andrew.lnk'))
        $atalho.TargetPath = 'powershell.exe'
        $atalho.Arguments = Argumentos ''
        $atalho.Hotkey = 'CTRL+ALT+R'
        $atalho.WindowStyle = 7
        $atalho.Save()
        Remove-Item (Join-Path $area 'Rodar o copiado.lnk') -ErrorAction SilentlyContinue
        Avisar 'Andrew instalado. Aperte Ctrl+Alt+R para abrir.'
        return
    }
    Principal (Ler-Copiado)
}
catch { Avisar "Não deu certo: $($_.Exception.Message)" }
