# Testa a lógica do Poco Wifi com um adb falso. Uso: pwsh poco-wifi/testar.ps1
$ErrorActionPreference = 'Stop'
$texto = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'instalar-poco-wifi.cmd'))
$codigo = $texto.Substring($texto.IndexOf('#:' + 'PS'))
$env:POCO_TESTE = '1'
. ([scriptblock]::Create($codigo))

$falhas = 0
function Igual($nome, $veio, $quero) {
    if ("$veio" -ne "$quero") { Write-Host "FALHOU ${nome}: veio '$veio', esperava '$quero'"; $script:falhas++ }
}

$mdns = "List of discovered mdns services`nadb-ab12-x`t_adb-tls-connect._tcp`t192.168.0.7:40111`nadb-ab12-x`t_adb-tls-pairing._tcp.`t192.168.0.7:37000`n"
Igual 'mdns conectar' ((Ler-Mdns $mdns 'connect') -join ',') '192.168.0.7:40111'
Igual 'mdns parear' ((Ler-Mdns $mdns 'pairing') -join ',') '192.168.0.7:37000'
Igual 'mdns vazio' (Ler-Mdns '' 'connect').Count 0
Igual 'rede antes do cabo' (Escolher-Aparelho "List of devices attached`nabc123`tdevice`n192.168.0.7:40111`tdevice`n") '192.168.0.7:40111'
Igual 'ignora offline e emulador' (Escolher-Aparelho "x`toffline`nemulator-5554`tdevice`n") ''
Igual 'versão' (Ler-Versao '    versionCode=42 minSdk=26') 42
Igual 'não instalado' (Ler-Versao 'Unable to find package: a.b') ''
Igual 'pacote' (Ler-Pacote "defaultConfig {`n applicationId 'br.exemplo.app'`n}") 'br.exemplo.app'
Igual 'assinatura' ((Explicar 'Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]') -like 'A assinatura*') 'True'

# Fluxo de envio e instalação com o adb trocado.
$script:chamadas = @()
function Rodar([string[]]$argumentos) {
    $script:chamadas += ($argumentos -join '|')
    if ($argumentos[2] -eq 'install') { return [pscustomobject]@{ Ok = $true; Texto = 'Success' } }
    return [pscustomobject]@{ Ok = $true; Texto = 'ok' }
}
function Conectar { return '192.168.0.7:40111' }
function Avisar([string]$t, [string]$i) { $script:aviso = $t }
$arq = Join-Path ([IO.Path]::GetTempPath()) 'poco teste [1] ação.txt'
Set-Content -LiteralPath $arq 'oi'
Enviar @($arq, 'nao-existe.bin')
Remove-Item -LiteralPath $arq
Igual 'push' $script:chamadas[0] "-s|192.168.0.7:40111|push|$arq|/sdcard/Download/"
Igual 'contagem' ($script:aviso -like 'Enviados: 1 de 2*') 'True'
Igual 'instalar' (Instalar-Arquivo 'x' 'a.apk') ''

