# Protection des zones, partie 2 — Plan d'implémentation

> **Pour les exécutants :** `superpowers:executing-plans` (exécution en natif, choisie par Killian). Essais d'abord.

**Goal :** appliquer les flags restants de WorldGuard (environnement, créatures, entrées et sorties, joueurs, chat) et fermer les
trous de la partie 1.

**Architecture :** mêmes paquets qu'en partie 1 (`protection/event`, `protection/logic`, `protection/adapter`,
`protection/platform`), plus `protection/mixin` (mixins **communs**, les premiers du mod hors client) là où Forge n'a pas
d'événement. Les règles de joueur passent par les gestionnaires de session **déjà portés** dans le cœur.

**Tech Stack :** Forge 47.4.29, Minecraft 1.20.1, Java 17, Mixin 0.8.5 (`JAVA_16`), GameTests.

**Spec :** `docs/superpowers/specs/2026-12-12-protection-regions-design.md` (approuvée par Killian).

**Études (à lire avec chaque tâche, elles donnent règle du plugin, cible et essai par flag) :**
`docs/superpowers/etudes/2026-12-12-protection-partie-2-environnement.md` (« E ») et `…-joueurs.md` (« J »).

## Global Constraints

- Règle de chaque flag portée depuis le code du plugin (`toreworkandaddtothemod/`, lecture seule), pas depuis son nom.
- « Sauf refus » = `ProtectionGuard.denies` (`queryState == DENY`), jamais `!testState`.
- `potion-splash`, `firework-damage`, `use-dripleaf` : règles d'appartenance (défaut vide), pas des DENY.
- Un mixin : justifié en tête de classe, **prouvé par un GameTest qui passe par la vraie méthode vanilla**, sortie rapide sur
  les chemins chauds (fluides, plaques, ticks aléatoires).
- Essais : position neuve par question (cache de 2 ticks), case témoin qui prouve que le déclencheur agit.
- Chaque flag appliqué passe à `ENFORCED` dans `logic/FlagStatus.java` et `docs/protection-flags.md`.
- Commits en français, un sujet chacun, `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>` ; pas de `git add -A`.
- Lancements sous le verrou partagé ; si Killian joue, règle §11.10 du `CLAUDE.md` global.

## Arbitrages (écarts au plugin ou choix non couverts par la spec)

| Choix | Raison | Coût si faux |
|---|---|---|
| `high-frequency-flags` et `protect-against-liquid-flow` à `true` par défaut | sinon `water-flow deny` ne fait rien et l'eau de dehors entre (demande explicite de Killian) | un peu de CPU ; une ligne de `config.yml` |
| Règles de monde (`mobs.`, `fire.`, `dynamics.`, `weather.`…) chargées, défauts du plugin | le code porté les lit | aucun |
| Messages **vus par les joueurs** en français ; sorties de `/rg` laissées en anglais | serveur RP francophone | des chaînes à remettre |
| `send-chat`/`receive-chat` : chat public seul (ni `/me`, `/say`, `/msg`) | parité | un muet parle par `/msg` (`blocked-cmds` le bloque) |
| `/gamemode` non bloqué dans une région `game-mode` | parité (le blocage du plugin est du code mort) | un opérateur change de mode |
| Joueurs fictifs : pas de session, contournement jugé par permission | une machine ne doit pas subir `game-mode` ni messages | aucun connu |
| `invincible` laisse passer `/kill` et le vide | un joueur sous le monde resterait coincé | un admin peut tuer un invincible |
| Loup ou monstre **déjà dans** la région peut y tuer des animaux ; plaque non pressée par un non-membre | parité | à régler par `damage-animals`, `use allow` |
| `EntityChangeBlockEvent` générique (mouton, lapin, villageois) non porté | ne compte qu'à la frontière, pas d'événement Forge | dégâts d'herbe en bordure |

## Review Focus

1. Redémarrage du serveur : `deny-spawn` et tout flag à liste d'entités relus intacts (Task 1).
2. Eau ou lave posée **hors** région qui coule vers l'intérieur, flags non posés : arrêtée à la frontière (Task 5).
3. TNT ou boule de feu de distributeur extérieur explosant **dans** la région : jugée depuis le distributeur (Task 6).
4. Entité qui change de dimension sous `mob-spawning deny` : **pas** supprimée (Task 2).
5. Joueur refusé à l'entrée à cheval, en perle ou par `/tp` : ramené, sans boucle ni passager perdu (Task 9).

