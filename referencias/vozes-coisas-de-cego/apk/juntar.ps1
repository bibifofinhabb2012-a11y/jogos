# Junta as partes e confere o hash (Windows). Uso: powershell -File juntar.ps1
Set-Location $PSScriptRoot
$saida = "vozes-coisas-de-cego-1.2.apk"
$fs = [IO.File]::Create($saida)
Get-ChildItem "$saida.parte*" | Sort-Object Name | ForEach-Object { $b = [IO.File]::ReadAllBytes($_.FullName); $fs.Write($b,0,$b.Length) }
$fs.Close()
$esperado = (Get-Content SHA256.txt).Split(' ')[0]
$real = (Get-FileHash $saida -Algorithm SHA256).Hash.ToLower()
if ($esperado -eq $real) { "Hash confere." } else { "Hash NAO confere." }