$arqs = @(Ler-Arquivos "12|/sdcard/DCIM/a b.jpg`nfind: erro`n0|/sdcard/Download/x|y.txt`n")
Igual 'lista' $arqs.Count 2
Igual 'nome com barra' $arqs[1].Caminho '/sdcard/Download/x|y.txt'
Igual 'caminho no PC' (Caminho-Local '/sdcard/Download/../a:b?.txt' 'D:\Poco') 'D:\Poco\Download\a_b_.txt'
Igual 'link' (Comando-Texto 'www.exemplo.com') "am start -a android.intent.action.VIEW -d 'https://www.exemplo.com'"
$log = "E AndroidRuntime: FATAL EXCEPTION: main`nE AndroidRuntime: Process: br.exemplo.app, PID: 1`nE AndroidRuntime: java.lang.NullPointerException: nada"
Igual 'resumo do erro' (Resumo-Erro $log) 'br.exemplo.app: java.lang.NullPointerException: nada'
Igual 'filtro' (Filtrar-Log "12-23 1 2 I meow_lib: x`n12-23 1 2 E AndroidRuntime: boom") '12-23 1 2 E AndroidRuntime: boom'
Igual 'contagem de erros' (@(Contar-Erros "Process: a.b, PID`nProcess: c.d`nProcess: a.b") -join ';') 'a.b: 2;c.d: 1'
$q = Quando-Travou "12-23 17:03:55.732 1 2 E AndroidRuntime: Process: a.b, PID: 1" ([datetime]'2027-01-02')
Igual 'data do erro' $q.ToString('yyyy-MM-dd HH:mm') '2026-12-23 17:03'
Igual 'app aberto' (Ler-App-Aberto '    topResumedActivity=ActivityRecord{1a2b u0 com.whatsapp/.Main t12}') 'com.whatsapp'
Igual 'nenhum aberto' (Ler-App-Aberto '') ''
$n = Ler-Nomes "[server] INFO: List of apps:`n * Relógio                       com.android.deskclock`n - Um app com nome muito comprido mesmo br.exemplo.app`r"
Igual 'nome curto' $n['com.android.deskclock'] 'Relógio'
Igual 'nome comprido' $n['br.exemplo.app'] 'Um app com nome muito comprido mesmo'
$pm = Ler-Permissoes "  install permissions:`n    android.permission.INTERNET: granted=true`n      runtime permissions:`n        android.permission.CAMERA: granted=true, flags=[ X]`n        android.permission.RECORD_AUDIO: granted=false`n    disabledComponents:`n"
Igual 'permissões' (($pm.Keys | ForEach-Object { "$(Nome-Permissao $_)=$($pm[$_])" }) -join ';') 'Câmera=True;Microfone=False'
$u = Ler-Uso "  package=a.b totalTimeUsed=`"1:00`" lastTimeUsed=`"2026-12-01 10:00:00`" x`n  package=a.b totalTimeUsed=`"1:00`" lastTimeUsed=`"2026-12-20 10:00:00`"`n package=c.d totalTimeUsed=`"0`" lastTimeUsed=`"1969-12-31 21:00:00`""
Igual 'último uso' "$($u.Count) $($u['a.b'].Day)" '1 20'
Igual 'protegidos' ((Ler-Protegidos "com.google.android.marvin.talkback/.TalkBackService:br.outro.app/br.outro.app.S`nbr.voz.app`ncom.teclado/.Ime`npriority=0`ncom.inicio/.Home") -join ',') 'com.google.android.marvin.talkback,br.outro.app,br.voz.app,com.teclado,com.inicio'
Igual 'versão da release' (Versao-Do-Nome 'Kendra-1.10.apk') '1.10'
Igual 'tira o TalkBack' (Servicos-Com 'x/.TalkBack:br.a/.S' $false 'x/.talkback') 'br.a/.S'
Igual 'põe o TalkBack' (Servicos-Com 'null' $true 'g.talkback/.S') 'g.talkback/.S'
Igual 'volume' ((Ler-Volume 'volume is 5 in range [0..15]') -join ',') '5,15'
$nt = @(Ler-Notificacoes "x NotificationRecord(0x1: pkg=com.zap user=0`n  android.title=String (Ana)`n  android.text=String (oi (tudo)?)`n NotificationRecord(0x2: pkg=a.b`n")
Igual 'notificações' "$($nt.Count) $($nt[0].Titulo): $($nt[0].Texto)" '1 Ana: oi (tudo)?'
$tt = Ler-TempoDeTela "In-memory daily stats`n  package=a.b totalTimeUsed=`"1:02:00`" x`n  package=c.d totalTimeUsed=`"00:30`"`nIn-memory weekly stats`n  package=e.f totalTimeUsed=`"10:00`""
Igual 'tempo de tela' "$($tt.Count) $($tt['a.b'])" '1 62'
$it = Ler-Itens "regular file|5|/sdcard//b.txt`ndirectory|3452|/sdcard/Zeta`nregular empty file|0|/sdcard/a.txt`nfind: erro"
Igual 'itens' (($it | ForEach-Object { $_.Nome }) -join ',') 'Zeta,a.txt,b.txt'
Igual 'barra dupla' $it[2].Caminho '/sdcard/b.txt'
foreach ($c in '/sdcard', '/sdcard/', '/sdcard/DCIM', '/sdcard/DCIM/Camera', '/sdcard/Android/data/x/y', '/sdcard/Download/../..', '/data/local') { Igual "protege $c" (Pode-Mudar $c) 'False' }
Igual 'pode apagar' (Pode-Mudar '/sdcard/Download/a b.zip') 'True'
Igual 'nome ruim' (Nome-Valido '../x') 'False'
$plano = Plano-Sincronia @{ so_pc = '1:1'; igual = '2:1'; mudou_pc = '3:9'; mudou_cel = '4:1'; dois = '5:9'; novo_dif = '1:1' } @{ so_cel = '1:1'; igual = '2:7'; mudou_pc = '3:7'; mudou_cel = '4:9'; dois = '6:9'; novo_dif = '2:2' } @{ igual = '2:1#2:7'; mudou_pc = '3:1#3:7'; mudou_cel = '4:1#4:7'; dois = '5:1#5:7' }
Igual 'plano' (($plano | ForEach-Object { "$($_.Nome)=$($_.Acao)" }) -join ';') 'dois=conflito;mudou_cel=trazer;mudou_pc=mandar;novo_dif=conflito;so_cel=trazer;so_pc=mandar'
$us = @(Ler-Usuarios "Users:`n`tUserInfo{0:Dono:c13} running`n`tUserInfo{10:security space:1030}`n")
Igual 'usuários' "$($us.Count) $($us[1].Id) $($us[1].Nome) $($us[1].Ligado)" '2 10 security space False'
$o = Opcoes-Instalar @{ todas = $true; loja = $true } 10
Igual 'opções de instalar' ($o -join ' ') '-r -g -i com.android.vending --user 10'
$g = @(Ler-Gasto "x`n  Estimated power use (mAh):`n    Capacity: 6000`n    UID u0a5: 3.5 fg`n    Uid 1000: 9.25 ( a )`n")
Igual 'gasto' (($g | ForEach-Object { "$($_.Uid)=$($_.Mah)" }) -join ';') '1000=9.25;10005=3.5'
Igual 'sem gasto' @(Ler-Gasto 'nada').Count 0
$v = @{}
$av = [pscustomobject]@{ Pacote = 'a.b'; Titulo = 't'; Texto = 'x' }
Igual 'aviso novo' @(Avisos-Novos @($av) $v).Count 1
Igual 'aviso repetido' @(Avisos-Novos @($av) $v).Count 0
Igual 'programa' "$(Eh-Programa 'a.EXE') $(Eh-Programa 'a.mp4')" 'True False'
Igual 'banco' "$(Parece-Banco-Ou-Loja 'com.nu.production') $(Parece-Banco-Ou-Loja 'br.exemplo.app')" 'True False'
$som = Bytes-Do-Som @(440) 10
Igual 'som' "$($som.Length) $([Text.Encoding]::ASCII.GetString($som, 0, 4))" '484 RIFF'
Igual 'atualização inteira' ([bool](Extrair-Programa $texto)) 'True'
Igual 'atualização quebrada' (Extrair-Programa ('#:' + 'PS' + "`nfunction x {")) ''
Guardar-Lista "$arq.json" @('a.b')
Igual 'lista de um' (@(Ler-Lista "$arq.json") -join ',') 'a.b'
Remove-Item -LiteralPath "$arq.json"
Igual 'zap' (Comando-Numero '51999998888' $true) 'am start -a android.intent.action.VIEW -d https://wa.me/5551999998888'
Igual 'discador' (Comando-Numero '51999998888' $false) 'am start -a android.intent.action.DIAL -d tel:51999998888'
Igual 'número copiado' (Numero-Copiado '+55 (51) 99999-8888') '51999998888'
Igual 'não é número' (Numero-Copiado 'pedido 123456789') ''
$cod = @(Ler-Codigo @([pscustomobject]@{ Pacote = 'a'; Titulo = 'Banco'; Texto = 'Seu código é 123-456.' }, [pscustomobject]@{ Pacote = 'b'; Titulo = 'x'; Texto = 'Pagou 1500 reais' }, [pscustomobject]@{ Pacote = 'c'; Titulo = 'x'; Texto = 'code 9981 expires' }))
Igual 'códigos' (($cod | ForEach-Object { $_.Codigo }) -join ',') '123456,9981'
$rp = @([pscustomobject]@{ Tamanho = 1; Caminho = '/sdcard/Download/copia/a' }, [pscustomobject]@{ Tamanho = 1; Caminho = '/sdcard/DCIM/a' }, [pscustomobject]@{ Tamanho = 1; Caminho = '/sdcard/b' })
$gr = @(Agrupar-Repetidos $rp @{ '/sdcard/Download/copia/a' = 'x'; '/sdcard/DCIM/a' = 'x'; '/sdcard/b' = 'y' })
Igual 'repetidos' "$($gr.Count) $($gr[0][0].Caminho)" '1 /sdcard/DCIM/a'
Igual 'semana' ((Texto-Da-Semana @{ Livre = 2GB; Bateria = '50%'; Apps = @('a', 'b'); Pastas = @{ DCIM = 1GB } } ([pscustomobject]@{ Data = '01/12'; Livre = 3GB; Apps = @('a'); Pastas = [pscustomobject]@{ DCIM = 100MB } })) -like '*caiu*Apps novos: b.*DCIM cresceu*') 'True'
Igual 'passo alarme' (@(Comandos-Do-Passo 'alarme' '7:05') -join '' -like '*HOUR 7 *MINUTES 5 *') 'True'
Igual 'uri do Argus' (Uri-Argus 'escrever' 'ação?>') 'content://br.argus.app.pc/escrever?p=YcOnw6NvPz4'
$ar = Ler-Argus "OK`r`napp=a.b`r`n1`tbotão`t`tsim`r`n2`ttexto`tOi`tnao`r`nFIM`r`n"
Igual 'resposta do Argus' "$($ar.Ok) $($ar.Linhas.Count)" 'True 3'
Igual 'tela do Argus' ((Ler-Tela $ar.Linhas | ForEach-Object { $_.Texto }) -join ';') 'sem rótulo, botão, clicável;Oi, texto'
Igual 'erro do Argus' (Ler-Argus "ERRO desligado`nFIM").Erro 'desligado'
Igual 'Argus mudo' (Ler-Argus 'Error while accessing provider').Ok 'False'
$todos = @(Todos-Comandos)
Igual 'busca de comando' ((@(Achar-Comandos $todos 'album musica') | ForEach-Object { $_.Nome }) -join ';') 'Música: mandar um álbum'
Igual 'trazer e enviar saíram' @($todos | Where-Object { $_.Nome -match '^(Trazer arquivos|Enviar arquivos)' }).Count 0
Igual 'manual sem comando' ((@($Manual.Keys | Where-Object { @($todos | ForEach-Object { $_.Nome }) -notcontains $_ })) -join ';') ''
$mem = @(Ler-Memoria "Applications Memory`n`nTotal PSS by process:`n    300,000K: com.zap (pid 1 / activities)`n    500,000K: system (pid 2)`n    250,000K: com.zap:push (pid 3)`n`nTotal PSS by OOM adjustment:`n    9K: x.y (pid 4)`n")
Igual 'memória' (($mem | ForEach-Object { "$($_.Pacote)=$($_.KB)" }) -join ';') 'com.zap=550000;system=500000'
Igual 'isentos' ((Ler-Isentos "system-excidle,a.b,1000`nuser,c.d,10200`n") -join ',') 'c.d'
$c = Ler-Calor "Thermal Status: 1`n Temperature{mValue=38.5, mType=3, mName=skin, mStatus=0}"
Igual 'calor' "$($c.Estado) $($c.Pele -gt 38)" '1 True'
$cad = @(Ler-Caderno "# C`n## Para fazer`n### Orfeu`n- **Um** (data)`n  - detalhe`n### Poco Wifi`n- Implementadas`n- **Dois**`n## Feitas`n- **Três**`n")
Igual 'caderno' (($cad | ForEach-Object { "$($_.App)/$($_.Titulo)/$($_.Detalhe)" }) -join ';') 'Orfeu/Um/detalhe;Poco Wifi/Dois/'
Igual 'lembrete' @(Lembretes-De-Hoje @([pscustomobject]@{ Dia = '2026-12-20' }, [pscustomobject]@{ Dia = '2027-01-05' }) '2026-12-24').Count 1
Igual 'relatório' ((Texto-Do-Relatorio 'x' '' 'caiu' '' '24/12') -replace "`n", ';') 'App: x;Versão: não informada;Data: 24/12;O que aconteceu: caiu'
# Toda função chamada pelo programa existe (pega erro de digitação).
$erros = $null
$ast = [Management.Automation.Language.Parser]::ParseInput($codigo, [ref]$null, [ref]$erros)
Igual 'sintaxe' @($erros).Count 0
$definidas = @($ast.FindAll({ param($n) $n -is [Management.Automation.Language.FunctionDefinitionAst] }, $true) | ForEach-Object { $_.Name })
$deWindows = 'New-ScheduledTaskAction', 'New-ScheduledTaskTrigger', 'New-ScheduledTaskSettingsSet', 'Register-ScheduledTask', 'Unregister-ScheduledTask', 'Get-ScheduledTask'
$sumidas = @($ast.FindAll({ param($n) $n -is [Management.Automation.Language.CommandAst] }, $true) | ForEach-Object { $_.GetCommandName() } |
        Where-Object { $_ -and $_ -match '^\p{L}+-[\p{L}-]+$' -and $definidas -notcontains $_ -and $deWindows -notcontains $_ -and -not (Get-Command $_ -ErrorAction SilentlyContinue) } | Select-Object -Unique)
