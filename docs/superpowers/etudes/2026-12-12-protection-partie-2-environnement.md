# Portage WorldGuard, partie 2 « environnement » : préparation (lecture seule, 12/12/2026)

Rien n'a été compilé ni lancé. « javap » = vérifié dans le bytecode du jar Forge 1.20.1-47.4.29 mappé `official`.
« de mémoire » ou « à vérifier » = non vérifié.

Abréviations des sources du plugin (`toreworkandaddtothemod/WorldGuard-version-7.0.x/worldguard-bukkit/src/main/java/com/sk89q/worldguard/bukkit/`) :
BL = `listener/WorldGuardBlockListener.java`, RF = `listener/RegionFlagsListener.java`, RP = `listener/RegionProtectionListener.java`,
EA = `listener/EventAbstractionListener.java`, EL = `listener/WorldGuardEntityListener.java`, PL = `listener/WorldGuardPlayerListener.java`,
CFG = `BukkitWorldConfiguration.java`.

## 0. À lire avant de coder

1. **`deny-spawn` est perdu au redémarrage (défaut à corriger d'abord).** `WorldGuard.setup()` est appelé à `ServerStartingEvent`
   (`ProtectionFeature.onServerStarting`) et charge tous les mondes (`RegionContainer.initialize` -> `loadWorlds`, l.58-66 et 169-176).
   WorldEdit ne remplit `EntityType.REGISTRY` qu'à `ServerStartedEvent` (`ForgeWorldEdit.serverStarted` -> `setupRegistries`, javap).
   `RegistryFlag.unmarshal` rend donc `null`, `SetFlag.unmarshal` (l.78-90) filtre : ensemble vide, réécrit vide à la prochaine
   sauvegarde. Déduit du code et du bytecode, **non exécuté**. Un GameTest ne le verrait pas (registre déjà rempli).
   Pistes : charger les régions à `ServerStartedEvent` (priorité `LOWEST`, après WorldEdit ; aucun tick avant), ou remplir nous-mêmes
   le registre avant `setup()`. Essai à prévoir : poser `deny-spawn`, redémarrer `runServer`, relire.
2. **La configuration « règles de monde » n'est pas chargée** (voir §4). `ForgeWorldConfiguration` ne lit que `regions.*`, sa javadoc le
   dit volontaire. Les `Set` restent `null` : tout code porté qui fait `.isEmpty()` / `.contains()` plantera s'ils ne sont pas chargés.
3. **Trois flags sont à défaut « vide », pas ALLOW** : `potion-splash`, `firework-damage`, `use-dripleaf` (`new StateFlag(x, false)`).
   Ce sont des règles d'appartenance : ne jamais les interroger avec `testState`. Tous les autres flags de la liste valent ALLOW par défaut :
   interroger `queryState == DENY` (`ProtectionGuard.denies`), leçon déjà dans `tasks/lessons.md`.
4. **Deux familles de règles.**
   - État pur : `queryState(cible, null, FLAG) == DENY`. Pas de notion de membre.
   - Règle de construction : `testBuild(cible, association de la source, flags...)` = `combine(denyToNone(BUILD), flags)`. Un DENY bloque même les
     membres ; flags non posés, la source doit être « membre » de la région cible (association = régions à la position de la source :
     `AbstractListener.java:123-155`, `cause/Cause.java:108-135, 290-355`). C'est `ProtectionGuard.allowsFrom`.
5. **Trou existant de la partie 1 (origine).** `ExplosionProtectionHandler` prend `direct.blockPosition()` comme origine quand aucun joueur
   n'est en cause : une boule de feu de distributeur ou une TNT tirée de dehors qui explose *dans* la région est jugée « de l'intérieur ».
   Le plugin compte la TNT sans auteur comme `NON_MEMBER` (`Cause.java:108-135`) et un projectile de distributeur depuis le bloc distributeur.
6. **Chemins sans crochet Forge** : environ 27 mixins communs (les premiers non clients du mod), voir §5. Seul un lancement les valide.

## 1. Tableau

E = événement Forge (suffisant), M = mixin nécessaire. « Pur » = DENY seul ; « Constr. » = `testBuild` avec association.

| Flag / limite | Règle | Plugin (fichier:ligne) | Config consultée | Crochet 1.20.1 |
|---|---|---|---|---|
| enderdragon-block-damage | Pur | RF:99-101 ; EL:466-582 (l.488) | `mobs.block-enderdragon-block-damage` | E `LivingDestroyBlockEvent` |
| wither au corps à corps (`wither-damage`) | Pur | EL:855-866 | `mobs.block-wither-block-damage`, `mobs.block-wither-explosions` | E `LivingDestroyBlockEvent` |
| enderman-grief (pose) | Pur | RF:76-78 ; EL:850 | `mobs.disable-enderman-griefing` | E `BlockEvent.EntityPlaceEvent` |
| enderman-grief (prise) | Pur | RF:107-109 | idem | M `EndermanTakeBlockGoal.tick` |
| snowman-trails | Pur | RF:72-74 ; BL:470-550 | `mobs.disable-snowman-trails` | M `SnowGolem.aiStep` |
| ravager-grief | Pur | RF:111-113 | aucune | M `Ravager.aiStep`, `CropBlock.entityInside` |
| mob-spawning, deny-spawn | Pur | EL:637-698 | `mobs.block-creature-spawn`, `allow-tamed-spawns`, `block-plugin-spawning`, `block-above-ground-slimes`, `regions.use-creature-spawn-event` | E `EntityJoinLevelEvent` |
| fire-spread | Constr. + pur | EA:638-655, RP:110-208 ; BL:188-275, 280-347 | `fire.disable-all-fire-spread`, `fire.disable-fire-spread-blocks`, `regions.high-frequency-flags` | M `FireBlock.tick` / `tryCatchFire` |
| lava-fire | Constr. + pur (HF) | BL:209, 256 ; RP (flags `LAVA_FIRE`) | `fire.disable-lava-fire-spread` | E `BlockEvent.FluidPlaceBlockEvent` |
| lightning | Pur | `WorldGuardWeatherListener.java:75-96` ; BL:204, 270 | `weather.prevent-lightning-strike-blocks`, `weather.disable-lightning-strike-fire` | E `EntityJoinLevelEvent` (+ M `LightningBolt.spawnFire` pour la config feu) |
| snow-fall | Pur | BL:506-524 | `dynamics.disable-snow-formation`, `dynamics.snow-fall-blocks` | M `ServerLevel.tickChunk` |
| ice-form | Pur | BL:494-504 | `dynamics.disable-ice-formation` | M `ServerLevel.tickChunk` |
| snow-melt | Pur | BL:695-705 | `dynamics.disable-snow-melting` | M `SnowLayerBlock.randomTick` |
| ice-melt | Pur | BL:678-688 | `dynamics.disable-ice-melting` | M `IceBlock.melt` |
| frosted-ice-melt | Pur | BL:689-694 | aucune | M `IceBlock.melt` (même) |
| mushroom-growth | Pur | BL:567-577 | `dynamics.disable-mushroom-spread` | M `MushroomBlock.randomTick` |
| leaf-decay | Pur | BL:444-465 | `dynamics.disable-leaf-decay` | M `LeavesBlock.randomTick` |
| grass-growth | Pur | BL:579-589 | `dynamics.disable-grass-growth` | M `SpreadingSnowyDirtBlock.randomTick` |
| mycelium-spread | Pur | BL:591-602 | `dynamics.disable-mycelium-spread` | M (même) |
| vine-growth | Pur | BL:604-615, `handleGrow` | `dynamics.disable-vine-growth` | E `CropGrowEvent.Pre` (lianes à tête) + M `VineBlock.randomTick` |
| rock-growth | Pur | BL:617-628 | `dynamics.disable-rock-growth` | M `BuddingAmethystBlock`, `PointedDripstoneBlock` |
| sculk-growth | Pur | BL:630-641 | `dynamics.disable-sculk-growth` | M `SculkVeinBlock`, `SculkSpreader$ChargeCursor` |
| crop-growth | Pur | BL:646-668 | `dynamics.disable-crop-growth` | E `BlockEvent.CropGrowEvent.Pre` + M (pitcher, pousse de bambou) |
| soil-dry | Pur | BL:706-715 | `dynamics.disable-soil-dehydration` | M `FarmBlock.randomTick` |
| moisture-change | Pur | BL:747-762 | `dynamics.disable-soil-moisture-change` | M (même) |
| coral-fade | Pur | BL:716-725 | `dynamics.disable-coral-block-fade` | M 4 classes corail |
| copper-fade | Pur | BL:526-536 | `dynamics.disable-copper-block-fade` | M 3 classes cuivre |
| lava-harden | Pur | BL:538-549 | `dynamics.disable-lava-harden` | E `FluidPlaceBlockEvent` |
| water-flow | Pur, **à la source**, HF seulement | BL:172-176 | `regions.high-frequency-flags`, `physics.disable-water-damage-blocks` | M `FlowingFluid.canSpreadTo` |
| lava-flow | Pur, **à la source**, HF seulement | BL:178-182 | idem + `fire.lava-spread-blocks` | M (même) |
| (liquide entrant) | Constr. depuis la source | EA:729-765 ; RP:123-126 | `regions.protect-against-liquid-flow` | M (même) |
| use-dripleaf | Constr. (`INTERACT`, `USE_DRIPLEAF`) | EA:500-544 (l.534-537), 624-629 ; RP:246-313 | aucune | M `BigDripleafBlock.entityInside` + E `ProjectileImpactEvent` |
| firework-damage | Voir §2 | EA:936-937 ; RP:456-531 | aucune | E `LivingAttackEvent` |
| potion-splash | Voir §2 | EA:1104-1140, 1173-1207 ; RP:345-347, 456-531 | aucune | M `ThrownPotion`, `AreaEffectCloud` + E `EntityJoinLevelEvent` |
| exp-drops | Pur (défaut ALLOW) | RP:340-343 ; EA:821-885 ; `WorldRulesListener.java:41-50` | `protection.disable-xp-orb-drops` | E `EntityJoinLevelEvent` (`ExperienceOrb`) |
| distributeur | Constr. depuis le distributeur | EA:1142-1171, 1245-1310 | aucune | M `DispenserBlock.dispenseFrom` |
| poses par non-joueurs | Constr. / pur | EA:348-390 | voir ci-dessus | E `EntityPlaceEvent` + M |
| plaques, fil | Constr. (`INTERACT`, `USE`) | EA:500-544, 624-629 ; RP:296-298 | aucune | M `entityInside` |
| œufs de tortue | Constr. (`TRAMPLE_BLOCKS`) | EA:336-346, 500-544 ; EL:130-148 ; PL:~300-330 | `turtle-egg.disable-{creature,player}-trampling` | M `TurtleEggBlock.destroyEgg` |
| dégâts sans joueur sur animaux/décors | Constr. | RP:456-531 ; EL:222-373 ; `WorldGuardHangingListener.java:54-105` | `mobs.block-{painting,item-frame,armor-stand}-destroy` | E `LivingAttackEvent`, `ProjectileImpactEvent` |

## 2. Détails par crochet

### 2.1 Événements Forge (publication vérifiée par javap)

- **`LivingDestroyBlockEvent`** (annulable ; entité + position), publié par `ForgeHooks.canEntityDestroy` -> `ForgeEventFactory.onEntityDestroyBlock`.
  `EnderDragon.checkWalls` l'appelle avant `removeBlock` ; `WitherBoss.customServerAiStep` l'appelle pour la casse au corps à corps.
  Trier par `getEntity()`. `BreakDoorGoal` passe aussi par là (`mobs.block-zombie-door-destruction`, hors liste, gratuit à ajouter).
- **`EntityPlaceEvent`** : `EnderMan$EndermanLeaveBlockGoal.tick` appelle `ForgeEventFactory.onBlockPlace`. `BuildProtectionHandler.onPlace`
  sort aujourd'hui pour tout non-`ServerPlayer` : ajouter la branche enderman.
- **`EntityJoinLevelEvent`** (annulable), publié dans `PersistentEntitySectionManager.addEntity`. Filtres obligatoires :
  `loadedFromDisk()` faux, côté serveur, pas un joueur, plateforme démarrée.
  **Piège** : il repasse à un changement de dimension (`Entity.changeDimension` -> `ServerLevel.addDuringTeleport`, `loadedFromDisk` faux) :
  annuler supprimerait l'entité. Noter l'UUID à `EntityTravelToDimensionEvent` et l'exempter.
  Les apparitions à la génération de chunk passent aussi avec `loadedFromDisk` faux (`addWorldGenChunkEntities` -> `addEntity(e, false)`) : bloquées, comme le plugin.
  - Apparitions (`Mob`) : comme `CreatureSpawnEvent`, couvre toutes les raisons (naturel, générateur, œuf, `/summon`, reproduction).
    Ordre EL:637-698 : familier apprivoisé si `allow-tamed-spawns` ; `block-creature-spawn` ; `mob-spawning` DENY (sous `useRegionsCreatureSpawnEvent`) ;
    `deny-spawn` contient le type (comparer `EntityTypes.get(clé du registre Forge)`) ; slimes `y>=60` naturels (la raison n'est pas connue ici :
    il faudrait `MobSpawnEvent.FinalizeSpawn`). `block-plugin-spawning` n'a pas d'équivalent Forge.
  - `LightningBolt` : couvre foudre naturelle, trident, commande. Bloc jugé = celui de l'impact, ou dessous s'il est d'air.
  - `ExperienceOrb` : `ExperienceOrb.award` -> `addFreshEntity` (sauf fusion avec un orbe existant, qui n'en crée pas : sans conséquence).
  - `AreaEffectCloud` (potion persistante, `ThrownPotion.makeAreaOfEffectCloud`) : `potion-splash` en règle de construction à la position du nuage.
- **`FluidPlaceBlockEvent`** (position, `getLiquidPos()`, état). **L'annulation est ignorée** par les appelants : faire `setNewState(getOriginalState())`.
  - `LavaFluid.randomTick` (deux appels, pose de feu) : `lava-fire`, jugé depuis `getLiquidPos()`.
  - `FluidInteractionRegistry$InteractionInformation` (lambda, puis `setBlockAndUpdate`) : obsidienne, pierre taillée, basalte. `LiquidBlock` passe par
    `FluidInteractionRegistry.canInteract`, pas par `shouldSpreadLiquid`. `LavaFluid.spreadTo` (pierre) le publie aussi. -> `lava-harden`.
    Refus : la lave reste lave, le son de grésillement joue quand même (`levelEvent 1501`).
- **`CropGrowEvent.Pre`** (`Result.DENY`), via `ForgeHooks.onCropsGrowPre`, présent dans `CropBlock`, `StemBlock`, `CactusBlock`, `SugarCaneBlock`,
  `BambooStalkBlock`, `SweetBerryBushBlock`, `NetherWartBlock`, `CocoaBlock`, `GrowingPlantHeadBlock.randomTick` (algues, lianes du Nether et des grottes).
  Trier par bloc comme `Materials.isCrop` (l.1349) / `isVine` (l.1365) : les lianes de grotte sont les deux, les deux flags s'appliquent.
  La poudre d'os n'est pas bloquée. Écart : pour un fruit de tige, la position est celle de la **tige**, pas du melon (débordement d'une case possible à la frontière).
  `TorchflowerCropBlock` : supposé passer par `CropBlock` (à vérifier).
- **`LivingAttackEvent`** : `FireworkRocketEntity.dealExplosionDamage` fait `hurt(damageSources().fireworks(...))` ; l'entité directe est la fusée.
  Traiter **avant** le retour anticipé `attacker == null` de `EntityProtectionHandler.onLivingAttack`.
- **`ProjectileImpactEvent`** : publié par `AbstractHurtingProjectile`, `AbstractArrow`, `ThrowableProjectile`, `FireworkRocketEntity`.
- **`FarmlandTrampleEvent`** : déjà traité. `EntityMobGriefingEvent` (entité sans position) : inutile ici, la cible n'est pas connue.

### 2.2 Règles d'appartenance : potions et feux d'artifice

RP:456-531, avec le flag ajouté aux flags de l'événement :
- victime joueur (hors PvP) ou monstre/ambiant : refus seulement si DENY ;
- animal non hostile : `testBuild(DAMAGE_ANIMALS, flag)` ; reste : `testBuild(INTERACT, flag)` ; décor : `testBuild(flag)`.
  Donc `allow` ouvre aux non-membres, vide = membres seulement, `deny` = personne.
- PvP : `combine(flag, PVP)`.
Potion jetée (EA:1104-1140) : jugée par victime ; `mob-damage` ajouté si lanceur monstre et victime joueur ; victime refusée = intensité 0.
Nuage (EA:1190-1207) : seuls les effets de dégâts (`Materials.hasDamageEffect`, l.1457) sont jugés à l'application.

### 2.3 Mixins (cibles et descripteurs vérifiés par javap)

`S = BlockState;ServerLevel;BlockPos;RandomSource)V`, soit
`(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V`.

| Classe.méthode | Descripteur | Injection | Remarque |
|---|---|---|---|
| `SnowGolem.aiStep` | `()V` | `@Redirect` `Level.setBlockAndUpdate` | |
| `EnderMan$EndermanTakeBlockGoal.tick` | `()V` | `@Redirect` `BlockPos.equals(Object)` -> faux si refus | rediriger `removeBlock` **dupliquerait** le bloc (`setCarriedBlock` suit). `@Shadow` l'enderman pour le monde |
| `Ravager.aiStep` | `()V` | `@Redirect` `Level.destroyBlock` | feuilles |
| `CropBlock.entityInside` | `(BlockState;Level;BlockPos;Entity)V` | `@Redirect` `Level.destroyBlock` | cultures écrasées par le ravageur |
| `FireBlock.tryCatchFire` | `(Level;BlockPos;I RandomSource;I Direction)V` (privé) | `@Inject HEAD` annulable | source = `pos.relative(face)`. Refus : retirer aussi le feu voisin (BL:280-347) |
| `FireBlock.tick` | S | `@Redirect` `ServerLevel.setBlock` **ordinal 1** (ordinal 0 = âge du feu) | nouveau feu ; `allowsFrom(feu, cible, BLOCK_PLACE, LIGHTER, FIRE_SPREAD)` + DENY pur |
| `SpreadingSnowyDirtBlock.randomTick` | S | `@Redirect` `setBlockAndUpdate` **ordinal 1** | herbe/mycélium selon l'état ; l'ordinal 0 est le retour en terre, à laisser |
| `MushroomBlock.randomTick` | S | `@Redirect` `ServerLevel.setBlock` | |
| `LeavesBlock.randomTick` | S | `@Inject HEAD` si `decaying(state)` et refus | |
| `VineBlock.randomTick` | S | `@Inject HEAD` annulable | ne fait que propager (9 `setBlock`, aucun retrait, javap) |
| `BuddingAmethystBlock.randomTick` | S | `@Redirect` `setBlockAndUpdate` | |
| `PointedDripstoneBlock.grow` (privé statique) | `(ServerLevel;BlockPos;Direction)V` | `@Inject HEAD` | juger `pos.relative(dir)` (de mémoire). Ne pas couper `randomTick` : il remplit aussi les chaudrons. `growStalagmiteBelow` passe probablement par là (à vérifier) |
| `SculkVeinBlock.attemptPlaceSculk` | `(SculkSpreader;LevelAccessor;BlockPos;RandomSource)Z` | `@Inject HEAD` | débordement d'un bloc possible à la frontière |
| `SculkSpreader$ChargeCursor.update` | `(LevelAccessor;BlockPos;RandomSource;SculkSpreader;Z)V` | `@Inject HEAD` (position du curseur) | |
| `IceBlock.melt` | `(BlockState;Level;BlockPos)V` | `@Inject HEAD` | `FrostedIceBlock` ne la redéfinit pas ; `disableIceMelting` ne vaut que pour `ICE` |
| `SnowLayerBlock.randomTick` | S | `@Inject HEAD` | |
| `ServerLevel.tickChunk` | `(LevelChunk;I)V` | `@Redirect` `Biome.shouldFreeze` et `Biome.shouldSnow` | rendre faux |
| `FarmBlock.randomTick` | S | `@Redirect` `setBlock` (moisture-change) et `turnToDirt` (soil-dry) | le `turnToDirt` de `tick` (bloc plein posé dessus) reste libre |
| `CoralBlock`, `CoralPlantBlock`, `CoralFanBlock`, `CoralWallFanBlock` `.tick` | S | un mixin multi-cible, `HEAD` | ces `tick` ne font que blanchir |
| `WeatheringCopperFullBlock`, `...SlabBlock`, `...StairBlock` `.randomTick` | S | un mixin multi-cible, `HEAD` | |
| `PitcherCropBlock.randomTick` | S | `@Redirect` de `grow(ServerLevel;BlockState;BlockPos;I)V` | aucun `CropGrowEvent` ; couper `grow` bloquerait la poudre d'os |
| `BambooSaplingBlock.randomTick` | S | `@Redirect` `growBamboo` | idem |
| `FlowingFluid.canSpreadTo` | `(BlockGetter;BlockPos;BlockState;Direction;BlockPos;BlockState;FluidState;Fluid)Z` | `@Inject HEAD`, rendre faux | chemin chaud : sortir tout de suite si ni HF ni `protect-against-liquid-flow`. Appelé par `spread` et `spreadToSides` |
| `BasePressurePlateBlock` / `TripWireBlock` `.entityInside` | `(BlockState;Level;BlockPos;Entity)V` | `@Inject HEAD` annulable | seul point qui déclenche un appui ; boutons en bois pressés par flèche : `ButtonBlock.entityInside` existe, à couvrir aussi |
| `BigDripleafBlock.entityInside` | idem | `@Inject HEAD` | le tir sur la feuille passe par `ProjectileImpactEvent` |
| `TurtleEggBlock.destroyEgg` (privé) | `(Level;BlockState;BlockPos;Entity;I)V` | `@Inject HEAD` | appelé par `stepOn` et `fallOn`. `RemoveBlockGoal.tick` (zombies) enlève l'œuf **sans** y passer : `@Redirect` de `Level.removeBlock` en plus |
| `ThrownPotion.applySplash` | `(List;Entity)V` (privé) | `@Redirect` `Level.getEntitiesOfClass` pour filtrer | |
| `AreaEffectCloud.tick` | `()V` | `@Redirect` `Level.getEntitiesOfClass` | |
| `DispenserBlock.dispenseFrom` | `(ServerLevel;BlockPos)V` | `@Inject` avant `DispenseItemBehavior.dispense` + `RETURN` | §3 |
| `LightningBolt.spawnFire` (privé) | `(I)V` | `@Inject HEAD` | seulement pour `disable-lightning-strike-fire` |

## 3. Limites connues

**Distributeur** (le plugin ne traite pas le dropper, et `DropperBlock.dispenseFrom` est redéfini : parité naturelle).
Aucun événement Forge. Dans le mixin :
1. juger avant le tir selon l'objet (EA:1142-1171, 1245-1310) : `posé = pos.relative(face)`, `cliqué = posé.relative(face)` ; seau -> `posé` ;
   briquet, poudre d'os, objets appliqués au bloc -> `posé` ; TNT -> `cliqué` (flag `TNT`) + `posé` ; wagonnet -> `cliqué` ;
   bateau, porte-armure, cristal, œuf -> `posé` ; boîte de Shulker -> `posé`. Règle : `allowsFrom(pos du distributeur, cible, ...)`.
2. poser une variable « distributeur en cours » que `EntityJoinLevelEvent` recopie dans les données persistantes de l'entité créée
   (flèche, boule de feu, TNT, potion, fusée). Explosions, dégâts et feu prennent cette origine au lieu de la position courante (corrige §0.5).
`SmallFireball.onHitBlock` sans lanceur pose le feu par `setBlockAndUpdate` sans événement : à juger dans `ProjectileImpactEvent`
(`ghast-fireball` pur quand aucun joueur, BL:262, + construction depuis le distributeur). Vérifier en jeu qu'un `ImpactResult` de refus
empêche bien `onHit` (non lu). Pour la TNT allumée par une flèche enflammée, même point.

**Poses et casses par des non-joueurs.** Enderman, golem, wither, dragon, ravageur : traités. Le plugin transforme en plus *tout*
`EntityChangeBlockEvent` (mouton qui broute, lapin, poisson d'argent, villageois...) en règle de construction depuis la position de la
créature (EA:348-390) : ne compte qu'à la frontière, pas d'événement Forge avec position. Je propose de ne pas le porter. Blocs qui
tombent venus de l'extérieur : sans `use-paper-entity-origin` (défaut faux), le plugin ne les arrête pas non plus.

**Plaques et œufs.** Non-membre d'une région : ne peut pas presser une plaque sans `use`/`interact` allow (parité). Une créature présente
dans la région vaut « membre » par sa position. Config piétinement : créature et joueur séparés.

**Dégâts sans joueur.** Étendre `EntityProtectionHandler` :
- `LivingAttackEvent` : attaquant non joueur sur une créature non hostile -> `allowsFrom(origine attaquant, cible, DAMAGE_ANIMALS)`.
  Origine = position de l'attaquant ; distributeur pour un projectile marqué ; `NON_MEMBER` pour un familier dont le maître est absent
  ou une TNT sans auteur. Conséquence de parité : un loup ou un zombie **déjà dans** la région peut y tuer les animaux (un monstre
  qui vise un joueur agit avec les droits de ce joueur, `Cause.java:290-355`).
- porte-armures, cadres, tableaux n'ont **aucun** crochet dans `ArmorStand`/`ItemFrame`/`HangingEntity` (javap) : passer par
  `ProjectileImpactEvent` (aujourd'hui limité aux projectiles d'un joueur, l.95-105), avec les configs `block-*-destroy`
  et les flags `ENTITY_PAINTING_DESTROY` / `ENTITY_ITEM_FRAME_DESTROY` (EL:891-906).
- flèche sans lanceur : la source de dégâts désigne probablement la flèche elle-même (de mémoire) ; raisonner sur `getDirectEntity()`.

## 4. Champs de configuration manquants dans `ForgeWorldConfiguration`

Tous déclarés dans `WorldConfiguration`, aucun chargé. Clés et défauts de CFG (l.162-290), faux sauf mention.
- `protection.disable-xp-orb-drops`
- `physics.disable-water-damage-blocks` (Set) ; `ignition.block-lighter`
- `fire.` : `disable-lava-fire-spread`, `disable-all-fire-spread`, `disable-fire-spread-blocks` (Set), `lava-spread-blocks` (Set)
- `mobs.` : `block-wither-explosions`, `block-wither-block-damage`, `block-enderdragon-block-damage`, `disable-enderman-griefing`,
  `disable-snowman-trails`, `allow-tamed-spawns` (**vrai**), `block-plugin-spawning` (**vrai**), `block-above-ground-slimes`,
  `block-{painting,item-frame,armor-stand}-destroy`, `block-zombie-door-destruction`, et `block-creature-spawn` (Set, chargé hors du bloc cité)
- `crops.`, `turtle-egg.`, `sniffer-egg.` : `disable-{creature,player}-trampling`
- `weather.` : `prevent-lightning-strike-blocks` (Set), `disable-lightning-strike-fire`
- `dynamics.` : `disable-{mushroom-spread, ice-melting, snow-melting, snow-formation, ice-formation, leaf-decay, grass-growth,
  mycelium-spread, vine-growth, rock-growth, sculk-growth, crop-growth, soil-dehydration, soil-moisture-change, coral-block-fade,
  copper-block-fade, lava-harden}`, `snow-fall-blocks` (Set)
- `simulation.sponge.*` (hors liste ; utilisé par BL:121-138).
Global : `regions.use-creature-spawn-event` / `activityHaltToggle` sont côté `ConfigurationManager` (déjà chargé).
`regions.high-frequency-flags` et `protect-against-liquid-flow` sont chargés (défaut faux). `fake-player-build-override` : nous faux, plugin vrai.
`sniffer-egg` : aucun piétinement destructeur vu en 1.20.1 (non vérifié).

## 5. Ordre de travail conseillé

1. Corriger le chargement des régions (§0.1) et charger la configuration (§4).
2. Tout ce qui est événement : dragon, wither, pose enderman, `EntityJoinLevelEvent` (spawn, foudre, XP), cultures, fluides, feux d'artifice.
3. Mixins « HEAD » simples (fonte, feuilles, corail, cuivre, neige, plaques, feuille, œufs).
4. Feu, écoulements, distributeur (les trois à plus fort risque).
Chaque flag passe de PENDING à ENFORCED dans `logic/FlagStatus.java` et `docs/protection-flags.md` (`FlagStatusTest`).
Nouveaux gestionnaires à enregistrer dans `ProtectionFeature`. Mixins à inscrire dans `erinium_roleplay.mixins.json`, clé `mixins`.

## 6. GameTests déterministes

Règles communes : une case témoin hors région (ou le flag non posé) prouve que le déclencheur fonctionne ; poser la région avant toute
requête de la case (cache 2 ticks) ; hasard = `RandomSource rng = RandomSource.create(42)` et boucle (résultat reproductible) ;
tout ce qui lit la lumière attend `helper.runAfterDelay(5, ...)` (mise à jour différée) ; les essais qui modifient la configuration du
monde (`highFreqFlags`...) vont dans leur propre `batch` et la restaurent. Le monde de test coupe l'apparition naturelle et la météo.
`state` = `level.getBlockState(abs)`.

| Cas | Déclencheur |
|---|---|
| dragon, wither | `ForgeHooks.canEntityDestroy(level, abs, entité créée non ajoutée)` doit rendre faux |
| enderman prise/pose | réflexion sur `EnderMan$EndermanTakeBlockGoal(EnderMan)` / `LeaveBlockGoal`, `tick()` en boucle avec un seul bloc candidat |
| golem de neige | `helper.spawn(SNOW_GOLEM)` sur sol plein, attendre 5 ticks (la pose sans test de biome est de mémoire) |
| ravageur | `ravager.horizontalCollision = true; ravager.aiStep()` dans des feuilles ; `state.entityInside(...)` sur une culture |
| mob-spawning, deny-spawn | `helper.spawn(PIG)` puis `assertEntityNotPresent` (+ contrôle hors région) |
| foudre | `level.addFreshEntity(bolt)` rend faux |
| exp-drops | `ExperienceOrb.award(level, vec, 5)` puis compter les orbes |
| cultures, lianes à tête | `state.randomTick(level, abs, rng)` en boucle, lumière >= 9 |
| herbe, mycélium, champignons, lianes, améthyste | idem ; compter les blocs apparus dans la zone, pas une case précise |
| stalactite | `randomTick` en boucle avec eau au-dessus du support |
| sculk | `SculkSpreader.createLevelSpreader()`, `addCursors`, `updateCursors(level, pos, rng, true)` |
| feuilles | état `PERSISTENT=false, DISTANCE=7`, un `randomTick` |
| fonte glace/neige | glowstone adjacente, un `randomTick` |
| glace givrée | `state.tick(level, abs, rng)` en boucle |
| gel et neige | `/fillbiome` en biome froid, `level.setRainLevel(1)`, `level.tickChunk(chunk, 0)` des milliers de fois ; le plus fragile (`batch` à part) |
| terre labourée | humidité 0 sans eau : `randomTick` ; eau adjacente : retour à 7 |
| corail | corail vivant sans eau : `state.tick(...)` |
| cuivre | `randomTick` en boucle (2000 essais) |
| feu | planches autour, `state.tick(level, abs, rng)` en boucle ; éteindre à la fin |
| lave qui enflamme | `level.getFluidState(abs).randomTick(level, abs, rng)` en boucle |
| écoulements | poser la source, `level.getFluidState(abs).tick(level, abs)` |
| durcissement | poser lave puis eau adjacente (immédiat) |
| plaques, fil, feuille | `state.entityInside(level, abs, cochon)` puis lire `POWERED` / `TILT` |
| œufs | `Blocks.TURTLE_EGG.stepOn(...)` en boucle (chance 1/100) ; `fallOn` avec un non-zombie (1/3) |
| distributeur | remplir, `state.tick(level, abs, rng)` (appelle `dispenseFrom`) |
| potion | potion jetée avec `shoot` puis attendre ; nuage : `addFreshEntity(AreaEffectCloud)` puis attendre |
| fusée | `FireworkRocketEntity` à durée de vie 0 avec une étoile |
| dégâts sans joueur | `animal.hurt(damageSources().mobAttack(loup), 1)` avec le loup dehors puis dedans |

## 7. Non vérifié

Comportement à l'exécution (tout) ; position exacte jugée dans `PointedDripstoneBlock.grow` et `growStalagmiteBelow` ;
`TorchflowerCropBlock` ; effet d'`ImpactResult` sur `onHit` ; `ButtonBlock.entityInside` (signature vue, chemin non lu) ;
golem sans test de biome ; source de dégâts d'une flèche sans lanceur ; pose par Semelles givrantes (flag `frosted-ice-form`, hors liste) ;
perte de `deny-spawn` non reproduite en jeu ; coût en performance des redirections sur fluides, plaques et ticks aléatoires.
