# Vêtements en jeu, personnages séparés, reconnexion automatique

Demandé par Killian le 2026-12-25, pack validé le 2026-12-26. Trois sujets, dans cet ordre.

Référence exécutable du pack (à porter, pas à réinventer) : `sourceapparence/vetements-v1/outils/` (`registre.py`, `teinte.py`,
`scene.py` : `habiller`, `teinter`, `resserrer`, `taille` ; `rendu.py` : `loi_jupe`, `pose`, `quads_cheveux`) et `vetements-v1/NOTES.md` §4 et §6.

## 1. Choix

| Sujet | Choix |
|---|---|
| Paquet | `character/clothing/` : les vêtements font partie du personnage (skin composé, cheveux coupés, état par personnage) |
| Un vêtement | un objet `erinium_roleplay:clothing`, NBT `piece` (ex. `haut/pull_marin`) et `variant` (indice). Pas de couleur libre : les coloris conseillés du pack |
| Emplacements | les 22 du pack, propres au personnage, à part des 4 pièces d'armure |
| Menu | écran à emplacements natif (`AbstractContainerScreen`), exception à la règle « tout en page web » : glisser des objets dans une page serait fragile. Bouton dans l'inventaire et touche V |
| Obtention | `/vetement donner <joueurs> <pièce> [variante]`, `/vetement tenue <joueurs> <tenue>`, onglet créatif, et une tenue de départ à la création (config) |
| Mort | les vêtements portés sont gardés |
| Conflits | refusés (emplacement pris par `occupe`, `incompatible`, autre sexe, bottes épaisses avec pantalon évasé ou large), jamais échangés tout seuls |

## 2. Ressources (`tools/Convertir-Vetements.py <pack>`)

Sous `src/main/resources/assets/erinium_roleplay/clothing/` :

- `catalog.json` : `{"version":1, "slots":[{"id","rank"}], "pieces":[...], "outfits":[{"id":"T1","sexes":[..],"pieces":[{"piece","variant"}]}]}`
  Une pièce : `id, slot, occupies[], sexes[], materials[] (par zone), variants[{"colors":[..]}], hair ("keep"|"hide"|{"cut":[y,k]}),
  hides[] (= masque), incompatible[] (emplacements), conflicts[] (ids de pièces), over (par_dessus), hidesUnderwear, files[] (noms présents)`.
