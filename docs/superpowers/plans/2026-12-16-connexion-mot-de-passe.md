# Connexion par mot de passe — plan d'exécution

> **Pour les exécutants :** SOUS-COMPÉTENCE OBLIGATOIRE : superpowers:executing-plans (exécution native, demandée par Killian pour
> ce projet) ou superpowers:subagent-driven-development. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** un pseudo n'est jouable que par celui qui connaît son mot de passe, sur un serveur en mode « crack ».

**Architecture :** fonctionnalité `auth` (`fr.eriniumgroup.roleplay.auth`, gabarit d'`ARCHITECTURE.md` §4). Logique pure et testable
(`logic/`, `data/`), service asynchrone (`AuthService`), gel par **filtre de paquets Netty en liste blanche** posé à l'arrivée du
joueur (`network/AuthGate`) plus filet d'événements Forge, trois mixins (arrivée, connexion, sauvegarde), page MCEF non fermable.

**Pile :** Forge 47.4.29, Java 17 (JDK seul : `PBKDF2WithHmacSHA256`, `SecureRandom`), JUnit 5, GameTests, MCEF intégré.

**Conception :** `docs/superpowers/specs/2026-12-16-connexion-mot-de-passe-design.md` (approuvée par Killian le 2026-12-16).

## Contraintes globales

- Chemins depuis `M:\srv\projet\EriniumRoleplay` ; build, tests et lancements **par `ssh minipc`** via le lanceur à verrou
  (`~/.claude/outils/lancer-minecraft.ps1`, `-Build` pour Gradle sans Minecraft) ; commits depuis le PC fixe sur `M:`.
- Français pour commentaires, documentation et messages de commit (impératif court, terminés par la ligne
  `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`) ; identifiants en anglais. Jamais `git add -A`.
- Serveur autoritaire ; aucune référence à `net.minecraft.client.*` hors `auth/client/` et `client/` ; paquets : identifiants
  **20 à 29** du canal `erinium_roleplay:main`, jamais de pseudo dans un paquet.
- Aucun mot de passe en clair dans un journal, une exception, un `toString()` ; mots de passe en `char[]` effacés après usage.
- Toute donnée persistante porte `format-version`. Aucune bibliothèque tierce.
- **Aucun état persistant modifié par une session non connectée** (invulnérabilité, mode de jeu, position, effets) ; sauvegarde
  des données d'une session gelée ignorée.
- Module actif selon `auth.mode` (`AUTO` = serveur dédié en `online-mode=false`, sinon inactif ; `ON` / `OFF` forcent). Les
  GameTests existants (158) doivent rester verts : une session n'est gelée que si le module est actif **à son arrivée**.
- Mixin : `compatibilityLevel` `JAVA_16`, justifié en tête de classe, validé **en lançant le jeu**.
- Textes : clés dans `fr_fr.json` **et** `en_us.json` à chaque ajout.
- Passes complètes de tests en fin de lot ; chaque tâche ne lance que ses essais ciblés.

## Revue ciblée (ce que les tests des tâches doivent exercer)

1. Un opérateur non connecté (pseudo présent dans `ops.json`, niveau 3) ne passe ni commande ni paquet du mod (Tâche 6).
2. Fichier de comptes illisible → module **bloqué**, jamais « aucun compte » (Tâche 2).
3. Résultat d'empreinte tardif, après déconnexion ou nouvelle session du même pseudo, ignoré (Tâche 4).
4. Le mot de passe n'apparaît dans aucun `toString()`, message d'exception ni journal (Tâches 5 et 8).
5. Un attaquant depuis l'adresse B ne verrouille pas le propriétaire depuis l'adresse A (Tâche 3).

## Plan de fichiers

```
auth/AuthFeature.java            register(IEventBus) : événements, commandes, paquets, configuration
auth/AuthConfig.java             ForgeConfigSpec SERVER : mode, délais, plafonds, pseudos réservés
auth/logic/AuthRules.java        pseudos, mots de passe (pur)
auth/logic/AttemptPolicy.java    essais, verrouillage, saturation (pur, horloge injectée)
auth/data/PasswordHasher.java    PBKDF2, comparaison à temps constant
auth/data/Account.java, AccountStore.java   comptes, fichier JSON versionné, fermeture sûre
auth/AuthService.java            inscrire / connecter / changer / créer / réinitialiser, calcul hors fil serveur
auth/AuthSession.java            état d'une session, porté par la connexion (attribut Netty)
auth/network/AuthGate.java       filtre de paquets (liste blanche) ; AuthRequestPacket, AuthStatePacket, AuthPackets
auth/event/FrozenGuard.java      filet d'événements Forge pour une session gelée
auth/command/AuthCommand.java    /auth create|reset|unlock, /motdepasse
auth/client/AuthPage.java        page non fermable, textes tirés des fichiers de langue
mixin/auth/PlayerListAuthMixin.java, PlayerDataStorageMixin.java
resources/assets/erinium_roleplay/html/auth/{index.html,auth.css,auth.js}
resources/data/erinium_roleplay/auth/common-passwords.txt
```

---

### Task 1: règles des pseudos et des mots de passe

**Fichiers :** créer `auth/logic/AuthRules.java`, `resources/data/erinium_roleplay/auth/common-passwords.txt` (≈ 300 mots de passe
courants, écrits pour le projet, un par ligne, minuscules) ; tests `src/test/java/.../auth/AuthRulesTest.java`.

**Interfaces — produit :**
`static boolean validName(String)` (`[A-Za-z0-9_]{3,16}`) ; `static String key(String)` (minuscules, `Locale.ROOT`) ;
`static String skeleton(String)` (clé où `[il1]`→`l`, `[o0]`→`o`) ; `enum PasswordProblem {TOO_SHORT, TOO_LONG, SAME_AS_NAME, COMMON}` ;
`static Optional<PasswordProblem> check(char[] password, String name)`.

- [ ] **Étape 1 : écrire les tests qui échouent** (`AuthRulesTest`) : `validNameAcceptsLettersDigitsUnderscoreFrom3To16` (« Ab_9 », 16 car.) ;
  `validNameRejectsSpacesUnicodeAndBadLength` (« ab », 17 car., « Bob ! », « Bőb ») ; `keyIsLowerCaseRootLocale` (« BOB »→« bob » ;
  sous `Locale.setDefault(tr)`, « I »→« i ») ; `skeletonMergesLookalikes` (« Bob »,« B0b » ont le même squelette ; « Il1 »,« lll » aussi ;
  « Bob »,« Rob » non) ; `passwordTooShortAndTooLong` (7 → TOO_SHORT, 129 → TOO_LONG, 8 et 128 acceptés) ; `passwordEqualToNameIgnoringCase` ;
  `commonPasswordsRefused` (« password », « 12345678 », « azertyuiop » refusés, insensible à la casse) ; `commonListHasAtLeast200Entries`.
- [ ] **Étape 2 :** lancer `.\gradlew test --tests "*AuthRulesTest"` (via le lanceur `-Build`). Attendu : échec de compilation (classe absente).
- [ ] **Étape 3 :** implémenter `AuthRules` ; la liste est lue une fois depuis la ressource (jamais vide, sinon exception claire).
- [ ] **Étape 4 :** relancer. Attendu : tous verts. - [ ] **Étape 5 :** commit `Ajoute les règles des pseudos et des mots de passe`.

### Task 2: empreinte et fichier de comptes

**Fichiers :** créer `auth/data/PasswordHasher.java`, `Account.java`, `AccountStore.java` ; tests `PasswordHasherTest`, `AccountStoreTest`.

**Interfaces — produit :**
`PasswordHasher.Hash(int iterations, byte[] salt, byte[] hash)` ; `static Hash hash(char[] password)` (sel 16 octets `SecureRandom`,
600 000 itérations, 32 octets) ; `static boolean verify(char[] password, Hash stored)` (`MessageDigest.isEqual`) ;
`record Account(String name, Hash hash, long createdAt, boolean mustChange)` ;
`AccountStore.load(Path file, Executor writer)` ; `boolean blocked()` ; `Optional<Account> find(String key)` ; `boolean reserve(String name)` (atomique,
faux si pris ou déjà réservé, vérifie aussi le squelette) ; `CompletableFuture<Boolean> commit(Account)` (écrit puis ; échec → **annule la
réservation**, résultat faux) ; `void release(String name)` ; `CompletableFuture<Boolean> replace(Account)` ; `int count()`.
Format : `{"format-version":1,"accounts":[{name,salt,hash,iterations,createdAt,mustChange}]}` (octets en base64) ; écriture : fichier
temporaire, `FileChannel.force`, renommage atomique ; un seul fil écrivain.

- [ ] **Étape 1 : tests qui échouent.** `PasswordHasherTest` : `verifyAcceptsRightPasswordOnly` ; `twoHashesOfSamePasswordDiffer` (sels) ;
  `hashStoresParameters` (itérations 600 000, sel 16 octets) ; `verifyIsFalseOnEmptyAndNullBytes`. `AccountStoreTest` (dossier temporaire) :
  `roundTripKeepsAccountsAndVersion` ; `reserveIsAtomicUnderConcurrency` (32 fils, un seul `true`) ; `reserveRefusesCaseAndLookalikeCollisions` ;
  `commitFailureReleasesReservation` (écrivain qui lève → `reserve` du même pseudo à nouveau possible) ; **`unreadableFileBlocksTheStore`**
  (JSON tronqué : `blocked()` vrai, `find` renvoie vide, `reserve` faux, le fichier est inchangé octet pour octet) ;
  `unknownFormatVersionBlocks` ; `writeUsesTemporaryFileThenRename` (jamais de fichier partiel visible) ; `findUsesLowerCaseKey`.
- [ ] **Étape 2 :** lancer ; attendu : échec de compilation. - [ ] **Étape 3 :** implémenter (hachage hors fil appelant : `hash` est synchrone et coûteux,
  c'est l'appelant qui choisit le fil). - [ ] **Étape 4 :** lancer ; attendu : verts. - [ ] **Étape 5 :** commit `Ajoute l'empreinte et le fichier des comptes`.

### Task 3: essais, verrouillage et saturation

**Fichiers :** créer `auth/logic/AttemptPolicy.java` ; test `AttemptPolicyTest`.

**Interfaces — produit :** `AttemptPolicy(LongSupplier nowMillis, Settings s)` ; `record Settings(int maxFailures, long baseLockMillis, int ipFailuresPer10Min,
int maxPendingPerAddress, int registrationsPerAddressPerDay, int maxAccounts)` avec `Settings.defaults()` (5 ; 300 000 ; 20 ; 2 ; 3 ; 5 000) ;
`record Decision(boolean allowed, long waitMillis)` ; `Decision canTry(String key, String address)` ; `void failure(String key, String address)` ;
`void success(String key, String address)` ; `void unlock(String key)` ; `boolean allowSession(String address, int pendingFromAddress)` ;
`boolean allowRegistration(String address, int accountCount)` ; `void registered(String address)` ; `static String addressKey(String ip)` (IPv6 regroupée par /64).

- [ ] **Étape 1 : tests qui échouent** (horloge simulée) : `lockAfterMaxFailuresForSamePair` ; `lockDoublesAtEachLock` (5 min puis 10 puis 20) ;
  **`attackerFromOtherAddressCannotLockOwner`** (5 échecs depuis B, A peut encore essayer) ; `perKeySlowdownGrowsButNeverBlocks` (échecs depuis
  50 adresses : `allowed` reste vrai, `waitMillis` croît et plafonne à 5 000) ; `ipCapBlocksAddressAfter20Failures` ; `ipCapCanBeDisabled` (0 = aucun) ;
  `successResetsPair` ; `unlockClearsPair` ; `pendingSessionsCappedPerAddress` (2) ; `registrationsCappedPerDay` (3, puis reprise le lendemain) ;
  `accountCountCap` ; `ipv6GroupedBySlash64` (deux adresses du même /64 → même clé ; /64 différents → clés différentes).
- [ ] **Étape 2 :** lancer ; échec. - [ ] **Étape 3 :** implémenter (cartes en mémoire bornées : purge des entrées expirées). - [ ] **Étape 4 :** verts.
  - [ ] **Étape 5 :** commit `Ajoute la politique d'essais et de saturation`.

### Task 4: session et service d'authentification

**Fichiers :** créer `auth/AuthSession.java`, `auth/AuthService.java`, `auth/AuthResult.java` ; test `AuthServiceTest` (exécuteur et horloge simulés,
magasin sur dossier temporaire).

**Interfaces — consomme :** Tâches 1 à 3. **Produit :**
`AuthSession` : `static final AttributeKey<AuthSession> KEY` ; `AuthSession(UUID sessionId, String name, String address)` ; `boolean authenticated()` (volatile) ;
`boolean inFlight()` ; `static Optional<AuthSession> of(Connection)`.
`enum AuthResult {OK, MUST_CHANGE, NEED_REGISTER, BAD_CREDENTIALS, LOCKED, BUSY, BLOCKED, NAME_MISMATCH, NAME_INVALID, NAME_RESERVED, REGISTRATION_LIMIT,
WEAK_PASSWORD, MISMATCH}`.
`AuthService(AccountStore, AttemptPolicy, Executor hashPool, Executor serverThread, Supplier<Set<String>> reservedNames, LongSupplier now)` ;
`void register(AuthSession s, char[] password, char[] confirm, Consumer<AuthResult> done)` ; `login(...)` ; `change(AuthSession, char[] old, char[] neu, Consumer<AuthResult>)` ;
`AuthResult createByStaff(String name, char[] temp)` ; `AuthResult resetByStaff(String name, char[] temp)` ; `void unlock(String key)`.
`done` est toujours appelé **sur le fil serveur**, après vérification que la session est toujours la même (`AuthSession` identique, connexion ouverte).

- [ ] **Étape 1 : tests qui échouent :** `registerThenLoginSucceeds` ; `loginWrongPasswordCountsFailureAndKeepsFrozen` ; `fiveFailuresLockPair` ; `registerRefusedWhenReserved` ;
  `registerRefusedWhenStoreBlocked` (BLOCKED) ; `nameMismatchByCaseRefused` ; `weakPasswordRefusedBeforeHashing` (aucun travail mis en file) ; `queueFullAnswersBusyImmediately` ;
  `onlyOneRequestInFlightPerSession` ; **`lateResultAfterDisconnectIsIgnored`** (la connexion se ferme pendant le calcul : `done` jamais appelé, drapeau reste faux) ;
  **`lateResultOfOldSessionDoesNotAuthenticateNewSessionOfSameName`** ; `mustChangeAccountReturnsMustChangeUntilChanged` ; `changeNeedsOldPassword` ;
  `staffCreateMakesMustChangeAccount` ; `staffResetKeepsAccountAndSetsMustChange` ; `passwordArraysAreZeroedAfterUse`.
- [ ] **Étape 2 :** lancer ; échec. - [ ] **Étape 3 :** implémenter ; la file de calcul est un `ThreadPoolExecutor` (2 fils, file de 8, rejet → `BUSY`).
  - [ ] **Étape 4 :** verts. - [ ] **Étape 5 :** commit `Ajoute le service d'authentification`.

### Task 5: configuration, paquets et filtre de paquets

**Fichiers :** créer `auth/AuthConfig.java`, `auth/network/{AuthRequestPacket,AuthStatePacket,AuthPackets,AuthGate}.java`, `auth/AuthFeature.java` (partie
paquets et configuration) ; modifier `EriniumRoleplay.java` (une ligne : `AuthFeature.register(modBus);`), `core/network/Network.java` (commentaire : « auth 20 à 29 ») ;
test unitaire `AuthPacketTest` ; GameTest `dev/gametest/AuthGateGameTests.java`.

**Interfaces — consomme :** Tâche 4. **Produit :**
`AuthConfig.mode()` (`AUTO|ON|OFF`) ; `static boolean active(MinecraftServer)` (AUTO : `server instanceof DedicatedServer && !server.usesAuthentication()`) avec crochet
d'essai `static void forceForTests(Boolean)` ; paramètres de `Settings`, délai de connexion (300 s), pseudos réservés (liste de la configuration **plus** les noms de `ops.json`, lus par `server.getPlayerList().getOps()` ; fournis à
`AuthService` par `Supplier<Set<String>>`).
`AuthRequestPacket(Action action, char[] password, char[] second)` avec `enum Action {REGISTER, LOGIN, CHANGE}`, encodage borné (`writeUtf` ≤ 128 par champ) et
**`toString()` qui ne contient jamais les valeurs** ; `AuthStatePacket(String json)` (≤ 2 048 car.) ; identifiants 20 (client → serveur) et 21 (serveur → client).
`AuthGate extends ChannelInboundHandlerAdapter` : `static boolean allows(Packet<?>)`, installé sous le nom `erinium_auth_gate` avant `packet_handler`.
**Liste blanche** : `ServerboundKeepAlivePacket`, `ServerboundPongPacket`, `ServerboundAcceptTeleportationPacket`, `ServerboundClientInformationPacket`,
`ServerboundChatSessionUpdatePacket`, `ServerboundResourcePackPacket`, et `ServerboundCustomPayloadPacket` **seulement** si le canal est `erinium_roleplay:main` et le premier
octet du contenu (discriminateur) est compris entre 20 et 29. Tout le reste est libéré et jeté tant que la session n'est pas authentifiée.