Igual 'funções que faltam' ($sumidas -join ',') ''
Igual 'sem erro' (Resumo-Erro '') ''
$m = Ler-Tamanhos "Package Names: [`"a.b`",`"c.d`"]`nApp Sizes: [10,20]`nApp Data Sizes: [1,2]`nCache Sizes: [100,200]"
Igual 'tamanho' $m['c.d'] 222
# O texto codificado chega inteiro num shell de verdade.
if (Get-Command sh -CommandType Application -ErrorAction SilentlyContinue) {
    $dificil = "aspas `" e ' `$HOME ; ação"
    $veio = & (Get-Command sh -CommandType Application | Select-Object -First 1) -c (Comando-Codificado "printf %s $(Aspas $dificil)")
    Igual 'aspas e acentos' $veio $dificil
}

# Perfis: esconde só o que estava ligado e mostra tudo de volta.
$Base = Join-Path ([IO.Path]::GetTempPath()) "poco-perfis-$PID"
[void][IO.Directory]::CreateDirectory($Base)
function Aparelho-Ou-Aviso { return 'x' }
$script:cmds = @()
function Sh([string]$a, [string]$c) {
    if ($c -like 'pm list packages -d*') { return "package:c.d`n" }
    if ($c -like 'pm list packages*') { return "package:a.b`npackage:c.d`n" }
    $script:cmds += $c
    if ($c -like '*disable-user*') { return 'new state: disabled-user' }
    return 'new state: enabled'
}
Ativar-Perfil ([pscustomobject]@{ Nome = 'Filha'; Apps = @('a.b', 'c.d', 'nao.tem') })
Igual 'perfil esconde' ($script:cmds -join ';') 'pm disable-user --user 0 a.b 2>&1'
Igual 'perfil anota' (@(Ler-Lista "$Base\escondidos.json") -join ';') 'a.b'
$script:cmds = @()
Igual 'perfil devolve' @(Mostrar-Escondidos 'x').Count 0
Igual 'perfil religa' ($script:cmds -join ';') 'pm enable --user 0 a.b 2>&1'
Remove-Item -LiteralPath $Base -Recurse -Force

