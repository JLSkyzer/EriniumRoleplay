# Banc de cadence des pages MCEF : lance un client sans monde, mesure les peintures de Chromium a 30 et 60 par seconde,
# ecrit run-probe\probe.json et affiche le resultat.
#
# Usage (depuis la racine) : powershell -File tools\Lancer-Probe.ps1 [-PreparerSeulement] [-MaxMinutes 10] [-Xmx 3G]
#
# Respecte le verrou partage des lancements de Minecraft (CLAUDE.md global, section 11) : ce banc est sensible a la
# charge, il passe donc SEUL. Il s'inscrit dans la file, attend son tour, prend le verrou avec une ligne portant son pid,
# n'arrete que sa propre JVM (reperee par -Derinium.probe et son pid) et ne libere le verrou que si la ligne porte
# encore son pid. Code de sortie : 0 mesure ecrite sans erreur ; 1 echec, delai ou erreur dans probe.json.
param(
    [switch]$PreparerSeulement,
    [int]$MaxMinutes = 10,
    [int]$AttenteMaxMinutes = 120,
    [string]$Xmx = '3G',
    [ValidateSet(30, 60, 120)][int]$Cadence = 60,
    # Essai du vrai chemin joueur : natifs telecharges depuis la Release GitHub (sauvegarde de mcef-libraries restauree ensuite).
    [switch]$Telecharger,
    [string]$Natifs = 'D:\Mods Minecraft\erinium-java-cef\jcef_build\native\Release'
)
$ErrorActionPreference = 'Stop'
$racine = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$run = Join-Path $racine 'run-probe'
$verrou = Join-Path $env:USERPROFILE '.claude\lancement-minecraft.txt'
$file = Join-Path $env:USERPROFILE '.claude\lancement-minecraft-attente.txt'
$utf8 = New-Object System.Text.UTF8Encoding $false
$marque = "pid $PID"
$libelle = 'banc de cadence MCEF (client sans monde, ~6 min, sensible a la charge : oui, seul)'

function Read-Lignes($chemin) { if (Test-Path $chemin) { @([IO.File]::ReadAllLines($chemin) | Where-Object { $_.Trim() }) } else { @() } }
function Write-Lignes($chemin, $lignes) { [IO.File]::WriteAllText($chemin, (($lignes | ForEach-Object { "$_`r`n" }) -join ''), $utf8) }
function Test-MaLigne($l) { $l.Contains($marque) }

# --- Preparation du dossier de jeu (sans verrou : aucun Minecraft ne tourne) --------------------------------------
New-Item -ItemType Directory -Force (Join-Path $run 'config\mcef') | Out-Null
# options.txt silencieux, sans question du narrateur, sans pause au focus perdu, sans plafond d'images ni synchro verticale.
$options = Join-Path $run 'options.txt'
$voulues = [ordered]@{
    'onboardAccessibility' = 'false'; 'narrator' = '0'; 'soundCategory_master' = '0.0'
    'pauseOnLostFocus' = 'false'; 'enableVsync' = 'false'; 'maxFps' = '260'; 'fullscreen' = 'false'
}
$lignes = if (Test-Path $options) { @([IO.File]::ReadAllLines($options)) } else { @() }
foreach ($cle in $voulues.Keys) {
    $trouve = $false
    $lignes = @($lignes | ForEach-Object { if ($_.StartsWith("${cle}:")) { $trouve = $true; "${cle}:$($voulues[$cle])" } else { $_ } })
    if (-not $trouve) { $lignes += "${cle}:$($voulues[$cle])" }
}
Write-Lignes $options $lignes
# La fenetre anticipee de Forge se montre avec le focus : coupee pour ce dossier de jeu.
Write-Lignes (Join-Path $run 'config\fml.toml') @('earlyWindowControl = false')
# MCEF hors ligne : aucun telechargement, les natifs sont ceux deja installes, ou ceux du fork compiles sur cette machine.
$skip = if ($Telecharger) { 'false' } else { 'true' }
Write-Lignes (Join-Path $run 'config\mcef\mcef.properties') @("skip-download=$skip", 'use-cache=false', "gui-frame-rate=$Cadence")