- [ ] **Étape 1 : tests qui échouent.** `AuthPacketTest` : `toStringNeverContainsPassword` ; `roundTripKeepsFields` ; `rejectsOversizedFields`. `AuthGateGameTests` (joueur simulé, module forcé à `ON`,
  session gelée, paquets écrits dans le canal en mémoire) : `gateDropsMovementChatCommandInventoryVehicleAndCreativePackets` (au moins `ServerboundMovePlayerPacket.Pos`, `ServerboundChatPacket`,
  `ServerboundChatCommandPacket`, `ServerboundContainerClickPacket`, `ServerboundMoveVehiclePacket`, `ServerboundSetCreativeModeSlotPacket`, `ServerboundUseItemOnPacket`, `ServerboundPlayerCommandPacket`,
  `ServerboundCommandSuggestionPacket`) ; `gatePassesWhitelistedPackets` ; `gateDropsOtherModPacketsButPassesAuthIds` (discriminateur 2 jeté, 20 passe) ;
  `gateStopsDroppingOnceAuthenticated` ; `opWithLevel3IsStillGated` (joueur simulé de niveau 3, mêmes paquets jetés).
- [ ] **Étape 2 :** lancer `runGameTestServer` ; attendu : échec. - [ ] **Étape 3 :** implémenter ; enregistrer les paquets 20/21 (`consumerMainThread`, côté client par `DistExecutor` comme `ProtectionPackets`).
  - [ ] **Étape 4 :** verts ; vérifier que les 158 GameTests précédents le restent (module inactif). - [ ] **Étape 5 :** commit `Ajoute les paquets d'authentification et le filtre en liste blanche`.