# Permissões por tipo, notificações e o que mudou.
$c = Ler-Concessoes "@@a.b`n  android.permission.CAMERA: granted=true, flags=[ X]`n  android.permission.CAMERA: granted=false, flags=[ ]`n@@c.d`n"
Igual 'concessões' "$($c.Count) $($c['a.b']['android.permission.CAMERA']) $($c['c.d'].Count)" '2 True 0'
$Base = Join-Path ([IO.Path]::GetTempPath()) "poco-perms-$PID"
[void][IO.Directory]::CreateDirectory($Base)
function Apps-Mexiveis([string]$a) { return @([pscustomobject]@{ Pacote = 'a.b'; Nome = 'App' }) }
function Concessoes([string]$a) { return Ler-Concessoes "@@a.b`n android.permission.POST_NOTIFICATIONS: granted=true, flags=[ ]`n" }
function Marcar-Itens($t, $r, $m, $b) { return , @(0) }
$script:cmds = @()
function Sh([string]$a, [string]$c) { $script:cmds += $c; return '' }
Calar-Notificacoes
Igual 'calar' ($script:cmds -join ';') 'pm revoke --user 0 a.b android.permission.POST_NOTIFICATIONS 2>&1'
Remove-Item -LiteralPath $Base -Recurse -Force
$antes = [pscustomobject]@{ Livre = 5GB; Apps = @([pscustomobject]@{ P = 'a'; N = 'A'; V = '1'; Perms = @() }, [pscustomobject]@{ P = 'z'; N = 'Z'; V = '1'; Perms = @() }) }
$depois = [pscustomobject]@{ Livre = 4GB; Apps = @([pscustomobject]@{ P = 'a'; N = 'A'; V = '2'; Perms = @('android.permission.CAMERA') }) }
$dif = @(Comparar-Fotos $antes $depois) -join ';'
Igual 'o que mudou' ($dif -like 'Atualizado: A;Permissão nova em A: Câmera;Removido: Z;Espaço livre diminuiu*') 'True'
Igual 'nada mudou' @(Comparar-Fotos $depois $depois).Count 0

if ($falhas) { Write-Host "$falhas falha(s)."; exit 1 }
Write-Host 'Tudo certo.'
