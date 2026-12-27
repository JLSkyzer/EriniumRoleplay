<#
Les mods INSTALLES COMME CHEZ UN JOUEUR, hors de ForgeGradle : un serveur Forge de production et un client Forge de
production (jars remappes en SRG, aucun Gradle), le client rejoignant le serveur hors ligne par la boucle locale.
Aucune saisie de personne, et la souris et le clavier de la machine ne sont pas pilotes. Deux images par capture :
  capture-N.png          : la capture d'ecran du jeu lui-meme (touche F2 postee a SA seule fenetre), qui fait foi ;
  capture-N.fenetre.png  : la fenetre vue par Windows (gfxcapture de ffmpeg 8 ou plus), pour information. Sur le mini PC
                           (ecran virtuel) elle est unie meme quand le jeu dessine : PrintWindow et la copie de l'ecran
                           aussi.
Le banc ferme ensuite la fenetre.

Deux passes :
  motdepasse : reglages par defaut du serveur, la page de mot de passe doit s'afficher ;
  personnage : connexion par mot de passe coupee, la creation de personnage doit s'afficher.

1) Une fois : rassemble le client Forge dans run-installe\jeu, sans rien telecharger. Chaque fichier vient d'abord du cache
   Gradle de la machine qui execute, puis de l'installation donnee par -Installation (CurseForge par defaut, en lecture
   seule) ; un fichier deja en place n'est pas recopie. Le cache Gradle n'a ni le jar client SRG ni le jar Forge corrige :
   une premiere fois, lancer donc depuis un PC qui a Forge installe, sur le dossier partage du projet.
     powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Installe.ps1 -Preparer
