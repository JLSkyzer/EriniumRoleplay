# Affichage des régions dans le monde — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal :** une touche affiche dans le monde les régions de protection que le joueur a le droit de voir.

**Architecture :** le serveur choisit les régions de chaque joueur qui affiche et les envoie quand la liste change, sur le
premier `SimpleChannel` du mod. Le client garde la dernière liste et la dessine. Choix des régions et géométrie sont des
classes pures, testables sans Minecraft.

**Tech Stack :** Forge 47.4.29 (1.20.1), Java 17, `SimpleChannel`, `RenderLevelStageEvent`, cœur WorldGuard du dépôt.

**Spec :** `docs/superpowers/specs/2026-12-13-affichage-regions-design.md`

Tous les chemins partent de `src/main/java/fr/eriniumgroup/roleplay/`, sauf mention contraire.

## Global Constraints

- Serveur autoritaire : le client ne reçoit que les régions qu'il a le droit de voir.
- Staff = `ForgeLocalPlayer.hasPermission("worldguard.region.view")` ; sinon `region.isMember(local)` (parents compris).
- Portée 128 blocs à l'horizontale, 100 régions au plus, un envoi au plus toutes les 20 ticks par joueur.
- `__global__` n'est jamais envoyée ni dessinée. La sélection WorldEdit n'est pas dessinée.
- Touche F7 par défaut, modifiable ; affichage éteint à la connexion.
- Aucune référence à `net.minecraft.client.*` hors de `protection/client/` ; rien de nouveau sur le disque.
- Textes en français. Commentaires et messages de commit en français. Commit par fichier nommé, jamais `git add -A`.
- Lancement du jeu : verrou partagé ; fenêtre sur le second écran (`FenetreSecondEcran`), jamais la souris de Killian.

## Review Focus

1. Région immense (une ville entière, fond du monde au ciel) : on voit des traits autour de soi et son nom près de soi.
2. Loin de l'origine (x = 1 000 000) : les traits ne tremblent pas → calculs relatifs à la caméra en `double`.
3. Deux régions aux mêmes limites : les deux noms restent lisibles.
4. Touche martelée : le serveur ne calcule pas plus d'une fois par seconde et par joueur.
5. Affichage demandé là où il n'y a rien à voir : le joueur est prévenu au lieu de croire à une panne.

---

### Task 1 : Choix des régions et géométrie

**Files :** créer `protection/logic/RegionShape.java`, `RegionViewRules.java`, `RegionOutline.java` ;
tests `src/test/java/fr/eriniumgroup/roleplay/protection/RegionViewRulesTest.java`, `RegionOutlineTest.java`.

**Interfaces — Produces :**

```java
public record RegionShape(String id, int priority, Kind kind, int minY, int maxY, List<Column> points) {
    public enum Kind { CUBOID, POLYGON }           // CUBOID : points = {coin min, coin max}
    public record Column(int x, int z) {}
    public static @Nullable RegionShape of(ProtectedRegion region);   // null pour __global__
    public boolean contains(double x, double y, double z);
}
public final class RegionViewRules {
    public static final int RANGE = 128, LIMIT = 100, MAX_POINTS = 256;
    public static List<RegionShape> select(Collection<ProtectedRegion> regions, Predicate<ProtectedRegion> visible,
                                           double x, double z);
}
public final class RegionOutline {
    public record Segment(double x1, double y1, double z1, double x2, double y2, double z2) {}
    public record Point(double x, double y, double z) {}
    public static List<Segment> segments(RegionShape shape, double viewerY);
    public static List<Point> labels(List<RegionShape> shapes, double x, double eyeY, double z);  // même ordre
}
```

Règles : `select` garde les `RANGE` blocs (distance horizontale à la boîte englobante, 0 dedans), coupe aux `LIMIT`
plus proches puis **trie par identifiant** (la liste ne change pas quand on marche). Un polygone de plus de `MAX_POINTS`
sommets devient sa boîte englobante. Les bords d'un cuboïde sont à `min` et `max + 1` ; les sommets d'un polygone au
centre du bloc (`+ 0,5`), hauteur de `minY` à `maxY + 1`.