---

### Task 1 : Chargement des régions et configuration des règles de monde

**Files :** `protection/ProtectionFeature.java`, `protection/platform/ForgeWorldConfiguration.java`, essai du jar (script).

- [ ] Reproduire : sur serveur dédié, `rg flag -w world __global__ deny-spawn pig`, redémarrer, `rg flag -w world __global__` ; attendu avant correctif : ensemble vide (E §0.1).
- [ ] Faire le chargement des mondes à `ServerStartedEvent` priorité `LOWEST` (après le registre de WorldEdit), la plateforme restant créée à `ServerStartingEvent` ; les gestionnaires qui lisent les régions restent sûrs avant (plateforme non prête = laisser passer).
- [ ] Charger les clés de E §4 avec leurs défauts ; `high-frequency-flags` et `protect-against-liquid-flow` à `true`.
- [ ] GameTest `worldRulesAreLoaded` : chaque `Set` de la configuration du monde est non nul ; rouge avant.
- [ ] Vérifier : serveur dédié, `deny-spawn` relu après redémarrage. Commit.

### Task 2 : Environnement par événements Forge

**Files :** créer `protection/event/WorldProtectionHandler.java`, `SpawnProtectionHandler.java` ; test `dev/gametest/WorldGameTests.java`.
**Produces :** `ProtectionGuard.denies(Level, BlockPos, StateFlag...)` (existant) reste la porte unique des règles d'état.

