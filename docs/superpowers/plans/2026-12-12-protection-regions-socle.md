# Protection des zones, partie 1 : socle et premières protections — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** un serveur Forge 1.20.1 où l'on définit des régions WorldGuard (`/rg`), persistantes, avec priorités et `__global__`,
et où les flags de construction, d'interaction, d'explosion et de combat sont appliqués.

**Architecture:** le cœur `worldguard-core` est copié dans un source set `worldguard` (paquets inchangés), ses retouches
listées dans `src/worldguard/UPSTREAM.txt`. Notre paquet `protection/` implémente la plateforme Forge et traduit les
événements Forge en requêtes de région. WorldEdit 7.2.15 reste un mod séparé, obligatoire.

**Tech Stack:** Forge 47.4.29, Java 17, mappings `official`, WorldEdit 7.2.15, SnakeYAML 2.0, PRTree 1.5.0, SquirrelID 0.3.2,
JUnit 5, GameTests.

**Spec:** `docs/superpowers/specs/2026-12-12-protection-regions-design.md`

**Portée :** étapes 0 à 2 du design (§8). Les étapes 3 à 5 (environnement avec mixins, entrées/sorties et messages, météo et
chat, audit final) feront l'objet d'un **second plan**, écrit quand ce socle tourne.

## Global Constraints

