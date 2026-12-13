# Page de gestion des régions (cadastre) — conception

Date : 2026-12-13 · Statut : **maquette approuvée par Killian (2026-12-13)**, document à approuver ·
Chantier 3 sur 3 (après les régions et leur affichage) · Maquette : `docs/maquettes/2026-12-13-page-regions.html`

## 1. Intention

Gérer les régions depuis une page, là où la commande « ferait juste vieux et pas confortable » (Killian) : voir d'un
coup d'œil les régions de la ville, en choisir une, régler qui y a droit et ce qu'on peut y faire, sans retenir de
syntaxe. Les commandes `/rg` restent disponibles.

C'est aussi **la première vraie page MCEF du mod** : l'écran qui affiche une page et le pont entre la page et le jeu
serviront à toutes les suivantes.

## 2. Objectifs, hors périmètre, contre-objectifs

**Objectifs**
- Le staff liste, voit sur un plan, crée, modifie et supprime les régions, et règle leurs flags.
- Un propriétaire gère lui-même ses membres et quelques réglages de ses régions.
- La page se comporte comme la maquette.

**Hors périmètre** : sélection à la souris sur le plan (la forme vient de WorldEdit) ; terrain de la carte sur le plan ;
location ou vente de biens ; groupes et rangs (attend `erinium_rank_renewed`) ; `save`, `load`, migrations.

**Contre-objectifs** : donner à un joueur un droit qu'il n'a pas, même avec un client modifié ; permettre à un
propriétaire de s'enfermer dehors ; coûter quelque chose au serveur quand personne n'a la page ouverte.

## 3. Contraintes

- **Serveur autoritaire** : chaque action est revérifiée côté serveur (droit, existence de la région, valeur). La page
  ne décide de rien ; ce qu'elle cache est aussi refusé par le serveur.
- Réseau : `core/network/Network`, identifiants de la protection 0 à 19 (0 et 1 pris).
- `org.cef` et `client.web.mcef` ne sont référencés que sous `client/` et `mixin/client/` (`McefIsolationTest`).
- Aucune donnée nouvelle sur le disque : les régions restent en YAML.
- La page est embarquée dans le mod (`assets/erinium_roleplay/html/`, schéma `mod://`), sans rien charger du réseau.
- Lisible de la fenêtre par défaut (854×480) au plein écran.

## 4. Approches

### Comment la page parle au jeu

| | Principe | Prix | Sort |
|---|---|---|---|
| A | Pont officiel de java-cef (`CefMessageRouter` : la page appelle `window.cefQuery`, Java répond) | présent dans nos sources, **jamais essayé chez nous** | **Retenu** |
| B | La page interroge de fausses adresses `mod://` | rien à activer, mais le jeu ne peut rien pousser vers la page | écarté |
| C | Passer par les messages de console ou les changements d'adresse | marche partout, fragile | écarté |

