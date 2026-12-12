# Partie 2 « joueurs » : préparation (lecture seule, 2026-12-12)

Rien n'a été compilé ni lancé. « javap » = bytecode lu dans `forge-1.20.1-47.4.29_mapped_official_1.20.1.jar` et `worldedit-mod-7.2.15.jar`. Ce qui n'est pas vérifié est marqué **(non vérifié)**.

Abréviations : `S:` = `src/worldguard/java/com/sk89q/worldguard/session/` ; `H:` = `S:handler/` ; `B:` = `toreworkandaddtothemod/WorldGuard-version-7.0.x/worldguard-bukkit/src/main/java/com/sk89q/worldguard/bukkit/` ; `PML` = `B:listener/PlayerMoveListener.java` ; `WGPL` = `B:listener/WorldGuardPlayerListener.java` ; `WGEL` = `B:listener/WorldGuardEntityListener.java`.

## 0. Quatre constats à traiter avant tout

1. **`getGameMode()` rend toujours SURVIVAL et `setGameMode()` ne fait rien.** `ForgePlayer` (WorldEdit) ne les redéfinit pas, `AbstractPlayerActor` les code en dur (javap). `game-mode` serait muet ; `HealFlag`/`FeedFlag` croiraient tout le monde en survie (des dégâts/la faim sur un créatif).
2. **La météo de notre adaptateur est inversée.** Côté client (javap `ClientPacketListener.handleGameEvent`), `START_RAINING` pose le niveau de pluie à **0** et `STOP_RAINING` à **1**. `ForgeLocalPlayer.sendWeather` envoie `STOP_RAINING` pour « clear » : le joueur verrait la pluie. Il faut aussi `RAIN_LEVEL_CHANGE` et `THUNDER_LEVEL_CHANGE`.
3. **`setHealth(0)` ne tue pas sur Forge** : `LivingEntity.setHealth` ne passe pas par `die()` (pas de butin ni de message). Utiliser `die`/`kill` quand la valeur tombe à 0 (cas `heal-amount` négatif, `H:HealFlag.java:81-86`).
4. **`ServerChatEvent` part d'un fil d'arrière-plan** (`ForgeHooks.getServerChatSubmittedDecorator` → `Util.backgroundExecutor`, javap). Le gestionnaire de `send-chat` ne doit ni créer de session (`get`) ni toucher au monde : requête de région seule.

## 1. Tableau par flag