- [ ] **Step 1 : tests rouges**
  - `selectsOnlyVisibleRegionsInRange` : visible à 100 blocs gardée, à 200 écartée, non visible écartée, `__global__` écartée.
  - `keepsTheHundredNearestSortedById` : 120 régions en ligne → les 100 plus proches, ordre des identifiants.
  - `hugePolygonBecomesItsBox` : 300 sommets → `Kind.CUBOID` aux limites du polygone.
  - `cuboidEdgesReachTheOuterFace` : bloc unique (0,0,0) → 12 segments, coordonnées dans {0, 1}.
  - `beltFollowsTheViewerInsideTheHeight` : région y −64..319, `viewerY` 70 → 16 segments, 4 à y = 70 ;
    `viewerY` 400 → 12.
  - `labelSitsOnTheNearestWall` : cuboïde 0..9 ; observateur (20, ·, 5) → (10, ·, 5) ; dedans en (2, ·, 5) → (0, ·, 5) ;
    hauteur des yeux bornée à [minY, maxY + 1].
  - `identicalRegionsStackTheirLabels` : deux régions identiques → même x et z, y écartés de 0,3 au moins.
  - `containsFollowsThePolygon` : point dans le creux d'un polygone en L → faux.
- [ ] **Step 2 :** `.\gradlew test --tests "*RegionView*" --tests "*RegionOutline*"` — Expected : échec (classes absentes,
  puis assertions).
- [ ] **Step 3 :** écrire les trois classes.
- [ ] **Step 4 :** même commande — Expected : `BUILD SUCCESSFUL`, 8 tests.
- [ ] **Step 5 :** commit `Ajoute le choix des régions à afficher et leur géométrie`.

### Task 2 : Réseau et service serveur

**Files :** créer `core/network/Network.java`, `protection/network/ShowRegionsPacket.java`, `RegionViewPacket.java`,
`ProtectionPackets.java`, `protection/event/RegionViewHandler.java`, `protection/client/ClientRegionView.java` ;
modifier `protection/ProtectionFeature.java` (enregistrement) ;
test `src/devcontent/java/fr/eriniumgroup/roleplay/dev/gametest/RegionViewGameTests.java`.

**Interfaces — Consumes :** Task 1. **Produces :**

```java
public final class Network { public static final SimpleChannel CHANNEL; }   // Reference.id("main"), version "1"
public record ShowRegionsPacket(boolean show) { /* encode, decode */ }      // id 0, client -> serveur
public record RegionViewPacket(ResourceLocation dimension, List<RegionShape> regions) { /* encode, decode */ }  // id 1
public final class RegionViewHandler {
    public static void setShown(ServerPlayer player, boolean show);
}
public final class ClientRegionView { public static void accept(RegionViewPacket packet); }
```

La fonctionnalité `protection` réserve les identifiants 0 à 19. La réception côté client passe par
`DistExecutor.unsafeRunWhenOn(Dist.CLIENT, …)`. `RegionViewHandler` garde par joueur : affiche ou non, prochain tick
permis (conservé quand on éteint), dernier paquet envoyé (oublié quand on éteint). Il tourne sous `TickGuard`, oublie tout
à la déconnexion et à l'arrêt du serveur.

