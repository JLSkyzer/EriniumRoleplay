# État du projet

Mis à jour : 2026-12-27

## Fait
- [x] Carte retenue : Colorado River v1.0 (conversion 1.7.10 → 1.20.1 déjà testée par Killian)
- [x] Socle du mod Forge 1.20.1 : build, mixins câblés (liste vide), client/serveur, GameTests, tests unitaires
- [x] `CLAUDE.md` et `ARCHITECTURE.md`
- [x] Socle validé sur serveur dédié (2026-12-12, `runServer`, -Xmx2G) : le mod charge (« initialisation commune terminee »),
  `Done (16.8s)`, espace de noms GameTest `erinium_roleplay` actif. Seul avertissement : refmap Mixin introuvable (attendu :
  aucun mixin, message ignorable en développement selon le log). Le `server.properties` manquant est normal au premier lancement.

## En cours : mission 1 — refaire l'API MCEF (GUI à 30 / 60 / 120 fps au choix du client)
Décision de Killian (2026-12-12) : tous les GUI du mod seront des GUI MCEF (exceptions possibles si trop pénibles) ;
launcher propre, seul accès, multiplateforme via GitHub CI (force Chromium) ; tests en jeu et serveur en autonomie.
**Précision de Killian (2026-12-12) : le launcher n'est PAS une prochaine étape — il vient dans les toutes dernières étapes du projet,
quand le mod existera. Ne pas le démarrer ni le proposer avant.**
Plan : `docs/superpowers/plans/2026-12-12-mcef-fps.md` ; registre d'exécution : `.superpowers/sdd/2026-12-12-mcef-fps/progress.md`.
Porte décidée par Killian : si le 60 n'est pas tenu, on continue en autonomie jusqu'à le mesurer (CEF plus récent en dernier recours).

- [x] Fork `JLSkyzer/erinium-java-cef` (branche `erinium/2.1.6`) : `setWindowlessFrameRate` / `getWindowlessFrameRate` en JNI
- [x] MCEF intégré dans `client/web/mcef/`, java-cef copié dans le source set `jcef`, `GuiFrameRate` (30/60, défaut 60)
- [x] Banc de cadence `tools\Lancer-Probe.ps1` (client sans monde, sous le verrou) : **premier run réel 2026-12-12 06:18, Windows amd64,
  jeu à ~1600 im/s : 30 demandé → 30,0 peintures/s ; 60 demandé → 60,0 ; retour à 30 → 30,0** (`probe.json`). Le 60 est atteint.
- [x] Défaut trouvé par le banc : une page ouverte sans appel explicite restait à 30 (29 peintures/s au film) → cadence posée à la
  première peinture. **À reconfirmer au prochain run du banc (en file).**
- [x] CI des natifs du fork : 6 plateformes vertes (Windows/Linux/macOS × amd64/arm64), Release `natifs-<commit>` avec 12 assets ;
  téléchargement et somme SHA-256 vérifiés pour Windows amd64. Seul Windows amd64 est vérifié en jeu.
- [x] Reconfirmé au 3e run (07:42) : création 60,0 ; 30 → 30,0 ; 60 → 60,0 ; 30 → 30,0 ; film `videos\mcef-cadence-30-contre-60.mp4` vérifié (page 30 et page 60 côte à côte)
- [x] `runServer` avec le mod (2026-12-12 08:03) : `Done (5.125s)`, aucune classe client chargée, aucune erreur ; seul avertissement : refmap Mixin absente (attendu en développement)
- [x] Étude du 120 (`docs/etudes/mcef-120fps.md`) : **tenable**. Composition GPU : plafond de 60 quelles que soient les demandes
  (3 tentatives bornées : 120→60,0 ; 60/120/240→60,0 avec options ; composition logicielle : 120→119,0 et 240→239,0 peintures/s,
  118,9 et 238,9 images distinctes/s). Coût : ≈ +1,5 cœur (petite page). Livré : `FPS_120`, pilotage externe, mode décidé au démarrage.
