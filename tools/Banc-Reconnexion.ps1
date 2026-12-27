<#
Reconnexion automatique par adresse avec un vrai client, sur la machine ou tourne le projet (mini PC) : un serveur dedie
hors ligne (runServerRetour) et un client (runClientRetour) dans la session Windows ouverte.

Le serveur ecoute sur l'adresse d'un commutateur virtuel interne de la machine : une adresse qui n'est pas la boucle
locale (jamais retenue), et que le reseau local ne voit pas. Elle reste « une adresse de la machine », refusee en temps
normal : le seul serveur d'essai l'admet (RetourServerFlow).

Se lance par le lanceur a verrou, avec -Sensible (captures) :
  lancer-minecraft.ps1 -Sensible -Machine minipc -Projet EriniumRoleplay -Dossier C:\srv\projet\EriniumRoleplay `
    -Commande "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Reconnexion.ps1"

Verdict dans run-retour-client\retour.json, captures dans run-retour-client\screenshots.
Code de sortie : 0 si le verdict est PASS et les journaux propres, 1 sinon, 124 = delai depasse.
#>
param([switch]$EnSession, [int]$MaxMinutes = 15)
$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$serveur = Join-Path $racine 'run-retour-serveur'
$client = Join-Path $racine 'run-retour-client'
$verdict = Join-Path $client 'retour.json'
$port = 25598

if (-not $EnSession) {
    $adresse = Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias 'vEthernet*' -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty IPAddress
    if (-not $adresse) { throw 'aucun commutateur virtuel interne sur cette machine' }

    New-Item -ItemType Directory -Force $serveur, $client, (Join-Path $serveur 'config') | Out-Null
    # Tout ce qui est efface ici a ete produit par la passe precedente.
    @('world', 'erinium_roleplay', 'retour.log' | ForEach-Object { Join-Path $serveur $_ }) +
        @('screenshots', 'retour.log', 'retour.json' | ForEach-Object { Join-Path $client $_ }) |
        Where-Object { Test-Path $_ } | ForEach-Object { Remove-Item $_ -Recurse -Force }

    # L'accord a l'EULA est celui deja donne au serveur de developpement du projet.
    Copy-Item (Join-Path $racine 'run-server\eula.txt') (Join-Path $serveur 'eula.txt') -Force
    @(
        'online-mode=false'
        "server-ip=$adresse"
        "server-port=$port"
        'level-type=minecraft\:flat'
        'level-name=world'
        'generate-structures=false'
        'spawn-protection=0'
        'difficulty=peaceful'
        'gamemode=survival'
        'enforce-secure-profile=false'
        'view-distance=4'
        'simulation-distance=4'
        'max-players=2'
    ) | Set-Content -Path (Join-Path $serveur 'server.properties') -Encoding ASCII
    # Sans les personnages : l'essai porte sur le mot de passe seul.
    @('[character]', 'mode = "OFF"') | Set-Content -Path (Join-Path $serveur 'config\erinium_roleplay-character.toml') -Encoding ASCII
    # Le banc joue sur l'adresse privee du commutateur virtuel.
    @('[auth]', 'rememberPrivateAddresses = true') | Set-Content -Path (Join-Path $serveur 'config\erinium_roleplay-auth.toml') -Encoding ASCII
    $options = Join-Path $client 'options.txt'
    $modele = Join-Path $racine 'run-personnage\options.txt'
    if (-not (Test-Path $options) -and (Test-Path $modele)) { Copy-Item $modele $options }

    $cmd = Join-Path $serveur 'retour.cmd'
    @(
        '@echo off'
        "cd /d `"$racine`""
        "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Reconnexion.ps1 -EnSession -MaxMinutes $MaxMinutes"
    ) | Set-Content -Path $cmd -Encoding ASCII
    & powershell -NoProfile -ExecutionPolicy Bypass -File C:\srv\outils\en-session.ps1 -Fichier $cmd -MaxMinutes ($MaxMinutes + 2) | Out-Null
    $code = $LASTEXITCODE
    Get-Content "$cmd.log" -ErrorAction SilentlyContinue
    "--- $verdict"
    Get-Content $verdict -Encoding UTF8 -ErrorAction SilentlyContinue
    exit $code
}

