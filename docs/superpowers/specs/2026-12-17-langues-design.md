# Langues : français et anglais sur tout le projet

Date : 2026-12-17. Lancé à la demande de Killian (« plus aucun texte en brut que des clés de traduction »,
« sur tout le projet »). Les points marqués **[choix]** sont les miens : à corriger si besoin.

## Objectif

Tout texte lu par une personne en jeu suit la langue de son Minecraft (français ou anglais ; toute autre langue retombe
sur l'anglais). Un texte écrit en dur ou une clé absente d'une des deux langues **fait échouer les tests**.

## Ce qu'il y a à faire (inventaire du 2026-12-17)

| Zone | Volume approximatif (littéraux) | Aujourd'hui |
|---|---|---|
| Page Cadastre (`html/regions/` : `regions.js`, `catalogue.js`, `index.html`) | ~260 | français en dur |
| Réponses de la page (`protection/page/RegionPageActions`) | ~50 | français en dur |
| Messages de protection (refus « casser ce bloc », messages par défaut, `/rg flag`, « Ici : ») | ~40 | français en dur |
| Commandes reprises de WorldGuard (`src/worldguard`, surtout `commands/`) | ~450 sur ~550 littéraux | anglais en dur |
| Écran de téléchargement de Chromium (`MCEFDownloaderMenu`, `MCEFDownloader`) | ~10 | anglais en dur |

Les volumes comptent des morceaux de phrases concaténées : le nombre de clés sera plus faible.

## Approches

1. **Des clés à la source** (retenue). Le serveur n'envoie que des clés et leurs arguments ; le client traduit. Le code
   de WorldGuard est retouché, chaque écart étant noté dans `src/worldguard/UPSTREAM.txt`. Coût : une reprise de
   WorldGuard amont demandera de reporter ces retouches.
2. Traduire à la frontière (table anglais → clé dans `protection/`, cœur intact). Rejetée : les phrases sont assemblées
   par morceaux, et un texte amont modifié repasserait en anglais sans qu'aucun test ne le voie.
3. Ne traduire que ce que voient les joueurs, `/rg` restant en anglais. Rejetée : contraire à « tout le projet ».

L'approche 1 remplace la règle d'`ARCHITECTURE.md` §12 « les réponses de `/rg` restent en anglais » ; le document est
mis à jour dans le même travail.

## Conception

- **Messages du jeu** : `Component.translatable` dans notre code ; `TranslatableComponent` de WorldEdit dans le cœur de
  WorldGuard. Premier essai à écrire : une de nos clés doit traverser `ForgePlayer.print` de WorldEdit sans être
  résolue ni perdue côté serveur.
- **Pages** : comme la page de connexion, la page ne contient aucun texte. Le client lui donne un dictionnaire (les clés
  `cadastre.page.*` traduites) ; le serveur lui envoie des clés et des arguments, jamais des phrases.
- **Messages de refus par défaut** (`deny-message`, `entry-deny-message`, `exit-deny-message`) : la valeur par défaut du
  flag désigne une clé ; un texte saisi par le staff reste tel quel.
- **Console du serveur** : anglais (seule langue que Forge charge côté serveur).
- **Clés** : `cadastre.page.*` (page), `protection.*` (refus et avis), `rg.*` et `wg.*` (commandes).

## Ce qui n'est pas traduit **[choix]**

- Les journaux (`latest.log`) et les exceptions jamais montrées à un joueur.
- Les identifiants qu'on tape : noms de commandes, de flags, de régions, de mondes.
- Les textes saisis par le staff (messages d'accueil d'une zone, etc.) : ce sont des données.
- Les commentaires des fichiers de configuration (`.toml`, `.yml`).
- Les outils de développement (`src/devcontent`).

## Preuves

- `LangParityTest` (existant) : mêmes clés, mêmes arguments, rien de resté dans l'autre langue.
- **Clés référencées** : toute clé nommée dans le code ou les pages existe dans les deux fichiers.
- **Aucun texte brut** : balayage des sources Java (notre code et WorldGuard) et des pages ; chaque exception est une
  ligne de liste blanche avec sa raison.
- GameTests : les messages reçus par un joueur sont des clés (`/rg`, refus, page).
- Vrai client en français puis en anglais, filmé.

## Découpage

1. Tests gardiens et page Cadastre (dictionnaire et clés serveur).
2. Messages du mod : refus, avis, affichage des régions, téléchargement de Chromium.
3. Commandes de WorldGuard, par lots de fichiers.
4. Preuve en jeu dans les deux langues, documentation.
