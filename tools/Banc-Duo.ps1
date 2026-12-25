<#
Essai a deux joueurs, sur la machine ou tourne le projet (mini PC) : un serveur dedie hors ligne (runServerDuo) et deux
vrais clients, Alice et Bruno (runClientDuoA, runClientDuoB), dans la session Windows ouverte.

Se lance par le lanceur a verrou, avec -Sensible (film) :
  lancer-minecraft.ps1 -Sensible -Machine minipc -Projet EriniumRoleplay -Dossier C:\srv\projet\EriniumRoleplay `
    -Commande "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Duo.ps1"

Verdicts dans run-duo-serveur\duo-serveur.json et run-duo-<joueur>\duo.json ; images dans run-duo-<joueur>\screenshots.
Code de sortie : 0 si les trois verdicts sont PASS, 1 sinon, 124 = delai depasse.
#>
param([switch]$EnSession, [int]$MaxMinutes = 25)
$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$serveur = Join-Path $racine 'run-duo-serveur'
$joueurs = 'alice', 'bruno' | ForEach-Object { Join-Path $racine "run-duo-$_" }
$verdicts = @(Join-Path $serveur 'duo-serveur.json') + ($joueurs | ForEach-Object { Join-Path $_ 'duo.json' })

if (-not $EnSession) {
    New-Item -ItemType Directory -Force (@($serveur) + $joueurs) | Out-Null
    # Tout ce qui est efface ici a ete produit par la passe precedente : monde, comptes (ranges hors du monde), verdicts,
    # images, journaux (le script les lit pour savoir ou en est chaque jeu) et releves.
    $anciens = @('world', 'erinium_roleplay', 'duo.log', 'fils-serveur.txt' | ForEach-Object { Join-Path $serveur $_ }) + $verdicts
    $anciens += $joueurs | ForEach-Object { foreach ($nom in 'screenshots', 'duo.log', 'fils.txt') { Join-Path $_ $nom } }
    $anciens | Where-Object { Test-Path $_ } | ForEach-Object { Remove-Item $_ -Recurse -Force }

    # L'accord a l'EULA est celui deja donne au serveur de developpement du projet.
    Copy-Item (Join-Path $racine 'run-server\eula.txt') (Join-Path $serveur 'eula.txt') -Force
    @(
        'online-mode=false'
        'server-ip=127.0.0.1'
        'server-port=25599'
        'level-type=minecraft\:flat'
        'level-name=world'
        'generate-structures=false'
        'spawn-protection=0'
        'difficulty=peaceful'
        'gamemode=survival'
        'enforce-secure-profile=false'
        'view-distance=6'
        'simulation-distance=6'
        'max-players=4'
    ) | Set-Content -Path (Join-Path $serveur 'server.properties') -Encoding ASCII
    $modele = Join-Path $racine 'run-personnage\options.txt'
    foreach ($dossier in $joueurs) {
        $options = Join-Path $dossier 'options.txt'
        if (-not (Test-Path $options) -and (Test-Path $modele)) { Copy-Item $modele $options }
    }

    $cmd = Join-Path $serveur 'duo.cmd'
    @(
        '@echo off'
        "cd /d `"$racine`""
        "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Duo.ps1 -EnSession -MaxMinutes $MaxMinutes"
    ) | Set-Content -Path $cmd -Encoding ASCII
    & powershell -NoProfile -ExecutionPolicy Bypass -File C:\srv\outils\en-session.ps1 -Fichier $cmd -MaxMinutes ($MaxMinutes + 2) | Out-Null
    $code = $LASTEXITCODE
    Get-Content "$cmd.log" -ErrorAction SilentlyContinue
    foreach ($fichier in $verdicts) {
        "--- $fichier"
        Get-Content $fichier -Encoding UTF8 -ErrorAction SilentlyContinue
    }
    exit $code
}

Set-Location $racine
$lances = @()