# Natifs : ../build/mcef-libraries/<plateforme> depuis le dossier de jeu (mod erinium_mcef, environnement de developpement).
$cible = Join-Path $racine 'build\mcef-libraries\windows_amd64'
# Pas de Join-Path : il echoue quand le lecteur du clone n'existe pas, Test-Path repond seulement faux.
$dll = "$Natifs\jcef.dll"
# Sans le clone du fork sur cette machine (le mini PC), les natifs deja installes servent tels quels.
$compiles = Test-Path $dll
if (-not $Telecharger -and -not $compiles -and -not (Test-Path (Join-Path $cible 'jcef.dll'))) {
    throw "Natifs introuvables : $dll (compiler le fork avec tools\Compiler-Windows.ps1) et rien dans $cible"
}
$aCopier = -not $Telecharger -and $compiles -and (-not (Test-Path (Join-Path $cible 'jcef.dll')) -or
    (Get-FileHash $dll).Hash -ne (Get-FileHash (Join-Path $cible 'jcef.dll')).Hash)
$sauvegarde = Join-Path $racine 'build\mcef-libraries.sauvegarde'
if ($Telecharger) {
    # Dossier vide : tout vient du reseau. Les natifs locaux sont mis de cote puis remis en place a la fin.
    if (Test-Path $sauvegarde) { throw "$sauvegarde existe deja : restaurer ou supprimer a la main avant de relancer" }
    $libs = Join-Path $racine 'build\mcef-libraries'
    if (Test-Path $libs) { Move-Item $libs $sauvegarde }
}
if ($aCopier) {
    New-Item -ItemType Directory -Force $cible | Out-Null
    Copy-Item (Join-Path $Natifs '*') $cible -Recurse -Force
    Write-Output "Natifs copies dans $cible"
}
Remove-Item (Join-Path $run 'probe.json'), (Join-Path $run 'probe-threads.txt') -ErrorAction SilentlyContinue
if ($PreparerSeulement) { Write-Output 'Preparation faite (rien lance).'; exit 0 }

# --- Verrou et file ---------------------------------------------------------------------------------------------
function Test-Libre {
    $f = @(Read-Lignes $file)
    (Read-Lignes $verrou).Count -eq 0 -and ($f.Count -eq 0 -or (Test-MaLigne $f[0]))
}
$aPris = $false
try {
    if (-not (Test-Libre) -and -not (Read-Lignes $file | Where-Object { Test-MaLigne $_ })) {
        [IO.File]::AppendAllText($file, "EriniumRoleplay - $libelle - $marque - $(Get-Date -Format HH:mm)`r`n", $utf8)
        Write-Output "En file (derriere $((Read-Lignes $file).Count - 1) ligne(s)) ; verrou : $((Read-Lignes $verrou) -join ' | ')"
    }
    $limite = (Get-Date).AddMinutes($AttenteMaxMinutes)
    while (-not (Test-Libre)) {
        if ((Get-Date) -gt $limite) { Write-Output "Toujours occupe apres $AttenteMaxMinutes min : abandon."; exit 1 }
        Start-Sleep -Seconds 5
    }
    $fin = (Get-Date).AddMinutes($MaxMinutes).ToString('HH:mm')
    [IO.File]::WriteAllText($verrou, "EriniumRoleplay - $libelle - $(Get-Date -Format HH:mm) - fin estimee $fin - sensible a la charge : oui - -Xmx$Xmx - $marque`r`n", $utf8)
    $aPris = $true
    # Seulement sa propre ligne de file.
    Write-Lignes $file @(Read-Lignes $file | Where-Object { -not (Test-MaLigne $_) })
    Write-Output "Verrou pris a $(Get-Date -Format HH:mm:ss), fin estimee $fin"

    # --- Lancement ------------------------------------------------------------------------------------------------
    Set-Location $racine
    $journal = Join-Path $run 'probe-gradle.log'
    $gradle = Start-Process -FilePath 'cmd.exe' -ArgumentList "/c .\gradlew.bat runClientProbe -PjvmXmx=$Xmx --console=plain > `"$journal`" 2>&1" `
        -WorkingDirectory $racine -PassThru -WindowStyle Hidden
    $json = Join-Path $run 'probe.json'
    $echeance = (Get-Date).AddMinutes($MaxMinutes)
    while (-not (Test-Path $json) -and (Get-Date) -lt $echeance -and -not $gradle.HasExited) { Start-Sleep -Seconds 2 }

    # Sa JVM : celle dont la ligne de commande porte -Derinium.probe=mcef-fps et dont l'ancetre est ce gradlew.
    function Get-Descendants($parent) {
        Get-CimInstance Win32_Process | Where-Object { $_.ParentProcessId -eq $parent } | ForEach-Object { $_; Get-Descendants $_.ProcessId }
    }
    $jvm = @(Get-Descendants $gradle.Id | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -match 'erinium\.probe=mcef-fps' })
    if (-not (Test-Path $json)) {
        Write-Output "Pas de probe.json avant l'echeance : pile des fils puis arret de ma JVM."
        foreach ($p in $jvm) { & jcmd $p.ProcessId Thread.print *> (Join-Path $run "probe-jcmd-$($p.ProcessId).txt") }
    } else {
        # Le jeu s'arrete seul (Minecraft.stop) ; on lui laisse 90 s.
        $finJeu = (Get-Date).AddSeconds(90)
        while ((Get-Date) -lt $finJeu -and ($jvm | Where-Object { Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue })) { Start-Sleep -Seconds 2 }
    }
    foreach ($p in $jvm) {
        if (Get-Process -Id $p.ProcessId -ErrorAction SilentlyContinue) {
            Write-Output "Arret de ma JVM (pid $($p.ProcessId))."
            Get-Descendants $p.ProcessId | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
            Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
        }
    }
    if (-not $gradle.HasExited) { & taskkill /T /F /PID $gradle.Id | Out-Null }
}
finally {
    # Une seule liberation : on ne retire QUE ma ligne (une ligne « EN PARALLELE » d'une autre session reste).
    if ($aPris) {
        $restantes = @(Read-Lignes $verrou | Where-Object { -not (Test-MaLigne $_) })
        if ($restantes.Count -ne @(Read-Lignes $verrou).Count) { Write-Lignes $verrou $restantes }
    }
    if ($Telecharger -and (Test-Path $sauvegarde)) {
        # Trace de ce qui a ete telecharge, puis retour aux natifs locaux.
        $libs = Join-Path $racine 'build\mcef-libraries'
        if (Test-Path $libs) {
            Get-ChildItem $libs -Recurse -File | ForEach-Object { "{0}`t{1}" -f $_.FullName.Substring($libs.Length), $_.Length } |
                Set-Content (Join-Path $run 'telechargement.txt') -Encoding utf8
            Remove-Item $libs -Recurse -Force
        }
        Move-Item $sauvegarde $libs
    }
}