- [x] **Banc en mode 120** (`Lancer-Probe.ps1 -Cadence 120`, 2026-12-12 08:45, Windows amd64) : création 120,0 ; 60 → 60,0 ; 30 → 30,0 ;
  retour 120 → 120,0 (jeu 1 100 à 1 400 im/s, pilotage externe actif). Mode 60 inchangé : 60,0 / 30,0 / 60,0 / 30,0, film vérifié.
- [x] Relecture finale par un reviewer neuf (modèle le plus capable, lecture seule, 2ccede6..194efaa) : aucun critique, 4 importants
  corrigés dans une passe (installation des natifs : exception non contrôlée, hors ligne, installation interrompue, doc), tests rouges puis verts.
- [x] **Chemin joueur vérifié en jeu** (`Lancer-Probe.ps1 -Telecharger`, 2026-12-12 09:00, Windows amd64) : dossier `mcef-libraries` vide, natifs
  téléchargés depuis la Release `natifs-c4773259…` (somme, archive, extraction : 72 fichiers), puis banc 60,0 / 30,0 / 60,0 / 30,0. Les natifs locaux ont été remis ensuite.
- [ ] Finition de branche (le dépôt n'a pas de remote : rien à pousser, dire « non poussé »)

Limites connues : seul Windows amd64 a été exécuté en jeu (macOS, Linux, arm64 : CI vert, natifs non essayés) ; coût d'une page
plein écran à 120 non mesuré ; `--disable-web-security` hérité de MCEF toujours actif.

## À faire (rien n'est décidé : à définir avec Killian)
- [ ] Valider le client en jeu : `runClient` (log de chargement du mod)
- [x] Mettre la carte dans un monde de développement : **pas nécessaire pour l'instant** (Killian, 2026-12-16 : on développe, on ne construit pas ; mondes plats suffisent)
- [ ] Décider de l'intégration de WorldEdit (`sourcemodforintegration/`) et de la refonte de WorldGuard (`toreworkandaddtothemod/`), licences comprises
- [ ] Définir les premières fonctionnalités (voir `ARCHITECTURE.md` §4 pour le gabarit)
- [x] Dépôt distant : `github.com/JLSkyzer/EriniumRoleplay`, public (27/12)

## Affichage des régions (chantier 2)
Spec : `docs/superpowers/specs/2026-12-13-affichage-regions-design.md` (approuvée) ; plan :
`docs/superpowers/plans/2026-12-13-affichage-regions.md`.
- [x] Touche F7 : régions autorisées dessinées dans le monde, noms rangés à l'écran ; captures par `runClientRegions`
- [ ] Essai en jeu par Killian (F7)
- [x] Relecture finale et correctifs (2026-12-13) : brouillard coupé sur les traits, limite d'envoi et touche F7 prouvées ; 135/135

## Page de gestion des régions (chantier 3, « Cadastre », touche F6)
Spec : `docs/superpowers/specs/2026-12-13-page-regions-design.md` (maquette validée puis spec approuvée par Killian) ; plan :
`docs/superpowers/plans/2026-12-13-page-regions.md` ; registre : `.superpowers/sdd/2026-12-13-page-regions/progress.md`.
- [x] Règles de droits et de validation, catalogue des flags
- [x] Pont page ↔ jeu, état, actions, réseau, page et touche F6 (2026-12-15) : 158/158 GameTests, banc en jeu 13/13,
  serveur Forge de production démarré deux fois sans erreur ni classe cliente du mod ; vidéo remise à Killian
- [x] Relecture finale et correctifs ; mineurs différés : voir les lignes `minor (deferred)` du registre
- [x] Décidé par Killian le 2026-12-15 : un propriétaire peut refermer aux seuls membres une entrée que le staff avait ouverte à tous (comportement conservé).
- [ ] Killian : ouvrir la page (F6), taper avec son clavier (AltGr, accents), relire les noms des règles

## Protection des zones (WorldGuard pour Forge) — partie 1 faite
Design approuvé par Killian (2026-12-12) : `docs/superpowers/specs/2026-12-12-protection-regions-design.md`.
Plan de la partie 1 (socle + construction, interaction, explosions, combat) :
`docs/superpowers/plans/2026-12-12-protection-regions-socle.md`. Partie 2 (environnement, entrées/sorties) : faite.

- [x] Partie 1 (2026-12-12) : stockage des régions, `/rg`, construction et interaction, explosions, combat, entités, objets,
  pistons ; 34 flags appliqués sur 103, les autres signalés par `/rg flag` (`docs/protection-flags.md`). Preuve : tests
  unitaires et GameTests. Registre d'exécution : `.superpowers/sdd/2026-12-12-protection-regions-socle/progress.md`.
- [x] Partie 2 : environnement (feu, fluides, neige, glace, cultures, monstres), entrées et sorties, météo, chat.
  Plan `docs/superpowers/plans/2026-12-12-protection-regions-partie-2.md`, registre
  `.superpowers/sdd/2026-12-12-protection-regions-partie-2/progress.md`. Tâches 1 à 10 commitées, 122 GameTests
  réussis, puis relecture finale et une passe de correctifs : 128/128 GameTests, 88 tests unitaires (2026-12-13).
  Mineurs différés : voir les lignes `minor (deferred)` du registre.
- [ ] À trancher avec Killian avant distribution : licences (WorldGuard LGPL-3 repris, WorldEdit GPL-3 requis).
- [x] Essai en jeu par Killian : pas demandé (2026-12-13), les essais automatiques lui suffisent.

## Connexion par mot de passe (chantier 4, premier du parcours connexion → personnage → skin → identité)
Serveur en mode crack : le pseudo seul ne prouve rien. Conception : `docs/superpowers/specs/2026-12-16-connexion-mot-de-passe-design.md`
(relue par un relecteur de sécurité indépendant, 12 points traités ; **à approuver par Killian**).
- [x] Conception approuvée par Killian, plan `docs/superpowers/plans/2026-12-16-connexion-mot-de-passe.md`, 10 tâches exécutées et commitées (non poussées : aucun remote)
- [x] Preuves : tests unitaires, GameTests, `runClientAuth` (vrai client, vraie page) ; voir `ARCHITECTURE.md` §13
- [ ] Killian : essayer sur un vrai serveur en mode hors ligne (créer un compte avec `/auth create`, se connecter, `/motdepasse`)
- [x] Chantier **langues** (fr + en) de tout le projet. Règle de Killian (2026-12-16) : plus aucun texte en brut, uniquement des clés de traduction (Java, pages HTML/JS, catalogue des règles, messages repris de WorldGuard, commandes), avec des tests qui échouent si un texte brut réapparaît ou si une clé manque dans une langue
  - Conception : `docs/superpowers/specs/2026-12-17-langues-design.md` ; plan en 7 tâches : `docs/superpowers/plans/2026-12-17-langues.md`
  - [x] Tâche 1 : la page Cadastre ne contient plus aucun texte (`81a380f`)
  - [x] Tâche 2 : ses réponses sont des clés (`7e1dfbc`) — unitaires verts, GameTests 195/195 (17/12)
  - Arrêté le 17/12 à la demande de Killian, repris le 23/12.
  - [x] Tâches 3 à 6 : refus, avis, affichage des régions, voie de traduction, `/rg`, reste de WorldGuard (`5a1fe0f`, `61611ee`, `891fb43`, `d45332c`)
  - [x] Tâche 7 : banc en jeu `runClientLangues` en français puis en anglais, `ARCHITECTURE.md` §14 (24/12)
  - [x] Relecture finale : un important corrigé (couleur d'un refus personnalisé) ; « voir en jeu » corrigé au passage ; unitaires 240/240, GameTests 203/203
  - Décidé par Killian le 24/12 : les restes d'anglais (erreurs rares, `/wg`, journaux au chat) restent ainsi ; ce qu'il ne voulait pas, c'est du français en dur
  - [ ] Mineurs différés : clés composées à l'exécution et nombre de `%s` non couverts par un essai ; « tout le monde » → « le monde entier » ; apostrophes droites
  - `/wg` n'est pas branchée en jeu : elle reste en anglais (un GameTest échoue si on la branche)
- [ ] Suite demandée par Killian (2026-12-16) : reconnexion automatique par adresse IP dans un délai fixé, à concevoir après le chantier (risque : adresse partagée ; voir la section « Suite demandée » de la conception)

## Personnage et carte d'identité (chantier 5)
Spec : `docs/superpowers/specs/2026-12-24-personnage-design.md` (conception déléguée par Killian) ; plan :
`docs/superpowers/plans/2026-12-24-personnage.md` ; voir `ARCHITECTURE.md` §15.
- [x] Pack refait et validé par Killian (24/12) : 49 pièces dans `sourceapparence/pack-v2/` (non versionné), converti par `tools/Convertir-Apparence.py`
- [x] Peau et visage repeints en 2048 (24/12, après son retour « flou et pixelisé ») : `sourceapparence/pack-v3/` ; Killian : regarder la vidéo
- [x] Cheveux, barbes et moustaches repeints en 2048 (25/12) : `sourceapparence/pack-v4/` ; Killian : regarder la vidéo
- [x] Traits fins autour de certaines têtes et sur les sous-vêtements : seconde couche vide du skin, masquée (25/12)
- [x] Création (apparence, identité), skin composé, cheveux en volume, carte d'identité, `/adminskin`, `/wipe`, `/personnage`
- [x] Relecture finale : 7 importants corrigés (essais rouges puis verts) ; unitaires et GameTests 220/220
- [ ] Killian : regarder la vidéo et essayer en jeu
- [ ] À décider : une retouche ouverte par `/adminskin` est perdue si le joueur se déconnecte avant d'enregistrer
- [ ] Mineurs différés : noms sosies en alphabet cyrillique acceptés ; aucune limite de cadence sur les demandes de la page
- [ ] Faiblesses du pack : carrures différentes par la peinture seulement ; chignon bas, lattes « sur l'épaule », bouclé court et afro
  peu réussis ; cheveux longs et barbe traversent les épaules quand la tête tourne (non essayé) ; bras fins et casques non essayés
- [ ] Pas de vêtements (Killian a retiré l'ancien pack) : les personnages sont en sous-vêtements
- [x] Permissions par `erinium_rank_renewed` (25/12, facultatif, `ARCHITECTURE.md` §16) : avec et sans le mod, GameTests 226/226
- [x] Essai à deux vrais joueurs (25/12, `tools/Banc-Duo.ps1`) : les trois verdicts PASS (mot de passe, création, apparences vues de l'autre,
  carte montrée dans les deux sens, `/adminskin` refusé puis ouvert par un rang puis retiré, reconnexion)
- [x] Blocage à la connexion expliqué et corrigé (25/12) : défaut de Minecraft 1.20.1, la lecture coupée depuis un fil et rétablie
  depuis un autre se croisent (`autoRead=true`, `interestOps=0`, relevé sur un vrai client) ; `network.ConnectionReadMixin`
- [ ] Peau par défaut visible environ 1,5 s chez l'autre pendant la composition de la peau (machine chargée)
- [ ] À signaler à Killian : `/rank perm set` refuse `*` (argument en un seul mot), `worldguard.*` ne se saisit pas (lu dans son code, non essayé)

## Vêtements (chantier 6, demandé le 25/12)
Pack validé par Killian le 26/12. Conception : `docs/superpowers/specs/2026-12-26-vetements-design.md`.
- [x] A. Ressources : `tools/Convertir-Vetements.py`, catalogue, icônes, langues (26/12)
- [x] B. Serveur : règles, capacité, menu, commandes, réseau (26/12, `ARCHITECTURE.md` §17 ; GameTests 242/242) ;
  l'écran, le bouton et la touche qui l'ouvrent sont en C
- [x] C. Client : skin, volumes, jupes, cheveux, icônes, écran
  - [x] Affichage (26/12, conception §4) : calques, teinte, volumes, jupes, première personne, cheveux, textures nettes ou
    réduites, armure, portraits ; banc `tools\Banc-Fenetre.ps1 -Banc clothing` (captures, verdict `run-clothing/clothing.json`)
  - [x] Écran de la garde-robe, bouton d'inventaire, touche V, icônes d'objet, quatre onglets créatifs (26/12) ; banc
    étendu (ouverture, habillage, refus, 320 × 240, créatif, objet en main et au sol) : PASS, captures regardées
  - [ ] Non essayé : deux vrais clients (tenue vue de l'autre) ; arc, nage, élytres, sommeil avec des volumes
- [x] D. Inventaire et position par personnage (26/12) ; non essayé avec un vrai client
- [x] E. Reconnexion automatique par adresse (26/12, `ARCHITECTURE.md` §13 ; GameTests 248/248 ; banc
  `tools\Banc-Reconnexion.ps1`, serveur dédié et vrai client : PASS)
  - [ ] Killian : derrière quoi tournera le serveur ? Proxy ou tunnel sans adresse réelle : `rememberAddressHours = 0`
  - [x] Décidé par Killian le 26/12 : les comptes du staff (opérateurs) sont reconnus par leur adresse comme les autres,
    pas de différence (rien à changer dans le code)
  - [ ] Non essayé : deux machines distinctes par Internet, proxy ou tunnel réel
- [x] F. Banc filmé, relecture, vidéo (26/12 : `tools\Banc-Fenetre.ps1 -Banc film`, puis
  `vetements-garde-robe-2026-12-26.mp4` dans les vidéos de Killian)
  - [ ] Killian : regarder la vidéo et essayer en jeu

## Pages web dans un mod à part, `erinium_mcef` (chantier 7, demandé le 26/12)
MCEF modifié est sorti dans son propre mod pour servir aux autres mods de Killian ; la copie embarquée ici est retirée
(`ARCHITECTURE.md` §11). Le joueur installe `erinium_mcef` à côté du mod ; le serveur dédié n'en a pas besoin.
- [x] Dépendance prise dans la vraie Release `v1.0.0` (dépôt `ivy`, empreinte égale à celle de la Release)
- [x] `build` (313 essais unitaires), GameTests 248/248
- [x] Serveur dédié de développement démarré sans la bibliothèque (`runServer -PsansMcef`, 27/12)
- [x] Vrai client : bancs `page`, `auth`, `personnage`, `langues`, `clothing` et cadence 120, captures regardées (27/12)
- [x] Message d'attente : la bibliothèque 1.1.0 laisse le mod choisir le texte ; le joueur retenu lit de nouveau
  qu'Échap quitte le serveur (banc `auth` 11/11 le 27/12)
- [x] Jeu installé hors développement (27/12, `tools\Banc-Installe.ps1`) : client Forge de production 47.4.29 avec les
  jars dans `mods`, serveur dédié de production sans la bibliothèque ; page de mot de passe et création de personnage
  affichées (captures du jeu regardées), aucune erreur de mixin ni de remappage, aucun plantage
  - [ ] Serveur de production en 47.4.29 : essayé avec un serveur **47.4.23** (le seul installé sur le disque) ;
    l'installeur 47.4.29 reste à télécharger (accord nécessaire)
  - [ ] Non essayé : téléchargement de Chromium au premier lancement (natifs copiés du disque ; `-TelechargerNatifs`),
    saisie dans les pages, fenêtre vue sur un vrai écran

## Nuit du 27/12 : choix faits en autonomie, à relire
- **Licence** : code en GPL-3.0-or-later (le mod se lie à WorldEdit, GPL-3) ; textures, coiffures et vêtements « tous
  droits réservés ». Une licence libre accordée ne se reprend pas : élargir plus tard reste possible.
- **Historique** : adresse personnelle remplacée par l'adresse GitHub « noreply » avant la première publication
  (ancienne branche gardée localement dans `refs/backup/avant-noreply`, à ne jamais pousser).
- **Reconnexion par adresse** : les adresses de réseau privé sont ignorées, sauf `rememberPrivateAddresses = true`.
  Derrière un proxy ou un tunnel qui montre la même adresse publique à tous : mettre `rememberAddressHours = 0`.
- **Skyzer Beyond** a reçu le feu vert pour `erinium_mcef` 1.1.0 ; la session doit prévenir de ce qu'elle y modifie.
- `erinium_mcef` **1.1.1** publié le 27/12 : le miroir de MCEF officiel resté dans un pack est ignoré (trouvé par Skyzer Beyond). Le mod l'exige (`[1.1.1,2)`).
- Mineur différé : un champ `outfit` mal formé sur une carte d'identité n'est pas contrôlé (`IdentityCardItem`).

