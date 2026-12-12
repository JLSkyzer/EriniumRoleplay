# Copie le coeur de WorldGuard (toreworkandaddtothemod) dans le source set "worldguard" du mod.
# Les retouches faites ensuite sont listees dans src\worldguard\UPSTREAM.txt : relancer ce script les ecrase,
# il refuse donc de travailler sur un dossier existant sans -Force.
param([switch]$Force)

$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$amont = Join-Path $racine 'toreworkandaddtothemod\WorldGuard-version-7.0.x'
$source = Join-Path $amont 'worldguard-core\src\main\java'
$cible = Join-Path $racine 'src\worldguard'
$cibleJava = Join-Path $cible 'java'

# Non repris (voir le design, section 2) : liste noire, protection de coffres par panneau, stockage SQL.
$exclus = @(
    'com\sk89q\worldguard\blacklist\',
    'com\sk89q\worldguard\chest\',
    'com\sk89q\worldguard\protection\managers\storage\sql\'
)

if (-not (Test-Path $source)) { throw "Sources de WorldGuard introuvables : $source" }
if ((Test-Path $cibleJava) -and -not $Force) { throw "$cibleJava existe deja. -Force ecrase les retouches." }
if (Test-Path $cibleJava) { Remove-Item -Recurse -Force $cibleJava }

$copies = 0
$ignores = 0
foreach ($fichier in Get-ChildItem -Path $source -Recurse -File) {
    $relatif = $fichier.FullName.Substring($source.Length + 1)
    if ($exclus | Where-Object { $relatif.StartsWith($_) }) { $ignores++; continue }
    $destination = Join-Path $cibleJava $relatif
    New-Item -ItemType Directory -Force (Split-Path -Parent $destination) | Out-Null
    Copy-Item -LiteralPath $fichier.FullName -Destination $destination
    $copies++
}
Copy-Item -LiteralPath (Join-Path $amont 'LICENSE.txt') -Destination (Join-Path $cible 'LICENSE.txt') -Force

Write-Host "WorldGuard importe : $copies fichiers copies, $ignores ecartes."
