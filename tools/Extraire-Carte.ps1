<#
.SYNOPSIS
  Decompresse la carte Colorado River dans maps/colorado-river (non versionne).

.DESCRIPTION
  Le zip vient d'une source tierce : il est decompresse dans un dossier neuf et vide, jamais dans src/.
  Le script refuse d'ecraser un dossier existant (utiliser -Remplacer pour le supprimer d'abord).
  Il affiche ensuite le dossier du monde (celui qui contient level.dat) a copier dans run-server/.

.EXAMPLE
  .\tools\Extraire-Carte.ps1
#>
[CmdletBinding()]
param(
    [string]$Zip = 'C:\Users\killi\OneDrive\Map minecraft\Colorado River\minecraftmaps.com-ColoradoRiver_v1.0.zip',
    [switch]$Remplacer
)

$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$destination = Join-Path $racine 'maps\colorado-river'

if (-not (Test-Path -LiteralPath $Zip)) {
    throw "Zip introuvable : $Zip"
}

if (Test-Path -LiteralPath $destination) {
    if (-not $Remplacer) {
        throw "$destination existe deja. Relancer avec -Remplacer pour le supprimer et recommencer."
    }
    Remove-Item -LiteralPath $destination -Recurse -Force
}

New-Item -ItemType Directory -Path $destination | Out-Null
Expand-Archive -LiteralPath $Zip -DestinationPath $destination

$niveau = Get-ChildItem -LiteralPath $destination -Recurse -Filter 'level.dat' | Select-Object -First 1
if ($null -eq $niveau) {
    throw "Aucun level.dat trouve dans $destination : l'archive n'est pas un monde Minecraft."
}
Write-Output "Monde : $($niveau.DirectoryName)"