### Task 6: gel complet d'une session non connectée

**Fichiers :** créer `auth/event/FrozenGuard.java` ; compléter `AuthFeature` (arrivée, départ, rappel d'état toutes les 100 ticks, délai de connexion) ; test GameTests
`dev/gametest/AuthFreezeGameTests.java`.

**Interfaces — consomme :** Tâches 4 et 5. **Produit :** `AuthFeature.begin(ServerPlayer)` : crée l'`AuthSession` sur le canal, installe `AuthGate`, envoie l'état de la page ; `AuthFeature.release(ServerPlayer)` : lève le gel
(`authenticated = true`, retire rien d'autre) ; `static boolean frozen(ServerPlayer)`. `FrozenGuard` annule, pour une session gelée : `BlockEvent.BreakEvent`, `BlockEvent.EntityPlaceEvent`, `PlayerInteractEvent` (toutes
variantes), `LivingAttackEvent` et `LivingHurtEvent` (en victime), `ServerChatEvent`, `CommandEvent`, `ItemTossEvent`, `EntityItemPickupEvent`, `PlayerContainerEvent.Open` (conteneur fermé). Le joueur gelé est
maintenu **sans état persistant** : position replacée si elle change, aucune écriture de mode de jeu ni d'invulnérabilité ; ne déclenche ni plaque de pression ni fil-piège (mécanisme au choix, validé par GameTest).

- [ ] **Étape 1 : tests qui échouent :** `frozenPlayerCannotBreakPlaceInteractOrAttack` ; `frozenPlayerCannotChatOrRunAnyCommandEvenAsOp` (niveau 3 : `/gamemode`, `/auth reset`, `/motdepasse`, `/op`) ;
  `frozenPlayerTakesNoDamage` (transitoire : `getPersistentData` et NBT sauvegardé ne contiennent ni `Invulnerable` ni changement de mode) ; `frozenPlayerDoesNotTriggerPressurePlate` ;
  `frozenPlayerDataIsNotSavedAndRealDataIsUntouched` (écrit des données, gèle, force une sauvegarde : fichier inchangé — dépend de la Tâche 7, marqué `@Disabled` jusqu'à elle puis activé) ;
  `releaseUnfreezesEverything` ; `timeoutKicksAfterConfiguredDelay` ; `stateReminderIsResentWhileFrozen`.
- [ ] **Étape 2 :** lancer ; échec. - [ ] **Étape 3 :** implémenter. - [ ] **Étape 4 :** verts (sauf le test marqué). - [ ] **Étape 5 :** commit `Gèle les sessions non connectées`.

### Task 7: mixins d'arrivée, de connexion et de sauvegarde

**Fichiers :** créer `mixin/auth/PlayerListAuthMixin.java`, `mixin/auth/PlayerDataStorageMixin.java` ; modifier `erinium_roleplay.mixins.json` (deux entrées) ; GameTests
`AuthLoginGameTests` ; activer le test marqué de la Tâche 6.

**Interfaces — consomme :** Tâches 2, 4, 6. **Produit :**
`PlayerListAuthMixin` sur `PlayerList` : `@Inject` en tête de `canPlayerLogin(SocketAddress, GameProfile)` (vérifier la signature dans les sources décompilées) qui renvoie un `Component` de refus pour :
pseudo invalide ; casse différente du compte existant ; pseudo d'un joueur **déjà authentifié** ; module bloqué n'est **pas** un refus de connexion (la page l'explique). Une session en place **non authentifiée**
n'est pas un obstacle (le remplacement du doublon par Minecraft la renvoie). `@Inject` en tête de `placeNewPlayer(Connection, ServerPlayer)` : si le module est actif, appelle `AuthFeature.begin`.
`PlayerDataStorageMixin` sur `PlayerDataStorage#save(Player)` : annule si `AuthFeature.frozen(player)`. Javadoc de tête de chaque classe : pourquoi un mixin (aucun événement avant le renvoi du joueur en
place ; aucun événement ne permet d'annuler une sauvegarde).

- [ ] **Étape 1 : tests qui échouent** (GameTests, module forcé `ON`, compte créé directement dans un magasin de test) : `loginRefusedWhenCaseDiffers` ; `loginRefusedForNameOfAuthenticatedPlayer` ;
  `unauthenticatedSquatterIsReplacedByRealOwner` (le squatteur gelé est renvoyé, le propriétaire entre) ; `invalidNameRefused` ; `newPlayerIsFrozenAtArrivalWhenModuleActive` et
  `newPlayerIsNotFrozenWhenModuleInactive` ; `savingFrozenPlayerWritesNothing` (activé).
- [ ] **Étape 2 :** lancer ; échec. - [ ] **Étape 3 :** implémenter ; reprendre le style de `RelogMountMixin`. - [ ] **Étape 4 :** verts + `runServer` (serveur dédié, `online-mode=false`) : démarrage « Done », 0 erreur Mixin
  (**preuve de chargement**, voir §7 d'ARCHITECTURE). - [ ] **Étape 5 :** commit `Ajoute les mixins de connexion et de sauvegarde`.

### Task 8: commandes du staff et `/motdepasse`

**Fichiers :** créer `auth/command/AuthCommand.java` ; compléter `AuthFeature` (`RegisterCommandsEvent`) ; test `AuthCommandGameTests`.

**Interfaces — consomme :** Tâches 4, 6. **Produit :** `/auth create <pseudo>`, `/auth reset <pseudo>` (mot de passe temporaire de 12 caractères `SecureRandom`, affiché au seul auteur : `sendSuccess(..., false)`, jamais journalisé,
session en cours du pseudo fermée), `/auth unlock <pseudo>`, exigeant « niveau 3 ou console » ; `/motdepasse` (joueur authentifié : envoie `AuthStatePacket` mode `change`). Chaque action est écrite au journal (auteur, pseudo, action ; jamais le mot de passe).

- [ ] **Étape 1 : tests qui échouent :** `createMakesAccountWithTemporaryPasswordShownOnlyToIssuer` ; `resetKeepsAccountAndKicksSession` ; `unlockClearsLock` ; `commandsRefusedBelowLevel3` ; `commandsRefusedForFrozenOp` ;
  `motdepasseRefusedWhenNotAuthenticated` ; `motdepasseSendsChangeMode` ; `auditLogLinesNeverContainPassword` (capture du journal).
- [ ] **Étape 2 à 5 :** échec, implémentation, verts, commit `Ajoute les commandes /auth et /motdepasse`.

### Task 9: page, textes et traductions

**Fichiers :** créer `auth/client/AuthPage.java`, `resources/assets/erinium_roleplay/html/auth/{index.html,auth.css,auth.js}` ; modifier `client/web/WebScreen.java` (méthode `protected boolean closable()`, Échap l'ignore si faux) ;
modifier `fr_fr.json` et `en_us.json` (clés `auth.*`, et correction de `key.erinium_roleplay.regions` qui est en français dans le fichier anglais) ; tests `LangParityTest`, `AuthPageTextTest`.

**Interfaces — consomme :** Tâche 5 (paquets). **Produit :** `AuthPage.accept(String json)` (ouvre la page si absente, la ferme sur `done`) ; l'état envoyé à la page contient `strings` : toutes les clés `auth.page.*` résolues par la langue du client
(`I18n.get`), que `auth.js` lit ; la page ne contient aucun texte en dur et affiche une mention « mot de passe oublié : demandez une réinitialisation au staff » (clé `auth.page.forgot`) ; champ mot de passe `type=password`, `autocomplete="new-password"`, bouton afficher/masquer ; aucune journalisation de la demande (`WebBridge` ne journalise pas : à vérifier).

- [ ] **Étape 1 : tests qui échouent :** `LangParityTest` (mêmes clés dans les deux fichiers ; aucune valeur vide ; aucune valeur identique entre langues pour les clés `auth.*` sauf liste blanche) ; `AuthPageTextTest` (`index.html`/`auth.js` ne contiennent aucune
  lettre accentuée ni mot français courant hors du dossier de langue ; chaque clé `auth.page.*` utilisée par `auth.js` existe dans les deux fichiers) ; test navigateur (comme `RegionPageTextTest`) : sans cefQuery, la page affiche les chaînes reçues.
- [ ] **Étape 2 :** lancer ; échec. - [ ] **Étape 3 :** implémenter (même charte visuelle que le Cadastre ; maquette dans `docs/maquettes/` à ajouter si Killian la veut). - [ ] **Étape 4 :** verts. - [ ] **Étape 5 :** commit `Ajoute la page de connexion et ses traductions`.

### Task 10: preuves en jeu, documentation, clôture

**Fichiers :** `dev/ProbeConfig.java` (`auth`), `dev/AuthFlow.java`, `build.gradle` (`clientAuth`), `tools/Banc-Fenetre.ps1` (valeur `auth`), `tools/Banc-Auth.ps1` (serveur dédié + deux clients de même pseudo), `ARCHITECTURE.md`
(§5 ids 20–29 ; §7 trois mixins ; nouvelle §13 « Connexion »), `tasks/todo.md`, `tasks/lessons.md`.

- [ ] **Étape 1 :** banc de la page (monde de test, module forcé `ON`, par le lanceur `-Sensible`) : la page s'ouvre au gel ; Échap sans effet ; inscription avec mot de passe tapé comme au clavier (accents, AltGr) ; joueur dégelé ; mauvais mot de passe ; trop d'essais → renvoi.
  Chaque vérification écrit `[auth] <nom> : true|false` ; captures lues par vous.
- [ ] **Étape 2 :** banc serveur dédié (`online-mode=false`) plus deux clients : doublon refusé, squatteur gelé remplacé, casse refusée ; 0 erreur Mixin ; sauvegarde du propriétaire intacte (octet pour octet) après la visite du squatteur.
- [ ] **Étape 3 :** passe complète : `build`, tests unitaires, 158 GameTests précédents plus les nouveaux, `runServer` deux démarrages, jar livré (0 classe cliente chargée côté serveur dédié hors `LanServerPinger`).
- [ ] **Étape 4 :** documentation et leçons ; ménage (images de banc, dossiers `run-*` produits) ; vidéo du parcours dans `C:\Users\killi\Videos\EriniumRoleplay\` ; commit `Documente la connexion par mot de passe`.
- [ ] **Étape 5 :** relecture finale par un relecteur neuf (modèle le plus capable) sur toute la branche ; corriger Critique et Important en une passe avec essais rouge puis vert.
