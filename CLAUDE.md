# Erinium Roleplay

Mod **Forge 1.20.1** (Forge 47.4.29, Java 17, mappings `official`, Mixin 0.8.5 via MixinGradle) pour un **serveur roleplay
Minecraft** sur une ville moderne : la carte **Colorado River** (île + océan, extension à la main).
Propriétaire : Killian. Langue de travail : **français**, y compris commentaires, messages de commit et documentation.

## Démarrage de session

1. Lire `tasks/lessons.md` puis `tasks/todo.md`.
2. Lire `ARCHITECTURE.md` avant de créer ou déplacer une classe : il fixe l'arborescence, le sens des dépendances et le gabarit
   d'une fonctionnalité. Une décision qui le contredit se prend avec Killian, puis le document est mis à jour **dans le même travail**.
3. Consulter la base de connaissances `D:\BDC` (voir plus bas) avant de toucher Mixin, ForgeGradle, réseau, GameTests,
   rendu, ou un mod tiers : beaucoup de pièges Forge 47 y sont déjà documentés.

## Stack (état réel du dépôt)

- `mod_id` = `erinium_roleplay`, groupe `fr.eriniumgroup`, paquet racine `fr.eriniumgroup.roleplay`, classe `@Mod` : `EriniumRoleplay`.
- Fonctionnalités : interfaces en pages web (§ « Pages web » ci-dessous), parcours du joueur (mot de passe `auth/`,
  personnage, apparence et vêtements `character/`) et **protection des zones** (`protection/`, cœur de WorldGuard dans
  `src/worldguard/`, voir `ARCHITECTURE.md` §12). Dépendances obligatoires, jamais fusionnées dans notre jar : **WorldEdit
  7.2.15** (jar lu dans `sourcemodforintegration/worldedit/`, sans lui le build s'arrête) et, chez le joueur seulement,
  **erinium_mcef** (jar pris dans les Releases GitHub de son dépôt).
- Les GameTests sont dans `src/devcontent/java/.../dev/gametest/` (jamais dans le jar), avec leur structure vide
  générée par `tools/Generer-StructureVide.py`.
- `sourcemodforintegration/` (jar + doc d'API de WorldEdit 7.2.15) et `toreworkandaddtothemod/` (sources de WorldGuard 7.0.x)
  sont des **matériaux voulus par Killian** : ne pas les supprimer, ne pas les compiler, ne pas y modifier de fichier.
  Licences : WorldEdit GPL-3, WorldGuard LGPL-3 (voir `ARCHITECTURE.md` §8).

## Commandes (PowerShell, depuis la racine)

```powershell
.\gradlew build              # compile, tests, jar remappé dans build/libs
.\gradlew test               # tests unitaires seuls
.\gradlew runServer          # serveur de développement (dossier run-server/)
.\gradlew runClient          # client de développement (dossier run/)
.\gradlew runClient2         # second joueur (dossier run-client2/)
.\gradlew runGameTestServer  # GameTests
.\gradlew runData            # data generators -> src/generated/resources
powershell -File tools\Lancer-Probe.ps1   # banc de cadence des pages web (verrou de lancement inclus)
```

- Si le shell tombe sur le raccourci Store de Python : le vrai est `C:\Users\killi\AppData\Local\Python\bin\python.exe`.
- Scripts PowerShell : `powershell -NoProfile -ExecutionPolicy Bypass -File ...` (la politique par défaut les refuse depuis Bash).
- `.\gradlew`, pas `gradlew` : le dossier courant n'est pas dans le PATH.
- Le daemon est désactivé : les builds sont lents, c'est normal.
- `runServer` ne lit pas l'entrée standard de gradlew : un `stop` passé par un pipe n'arrête rien. Le lancer en arrière-plan,
  lire le log, arrêter la JVM de ce projet par son identifiant.
- Ne pas recompiler pendant qu'un Minecraft de développement de ce projet tourne.
- `gradle.properties` est lu en ISO-8859-1 : **ASCII seulement**, aucun accent.
- Ne jamais écrire `${` dans un commentaire de `mods.toml` (il est interprété et casse `processResources`).

## Pages web (mod `erinium_mcef`)

Tous les GUI du mod seront des pages Chromium (voir `ARCHITECTURE.md` §11). Chromium dans le jeu est un **mod à part**,
`erinium_mcef` (dépôt public `github.com/JLSkyzer/erinium-mcef`, clone de travail `M:\srv\projet\erinium-mcef`), qui sert
aussi à d'autres mods : une correction de MCEF, de java-cef ou des natifs se fait **là-bas**, puis on monte
`erinium_mcef_version` dans `gradle.properties`. Ici : `client/web/RoleplayPages` et les écrans. Banc de cadence :
`tools\Lancer-Probe.ps1 [-Cadence 60|120]`.

## Règles de code

- Français pour les commentaires et la documentation ; identifiants en anglais.
- Serveur autoritaire ; code client sous `client/` seulement ; jamais de référence à `net.minecraft.client.*` depuis du code commun.
- Mixin en dernier recours, justifié en tête de classe. `compatibilityLevel` = `JAVA_16` (pas `JAVA_17`).
- Un mixin ou un hook réseau se valide en **lançant** le jeu, pas en compilant.
- Toute donnée persistante a un numéro de version.
- Pas d'abstraction sans besoin concret ; pas de fonctionnalité ajoutée « au cas où ».

## Vérification avant de dire « terminé »

Proportionnée au changement, du plus léger au plus lourd : `.\gradlew build` (compilation + tests) → GameTests →
`runServer` / `runClient` (chargement réel). Dire précisément ce qui a été vérifié et ce qui ne l'a pas été.

## Lancer Minecraft : le verrou partagé

Plusieurs sessions lancent Minecraft sur ce PC et deux lancements simultanés peuvent le figer. Avant **tout** `runClient`,
`runClient2`, `runServer`, `runGameTestServer` : suivre les règles de `D:\verrou-minecraft\REGLES.md` (elles font foi) —
lancer par `D:\verrou-minecraft\lancer-minecraft.ps1`, qui prend et rend le verrou ; ne jamais écrire dans ses fichiers à
la main ; annoncer une heure de fin et programmer un rappel. Ne jamais arrêter la JVM d'un autre projet. Donner cette
procédure à tout sous-agent qui lance le jeu. Les builds et les tests passent aussi par le lanceur, avec `-Build`.

## Git

- Dépôt **public** `github.com/JLSkyzer/EriniumRoleplay` (code GPL-3.0-or-later, créations graphiques réservées) : aucun secret,
  aucune donnée personnelle ; commits avec l'adresse GitHub « noreply » (réglée dans le dépôt).
- Commiter ce qu'on a soi-même modifié, pas `git add -A` en aveugle ; vérifier le diff ; jamais `--no-verify` ni `--force`.
- Messages en français, à l'impératif court (`Ajoute…`, `Corrige…`), un sujet par commit.
- Ne pas versionner : dossiers `run*`, `build`, `.gradle`, `maps/`, jars exportés, état local.

## Base de connaissances `D:\BDC`

Coffre Obsidian partagé. Lire `Accueil.md` puis `Conventions.md` avant d'y écrire. Entrées utiles pour ce projet :
`Minecraft\ForgeGradle et build`, `Minecraft\Mixin, ModLauncher et chargement`, `Minecraft\Événements et API Forge`,
`Minecraft\GameTests`, `Minecraft\Client, serveur et réseau`, `Minecraft\Projets Minecraft\OneForAllSurvival`
(mod roleplay 1.20.1 voisin, même pile technique). Ce qui ne vaut que pour ce dépôt va dans `tasks/lessons.md` ;
la forme générale d'un piège va dans la BDC.

## Projets voisins (même pile, à consulter avant de réinventer)

Dans `D:\Mods Minecraft\` : `OneForAllSurvival` (mod roleplay 1.20.1, le plus proche), `erinium_rank_renewed` (rangs et
permissions avec API publique), `EriniumFaction`. Lire, ne pas modifier.
