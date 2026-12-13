"""Ecrit docs/protection-flags.md a partir de Flags.java et de FlagStatus.java (python tools/Generer-DocFlags.py, depuis la racine)."""
import io
import os
import re
import sys

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
flags = io.open(os.path.join(root, 'src/worldguard/java/com/sk89q/worldguard/protection/flags/Flags.java'),
                encoding='utf-8').read()
status_src = io.open(os.path.join(root, 'src/main/java/fr/eriniumgroup/roleplay/protection/logic/FlagStatus.java'),
                     encoding='utf-8').read()

names = re.findall(r'public static final [^=;]*?\b([A-Z_0-9]+)\s*=\s*register\s*\(\s*new [\w<>]+\(\s*"([^"]+)"', flags, re.S)

status = {}
for key, block in re.findall(r'list\((ENFORCED|PENDING|NOT_APPLICABLE), List\.of\((.*?)\)\);', status_src, re.S):
    for constant in re.findall(r'Flags\.([A-Z_0-9]+)', block):
        status[constant] = key

missing = sorted({c for c, _ in names} ^ set(status))
if missing:
    sys.exit('ecart entre Flags.java et FlagStatus.java : %s' % missing)

clic = '`PlayerInteractEvent.RightClickBlock`'
pose = '`BlockEvent.EntityPlaceEvent`'
boom = '`ExplosionEvent.Detonate`'
degats = '`LivingAttackEvent`, `AttackEntityEvent`'
how = {
    'PASSTHROUGH': 'cœur WorldGuard (calcul d\'appartenance)',
    'NONPLAYER_PROTECTION_DOMAINS': 'cœur WorldGuard (pistons)',
    'BUILD': 'cœur WorldGuard : toute question de construction',
    'BLOCK_BREAK': '`BlockEvent.BreakEvent`, seau qui puise',
    'BLOCK_PLACE': pose + ', `FillBucketEvent`, `BlockToolModificationEvent`',
    'USE': clic + ' (portes, boutons, leviers) ; mixin pour les plaques, fils et boutons pressés par une entité',
    'INTERACT': clic + ', `PlayerInteractEvent.EntityInteract`',
    'CHEST_ACCESS': clic + ', `EntityInteract` (wagonnets et bateaux à coffre)',
    'USE_ANVIL': clic,
    'SLEEP': clic + ', `PlayerSleepInBedEvent`',
    'RESPAWN_ANCHORS': clic,
    'LIGHTER': pose + ' (feu allumé par un joueur)',
    'TRAMPLE_BLOCKS': '`BlockEvent.FarmlandTrampleEvent` (terre labourée) ; mixin `TurtleEggBlock` (œufs de tortue)',
    'FROSTED_ICE_FORM': pose + ' (semelles givrantes d\'un joueur)',
    'PVP': degats + ' (jugé à la position des deux joueurs ; les opérateurs n\'y échappent pas)',
    'DAMAGE_ANIMALS': degats,
    'MOB_DAMAGE': '`LivingAttackEvent` (monstre contre joueur ; les familiers sont exclus)',
    'RIDE': '`EntityMountEvent`',
    'PLACE_VEHICLE': clic + ', `PlayerInteractEvent.RightClickItem` (bateau sur l\'eau)',
    'DESTROY_VEHICLE': '`AttackEntityEvent`, `ProjectileImpactEvent`',
    'ITEM_FRAME_ROTATE': '`PlayerInteractEvent.EntityInteract`',
    'ITEM_DROP': '`ItemTossEvent` (l\'objet est rendu à l\'inventaire)',
    'ITEM_PICKUP': '`EntityItemPickupEvent`, `PlayerXpEvent.PickupXp`',
    'PISTONS': '`PistonEvent.Pre` (avec la construction depuis la zone du piston)',
    'TNT': clic + ' ; ' + boom,
    'CREEPER_EXPLOSION': boom,
    'GHAST_FIREBALL': boom,
    'OTHER_EXPLOSION': boom + ' (lits, ancres, cristaux, autres)',
    'WITHER_DAMAGE': boom + ' (wither et crânes), `LivingDestroyBlockEvent`',
    'ENDERDRAGON_BLOCK_DAMAGE': '`LivingDestroyBlockEvent`',
    'MOB_SPAWNING': '`EntityJoinLevelEvent` (un familier apprivoisé apparaît toujours)',
    'DENY_SPAWN': '`EntityJoinLevelEvent`',
    'LIGHTNING': '`EntityJoinLevelEvent`',
    'EXP_DROPS': '`EntityJoinLevelEvent` (orbes d\'expérience)',
    'LAVA_FIRE': '`BlockEvent.FluidPlaceBlockEvent`',
    'LAVA_HARDEN': '`BlockEvent.FluidPlaceBlockEvent`',
    'ENTITY_PAINTING_DESTROY': boom + ' (le joueur relève de la construction)',
    'ENTITY_ITEM_FRAME_DESTROY': boom + ' (le joueur relève de la construction)',
    'SNOW_FALL': 'mixin `ServerLevel.tickChunk`',
    'ICE_FORM': 'mixin `ServerLevel.tickChunk`',
    'SNOW_MELT': 'mixin `SnowLayerBlock.randomTick`',
    'ICE_MELT': 'mixin `IceBlock.melt`',
    'FROSTED_ICE_MELT': 'mixin `IceBlock.melt`',
    'MUSHROOMS': 'mixin `MushroomBlock.randomTick`',
    'LEAF_DECAY': 'mixin `LeavesBlock.randomTick`',
    'GRASS_SPREAD': 'mixin `SpreadingSnowyDirtBlock.randomTick`',
    'MYCELIUM_SPREAD': 'mixin `SpreadingSnowyDirtBlock.randomTick`',
    'VINE_GROWTH': '`BlockEvent.CropGrowEvent.Pre` (lianes à tête), mixin `VineBlock.randomTick`',
    'ROCK_GROWTH': 'mixins `BuddingAmethystBlock`, `PointedDripstoneBlock`',
    'SCULK_GROWTH': 'mixins `SculkVeinBlock`, `SculkSpreader` (la génération du monde n\'est pas concernée)',
    'CROP_GROWTH': '`BlockEvent.CropGrowEvent.Pre`, mixin (plante-outre, pousse de bambou) ; la poudre d\'os reste permise',
    'SOIL_DRY': 'mixin `FarmBlock.randomTick`',
    'MOISTURE_CHANGE': 'mixin `FarmBlock.randomTick`',
    'CORAL_FADE': 'mixin des quatre classes de corail',
    'COPPER_FADE': 'mixin des trois classes de cuivre',
    'ENDER_BUILD': 'pose : `BlockEvent.EntityPlaceEvent` ; prise : mixin de l\'objectif de l\'enderman',
    'SNOWMAN_TRAILS': 'mixin `SnowGolem.aiStep`',
    'RAVAGER_RAVAGE': 'mixins `Ravager.aiStep`, `CropBlock.entityInside`',
    'FIRE_SPREAD': 'mixin `FireBlock` (combustion et nouveaux foyers)',
    'WATER_FLOW': 'mixin `FlowingFluid.canSpreadTo` (jugé à la case de départ)',
    'LAVA_FLOW': 'mixin `FlowingFluid.canSpreadTo` (jugé à la case de départ)',
    'POTION_SPLASH': 'mixins `ThrownPotion` / `AreaEffectCloud` + apparition du nuage',
    'FIREWORK_DAMAGE': '`LivingAttackEvent` (mêmes règles d\'appartenance que le plugin)',
    'USE_DRIPLEAF': 'mixin `BigDripleafBlock` (pied et projectile)',
    'GAME_MODE': 'session du joueur (connexion, déplacement, déconnexion)',
    'HEAL_AMOUNT': 'session, une fois par seconde',
    'HEAL_DELAY': 'session, une fois par seconde',
    'MIN_HEAL': 'session, une fois par seconde',
    'MAX_HEAL': 'session, une fois par seconde',
    'FEED_AMOUNT': 'session, une fois par seconde',
    'FEED_DELAY': 'session, une fois par seconde',
    'MIN_FOOD': 'session, une fois par seconde',
    'MAX_FOOD': 'session, une fois par seconde',
    'TIME_LOCK': 'session ; paquet d\'heure renvoyé chaque seconde',
    'WEATHER_LOCK': 'session ; paquets de météo',
    'ENTRY': 'suivi des déplacements à chaque tick (retour à la dernière position permise), montures',
    'ENTRY_DENY_MESSAGE': 'message du refus d\'entrée',
    'EXIT': 'suivi des déplacements',
    'EXIT_DENY_MESSAGE': 'message du refus de sortie',
    'EXIT_OVERRIDE': 'cœur de WorldGuard',
    'EXIT_VIA_TELEPORT': 'téléportations reconnues au compteur du serveur (mixin accesseur)',
    'GREET_MESSAGE': 'suivi des déplacements',
    'FAREWELL_MESSAGE': 'suivi des déplacements',
    'GREET_TITLE': 'titre envoyé au client',
    'FAREWELL_TITLE': 'titre envoyé au client',
    'NOTIFY_ENTER': 'message aux opérateurs',
    'NOTIFY_LEAVE': 'message aux opérateurs',
    'ENDERPEARL': '`EntityTeleportEvent.EnderPearl`',
    'CHORUS_TELEPORT': '`EntityTeleportEvent.ChorusFruit`',
    'SPAWN_LOC': 'région du lieu de la mort, à `PlayerRespawnEvent`',
    'SEND_CHAT': '`ServerChatEvent`',
    'RECEIVE_CHAT': 'mixin `PlayerList` (discussion seulement, pas `/say` ni `/me`)',
    'BLOCKED_CMDS': '`CommandEvent`',
    'ALLOWED_CMDS': '`CommandEvent`',
    'INVINCIBILITY': '`LivingAttackEvent` (laisse passer `/kill` et le vide), feu éteint, faim figée',
    'FALL_DAMAGE': '`LivingAttackEvent` (chute et choc en vol)',
    'HEALTH_REGEN': 'mixins `FoodData` / `Player` (vie rendue par la nourriture et le mode paisible)',
    'HUNGER_DRAIN': 'effort remis à zéro quand la saturation est vide',
    'TELE_LOC': 'commande `/rg teleport`',
    'TELE_MESSAGE': 'commande `/rg teleport`',
    'DENY_MESSAGE': 'message envoyé à chaque refus (`%what%` remplacé)',
}
forgotten = sorted(c for c, s in status.items() if s == 'ENFORCED' and c not in how)
if forgotten:
    sys.exit('mecanisme manquant : %s' % forgotten)

