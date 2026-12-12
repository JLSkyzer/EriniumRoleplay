# Mission 1 — Refonte de l'API MCEF : cadence des GUI choisie par le joueur

Date : 2026-12-12 · Statut : **soumis à Killian pour approbation (relu par un constructeur indépendant)** · Auteur : Claude (cadrage avec Killian)

## 1. Intention

Tous les GUI du mod seront des pages web rendues par Chromium via MCEF (exceptions possibles si un GUI est trop pénible en web).
Aujourd'hui MCEF 2.1.6 plafonne ces pages à **30 images par seconde**. Killian veut que **le joueur choisisse sa cadence**.
Ce qui compte pour lui : la **fluidité des animations et du défilement**. « Si le plafond possible est 60, c'est déjà très bien. »
Le 120 est donc un **bonus à tenter**, pas une exigence.

## 2. Ce qui a été constaté (lecture du code, pas d'essai en jeu)

- Le plafond de 30 est la valeur **par défaut de CEF** en rendu hors écran (`windowless_frame_rate`). Le code Java de MCEF ne règle
  aucune cadence (recherche `frame_rate|fps|windowless` : seule occurrence `windowless_rendering_enabled`).
- java-cef (fork CinemaMod, commit `a78e832f9f13c2c688caea3d04d8b84fcd238d94`, CEF 116.0.27 / Chromium 116.0.5845.190) n'expose **aucune**
  méthode Java ni native pour `SetWindowlessFrameRate`, `SendExternalBeginFrame` ou `external_begin_frame_enabled`.
- Maximum documenté de `windowless_frame_rate` : **60** (minimum 1, défaut 30). Le 120 passerait par un pilotage image par image depuis
  le jeu (`SendExternalBeginFrame`), **non vérifié** sur CEF 116 (les en-têtes CEF ne sont pas dans le dépôt, ils arrivent au configure).
- MCEF n'avance la boucle de messages de Chromium qu'**une fois par image du jeu** (`CefRenderUpdateMixin` → `N_DoMessageLoopWork`
  au début de `GameRenderer.render`). Conséquence : la cadence effective de la page est **au plus celle du jeu** (≈ min(réglage, fps du jeu)).
- **Correction (relecture du code, 2026-12-12)** : `MCEFBrowser.onPaint` ne recopie l'image entière (`glTexImage2D`) qu'au redimensionnement ;
  sinon il n'envoie que les **zones modifiées** (`glTexSubImage2D`, `dirtyRects`). L'optimisation de l'envoi à la texture existe donc déjà ;
  on ne la retouche que si la mesure à 60 montre un coût.
- Ajouter une méthode native à java-cef suit un patron simple (lu dans `CefBrowser_N.cpp`) : déclaration dans `CefBrowser_N.java`
  (`private final native void N_…`), implémentation `Java_org_cef_browser_CefBrowser_1N_N_1…` avec `JNI_GET_BROWSER_OR_RETURN`,
  prototype dans `CefBrowser_N.h` (fichier « généré » mais édité à la main), et ajout éventuel à l'interface `CefBrowser`.
- Le workflow CI de java-cef (`.github/workflows/build-jcef.yml`) compile linux/windows/macos × amd64/arm64 par CMake + Ninja, mais **publie
  vers un bucket S3 privé** (secrets) et non en artefacts GitHub : un fork doit avoir **son propre workflow de publication**.
- Poste de Killian : Visual Studio Build Tools (MSVC 14.51, SDK 10.0.26100), CMake et Ninja livrés avec Build Tools sont présents ;
  **Python 3.14.7 présent** (`C:\Users\killi\AppData\Local\Python\bin\python.exe`, dans le PATH ; le Bash de l'outil tombe d'abord sur le raccourci
  du Store, d'où une première erreur d'inventaire corrigée), Ant absent. `gh` est connecté (compte `JLSkyzer`). Le projet n'a aucun remote.

## 3. Objectifs, non-objectifs, anti-objectifs

**Objectifs**
1. Le joueur choisit **30 ou 60** fps pour les GUI (réglage persistant, **changement à chaud** sans fermer les pages).
2. Un **compteur de peintures par seconde** par navigateur, utilisable par les tests automatiques.
3. Une **étude bornée du 120** : on tente le pilotage externe ; si le résultat n'est pas tenable, on documente pourquoi et le menu reste 30/60.
4. Les natifs recompilés sont produits par une **CI GitHub** (Windows, Linux, macOS) et récupérables par le futur launcher.
5. Des **essais en jeu autonomes** (sans Killian) qui prouvent la cadence réellement obtenue.

