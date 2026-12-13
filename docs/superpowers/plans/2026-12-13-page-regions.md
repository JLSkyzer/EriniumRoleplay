# Page de gestion des régions — plan de réalisation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** une page MCEF, ouverte par F6, où le staff gère les régions et où un propriétaire gère les siennes.

**Architecture:** la page envoie des demandes JSON par `window.cefQuery` ; le client les relaie au serveur, qui vérifie,
agit sur le cœur de WorldGuard et renvoie l'état (JSON) quand il change. L'écran qui affiche une page et le pont sont
génériques (`client/web/`) ; les droits et la validation sont des règles pures (`protection/logic/`).

**Tech Stack:** Forge 1.20.1 (47.4.29), Java 17, MCEF intégré (`client/web/mcef/`), java-cef `CefMessageRouter`,
`SimpleChannel`, Gson, HTML/CSS/JS sans bibliothèque.

**Spec:** `docs/superpowers/specs/2026-12-13-page-regions-design.md` · maquette : `docs/maquettes/2026-12-13-page-regions.html`

## Global Constraints

- Serveur autoritaire : chaque action est revérifiée côté serveur (droit, existence, valeur).
- `org.cef` et `client.web.mcef` : uniquement sous `fr/eriniumgroup/roleplay/client/` et `.../mixin/client/`
  (`McefIsolationTest`). `protection/client/` n'y a pas droit : il passe par `client/web/`.
- Canal `core/network/Network` ; paquets de la protection 0 à 19 ; 2 et 3 sont pour cette page.
- Aucune donnée nouvelle sur le disque. Page embarquée (`mod://`), aucun chargement réseau.
- Commentaires et textes en français avec accents ; identifiants en anglais (les clés JSON de ce plan sont en français,
  elles sont lues par la page).
- Commits en français à l'impératif, un sujet, fichier par fichier ; jamais `git add -A`.
- Tout lancement de Minecraft passe par le verrou partagé (`CLAUDE.md` global §11), avec `-PjvmCpus=8 --priority low` ;
  Gradle hors jeu avec `--priority low --max-workers=4`.
- Lisible de 854×480 au plein écran.

## Review Focus

1. **Clavier français** : `é à è ç @ # €` tapés dans un champ arrivent tels quels (AltGr compris) → essai tâche 1.
2. **Région supprimée par un autre** pendant qu'on la consulte : message « Cette région n'existe plus », la page reste
   utilisable → essai tâche 5.
3. **MCEF pas prêt** (natifs en cours de téléchargement ou échec) : F6 affiche une explication et Échap ferme, ni écran
   noir ni plantage → essai tâche 1.