labels = {'ENFORCED': 'appliqué', 'PENDING': 'second plan', 'NOT_APPLICABLE': 'sans effet en 1.20.1'}
details = {'PENDING': '—', 'NOT_APPLICABLE': 'la fonction date de la 1.21'}

lines = [
    '# Flags de protection : ce qui agit',
    '',
    'Généré à partir de `Flags.java` et de `protection/logic/FlagStatus.java`. Un flag qui n\'est pas « appliqué » se pose',
    'et se sauvegarde, et `/rg flag` le signale au moment de la pose.',
    '',
    'Les flags passent par les événements Forge ; là où Forge n\'en publie pas, par un mixin.',
    '',
]
for key in ('ENFORCED', 'PENDING', 'NOT_APPLICABLE'):
    count = sum(1 for c, _ in names if status[c] == key)
    lines.append('- **%s** : %d' % (labels[key], count))
lines += ['', '| Flag | Statut | Par quoi |', '|---|---|---|']
for constant, name in names:
    key = status[constant]
    lines.append('| `%s` | %s | %s |' % (name, labels[key], how.get(constant) if key == 'ENFORCED' else details[key]))

lines += [
    '',
    '## Limites connues des flags appliqués',
    '',
    '- Les dégâts sur un animal ou un villageois sont jugés depuis l\'endroit d\'où vient l\'attaque : un monstre **déjà dans** la région les y blesse.',
    '- Les machines à joueur fictif sont soumises aux régions ; `regions.fake-player-build-override: true` les en dispense.',
    '- Une explosion **partie de l\'intérieur** d\'une région (creeper qui y est entré) la casse, comme dans le plugin : poser `creeper-explosion deny` (ou `other-explosion deny`) pour l\'interdire aussi.',
    '- Un distributeur est jugé depuis sa case (tir, TNT, boule de feu, projectiles) ; le dropper ne l\'est pas, comme dans le plugin.',
    '- L\'eau et la lave venues de dehors s\'arrêtent à la frontière. Le feu venu de dehors ne brûle aucun bloc de la région, mais ses flammes peuvent y apparaître tant que `fire-spread` n\'est pas refusé (comme dans le plugin).',
    '- Avec `ride allow`, un étranger en selle ou en bateau à coffre ouvre le coffre par la touche d\'inventaire.',
    '- Pas encore contrôlés : tailler une citrouille, brosser un bloc suspect, entonnoir placé sous un coffre hors de la région.',
    '',
]
io.open(os.path.join(root, 'docs/protection-flags.md'), 'w', encoding='utf-8', newline='\n').write('\n'.join(lines))
print(len(names), 'flags')