- Minecraft 1.20.1, Forge `[47.4,48)`, Java 17 ; `mod_id` `erinium_roleplay` ; notre code sous `fr.eriniumgroup.roleplay.protection`.
- WorldEdit `7.2.15` : mod séparé, jamais embarqué dans notre jar ; `mods.toml` : `modId="worldedit"`, `mandatory=true`, `side="BOTH"`.
- Serveur autoritaire ; aucune référence à `net.minecraft.client.*` dans `protection/`.
- Les types `com.sk89q.worldedit.*` sont partout (le cœur WorldGuard s'en sert), mais `com.sk89q.worldedit.forge.*` n'est
  nommé que dans `protection/adapter/` (écart assumé avec `ARCHITECTURE.md` §8, amendé à la tâche 10).
- Commentaires et documentation en français, identifiants en anglais ; `gradle.properties` en ASCII.
- Toute donnée persistante porte un numéro de version.
- Calcul de priorité et de flags identique à WorldGuard : on ne modifie pas `protection/` du cœur au-delà des retouches listées.
- Commandes `/rg`, `/region`, `/regions` : opérateurs (niveau 2) au début.
- Pas de mixin dans ce plan. Si une protection de ce plan n'en a pas l'événement, le noter dans `docs/protection-flags.md`
  et la reporter au second plan.
- `sourcemodforintegration/` et `toreworkandaddtothemod/` sont en lecture seule.
- Tout `runServer` / `runGameTestServer` se fait sous le verrou partagé de lancement (`CLAUDE.md` global §11).
- Commit par tâche, sans `git add -A` ; pas de remote.

**Mesure préalable (2026-12-12, compilation à blanc du cœur contre le jar WorldEdit 7.2.15) :** 260 erreurs, dont 101 dues aux
bibliothèques absentes et 159 à l'écart d'API, presque toutes des accesseurs renommés (`x()/y()/z()` → `getX()/getY()/getZ()`
sur `BlockVector3`/`BlockVector2`, `id()` → `getId()` sur `BlockType`/`ItemType`). **On retouche le cœur fourni** ; pas de
repli sur une version plus ancienne de WorldGuard.

## Review Focus

- Une région de l'overworld ne doit rien protéger dans le Nether ou l'End (test : tâche 3).
- Un `regions.yml` abîmé à la main : le serveur démarre, le fichier n'est pas écrasé par un fichier vide (test : tâche 3).
- Explosion à cheval sur une frontière : les blocs hors région sautent, ceux dedans restent (test : tâche 7).
- Dégât indirect (flèche d'un joueur) dans une région `pvp deny` : refusé comme le coup direct (test : tâche 8).
- Seau d'eau ou de lave vidé dans une région `block-place deny` : refusé, seau non consommé (test : tâche 6).

---

### Task 1: Le cœur WorldGuard compile et se charge (étape 0 du design)

**Files:**
- Create: `tools/Importer-WorldGuard.ps1` (copie `worldguard-core/src/main/java` et `resources` vers `src/worldguard/`, en excluant la liste ci-dessous ; refuse d'écraser un dossier existant sans `-Force`)
- Create: `src/worldguard/java/**`, `src/worldguard/resources/**`, `src/worldguard/UPSTREAM.txt`, `src/worldguard/LICENSE.txt` (copie de la licence LGPL-3 amont)
- Modify: `build.gradle`, `gradle.properties`, `src/main/resources/META-INF/mods.toml`, `ARCHITECTURE.md` (§2, §8)

**Interfaces:**
- Produces: source set `worldguard` (paquets `com.sk89q.worldguard.*`), visible de `main`, `devcontent` et `test` ; configuration Gradle `embed`.

- [ ] **Step 1: Importer les sources** avec le script. Exclusions : `blacklist/`, `protection/managers/storage/sql/`, `chest/`,
  `resources/**/migrations` SQL. Version amont à noter dans `UPSTREAM.txt` : `7.0.22-SNAPSHOT`. Commiter la copie **brute**
  seule (`Importe le coeur de WorldGuard 7.0.22 sans retouche`) pour que les retouches se lisent ensuite en diff.
- [ ] **Step 2: Câbler le build.** Dans `build.gradle` :
  - source set `worldguard` sur le modèle de `jcef` (`main.compileClasspath/runtimeClasspath += worldguard.output`), `worldguardImplementation.extendsFrom implementation`, ajouté aux `mods { }` des lancements et au `jar` (`from sourceSets.worldguard.output`) ;
  - `repositories` : `flatDir { dirs 'sourcemodforintegration/worldedit' }` ; `maven { url 'https://maven.enginehub.org/repo/'; content { includeGroup 'org.enginehub'; includeGroup 'org.khelekore' } }` ; `mavenCentral { content { includeGroup 'org.yaml' } }` ;
  - `implementation fg.deobf("blank:worldedit-mod:${worldedit_version}")` (`worldedit_version=7.2.15` dans `gradle.properties`) ;
  - configuration `embed` avec `org.enginehub:squirrelid:0.3.2` (`transitive = false`), `org.khelekore:prtree:1.5.0`, `org.yaml:snakeyaml:2.0` ; `minecraftLibrary.extendsFrom embed` ; `jar { from { configurations.embed.collect { zipTree(it) } } ; exclude 'module-info.class', 'META-INF/*.SF', 'META-INF/*.RSA', 'META-INF/versions/**' }` ;
  - message d'erreur explicite si le jar WorldEdit manque (il n'est pas versionné).
  Ce build **télécharge** les trois bibliothèques depuis les dépôts ci-dessus.
- [ ] **Step 3: Vérifier l'échec.** Run: `.\gradlew compileWorldguardJava`. Expected: FAIL, erreurs sur les symboles de la mesure préalable.
- [ ] **Step 4: Retoucher jusqu'à compiler**, chaque fichier retouché listé avec sa raison dans `UPSTREAM.txt` :
  accesseurs 7.2.15 ; imports `com.sk89q.worldguard.util.profile.` → `org.enginehub.squirrelid.` ; dans `WorldGuard.setup()`,
  `HashMapCache` à la place de `SQLiteCache` (pas de sqlite embarqué) ; retrait des références à la liste noire, au SQL et aux
  coffres dans `WorldConfiguration`, `YamlConfigurationManager`, `BlacklistNotify`, `ConfigReport`. Ne rien changer d'autre.
- [ ] **Step 5: Vérifier.** Run: `.\gradlew compileWorldguardJava build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 6: Déclarer la dépendance** dans `mods.toml` (`versionRange="[7.2.15,7.3)"`) et vérifier au chargement réel :
  `.\gradlew runServer` sous verrou. Expected: WorldEdit et Erinium Roleplay chargés, `Done`, aucune `ResolutionException`
  ni `NoClassDefFoundError`. Vérifier que SnakeYAML se charge par un appel d'une ligne temporaire à `new org.yaml.snakeyaml.Yaml()`
  dans `onCommonSetup`, retiré avant le commit. Si la plage de version refuse `7.2.15+6463-5ca4dff`, l'ajuster à ce que le log indique.
- [ ] **Step 7: Commit** (`Compile le coeur de WorldGuard contre WorldEdit 7.2.15`).

### Task 2: La sémantique des régions est figée par des tests

**Files:**
- Test: `src/test/java/fr/eriniumgroup/roleplay/protection/RegionSemanticsTest.java`
- Modify: `build.gradle` (`testImplementation sourceSets.worldguard.output`)

**Interfaces:**
- Consumes: `ProtectedCuboidRegion`, `GlobalProtectedRegion`, `ApplicableRegionSet` (`RegionResultSet`), `Flags` du cœur.

- [ ] **Step 1: Écrire les tests** (sans Minecraft) :
  `higherPriorityDenyBeatsLowerPriorityAllow` (deux régions, priorités 10/0 → `State.DENY` pour `Flags.BLOCK_BREAK`) ;
  `equalPriorityDenyWins` ; `childInheritsParentFlag` ; `globalRegionAppliesOutsideRegions` (`__global__` `snow-melt deny` →
  DENY hors de toute région) ; `regionFlagOverridesGlobal` ; `ownerCanBuildStrangerCannot` (domaines par UUID).
- [ ] **Step 2: Run** `.\gradlew test`. Expected: les tests passent d'emblée sur le cœur non modifié dans sa logique ; chaque
  test est vérifié en inversant temporairement une assertion (le voir échouer). Si `Flags` exige une plateforme à
  l'initialisation statique, l'amorçage minimal va dans une classe de test `WorldGuardTestSupport`.
- [ ] **Step 3: Commit** (`Fige la semantique des regions par des tests`).

### Task 3: Plateforme Forge — cycle de vie, mondes, stockage

**Files:**
- Create: `protection/ProtectionFeature.java`, `protection/platform/{ForgePlatform,ForgeRegionContainer,ForgeConfigurationManager,ForgeWorldConfiguration,ForgeSessionManager}.java`, `protection/adapter/WorldKeys.java`
- Modify: `EriniumRoleplay.java` (`ProtectionFeature.register(modBus)`) ; cœur : `WorldGuardPlatform`, `RegionContainer`, `YamlRegionFile` (listés dans `UPSTREAM.txt`)
- Test: `src/test/java/.../protection/WorldKeysTest.java`, `RegionStorageTest.java`

**Interfaces:**
- Produces: `WorldKeys.of(String levelName, String dimensionId) : String` — overworld (`minecraft:overworld`) → `levelName` ; sinon `levelName + "_" + dimensionId` avec `:` et `/` remplacés par `_`.
- Produces: `String getWorldKey(com.sk89q.worldedit.world.World)` ajouté à `WorldGuardPlatform` ; `RegionContainer.get/unload` l'utilisent à la place de `world.getName()` (WorldEdit Forge donne le **même nom** à toutes les dimensions).
- Produces: `ProtectionFeature.register(IEventBus)` ; `ProtectionFeature.regions(ServerLevel) : @Nullable RegionManager`.

- [ ] **Step 1: Tests qui échouent** : `WorldKeysTest` (overworld → `"world"` ; nether → `"world_minecraft_the_nether"` ; end distinct du nether) ;
  `RegionStorageTest` sur `DirectoryYamlDriver` dans un `@TempDir` : `savedRegionsAreReloaded`, `savedFileHasFormatVersion1`
  (clé de tête `format-version: 1`), `brokenFileIsNotOverwritten` (YAML invalide → le chargement lève `StorageException`, le
  contenu du fichier est inchangé).
- [ ] **Step 2: Run** `.\gradlew test`. Expected: FAIL (`WorldKeys` absent, `format-version` absent).
- [ ] **Step 3: Implémenter.** Cycle de vie : `ServerStartingEvent` → `WorldGuard.getInstance().setPlatform(new ForgePlatform(server))` puis `setup()` ;
  `LevelEvent.Load/Unload` → conteneur ; `ServerStoppingEvent` → sauvegarde puis `disable()`. Dossier de données :
  `server.getWorldPath(LevelResource.ROOT).resolve("erinium_roleplay/worldguard")`. `ForgeWorldConfiguration.loadConfiguration`
  reprend les clés `regions.*` de `BukkitWorldConfiguration.loadConfiguration` (mêmes noms, mêmes défauts, `useRegions = true`),
  rien d'autre. Profils : provisoirement `HashMapCache` + service vide (tâche 4). Un gestionnaire de régions en échec de
  chargement garde le comportement du cœur (tout refuser) et journalise le fichier en cause.
- [ ] **Step 4: Run** `.\gradlew test` puis `runServer` sous verrou. Expected: tests PASS ; au premier démarrage le dossier
  `erinium_roleplay/worldguard` est créé, aucune exception au démarrage (la JVM de ce projet est arrêtée par son PID ;
  l'arrêt propre est vérifié à la tâche 5).
- [ ] **Step 5: Commit** (`Ajoute la plateforme Forge de WorldGuard et le stockage des regions`).

### Task 4: Joueurs, permissions, profils

**Files:**
- Create: `protection/adapter/{ForgeLocalPlayer,ForgeProfileService,Permissions}.java`
- Test: `src/test/java/.../protection/PermissionsTest.java`

**Interfaces:**
- Consumes: `ForgePlayer` (constructeur `protected ForgePlayer(ServerPlayer)`, vérifié), `ForgeAdapter.adapt(...)`.
- Produces: `final class ForgeLocalPlayer extends ForgePlayer implements LocalPlayer` ; `static ForgeLocalPlayer of(ServerPlayer)` ; `ServerPlayer handle()`.
- Produces: `Permissions.has(int permissionLevel, String node) : boolean` — `worldguard.*` exige le niveau 2 ; les nœuds de contournement `worldguard.region.bypass.*` aussi.
- Produces: `ForgeProfileService implements org.enginehub.squirrelid.resolver.ProfileService`, sur `server.getProfileCache()`.

- [ ] **Step 1: Test qui échoue** : `PermissionsTest` — `operatorHasRegionCommands`, `playerHasNoRegionCommands`, `playerHasNoBypass`.
- [ ] **Step 2: Run** `.\gradlew test`. Expected: FAIL (`Permissions` absent).
- [ ] **Step 3: Implémenter** ; la source de vérité des méthodes à écrire est `com/sk89q/worldguard/LocalPlayer.java` (position,
  santé, faim, mode de jeu, téléport, titres, messages, groupes — aucun groupe tant qu'il n'y a pas de rangs). Un nom inconnu
  du cache rend `null` (le cœur affiche alors son message d'erreur), jamais d'appel réseau bloquant sur le fil du serveur.
- [ ] **Step 4: Run** `.\gradlew test build`. Expected: PASS.
- [ ] **Step 5: Commit** (`Adapte les joueurs Forge a WorldGuard`).

### Task 5: Commandes `/rg`

**Files:**
- Create: `protection/command/RegionCommandBridge.java`
- Create: `src/devcontent/java/fr/eriniumgroup/roleplay/dev/gametest/RegionCommandGameTests.java`, `src/devcontent/resources/data/erinium_roleplay/structures/vide.nbt` (5×5×5 vide, produit par `tools/Generer-StructureVide.py`)
- Modify: `build.gradle` (run `gameTestServer` : `source sourceSets.devcontent`)
- Test: `src/test/java/.../protection/CommandLineTest.java`

**Interfaces:**
- Consumes: `ForgeLocalPlayer.of`, `ForgeAdapter.adaptCommandSource` (console).
- Produces: `RegionCommandBridge.register(CommandDispatcher<CommandSourceStack>)` ; `static String[] split(String line)`.
- Produces: l'infrastructure GameTest (gabarit `vide`, joueur `FakePlayerFactory`) reprise par les tâches 6 à 8.

- [ ] **Step 1: Test qui échoue** : `split` garde les arguments entre guillemets et les drapeaux (`define -g spawn`,
  `flag spawn greeting Bienvenue en ville`, `flag __global__ -w world_minecraft_the_nether snow-melt deny`).
- [ ] **Step 2: Run** `.\gradlew test`. Expected: FAIL.
- [ ] **Step 3: Implémenter** : littéraux `rg`, `region`, `regions` (`requires(level 2)`) avec un argument glouton ;
  `com.sk89q.minecraft.util.commands.CommandsManager<Actor>` (présent dans le jar WorldEdit), `SimpleInjector(WorldGuard.getInstance())`,
  `register(ProtectionCommands.class)`. Les exceptions (`CommandPermissionsException`, `MissingNestedCommandException`,
  `CommandUsageException`, `WrappedCommandException`, `CommandException`) deviennent des messages lisibles, comme dans
  `WorldGuardPlugin.onCommand`. La sélection vient de la session WorldEdit du joueur. `-w` doit reconnaître les clés de `WorldKeys`.
- [ ] **Step 4: Vérifier dans le jeu par GameTests** (`runServer` ne lit pas la console) : un joueur fictif de niveau 2, une
  sélection posée dans sa session WorldEdit, les commandes passées par `performPrefixedCommand`. Tests :
  `defineCreatesRegionFromSelection`, `priorityFlagAndOwnerAreApplied`, `globalFlagCanBeSet`, `regionSurvivesSaveAndLoad`
  (`/rg save` puis `/rg load`), `playerWithoutPermissionIsRefused`. Run: `.\gradlew runGameTestServer` sous verrou.
  Expected: PASS, arrêt propre du serveur sans exception.
- [ ] **Step 5: Commit** (`Ajoute les commandes /rg`).

### Task 6: Construction et interaction

**Files:**
- Create: `protection/logic/ProtectionGuard.java`, `protection/event/BuildProtectionHandler.java`
- Create: `src/devcontent/java/fr/eriniumgroup/roleplay/dev/gametest/{BuildProtectionGameTests,RegionFixture}.java`

**Interfaces:**
- Produces: `ProtectionGuard.canBuild(ServerPlayer, ServerLevel, BlockPos, StateFlag...) : boolean` (testBuild + contournement, envoie le `deny-message`) ; `ProtectionGuard.allows(ServerLevel, BlockPos, @Nullable ServerPlayer, StateFlag...) : boolean` (testState, pour les causes non-joueur).
- Produces: `RegionFixture.define(GameTestHelper, String id, BlockPos min, BlockPos max) : ProtectedRegion`, retirée à la fin du test.

- [ ] **Step 1: GameTests qui échouent** (joueur `FakePlayerFactory`, coordonnées via `helper.absolutePos` ; rappel : la première couche du gabarit est en y = 1) :
  `strangerCannotBreakInRegion`, `strangerCannotPlaceInRegion`, `ownerCanBreak`, `breakOutsideRegionAllowed`,
  `bucketCannotBeEmptiedInRegion` (bloc d'air inchangé **et** seau d'eau toujours en main), `strangerCannotOpenChest`,
  `useAllowFlagLetsStrangerUseDoor`, `globalBlockBreakDeny` (dans un `batch` à part).
- [ ] **Step 2: Run** `.\gradlew runGameTestServer` sous verrou. Expected: les tests de refus échouent, les tests d'autorisation passent.
- [ ] **Step 3: Implémenter** les abonnés : `BlockEvent.BreakEvent`, `EntityPlaceEvent`, `FarmlandTrampleEvent`,
  `BlockToolModificationEvent`, `PlayerInteractEvent.RightClickBlock/RightClickItem/LeftClickBlock`, `FillBucketEvent`.
  Les combinaisons de flags sont celles de `RegionProtectionListener` (`onPlaceBlock` l.158, `onBreakBlock` l.211,
  `onUseBlock` l.247) : les reproduire, pas les réinventer. Priorité `HIGH`, ne pas rétablir un événement déjà annulé.
- [ ] **Step 4: Run** `.\gradlew runGameTestServer`. Expected: tous PASS. Puis `.\gradlew build` : le jar ne contient ni `dev/` ni `vide.nbt`.
- [ ] **Step 5: Commit** (`Protege la construction et l'interaction dans les regions`).

### Task 7: Explosions

**Files:**
- Create: `protection/event/ExplosionProtectionHandler.java`, `protection/logic/ExplosionFlags.java`
- Test: `src/test/java/.../protection/ExplosionFlagsTest.java`, `dev/gametest/ExplosionGameTests.java`

**Interfaces:**
- Produces: `enum ExplosionSource { CREEPER, GHAST_FIREBALL, TNT, WITHER, OTHER }` ; `ExplosionFlags.of(ExplosionSource) : StateFlag` → `CREEPER_EXPLOSION`, `GHAST_FIREBALL`, `TNT`, `WITHER_DAMAGE`, `OTHER_EXPLOSION`.

- [ ] **Step 1: Tests qui échouent** : la table ci-dessus ; GameTests `explosionKeepsBlocksInDenyRegion`,
  `explosionOnBorderDestroysOnlyOutside`, `tntDenyDoesNotStopCreeperFlag`, `globalOtherExplosionDeny`.
- [ ] **Step 2: Run** `.\gradlew test runGameTestServer`. Expected: FAIL.
- [ ] **Step 3: Implémenter** sur `ExplosionEvent.Detonate` : retirer de `getAffectedBlocks()` les positions dont le flag de
  la source est DENY, et de `getAffectedEntities()` les cadres, tableaux et porte-armures protégés (`entity-item-frame-destroy`,
  `entity-painting-destroy`). Comparer avec `WorldGuardEntityListener` pour les cas des boules de feu et du wither.
- [ ] **Step 4: Run** les deux commandes. Expected: PASS.
- [ ] **Step 5: Commit** (`Applique les flags d'explosion`).

### Task 8: Combat, entités, objets, pistons

**Files:**
- Create: `protection/event/EntityProtectionHandler.java`
- Test: `dev/gametest/EntityProtectionGameTests.java`

**Interfaces:**
- Consumes: `ProtectionGuard`, `RegionFixture`.

- [ ] **Step 1: GameTests qui échouent** : `pvpDenyBlocksDirectHit`, `pvpDenyBlocksArrowFromOutside`,
  `strangerCannotHurtAnimal`, `mobDamageDeny`, `strangerCannotRotateItemFrame`, `pistonCannotPushIntoRegion`,
  `itemDropDenyKeepsItem`, `itemPickupDeny`.
- [ ] **Step 2: Run** `.\gradlew runGameTestServer`. Expected: FAIL.
- [ ] **Step 3: Implémenter** : `LivingAttackEvent` (l'auteur d'un projectile est le propriétaire), `AttackEntityEvent`,
  `PlayerInteractEvent.EntityInteract/EntityInteractSpecific`, `EntityMountEvent`, `PistonEvent.Pre`, `ItemTossEvent`,
  `EntityItemPickupEvent`, `PlayerSleepInBedEvent`. Combinaisons de flags : `onDamageEntity` (l.457), `onUseEntity` (l.398),
  `onDestroyEntity` (l.362), `onEntityMount` (l.534) du `RegionProtectionListener`. Un objet jeté refusé reste dans
  l'inventaire du joueur (le test le vérifie).
- [ ] **Step 4: Run** `.\gradlew runGameTestServer`. Expected: PASS.
- [ ] **Step 5: Commit** (`Applique les flags de combat, d'entites, d'objets et de pistons`).

### Task 9: Aucun flag silencieusement inerte

**Files:**
- Create: `protection/logic/FlagStatus.java`, `docs/protection-flags.md`
- Modify: cœur `commands/region/FlagHelperBox.java` ou `RegionCommands` (suffixe d'avertissement, listé dans `UPSTREAM.txt`)
- Test: `src/test/java/.../protection/FlagStatusTest.java`

**Interfaces:**
- Produces: `enum FlagStatus { ENFORCED, PENDING, NOT_APPLICABLE }` ; `FlagStatus.of(Flag<?>) : FlagStatus`.

- [ ] **Step 1: Test qui échoue** : `everyRegisteredFlagIsClassified` (chaque constante `Flag` publique de `Flags` a un statut
  explicite, sans défaut) ; `breezeAndWindChargeAreNotApplicable` ; `snowMeltIsPendingUntilPlan2`.
- [ ] **Step 2: Run** `.\gradlew test`. Expected: FAIL.
- [ ] **Step 3: Implémenter** la table ; `/rg flag` sur un flag non `ENFORCED` accepte la valeur et ajoute
  « (pas encore appliqué) » ou « (sans effet en 1.20.1) ». `docs/protection-flags.md` : flag → événement utilisé, ou « second
  plan », ou « inapplicable », pour toutes les constantes.
- [ ] **Step 4: Run** `.\gradlew test build`. Expected: PASS.
- [ ] **Step 5: Commit** (`Signale les flags non appliques`).

### Task 10: Documentation et vérification finale

**Files:**
- Modify: `ARCHITECTURE.md` (§2 source set `worldguard`, §6 stockage YAML des régions, §8 dépendances et licences, nouvelle section « Protection des zones »), `CLAUDE.md` (dépendance WorldEdit, GameTests dans `devcontent`), `tasks/todo.md`, `tasks/lessons.md`

- [ ] **Step 1:** mettre la documentation à jour avec ce qui existe réellement.
- [ ] **Step 2: Vérification complète** : `.\gradlew build`, `.\gradlew runGameTestServer`, `.\gradlew runServer` (sous verrou) ;
  banc MCEF inchangé non relancé. Expected: tout passe ; jar contenant `com/sk89q/worldguard`, `org/yaml/snakeyaml`,
  sans `com/sk89q/worldedit` ni `dev/`.
- [ ] **Step 3: Essai du jar livré** dans un serveur Forge 47.4 réel avec le jar WorldEdit d'origine, si une installation
  peut être faite sans téléchargement supplémentaire ; sinon le dire explicitement comme non vérifié.
- [ ] **Step 4: Commit** (`Documente la protection des zones`).