**Non-objectifs (missions suivantes)** : le launcher ; la reprise du kit de GUI de Skyzer Beyond (`WebView`, `McefHooks`, `kit.js`, etc.) ;
les pages GUI du mod ; la contribution en amont (CinemaMod).

**Anti-objectifs** : un fork natif difficile à remettre à jour ; une régression d'entrée clavier/souris ou de rendu ; des pages à 60 qui
font chuter les fps du jeu ; annoncer 120 sans l'avoir mesuré.

## 4. Contraintes

Forge 47.4.29 / Minecraft 1.20.1 / Java 17. MCEF est **LGPL-2.1** (la partie modifiée reste LGPL, sources publiées) ; java-cef et CEF sont BSD.
Mixins uniquement quand nécessaire (celui de MCEF existe déjà). `gradle.properties` en ASCII. Serveur autoritaire : tout ceci est **client**.
Toute modification de `toreworkandaddtothemod/` demande l'accord de Killian (ce sont ses matériaux) : le travail se fait dans des copies.

## 5. Approches considérées

- **A. Fixer la cadence de Chromium (30/60)** + étude du 120 à part. Un fork java-cef avec une méthode native ajoutée. Gain certain. **Choisie par Killian.**
- **B. Piloter chaque image depuis le jeu (30/60/120)**. Seule voie vers 120 et cadence plus régulière, mais plus de natif, support non confirmé
  sur CEF 116. Écartée comme base ; reprise **uniquement** pour l'étude du 120.
- **C. Ne rien toucher au natif.** Impossible : la page ne produit que 30 images/s, rien côté Java ne peut en inventer.

## 6. Conception retenue (A)

1. **Fork natif** : `setWindowlessFrameRate(int)` et `getWindowlessFrameRate()` ajoutées à `CefBrowser` / `CefBrowser_N` (+ `.cpp`, `.h`).
   Valeur initiale fixée aussi à la création du navigateur pour éviter les premières images à 30.
2. **Fork MCEF** : `MCEFSettings` gagne `gui-frame-rate` (30 ou 60 ; défaut 60 — **choix de Claude**, 30 reste disponible pour les petites configs),
   écrit dans `config/mcef/mcef.properties` ; `MCEF.setGuiFrameRate(int)` applique à tous les navigateurs vivants et aux futurs ; le jeu ne peut
   pas descendre sous 1 ni dépasser le maximum validé.
3. **Mesure** : chaque `MCEFBrowser` compte ses peintures ; moyenne glissante sur 1 s exposée par une méthode publique et par le journal de debug.
4. **Chemin d'envoi à la texture** : on ne l'optimise (zones modifiées seulement, `glTexSubImage2D`) que **si la mesure montre un coût** à 60.
5. **Étude du 120** : activer `external_begin_frame_enabled`, envoyer `SendExternalBeginFrame` depuis le rendu du jeu à 120 Hz, mesurer.
   **Critère de succès** : ≥ 110 peintures/s soutenues pendant 30 s sur une page d'animation, sans corruption d'image ni régression d'entrée.
   Sinon : conclusion documentée, pas de 120 dans le menu.
6. **Distribution** : workflow CI propre au fork, produisant par plateforme `*.tar.gz` + `.sha256` en **assets de Release GitHub** ; MCEF pointe
   dessus (ou le launcher installe les natifs et MCEF tourne en `skip-download=true`, voir notes BDC « MCEF et navigateur »).

## 7. Plan de travail (ordre)

0. **Essai jetable (Windows seulement, local)** : compiler le natif avec la méthode ajoutée via CMake/Ninja de Build Tools, brancher sur une copie de MCEF,
   mesurer les peintures/s à 30 puis 60 (puis pilotage externe pour le 120). Les chiffres confirment ou infirment A. Rien de ceci n'est conservé tel quel.
1. Mettre en place les dépôts (fork java-cef, fork MCEF) et la CI de publication.
2. Écrire l'API Java (réglage, application à chaud, compteur) avec tests unitaires.
3. Écrire l'essai autonome en jeu (page d'animation + mesure + `termine.json`).
4. Étude du 120, décision documentée.
5. Mettre à jour `ARCHITECTURE.md` (couche web/MCEF) et `CLAUDE.md`.

## 8. Vérification

- Tests unitaires : persistance du réglage, bornes, application à plusieurs navigateurs.
- **Essai en jeu autonome**, sous le verrou de lancement (cf. `CLAUDE.md` global §11) : client de développement dans un dossier `run-*` séparé,
  ouverture d'une page de test avec `requestAnimationFrame`, mesure à 30 puis 60 puis retour, assertion à ≥ 90 % de la cible, résultat dans un fichier JSON lu par l'agent.
  Il faut que le jeu lui-même tienne au moins la cadence cible (on mesure donc aussi les fps du jeu, vsync/plafond maîtrisés).