- [ ] `LivingDestroyBlockEvent` : `enderdragon-block-damage`, wither au corps à corps (`wither-damage`). Pose par enderman (`EntityPlaceEvent`, `enderman-grief`).
- [ ] `BlockEvent.CropGrowEvent.Pre` : `crop-growth`, `vine-growth` des lianes à tête.
- [ ] `FluidPlaceBlockEvent` : `lava-fire`, `lava-harden` (refus = `setNewState(getOriginalState())`).
- [ ] `EntityJoinLevelEvent` (hors disque, hors joueur, hors changement de dimension) : `mob-spawning`, `deny-spawn`, `lightning`, `exp-drops`, options `mobs.*`.
- [ ] Essais (rouges d'abord) : un par flag, plus `travellingEntityIsKept` (Review Focus 4). Commit.

### Task 3 : Croissance, fonte et dégradation (mixins simples)

**Files :** créer `protection/mixin/**`, inscrire dans `erinium_roleplay.mixins.json` (`mixins`) ; test `DynamicsGameTests.java`.

- [ ] Cibles E §2.3 : `IceBlock.melt` (`ice-melt`, `frosted-ice-melt`), `SnowLayerBlock.randomTick` (`snow-melt`), `ServerLevel.tickChunk` (`snow-fall`, `ice-form`), `LeavesBlock` (`leaf-decay`), `SpreadingSnowyDirtBlock` (`grass-growth`, `mycelium-spread`), `MushroomBlock`, `VineBlock`, amethyste et stalactite (`rock-growth`), sculk (`sculk-growth`), coraux, cuivre, `FarmBlock` (`soil-dry`, `moisture-change`), `PitcherCropBlock` et `BambooSaplingBlock` (`crop-growth`).
- [ ] Un essai par flag avec témoin ; gel et neige dans un `batch` à part. Commit.

### Task 4 : Créatures qui abîment le décor (mixins)

**Files :** `protection/mixin/` ; test `GriefGameTests.java`.

- [ ] `enderman-grief` (prise : rediriger le test de position, jamais `removeBlock`), `snowman-trails`, `ravager-grief` (feuilles et cultures).
- [ ] Essais : le bloc reste sous `deny`, change sans. Commit.

### Task 5 : Feu et écoulements

**Files :** `protection/mixin/FireBlockMixin.java`, `FlowingFluidMixin.java` ; test `FluidFireGameTests.java`.

- [ ] `fire-spread` (règle pure et règle de construction depuis le feu source ; options `fire.*`).
- [ ] `water-flow`, `lava-flow` (jugés à la source) et liquide entrant jugé comme une construction depuis la source (`FlowingFluid.canSpreadTo`, sortie immédiate si les deux options sont coupées).
- [ ] Essais : propagation refusée et permise ; `outsideLiquidStopsAtBorder` (Review Focus 2) ; liquide d'une région qui coule en elle-même. Commit.

### Task 6 : Distributeurs et origine des projectiles

**Files :** `protection/mixin/DispenserBlockMixin.java`, `event/DispenserProtectionHandler.java`, `ExplosionProtectionHandler.java` ; test `DispenserGameTests.java`.
**Produces :** une entité créée par un distributeur porte la position de ce distributeur dans ses données persistantes ;
`ProtectionGuard.originOf(Entity)` la rend, sinon la position de l'entité.

- [ ] Juger le tir selon l'objet (E §3) avec `allowsFrom(distributeur, cible, …)`.
- [ ] Explosions, feu de boule de feu et dégâts prennent `originOf`.
- [ ] Essais : seau, briquet, TNT, boule de feu, flèche, d'un distributeur dehors vers une région ; le même dedans ; (Review Focus 3). Commit.

### Task 7 : Dégâts sans joueur, potions, objets pressés ou foulés

**Files :** `EntityProtectionHandler.java`, `BuildProtectionHandler.java`, mixins potion, plaque, fil, dripleaf, œufs ; tests dans les classes existantes.

- [ ] Attaquant non joueur sur animal ou décor = construction depuis son origine ; porte-armure, cadre et tableau par `ProjectileImpactEvent`.
- [ ] `potion-splash` (jetée et nuage), `firework-damage` : règles d'appartenance (E §2.2).
- [ ] Plaques, fil, boutons pressés par flèche, `use-dripleaf`, œufs de tortue (`stepOn`, `fallOn`, zombie).
- [ ] Essais (rouges d'abord) : squelette dehors contre animal dedans, potion, fusée, plaque, œuf. Commit.

### Task 8 : Adaptateur joueur et sessions

**Files :** `adapter/ForgeLocalPlayer.java`, `platform/ForgeSessionManager.java`, `ProtectionFeature.java`, messages français ;
`dev/gametest/SimulatedPlayer.java` ; test `SessionGameTests.java`.
**Produces :** `SimulatedPlayer` = `ServerPlayer` réel dans la liste du serveur, connexion à canal embarqué, paquets lisibles
(J §5 ; à essayer en premier). Météo et heure imposées dans une table par UUID de la plateforme.

- [ ] Corriger J §0 et §2 : mode de jeu réel, météo (sens et niveaux), heure relative par défaut, santé à 0 qui tue, temps des titres. Un essai rouge chacun.
- [ ] Sessions : connexion, tick toutes les 20, déconnexion, arrêt avant `WorldGuard.disable()`, pas de session pour un `FakePlayer`.
- [ ] Flags : `game-mode`, `heal-*`, `feed-*`, `time-lock`, `weather-lock`. Commit.

### Task 9 : Entrées, sorties et téléportations

**Files :** créer `event/MovementHandler.java`, mixin accesseur `awaitingTeleport` ; test `MovementGameTests.java`.

- [ ] `ServerTickEvent` END + `Session.testMoveTo`, type selon J §3 ; refus = retour (véhicule et passagers compris) ; changement de dimension forcé ; monture (`EMBARK`).
- [ ] `entry`, `exit`, `exit-override`, `exit-via-teleport`, messages, titres, `notify-*`, `enderpearl`, `chorus-fruit-teleport`, `spawn` à la réapparition.
- [ ] Essais sur `SimulatedPlayer` (retour réel et paquets), dont Review Focus 5. Commit.

### Task 10 : Dégâts, faim, chat et commandes

**Files :** `event/PlayerStateHandler.java`, `event/ChatHandler.java`, mixins `FoodData`/`Player` (régénération) et `PlayerList` (réception) ; test `PlayerStateGameTests.java`.

- [ ] `invincible`, `fall-damage`, `natural-health-regen`, `natural-hunger-drain`.
- [ ] `send-chat` (sans toucher au monde hors du fil serveur), `receive-chat`, `blocked-cmds`, `allowed-cmds`.
- [ ] Essais (rouges d'abord), chat et régénération sur `SimulatedPlayer`. Commit.

### Task 11 : Clôture

- [ ] `FlagStatus`, `docs/protection-flags.md` (103 flags, limites restantes), `ARCHITECTURE.md` §12, `tasks/`.
- [ ] Jar sur serveur Forge de production : démarrage, mixins appliqués, `rg save`, redémarrage, arrêt propre.
- [ ] Relecture finale par un relecteur neuf, puis une passe de correctifs.