# Film : les images prises par le banc (deux pages cote a cote, 30 contre 60) deviennent un MP4 par l'encodeur de Windows.
$images = Join-Path $run 'film\frames'
if ($Cadence -ne 120 -and (Test-Path $images) -and (Get-ChildItem $images -Filter 'f*.png' -ErrorAction SilentlyContinue)) {
    $enc = Join-Path $racine 'build\film\MfEncoder.exe'
    if (-not (Test-Path $enc)) {
        $fw = 'C:\Windows\Microsoft.NET\Framework64\v4.0.30319'
        $um = (Get-ChildItem 'C:\Program Files (x86)\Windows Kits\10\UnionMetadata' -Directory | Where-Object { $_.Name -match '^\d' } | Sort-Object { [version]$_.Name } | Select-Object -Last 1).FullName + '\Windows.winmd'
        New-Item -ItemType Directory -Force (Split-Path $enc) | Out-Null
        & "$fw\csc.exe" /nologo /out:$enc "/r:$fw\System.Runtime.WindowsRuntime.dll" "/r:$fw\System.Runtime.dll" "/r:$fw\System.Threading.Tasks.dll" "/r:$fw\System.IO.dll" "/r:$um" (Join-Path $PSScriptRoot 'film\MfEncoder.cs')
    }
    New-Item -ItemType Directory -Force (Join-Path $racine 'videos') | Out-Null
    $mp4 = Join-Path $racine 'videos\mcef-cadence-30-contre-60.mp4'
    Add-Type -AssemblyName System.Drawing
    $premiere = [System.Drawing.Image]::FromFile((Get-ChildItem $images -Filter 'f*.png' | Sort-Object Name | Select-Object -First 1).FullName)
    $l = $premiere.Width; $h = $premiere.Height; $premiere.Dispose()
    & $enc $images $mp4 60 $l $h 8000000
    Write-Output "Film : $mp4"
}
if (-not (Test-Path (Join-Path $run 'probe.json'))) { Write-Output 'ECHEC : aucun probe.json (voir run-probe\probe-gradle.log).'; exit 1 }
Get-Content (Join-Path $run 'probe.json') -Raw
$r = Get-Content (Join-Path $run 'probe.json') -Raw | ConvertFrom-Json
if ($r.error) { exit 1 }
exit 0