- Ce qui ne sera **pas** vérifié dans cette mission tant que Killian n'a pas de machine/CI : macOS (compilation seulement par la CI, pas d'essai en jeu).

## 9. Risques

Le 120 peut être impossible avec Chromium 116. La cadence réelle dépend du fps du jeu (§2). Les natifs dépendent du miroir
`mcef-download.cinemamod.com` pour télécharger la distribution CEF à la configuration (à copier chez nous si on veut être indépendant).
CMake de java-cef exige un Python (présent sur le poste). Un fork qui pousse sur `master` déclenche le workflow
d'origine, qui échoue sans les secrets S3 : on le remplace.

## 10. Questions tranchées par Killian (2026-12-12)

- **Dépôt GitHub** : **public, sur le compte `JLSkyzer`**. Créé : `https://github.com/JLSkyzer/erinium-java-cef` (fork de `CinemaMod/java-cef`),
  cloné dans `D:\Mods Minecraft\erinium-java-cef`, branche de travail `erinium/2.1.6` posée sur le commit `a78e832` (celui de MCEF 2.1.6 ;
  la branche `master` du dépôt a avancé depuis).
- **Python** : aucune installation nécessaire (voir §2) ; Killian avait raison de s'en étonner.

## 11. Laissé au constructeur

Nom exact des classes et méthodes ajoutées, forme du compteur, mise en page de la page d'essai, découpage des commits.

## 12. Décisions prises par Claude (à relire)

Issues de la relecture par un constructeur indépendant ; Killian peut les changer.

1. **Si l'essai jetable infirme A** (modifié par Killian le 2026-12-12, après l'approbation) : **on ne s'arrête pas** et on ne l'attend pas.
   Claude travaille en autonomie, hypothèse mesurée après hypothèse mesurée (coût de l'envoi à la texture §6.4, cadence réelle de
   la boucle de messages CEF, option externe de rendu, versions de CEF, B/C du §5), jusqu'à obtenir **60 images par seconde mesurées**.
   Garde-fous : chaque tentative est consignée avec ses chiffres (`docs/etudes/`) et le plan ne change pas de cible.
   **Killian autorise d'avance (2026-12-12) d'explorer une version plus récente de CEF, en dernier recours**, si la cause mesurée est
   la version 116 : après l'épuisement des pistes sur CEF 116 (coût d'envoi, boucle de messages, rendu externe), et seulement si
   une version plus récente permet réellement le 60. Cette autorisation couvre l'exploration (recompiler le fork, mesurer) ; elle
   ne couvre pas de publier sur autre chose que le dépôt public `JLSkyzer/erinium-java-cef`, ni de toucher aux autres projets.
   Tout autre choix irréversible ou hors du dépôt reste posé à Killian au réveil.
2. **Où vit le code** : les sources MCEF sont **intégrées au mod EriniumRoleplay** (dossier de Killian nommé « toreworkandaddtothemod »), dans un
   paquet dédié du côté client, **sans mod MCEF séparé** : un seul mod, le launcher contrôle ce qui est installé, pas de conflit de `modid`.
   Seul **java-cef** (jar + natifs) reste un fork séparé, publié par sa CI. Le build `common/fabric/neoforge` d'origine est abandonné : on ne garde
   que la branche Forge. La page d'essai, le compteur et l'essai autonome sont dans EriniumRoleplay (source set de développement, jamais dans le jar).
   *À vérifier par le constructeur dès l'étape 0* : d'où MCEF obtient les classes `org.cef.*` (jar téléchargé ? embarqué ?) pour câbler la dépendance.
3. **« Le joueur choisit »** dans cette mission = **le fichier de configuration et l'API** (`MCEF.setGuiFrameRate`) ; **pas d'écran de réglages** ici,
   il viendra avec les pages GUI (mission suivante). Les essais utilisent l'API directement.
4. **Périmètre de la CI** : on garde la matrice d'origine (Windows, Linux, macOS × amd64/arm64) car elle existe ; **seul Windows amd64 est vérifié en
   jeu** dans cette mission, les autres doivent simplement compiler. On **dépend pour l'instant du miroir** `mcef-download.cinemamod.com` pour la
   distribution CEF ; la copier chez nous est une tâche du launcher.
5. **Borne de l'étude du 120** : au plus **trois tentatives** distinctes de pilotage externe, pas de changement de version de CEF dans cette mission
   (ça reviendrait à un nouveau fork natif). Au-delà, conclusion « non tenable » documentée.
