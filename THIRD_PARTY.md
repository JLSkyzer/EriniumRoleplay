# Composants tiers embarqués

Ce fichier liste les composants repris dans le jar du mod (distinct des matériaux de référence
`sourcemodforintegration/` et `toreworkandaddtothemod/`, qui ne sont ni compilés ni livrés).

| Composant | Où | Licence | Provenance |
|---|---|---|---|
| **WorldGuard** 7.0.x, cœur (EngineHub) | `src/worldguard/java/` | LGPL-3 (`src/worldguard/LICENSE.txt`, repris dans le jar) | sources fournies par Killian ; provenance et écarts dans `src/worldguard/UPSTREAM.txt` |
| **SquirrelID** 0.3.2 (EngineHub) | fusionné dans le jar | LGPL-3 | Maven EngineHub |
| **SnakeYAML** 2.0 | fusionné dans le jar | Apache-2.0 | Maven Central |

## Pages web : mod séparé, rien n'en est embarqué

Chromium dans le jeu vient du mod `erinium_mcef` (`github.com/JLSkyzer/erinium-mcef`, LGPL-2.1-or-later), installé à côté du
nôtre : fork non officiel de MCEF (CinemaMod), avec java-cef et CEF (BSD). Sa provenance, ses licences et la liste des
modifications sont dans son `THIRD_PARTY.md`, et ses sources publiques dans ce dépôt-là.

## Licence du mod

Le code du mod est sous **GPL-3.0-or-later** (`LICENSE`) : il se lie à WorldEdit (GPL-3) et reprend le cœur de WorldGuard
(LGPL-3). Les créations graphiques (textures, modèles, calques d'apparence, de cheveux et de vêtements, icônes) sont
**tous droits réservés** et ne sont pas couvertes par cette licence.