- `pieces/<emplacement>/<nom>/` : `geometry.json` et les PNG du pack, tels quels (pleine définition).
- `icons/<emplacement>/<nom>/<variante>.png` : 64 × 64, la pièce seule dans ce coloris, fond transparent, rendue avec le moteur du pack
  (une pièce qui n'est que peinte sur la peau se montre portée, cadrée sur elle) ; `icons/empty/<emplacement>.png` : silhouette pâle.
- Clés de langue dans **`assets/erinium_roleplay_clothing/lang/{fr_fr,en_us}.json`** (fichiers générés, séparés de ceux écrits à la main) :
  `clothing.erinium_roleplay.piece.<emplacement>.<nom>`, `.outfit.<id>`, `.slot.<emplacement>`, `.variant.<nom_en_en_minuscules>`
  (chaque variante du catalogue porte sa clé dans `key`).
- `src/test/resources/clothing/vecteurs.json` : des rampes et des teintes calculées par `teinte.py`, pour vérifier le portage Java.
- La liste `conflicts` porte les associations de `NOTES.md` §6 (bottes et pantalons évasés ou larges), dans les deux sens.

## 3. Règles et serveur

- `ClothingSlot` (les 22, rang), `ClothingCatalog` (lit `catalog.json`), `logic/WearRules` (pur, testé) :
  `Optional<Refusal> canWear(Map<ClothingSlot,Piece> worn, Piece piece, ClothingSlot into, String sex)`, `hidden(worn)` (règle `cachee` :
  un emplacement de `hides` n'est plus dessiné, sauf une pièce `over` masquée par un `haut`).
- Les 22 objets portés : capacité `Wardrobe` (`ItemStackHandler` de 22, `version` 1) attachée au joueur, sauvegardée dans ses
  playerdata, recopiée à la mort.
- `ClothingMenu` : 22 emplacements (mayPlace = WearRules + sexe du personnage actif) puis l'inventaire ; majuscule-clic dans les deux
  sens. Refusé à un joueur retenu (`PlayerHold`).
- Réseau, bloc 40 à 49 : 40 demande d'ouverture (client → serveur) ; 41 tenue d'un joueur (UUID, liste (pièce, variante)), diffusée à
  chaque changement (une fois par tick au plus) et envoyée à qui arrive ; 42 refus (clé de traduction, affichée dans le menu).
- Droit `erinium_roleplay.clothing.give` (niveau 2). `ClothingConfig` : tenue de départ par sexe (`pièce#variante`), vide possible.

## 4. Affichage

- Skin : après les calques de l'apparence, les calques de peau des pièces dessinées, par rang croissant : `peau_ombre` (512, agrandi,
  noir posé avec son alpha) puis `peau_gris` teinté. `hidesUnderwear` : le calque de sous-vêtements n'est pas posé. Un pantalon ou une
  jupe portés : pas de sous-vêtements sur les 4 pixels bas du buste (`scene.taille`). La clé de cache du skin comprend la tenue.
- Teinte : `teinte.rampe(couleur, matière)` et `teinter_zones`, portées en Java et vérifiées contre les vecteurs.
- Volumes : couche de rendu du joueur ; les os `head`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg` suivent les `ModelPart`
  du modèle (accroupi, nage, assis compris) ; `skirt_front` et `skirt_back` suivent la loi `loi_jupe` + `pose` (pivot à la hanche ;
  assis, le pan suit la jambe). Une jupe longue raccourcit le pas des jambes (mixin sur `setupAnim`). La main en première personne
  montre aussi manches et gants.
- `ajuste` : porter `resserrer` (recalculé à chaque changement de tenue). Cheveux sous un chapeau : `hide`, ou `cut` porté de
  `quads_cheveux` (une fois par couple coiffure + coupe).
- Les textures de volume se composent hors du fil de rendu et se libèrent comme les coiffures (`AppearanceTextures`) : nettes de près
  et pour les portraits, réduites de loin.
- Une pièce d'armure masque les volumes de vêtements du même membre.
- Icônes : rendu d'objet personnalisé (quad texturé de l'icône), en inventaire, en main et au sol.
- Les portraits (choix du personnage, carte d'identité) montrent la tenue du personnage.

## 5. Un inventaire et une position par personnage

- Tout est rangé **dans les playerdata du joueur** (donnée persistante Forge, `PlayerPersisted`), jamais dans la `SavedData` : un seul
  fichier, écrit d'un coup, donc pas de duplication ni de perte en cas d'arrêt brutal.
  `erinium_roleplay:characters = {version:1, live:<id du personnage en cours>, states:{<id>: {...}}}`.
- Un état : inventaire (avec armure et main gauche), emplacement sélectionné, coffre de l'Ender, les 22 vêtements, position,
  dimension, orientation, santé, absorption, faim, expérience, effets, air, feu, point de réapparition. Ni mode de jeu ni droits.
  Les données d'autres mods restent communes au compte (limite à dire).
- Changement (choix d'un personnage à l'entrée, création d'un nouveau, `/wipe`) : fermer les conteneurs, ranger l'état sous `live`,
  reprendre celui du nouveau. Nouveau personnage : inventaire vide, santé et faim pleines, point d'apparition du monde, carte et tenue de départ.
  Dimension disparue : point d'apparition du monde.
- Joueur d'avant (personnages mais pas de `live`) : ses affaires actuelles vont au personnage actif.
- `/wipe` : les identifiants effacés sont notés dans `CharacterData` (`wiped`) ; leurs états et, s'il était en cours, l'inventaire
  actuel sont détruits, tout de suite ou à la prochaine entrée. Données illisibles : on ne touche à rien.
- Module personnage éteint : aucun effet.

## 6. Reconnexion automatique par adresse

- `erinium_roleplay-auth.toml` : `rememberAddressHours` (24 par défaut, 0 éteint), avec l'avertissement sur les proxys et tunnels.
- Après une entrée par mot de passe réussie (connexion, inscription, changement) : le compte retient l'adresse et l'échéance
  (maintenant + la durée ; non prolongée par les reconnexions automatiques). Gardé dans `accounts.json` (`format-version` 2, la 1 est
  lue et convertie).
- À l'entrée, même adresse avant l'échéance : session ouverte sans page, message traduit avec la commande d'oubli. Les refus de
  pseudo s'appliquent d'abord. Jamais pour une adresse de boucle locale ou inconnue, ni si le mot de passe doit être changé.
- Oubli : `/auth reset` du staff, et `/deconnexion` (le joueur oublie son adresse et sera redemandé).
- Précisions apportées en réalisant (26/12, `ARCHITECTURE.md` §13) : les adresses de la machine du serveur sont refusées
  comme la boucle locale ; une adresse retenue par plus de `rememberMaxAccountsPerAddress` comptes (1) ne reconnecte
  personne ; le compte garde l'heure de la saisie (et non l'échéance), pour qu'un réglage raccourci s'applique aussitôt.

## 7. Preuves

Tests unitaires (règles, rampes, fichier des comptes, coupe des cheveux) ; GameTests (porter, refuser, garder à la mort, changer de
personnage sans dupliquer ni perdre, `/wipe`, reconnexion) ; banc client filmé `runClientClothing` (menu, tenues, marche, jupe,
chapeau, seconde personne) ; langues (`LangParityTest`, `RawTextTest`).