function Start-Jeu([string]$tache, [string]$journal) {
    $ligne = "/c gradlew.bat $tache -PjvmXmx=2G --console=plain > `"$journal`" 2>&1"
    $p = Start-Process cmd.exe -ArgumentList $ligne -WorkingDirectory $racine -NoNewWindow -PassThru
    $null = $p.Handle
    return $p
}

function Wait-Ligne([string]$journal, [string]$motif, $processus, [datetime]$limite) {
    while ((Get-Date) -lt $limite) {
        if ((Test-Path $journal) -and (Select-String -Path $journal -Pattern $motif -SimpleMatch -Quiet)) { return $true }
        if ($processus.HasExited) { return $false }
        Start-Sleep -Seconds 3
    }
    return $false
}

# Les fils d'execution des jeux lances par ce script (et eux seuls), pour comprendre une connexion qui n'aboutit pas.
function Save-Fils([int]$racinePid, [string]$fichier) {
    $tous = Get-CimInstance Win32_Process
    $aVoir = @($racinePid)
    while ($aVoir.Count) {
        $parent = $aVoir[0]
        $aVoir = @($aVoir | Select-Object -Skip 1)
        foreach ($enfant in $tous | Where-Object { $_.ParentProcessId -eq $parent }) {
            $aVoir += $enfant.ProcessId
            if ($enfant.Name -eq 'java.exe' -and $enfant.CommandLine -notmatch 'GradleWrapperMain|GradleDaemon') {
                $jcmd = Join-Path (Split-Path -Parent $enfant.ExecutablePath) 'jcmd.exe'
                & $jcmd $enfant.ProcessId Thread.print | Add-Content -Path $fichier -Encoding UTF8
            }
        }
    }
}

$limite = (Get-Date).AddMinutes($MaxMinutes)
$journaux = @{ serveur = Join-Path $serveur 'duo.log' }
$code = 1
try {
    $s = Start-Jeu 'runServerDuo' $journaux.serveur
    $lances += $s
    if (-not (Wait-Ligne $journaux.serveur 'Done (' $s $limite)) { throw 'le serveur n''a pas demarre' }
    "serveur pret a $(Get-Date -Format HH:mm:ss)"

    # Un client apres l'autre : deux Gradle ne se configurent pas en meme temps sur le projet.
    $clients = @()
    foreach ($i in 0, 1) {
        $journaux["client$i"] = Join-Path $joueurs[$i] 'duo.log'
        $tache = @('runClientDuoA', 'runClientDuoB')[$i]
        $c = Start-Jeu $tache $journaux["client$i"]
        $lances += $c
        $clients += $c
        if (-not (Wait-Ligne $journaux["client$i"] "> Task :$tache" $c $limite)) { throw "$tache n'a pas demarre" }
        "$tache lance a $(Get-Date -Format HH:mm:ss)"
    }

    # Chaque client doit passer la poignee de main. S'il tarde, on garde les fils des deux cotes pendant que ca bloque.
    $depart = @($null, $null)
    $entre = @($false, $false)
    while (@($entre | Where-Object { -not $_ }).Count) {
        if ((Get-Date) -gt $limite) { $code = 124; throw 'delai depasse' }
        foreach ($i in 0, 1) {
            if ($entre[$i]) { continue }
            $journal = $journaux["client$i"]
            if (Select-String -Path $journal -Pattern 'Connected to a modded server' -SimpleMatch -Quiet) { $entre[$i] = $true; continue }
            if (-not $depart[$i] -and (Select-String -Path $journal -Pattern 'Connecting to' -SimpleMatch -Quiet)) { $depart[$i] = Get-Date }
            if ($clients[$i].HasExited -or ($depart[$i] -and ((Get-Date) - $depart[$i]).TotalSeconds -gt 12)) {
                Save-Fils $clients[$i].Id (Join-Path $joueurs[$i] 'fils.txt')
                Save-Fils $s.Id (Join-Path $serveur 'fils-serveur.txt')
                Start-Sleep -Seconds 25
                throw "le client $i n'est pas entre sur le serveur"
            }
        }
        Start-Sleep -Seconds 1
    }

    # Un joueur en echec arrete la passe : l'autre l'attendrait pour rien.
    while (@($clients | Where-Object { -not $_.HasExited }).Count) {
        if ((Get-Date) -gt $limite) { $code = 124; throw 'delai depasse' }
        if ($joueurs | Where-Object { $v = Join-Path $_ 'duo.json'; (Test-Path $v) -and (Get-Content $v -Raw -Encoding UTF8) -match '"verdict": "FAIL"' }) {
            Start-Sleep -Seconds 15
            throw 'un joueur est en echec'
        }
        Start-Sleep -Seconds 3
    }
    if (-not $s.WaitForExit(90000)) { "le serveur ne s'est pas arrete seul" }

    $bons = $verdicts | Where-Object { (Test-Path $_) -and (Get-Content $_ -Raw -Encoding UTF8) -match '"verdict": "PASS"' }
    if (@($bons).Count -eq $verdicts.Count) { $code = 0 }
} catch {
    "ECHEC : $_"
} finally {
    # Seulement les lancements de ce script, avec leurs processus fils.
    foreach ($p in $lances) {
        if (-not $p.HasExited) { & taskkill /PID $p.Id /T /F | Out-Null }
    }
    foreach ($j in $journaux.Values) {
        "--- $j"
        Get-Content $j -Encoding UTF8 -ErrorAction SilentlyContinue |
            Select-String -Pattern '\[duo\]|BUILD|What went wrong|Exception|ERROR' |
            Select-Object -First 60 | ForEach-Object { $_.Line }
    }
}
exit $code