- [ ] **Step 1 : GameTests rouges** (lot `view` ; les gabarits voisins sont à portée : on vérifie la présence d'un
  identifiant, jamais la liste exacte ; lecture par `SimulatedPlayer.received(ClientboundCustomPayloadPacket.class)`,
  canal `erinium_roleplay:main`, octet d'identifiant 1 puis `RegionViewPacket.decode`)
  - `staffReceivesEveryRegion` : droit 2 → les deux régions de l'essai, pas `__global__`.
  - `memberReceivesOnlyTheirRegions` : propriétaire de l'une, et membre d'un parent d'une autre → ces deux-là, pas la
    troisième.
  - `strangerReceivesAnEmptyList` : aucune région de l'essai.
  - `nothingIsSentUnlessShown` : sans `setShown` → aucun paquet après 25 ticks.
  - `changesAreResentAndOnlyChanges` : après retrait d'une région → nouveau paquet sans elle ; 40 ticks sans changement →
    aucun de plus.
  - `spammingTheKeyDoesNotMultiplySends` : 10 × éteindre puis afficher dans le même tick → au plus un paquet dans les
    20 ticks.
  - `packetKeepsShapesAcrossTheWire` : un cuboïde et un polygone encodés puis décodés → égaux.
- [ ] **Step 2 :** passe GameTests (verrou) — Expected : les 7 essais échouent, les 128 autres réussissent.
- [ ] **Step 3 :** écrire le canal, les paquets, le gestionnaire, le squelette de `ClientRegionView`.
- [ ] **Step 4 :** `.\gradlew build` puis passe GameTests — Expected : `All 135 required tests passed`.
- [ ] **Step 5 :** commit `Envoie à chaque joueur les régions qu'il a le droit de voir`.

### Task 3 : Touche, dessin et preuve en jeu

**Files :** compléter `protection/client/ClientRegionView.java` ; créer `protection/client/RegionViewKey.java`,
`RegionViewRenderer.java`, `src/main/resources/assets/erinium_roleplay/lang/fr_fr.json` et `en_us.json` (mêmes textes) ;
créer `src/devcontent/java/fr/eriniumgroup/roleplay/dev/RegionViewProbe.java` ; modifier `build.gradle` (lancement
`clientRegions`, dossier `run-regions`, `erinium.probe = regions`), `ARCHITECTURE.md` (§5 réseau, §12), `tasks/todo.md`.

**Interfaces — Consumes :** `RegionOutline`, `RegionViewPacket`, `Network.CHANNEL`.

- [ ] **Step 1 :** la touche (`RegisterKeyMappingsEvent`, F7) bascule l'affichage, envoie `ShowRegionsPacket` et annonce
  « Régions affichées » / « Régions masquées » au-dessus de la barre d'objets ; première liste vide → « Aucune région à
  afficher ici ». Déconnexion : éteint et vidé.
- [ ] **Step 2 :** dessin à `AFTER_PARTICLES`, seulement si la dimension du paquet est celle du monde affiché ; traits
  sans test de profondeur, coordonnées relatives à la caméra calculées en `double` ; la ou les régions contenant le joueur
  en jaune, les autres en cyan ; étiquette « nom (priorité n) » face à la caméra, lisible à travers les murs.
- [ ] **Step 3 :** `RegionViewProbe` : sur l'écran titre, crée un monde plat créatif, pose `mairie` (priorité 10),
  `bureau` (20, dedans), un polygone `parc`, `quartier` sur toute la hauteur, affiche, prend six captures
  (`dehors`, `dedans`, `quartier`, `loin` : une région à x = 1 000 000, `vide` : aucune région à portée, `eteint`)
  puis ferme le jeu.
- [ ] **Step 4 :** `.\gradlew build`, puis `runClientRegions` (verrou). Regarder les six captures — Expected : arêtes
  des quatre régions, noms lisibles, ceinture de `quartier` à hauteur du joueur, traits nets sur `loin`, message sur `vide`, rien sur `eteint`, aucune erreur au
  journal.
- [ ] **Step 5 :** jar sur serveur de production (deux démarrages) — Expected : démarrage sans
  `NoClassDefFoundError` / chargement de classe cliente, mixins appliqués, arrêt propre.
- [ ] **Step 6 :** documentation, puis commit `Dessine les régions dans le monde à la demande (F7)`.
