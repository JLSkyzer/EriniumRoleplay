# Flags de protection : ce qui agit

Généré à partir de `Flags.java` et de `protection/logic/FlagStatus.java`. Un flag qui n'est pas « appliqué » se pose
et se sauvegarde, et `/rg flag` le signale au moment de la pose.

Les flags passent par les événements Forge ; là où Forge n'en publie pas, par un mixin.

- **appliqué** : 101
- **second plan** : 0
- **sans effet en 1.20.1** : 2

| Flag | Statut | Par quoi |
|---|---|---|
| `passthrough` | appliqué | cœur WorldGuard (calcul d'appartenance) |
| `nonplayer-protection-domains` | appliqué | cœur WorldGuard (pistons) |
| `build` | appliqué | cœur WorldGuard : toute question de construction |
| `block-break` | appliqué | `BlockEvent.BreakEvent`, seau qui puise |
| `block-place` | appliqué | `BlockEvent.EntityPlaceEvent`, `FillBucketEvent`, `BlockToolModificationEvent` |
| `use` | appliqué | `PlayerInteractEvent.RightClickBlock` (portes, boutons, leviers) ; mixin pour les plaques, fils et boutons pressés par une entité |
| `interact` | appliqué | `PlayerInteractEvent.RightClickBlock`, `PlayerInteractEvent.EntityInteract` |
| `damage-animals` | appliqué | `LivingAttackEvent`, `AttackEntityEvent` |
| `pvp` | appliqué | `LivingAttackEvent`, `AttackEntityEvent` (jugé à la position des deux joueurs ; les opérateurs n'y échappent pas) |
| `sleep` | appliqué | `PlayerInteractEvent.RightClickBlock`, `PlayerSleepInBedEvent` |
| `respawn-anchors` | appliqué | `PlayerInteractEvent.RightClickBlock` |
| `tnt` | appliqué | `PlayerInteractEvent.RightClickBlock` ; `ExplosionEvent.Detonate` |
| `chest-access` | appliqué | `PlayerInteractEvent.RightClickBlock`, `EntityInteract` (wagonnets et bateaux à coffre) |
| `vehicle-place` | appliqué | `PlayerInteractEvent.RightClickBlock`, `PlayerInteractEvent.RightClickItem` (bateau sur l'eau) |
| `vehicle-destroy` | appliqué | `AttackEntityEvent`, `ProjectileImpactEvent` |
| `lighter` | appliqué | `BlockEvent.EntityPlaceEvent` (feu allumé par un joueur) |
| `ride` | appliqué | `EntityMountEvent` |
| `potion-splash` | appliqué | mixins `ThrownPotion` / `AreaEffectCloud` + apparition du nuage |
| `item-frame-rotation` | appliqué | `PlayerInteractEvent.EntityInteract` |
| `block-trampling` | appliqué | `BlockEvent.FarmlandTrampleEvent` (terre labourée) ; mixin `TurtleEggBlock` (œufs de tortue) |
| `firework-damage` | appliqué | `LivingAttackEvent` (mêmes règles d'appartenance que le plugin) |
| `use-anvil` | appliqué | `PlayerInteractEvent.RightClickBlock` |
| `use-dripleaf` | appliqué | mixin `BigDripleafBlock` (pied et projectile) |
| `wind-charge-burst` | sans effet en 1.20.1 | la fonction date de la 1.21 |
| `item-pickup` | appliqué | `EntityItemPickupEvent`, `PlayerXpEvent.PickupXp` |
| `item-drop` | appliqué | `ItemTossEvent` (l'objet est rendu à l'inventaire) |
| `exp-drops` | appliqué | `EntityJoinLevelEvent` (orbes d'expérience) |
| `mob-damage` | appliqué | `LivingAttackEvent` (monstre contre joueur ; les familiers sont exclus) |
| `creeper-explosion` | appliqué | `ExplosionEvent.Detonate` |
| `enderdragon-block-damage` | appliqué | `LivingDestroyBlockEvent` |
| `ghast-fireball` | appliqué | `ExplosionEvent.Detonate` |
| `other-explosion` | appliqué | `ExplosionEvent.Detonate` (lits, ancres, cristaux, autres) |
| `breeze-charge-explosion` | sans effet en 1.20.1 | la fonction date de la 1.21 |
| `wither-damage` | appliqué | `ExplosionEvent.Detonate` (wither et crânes), `LivingDestroyBlockEvent` |
| `enderman-grief` | appliqué | pose : `BlockEvent.EntityPlaceEvent` ; prise : mixin de l'objectif de l'enderman |
| `snowman-trails` | appliqué | mixin `SnowGolem.aiStep` |
| `ravager-grief` | appliqué | mixins `Ravager.aiStep`, `CropBlock.entityInside` |
| `entity-painting-destroy` | appliqué | `ExplosionEvent.Detonate` (le joueur relève de la construction) |
| `entity-item-frame-destroy` | appliqué | `ExplosionEvent.Detonate` (le joueur relève de la construction) |
| `mob-spawning` | appliqué | `EntityJoinLevelEvent` (un familier apprivoisé apparaît toujours) |
| `deny-spawn` | appliqué | `EntityJoinLevelEvent` |
| `pistons` | appliqué | `PistonEvent.Pre` (avec la construction depuis la zone du piston) |
| `fire-spread` | appliqué | mixin `FireBlock` (combustion et nouveaux foyers) |
| `lava-fire` | appliqué | `BlockEvent.FluidPlaceBlockEvent` |
| `lightning` | appliqué | `EntityJoinLevelEvent` |
| `snow-fall` | appliqué | mixin `ServerLevel.tickChunk` |
| `snow-melt` | appliqué | mixin `SnowLayerBlock.randomTick` |
| `ice-form` | appliqué | mixin `ServerLevel.tickChunk` |
| `ice-melt` | appliqué | mixin `IceBlock.melt` |
| `frosted-ice-melt` | appliqué | mixin `IceBlock.melt` |
| `frosted-ice-form` | appliqué | `BlockEvent.EntityPlaceEvent` (semelles givrantes d'un joueur) |
| `mushroom-growth` | appliqué | mixin `MushroomBlock.randomTick` |
| `leaf-decay` | appliqué | mixin `LeavesBlock.randomTick` |
| `grass-growth` | appliqué | mixin `SpreadingSnowyDirtBlock.randomTick` |
| `mycelium-spread` | appliqué | mixin `SpreadingSnowyDirtBlock.randomTick` |
| `vine-growth` | appliqué | `BlockEvent.CropGrowEvent.Pre` (lianes à tête), mixin `VineBlock.randomTick` |
| `rock-growth` | appliqué | mixins `BuddingAmethystBlock`, `PointedDripstoneBlock` |
| `sculk-growth` | appliqué | mixins `SculkVeinBlock`, `SculkSpreader` (la génération du monde n'est pas concernée) |
| `crop-growth` | appliqué | `BlockEvent.CropGrowEvent.Pre`, mixin (plante-outre, pousse de bambou) ; la poudre d'os reste permise |
| `soil-dry` | appliqué | mixin `FarmBlock.randomTick` |
| `coral-fade` | appliqué | mixin des quatre classes de corail |
| `copper-fade` | appliqué | mixin des trois classes de cuivre |
| `water-flow` | appliqué | mixin `FlowingFluid.canSpreadTo` (jugé à la case de départ) |
| `lava-flow` | appliqué | mixin `FlowingFluid.canSpreadTo` (jugé à la case de départ) |
| `moisture-change` | appliqué | mixin `FarmBlock.randomTick` |
| `lava-harden` | appliqué | `BlockEvent.FluidPlaceBlockEvent` |
| `weather-lock` | appliqué | session ; paquets de météo |
| `time-lock` | appliqué | session ; paquet d'heure renvoyé chaque seconde |
| `send-chat` | appliqué | `ServerChatEvent` |
| `receive-chat` | appliqué | mixin `PlayerList` (discussion seulement, pas `/say` ni `/me`) |
| `blocked-cmds` | appliqué | `CommandEvent` |
| `allowed-cmds` | appliqué | `CommandEvent` |
| `teleport` | appliqué | commande `/rg teleport` |
| `spawn` | appliqué | région du lieu de la mort, à `PlayerRespawnEvent` |
| `teleport-message` | appliqué | commande `/rg teleport` |
| `invincible` | appliqué | `LivingAttackEvent` (laisse passer `/kill` et le vide), feu éteint, faim figée |
| `fall-damage` | appliqué | `LivingAttackEvent` (chute et choc en vol) |
| `natural-health-regen` | appliqué | mixins `FoodData` / `Player` (vie rendue par la nourriture et le mode paisible) |
| `natural-hunger-drain` | appliqué | effort remis à zéro quand la saturation est vide |
| `entry` | appliqué | suivi des déplacements à chaque tick (retour à la dernière position permise), montures |
| `exit` | appliqué | suivi des déplacements |
| `exit-override` | appliqué | cœur de WorldGuard |
| `exit-via-teleport` | appliqué | téléportations reconnues au compteur du serveur (mixin accesseur) |
| `enderpearl` | appliqué | `EntityTeleportEvent.EnderPearl` |
| `chorus-fruit-teleport` | appliqué | `EntityTeleportEvent.ChorusFruit` |
| `greeting` | appliqué | suivi des déplacements |
| `farewell` | appliqué | suivi des déplacements |
| `greeting-title` | appliqué | titre envoyé au client |
| `farewell-title` | appliqué | titre envoyé au client |
| `notify-enter` | appliqué | message aux opérateurs |
| `notify-leave` | appliqué | message aux opérateurs |
| `game-mode` | appliqué | session du joueur (connexion, déplacement, déconnexion) |
| `heal-delay` | appliqué | session, une fois par seconde |
| `heal-amount` | appliqué | session, une fois par seconde |
| `heal-min-health` | appliqué | session, une fois par seconde |
| `heal-max-health` | appliqué | session, une fois par seconde |
| `feed-delay` | appliqué | session, une fois par seconde |
| `feed-amount` | appliqué | session, une fois par seconde |
| `feed-min-hunger` | appliqué | session, une fois par seconde |
| `feed-max-hunger` | appliqué | session, une fois par seconde |
| `deny-message` | appliqué | message envoyé à chaque refus (`%what%` remplacé) |
| `entry-deny-message` | appliqué | message du refus d'entrée |
| `exit-deny-message` | appliqué | message du refus de sortie |

## Limites connues des flags appliqués

- Les dégâts sur un animal ou un villageois sont jugés depuis l'endroit d'où vient l'attaque : un monstre **déjà dans** la région les y blesse.
- Les machines à joueur fictif sont soumises aux régions ; `regions.fake-player-build-override: true` les en dispense.
- Une explosion **partie de l'intérieur** d'une région (creeper qui y est entré) la casse, comme dans le plugin : poser `creeper-explosion deny` (ou `other-explosion deny`) pour l'interdire aussi.
- Un distributeur est jugé depuis sa case (tir, TNT, boule de feu, projectiles) ; le dropper ne l'est pas, comme dans le plugin.
- L'eau et la lave venues de dehors s'arrêtent à la frontière. Le feu venu de dehors ne brûle aucun bloc de la région, mais ses flammes peuvent y apparaître tant que `fire-spread` n'est pas refusé (comme dans le plugin).
- Avec `ride allow`, un étranger en selle ou en bateau à coffre ouvre le coffre par la touche d'inventaire.
- Pas encore contrôlés : tailler une citrouille, brosser un bloc suspect, entonnoir placé sous un coffre hors de la région.