Set-Location $racine
$lances = @()

function Start-Jeu([string]$arguments, [string]$journal) {
    $ligne = "/c gradlew.bat $arguments -PjvmXmx=2G --console=plain > `"$journal`" 2>&1"
    $p = Start-Process cmd.exe -ArgumentList $ligne -WorkingDirectory $racine -NoNewWindow -PassThru
    $null = $p.Handle
    return $p
}

$limite = (Get-Date).AddMinutes($MaxMinutes)
$journalServeur = Join-Path $serveur 'retour.log'
$journalClient = Join-Path $client 'retour.log'
$adresse = (Select-String -Path (Join-Path $serveur 'server.properties') -Pattern '^server-ip=(.+)$').Matches[0].Groups[1].Value
$code = 1
try {
    # Comme le serveur de jeu : sans la bibliotheque des pages, qui n'est que chez le joueur.
    $s = Start-Jeu 'runServerRetour -PsansMcef' $journalServeur
    $lances += $s
    while (-not ((Test-Path $journalServeur) -and (Select-String -Path $journalServeur -Pattern 'Done (' -SimpleMatch -Quiet))) {
        if ($s.HasExited -or (Get-Date) -gt $limite) { throw 'le serveur n''a pas demarre' }
        Start-Sleep -Seconds 3
    }
    "serveur pret a $(Get-Date -Format HH:mm:ss)"

    $c = Start-Jeu "runClientRetour -Padresse=${adresse}:$port" $journalClient
    $lances += $c
    while (-not $c.HasExited) {
        if ((Get-Date) -gt $limite) { $code = 124; throw 'delai depasse' }
        if ($s.HasExited) { throw 'le serveur s''est arrete avant le client' }
        Start-Sleep -Seconds 3
    }
    if (-not $s.WaitForExit(150000)) { "le serveur ne s'est pas arrete seul" }

    # Ce que les journaux doivent montrer, et ne pas montrer.
    $lignesMod = @(Get-Content $journalServeur -Encoding UTF8 | Select-String -Pattern 'Reference/|erinium' )
    $reprises = @($lignesMod | Where-Object { $_.Line -match 'sans mot de passe' })
    $adresses = @($lignesMod | Where-Object { $_.Line.Contains($adresse) -and $_.Line -match 'Reference/' })
    $secrets = @(Select-String -Path $journalServeur, $journalClient -Pattern 'Retour-essai-2026' -SimpleMatch)
    "reconnexions sans mot de passe au journal : $($reprises.Count) (attendu 2)"
    "lignes du mod avec l'adresse : $($adresses.Count) (attendu 0)"
    "lignes avec le mot de passe : $($secrets.Count) (attendu 0)"

    $bon = (Test-Path $verdict) -and (Get-Content $verdict -Raw -Encoding UTF8) -match '"verdict": "PASS"'
    if ($bon -and $reprises.Count -eq 2 -and $adresses.Count -eq 0 -and $secrets.Count -eq 0) { $code = 0 }
} catch {
    "ECHEC : $_"
} finally {
    # Seulement les lancements de ce script, avec leurs processus fils.
    foreach ($p in $lances) {
        if (-not $p.HasExited) { & taskkill /PID $p.Id /T /F | Out-Null }
    }
    foreach ($j in $journalServeur, $journalClient) {
        "--- $j"
        Get-Content $j -Encoding UTF8 -ErrorAction SilentlyContinue |
            Select-String -Pattern '\[retour\]|\[auth\]|sans mot de passe|Reconnexion automatique|BUILD|What went wrong|Exception|/ERROR' |
            Select-Object -First 60 | ForEach-Object { $_.Line }
    }
}
exit $code
