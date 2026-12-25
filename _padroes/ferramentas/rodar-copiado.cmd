@echo off
rem Rodar o que esta copiado: instala o atalho Ctrl+Alt+R. Pode rodar de novo sem estragar nada.
set "RC_ORIGEM=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -STA -Command "$t=[IO.File]::ReadAllText($env:RC_ORIGEM,[Text.Encoding]::UTF8); $d='D:\RodarCopiado'; New-Item -ItemType Directory -Force $d | Out-Null; $s=Join-Path $d 'rodar.ps1'; [IO.File]::WriteAllText($s,$t.Substring($t.IndexOf('#:'+'PS')),(New-Object Text.UTF8Encoding $true)); & $s -Instalar"
exit /b
#:PS
param([switch]$Instalar)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
$Pasta = $PSScriptRoot
Add-Type -AssemblyName System.Drawing, Microsoft.VisualBasic
$voz = New-Object -ComObject SAPI.SpVoice
$utf8 = New-Object Text.UTF8Encoding $true
$UrlCmd = 'https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/claude/friendly-tesla-cr3340/_padroes/ferramentas/rodar-copiado.cmd'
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
    [Windows.Forms.MessageBox]::Show($dono, $t, 'Rodar o copiado', 'YesNo', 'Question', 'Button2') -eq 'Yes'
}
function Avisar($t) {
    $dono = New-Object Windows.Forms.Form -Property @{ TopMost = $true }
    [void][Windows.Forms.MessageBox]::Show($dono, $t, 'Rodar o copiado')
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

function Atualizar-Atalho {
    if (-not (Perguntar 'Baixar a versão nova do atalho, do seu repositório no GitHub, e instalar?')) { return }
    $f = "$env:TEMP\rodar-copiado.cmd"
    & curl.exe -fsSL -o $f $UrlCmd
    if ($LASTEXITCODE) { Avisar 'Não consegui baixar. Confira a internet.'; return }
    & $f
}

function Ajustes {
    $j = Janela 'Ajustes do atalho' 584 520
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
    [void](Botao $j 'Atualizar o atalho' 200 420 180 { Atualizar-Atalho })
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

# Janela principal. Devolve @{ comando; admin; depois } ou nada se cancelar.
function Principal($inicial) {
    $j = Janela 'Rodar o copiado' 584 470
    Rotulo $j 'Atenção' 8
    $alerta = Por $j (New-Object Windows.Forms.TextBox -Property @{ ReadOnly = $true; Multiline = $true }) 12 32 560 48
    Rotulo $j 'Comando. Só rode se você sabe de onde ele veio.' 90
    $caixa = Por $j (New-Object Windows.Forms.TextBox -Property @{ ReadOnly = $true; Multiline = $true; ScrollBars = 'Vertical' }) 12 114 560 120
    $admin = Por $j (New-Object Windows.Forms.CheckBox -Property @{ Text = 'Rodar como administrador' }) 12 242 560 28
    $depois = Caixa $j 'Quando terminar (vale só desta vez)' @('Não fazer nada', 'Suspender o PC', 'Desligar o PC') 'Não fazer nada' 274
    $rodar = Botao $j 'Rodar' 12 345 180 $null; $rodar.DialogResult = 'OK'
    $cancelar = Botao $j 'Cancelar' 200 345 180 $null; $cancelar.DialogResult = 'Cancel'; $j.CancelButton = $cancelar
    $mostrar = {
        param($c)
        $caixa.Text = ($c -replace '\r?\n', "`r`n")
        $a = @(Alertas $c)
        $alerta.Text = if (-not $c) { 'Nada para rodar. Copie um comando ou escolha um favorito.' } elseif ($a.Count) { "Este comando parece: $($a -join '; ')." } else { 'Não vi nada que apague, mova ou instale. Isso não é garantia.' }
        $rodar.Enabled = [bool]$c
        # Com alerta, Enter cancela; sem alerta, Enter roda.
        $j.AcceptButton = if ($a.Count -or -not $c) { $cancelar } else { $rodar }
        $j.ActiveControl = if ($a.Count -or -not $c) { $alerta } else { $rodar }
    }
    $atual = @{ c = $inicial }
    [void](Botao $j 'Favoritos' 12 385 180 { $c = Escolher-Favorito; if ($c) { $atual.c = $c; & $mostrar $c } })
    [void](Botao $j 'Salvar como favorito' 200 385 180 {
        if (-not $atual.c) { return }
        $nome = ([Microsoft.VisualBasic.Interaction]::InputBox('Nome do favorito', 'Salvar como favorito') -replace '[\\/:*?"<>|\[\]]', ' ').Trim()
        if (-not $nome) { return }
        if ((Test-Path -LiteralPath "$Favoritos\$nome.ps1") -and -not (Perguntar "Já existe $nome. Trocar?")) { return }
        [IO.File]::WriteAllText("$Favoritos\$nome.ps1", $atual.c, $utf8); Falar "Salvo como $nome"
    })
    [void](Botao $j 'Repetir o último' 388 385 180 {
        $c = "$(Get-Content "$Pasta\comando.ps1" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)".Trim()
        if ($c) { $atual.c = $c; & $mostrar $c } else { Avisar 'Ainda não há último comando.' }
    })
    [void](Botao $j 'Ajustes' 12 425 180 { Ajustes })
    [void](Botao $j 'Abrir o histórico' 200 425 180 { Start-Process explorer.exe "`"$Historico`"" })
    $j.Add_Shown({ & $mostrar $atual.c; $j.Activate() })
    $r = $j.ShowDialog()
    $saida = @{ comando = $atual.c; admin = $admin.Checked; depois = $depois.Text }
    $j.Dispose()
    if ($r -eq 'OK' -and $saida.comando) { $saida }
}

try {
    New-Item -ItemType Directory -Force $Favoritos, $Historico | Out-Null
    if ($Instalar) {
        if (-not (Test-Path $Dll)) {
            try {
                $zip = "$env:TEMP\nvdacc.zip"; & curl.exe -fsSL -o $zip $UrlNvda
                if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $HashNvda) { throw 'arquivo diferente do esperado' }
                $tmp = "$env:TEMP\nvdacc"; Expand-Archive $zip $tmp -Force
                Copy-Item "$tmp\$(if ([IntPtr]::Size -eq 8) { 'x64' } else { 'x86' })\nvdaControllerClient.dll" $Dll
                Copy-Item "$tmp\license.txt" "$Pasta\nvdaControllerClient-licenca.txt" -ErrorAction SilentlyContinue
            } catch { Avisar "A voz do NVDA não foi baixada ($($_.Exception.Message)). O resto funciona com a voz do Windows." }
        }
        $atalho = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path ([Environment]::GetFolderPath('Desktop')) 'Rodar o copiado.lnk'))
        $atalho.TargetPath = 'powershell.exe'
        $atalho.Arguments = "-NoProfile -ExecutionPolicy Bypass -STA -WindowStyle Hidden -File `"$Pasta\rodar.ps1`""
        $atalho.Hotkey = 'CTRL+ALT+R'
        $atalho.WindowStyle = 7
        $atalho.Save()
        Avisar 'Pronto. Copie um comando e aperte Ctrl+Alt+R.'
        return
    }
    # Segunda vez com um comando ainda rodando: oferece parar.
    $marca = "$Pasta\rodando.txt"
    if (Test-Path $marca) {
        $p = Get-Process -Id ([int](Get-Content $marca)) -ErrorAction SilentlyContinue
        if ($p -and $p.ProcessName -eq 'powershell') {
            if (Perguntar 'Ainda tem um comando rodando. Parar esse comando?') { & taskkill.exe /T /F /PID $p.Id | Out-Null; Falar 'Parado' }
            return
        }
    }
    $copiado = "$([Windows.Forms.Clipboard]::GetText())" -replace '(?m)^\s*```.*$', ''
    $copiado = $copiado.Trim()
    # O próprio resultado copiado não é comando.
    $ultimo = "$(Get-Content "$Pasta\resultado.txt" -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)"
    if ($ultimo -and ($copiado -replace '\r', '') -eq ($ultimo -replace '\r', '').Trim()) { $copiado = '' }
    $escolha = Principal $copiado
    if (-not $escolha) { return }
    $comando = $escolha.comando
    $arq = "$Pasta\comando.ps1"; $saida = "$Pasta\saida.txt"; $envoltorio = "$Pasta\envoltorio.ps1"
    [IO.File]::WriteAllText($arq, $comando, $utf8)
    [IO.File]::WriteAllText($envoltorio, @'
$ProgressPreference = 'SilentlyContinue'
$Error.Clear()
try { & "$PSScriptRoot\comando.ps1" *>&1 | Out-File "$PSScriptRoot\saida.txt" -Encoding utf8 -Width 300 }
catch { "ERRO: $($_.Exception.Message)" | Out-File "$PSScriptRoot\saida.txt" -Append -Encoding utf8 }
if ($Error.Count -or $LASTEXITCODE -ge 8) { Set-Content "$PSScriptRoot\erro.txt" 'sim' }
$(if ($Error.Count) { "`r`nErros: $($Error.Count)"; $Error | ForEach-Object { "$_" } }) | Out-File "$PSScriptRoot\saida.txt" -Append -Encoding utf8
'@, $utf8)
    Remove-Item $saida -ErrorAction SilentlyContinue
    Falar 'Começando'
    # -NonInteractive: pergunta escondida vira erro, em vez de travar sem ninguém ver.
    $como = @{ FilePath = 'powershell.exe'; ArgumentList = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -STA -File `"$envoltorio`""; WindowStyle = 'Hidden'; PassThru = $true }
    if ($escolha.admin) { $como.Verb = 'RunAs' }
    Remove-Item "$Pasta\erro.txt" -ErrorAction SilentlyContinue
    $p = Start-Process @como
    Set-Content $marca $p.Id
    $inicio = Get-Date; $cada = Segundos $aj.aviso; $proximo = $cada
    $limite = [int]$aj.limite * 60; $teto = $limite; $parado = $false
    while (-not $p.WaitForExit(1000)) {
        $s = [int]((Get-Date) - $inicio).TotalSeconds
        if ($cada -and $s -ge $proximo) {
            Falar $(if ($s -lt 120) { "Ainda trabalhando, $s segundos" } else { "Ainda trabalhando, $([int][math]::Floor($s / 60)) minutos" })
            $proximo += $cada
        }
        if ($limite -and $s -ge $teto) {
            if (Perguntar "O comando já passou de $([int][math]::Floor($s / 60)) minutos. Continuar esperando? Escolher Não para o comando.") { $teto = [int]((Get-Date) - $inicio).TotalSeconds + $limite }
            elseif (-not $p.HasExited) {
                & taskkill.exe /T /F /PID $p.Id | Out-Null
                if ($LASTEXITCODE) { Avisar 'Não consegui parar. Comando de administrador só para pelo Gerenciador de Tarefas.'; $limite = 0 } else { $parado = $true }
            }
        }
    }
    Remove-Item $marca -ErrorAction SilentlyContinue
    $texto = "$(Get-Content $saida -Raw -Encoding UTF8 -ErrorAction SilentlyContinue)".Trim()
    # Se o próprio comando copiou um resultado, ele é que vale.
    $agora = "$([Windows.Forms.Clipboard]::GetText())"
    if ($agora -and ($agora -replace '(?m)^\s*```.*$', '').Trim() -ne $copiado -and $agora.Trim() -ne $ultimo.Trim()) { $texto = "$agora`r`n`r`n$texto".Trim() }
    if (-not $texto) { $texto = 'Terminou sem mostrar nada e sem erro.' }
    if ($parado) { $texto = "Parado por você antes de terminar.`r`n$texto" }
    $deuErro = $parado -or (Test-Path "$Pasta\erro.txt")
    # Com erro, o comando vai junto, para colar na conversa.
    if ($deuErro) { $texto = "$texto`r`n`r`nComando que rodou:`r`n$comando" }
    [IO.File]::WriteAllText("$Pasta\resultado.txt", $texto, $utf8)
    [IO.File]::WriteAllText("$Historico\$(Get-Date -Format 'yyyy-MM-dd_HH-mm-ss').txt", "$texto`r`n`r`nComando:`r`n$comando", $utf8)
    Get-ChildItem $Historico -Filter *.txt | Sort-Object Name -Descending | Select-Object -Skip 50 | Remove-Item
    $copiar = $aj.resultado -ne 'Só Bloco de Notas'
    if ($copiar) { [Windows.Forms.Clipboard]::SetText($texto) }
    if ($aj.resultado -ne 'Só área de transferência') { Start-Process notepad.exe "`"$Pasta\resultado.txt`"" }
    $fala = if ($deuErro) { 'Terminou com erro.' } else { 'Terminou.' }
    if ($copiar) { $fala += ' O resultado está copiado.' }
    if ($aj.lerFim) { $fala += ' Fim do resultado: ' + ((@($texto -split '\r?\n' | Where-Object { $_.Trim() }) | Select-Object -Last 3) -join '. ') }
    Falar $fala
    if ($escolha.depois -eq 'Suspender o PC') {
        Start-Sleep 8
        if (Perguntar 'Suspender o PC agora?') { [void][Windows.Forms.Application]::SetSuspendState('Suspend', $false, $false) }
    }
    elseif ($escolha.depois -eq 'Desligar o PC') {
        & shutdown.exe /s /t 120
        Falar 'O PC desliga em dois minutos.'
        if (Perguntar 'O PC desliga em dois minutos. Cancelar o desligamento?') { & shutdown.exe /a; Falar 'Desligamento cancelado' }
    }
    # A voz do Windows para se o programa fechar antes de acabar de falar.
    [void]$voz.WaitUntilDone(30000)
}
catch { Avisar "Não deu certo: $($_.Exception.Message)" }
