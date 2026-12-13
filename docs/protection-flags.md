# Flags de protection : ce qui agit

Généré à partir de `Flags.java` et de `protection/logic/FlagStatus.java`. Un flag qui n'est pas « appliqué » se pose
et se sauvegarde, et `/rg flag` le signale au moment de la pose.

Les flags appliqués passent tous par des événements Forge.

- **appliqué** : 41
- **second plan** : 60
- **sans effet en 1.20.1** : 2

| Flag | Statut | Par quoi |
|---|---|---|
| `passthrough` | appliqué | cœur WorldGuard (calcul d'appartenance) |
| `nonplayer-protection-domains` | appliqué | cœur WorldGuard (pistons) |
| `build` | appliqué | cœur WorldGuard : toute question de construction |
| `block-break` | appliqué | `BlockEvent.BreakEvent`, seau qui puise |
| `block-place` | appliqué | `BlockEvent.EntityPlaceEvent`, `FillBucketEvent`, `BlockToolModificationEvent` |
| `use` | appliqué | `PlayerInteractEvent.RightClickBlock` (portes, boutons, leviers). Les plaques de pression foulées ne sont pas encore couvertes |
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
| `potion-splash` | second plan | — |
| `item-frame-rotation` | appliqué | `PlayerInteractEvent.EntityInteract` |
| `block-trampling` | appliqué | `BlockEvent.FarmlandTrampleEvent` (terre labourée ; les œufs de tortue ne sont pas couverts) |
| `firework-damage` | second plan | — |
| `use-anvil` | appliqué | `PlayerInteractEvent.RightClickBlock` |
| `use-dripleaf` | second plan | — |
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
| `enderman-grief` | second plan | — |
| `snowman-trails` | second plan | — |
| `ravager-grief` | second plan | — |
| `entity-painting-destroy` | appliqué | `ExplosionEvent.Detonate` (le joueur relève de la construction) |
| `entity-item-frame-destroy` | appliqué | `ExplosionEvent.Detonate` (le joueur relève de la construction) |
| `mob-spawning` | appliqué | `EntityJoinLevelEvent` (un familier apprivoisé apparaît toujours) |
| `deny-spawn` | appliqué | `EntityJoinLevelEvent` |
| `pistons` | appliqué | `PistonEvent.Pre` (avec la construction depuis la zone du piston) |
| `fire-spread` | second plan | — |
| `lava-fire` | appliqué | `BlockEvent.FluidPlaceBlockEvent` |
| `lightning` | appliqué | `EntityJoinLevelEvent` |
| `snow-fall` | second plan | — |
| `snow-melt` | second plan | — |
| `ice-form` | second plan | — |
| `ice-melt` | second plan | — |
| `frosted-ice-melt` | second plan | — |
| `frosted-ice-form` | appliqué | `BlockEvent.EntityPlaceEvent` (semelles givrantes d'un joueur) |
| `mushroom-growth` | second plan | — |
| `leaf-decay` | second plan | — |
| `grass-growth` | second plan | — |
| `mycelium-spread` | second plan | — |
| `vine-growth` | second plan | — |
| `rock-growth` | second plan | — |
| `sculk-growth` | second plan | — |
| `crop-growth` | second plan | — |
| `soil-dry` | second plan | — |
| `coral-fade` | second plan | — |
| `copper-fade` | second plan | — |
| `water-flow` | second plan | — |
| `lava-flow` | second plan | — |
| `moisture-change` | second plan | — |
| `lava-harden` | appliqué | `BlockEvent.FluidPlaceBlockEvent` |
| `weather-lock` | second plan | — |
| `time-lock` | second plan | — |
| `send-chat` | second plan | — |
| `receive-chat` | second plan | — |
| `blocked-cmds` | second plan | — |
| `allowed-cmds` | second plan | — |
| `teleport` | appliqué | commande `/rg teleport` |
| `spawn` | second plan | — |
| `teleport-message` | appliqué | commande `/rg teleport` |
| `invincible` | second plan | — |
| `fall-damage` | second plan | — |
| `natural-health-regen` | second plan | — |
| `natural-hunger-drain` | second plan | — |
| `entry` | second plan | — |
| `exit` | second plan | — |
| `exit-override` | second plan | — |
| `exit-via-teleport` | second plan | — |
| `enderpearl` | second plan | — |
| `chorus-fruit-teleport` | second plan | — |
| `greeting` | second plan | — |
| `farewell` | second plan | — |
| `greeting-title` | second plan | — |
| `farewell-title` | second plan | — |
| `notify-enter` | second plan | — |
| `notify-leave` | second plan | — |
| `game-mode` | second plan | — |
| `heal-delay` | second plan | — |
| `heal-amount` | second plan | — |
| `heal-min-health` | second plan | — |
| `heal-max-health` | second plan | — |
| `feed-delay` | second plan | — |
| `feed-amount` | second plan | — |
| `feed-min-hunger` | second plan | — |
| `feed-max-hunger` | second plan | — |
| `deny-message` | appliqué | message envoyé à chaque refus (`%what%` remplacé) |
| `entry-deny-message` | second plan | — |
| `exit-deny-message` | second plan | — |

## Limites connues des flags appliqués

- Les traînées de neige d'un bonhomme de neige et les blocs qu'un enderman **prend** ne sont pas encore contrôlés.
- `enderman-grief`, `crop-growth` et `vine-growth` agissent déjà en partie (pose d'un enderman, pousse des cultures et des lianes à tête) ; ils restent « second plan » tant qu'ils ne sont pas complets.
- Les dégâts d'un monstre sur un animal ou un villageois, et les projectiles sans tireur joueur, ne le sont pas non plus.
- Les machines à joueur fictif sont soumises aux régions ; `regions.fake-player-build-override: true` les en dispense.
- Une explosion **partie de l'intérieur** d'une région (creeper qui y est entré) la casse, comme dans le plugin : poser `creeper-explosion deny` (ou `other-explosion deny`) pour l'interdire aussi.
- Un distributeur braqué vers une région (seau de lave, briquet, boule de feu) et l'eau, la lave ou le feu venus de dehors ne sont pas encore arrêtés (second plan).
- Avec `ride allow`, un étranger en selle ou en bateau à coffre ouvre le coffre par la touche d'inventaire.
- Pas encore contrôlés : tailler une citrouille, brosser un bloc suspect, entonnoir placé sous un coffre hors de la région.