2) Ensuite, sur le mini PC, par le lanceur a verrou, avec -Sensible (captures), jar construit (gradlew build) :
     lancer-minecraft.ps1 -Sensible -Machine minipc -Projet EriniumRoleplay -Dossier C:\srv\projet\EriniumRoleplay `
       -Commande "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Installe.ps1 -ServeurSource <dossier>"

-ServeurSource : dossier d'un serveur Forge DEJA INSTALLE (libraries\...\win_args.txt), dont on copie les bibliotheques.
  Sans lui : la variable d'environnement ERINIUM_SERVEUR_FORGE, sinon run-installe\serveur-source. La
  version de Forge du serveur est celle de ce dossier ; le verdict la dit, a cote de celle du client. Pour installer un
  serveur : java -jar forge-1.20.1-<version>-installer.jar --installServer <dossier>.
-TelechargerNatifs : ne copie pas les natifs Chromium de build\mcef-libraries, le mod les telecharge lui-meme comme au
  premier lancement d'un joueur (environ 120 Mo depuis GitHub).
-Nettoyer : efface tout ce que le banc a produit, sauf run-installe\preuves.

Verdict dans run-installe\preuves\installe.json ; journaux et captures a cote, un dossier par passe.
Code de sortie : 0 si les deux passes sont PASS, 1 sinon, 124 = delai depasse.
#>
param(
    [switch]$Preparer,
    [switch]$Nettoyer,
    [switch]$EnSession,
    [switch]$TelechargerNatifs,
    [string]$Installation = (Join-Path $env:USERPROFILE 'curseforge\minecraft\Install'),
    [string]$ServeurSource = $env:ERINIUM_SERVEUR_FORGE,
    [string]$ForgeClient = '47.4.29',
    [int]$MaxMinutes = 20
)
$ErrorActionPreference = 'Stop'
$racine = Split-Path -Parent $PSScriptRoot
$base = Join-Path $racine 'run-installe'
$jeu = Join-Path $base 'jeu'
$client = Join-Path $base 'client'
$serveur = Join-Path $base 'serveur'
$preuves = Join-Path $base 'preuves'
$mc = '1.20.1'
$idForge = "forge-$ForgeClient"
$pseudo = 'BancInstalle'
$port = 25599

$cacheGradle = Join-Path $env:USERPROFILE '.gradle\caches'

function Test-Somme([string]$fichier, [string]$sha1) {
    (Test-Path -LiteralPath $fichier) -and (-not $sha1 -or (Get-FileHash -LiteralPath $fichier -Algorithm SHA1).Hash -eq $sha1)
}

# La premiere source qui a le fichier, avec la bonne somme quand on la connait ; rien a faire s'il est deja en place.
# Rend $false si aucune ne l'a.
function Copy-Fichier([string]$vers, [string]$sha1, [string[]]$sources) {
    if (Test-Somme $vers $sha1) { return $true }
    foreach ($de in $sources) {
        if ($de -and (Test-Somme $de $sha1)) {
            New-Item -ItemType Directory -Force (Split-Path -Parent $vers) | Out-Null
            Copy-Item -LiteralPath $de -Destination $vers -Force
            return $true
        }
    }
    return $false
}

# Les exemplaires d'un artefact Maven dans le cache de Gradle (un sous-dossier par somme).
function Find-Cache([string]$groupe, [string]$artefact, [string]$version, [string]$nom) {
    $dossier = Join-Path $cacheGradle "modules-2\files-2.1\$groupe\$artefact\$version"
    if (Test-Path $dossier) { Get-ChildItem $dossier -Recurse -Filter $nom | ForEach-Object FullName }
}

# Les regles d'un manifeste de version, pour Windows 64 bits et sans option de lanceur.
function Test-Regles($regles) {
    if (-not $regles) { return $true }
    $admis = $false
    foreach ($r in $regles) {
        if ($r.features) { continue }
        if ($r.os -and $r.os.name -and $r.os.name -ne 'windows') { continue }
        if ($r.os -and $r.os.arch -eq 'x86') { continue }
        $admis = $r.action -eq 'allow'
    }
    return $admis
}

function Get-Manifeste([string]$dossierVersions, [string]$id) {
    Get-Content (Join-Path $dossierVersions "$id\$id.json") -Raw -Encoding UTF8 | ConvertFrom-Json
}

if ($Nettoyer) {
    foreach ($d in $jeu, $client, $serveur) {
        if (Test-Path $d) { Remove-Item -LiteralPath $d -Recurse -Force }
    }
    'run-installe\jeu, client et serveur effaces (preuves gardees)'
    exit 0
}

if ($Preparer) {
    $versions = Join-Path $jeu 'versions'
    $absents = @()
    $vanillaCache = Join-Path $cacheGradle "forge_gradle\minecraft_repo\versions\$mc"
    $rel = "$idForge\$idForge.json"
    if (-not (Copy-Fichier (Join-Path $versions $rel) '' @((Join-Path $Installation "versions\$rel")))) { throw "manifeste absent : $rel" }
    $rel = "$mc\$mc.json"
    if (-not (Copy-Fichier (Join-Path $versions $rel) '' @((Join-Path $vanillaCache 'version.json'), (Join-Path $Installation "versions\$rel")))) {
        throw "manifeste absent : $rel"
    }
    $forge = Get-Manifeste $versions $idForge
    $vanilla = Get-Manifeste $versions $mc
    foreach ($lib in @($forge.libraries) + @($vanilla.libraries)) {
        if (-not (Test-Regles $lib.rules)) { continue }
        $a = $lib.downloads.artifact
        $g, $n, $v = $lib.name.Split(':')[0..2]
        $sources = @(Find-Cache $g $n $v (Split-Path -Leaf $a.path)) + (Join-Path $Installation "libraries\$($a.path)")
        if (-not (Copy-Fichier (Join-Path $jeu "libraries\$($a.path)") $a.sha1 $sources)) { $absents += $a.path }
    }
    # Ce que le chargeur de Forge va chercher lui-meme dans libraries, hors du chemin de classes.
    $jeuArgs = @($forge.arguments.game)
    $mcp = $jeuArgs[[array]::IndexOf($jeuArgs, '--fml.mcpVersion') + 1]
    $f = "$mc-$ForgeClient"
    $autres = @{
        "net\minecraftforge\forge\$f\forge-$f-client.jar"      = @()
        "net\minecraftforge\forge\$f\forge-$f-universal.jar"   = @(Join-Path $cacheGradle "forge_gradle\maven_downloader\net\minecraftforge\forge\$f\forge-$f-universal.jar")
        "net\minecraft\client\$mc-$mcp\client-$mc-$mcp-srg.jar"   = @()
        "net\minecraft\client\$mc-$mcp\client-$mc-$mcp-extra.jar" = @()
    }
    foreach ($n in 'fmlcore', 'javafmllanguage', 'lowcodelanguage', 'mclanguage') {
        $autres["net\minecraftforge\$n\$f\$n-$f.jar"] = @(Find-Cache 'net.minecraftforge' $n $f "$n-$f.jar")
    }
    foreach ($rel in $autres.Keys) {
        $sources = @($autres[$rel]) + (Join-Path $Installation "libraries\$rel")
        if (-not (Copy-Fichier (Join-Path $jeu "libraries\$rel") '' $sources)) { $absents += $rel }
    }
    # Comme un lanceur : le jar de la version heritee, sous le nom de la version Forge.
    $sources = @((Join-Path $vanillaCache 'client.jar'), (Join-Path $Installation "versions\$mc\$mc.jar"))
    if (-not (Copy-Fichier (Join-Path $versions "$idForge\$idForge.jar") $vanilla.downloads.client.sha1 $sources)) { $absents += "$mc.jar" }
    if ($absents.Count) {
        "absents du cache Gradle et de $Installation (rien n'est telecharge) :"
        $absents
        exit 1
    }
    "client $idForge prepare dans $jeu"
    exit 0
}

# ----------------------------------------------------------------------------------------------------------------------
if (-not $EnSession) {
    if (-not (Test-Path (Join-Path $jeu "versions\$idForge\$idForge.jar"))) { throw 'client absent : lancer d''abord -Preparer sur le PC fixe' }
    $gradle = Get-Content (Join-Path $racine 'gradle.properties')
    function Get-Propriete([string]$nom) { ($gradle | Where-Object { $_ -match "^$nom=" }) -replace "^$nom=", '' }
    $versionMcef = Get-Propriete 'erinium_mcef_version'
    $jarMod = Join-Path $racine "build\libs\erinium_roleplay-$(Get-Propriete 'mod_version').jar"
    $jarWorldEdit = Join-Path $racine "sourcemodforintegration\worldedit\worldedit-mod-$(Get-Propriete 'worldedit_version').jar"
    $jarMcef = Get-ChildItem (Join-Path $env:USERPROFILE ".gradle\caches\modules-2\files-2.1\fr.eriniumgroup\erinium_mcef\$versionMcef") `
        -Recurse -Filter "erinium_mcef-$versionMcef.jar" | Select-Object -First 1 -ExpandProperty FullName
    foreach ($j in $jarMod, $jarWorldEdit, $jarMcef) { if (-not $j -or -not (Test-Path $j)) { throw "jar absent : $j" } }

    $assets = Join-Path $env:USERPROFILE '.gradle\caches\forge_gradle\assets'
    if (-not (Test-Path (Join-Path $assets 'indexes\5.json'))) { throw "assets absents : $assets" }

    # Serveur : les bibliotheques d'un serveur Forge deja installe, et nos deux mods.
    if (-not $ServeurSource) { $ServeurSource = Join-Path $base 'serveur-source' }
    if (-not (Test-Path (Join-Path $ServeurSource 'libraries'))) { throw "aucun serveur Forge installe dans $ServeurSource (-ServeurSource)" }
    $argsForge = Get-ChildItem (Join-Path $ServeurSource 'libraries\net\minecraftforge\forge') -Directory |
        Where-Object { Test-Path (Join-Path $_.FullName 'win_args.txt') } | Sort-Object Name | Select-Object -Last 1
    if (-not $argsForge) { throw "aucun serveur Forge installe dans $ServeurSource" }
    if (Test-Path (Join-Path $serveur 'libraries')) { Remove-Item (Join-Path $serveur 'libraries') -Recurse -Force }
    New-Item -ItemType Directory -Force $serveur, $client, $preuves | Out-Null
    Copy-Item (Join-Path $ServeurSource 'libraries') (Join-Path $serveur 'libraries') -Recurse
    Set-Content (Join-Path $serveur 'version-forge.txt') $argsForge.Name -Encoding ASCII
    # L'accord a l'EULA est celui deja donne au serveur de developpement du projet.
    Copy-Item (Join-Path $racine 'run-server\eula.txt') (Join-Path $serveur 'eula.txt') -Force
    @('-Xmx2G') | Set-Content (Join-Path $serveur 'user_jvm_args.txt') -Encoding ASCII
    @(
        'online-mode=false'
        'server-ip=127.0.0.1'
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
    ) | Set-Content (Join-Path $serveur 'server.properties') -Encoding ASCII

    foreach ($d in (Join-Path $serveur 'mods'), (Join-Path $client 'mods')) {
        New-Item -ItemType Directory -Force $d | Out-Null
        Get-ChildItem $d -Filter *.jar | Remove-Item -Force
        Copy-Item $jarMod, $jarWorldEdit $d
    }
    Copy-Item $jarMcef (Join-Path $client 'mods')

    # Natifs Chromium : ceux deja sur le disque, a l'endroit ou le mod les range chez un joueur.
    $natifs = Join-Path $client 'mods\mcef-libraries'
    if (Test-Path $natifs) { Remove-Item $natifs -Recurse -Force }
    if (-not $TelechargerNatifs) {
        $deja = Join-Path $racine 'build\mcef-libraries'
        if (-not (Test-Path (Join-Path $deja '*.sha256'))) { throw 'natifs Chromium absents de build\mcef-libraries (ou -TelechargerNatifs)' }
        Copy-Item $deja $natifs -Recurse
    }

    # Les reglages d'un joueur qui a deja passe les ecrans de premier lancement.
    @(
        'version:3465'
        'onboardAccessibility:false'
        'skipMultiplayerWarning:true'
        'joinedFirstServer:true'
        'tutorialStep:none'
        'pauseOnLostFocus:false'
        'lang:fr_fr'
        'renderDistance:4'
        'soundCategory_master:0.0'
        'narrator:0'
        'fullscreen:false'
    ) | Set-Content (Join-Path $client 'options.txt') -Encoding ASCII

    $mods = foreach ($j in $jarMod, $jarMcef, $jarWorldEdit) {
        [pscustomobject]@{ jar = Split-Path -Leaf $j; sha256 = (Get-FileHash $j).Hash; modifie = (Get-Item $j).LastWriteTime.ToString('s') }
    }
    $mods | ConvertTo-Json | Set-Content (Join-Path $preuves 'mods.json') -Encoding UTF8

    $cmd = Join-Path $base 'banc.cmd'
    @(
        '@echo off'
        "cd /d `"$racine`""
        "powershell -NoProfile -ExecutionPolicy Bypass -File tools\Banc-Installe.ps1 -EnSession -ForgeClient $ForgeClient -MaxMinutes $MaxMinutes$(if ($TelechargerNatifs) { ' -TelechargerNatifs' })"
    ) | Set-Content -Path $cmd -Encoding ASCII
    & powershell -NoProfile -ExecutionPolicy Bypass -File C:\srv\outils\en-session.ps1 -Fichier $cmd -MaxMinutes ($MaxMinutes + 2) | Out-Null
    $code = $LASTEXITCODE
    Get-Content "$cmd.log" -ErrorAction SilentlyContinue | Where-Object { $_ -match '^\[installe\]' }
    Get-Content (Join-Path $preuves 'installe.json') -Raw -Encoding UTF8 -ErrorAction SilentlyContinue
    exit $code
}

# ----------------------------------------------------------------------------------------------------------------------
# Dans la session Windows : le serveur, le client, la capture.
Add-Type -AssemblyName System.Drawing
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class Fenetre {
    [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint message, IntPtr w, IntPtr l);
}
'@
$java = (Get-Command java.exe).Source
$javaw = Join-Path (Split-Path -Parent $java) 'javaw.exe'
$versionServeur = (Get-Content (Join-Path $serveur 'version-forge.txt')).Trim()
$limite = (Get-Date).AddMinutes($MaxMinutes)

# Teintes distinctes d'un echantillon : une image unie ne prouve rien.
function Get-Couleurs([string]$fichier) {
    if (-not (Test-Path $fichier)) { return 0 }
    $image = [Drawing.Bitmap]::FromFile($fichier)
    $couleurs = @{}
    for ($x = 5; $x -lt $image.Width; $x += 20) {
        for ($y = 5; $y -lt $image.Height; $y += 20) { $couleurs[$image.GetPixel($x, $y).ToArgb()] = $true }
    }
    $image.Dispose()
    return $couleurs.Count
}

# La capture du jeu lui-meme : F2 postee dans la file de messages de SA fenetre (rien ne passe par le clavier de la
# machine), puis le PNG que le jeu ecrit dans son dossier screenshots.
function Save-Capture($processus, [string]$fichier) {
    $processus.Refresh()
    $h = $processus.MainWindowHandle
    if ($h -eq [IntPtr]::Zero) { return $null }
    $dossierJeu = Join-Path $client 'screenshots'
    $avant = @(Get-ChildItem $dossierJeu -Filter *.png -ErrorAction SilentlyContinue | ForEach-Object FullName)
    # WM_KEYDOWN puis WM_KEYUP de F2 (touche virtuelle 0x71, code materiel 0x3C).
    [Fenetre]::PostMessage($h, 0x100, [IntPtr]0x71, [IntPtr]0x003C0001L) | Out-Null
    Start-Sleep -Milliseconds 150
    [Fenetre]::PostMessage($h, 0x101, [IntPtr]0x71, [IntPtr](0x003C0001L -bor 0xC0000000L)) | Out-Null
    $nouvelle = $null
    foreach ($i in 1..40) {
        Start-Sleep -Milliseconds 500
        $nouvelle = Get-ChildItem $dossierJeu -Filter *.png -ErrorAction SilentlyContinue | Where-Object { $avant -notcontains $_.FullName } | Select-Object -First 1
        if ($nouvelle) { break }
    }
    if ($nouvelle) {
        Start-Sleep -Seconds 1
        Copy-Item -LiteralPath $nouvelle.FullName -Destination $fichier -Force
    }
    $vue = [IO.Path]::ChangeExtension($fichier, '.fenetre.png')
    $ffmpeg = Get-Command ffmpeg.exe -ErrorAction SilentlyContinue
    if ($ffmpeg) {
        $arguments = "-hide_banner -loglevel error -y -f lavfi -i gfxcapture=hwnd=$($h.ToInt64()):max_framerate=10:capture_cursor=0,hwdownload,format=bgra -frames:v 1 `"$vue`""
        $f = Start-Process $ffmpeg.Source -ArgumentList $arguments -PassThru -NoNewWindow
        # Toujours un delai : une capture qui n'a pas sa premiere image attend sans fin.
        if (-not $f.WaitForExit(15000)) { $f.Kill() }
    }
    $processus.Refresh()
    return [pscustomobject]@{
        fichier = Split-Path -Leaf $fichier; titre = $processus.MainWindowTitle
        couleursDuJeu = Get-Couleurs $fichier; couleursDeLaFenetre = Get-Couleurs $vue
    }
}

