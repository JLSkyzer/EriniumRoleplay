# Essai : un skin de 512 × 512 sur le joueur, en 1.20.1

Statut : **terminé** (2026-12-16), essai jetable. Question : un skin composé à partir du `RP_Skin_Pack` (512 × 512, modèle
classique) se plaque-t-il correctement sur le joueur de Minecraft 1.20.1, et à quelle qualité selon le filtrage et la distance ?

## Montage

- Skin composé par `tools/compose.py` du pack (exemple n° 1 : base masculine, yeux, sourcils, nez, bouche, barbe, rousseurs,
  musculature, tatouage), en 512 × 512, plus une version réduite à 64 × 64 (moyenne de blocs 8 × 8) pour comparer.
- Un banc de développement (client, monde plat, joueur local en troisième personne, interface masquée) a pris 12 captures :
  3 variantes de texture × face, dos, profil, avec un champ de vision de 30, 70 ou 110. Fenêtre 854 × 480. Machine : mini PC,
  Windows 11, Forge 47.4.29. Ce banc n'a pas été conservé (voir « Pour refaire l'essai »).
- La texture est imposée par un mixin de développement sur `PlayerInfo` : `getSkinLocation()` renvoie la texture de l'essai et
  `getModelName()` renvoie `"default"` (modèle classique, bras de 4 px). Le mixin s'est appliqué (journal Mixin :
  « Mixing PlayerInfoSkinMixin … into net.minecraft.client.multiplayer.PlayerInfo »).
- Texture : `DynamicTexture` sur un `NativeImage` lu du PNG. Variante « mip » : après création, `GL_TEXTURE_MAX_LEVEL` et
  `GL_TEXTURE_MAX_LOD` portés à 9, `glGenerateMipmap`, filtre de réduction `GL_LINEAR_MIPMAP_LINEAR`, filtre d'agrandissement
  `GL_NEAREST`.

## Constats (lus sur les captures)

1. **Un skin de 512 × 512 se plaque correctement.** Face, torse, bras, jambes, dos et profil de la tête sont à leur place :
   les coordonnées du modèle sont normalisées, la définition de la texture n'a pas à être de 64. Yeux, sourcils, rousseurs
   et abdominaux sont lisibles (`docs/etudes/skin-512/hd-face-fov30.png`).
2. **Le gain est net face à 64 × 64.** À champ de vision 110, le 512 montre encore les yeux et les rousseurs ; le 64 les réduit
   à des blocs (`docs/etudes/skin-512/comparaison-fov110.png` et `comparaison-fov70.png` : de gauche à droite 512 sans
   mipmaps, 512 avec mipmaps, 64).
3. **Le crénelage est modéré dans ce qui a été essayé.** Sans mipmaps, le 512 reste net et un peu granuleux ; avec mipmaps il
   est plus doux. Le rapport maximal essayé est d'environ 2 à 3 pixels de texture par pixel d'écran (estimé d'après la largeur de la tête à l'écran, non mesuré).
4. **Le hook marche** : un mixin sur `PlayerInfo.getSkinLocation` suffit pour changer la texture du joueur, sans toucher au
   rendu (donc valable pour tous les joueurs, et pour la liste des joueurs qui lit le même point).

## Non vérifié

- Les distances réelles d'un serveur (5 à 20 blocs, soit 5 à 10 pixels de texture par pixel d'écran) : le crénelage sans
  mipmaps pourrait y être gênant. Les mipmaps sont la réponse attendue, mais non mesurée à ces distances.
- Un autre joueur que le joueur local ; la liste des joueurs ; un serveur dédié et la synchronisation des apparences.
- Le coût de composition de 10 à 20 calques de 512 × 512, et la mémoire de N joueurs à 1 Mo chacun (512 × 512 × 4 octets).
- Le modèle fin (bras de 3 px), la deuxième couche du skin, les calques émissifs, la transparence des calques.
- Sur les images de comparaison, le corps du joueur est de trois quarts dans les variantes « mip » et « 64 » : la rotation du
  profil a persisté d'une prise à l'autre. Cela ne change pas la lecture de la netteté, mais la comparaison n'est pas à pose égale.

## Pour refaire l'essai

Mixin client `@Mixin(PlayerInfo.class)` avec deux `@Inject` en tête de `getSkinLocation` et `getModelName`
(`cancellable = true`) ; liste de mixins de développement `erinium_roleplay.devcontent.mixins.json`. Un mixin de production
sera nécessaire pour la même chose dans le jar : à justifier en tête de classe selon `ARCHITECTURE.md` §7.