A est à prouver en tout premier (une page d'essai qui fait un aller-retour en jeu) ; s'il ne marche pas avec nos
natifs, on revient en discuter avant d'aller plus loin.

### Comment le serveur modifie les régions

| | Principe | Prix | Sort |
|---|---|---|---|
| A | La page fabrique des commandes `/rg` que le serveur exécute | peu de code, mais erreurs en texte de chat, droits réservés aux opérateurs, guillemets à échapper | écarté |
| B | Un service serveur qui appelle le cœur de WorldGuard (mêmes lecteurs de valeurs que `/rg flag`) | plus de code, réponses structurées, droits contrôlés finement | **Retenu** |

Ces deux choix sont ceux de Claude (le « comment »).

## 5. La page

### 5.1 Ouvrir et fermer

Touche **F6** (modifiable), pour tout le monde. Échap ferme. Le serveur choisit ce qu'on voit selon les droits :
opérateur de niveau 2 → vue staff ; sinon vue propriétaire. Un joueur qui n'est propriétaire de rien voit une page qui
le dit. Le bouton « Voir comme » de la maquette n'existe pas en jeu : il servait à montrer les deux vues.

### 5.2 Vue staff (conforme à la maquette)

- **Liste** triée par priorité, recherche par nom de région ou de joueur, repère « ici ». Choix du monde (dimension).
- **Plan** vu du dessus : contours des cuboïdes et polygones, noms, position du joueur, zoom à la molette, déplacement,
  clic pour choisir. Jaune : la région choisie ; cyan : les autres (mêmes couleurs que F7).
- **Fiche, « Général »** : priorité, parente, forme, emprise, hauteur, « Remplacer la forme par ma sélection WorldEdit ».
- **Fiche, « Personnes »** : propriétaires et membres, ajout par pseudo, retrait.
- **Fiche, « Règles »** : les 101 flags qui agissent (les 2 sans effet en 1.20.1 sont absents), nom en français,
  identifiant WorldGuard au survol, rangés par thème, recherche, filtre « réglées ici », valeur héritée affichée.
- **Actions** : nouvelle région (depuis la sélection WorldEdit), suppression avec confirmation (les enfants restent,
  sans parente), « Voir en jeu » (ferme la page et allume F7 ; grisé au-delà des 128 blocs de F7), « M'y téléporter »
  (au point du flag `teleport` s'il existe, sinon à une place libre dans la région).
- **`__global__`**, absent de la maquette, ajouté en tête de liste : règles du monde entier, sans forme ni personnes.

Chaque flag a le contrôle de son type :

| Type | Contrôle |
|---|---|
| état, construction | Non réglé / Autorisé / Refusé, puis « pour qui » (par défaut : le groupe propre au flag) |
| booléen | Non réglé / Oui / Non |
| texte | champ de texte |
| nombre | champ numérique |
| ensemble | liste séparée par des virgules |
| choix (mode de jeu, météo) | liste déroulante |
| lieu | « Prendre ma position » / Retirer |

La valeur est lue par le lecteur du flag côté serveur, celui de `/rg flag` : mêmes refus, mêmes messages d'erreur
(en anglais, tels quels).

### 5.3 Vue propriétaire

Seules les régions dont le joueur est **propriétaire** (les membres n'ont pas la page : F7 leur montre déjà la région).
Comme dans WorldGuard, le propriétaire d'une région parente l'est aussi de ses enfants : qui possède un immeuble gère
ses appartements (proposition de Claude ; la protection leur donne déjà ces droits).

- Peut : ajouter et retirer des **membres** ; régler trois accès et deux messages.
- Ne peut pas : créer, supprimer, redéfinir, changer la priorité, la parente ou les propriétaires, se téléporter.

| Réglage | « Membres seulement » | « Tout le monde » |
|---|---|---|
| Qui peut entrer (`entry`) | refusé aux non-membres | autorisé |
| Portes et boutons (`use`) | refusé aux non-membres | autorisé |
| Coffres (`chest-access`) | refusé aux non-membres | autorisé |

Messages d'entrée et de sortie : 100 caractères au plus, codes de couleur et retours à la ligne retirés.

**Le staff garde le dernier mot** (proposition de Claude). Un accès est **verrouillé**, affiché en lecture seule au
propriétaire, dans deux cas :
- la valeur posée sur la région n'est aucune des deux formes du tableau (par exemple refusé **à tout le monde** : un
  scellé) ;
- « Tout le monde » lèverait un refus posé par une autre région au même endroit (parente, région recouvrante,
  `__global__`).

Les messages restent toujours modifiables. Rien de nouveau n'est écrit sur le disque : le verrou se déduit des valeurs.

**Deux écarts avec la maquette**, trouvés en lisant le code :
1. La maquette proposait « Non réglé / Autorisé / Refusé » aux propriétaires. Or `use` et `chest-access` refusés sans
   préciser « pour qui » s'appliquent **aussi au propriétaire**, qui ne pourrait plus ouvrir ses coffres. Deux choix
   clairs l'évitent. Tant que rien n'est réglé, la page affiche ce qui s'applique réellement.
2. La maquette montrait « M'y téléporter » aux propriétaires. Retiré (proposition de Claude) : sur un serveur roleplay,
   rentrer chez soi d'un clic de n'importe où contourne le jeu.

### 5.4 Fraîcheur et messages

Tant que la page est ouverte, le serveur renvoie l'état **quand il change**, au plus une fois par seconde (comme F7) :
deux personnes qui éditent en même temps voient le résultat l'une de l'autre. Chaque action répond par un message de
réussite ou par la raison du refus. Chaque modification faite par la page est écrite au journal du serveur (qui, quoi,
quelle région).

## 6. Découpage technique

- `client/web/` : l'écran générique qui affiche une page (souris, clavier, redimensionnement, Échap, natifs MCEF pas
  encore prêts) et le pont `cefQuery`. Le pont ne répond **qu'aux pages `mod://` du mod**.
- `protection/client/` : la touche F6 et le relais entre la page et le réseau, à travers une interface de
  `client/web/` sans type CEF.
- `protection/network/` : un paquet de demande (client → serveur) et un de réponse (serveur → client), contenu JSON
  borné ; un identifiant chacun.
- `protection/logic/` : droits et validation des demandes, règles pures, testées à part.
- `protection/` (serveur) : le service qui lit l'état et applique les actions par le cœur de WorldGuard.
- `assets/erinium_roleplay/html/regions/` : la page (HTML, CSS, JavaScript, sans bibliothèque).

L'envoi au client est borné ; si un monde a trop de régions pour tout envoyer, la page le dit au lieu de couper en
silence. Les joueurs ajoutés par pseudo doivent être connus du serveur (connectés récemment) : aucun appel à Mojang.

## 7. Preuves attendues

- Essai en jeu du pont, en premier.
- Tests unitaires : droits par rôle et par action, validation des demandes, choix propriétaire → flags.
- GameTests : un propriétaire ne peut ni modifier la région d'un autre, ni les champs réservés au staff, ni un accès
  verrouillé, même avec une demande forgée ; les actions du staff changent bien les régions.
- Captures de la page en jeu (staff, propriétaire, fenêtre 854×480), et **saisie au clavier AZERTY** dans les champs.

## 8. Laissé à l'exécution

Format exact du JSON, noms français et thèmes des flags (Killian corrige au vu), mise en page fine, taille maximale des
envois. La police de la maquette est celle de Windows ; sur macOS et Linux, la page prend la police du système.
