# Composants tiers embarqués

Ce fichier liste les composants repris dans le jar du mod (distinct des matériaux de référence
`sourcemodforintegration/` et `toreworkandaddtothemod/`, qui ne sont ni compilés ni livrés).

| Composant | Où | Licence | Provenance |
|---|---|---|---|
| **MCEF** 2.1.6-1.20.1 (CinemaMod) | `src/main/java/fr/eriniumgroup/roleplay/client/web/mcef/`, `…/mixin/client/Cef*Mixin.java` | LGPL-2.1 (`LICENSES/MCEF-LGPL-2.1.txt`) | https://github.com/CinemaMod/mcef, tag `2.1.6-1.20.1`, commit `7fc25446bb8fcace1e10026264cc352e20d9b8b8` |
| **java-cef** (classes Java `org.cef.*`) | `src/jcef/java/` | BSD (`LICENSES/java-cef-BSD.txt`) | fork `https://github.com/JLSkyzer/erinium-java-cef`, branche `erinium/2.1.6`, issu de `CinemaMod/java-cef` commit `a78e832f9f13c2c688caea3d04d8b84fcd238d94` ; commit exact dans `src/jcef/java-cef-commit.txt` |
| **CEF / Chromium** 116.0.27 (natifs) | téléchargés à l'exécution (non versionnés) | BSD | construits par la CI du fork |
| **WorldGuard** 7.0.x, cœur (EngineHub) | `src/worldguard/java/` | LGPL-3 (`src/worldguard/LICENSE.txt`, repris dans le jar) | sources fournies par Killian ; provenance et écarts dans `src/worldguard/UPSTREAM.txt` |
| **SquirrelID** 0.3.2 (EngineHub) | fusionné dans le jar | LGPL-3 | Maven EngineHub |
| **SnakeYAML** 2.0 | fusionné dans le jar | Apache-2.0 | Maven Central |

## Modifications apportées à MCEF (obligation LGPL : elles sont publiques dans ce dépôt)

- Paquets renommés (`com.cinemamod.mcef` → `fr.eriniumgroup.roleplay.client.web.mcef`, mixins sous `…/mixin/client`) ; classes d'exemple et `@Mod` d'origine retirés.
- Réglage de cadence des pages (30 ou 60 images/s), compteur de peintures, miroir de téléchargement des natifs : voir `docs/superpowers/specs/2026-12-12-mcef-fps-design.md`.
- Fermeture de Chromium sous Windows limitée aux processus `jcef_helper` enfants du jeu (l'original arrêtait ceux de tout le PC).

Les sources modifiées de java-cef (natif C++ et Java) sont dans le fork public ci-dessus.