4. **Demande forgée** (action inconnue, texte énorme, priorité non numérique, flag inconnu, région d'un autre) : refus
   sans exception → essais tâches 2 et 5.
5. **Beaucoup de régions** : l'envoi reste borné et la page dit combien manquent → essai tâche 4.

## Fichiers

Racine Java : `src/main/java/fr/eriniumgroup/roleplay/` (`…`). Essais en jeu : `src/devcontent/java/fr/eriniumgroup/roleplay/dev/`.

| Fichier | Rôle |
|---|---|
| `…/client/web/WebScreen.java`, `WebBridge.java`, `WebPages.java` | écran d'une page, pont `cefQuery`, adresses permises |
| `…/protection/logic/PageRequest.java`, `PageRules.java`, `OwnerAccess.java`, `OwnerText.java`, `RequestBudget.java` | règles pures |
| `…/protection/page/FlagMeta.java`, `RegionPageState.java`, `RegionPageActions.java`, `RegionPageHandler.java` | serveur |
| `…/protection/network/PageRequestPacket.java`, `PageStatePacket.java` | paquets 2 et 3 |
| `…/protection/client/RegionPage.java`, `RegionPageKey.java` | ouverture (F6) et relais |
| `src/main/resources/assets/erinium_roleplay/html/regions/{index.html,regions.css,regions.js,catalogue.js}` | la page |
| `tools/Lancer-Captures.ps1` | lanceur versionné des bancs à captures, sous verrou |

---

### Task 1 : l'écran d'une page et le pont, prouvés en jeu

C'est le risque du chantier : **si l'aller-retour échoue avec nos natifs, s'arrêter et en parler à Killian.**

**Files:**
- Create: `…/client/web/{WebPages,WebBridge,WebScreen}.java`, `src/test/java/fr/eriniumgroup/roleplay/client/web/WebPagesTest.java`,
  `src/devcontent/resources/assets/erinium_roleplay/html/essai/pont.html`, `dev/PageProbe.java`, `tools/Lancer-Captures.ps1`
- Modify: `build.gradle` (run `clientPage` sur le modèle de `clientRegions` : dossier `run-page`, `erinium.probe=page`),
  `dev/ProbeConfig.java` (`PAGE = "page"`, `page()`, `discret()` l'inclut)

**Interfaces — Produces:**
- `WebPages.isModPage(String url): boolean` : vrai seulement pour `mod://erinium_roleplay/…`.
- `interface WebScreen.Listener { void onRequest(String request); default void onClosed() {} }`
- `new WebScreen(Component title, String url, WebScreen.Listener listener)` ; `void push(String json)` appelle
  `window.erinium.recevoir(<json>)` dans la page (sans effet tant qu'elle n'est pas chargée).
- `WebBridge.attach(MCEFBrowser, Consumer<String>)` / `detach(MCEFBrowser)` : un seul `CefMessageRouter` ajouté à
  `MCEF.getClient().getHandle()` ; une requête d'une page non `mod://` est refusée ; les requêtes sont traitées sur le
  fil client (`Minecraft.execute`), la réponse `cefQuery` est immédiate et vide (les données arrivent par `push`).
- `tools\Lancer-Captures.ps1 -Banc regions|page [-PreparerSeulement]` : verrou, file, garde « Killian joue », `-PjvmXmx=3G
  -PjvmCpus=8 --priority low`, écrit `run-<banc>/captures.json`. Reprendre la logique du lanceur utilisé au chantier 2.

`WebScreen` : navigateur créé à la taille de la fenêtre en pixels réels et redimensionné avec elle ; souris
(coordonnées × échelle de l'interface), molette, `keyPressed`/`keyReleased`/`charTyped` transmis ; Échap ferme ;
`removed()` ferme le navigateur et appelle `onClosed` ; `isPauseScreen()` faux ; si `!MCEF.isInitialized()`, texte
« Les pages ne sont pas encore prêtes » au lieu d'un navigateur.

- [ ] **Step 1 : essai unitaire**

```java
@Test void seulesNosPagesPeuventParlerAuJeu() {
    assertTrue(WebPages.isModPage("mod://erinium_roleplay/regions/index.html"));
    assertFalse(WebPages.isModPage("https://exemple.org/"));
    assertFalse(WebPages.isModPage("mod://autre_mod/regions/index.html"));
    assertFalse(WebPages.isModPage("mod://erinium_roleplay.exemple.org/x"));
    assertFalse(WebPages.isModPage(null));
}
```

- [ ] **Step 2 :** `.\gradlew test --tests *WebPagesTest --priority low --max-workers=4` → échec de compilation.
- [ ] **Step 3 :** écrire `WebPages`, relancer → 1 essai réussi (et `McefIsolationTest` toujours vert).
- [ ] **Step 4 : le banc.** `pont.html` envoie `{"a":"pret"}` au chargement, affiche un champ de texte et un bouton, et
  renvoie par `cefQuery` tout ce qu'elle reçoit de `recevoir` et le contenu du champ au clic. `PageProbe` : ouvre
  `WebScreen`, attend `pret`, `push({"ping":42})`, attend le retour, clique dans le champ par `screen.mouseClicked`,
  tape `é à è ç @ # €` par `screen.charTyped`, clique le bouton, compare, capture, puis ouvre l'écran avec MCEF
  simulé absent (indicateur d'essai du banc) et capture. Journal : `[page] aller-retour : true`,
  `[page] saisie recue : é à è ç @ # €`, `[page] sans MCEF : message affiche`, `[page] fini`.
- [ ] **Step 5 :** écrire `WebBridge`, `WebScreen`, le run et le lanceur ; `.\gradlew build`.
- [ ] **Step 6 :** `powershell -NoProfile -ExecutionPolicy Bypass -File tools\Lancer-Captures.ps1 -Banc page` →
  les quatre lignes ci-dessus, deux captures lisibles, aucune erreur au journal.
- [ ] **Step 7 :** commit « Affiche une page MCEF en jeu et la relie au jeu ».

### Task 2 : les règles pures (demandes, droits, accès propriétaire)

**Files:** Create les cinq classes de `protection/logic/` ci-dessus et leurs essais sous
`src/test/java/fr/eriniumgroup/roleplay/protection/`.

**Interfaces — Produces:**
- `record PageRequest(Action action, String monde, String region, Map<String,String> args)` avec
  `enum Action { OPEN, CLOSE, SELECT, CREATE, DELETE, REDEFINE, PRIORITY, PARENT, ADD_PERSON, REMOVE_PERSON, FLAG, OWNER_ACCESS, TELEPORT }`
  et `static Optional<PageRequest> parse(String json)`. JSON : `{"a":"add_person","monde":"…","region":"…","role":"members","nom":"…"}` ;
  `a` est le nom de l'action en minuscules ; les autres clés sont des chaînes. Refusé : plus de 4096 caractères, une
  valeur de plus de 512, un non-objet, une action inconnue, une valeur qui n'est pas une chaîne.
  Clés d'`args` : `nom`, `role` (`owners`|`members`), `id`, `flag`, `valeur` (absente = retirer), `groupe`, `choix`
  (`members`|`everyone`), `priorite`, `parent`.
- `PageRules.allowed(Role role, boolean owns, PageRequest request): boolean`, `enum Role { STAFF, OWNER }`.
  STAFF : tout. OWNER : `OPEN`, `CLOSE`, `SELECT` sans région (changer de monde) ; et, seulement si `owns` : `SELECT`, `ADD_PERSON`/`REMOVE_PERSON` avec
  `role=members`, `OWNER_ACCESS`, `FLAG` sur `greeting` ou `farewell` sans `groupe`.
- `OwnerAccess.FLAGS` = `ENTRY, USE, CHEST_ACCESS` ; `enum Choice { MEMBERS, EVERYONE, UNSET, OTHER }` ;
  `static Choice choice(StateFlag flag, StateFlag.State value, RegionGroup group)` (`group` nul = groupe par défaut du
  flag) ; `static boolean locked(Choice own, boolean deniedElsewhere)` = `own == OTHER || deniedElsewhere` ;
  `static RegionGroup denyGroup()` = `NON_MEMBERS`.
- `OwnerText.clean(String): String`.
- `new RequestBudget(int parSeconde)` ; `boolean allow(UUID player, int tick)`.

- [ ] **Step 1 : essais**

```java
// OwnerAccessTest
assertEquals(MEMBERS,  OwnerAccess.choice(Flags.ENTRY, DENY, null));          // défaut d'entry : non-membres
assertEquals(OTHER,    OwnerAccess.choice(Flags.CHEST_ACCESS, DENY, null));   // refusé à tous : scellé
assertEquals(MEMBERS,  OwnerAccess.choice(Flags.CHEST_ACCESS, DENY, RegionGroup.NON_MEMBERS));
assertEquals(EVERYONE, OwnerAccess.choice(Flags.USE, ALLOW, null));
assertEquals(OTHER,    OwnerAccess.choice(Flags.USE, ALLOW, RegionGroup.OWNERS));
assertEquals(UNSET,    OwnerAccess.choice(Flags.USE, null, null));
assertTrue(OwnerAccess.locked(OTHER, false));
assertTrue(OwnerAccess.locked(UNSET, true));
assertFalse(OwnerAccess.locked(MEMBERS, false));
// OwnerTextTest
assertEquals("Chez Tom & Léa", OwnerText.clean("&cChez Tom & Léa§k"));
assertEquals("a b", OwnerText.clean("a\\nb"));          // le « \n » écrit, que WorldGuard transforme en retour
assertEquals("a b", OwnerText.clean("a\nb"));
assertEquals(100, OwnerText.clean("x".repeat(500)).length());
// PageRequestTest
assertTrue(PageRequest.parse("{\"a\":\"open\"}").isPresent());
for (String bad : List.of("", "[]", "{}", "{\"a\":\"format_c\"}", "{\"a\":\"open\",\"x\":1}",
        "{\"a\":\"flag\",\"valeur\":\"" + "x".repeat(600) + "\"}", "x".repeat(5000)))
    assertTrue(PageRequest.parse(bad).isEmpty(), bad);
// PageRulesTest : pour chaque Action, STAFF vrai ; OWNER vrai seulement pour la liste ci-dessus, faux sans owns,
// faux pour ADD_PERSON role=owners et pour FLAG pvp ou greeting avec groupe.
// RequestBudgetTest : avec 10 par seconde, la 11e demande du même tick est refusée ; 20 ticks plus tard, acceptée ;
// un autre joueur n'est pas touché.
```

- [ ] **Step 2 :** les lancer → échecs de compilation. **Step 3 :** écrire les classes. **Step 4 :** `.\gradlew test` vert.
- [ ] **Step 5 :** commit « Ajoute les règles de la page des régions ».

### Task 3 : le catalogue des flags

**Files:** Create `…/protection/page/FlagMeta.java`, `html/regions/catalogue.js`,
`src/test/java/fr/eriniumgroup/roleplay/protection/FlagCatalogueTest.java`.

**Interfaces — Produces:**
- `catalogue.js` = `window.CATALOGUE = <JSON strict>;` avec
  `{"themes":[{"nom":"Construire et utiliser","flags":[{"id":"build","nom":"Construire","aide":"…"}]}]}` (`aide` facultative).
- `FlagMeta.of(Flag<?>): Entry(String id, String type, String groupeDefaut, List<String> choix)` avec `type` parmi
  `state, boolean, text, number, set, choice, location` ; `groupeDefaut` = `all|members|owners|nonmembers|nonowners`
  (nul sans groupe) ; `choix` seulement pour `choice`. `static List<Entry> applied()` = les flags `ENFORCED`.

- [ ] **Step 1 : essai** : le JSON de `catalogue.js` se lit ; l'ensemble de ses `id` est **égal** à celui des flags
  `FlagStatus.ENFORCED` (pas de manquant, pas d'inconnu, pas de doublon) ; chaque `nom` est non vide et unique ;
  `FlagMeta.applied()` donne un type à chacun ; `entry` a `groupeDefaut == "nonmembers"`, `pvp` est `state`,
  `greeting` `text`, `heal-amount` `number`, `teleport` `location`, `game-mode` `choice` avec `choix` non vide.
- [ ] **Step 2 :** échec. **Step 3 :** écrire `FlagMeta` et le catalogue : un nom français court pour chacun des flags
  appliqués, rangés dans les six thèmes de la maquette (en ajouter un si nécessaire) ; Killian les corrigera au vu.
- [ ] **Step 4 :** vert. **Step 5 :** commit « Nomme et range les flags pour la page ».

### Task 4 : ce que le serveur envoie

**Files:** Create `…/protection/page/RegionPageState.java`, `dev/gametest/RegionPageStateGameTests.java`.

**Interfaces — Consumes:** `OwnerAccess`, `FlagMeta`, `RegionShape.of`. **Produces:**
`static JsonObject RegionPageState.build(ServerPlayer player, String monde, @Nullable String choisie, boolean catalogue)`
(`monde` = identifiant de dimension ; inconnu ou nul → celle du joueur).

```
{"t":"etat","role":"staff|owner","monde":"minecraft:overworld","mondes":["…"],"moi":[x,z],"manquantes":0,
 "regions":[{"id","priorite","parent":""|id,"forme":"cuboid|polygon|global","points":[[x,z]],"y":[min,max],
             "ici":bool,"distance":blocs,"proprios":[{"id","nom"}],"membres":[…],"groupes":[…],"regles":n}],
 "choisie":null|{"id","regles":{flag:{"v","groupe"?,"herite"?:{"de","v"}}},
                 "acces":{flag:{"choix":"members|everyone","verrou":bool}}},      // propriétaire seulement
 "flags":[FlagMeta.Entry]}                                                        // seulement si catalogue
```
Staff : toutes les régions du monde, `__global__` en tête. Propriétaire : celles où `region.isOwner(local)` (hérité des
parentes) ; `choisie` ignorée si elle n'est pas dans cette liste ; `regles` limité à `greeting` et `farewell`.
`choix` affiché quand rien n'est posé : la valeur héritée, sinon `everyone` pour `entry`, `members` pour `use` et
`chest-access`. « Refusé ailleurs » = une parente, `__global__`, ou une région recouvrante de priorité inférieure ou
égale, non descendante, porte `DENY` sur ce flag. Personne : `id` = UUID, ou `name:<pseudo>` pour une entrée par nom.
Bornes : 1000 régions et 900 000 octets, les plus proches d'abord ; `manquantes` compte le reste.

- [ ] **Step 1 : GameTests** (lot `page`, modèle `RegionViewGameTests`) :
  `staffSeesEveryRegionAndGlobalFirst` ; `ownerSeesOwnAndChildRegionsOnly` (possède la parente → voit l'enfant, pas
  l'étrangère, pas celle où il n'est que membre) ; `strangerSeesNothing` ; `ownerCannotSelectForeignRegion`
  (`choisie` nulle) ; `sealedChestIsLockedForOwner` (`chest-access deny` groupe tous → `verrou` vrai) ;
  `parentDenyLocksOwnerAccess` ; `unsetAccessShowsRealAnswer` (`entry` `everyone`, `chest-access` `members`) ;
  `hugeWorldIsTruncatedAndCounted` (1005 régions → 1000 envoyées, `manquantes` 5, taille < 900 000).
- [ ] **Step 2 :** `.\gradlew runGameTestServer` (verrou) → échec de compilation puis, classe vide, essais rouges.
- [ ] **Step 3 :** écrire la classe. **Step 4 :** `All N required tests passed` (N = 135 + nouveaux).
- [ ] **Step 5 :** commit « Construit l'état des régions pour la page ».

### Task 5 : les actions

**Files:** Create `…/protection/page/RegionPageActions.java`, `dev/gametest/RegionPageActionGameTests.java`.

**Interfaces — Produces:** `record Result(boolean ok, String message, @Nullable String choisie)` ;
`static Result RegionPageActions.apply(ServerPlayer player, PageRequest request)`. Ne lève jamais : toute erreur
devient un `Result(false, …)` et est journalisée. Ordre : rôle (`hasPermissions(Permissions.ADMIN_LEVEL)`), monde,
région existante, `PageRules.allowed`, puis l'action. Chaque succès est journalisé (`joueur, action, monde, région`).

| Action | Effet (API du cœur) | Refus |
|---|---|---|
| `CREATE` | forme de la sélection WorldEdit (cuboïde ou polygone, comme `RegionCommandsBase.checkRegionFromSelection`) ; `addRegion` ; priorité | pas de sélection, nom refusé par `isValidId`, `__global__`, déjà pris |
| `REDEFINE` | nouvelle forme puis `copyFrom` l'ancienne, `addRegion` | pas de sélection, `__global__` |
| `DELETE` | `removeRegion(id, UNSET_PARENT_IN_CHILDREN)` | `__global__` |
| `PRIORITY` / `PARENT` | `setPriority` / `setParent` (`""` = aucune) | non numérique ; `CircularInheritanceException` |
| `ADD_PERSON` / `REMOVE_PERSON` | domaines ; pseudo résolu par `ForgeProfileService.findByName` | pseudo inconnu du serveur, déjà présent |
| `FLAG` | lecteur du flag (`parseInput`, comme `/rg flag`), puis le groupe ; sans `valeur`, retire flag et groupe ; lieu : `valeur=here` | flag inconnu ou non appliqué, `InvalidFlagFormat` (son message) ; propriétaire : texte passé par `OwnerText.clean` |
| `OWNER_ACCESS` | `members` → `DENY` + `NON_MEMBERS` ; `everyone` → `ALLOW`, sans groupe | flag hors `OwnerAccess.FLAGS`, verrouillé |
| `TELEPORT` | flag `teleport`, sinon première place libre (deux blocs d'air sur un bloc plein) dans la colonne centrale de la région | aucune place libre |

- [ ] **Step 1 : GameTests** : un par ligne du tableau pour le cas réussi (vérifier l'effet sur le `RegionManager`, et
  pour `REDEFINE` que l'enfant hérite toujours) ; puis `ownerCannotTouchForeignRegion`, `ownerCannotUseStaffActions`
  (chaque action interdite → `ok` faux et région inchangée), `ownerCannotLiftASeal`,
  `ownerMessageIsCleaned`, `forgedValuesAreRefused` (priorité `abc`, flag `inconnu`, `valeur` `peut-être`, parent
  circulaire), `missingRegionIsReportedNotThrown` (message « Cette région n'existe plus »).
  La sélection des essais se pose par l'API de session de WorldEdit.
- [ ] **Step 2 :** rouges. **Step 3 :** écrire la classe. **Step 4 :** tous verts.
- [ ] **Step 5 :** commit « Applique les actions de la page sur les régions ».

### Task 6 : le réseau et le suivi des pages ouvertes

**Files:** Create les deux paquets, `…/protection/page/RegionPageHandler.java`,
`dev/gametest/RegionPageNetworkGameTests.java` ; Modify `ProtectionPackets.java`, `ProtectionFeature.java`.

**Interfaces — Produces:** `record PageRequestPacket(String json)` (C2S, id 2, `readUtf(4096)`) ;
`record PageStatePacket(String json)` (S2C, id 3, `readUtf(900_000)`, reçu par `DistExecutor` →
`RegionPage.accept(String)`) ; `static void RegionPageHandler.receive(ServerPlayer player, String json)`.
Messages serveur → page : l'état ci-dessus, ou `{"t":"message","ok":bool,"texte":"…"}`.

`RegionPageHandler` : budget 10 demandes par seconde ; `open` retient le joueur (monde, région choisie) et envoie
l'état avec le catalogue ; `select` change le monde ou la région suivie (ces trois-là ne passent pas par `RegionPageActions`) ; `close`, déconnexion et arrêt l'oublient ; une action envoie son message puis l'état au tick
suivant ; sinon, toutes les 20 ticks, l'état n'est renvoyé que s'il a changé (modèle `RegionViewHandler`, `TickGuard`).

- [ ] **Step 1 : GameTests** : `openSendsStateWithCatalogue` ; `nothingSentWithoutOpenPage` ; `changeByAnotherIsPushedOnce` ;
  `closeStopsPushes` ; `floodIsIgnored` (100 demandes en un tick → au plus 10 réponses, réparties vérifiées sur
  plusieurs ticks, et l'essai doit échouer si on retire le budget) ; `packetRoundTrip`.
- [ ] **Step 2 :** rouges. **Step 3 :** écrire. **Step 4 :** verts.
- [ ] **Step 5 :** commit « Relie la page des régions au serveur ».

### Task 7 : la page et la touche F6

**Files:** Create `html/regions/{index.html,regions.css,regions.js}`, `…/protection/client/{RegionPage,RegionPageKey}.java` ;
Modify `assets/erinium_roleplay/lang/{fr_fr,en_us}.json`.

**Interfaces — Consumes:** `WebScreen`, `PageStatePacket`, les messages ci-dessus, `window.CATALOGUE`,
`ClientRegionView.setShown(true)`. **Produces:** `RegionPage.open()`, `RegionPage.accept(String json)`.

La page reprend la maquette (mêmes couleurs, dispositions et textes), alimentée par l'état au lieu des données
inventées, **sans** le bouton « Voir comme » ni la mention « maquette ». Différences imposées par la spec : vue
propriétaire à deux choix par accès (grisé et « Verrouillé par le staff » si `verrou`), pas de téléportation pour un
propriétaire, `__global__` sans forme ni personnes, « Voir en jeu » grisé au-delà de 128 blocs, avis quand
`manquantes > 0`, page vide : « Vous n'êtes propriétaire d'aucune région ». Tout texte venu du serveur est échappé.
La page n'applique rien d'elle-même : elle affiche l'état reçu. Un nouvel état ne doit pas effacer un champ en cours de
saisie ni remonter le défilement. `voir` et `fermer` sont traités par le client (`{"a":"voir"}` → ferme et allume F7),
jamais envoyés au serveur.

- [ ] **Step 1 :** vérifier la page hors du jeu dans le volet navigateur, avec un `window.cefQuery` factice injecté :
  état staff, état propriétaire verrouillé, état vide, à 1280×720 et 854×480 ; aucune erreur à la console ; un pseudo
  `<img src=x onerror=alert(1)>` reste du texte.
- [ ] **Step 2 :** écrire `RegionPage`, la touche (`key.erinium_roleplay.page`, F6) ; `.\gradlew build` vert
  (`McefIsolationTest` compris).
- [ ] **Step 3 :** commit « Ajoute la page de gestion des régions (F6) ».

### Task 8 : la preuve de bout en bout et la documentation

**Files:** Modify `dev/PageProbe.java`, `ARCHITECTURE.md` (§5, §11, §12), `tasks/todo.md`.

- [ ] **Step 1 :** le banc `page` crée un monde plat et les régions de la maquette, ouvre F6 par la touche
  (`KeyMapping.click`), puis pilote la page par `executeJavaScript` (clics sur ses boutons) : refuser `pvp` dans une
  région, ajouter un membre, créer une région ; vérifie chaque effet **sur le serveur** et le journalise. Captures :
  `general`, `regles`, `apres-actions`, `proprietaire` (joueur sans droits), `petite` (854×480).
- [ ] **Step 2 :** `Lancer-Captures.ps1 -Banc page` → effets confirmés, cinq captures lisibles, aucune erreur.
- [ ] **Step 3 :** GameTests complets verts ; essai serveur de production (deux démarrages), aucune classe cliente chargée.
- [ ] **Step 4 :** documentation ; commit « Prouve la page des régions en jeu et la documente ».

**Reste à Killian :** ouvrir la page (F6), taper avec son clavier, relire les noms des règles.
