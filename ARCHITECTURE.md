# Architecture d'Erinium Roleplay

Mod Forge pour **Minecraft 1.20.1** (Forge 47.4.x, Java 17, mappings `official`). Ce document décrit l'organisation du code
et les règles qui la protègent. Il décrit **ce qui existe** ; les fonctionnalités à venir y entrent quand elles sont
décidées avec Killian, pas avant. Les sections marquées *(à définir)* sont volontairement ouvertes.

## 1. Principes

1. **Une fonctionnalité = un paquet.** Tout ce qui concerne les métiers, l'économie, le logement… vit dans son propre
   paquet, avec ses données, son réseau et son côté client. Supprimer une fonctionnalité = supprimer un dossier et une ligne
   dans `EriniumRoleplay`.
2. **Les dépendances vont dans un seul sens** (voir §3). Une fonctionnalité ne connaît pas les autres ; elles passent par
   `core` ou par des événements Forge.
3. **Serveur autoritaire.** Toute décision de jeu (droits, argent, inventaire, zones) est prise côté serveur. Le client
   affiche et envoie des demandes ; il ne décide jamais.
4. **Mixin en dernier recours.** On passe par un événement Forge, une capacité, une `SavedData` ou un registre quand il
   existe. Un mixin se justifie par écrit (commentaire en tête de la classe : quel hook manque, quelle version de Forge).