| Flag | Cœur | Plugin | Crochet Forge 1.20.1 | Essai |
|---|---|---|---|---|
| `entry` | `H:EntryFlag.java:52-68` (refus si état refusé, pas de bypass, type annulable ; anti-répétition 2 s) | `PML:82-153` + `S:Session.java testMoveTo` | suivi (§3) + `EntityMountEvent` | FakePlayer : valeur rendue par `testMoveTo` |
| `entry-deny-message` | `H:EntryFlag.java:56-61` (`printRaw`, couleurs) | idem ; perle/chorus `WGPL:391-399, 410-418` | idem | `lastMessage` |
| `exit` | `H:ExitFlag.java:73-111` | `PML:82-153` | suivi (§3) | FakePlayer |
| `exit-override` | `H:ExitFlag.java:83,103` | — | cœur | FakePlayer |
| `exit-via-teleport` | `H:ExitFlag.java:55,82` (seul usage de `MoveType.isTeleport`, avec RESPAWN) | `WGPL:424` (type TELEPORT) | détection de téléportation (§3) | `testMoveTo(..., TELEPORT)` + essai du détecteur sur joueur réel simulé |
| `exit-deny-message` | `H:ExitFlag.java:54,59-66` | `WGPL:391,410` | idem | `lastMessage` |
| `greeting` | `H:GreetingFlag.java:59-92` (à chaque changement de bloc, pas à la connexion) | suivi | suivi | FakePlayer : `lastMessage` |
| `farewell` | `H:FarewellFlag.java:58-96` | suivi | suivi | idem |
| `greeting-title` / `farewell-title` | mêmes + `util/MessagingUtil.sendStringToTitle` | `B:BukkitPlayer.java:177-183` (temps 10/70/20 si `titles-always-use-default-times`) | `ClientboundSetTitlesAnimationPacket(10,70,20)` avant les titres | paquets : joueur simulé à canal embarqué (§4) |
| `notify-enter` | `H:NotifyEntryFlag.java:52-71` → `broadcastNotification` (op 2, liste du serveur) | suivi | suivi | joueur simulé opérateur **dans la liste** |
| `notify-leave` | `H:NotifyExitFlag.java:58-65` | suivi | suivi | idem |
| `game-mode` | `H:GameModeFlag.java:59-93` (bypass respecté, restaure l'ancien mode) | changement manuel : `WGPL:100-116` (**code mort**, voir §6) ; déconnexion `PML:171` | session ; `PlayerEvent.PlayerChangeGameModeEvent` (annulable) si on veut bloquer `/gamemode` | FakePlayer non opérateur : `gameMode.getGameModeForPlayer()` |
| `heal-delay/amount/min/max` | `H:HealFlag.java:44-89` (tick ; pas de bypass ; invincible/créatif épargnés si montant < 0 ; `delay<=0` = instantané) | `B:session/BukkitSessionManager.java:86-104` (toutes les 20 ticks, `S:AbstractSessionManager.RUN_DELAY`) | `TickEvent.ServerTickEvent` END, 1 fois sur 20 | `session.tick(local)` direct |
| `feed-delay/amount/min/max` | `H:FeedFlag.java:44-87` | idem | idem | idem |
| `invincible` | `H:InvincibilityFlag.java:50-74` (`worldguard.god.override-regions` annule un `deny`) ; `S:Session.isInvincible` | `B:listener/InvincibilityListener.java:58-110` (dégâts annulés, feu éteint, faim figée, `invincibility-removes-mobs`) | `LivingAttackEvent` (HIGHEST) ; `clearFire()` au tick (aucun événement d'embrasement) ; faim : voir ci-dessous | `ForgeHooks.onPlayerAttack(...)` |
| `fall-damage` | — | `B:listener/RegionFlagsListener.java:116-139` (FALL et FLY_INTO_WALL, sans bypass) | `LivingAttackEvent` si `source.is(DamageTypes.FALL)` ou `FLY_INTO_WALL` | `onPlayerAttack(p, damageSources().fall(), 4)` |
| `natural-health-regen` | — | `WGEL:786-808` (REGEN et SATIATED seulement ; sans bypass) | **mixin** (`LivingHealEvent` ne dit pas la cause : potions comprises) | `onPlayerPreTick` + `getFoodData().tick(p)` |
| `natural-hunger-drain` | — | `WGEL:810-826` (baisse non due à un objet ; sans bypass) | pas de `FoodLevelChangeEvent` : `PlayerTickEvent` START, remettre l'épuisement à 0 | idem |
| `enderpearl` | — | `WGPL:385-403` (bypass ; zone de départ puis d'arrivée ; puis `testMoveTo` TELEPORT `:424`) | `EntityTeleportEvent.EnderPearl` (annulé → perle consommée, sans dégâts, javap) | `ForgeEventFactory.onEnderPearlLand(...)` |
| `chorus-fruit-teleport` | — | `WGPL:404-422` | `EntityTeleportEvent.ChorusFruit` | `ForgeEventFactory.onChorusFruitTeleport(...)` |
| `spawn` (groupe MEMBERS par défaut) | — | `WGPL:332-349` (région lue **au lieu de la mort**) puis `PML:62-68` (`RESPAWN`, forcé) | `PlayerEvent.Clone` (lieu de mort) → `PlayerRespawnEvent` (téléporter, puis `testMoveTo(RESPAWN, true)`) ; ignorer `isEndConquered` | poster les deux événements ; position réelle : joueur simulé |
| `weather-lock` | `H:WeatherLockFlag.java:47-72` | `B:BukkitPlayer.java:126-139` | état par UUID + renvoi à `ServerTickEvent` END (le serveur rediffuse pendant les transitions, javap `advanceWeatherCycle`) | état stocké ; paquets : canal embarqué |
| `time-lock` (`"6000"`, `"+6000"`) | `H:TimeLockFlag.java:51-85` | `B:BukkitPlayer.java:142-159` | état par UUID + `ClientboundSetTimePacket` à `ServerTickEvent` END (le serveur rediffuse tous les 20 ticks, javap `tickChildren`) | idem |
| `send-chat` | — | `WGPL:156-170` (refus avec `deny-message`, `%what%`=chat ; **sans bypass**) | `ServerChatEvent` (annulable, chat public seul) | `ForgeHooks.onServerChatSubmittedEvent(p,"x",c) == null` |
| `receive-chat` | — | `WGPL:172-183` (retire des destinataires ; annule si plus personne et `cancel-chat-without-recipients`) | **mixin** : aucun événement par destinataire | joueurs simulés dans la liste + `PlayerList.broadcastChatMessage` |
| `blocked-cmds` / `allowed-cmds` | `util/command/CommandFilter.java` (dans `src/worldguard`) | `WGPL:432-453` (bypass respecté, `deny-message`, `%what%`=« use /cmd ») | `CommandEvent` (annulable) | `GameTestPlayers.command(stranger, "me x")` rend 0 |

## 2. `ForgeLocalPlayer` / `LocalPlayer`

Méthodes réellement appelées par les gestionnaires et la session : `getUniqueId`, `getName`, `getLocation`, `getWorld`, `getExtent` (final, = `getWorld`), `hasPermission`, `hasGroup` (domaines de région), `printRaw`, `printInfo`, `sendTitle`, `getGameMode`, `setGameMode`, `getHealth`, `setHealth`, `getMaxHealth`, `getFoodLevel`, `setFoodLevel`, `setSaturation`, `getPlayerWeather`, `setPlayerWeather`, `resetPlayerWeather`, `isPlayerTimeRelative`, `getPlayerTimeOffset`, `setPlayerTime`. (`ForgeStringMatcher.replaceMacros` : `getName`, `getUniqueId`, `getWorld().getName()`, `getHealth`.)

**Aucune ne lève d'exception. Factices, vides ou fausses :**

| Méthode | Aujourd'hui | À faire |
|---|---|---|
| `getGameMode` (héritée) | constante SURVIVAL | `GameModes.get(handle.gameMode.getGameModeForPlayer().getName())` |
| `setGameMode` (héritée) | vide | `handle.setGameMode(GameType.byName(mode.getId()))` |
| `getPlayerWeather` | `null` constant | rendre la valeur imposée, `null` sinon |
| `setPlayerWeather` | inversée, non persistante | stocker par UUID ; `clear` / `rain` / `thunder_storm` → début/fin + niveaux |
| `resetPlayerWeather` | même inversion | effacer le stock, renvoyer l'état du monde |
| `isPlayerTimeRelative` | `false` constant | **`true` quand rien n'est imposé** : sinon `H:TimeLockFlag.java:81` rejoue `setPlayerTime(0,false)` en sortant et fige le joueur à l'aube |
| `getPlayerTimeOffset` | `0` constant | décalage stocké |
| `setPlayerTime` / `resetPlayerTime` | vides | stocker ; absolu = paquet avec `daylightCycle=false` (le constructeur négative la valeur), relatif = `dayTime + décalage` |
| `setHealth` | ne tue pas | §0.3 |
| `sendTitle` | pas de temps d'affichage | respecter `forceDefaultTitleTimes` |
| `teleport` (hors gestionnaires) | `print(null)` planterait | ne pas l'utiliser pour le retour en arrière ; appeler `handle.teleportTo` |

L'objet est jetable : **météo et heure imposées vont dans une table par UUID de la plateforme** (le `ServerPlayer` change à la réapparition), effacée à la déconnexion.

`ForgeSessionManager` à compléter (modèle `B:session/BukkitSessionManager.java`) :
- connexion (`PlayerLoggedInEvent`) : `getIfPresent` nul → `get`, sinon `resetState` (`:74-83`) ;
- tick 20 : `get(local).tick(local)` pour la liste des joueurs (`:86-104`) ;
- `resetAllStates` (aujourd'hui vide, `:51-71`) ;
- arrêt : `uninitialize` de tous (`:120-125`), **avant** `WorldGuard.disable()` dans `ProtectionFeature.onServerStopping` ;
- déconnexion (`PlayerLoggedOutEvent`, tiré au début de `PlayerList.remove`, **avant** la sauvegarde, javap) : `testMoveTo(position, OTHER_CANCELLABLE)`, téléporter si refus, puis `uninitialize` (`PML:155-172`). Le mode de jeu restauré est donc bien sauvegardé.
- `hasBypass` : la surcharge actuelle appelle `get()` pour tout le monde, **FakePlayer compris**. Une fois les gestionnaires actifs, un joueur fictif d'un mod subirait `game-mode`, messages, etc. Proposé : pour un `FakePlayer`, tester directement la permission `worldguard.region.bypass.<monde>` sans créer de session (les admins fictifs des essais gardent leur contournement). Le plugin : `B:session/BukkitSessionManager.java:107-118`.

## 3. Suivi des déplacements

### Ce que fait le plugin
- Marche, nage, vol plané, cheval (`PML:82-105`) : si bloc différent, `testMoveTo` ; refus → `event.setTo(centre du bloc lastValid, yaw/pitch de la destination)` (`:107-115`).
- En véhicule (`PML:117-151`) : éjecte toute la chaîne, vitesse nulle, ramène véhicule(s) puis joueur (y+1), et une 2e fois 1 tick après.
- Véhicule qui bouge (`B:listener/WorldGuardVehicleListener.java:48-90`) : `RIDE` ; le véhicule revient à `from`, le joueur à `lastValid` s'il diffère.
- Monter (`PML:70-80, 190-200`) : `EMBARK` forcé sur la position du véhicule, annulation.
- Perle / chorus / téléportation (`WGPL:367-430`) : annulation de l'événement.
- Portails : `PlayerPortalEvent` est une téléportation, donc même chemin.
- Réapparition (`PML:62-68`), déconnexion (`PML:155-172`).

### Équivalent Forge proposé
Pas d'événement de déplacement joueur. **`ServerTickEvent` END**, boucle sur `getPlayerList().getPlayers()` (ni morts ni non placés) :
1. type = TELEPORT si une téléportation a eu lieu depuis le tick précédent ; sinon GLIDE (`isFallFlying`), SWIM (`isSwimming`), RIDE (véhicule `AbstractHorse`, ou tout véhicule pour suivre l'écouteur véhicule), MOVE ;
2. `session.testMoveTo(local, local.getLocation(), type)` ;
3. refus → `stopSleeping`, puis si véhicule : racine et passagers (`ejectPassengers`, `setDeltaMovement(ZERO)`, `teleportTo`), puis `player.teleportTo(niveau de lastValid, x+0.5, y, z+0.5, yaw, pitch)` (y+1 après un véhicule).

Pourquoi END et pas `PlayerTickEvent` : `ServerGamePacketListenerImpl.tick` appelle `doTick` puis `absMoveTo(firstGood…)` (javap) qui écraserait en partie une téléportation faite dans le tick joueur.

**Détecter une téléportation** : `ServerGamePacketListenerImpl.awaitingTeleport` (int privé) augmente à chaque `teleport(DDDFFLjava/util/Set;)V`. Le lire par un `@Accessor` (mixin) ou un access transformer (ligne commentée dans `build.gradle:72`). Couvre `/tp`, `/rg tp`, WorldEdit, perle, chorus, autres mods. Il augmente aussi sur les corrections « moved wrongly » (javap `handleMovePlayer`) : effet marginal (le joueur revient où il était). Les événements `EntityTeleportEvent` ne couvrent que commandes vanilla, perle, chorus, endermen : insuffisants seuls.

**Dimension** : `util/Locations.isDifferentBlock` ignore le monde. Sur `PlayerEvent.PlayerChangedDimensionEvent`, appeler `testMoveTo(..., TELEPORT, true)` (forcé). Refus après un portail : poser `setPortalCooldown()` avant de ramener, sinon boucle possible **(non vérifié)**. `EntityTravelToDimensionEvent` est annulable mais sans destination.

**Perle / chorus** : annuler à l'événement (comme le plugin, message `exit-deny-message` pour le départ, `entry-deny-message` pour l'arrivée) puis `testMoveTo(cible, TELEPORT)` et annuler si non nul. `lastValid` avance alors avant le saut : le tick suivant ne voit rien.

**Monter** : compléter `EntityProtectionHandler.onMount` avec `testMoveTo(position du véhicule, EMBARK, true)`.

Limite : contrôle au tick et non au paquet ; le joueur peut être « dedans » jusqu'à 50 ms (les gestes restent jugés par les flags de la case). Respecter `use-player-move-event` et `use-player-teleports` (`config/YamlConfigurationManager.java:66-67`).

## 4. Autres crochets : détails

**Régénération naturelle (mixin)**. `@Redirect` de `INVOKE Lnet/minecraft/world/entity/player/Player;heal(F)V` dans `net.minecraft.world.food.FoodData#tick(Lnet/minecraft/world/entity/player/Player;)V` (2 sites, offsets 163 et 221) et dans `Player#aiStep()V` (1 site, offset 70, mode paisible). Côté serveur seulement. L'épuisement reste compté quand le soin est refusé **(parité CraftBukkit supposée, non vérifiée)**.

**Faim**. `Player.tick` : `onPlayerPreTick` → `LivingEntity.tick` → `FoodData.tick` (javap, offsets 1/140/202). Au `PlayerTickEvent` START, si drain refusé (ou invincible) et `saturation <= 0` et `épuisement > 4` → `setExhaustion(0)`. La saturation continue de baisser, comme le plugin (qui ne bloque que la baisse du niveau).

**Invincibilité**. Dans `LivingAttackEvent` (les joueurs passent par `ForgeHooks.onPlayerAttack`) : annuler, `clearFire()` ; `invincibility-removes-mobs` : retirer l'attaquant vivant non joueur non apprivoisé. `/kill` et le vide passent aussi par là : voir §6.

**receive-chat (mixin)**. `@Redirect` dans `PlayerList#broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/function/Predicate;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V` (privée) sur `INVOKE ServerPlayer.sendChatMessage(Lnet/minecraft/network/chat/OutgoingChatMessage;ZLnet/minecraft/network/chat/ChatType$Bound;)V` (offset 92). Cette méthode sert aussi à `/say`, `/me` : filtrer sur `ChatType.CHAT` pour la parité. L'annulation « plus aucun destinataire » se calcule dans `ServerChatEvent`.

**send-chat**. `/say`, `/me`, `/msg` utilisent `getChatDecorator()` = `PLAIN` (javap) : ils ne tirent pas `ServerChatEvent`, comme sous Bukkit. Annulation propre (`lambda$handleChat$8` sort si `null`).

**Commandes**. `CommandEvent` est posté dans `Commands.performCommand`. Ne filtrer que si `source.getPlayer() != null` ; la chaîne est `parseResults.getReader().getString()`, **préfixer `/`** si absent (les valeurs du flag commencent par `/`). `/execute as <joueur>` d'un bloc de commande serait filtré aussi (le champ `source` de `CommandSourceStack` permettrait de l'exclure).

**Messages de refus** : réutiliser la forme de `ProtectionGuard.tell` (privée aujourd'hui), équivalent de `RegionProtectionListener.formatAndSendDenyMessage:124-129`.

**Bypass, rappel de parité** : respecté par entry, exit, game-mode, perle, chorus, commandes. **Pas** par send-chat, fall-damage, regen, faim, heal, feed, météo, heure : les opérateurs les subissent.

## 5. Essais GameTest

### Avec les FakePlayer actuels (`GameTestPlayers`)
Possible : `session.testMoveTo` (valeur rendue), `session.tick`, `isInvincible`, messages (`Recorder`), mode de jeu, santé, faim, `onPlayerAttack`, événements postés à la main (`ForgeEventFactory.onPlayerPreTick`, perle, chorus, respawn, `ForgeHooks.onServerChatSubmittedEvent`), `startRiding`, commandes.

Impossible avec eux (javap) :
- `FakePlayerNetHandler.teleport` et `send` sont vides : **ni retour en arrière, ni titre, météo, heure, ni compteur de téléportation** vérifiables ;
- absent de la liste : boucle de tick serveur, `broadcastNotification`, `resetAllStates`, destinataires du chat ;
- `tick()` vide (pas de `doTick`), `isInvulnerableTo` = vrai (`hurt` inutile), `die` vide ;
- `isAcceptingMessages()` faux : une vraie perle ne tire jamais son événement.

### Joueur simulé « réel » à ajouter aux essais
Sous-classe de `ServerPlayer` (niveau d'opérateur choisi), `Connection c = new Connection(PacketFlow.SERVERBOUND); EmbeddedChannel ch = new EmbeddedChannel(c); server.getPlayerList().placeNewPlayer(c, joueur)` ; paquets lus par `ch.readOutbound()` ; `doTick()` appelable ; `PlayerList.remove` en fin d'essai (déconnexion comprise). **Non essayé.** `GameTestHelper.makeMockServerPlayerInLevel()` existe mais sa `Connection` n'a pas de canal (NPE Forge probable dans `NetworkHooks`, non vérifié) et il est forcé en créatif.

### Pièges
- La session est créée au premier `get` et met la position en `lastValid` : **poser la région avant**, et ne pas interroger une case puis y poser une région dans le même tick (cache 2 ticks, `tasks/lessons.md`).
- Les sessions vivent 10 min par UUID : un nom de joueur unique par essai.
- `entry`/`exit` visent les non-membres par défaut ; un admin contourne : utiliser `stranger`.
- `heal`/`feed` sont à l'horloge réelle (`delay` en secondes) : essayer avec `delay 0`.
- Les 4 mixins éventuels ne sont prouvés que par un essai qui passe par la vraie méthode (`FoodData.tick`, `broadcastChatMessage`).

## 6. Décisions à demander et risques

1. **Mixins** : régénération (2 cibles), réception du chat, accesseur `awaitingTeleport`. `docs/protection-flags.md` dit « aucun mixin ». Sans eux : ces deux flags restent « second plan » ; l'accesseur peut être un access transformer.
2. **`/gamemode` dans une zone `game-mode`** : le blocage du plugin ne s'exécute jamais (`GameModeFlag.setGameMode` n'est jamais affecté, `H:GameModeFlag.java:45`). Parité (rien) ou vrai blocage ?
3. **FakePlayer et sessions** (§2).
4. **Invincibilité contre `/kill` et le vide** : proposé, laisser passer `BYPASSES_INVULNERABILITY` (sinon un joueur tombé sous le monde y reste). Comportement du plugin sur `/kill` non vérifié.
5. **Messages par défaut en anglais** (`entry-deny-message`, `exit-deny-message`, `Flags.java:233-245` amont ; notifications) : franciser ?
6. **Chat RP** : `send-chat`/`receive-chat` ne couvrent ni `/me`, `/say`, `/msg`. Étendre ?
7. Risque : `game-mode` persiste dans la sauvegarde du joueur après un arrêt brutal (le plugin aussi ; il revient alors au mode par défaut en sortant).
8. Risque : conflit avec d'autres mods pour la météo/l'heure par joueur et pour le `@Redirect` de chat (préférer `WrapOperation` si MixinExtras est ajouté).