function Read-Journal([string]$fichier) {
    # Log4j ecrit dans l'encodage de la machine.
    if (Test-Path $fichier) { Get-Content $fichier -Encoding Default -ErrorAction SilentlyContinue }
}

# La ligne de commande qu'un lanceur compose a partir des deux manifestes de version.
function Get-ArgumentsClient {
    $versions = Join-Path $jeu 'versions'
    $forge = Get-Manifeste $versions $idForge
    $vanilla = Get-Manifeste $versions $mc
    $libs = Join-Path $jeu 'libraries'
    $vus = @{}
    $chemin = @(foreach ($lib in @($forge.libraries) + @($vanilla.libraries)) {
        if (-not (Test-Regles $lib.rules)) { continue }
        $p = Join-Path $libs $lib.downloads.artifact.path
        if (-not $vus[$p]) { $vus[$p] = $true; $p }
    }) + (Join-Path $versions "$idForge\$idForge.jar")
    $natives = Join-Path $jeu 'natives'
    New-Item -ItemType Directory -Force $natives | Out-Null
    $valeurs = @{
        natives_directory = $natives; launcher_name = 'banc-installe'; launcher_version = '1'
        classpath = ($chemin -join ';'); classpath_separator = ';'; library_directory = $libs; version_name = $idForge
        auth_player_name = $pseudo; game_directory = $client; assets_index_name = '5'
        assets_root = (Join-Path $env:USERPROFILE '.gradle\caches\forge_gradle\assets')
        auth_uuid = '00000000000000000000000000000000'; auth_access_token = '0'; clientid = '0'; auth_xuid = '0'
        user_type = 'legacy'; version_type = 'release'
    }
    $bruts = @('-Xmx3G')
    foreach ($a in @($vanilla.arguments.jvm) + @($forge.arguments.jvm)) {
        if ($a -is [string]) { $bruts += $a } elseif (Test-Regles $a.rules) { $bruts += @($a.value) }
    }
    $bruts += $forge.mainClass
    $bruts += @(@($vanilla.arguments.game) + @($forge.arguments.game) | Where-Object { $_ -is [string] })
    $bruts += '--width', '1280', '--height', '720', '--quickPlayMultiplayer', "127.0.0.1:$port"
    foreach ($a in $bruts) {
        foreach ($cle in $valeurs.Keys) { $a = $a.Replace('${' + $cle + '}', [string]$valeurs[$cle]) }
        # Dans un fichier d'arguments Java, la barre oblique inverse echappe : tout passe en barres droites.
        '"' + $a.Replace('\', '/') + '"'
    }
}

function Invoke-Passe([string]$passe) {
    $dossier = Join-Path $preuves $passe
    if (Test-Path $dossier) { Remove-Item $dossier -Recurse -Force }
    New-Item -ItemType Directory -Force $dossier | Out-Null
    # Tout ce qui est efface ici a ete produit par la passe precedente.
    @('world', 'erinium_roleplay', 'logs', 'crash-reports', 'config\erinium_roleplay-auth.toml' | ForEach-Object { Join-Path $serveur $_ }) +
        @('logs', 'crash-reports', 'screenshots' | ForEach-Object { Join-Path $client $_ }) |
        Where-Object { Test-Path $_ } | ForEach-Object { Remove-Item $_ -Recurse -Force }
    if ($passe -eq 'personnage') {
        New-Item -ItemType Directory -Force (Join-Path $serveur 'config') | Out-Null
        @('[auth]', 'mode = "OFF"') | Set-Content (Join-Path $serveur 'config\erinium_roleplay-auth.toml') -Encoding ASCII
    }

    $journalServeur = Join-Path $serveur 'logs\latest.log'
    $journalClient = Join-Path $client 'logs\latest.log'
    $resultat = [ordered]@{ passe = $passe; verdict = 'FAIL'; captures = @() }
    $s = $null
    $c = $null
    try {
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $java
        $info.Arguments = "@user_jvm_args.txt @libraries/net/minecraftforge/forge/$versionServeur/win_args.txt nogui"
        $info.WorkingDirectory = $serveur
        $info.UseShellExecute = $false
        $info.RedirectStandardInput = $true
        $s = [Diagnostics.Process]::Start($info)
        while (-not (Read-Journal $journalServeur | Select-String -Pattern 'Done (' -SimpleMatch -Quiet)) {
            if ($s.HasExited) { throw 'le serveur s''est arrete avant d''etre pret' }
            if ((Get-Date) -gt $limite) { throw 'delai depasse au demarrage du serveur' }
            Start-Sleep -Seconds 3
        }
        Start-Sleep -Seconds 5
        Write-Host "[installe] $passe : serveur pret a $(Get-Date -Format HH:mm:ss)"

        $argfile = Join-Path $base 'client.args'
        [IO.File]::WriteAllLines($argfile, [string[]](Get-ArgumentsClient), (New-Object Text.UTF8Encoding $false))
        $c = Start-Process $javaw -ArgumentList "@`"$argfile`"" -WorkingDirectory $client -PassThru
        $null = $c.Handle
        $debut = Get-Date
        while (-not (Read-Journal $journalServeur | Select-String -Pattern "$pseudo\[/127\.0\.0\.1.*logged in" -Quiet)) {
            if ($c.HasExited) { throw "le client s'est arrete avant de rejoindre (code $($c.ExitCode))" }
            if ($s.HasExited) { throw 'le serveur s''est arrete' }
            if (((Get-Date) - $debut).TotalMinutes -gt 6 -or (Get-Date) -gt $limite) {
                $resultat.captures += Save-Capture $c (Join-Path $dossier 'echec.png')
                throw 'le client n''a pas rejoint le serveur'
            }
            Start-Sleep -Seconds 3
        }
        Write-Host "[installe] $passe : $pseudo a rejoint a $(Get-Date -Format HH:mm:ss)"
        foreach ($t in 1, 2) {
            Start-Sleep -Seconds 15
            if ($c.HasExited) { throw "le client s'est arrete apres la connexion (code $($c.ExitCode))" }
            $resultat.captures += Save-Capture $c (Join-Path $dossier "capture-$t.png")
        }
        $resultat.verdict = 'PASS'
    } catch {
        $resultat.echec = "$_"
        Write-Host "[installe] $passe : ECHEC $_"
    } finally {
        # Seulement les deux processus de ce script : fermeture demandee, arret force en dernier recours.
        if ($c -and -not $c.HasExited) {
            $c.Refresh()
            $c.CloseMainWindow() | Out-Null
            $resultat.clientFermeSeul = $c.WaitForExit(90000)
            if (-not $c.HasExited) { $c.Kill() }
        }
        if ($s -and -not $s.HasExited) {
            $s.StandardInput.WriteLine('stop')
            $resultat.serveurArretePropre = $s.WaitForExit(90000)
            if (-not $s.HasExited) { $s.Kill() }
        }
    }

    foreach ($cote in @{ nom = 'serveur'; dossier = $serveur }, @{ nom = 'client'; dossier = $client }) {
        foreach ($j in 'latest.log', 'debug.log') {
            $source = Join-Path $cote.dossier "logs\$j"
            if (Test-Path $source) { Copy-Item $source (Join-Path $dossier "$($cote.nom)-$j") }
        }
    }
    $journaux = @(Get-ChildItem $dossier -Filter *.log | ForEach-Object FullName)
    $graves = @($journaux | ForEach-Object { Select-String -Path $_ -Encoding Default -Pattern 'Mixin apply.*failed|InvalidMixin|InvalidInjection|InjectionError|MixinTransformerError|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|AbstractMethodError|IncompatibleClassChangeError|Reference map .* could not be read|/FATAL\]' })
    $erreurs = @($journaux | Where-Object { $_ -like '*latest.log' } | ForEach-Object { Select-String -Path $_ -Encoding Default -Pattern '/ERROR\]' })
    $plantages = @((Join-Path $serveur 'crash-reports'), (Join-Path $client 'crash-reports') | Where-Object { Test-Path $_ } | Get-ChildItem)
    $dbgServeur = Join-Path $dossier 'serveur-debug.log'
    $dbgClient = Join-Path $dossier 'client-debug.log'
    function Get-Mixins([string]$f) {
        @(Read-Journal $f | Select-String -Pattern 'Mixing (\S+) from (erinium_\w+)\.mixins\.json' | ForEach-Object { "$($_.Matches[0].Groups[2].Value):$($_.Matches[0].Groups[1].Value)" } | Sort-Object -Unique)
    }
    function Get-Mods([string]$f) {
        @(Read-Journal $f | Select-String -Pattern 'Found valid mod file (\S+\.jar) with \{([^}]+)\}' | ForEach-Object { "$($_.Matches[0].Groups[2].Value) : $($_.Matches[0].Groups[1].Value)" } | Sort-Object -Unique)
    }
    $resultat.modsServeur = Get-Mods $dbgServeur
    $resultat.modsClient = Get-Mods $dbgClient
    $resultat.mixinsServeur = Get-Mixins $dbgServeur
    $resultat.mixinsClient = Get-Mixins $dbgClient
    $resultat.chromium = @(Read-Journal $dbgClient | Select-String -Pattern 'java-cef commit|Chromium Embedded Framework|Initializing CEF|JCEF' | ForEach-Object { $_.Line } | Select-Object -Unique -First 12)
    $resultat.lignesDuMod = @((Read-Journal (Join-Path $dossier 'serveur-latest.log')) | Select-String -Pattern 'Reference/|logged in' | ForEach-Object { $_.Line } | Select-Object -First 20)
    $resultat.graves = @($graves | ForEach-Object { "$(Split-Path -Leaf $_.Path):$($_.LineNumber) $($_.Line)" } | Select-Object -First 30)
    $resultat.erreursAuJournal = @($erreurs | ForEach-Object { "$(Split-Path -Leaf $_.Path):$($_.LineNumber) $($_.Line)" } | Select-Object -First 30)
    $resultat.plantages = @($plantages | ForEach-Object Name)

    if ($resultat.graves.Count -or $resultat.plantages.Count) { $resultat.verdict = 'FAIL' }
    if ($resultat.modsServeur -match 'erinium_mcef') { $resultat.verdict = 'FAIL' }
    if (-not ($resultat.chromium -match 'Chromium Embedded Framework initialized')) { $resultat.verdict = 'FAIL' }
    # La derniere capture doit montrer autre chose qu'un aplat : les images restent a regarder.
    $derniere = @($resultat.captures)[-1]
    if (-not $derniere -or $derniere.couleursDuJeu -lt 8) { $resultat.verdict = 'FAIL' }
    return [pscustomobject]$resultat
}

Set-Location $racine
$passes = @(Invoke-Passe 'motdepasse'; Invoke-Passe 'personnage')
$bon = @($passes | Where-Object verdict -eq 'PASS').Count -eq $passes.Count
[pscustomobject]@{
    verdict = if ($bon) { 'PASS' } else { 'FAIL' }
    date = (Get-Date).ToString('s')
    forgeClient = $ForgeClient
    forgeServeur = $versionServeur
    natifsChromium = if ($TelechargerNatifs) { 'telecharges par le mod' } else { 'copies du disque (build\mcef-libraries)' }
    mods = @((Get-Content (Join-Path $preuves 'mods.json') -Raw -Encoding UTF8 | ConvertFrom-Json) | ForEach-Object { $_ })
    passes = $passes
} | ConvertTo-Json -Depth 6 | Set-Content (Join-Path $preuves 'installe.json') -Encoding UTF8
Write-Host "[installe] verdict : $(if ($bon) { 'PASS' } else { 'FAIL' })"
if ($bon) { exit 0 } else { exit 1 }
