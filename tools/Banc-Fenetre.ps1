<#
Banc a fenetre sur la machine ou tourne le projet (mini PC) : une commande SSH n'a pas de bureau, le client est donc
lance dans la session Windows ouverte par l'outil partage C:\srv\outils\en-session.ps1.

Se lance par le lanceur a verrou, avec -Sensible (captures) :
  lancer-minecraft.ps1 -Sensible -Machine minipc -Projet EriniumRoleplay -Dossier C:\srv\projet\EriniumRoleplay `
    -Commande "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Fenetre.ps1 -Banc page"

Banc : page (runClientPage), regions (runClientRegions), auth (runClientAuth), langues (runClientLangues), personnage (runClientPersonnage), clothing (runClientClothing) ou film (runClientFilm, la video des vetements). Code de sortie : celui de Gradle ; 124 = delai depasse.
#>
param(
    [Parameter(Mandatory)][ValidateSet('page','regions','auth','langues','personnage','clothing','film')][string]$Banc,
    [int]$MaxMinutes = 15
)
$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$dossier = Join-Path $racine "run-$Banc"
New-Item -ItemType Directory -Force $dossier | Out-Null
# Les reglages d'un banc deja passe : sans eux, l'ecran d'accueil d'accessibilite remplace le menu titre.
$options = Join-Path $dossier 'options.txt'
$modele = @('run-regions', 'run-probe') | ForEach-Object { Join-Path $racine "$_\options.txt" } | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not (Test-Path $options) -and $modele) { Copy-Item $modele $options }

# Le verdict d'un passage precedent ne doit pas passer pour celui-ci. Le banc auth part d'une inscription : le compte
# du passage precedent (garde dans le dossier de jeu) est efface.
$verdict = Join-Path $dossier "$Banc.json"
Remove-Item $verdict -Force -ErrorAction SilentlyContinue
if ($Banc -eq 'auth') { Remove-Item (Join-Path $dossier 'erinium_roleplay\auth') -Recurse -Force -ErrorAction SilentlyContinue }

$cmd = Join-Path $dossier 'banc.cmd'
$run = 'runClient' + $Banc.Substring(0, 1).ToUpper() + $Banc.Substring(1)
@(
    '@echo off'
    "cd /d `"$racine`""
    "call gradlew.bat $run -PjvmXmx=3G --console=plain"
) | Set-Content -Path $cmd -Encoding ASCII

# L'outil partage du mini PC ouvre le script dans la session Windows (tache planifiee) et rend son code de sortie.
& powershell -NoProfile -ExecutionPolicy Bypass -File C:\srv\outils\en-session.ps1 -Fichier $cmd -MaxMinutes $MaxMinutes | Out-Null
$code = $LASTEXITCODE
Get-Content "$cmd.log" -ErrorAction SilentlyContinue |
    Select-String -Pattern '\[film\]|\[tenues\]|\[personnage\]|\[page\]|\[auth\]|\[langues\]|\[capture\]|erinium-mcef|BUILD|What went wrong|Exception' |
    Select-Object -First 60 | ForEach-Object { $_.Line }
# Gradle reussit meme quand un scenario echoue : le verdict est dans le fichier ecrit par le banc.
if ($code -eq 0 -and (Test-Path $verdict)) {
    $echecs = @((Get-Content $verdict -Raw -Encoding UTF8 | ConvertFrom-Json).PSObject.Properties |
        Where-Object { $_.Name -eq 'echec' -or $_.Value -eq $false -and $_.Value -is [bool] })
    if ($echecs.Count) {
        $echecs | ForEach-Object { "ECHEC : $($_.Name) = $($_.Value)" }
        $code = 1
    }
}
exit $code
