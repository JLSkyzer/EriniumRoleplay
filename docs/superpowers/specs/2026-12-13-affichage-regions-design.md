# Affichage des régions dans le monde (CUI) — conception

Date : 2026-12-13 · Statut : **à approuver par Killian** · Chantier 2 sur 3 (après les régions et les règles, avant
l'interface graphique en page MCEF).

## 1. Intention

Voir les régions de protection directement dans le monde : où elles commencent, où elles finissent, comment elles se
chevauchent et laquelle est prioritaire. Sur une ville entière, les commandes seules ne le montrent pas.

**Demande de Killian** : un affichage à la façon des mods CUI de WorldEdit, **uniquement pour les régions**. La
sélection en cours de WorldEdit n'est pas dessinée.

**Conséquence** : en créant une région à la hache de WorldEdit, on ne voit pas les deux coins avant `/rg define`.

## 2. Objectifs, hors périmètre, contre-objectifs

**Objectifs** : afficher les régions proches (cuboïdes et polygones) avec leur nom et leur priorité, à la demande.

**Hors périmètre** : sélection WorldEdit ; modification d'une région à la souris ; page de gestion (chantier 3) ;
`__global__`, qui n'a pas de forme.

**Contre-objectifs** : montrer à un joueur les régions des autres ; coûter quelque chose au serveur quand personne
n'affiche rien.

## 3. Contraintes

- Serveur autoritaire : le client ne reçoit que ce qu'il a le droit de voir.
- Un seul `SimpleChannel` pour le mod, dans `core/network/` (`ARCHITECTURE.md` §5) : ce sera le premier.
- Code de rendu et de touche sous `protection/client/`, jamais chargé sur un serveur dédié.
- Aucune donnée nouvelle sur le disque.

## 4. Approches

| | Principe | Sort |
|---|---|---|
| A | Sélection lue dans le message de WorldEdit, régions par un paquet à nous | La sélection sort du périmètre : il ne reste que le paquet |
| B | Tout par notre paquet | **Retenue**, réduite aux régions |
| C | Sélection seule, une région à la fois par `/rg select` | Ni noms, ni priorités, ni vue d'ensemble |

## 5. Ce qu'on voit et comment (propositions de Claude, à corriger)

- **Une touche** affiche et masque les régions : F7, modifiable dans les réglages. Éteint à la connexion.
- **Qui voit quoi** : le staff (opérateur de niveau 2) voit toutes les régions ; un joueur ne voit que celles dont il
  est propriétaire ou membre.
- **Portée** : les régions à moins de 128 blocs à l'horizontale, les 100 plus proches au plus.
- **Forme** : un cuboïde montre ses douze arêtes ; un polygone, ses contours bas et haut et ses arêtes verticales.
- **Ceinture** : une région de ville va souvent du fond du monde jusqu'au ciel, ses contours haut et bas sont alors
  hors de vue. Un contour est donc aussi tracé à la hauteur du joueur.
- **Étiquette** : nom et priorité, à hauteur des yeux pour la même raison.
- **Couleurs** : la ou les régions où l'on se trouve ressortent des autres. Les traits se voient à travers les murs.

## 6. Fonctionnement

1. La touche envoie « afficher » ou « masquer » au serveur.
2. Une fois par seconde, pour chaque joueur qui affiche, le serveur choisit les régions qu'il a le droit de voir et les
   envoie **si la liste a changé**. Cela couvre `/rg define`, la suppression, la priorité et les membres sans rien
   brancher sur les commandes.
3. Le client garde la dernière liste et la dessine à chaque image. Changement de monde ou déconnexion : liste vidée.

Le choix des régions (droits, distance, nombre) est une règle pure dans `protection/logic/`.

## 7. Preuves attendues

- Tests unitaires : droits, distance, plafond.
- GameTests : ce que le serveur envoie au staff, à un membre et à un étranger, et qu'il n'envoie rien quand
  l'affichage est éteint.
- Captures prises par moi dans un client de développement : cuboïde, polygone, région sur toute la hauteur.

## 8. Laissé à l'exécution

Format exact des paquets, épaisseur et teintes des traits, mise en page de l'étiquette.