5. **Une classe, une responsabilité.** Une règle métier (ex. résolution d'un droit) vit dans une seule classe, testable sans
   lancer Minecraft.

## 2. Arborescence

```
EriniumRoleplay/
├── build.gradle · settings.gradle · gradle.properties   build Forge 1.20.1 + Mixin
├── gradlew · gradlew.bat · gradle/wrapper/              Gradle 8.8 (wrapper versionné)
├── CLAUDE.md · ARCHITECTURE.md                          instructions agent · ce document
├── tasks/        todo.md · lessons.md                   suivi et leçons du dépôt
├── tools/        scripts de développement (PowerShell, Python)
├── src/
│   ├── main/java/fr/eriniumgroup/roleplay/
│   │   ├── EriniumRoleplay.java    @Mod : branche les fonctionnalités, aucune logique
│   │   ├── core/                   Reference (MOD_ID, LOGGER), configuration, utilitaires communs
│   │   ├── client/                 initialisation client (ne se charge jamais sur serveur dédié)
│   │   │   └── web/mcef/           pages web Chromium (MCEF intégré, voir §11)
│   │   ├── mixin/                  mixins et accessors (+ mixin/client/)
│   │   └── <fonctionnalité>/       un paquet par fonctionnalité (voir §4)
│   ├── main/resources/             mods.toml, pack.mcmeta, erinium_roleplay.mixins.json, assets/, data/
│   ├── jcef/java/                  classes org.cef.* de notre fork de java-cef (copiées, voir §11)
│   ├── worldguard/                 cœur de WorldGuard 7.0.x repris (LGPL-3), écarts dans UPSTREAM.txt (voir §12)
│   ├── devcontent/                 contenu d'essai (banc de cadence, GameTests), jamais dans le jar
│   ├── generated/resources/        sortie de `runData` (versionnée)
│   └── test/java/                  tests unitaires JUnit 5 (logique pure)
├── sourcemodforintegration/        mods tiers à intégrer : jar + documentation d'API (WorldEdit 7.2.15)
└── toreworkandaddtothemod/         sources tierces à retravailler puis intégrer (WorldGuard 7.0.x)
```

Dossiers de lancement, non versionnés : `run/` (client), `run-client2/`, `run-server/`, `run-gametest/`, `run-data/`.
`maps/` (carte décompressée) n'est pas versionné non plus.

## 3. Couches et sens des dépendances

```
EriniumRoleplay  ──►  <fonctionnalité>  ──►  core  ──►  Minecraft / Forge
                          │
                          └─►  client   (jamais l'inverse : le serveur ne charge pas client)
```

- `core` ne dépend d'aucune fonctionnalité.
- Une fonctionnalité ne dépend pas d'une autre. Besoin partagé → il monte dans `core`, ou la fonctionnalité publie un
  **événement Forge** que l'autre écoute.
- Tout code qui touche à `net.minecraft.client.*` est sous `client/` (ou `<fonctionnalité>/client/`) et n'est référencé que
  depuis un abonné `Dist.CLIENT` ou `DistExecutor`. Une référence directe depuis du code commun plante le serveur dédié.
- Le jour où une partie doit être utilisable par des mods tiers, elle va dans un paquet `api/` stable (interfaces, événements),
  sans dépendance vers l'implémentation. Ce paquet n'existe pas encore.

## 4. Gabarit d'une fonctionnalité

Une fonctionnalité `exemple` est créée ainsi (seuls les dossiers utiles sont créés) :

```
exemple/
├── ExempleFeature.java      point d'entrée : register(IEventBus) — registres, config, événements
├── ExempleRegistry.java     DeferredRegister : blocs, items, entités, types de menu…
├── ExempleConfig.java       ForgeConfigSpec (COMMON ou SERVER), valeurs lues à un seul endroit
├── data/                    modèle de données + SavedData (persistance serveur)
├── logic/                   règles métier pures, sans accès à Minecraft quand c'est possible (testables)
├── network/                 paquets de la fonctionnalité
├── command/                 commandes Brigadier
├── event/                   abonnés aux événements Forge
└── client/                  écrans, rendu, touches (Dist.CLIENT)
```

Branchement : une ligne dans le constructeur de `EriniumRoleplay` (`ExempleFeature.register(modBus)`). Les fichiers
de ressources de la fonctionnalité sont préfixés par son nom quand ils partagent un dossier (`lang/`, `tags/`).

## 5. Réseau

Un seul `SimpleChannel` pour le mod, `core/network/Network` (`erinium_roleplay:main`, version « 1 » exigée des deux côtés).
Chaque fonctionnalité y enregistre ses paquets avec un bloc d'identifiants réservé : protection 0 à 19, authentification 20 à 29 (§13), personnage 30 à 39 (§15), vêtements 40 à 49 (§17). Un paquet
client → serveur est toujours revalidé côté serveur (distance, droits, état). Un paquet serveur → client est reçu à
travers `DistExecutor`, pour que la classe cliente ne soit jamais chargée sur un serveur dédié.
Identifiants pris : 0 et 1 (affichage des régions), 2 et 3 (page des régions, contenu JSON borné : 4 096 caractères
vers le serveur, 900 000 vers le client), 20 et 21 (connexion : demande du joueur, état de la page ; voir §13), 30 à 33
(personnage : demande, état de la page, apparence d'un joueur, carte montrée ; voir §15), 40 à 42 (vêtements : demande
d'ouverture de la garde-robe, tenue d'un joueur, refus).

## 6. Persistance

- État du monde (argent, propriétés…) : `SavedData` du niveau concerné, un fichier par fonctionnalité.
- **Exception : les régions protégées** sont en YAML, comme sous Bukkit, dans
  `<monde>/erinium_roleplay/worldguard/worlds/<monde ou monde_dimension>/regions.yml` (`format-version: 1` en tête). Motif :
  lisible et corrigeable à la main, outils d'import et parité avec le plugin. Un fichier illisible n'est pas écrasé.
- État d'un joueur : capacité (`Capability`) synchronisée, ou `SavedData` indexée par UUID quand le joueur est hors ligne.
- **Les affaires d'un joueur restent dans ses playerdata**, inventaires rangés des autres personnages compris : un
  seul fichier, écrit d'un coup, donc ni duplication ni perte après un arrêt brutal (§17).
- Toute donnée persistante porte un **numéro de version** pour pouvoir migrer ; ne jamais écrire un format sans lui.
- Ne pas garder d'objets sortis d'un inventaire dans une `SavedData` sans les playerdata de leur propriétaire : un arrêt brutal
  les double (piège documenté dans la base de connaissances).

## 7. Mixins

- Configuration : `src/main/resources/erinium_roleplay.mixins.json`, paquet `fr.eriniumgroup.roleplay.mixin`
  (`client` pour ceux qui visent des classes client). Sept mixins clients : quatre pour MCEF (§11),
  `CefDownloadMixin` (`ClientPackSource.<clinit>`), `CefInitMixin` (`Minecraft#setScreen`), `CefRenderUpdateMixin`
  (boucle de messages CEF par image) et `CefWindowsShutdownMixin` (`Minecraft#close`), `PlayerInfoMixin` (skin et
  modèle des joueurs qui ont un personnage, §15), `PlayerRendererMixin` (seconde couche du skin masquée, manches à la
  première personne, §17) et `PlayerModelMixin` (jambes sous une jupe : pas raccourci, genoux joints assis, §17). Le contenu d'essai a sa propre
  configuration (`erinium_roleplay.devcontent.mixins.json`), passée au seul run `clientProbe`.
- Connexion par mot de passe (§13) : `auth.EntityTriggerMixin` (`Entity#isIgnoringBlockTriggers` : une session gelée ne
  déclenche ni plaque ni fil-piège), `auth.PlayerListAuthMixin` (`PlayerList#canPlayerLogin`, refus d'un pseudo ; `placeNewPlayer`,
  ouverture de la session) et `auth.PlayerDataStorageMixin` (`PlayerDataStorage#save`, jamais d'écriture pour un joueur gelé).
- Connexion au serveur : `network.ConnectionReadMixin` (`Connection#setProtocol`) redemande la lecture après chaque changement
  d'état. Sans lui, Minecraft 1.20.1 peut cesser de lire et laisser un joueur sur « Connexion au serveur… » : il coupe la
  lecture depuis le fil qui envoie et la rétablit depuis le fil réseau, et les deux peuvent se croiser. Gardé par
  `ConnectionGameTests`.
- `compatibilityLevel` = **`JAVA_16`** (Mixin embarqué par Forge 47 ; `JAVA_17` produit un avertissement).
- La refmap est produite par MixinGradle ; `reobfJar` la remappe. Le manifeste du jar déclare `MixinConfigs`.
- Un mixin ajouté se valide **en lançant** `runServer` (et `runClient` s'il est client) : la compilation passe même quand
  la cible n'existe pas ou n'est pas transformable.
- Un mixin sur une classe d'une bibliothèque chargée hors du jeu (ex. Brigadier) ne s'applique pas : réflexion à la place.

## 8. Dépendances et API tierces

Dépendances câblées :

| Dépendance | Comment | Licence |
|---|---|---|
| **WorldEdit 7.2.15** (mod) | obligatoire, **jamais dans notre jar** : jar lu dans `sourcemodforintegration/worldedit/`, déclaré dans `mods.toml` | GPL-3 |
| Cœur de **WorldGuard** 7.0.x | sources copiées dans `src/worldguard/`, compilées dans le jar (voir §12) | LGPL-3 |
| **erinium_rank_renewed** 1.0.1 (mod) | **facultatif**, jamais dans notre jar ; dépôt Maven de Killian (voir §16) | projet de Killian |
| SquirrelID 0.3.2, SnakeYAML 2.0 | fusionnés dans le jar (`embed`) | LGPL-3, Apache-2.0 |

Usage de `com.sk89q.worldedit.forge` : limité à la protection des zones (`protection/adapter/`, `protection/platform/`,
`protection/command/`). Ailleurs, seule l'API neutre de WorldEdit (`com.sk89q.worldedit.*`) est permise.

Pour en ajouter une :

1. Déclarer son dépôt dans `repositories {}` avec `content { includeGroup '…' }` (jamais `exclusiveContent`).
2. La déclarer dans `dependencies {}` : `compileOnly fg.deobf(…)` si le mod reste facultatif, `implementation fg.deobf(…)`
   si elle est obligatoire ; noter la version dans `gradle.properties` (ASCII seulement).
3. Si obligatoire, l'ajouter dans `mods.toml` (`[[dependencies.${mod_id}]]`, plage de versions lue sur le jar réel).
4. Isoler son usage dans un seul paquet (`<fonctionnalité>/compat/<mod>/`) pour que le reste ne la nomme jamais.

Candidats déjà identifiés (non décidés) :

| Besoin | Piste |
|---|---|
| Édition du monde, extension de la carte | WorldEdit 7.2.15 (`sourcemodforintegration/worldedit/`, API : https://worldedit.enginehub.org/en/latest/api/) |
| Entités et véhicules animés | GeckoLib 4 |

### Licences des sources tierces

- **WorldGuard** (LGPL-3) est repris : ses sources modifiées doivent rester disponibles à qui reçoit le jar, avec la
  licence (`META-INF/licenses/worldguard/`) et la liste des écarts (`src/worldguard/UPSTREAM.txt`).
- **WorldEdit** (GPL-3) reste un mod séparé, mais le nôtre se lie à lui. La licence du mod (`All Rights Reserved` dans
  `gradle.properties`) et la façon de remplir ces deux obligations sont **à trancher avec Killian avant toute
  distribution à des joueurs**.

## 9. Carte

Carte retenue : **Colorado River v1.0** (ville moderne, 1.7.10, convertie en 1.20.1 par Killian). Zip source :
`C:\Users\killi\OneDrive\Map minecraft\Colorado River\`. Seule l'île de la ville existe ; l'extension se fait à la main.
La carte décompressée va dans `maps/` (non versionné) ou dans `run-server/world`, jamais dans `src/`.

## 10. Build, lancement, tests

| Besoin | Commande |
|---|---|
| Compiler + tests + jar remappé (`build/libs`) | `.\gradlew build` |
| Tests unitaires seuls | `.\gradlew test` |
| Client de développement | `.\gradlew runClient` |
| Second client (multijoueur) | `.\gradlew runClient2` |
| Serveur de développement | `.\gradlew runServer` |
| GameTests | `.\gradlew runGameTestServer` |
| Génération de données | `.\gradlew runData` |
| Captures de l'affichage des régions (client, sous le verrou) | `.\gradlew runClientRegions` |
| Banc de cadence des pages web (sous le verrou de lancement) | `powershell -File tools\Lancer-Probe.ps1` |
| Parcours de connexion avec un vrai client (fenêtre, sous le verrou, `-Sensible`) | `tools\Banc-Fenetre.ps1 -Banc auth` (`runClientAuth`, verdict `run-auth/auth.json`) |
| Vêtements à l'écran avec un vrai client (fenêtre, sous le verrou, `-Sensible`) | `tools\Banc-Fenetre.ps1 -Banc clothing` (`runClientClothing`, images `run-clothing/screenshots`, verdict `run-clothing/clothing.json`) |
| Essai à deux joueurs : serveur dédié hors ligne et deux vrais clients, filmés (sous le verrou, `-Sensible`) | `tools\Banc-Duo.ps1` (`runServerDuo`, `runClientDuoA`, `runClientDuoB`, verdicts `run-duo-*/duo*.json`) |
| Reconnexion par adresse : serveur dédié hors ligne et un vrai client (sous le verrou, `-Sensible`) | `tools\Banc-Reconnexion.ps1` (`runServerRetour`, `runClientRetour`, verdict `run-retour-client/retour.json`) |

Options : `-PjvmXmx=2G` (plafond mémoire du jeu), `-PjvmCpus=8` (processeurs vus par Java, pour les essais automatiques),
`-PgameArgs="--width 1280 --height 720"`, `-Pclient2Nom=<nom>`.
Le daemon Gradle est désactivé : les builds sont lents, c'est normal. Ne pas recompiler pendant qu'un Minecraft de
développement tourne (il plante plus tard sur un `NoClassDefFoundError`).

Pyramide de preuve : tests unitaires (logique pure) → GameTests (comportement dans un monde) → `runServer` / `runClient`
(chargement réel, mixins, affichage). Une compilation seule ne prouve rien pour un mod Forge.

## 11. Pages web (MCEF)

Tous les GUI du mod seront des pages Chromium (décision de Killian, 2026-12-12 ; exceptions seulement si trop pénibles).

- **Emplacement** : `client/web/mcef/` (sources de MCEF 2.1.6, LGPL-2.1, voir `THIRD_PARTY.md`), mixins dans `mixin/client/`.
  **Règle d'isolation** (gardée par `McefIsolationTest`) : rien hors de `client/` et de `mixin/client/` ne référence `org.cef`
  ni `client.web.mcef`. Le code commun n'en sait rien.
- **java-cef** : le nom de paquet `org.cef.*` est lié aux symboles JNI du natif ; ses classes sont copiées de **notre fork**
  (`github.com/JLSkyzer/erinium-java-cef`, branche `erinium/2.1.6`, issu de CinemaMod/java-cef) dans le source set `jcef`
  par `tools/Synchroniser-JavaCef.ps1`, qui note le commit du fork dans `src/jcef/java-cef-commit.txt` (lu par MCEF pour
  choisir les natifs). Le fork ajoute `setWindowlessFrameRate`/`getWindowlessFrameRate` (JNI) : le plafond de 30 images par
  seconde des pages était le défaut de CEF, jamais modifié par java-cef. Il ajoute aussi `sendExternalBeginFrame` et
  `setExternalBeginFrameForNewBrowsers` (pilotage externe des images, utilisé par le mode 120).
- **Natifs** : compilés par la CI du fork (Release GitHub, un asset par plateforme, tag `natifs-<commit du fork>` : GitHub refuse un
  tag de 40 caractères hexadécimaux ; pas de copie Maven, un envoi de plus de 100 Mo y échoue en 413). Le mod les télécharge
  (`download-mirror`) ; `skip-download=true` coupe tout réseau (essais). Installation tout ou rien : le SHA-256 réel de
  l'archive est comparé à la somme publiée, la somme n'est enregistrée qu'après une extraction réussie, et sans réseau des
  natifs déjà installés servent quand même (`MCEFDownloader.nativesInstalled`). Toute erreur du fil d'installation déclare
  MCEF en échec au lieu de laisser le jeu sur l'écran de téléchargement.
- **Cadence** : `GuiFrameRate` (30, 60 ou 120, défaut 60), clé `gui-frame-rate` de `config/mcef/mcef.properties`,
  `MCEF.setGuiFrameRate(...)` à chaud pour 30 et 60. **Le 120** passe par le pilotage externe des images (le jeu demande une
  image à Chromium à chaque 1/120 s, `ExternalFramePacer` + `CefRenderUpdateMixin`) et la composition logicielle de Chromium
  (CEF plafonne à 60 en composition GPU, `docs/etudes/mcef-120fps.md`) : il se décide au démarrage du jeu (changer de mode
  exige un redémarrage, `MCEF.needsRestartForGuiFrameRate()`) et coûte environ 1,5 cœur de plus (mesuré sur une petite page). La cadence d'un navigateur se pose à sa première
  peinture, quand le rendu hors écran existe à coup sûr (mesuré : 60,0 peintures/s à 60). Mesure réelle : `MCEFBrowser#getPaintsPerSecond()`.
- **Écran et pont** : `client/web/WebScreen` affiche une page plein écran (souris, molette, clavier ; Échap ferme ;
  un message tant que Chromium n'est pas prêt) et appelle `window.erinium.recevoir(...)`. La page parle au jeu par
  `window.cefQuery` (`WebBridge`), qui **ne répond qu'aux pages `mod://` du mod** (`WebPages`). Le routeur doit être
  ajouté au client CEF avant la création du navigateur.
- **Pièges d'une page en jeu** : Entrée n'envoie aucun caractère (la reconnaître à la touche, `keydown`) ; pas de
  `<dialog>` modale ; tout texte venu du serveur est échappé avant d'entrer dans le document.
- **Preuve** : `tools/Lancer-Probe.ps1` (client sans monde, `run-probe/`) écrit `probe.json` et un film `videos/` ;
  `tools/Banc-Fenetre.ps1 -Banc page` (sur le mini PC) éprouve le pont puis la page des régions dans un monde.

## 12. Protection des zones

WorldGuard porté sur Forge : le cœur de WorldGuard (régions, priorités, flags, propriétaires, commandes `/rg`) est repris tel
quel ; tout ce que le plugin demandait à Bukkit est réécrit dans `protection/`.

```
protection/
├── ProtectionFeature.java   branchement, cycle de vie avec le serveur
├── platform/                ce que le cœur attend d'une plateforme (mondes, sauvegarde, réglages, sessions)
├── adapter/                 joueurs, permissions, profils, clés de monde
├── command/                 /rg : les commandes du cœur raccordées à Brigadier
├── logic/                   ProtectionGuard (la question « est-ce permis ici ? »), règles par famille, FlagStatus
├── event/                   un gestionnaire par famille : construction, explosions, entités et pistons, environnement,
│                            apparitions, distributeurs, sessions, déplacements, état du joueur, parole, commandes et
│                            envoi des régions à afficher
├── network/                 paquets de l'affichage des régions et de la page de gestion
├── page/                    page de gestion : état envoyé, actions, suivi des pages ouvertes
└── client/                  touches (F6, F7), relais de la page et dessin des régions dans le monde
```

- Tout gestionnaire passe par `ProtectionGuard` : `canBuild` (appartenance + flags, les opérateurs passent outre), `allows`
  (flags seuls), `canPvp` (les opérateurs n'y échappent pas), `allowsFrom` (geste d'une machine depuis sa zone).
- Une région vaut pour **une dimension** : WorldEdit Forge donne le même nom à toutes, la clé passe par `WorldKeys`.
- Les joueurs fictifs (machines) sont soumis aux régions (`regions.fake-player-build-override: false`, contrairement au plugin).
- Une explosion est jugée comme une construction (droits du joueur qui l'a provoquée, sinon zone d'où elle part), les
  flags d'explosion l'interdisant en plus. Un `regions.yml` illisible fait refuser tout geste dans ce monde (sauf aux
  opérateurs) et n'est jamais réécrit.
- Droits : `worldguard.*`, par les rangs de `erinium_rank_renewed` ou à défaut l'opérateur de niveau 2 (§16).
- Là où Forge ne publie pas d'événement, un mixin (`mixin/protection/`, une classe par besoin, raison en tête).
- Une **source** qui n'est pas un joueur (distributeur, projectile, eau, feu) est jugée depuis sa case d'origine
  (`ProtectionGuard.allowsFrom`, `originOf`).
- Forge n'annonce pas les déplacements : `MovementHandler` les relit à la fin de chaque tick et ramène le joueur refusé ;
  les téléportations se reconnaissent au compteur du serveur (mixin accesseur). Les sessions (`ForgeSessionManager`)
  portent les flags qui suivent le joueur (mode de jeu, soins, heure, météo), avancées une fois par seconde.
- Refuser ne doit jamais **détruire** ce qui existait : une entité admise porte la marque `erinium_roleplay:admitted`
  (disque, monture d'un joueur, portail, `/tp`) et n'est plus jugée à son retour ; le remontage à la connexion échappe à la
  protection (mixin), car vanilla détruit la monture s'il échoue.
- Un suivi par tick passe par `TickGuard` : une exception est journalisée au lieu d'arrêter le serveur.
- Sur un chemin chaud (tick aléatoire, liquide, plaque, faim), la région n'est interrogée que si vanilla allait agir.
- Tout ce qu'une personne lit en jeu est une clé de traduction, `/rg` compris (§14).
- **Affichage des régions** (F7) : le serveur choisit les régions que le joueur a le droit de voir (`logic/RegionViewRules` :
  staff tout, sinon les siennes, 128 blocs, 100 au plus) et les renvoie quand la liste change, au plus une fois par
  seconde ; le client dessine leurs traits sans test de profondeur ni brouillard (`logic/RegionOutline`), range à l'écran
  les noms qui se recouvriraient (`logic/LabelLayout`) et liste en haut à gauche les régions où l'on se trouve
  (« Ici : … »). La sélection WorldEdit n'est pas dessinée (mod externe).
- Les bancs de développement (`ProbeConfig.discret()`) n'écoutent ni la souris ni le clavier de la machine (mixins
  `BancSans*` de `src/devcontent`) : un banc qui doit appuyer sur une touche passe par `KeyMapping.click`.
- **Page de gestion** (F6, `html/regions/`) : le serveur choisit la vue (opérateur de niveau 2 : staff ; sinon les
  régions dont on est propriétaire) et **revalide chaque demande** (`logic/PageRules`, `logic/OwnerAccess`), 10 par
  seconde et par joueur au plus. La page n'applique rien : elle demande, `page/RegionPageActions` agit par le cœur de
  WorldGuard (mêmes lecteurs de valeurs que `/rg flag`) et l'état est renvoyé quand il change, une fois par seconde au
  plus. Un accès réglé par le staff reste verrouillé pour le propriétaire. Thèmes des flags :
  `html/regions/catalogue.js` (un essai exige que chaque flag appliqué y soit ; leurs noms sont des clés `cadastre.page.*`). Spec :
  `docs/superpowers/specs/2026-12-13-page-regions-design.md`.
- Ce que chaque flag applique, et les limites : `docs/protection-flags.md`.
- Preuve : les GameTests de `src/devcontent/.../dev/gametest/` jouent les gestes avec des joueurs fictifs dans un serveur,
  et avec `SimulatedPlayer` (vrai `ServerPlayer` à connexion en mémoire) pour ce qui exige un joueur connecté.

## 13. Connexion par mot de passe

Un serveur en mode hors ligne (« crack ») ne prouve pas qui se connecte : le pseudo seul ouvre tout. Le module `auth/` demande
un mot de passe avant que le joueur puisse agir. Conception : `docs/superpowers/specs/2026-12-16-connexion-mot-de-passe-design.md`.

- **Activation** : `AuthConfig.active(server)`, réglage `mode` de `erinium_roleplay-auth.toml` (`AUTO` : serveur dédié avec
  `online-mode=false` ; `ON` ; `OFF`). Éteint, le module n'a aucun effet. Le journal de démarrage dit s'il est actif et pourquoi.
- **Comptes** : `<serveur>/erinium_roleplay/auth/accounts.json` (hors monde, `format-version`), PBKDF2-HMAC-SHA256 à 600 000
  itérations. Un fichier illisible n'est jamais écrasé : le module se bloque (résultat `BLOCKED`) jusqu'à réparation par le staff.
- **Session** (`AuthSession`) : état porté par la connexion réseau (attribut Netty), pas par le joueur. Gelée tant qu'elle
  n'est pas authentifiée : `AuthGate` (liste blanche Netty : seuls les paquets 20 à 29 du canal du mod passent, plus ceux sans
  lesquels la connexion tomberait), `core/hold/HoldGuard` (gestes, chat, commandes, dégâts reçus et donnés, ramassage, conteneurs),
  maintien en place (`core/hold/PlayerHold`) et les trois mixins du §7. Un joueur gelé n'écrit aucun état persistant. Délai de
  300 s (renvoi `auth.kick.timeout`), au plus 2 sessions en attente par adresse.
- **Pseudos** : refusés à l'arrivée (`AuthFeature#refusal`) s'ils sont invalides, d'une autre casse que le compte, ou déjà
  portés par un joueur connecté. Un squatteur gelé est remplacé par le vrai propriétaire.
- **Essais** (`AttemptPolicy`) : verrou par couple pseudo-adresse et par adresse, délais croissants ; `/auth unlock` le lève.
- **Staff** : `/auth create|reset|unlock <pseudo>` (droits du §16 pour un joueur connecté, ou console) ; le mot de passe provisoire est tiré au
  hasard, montré à l'auteur seul, jamais journalisé (depuis la console, la sortie console est le journal : préférer le jeu).
  `/motdepasse` : un joueur connecté change le sien (page fermable).
- **Reconnexion par adresse** (`auth/logic/RememberRules`, `AuthService#resume`) : une session arrivant de l'adresse d'où le
  mot de passe a été saisi, dans les `rememberAddressHours` heures (24 ; 0 éteint), est libérée à l'arrivée sans page, avec
  un message qui cite `/deconnexion`. Ce qui le refuse : adresse de boucle locale, inconnue (`local:`, canal d'essai) ou
  portée par la machine du serveur ; mot de passe à changer ; pseudo d'une autre casse ; verrou d'essais ; adresse retenue
  par plus de `rememberMaxAccountsPerAddress` comptes (1) ; fichier illisible. Les refus de pseudo et les bannissements
  passent avant (le joueur n'est pas placé). Le délai court depuis le mot de passe : une reconnexion ne le prolonge pas, et
  le réglage du moment s'applique aux adresses déjà retenues (c'est l'heure de saisie qui est gardée, pas une échéance).
  L'oubli (`/deconnexion`, `/auth reset`) vaut en mémoire avant d'être écrit. `/wipe` (personnage) n'y touche pas.
  Fichier des comptes en `format-version` 2 (`rememberedAddress`, `rememberedAt`) ; la 1 est lue et copiée en
  `accounts.v1.json` avant sa première réécriture ; un jar plus ancien se bloquerait sur la 2.
  **Derrière un proxy, un tunnel ou une redirection qui masque l'adresse réelle** : `rememberAddressHours = 0` (la règle du
  partage ne protège qu'à partir du deuxième compte retenu à l'adresse commune).
- **Page** (`html/auth/`, `auth/client/AuthPage`) : page MCEF **non fermable** tant que la session est gelée (`WebScreen#closable`),
  qui revient d'elle-même si un autre écran la remplace. Aucun texte dans la page : le client lui envoie les clés
  `auth.page.*` déjà traduites (`AuthPageKeys`). « Mot de passe oublié » = demander une réinitialisation au staff.
  La touche Entrée est écoutée par la page (MCEF n'envoie pas de retour chariot). Le joueur gelé n'est jamais enfermé : un
  bouton « Quitter le serveur » (action `quit`) fait ce que fait le menu pause ; sans navigateur, Échap quitte.
- **Saturation** : pool de calcul à file bornée (2 fils, 32 places, refus immédiat `BUSY` au-delà) ; quota d'inscription par
  adresse pris à la réservation et rendu si le compte n'est pas créé ; inscription d'une session déjà fermée abandonnée avant
  le calcul ; au plus `AuthSession.MAX_REQUESTS` demandes par session (au-delà : renvoi) ; paquets jetés par `AuthGate` libérés
  (sinon fuite de tampons). Un changement de mot de passe ne s'applique que si le compte est resté celui qui a été vérifié
  (`AccountStore#replaceIfCurrent`, qui compare le mot de passe) : un `/auth reset` du staff n'est jamais défait par un
  changement en vol, et un oubli d'adresse n'est jamais défait par une écriture en vol.
- **Langues** : tout texte vu par le joueur est une clé de traduction fr + en ; `LangParityTest` et `AuthPageTextTest`
  échouent si une clé manque, si un texte est resté dans l'autre langue ou si la page contient du texte en dur.
- **Preuves** : tests unitaires (règles, hachage, politique, service, paquets, textes), GameTests (`AuthGateGameTests`,
  `AuthFreezeGameTests`, `AuthLoginGameTests`, `AuthCommandGameTests`, `AuthRememberGameTests`), `runClientAuth` (vrai client,
  vraie page) et `tools\Banc-Reconnexion.ps1` (serveur dédié et vrai client : retour sans page).
- **Chat sortant** : une session gelée ne reçoit ni discussion, ni message privé, ni message système (retours diffusés aux
  opérateurs compris). `AuthGate` retient les paquets système et de chat déguisé ; `FrozenChatMixin` arrête la discussion des
  joueurs avant son envoi, pour ne pas dérégler la chaîne de signatures.
- **Limites connues** : une session gelée reçoit encore le reste du trafic sortant (titres, barre d'action envoyée par
  `/title`, liste des joueurs, monde alentour) pendant au plus 5 minutes ; pas de repli
  natif si Chromium n'est pas prêt (Échap quitte, le délai expulse) ; configuration de production (serveur dédié hors ligne +
  deux vrais clients de même pseudo) non essayée de bout en bout ; `PlayerAdvancements` et
  `ServerStatsCounter` d'une session gelée réécrivent encore leurs fichiers (contenu inchangé). Reconnexion par adresse :
  quelqu'un derrière la même adresse publique (foyer, école, opérateur mobile) peut prendre pendant le délai le pseudo d'un
  compte seul retenu à cette adresse ; les comptes du staff ne sont pas traités à part.

## 14. Langues (français et anglais)

Tout texte lu par une personne en jeu suit la langue de son Minecraft (toute autre langue retombe sur l'anglais).
Conception : `docs/superpowers/specs/2026-12-17-langues-design.md`.

- **Le serveur n'envoie que des clés et leurs arguments** : `Component.translatable` dans le mod, `util/Texts`
  (`TranslatableComponent` de WorldEdit) dans le cœur de WorldGuard, chaque retouche étant notée dans
  `src/worldguard/UPSTREAM.txt`. Une erreur de commande est une `TranslatedCommandException` (une
  `RuntimeException`) : l'ancien `CommandException` perd la clé dans les tâches de fond.
- **Les pages ne contiennent aucun texte** : le client leur donne un dictionnaire (`client/web/PageTexts`), le serveur
  leur envoie des clés.
- **Clés** : `cadastre.page.*` (page des régions), `auth.*`, `protection.*` (refus et avis), `rg.*` et `wg.*`
  (commandes et messages repris de WorldGuard), `character.*`, `clothing.*`. Fichiers :
  `assets/erinium_roleplay/lang/fr_fr.json` et `en_us.json`. Les noms des vêtements, coloris, tenues et emplacements
  (`clothing.erinium_roleplay.*`) sont **générés** dans `assets/erinium_roleplay_clothing/lang/` par le convertisseur :
  ne pas les écrire à la main (`ClothingCatalogFileTest` vérifie qu'ils y sont tous, dans les deux langues).
- **Restent en anglais** : la console et les journaux ; `/wg` et ses rapports (non branchées en jeu, un GameTest échoue
  si elles le deviennent). Restent tels quels : les noms qu'on tape et les textes saisis par le staff.
- **Gardiens** : `LangParityTest` (mêmes clés et mêmes arguments dans les deux langues, rien de resté dans l'autre) ;
  `RawTextTest` (aucun texte brut dans `src/main/java` et `src/worldguard`, liste blanche justifiée, et toute clé
  nommée dans les sources existe) ; GameTests `RegionTextGameTests` (les messages reçus sont des clés) ;
  `runClientLangues` (vrai client, français puis anglais, clés restées brutes notées dans `run-langues/langues.json`).
  Un nouveau texte s'ajoute dans les deux fichiers de langue en même temps que le code qui le nomme.

## 15. Personnage, apparence et carte d'identité

Après le mot de passe, un joueur fabrique son personnage : apparence, identité, carte. Conception :
`docs/superpowers/specs/2026-12-24-personnage-design.md` ; plan : `docs/superpowers/plans/2026-12-24-personnage.md`.

- **Activation** : `CharacterConfig.active(server)`, réglage `mode` de `erinium_roleplay-character.toml` (`AUTO` : serveur
  dédié ou jeu installé ; `ON` ; `OFF`). `character/` ne connaît pas `auth/` : il écoute `core/event/PlayerReadyEvent`
  (joueur libre d'agir) et ajoute son propre motif de retenue à `core/hold/PlayerHold`. `CharacterResetEvent` annonce un
  `/wipe` à qui veut effacer ses données.
- **Parcours** (`CharacterService`, serveur seul juge) : `CREATING` → `PLAYING` ; `CHOOSING` quand le compte a plusieurs
  emplacements ; `EDITING` après `/adminskin`. La page ne décide de rien : chaque demande est rejugée contre l'étape, le
  catalogue (`Catalog#problem`) et les règles d'identité (`logic/IdentityRules` : 18 à 90 ans, noms, taille, homonymes).
- **Données** : `data/CharacterData` (`SavedData` `erinium_roleplay_characters`, `VERSION` 1) : par compte, les emplacements
  (1, jusqu'à 8), le personnage actif, les personnages (identité, apparence, numéro de carte `ER-000001`) et les
  identifiants des personnages effacés (`wiped`). Des données d'une version plus récente sont gardées telles quelles et
  bloquent la création.
- **Apparence** (`appearance/`) : `Catalog` lit `assets/erinium_roleplay/appearance/catalog.json` ; `SkinComposer` empile les
  calques en un skin 2048 × 2048 teinté (`TintRamp`, identique à l'outil Python du pack ; visage de 256 × 256) ;
  `HairModel` tourne les cuboïdes des coiffures (atlas 2048, 32 texels par unité comme la peau) en faces dans le repère de la tête. Rien n'est stocké en
  image : le serveur envoie l'apparence (JSON), chaque client compose ses textures (`client/AppearanceTextures`, hors du
  fil de rendu, mipmaps que les types de rendu ne défont pas ; `client/RecentCache` ne libère que ce qu'on ne voit plus).
  Un skin net pèse 22 Mio sur la carte graphique, chaque pièce de coiffure nette aussi (calcul) : ils sont réservés aux
  portraits et aux joueurs à moins de 10 blocs, les autres ont la version 512. Des calques de peau lus, on ne garde que
  le rectangle peint.
- **Images du pack** : `tools/Convertir-Apparence.py <pack>` recrée `appearance/` et les vignettes ; le pack courant est
  `sourceapparence/pack-v4` (non versionné), dont les `outils/` repeignent la peau et les cheveux.
- **Rendu** : `mixin/client/PlayerInfoMixin` (skin et modèle « default » des joueurs qui ont un personnage),
  `client/HairLayer` (cheveux masqués sous un casque d'armure ou un chapeau, ou coupés sous lui ; barbe et moustache
  gardées). Ce qu'un joueur a sur lui passe par `client/Dresser` (§17).
- **Pages** (`html/character/`, `client/CharacterScreen`) : page MCEF transparente, non fermable, par-dessus un studio dessiné
  par le jeu ; la page dit où placer chaque personnage (`view`), rendu par Minecraft.
- **Carte d'identité** (`item/IdentityCardItem`) : clic droit pour la regarder, clic droit sur un joueur à 5 blocs au plus
  pour la lui montrer. Elle ne vaut que tant que son personnage existe (`CharacterData#issued`).
- **Données illisibles** : fichier ou entrée abîmés bloquent la création ; rien n'est écrit par-dessus.
- **Staff** (un droit par commande, §16) : `/adminskin <joueur>` rouvre au joueur son éditeur, `/wipe <joueur>`,
  `/personnage emplacements <joueur> <n>`, `/personnage carte <joueur>`.

## 16. Droits et rangs

Les droits du staff passent par `erinium_rank_renewed` (mod de Killian, **facultatif**) quand il est là ; sans lui, ou tant
qu'il n'a chargé aucun rang, les niveaux d'opérateur d'avant valent toujours.

- `core/rights/` : `Right` (chaque droit, son nœud et le niveau d'opérateur qui le donne par défaut), `Rights` (la seule
  porte : `has`, `allows` pour les commandes, `number`, `groups`), `RankRights` (la seule classe qui nomme
  `fr.eriniumgroup.api`, chargée seulement si le mod est présent), `Nodes` (noms de nœuds que l'API accepte).
- Un nœud posé sur un joueur ou un rang l'emporte sur le niveau d'opérateur, dans les deux sens ; la console et les blocs de
  commande ne sont pas concernés.

| Nœud | Ce qu'il ouvre | Sans rang |
|---|---|---|
| `erinium_roleplay.auth.create` / `.reset` / `.unlock` | `/auth …` | niveau 3 |
| `erinium_roleplay.character.adminskin` / `.wipe` | `/adminskin`, `/wipe` | niveau 2 |
| `erinium_roleplay.character.set_slots` / `.card` | `/personnage emplacements`, `/personnage carte` | niveau 2 |
| `erinium_roleplay.character.slots` (nombre) | emplacements de personnage, jusqu'à 8 | 1 |
| `erinium_roleplay.clothing.give` | `/vetement donner`, `/vetement tenue` | niveau 2 |
| `erinium_roleplay.region.command` | `/rg` | niveau 2 |
| `erinium_roleplay.region.staff` | rôle « staff » de la page des zones | niveau 2 |
| `worldguard.*` | les droits de WorldGuard, un par un | niveau 2 |

Le rang d'un joueur est aussi son **groupe** au sens de WorldGuard : `/rg addmember <région> g:<rang>`. Le jar de
`erinium_rank_renewed` vient du dépôt Maven de Killian (`build.gradle`), version dans `gradle.properties` ;
`-PsansRangs` lance le jeu sans lui.

## 17. Vêtements, et un inventaire par personnage

Partie du personnage : branchée par `CharacterFeature`.

### Vêtements (`character/clothing/`)

Conception : `docs/superpowers/specs/2026-12-26-vetements-design.md`.

- **Catalogue** : `ClothingCatalog.get()` lit `assets/erinium_roleplay/clothing/catalog.json`, produit par
  `tools/Convertir-Vetements.py` ; serveur et client ont le même. Vingt-deux emplacements (`ClothingSlot`, avec leur rang
  de superposition).
- **Règles** (`logic/WearRules`, pures) : sexe, place occupée (salopette, robe), incompatibilités, conflits. Rien n'est
  jamais retiré ni échangé tout seul : la pose est refusée avec sa raison. `drawn` donne les pièces à dessiner, par rang.
- **Porté** : `data/Wardrobe`, capacité de 22 cases attachée au joueur, `version` 1, dans ses playerdata, recopiée à la
  mort. Illisible (version plus récente) : réécrite telle quelle, menu refusé. Objet `erinium_roleplay:clothing`
  (NBT `piece`, `variant`).
- **Menu** (`menu/ClothingMenu`) : cases 0 à 21 la garde-robe (ordre de `ClothingSlot`), puis l'inventaire et la barre.
  `ClothingFeature.open` refuse un joueur retenu, mort ou spectateur. La place de chaque chose est dans
  `menu/WardrobeLayout` (sans Minecraft, essayée : tout tient dans 320 × 240, rien ne se recouvre, de la tête aux pieds).
- **Écran** (`client/ClothingScreen`, natif et non une page web) : vêtements à gauche du personnage, accessoires à droite,
  inventaire dessous ; l'aperçu (un `PortraitPlayer` avec la tenue des cases, sans attendre le serveur) se tourne en
  glissant ; la case d'une pièce en main ou survolée se colore ; le refus du serveur s'affiche au pied du personnage.
- **Accès** (`client/WardrobeKeys`) : touche V (modifiable), aussi depuis l'inventaire et pour refermer ; bouton sur
  l'inventaire de survie et l'onglet inventaire du créatif ; bouton de retour. Rien ne s'ouvre tant qu'un objet est tenu
  au curseur (il serait perdu).
- **Objets** : modèle `builtin/entity`, `client/ClothingItemRenderer` dessine l'icône `clothing/icons/<pièce>/<coloris>.png`
  (à plat, en inventaire, en main et au sol). Quatre onglets créatifs par partie du corps (`ClothingGroup`) ; la recherche
  du créatif trouve par nom, emplacement et coloris (lignes d'infobulle).
- **Réseau** : la tenue de chaque joueur part à tous quand elle change, au plus une fois par tick, et aux arrivants ; le
  client la range dans `client/ClothingStore`, ainsi que le dernier refus.
- **Tenue de départ** : `config/erinium_roleplay-clothing.toml` (`start.male`, `start.female`, entrées `piece#coloris`).

#### Affichage

- **Ce qu'une tenue change** (`look/`, sans Minecraft, vérifié contre les outils du pack) : `Look.of(tenue)` donne, une
  fois par tenue, les calques à peindre, les sous-vêtements (tous retirés par `hidesUnderwear`, ceux du bas du buste
  sous un pantalon), les cheveux (cachés ou coupés), la loi des jupes (`SkirtLaw`) et les volumes (`Geometry`, resserrés
  par `Tighten`, teintés par `ClothTint`). `ArmorCover` dit ce qu'une armure masque. Les vecteurs d'essai viennent de
  `tools/Generer-VecteursAffichage.py <pack>`, à relancer si le pack change.
- **Textures** : la peau habillée est composée avec l'apparence (`client/AppearanceTextures`), les volumes à part, une
  par pièce et coloris (`clothing/client/ClothingTextures`, sur deux fils à elles). Nettes à moins de 10 blocs, réduites
  sinon ; libérées par `RecentCache` (les volumes selon leur poids : 384 Mio nets, 128 Mio réduits) ; leurs noms
  resservent (`ComposedTexture`).
- **Changement de tenue** (`client/Dresser`) : l'ancienne reste à l'écran tant que la nouvelle n'est pas complète.
- **Dessin** : `clothing/client/ClothingLayer` attache chaque volume à son os ; les pans `skirt_front` et `skirt_back`
  pivotent à la hanche d'après les jambes (assis, ils suivent les cuisses). Avec une jupe, `PlayerModelMixin` raccourcit
  le pas et joint les genoux de qui est assis (sinon les jambes sortent par les côtés et montrent la peau peinte en sombre
  sous la jupe) ; les manches et les gants à la première personne passent par `PlayerRendererMixin`.
- **Portraits** : `PortraitPlayer` porte aussi une tenue (`outfit`) ; le choix du personnage et la carte d'identité la
  montrent. Pour un aperçu ailleurs : un `PortraitPlayer` avec `appearance` et `outfit`, dessiné par
  `InventoryScreen.renderEntityInInventory`, ou `minecraft.player` tel quel.

### Un inventaire et une position par personnage (`character/state/`)

- **Propre à chaque personnage** : inventaire (armure, main secondaire, case choisie), coffre de l'Ender, vêtements,
  position, dimension, vie, absorption, faim, expérience, effets, air, feu, point de réapparition. Ni mode de jeu ni
  droits ; les données d'autres mods restent communes au compte.
- **Stockage** : `erinium_roleplay:characters` dans les données persistantes du joueur (`PlayerPersisted`), `version` 1 :
  `live` (le personnage dont les affaires sont sur le joueur) et `states` (les autres). Illisible : rien n'est changé.
- **Changement** (`CharacterStates.switchTo`, depuis `CharacterService#play` seul) : fermer ce qui est ouvert, ranger
  l'état sous `live`, reprendre le nouveau. Jamais joué : inventaire vide, vie et faim pleines, point d'apparition du
  monde, carte et tenue de départ. Dimension disparue : point d'apparition. `core/event/PlayerRelocatedEvent` prévient la
  protection des zones que ce n'est pas un déplacement à juger ; `PlayerHold.suspend` empêche nos gardes de l'annuler.
- **Joueur d'avant** (des personnages, pas de `live`) : ce qu'il porte va au personnage actif.
- **`/wipe`** : les états des personnages effacés, et l'inventaire du joueur s'il était à l'un d'eux, sont détruits tout
  de suite, ou à la prochaine entrée ou réapparition. Module des personnages éteint : sans effet.
