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

if ($falhas) { Write-Host "$falhas falha(s)."; exit 1 }
Write-Host 'Tudo certo.'
