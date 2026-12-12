# Protection des zones (WorldGuard pour Forge) — conception

Date : 2026-12-12 · Statut : **brouillon, à approuver par Killian** · Chantier 1 sur 3 (1. régions et règles, 2. CUI, 3. interface graphique ;
la location et l'achat de lieux viennent après, voir « Hors périmètre »).

## 1. Intention

Le serveur roleplay vit sur une grande carte de ville (Colorado River, île + océan). Il faut pouvoir y tracer des **régions**
protégées, leur donner des **priorités**, modifier la région **`__global__`** (le « monde entier »), et régler chaque comportement
par des **flags** : qui peut casser ou poser, si les explosions détruisent, si la neige ou la glace fond, si l'eau et la lave se
répandent, etc. C'est ce que fait le plugin WorldGuard sous Bukkit ; il n'existe pas pour Forge. Plus tard, ces régions serviront
de base à la location et à l'achat de lieux (appartements) : le modèle doit donc être extensible par nos propres flags.

Killian veut **tous les flags du plugin**, et que l'on regarde s'il en manque (§6).

## 2. Objectifs, hors périmètre, contre-objectifs

**Objectifs**
- Reprendre fidèlement la sémantique de WorldGuard 7 : régions cuboïdes / polygonales / globale, parent, priorité, domaines
  propriétaires et membres, flags avec groupes (`members`, `non_owners`…), calcul de la valeur effective d'un flag.
- Appliquer les flags sur Forge 1.20.1, côté serveur, sans que le résultat dépende de l'ordre de chargement des autres mods.
- Commandes `/rg` / `/region` compatibles avec celles de WorldGuard (mêmes noms, mêmes arguments), pour que l'habitude et la
  documentation existante servent.
- Sauvegarde fiable, versionnée, rechargeable à chaud.
- Possibilité d'ajouter nos flags (préfixe `erinium-`) sans toucher au cœur repris.

**Hors périmètre (chantiers suivants ou abandonnés)**
- Affichage des sélections et des régions dans le monde (CUI) : chantier 2.
- Interface graphique de gestion (page MCEF) : chantier 3.
- Location / achat d'appartements : après le chantier 3, spécification à part.
- Abandonnés de WorldGuard : stockage SQL (Flyway), liste noire d'objets (`blacklist`), protection de coffres par panneau
  (`chest`), intégration CommandBook, rapports `/wg report`. Réexaminables sur demande.

**Contre-objectifs (ce qui ferait échouer même si « ça marche »)**
- Un calcul de priorité ou de flag qui diffère de WorldGuard : une région `deny` plus prioritaire doit l'emporter exactement
  comme dans le plugin.
- Un mixin qui casse un autre mod, ou une vérification de région à chaque tick d'entité qui fait chuter la cadence du serveur.
- Un flag « affiché » dans `/rg flag` qui n'est en réalité appliqué par rien (flag inerte non signalé).

## 3. Contraintes

- Forge 47.4.x, Minecraft 1.20.1, Java 17, mappings `official` ; paquet `fr.eriniumgroup.roleplay` ; serveur autoritaire.
- **Dépendance obligatoire à WorldEdit 7.2.15** (mod Forge, `modId="worldedit"`, Minecraft `[1.20,1.21)`), déjà présent côté
  serveur. Le jar `sourcemodforintegration/worldedit/worldedit-mod-7.2.15.jar` embarque `worldedit-core` (1 647 classes
  `com.sk89q.worldedit`, vérifié), plus le cadre de commandes `com.sk89q.minecraft.util.commands` : le cœur de WorldGuard s'y appuie. Dépendance de
  compilation et de développement, jamais embarquée dans notre jar.
- Règles d'`ARCHITECTURE.md` : une fonctionnalité = un paquet (`protection`), dépendances à sens unique, Mixin en dernier
  recours justifié en tête de classe, toute donnée persistante versionnée, logique pure testable sans lancer Minecraft.
- **Risque de version, mesuré sur les sources** : le `WorldGuard-version-7.0.x` fourni est un instantané `7.0.22-SNAPSHOT`
  dont `libs.versions.toml` vise **WorldEdit 7.4.6**, alors que le mod Forge 1.20.1 est en **7.2.15**. L'API
  `com.sk89q.worldedit` a bougé entre les deux. **Compilation à blanc faite le 2026-12-12** : 260 erreurs, dont 101 dues aux
  bibliothèques absentes et 159 à l'écart d'API, presque toutes des accesseurs renommés (`x()` → `getX()`, `id()` →
  `getId()`). **Décision : retoucher le cœur fourni**, sans repli sur une version plus ancienne. La compilation peut encore
  révéler quelques erreurs une fois les premières corrigées.
- **Côté client** : le `mods.toml` de WorldEdit déclare ses dépendances en `side="BOTH"` ; notre dépendance à `worldedit` est
  déclarée de même (WorldEdit est de toute façon requis des deux côtés). *Appel du concepteur.* L'installation des deux mods
  chez les joueurs sera à traiter avec le launcher (fin de projet).
- **Bibliothèques** : le jar WorldEdit n'embarque ni SnakeYAML, ni Guava, ni Gson (Guava et Gson viennent de Minecraft).
  SnakeYAML est à fournir ou à vérifier au premier lancement (étape 0), sans quoi le pilote YAML ne charge pas.
- **Licences** : WorldGuard est LGPL-3, WorldEdit GPL-3. Lier notre mod au jar WorldEdit et reprendre du code WorldGuard
  engage la licence du mod si on le distribue (les joueurs téléchargent le mod). `gradle.properties` dit aujourd'hui
  `All Rights Reserved`. **À trancher par Killian avant toute distribution à des joueurs** (voir §9) ; sans effet sur le
  développement.
- Mixin : à valider en **lançant** le jeu (règle du dépôt). Lancements sous le verrou partagé.

## 4. Approches envisagées

| | Idée | Pour | Contre |
|---|---|---|---|
| **A (retenue)** | Reprendre le cœur `worldguard-core` tel quel, écrire la couche Forge (plateforme, joueurs, événements, commandes) | priorités, flags, domaines, stockage éprouvés ; suit la documentation du plugin | on porte 33 000 lignes de cœur (dont on retire SQL, liste noire) ; il faut réécrire l'application des règles (~15 700 lignes côté Bukkit) |
| B | Tout réécrire à notre façon | léger, entièrement à nous | réinvente le calcul de priorité et de flag (détails fins), « tous les flags » à refaire un par un |
| C | Adopter un mod de régions Forge existant | le plus rapide | peu de contrôle pour la page GUI et la location ; dépendance à un tiers |

Killian a choisi **A** le 2026-12-12.

## 5. Conception

### 5.1 Découpage du code

- **Source set `worldguard`** (comme `jcef` pour java-cef) : copie du cœur amputé, paquets `com.sk89q.worldguard.*`
  **inchangés**, suivie dans `src/worldguard/UPSTREAM.txt` (version amont, liste des fichiers retirés, liste des fichiers
  modifiés avec la raison). Il se compile dans le jar du mod. *Appel du concepteur* : garder les noms de paquets d'origine
  rend les mises à jour amont et la lecture de la documentation faciles ; le coût est un second arbre de paquets dans le jar.
- **Paquet `protection/`** (notre code, gabarit §4 d'`ARCHITECTURE.md`) :
  - `ProtectionFeature` : branchement ; un `WorldGuardPlatform` (`ForgePlatform`) qui implémente l'interface du cœur
    (nom, version, configuration, gestionnaire de sessions, conteneur de régions, répertoire de config…).
  - `adapter/` : `ForgeLocalPlayer` (étend `LocalPlayer` : permissions, messages, position, mode de jeu, inventaire),
    conversions de mondes, de blocs et d'entités vers les types WorldEdit/WorldGuard.
  - `event/` : abonnés aux événements Forge. Un **dispositif de cause** équivalent à `EventAbstractionListener` du plugin :
    chaque action est rattachée à sa cause (joueur, piston, feu, explosion, entité…) avant d'interroger les régions.
  - `command/` : `/rg` et `/region`. Le cœur déclare ses commandes avec le cadre `com.sk89q.minecraft.util.commands`
    (présent dans le jar WorldEdit) ; un littéral Brigadier leur passe la ligne.
  - Le stockage reste le pilote du cœur, avec un numéro de version ajouté (§5.2).
  - `adapter/` est le seul endroit qui nomme `com.sk89q.worldedit.forge.*`.
  - **Mondes** : WorldEdit Forge donne le même nom à l'overworld, au Nether et à l'End ; la clé de région d'un monde inclut
    donc la dimension (sinon les trois partageraient les mêmes régions).
  - `mixin/` : uniquement pour les flags sans événement Forge (§5.3), chacun justifié.

### 5.2 Stockage
Pilote de fichier YAML du cœur (`DirectoryYamlDriver`, un fichier par monde, lisible et modifiable à la main, comme sous
Bukkit), placé dans le dossier du monde, **avec un numéro de version propre** (exigence d'`ARCHITECTURE.md` §6). Sauvegarde
asynchrone et à l'arrêt ; rechargement par commande. *Appel du concepteur* : cela s'écarte de la règle « `SavedData` » du §6 ;
le choix est motivé par la lisibilité, les outils d'import et la parité avec le plugin. `ARCHITECTURE.md` §6 est amendé dans le
même travail. Un format NBT reste possible plus tard derrière la même interface de pilote.

### 5.3 Application des flags
Les 103 constantes de `Flags.java` se rangent en familles ; pour chacune la source de vérité est un tableau (à produire à
l'implémentation, dans `docs/`) : **flag → événement Forge utilisé, ou mixin et pourquoi, ou « inapplicable en 1.20.1 »**.

| Famille | Exemples | Piste d'application |
|---|---|---|
| Construction et interaction | `build`, `block-break`, `block-place`, `use`, `interact`, `chest-access`, `item-frame-rotate` | `BlockEvent.BreakEvent`, `EntityPlaceEvent`, `PlayerInteractEvent`, `EntityInteract` |
| Combat et joueurs | `pvp`, `invincible`, `fall-damage`, `mob-damage`, `damage-animals`, `potion-splash`, `ender-pearl` | `LivingAttackEvent`, `LivingHurtEvent`, `EntityTeleportEvent`, projectiles |
| Explosions | `tnt`, `creeper-explosion`, `other-explosion`, `ghast-fireball`, `wither-damage` | `ExplosionEvent.Start/Detonate` (retrait des blocs/entités touchés par zone) |
| Environnement | `snow-melt`, `ice-melt`, `ice-form`, `water-flow`, `lava-flow`, `lava-fire`, `fire-spread`, `leaf-decay`, `crop-growth`, `grass-spread`… | événements Forge quand ils existent (`FluidPlaceBlockEvent`, `CropGrowEvent`…) ; **mixin** pour les autres (fonte, écoulement) |
| Entrées et sorties | `entry`, `exit`, `greeting`, `farewell`, `teleport`, `deny-message`, `game-mode`, `heal-*`, `feed-*` | gestionnaires de session du cœur, alimentés par la position du joueur à chaque tick serveur (avec seuil de changement de bloc) |
| Météo, temps, chat | `weather-lock`, `time-lock`, `send-chat`, `receive-chat`, `blocked-cmds` | tick de monde, `ServerChatEvent`, `CommandEvent` |

Les flags liés à des fonctions **absentes de 1.20.1** (`wind-charge-burst`, `breeze-wind-charge`, vraisemblablement
`copper-fade`) sont déclarés pour la compatibilité des fichiers mais **signalés « inertes »** dans `/rg flag` plutôt que
silencieusement ignorés (contre-objectif §2).

### 5.4 Permissions
`LocalPlayer.hasPermission` s'appuie sur les nœuds de permission Forge avec repli sur le niveau d'opérateur (aucune liste de
rangs n'existe encore). Le jour où `erinium_rank_renewed` expose son API, une seule classe change. *Appel du concepteur.*

## 6. Flags à ajouter (« voir s'il en manque »)
Le plugin n'a aucun flag propre aux mods ni au roleplay. Pistes à instruire, par ordre de probabilité d'utilité, **non décidées** :
interaction avec les blocs et entités d'autres mods (couverte par `use`/`interact` si les mods passent par les événements
standards, à vérifier en jeu), machines et joueurs fictifs (cause « mod »), et les flags propres à la location (`erinium-…`),
traités dans la spécification des appartements. Le dispositif de flags personnalisés de WorldGuard (`FlagRegistry`) est
conservé pour cela.

## 7. Vérification (comment on saura que ça marche)
- **Tests unitaires** : adaptateurs purs et calcul des cas limites (priorités égales, parent, `__global__`, domaines).
  Le comportement de calcul lui-même vient du cœur : on y ajoute des tests de non-régression sur les cas que Killian cite
  (région prioritaire `deny` contre région parente `allow`, `__global__`).
- **GameTests** (`runGameTestServer`) : pour chaque famille de flags, une région + une action (casser, poser, explosion,
  écoulement d'eau/lave, fonte) et l'assertion du résultat ; un joueur propriétaire et un étranger.
- **Chargement réel** : `runServer` puis `/rg define`, `/rg flag`, `/rg list`, redémarrage, régions retrouvées.
- Les mixins : `runServer` + au moins un cas par mixin.

## 8. Découpage de la livraison (dans ce chantier)
0. **Essai de compilation** (jetable, avant tout le reste) : compiler le cœur amputé contre le jar WorldEdit 7.2.15, charger
   le résultat dans `runServer`, vérifier que SnakeYAML se charge. Sortie : la décision du §3 (risque de version), consignée.
   La plateforme (`WorldGuardPlatform`, joueur, commandes, session) est à écrire par nous ; l'intégration Forge de WorldEdit
   ne sert que de modèle de lecture, on n'en réutilise que `ForgeAdapter` (publique) et la session de WorldEdit, version
   épinglée à 7.2.15.
1. Le cœur compile et charge ; `/rg define|remove|list|info|flag|priority|parent|addowner|addmember` ; persistance.
2. Construction, interaction, combat, explosions.
3. Environnement (fonte, écoulement, feu, croissance), avec les mixins nécessaires.
4. Entrées/sorties, messages, soins, mode de jeu, météo/temps/chat.
5. Audit final des flags (tableau §5.3 complet, flags inertes signalés) et flags `erinium-` de base si nécessaire.
Chaque étape se livre testée et commitée ; la suivante s'appuie sur elle.

## 9. Décisions de Killian (2026-12-12) et appels restants
- **Autres mods du serveur** : aucun mod qui agit sur la carte (type Create) ; projet roleplay urbain, sur le modèle des
  serveurs GTA RP. Donc **pas de gestion des causes « mod tiers / joueur fictif » dans la première version** ; le dispositif de
  cause (§5.1) reste prévu pour l'ajouter plus tard sans réécriture.
- **Flags de la première version** : laissé au jugement du concepteur. Ordre retenu : construction et interaction, explosions,
  combat, environnement (fonte, écoulements, feu), entrées/sorties et messages ; le reste, y compris les flags « inertes
  signalés », suit à l'étape 5.
- **Distribution** : le mod **ne sera publié ni sur CurseForge ni sur Modrinth**. Le code de WorldGuard est intégré à notre
  mod (comme MCEF), et le **seul moyen** pour un joueur d'obtenir le mod est le launcher du serveur (fin de projet). WorldEdit
  reste un mod séparé que le launcher installera avec le nôtre. Une diffusion privée aux seuls joueurs ne supprime pas les
  obligations GPL/LGPL envers ceux qui reçoivent le mod (fournir les sources sur demande, conserver les mentions de licence) :
  noté pour le moment de bâtir le launcher, sans effet sur le développement.

Décidé par le concepteur : les commandes `/rg` sont réservées aux opérateurs au début (pas de droit « propriétaire de région »
tant que la location n'existe pas) ; à revoir avec les rangs.

## 10. Laissé au développeur
Noms internes des classes d'adaptation, détail du seuil de déclenchement des gestionnaires de session, organisation des
tests, liste exacte des fichiers du cœur retirés (guidée par ce qui ne se compile pas sans SQL/Bukkit).
