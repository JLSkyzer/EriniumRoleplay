# Personnage : création, apparence, carte d'identité — conception

Statut : Killian a délégué la conception le 2026-12-24 (« je te laisse me cook un truc exceptionnel », résultat attendu
en vidéo) après avoir validé le style du pack (`sourceapparence/essai-v2`). Les points marqués **(choix)** sont les miens
et se revoient sur demande.

## But

Un joueur qui arrive fabrique son personnage (apparence puis identité), reçoit sa carte d'identité, et les autres le
voient en jeu tel qu'il s'est fait : peau, visage, cheveux et barbe en volume.

## Parcours (décidé par Killian le 2026-12-16)

mot de passe → emplacement de personnage (1 par défaut, le staff en donne plus) → apparence → identité → carte.

- Aucun personnage : la création s'ouvre, le joueur est immobile et intouchable jusqu'à la fin.
- Un seul emplacement et un personnage : il joue directement.
- Plusieurs emplacements : il choisit son personnage (ou en crée un) à l'arrivée.
- **(choix)** Les emplacements partagent pour l'instant inventaire et position : la séparation est un chantier à part.
- L'apparence de naissance est définitive. `/adminskin <joueur>` (staff) rouvre au joueur l'éditeur complet.
- `/wipe <joueur>` (staff) efface ses personnages ; il recommence comme un nouveau. **(choix)** fait dès maintenant,
  il sert aussi à rejouer la création.
- `/personnage emplacements <joueur> <n>`, `/personnage carte <joueur>` (refait une carte perdue). **(choix)** Droits :
  opérateur de niveau 2, en attendant `erinium_rank_renewed`.
- `/skin` n'est pas fait : rien n'est encore modifiable par le joueur (blessures, tatouages viendront avec leur métier).

## Éditeur

Page MCEF transparente sur un « studio » dessiné par le jeu : le personnage affiché est rendu par Minecraft lui-même,
donc exactement ce que les autres verront. Glisser pour le tourner ; la vue se rapproche du visage selon l'onglet.

Onglets : Corps (sexe, carrure, peau) · Visage (yeux, couleur, nez, bouche, sourcils) · Coiffure (coupe, couleur,
grisonnement, mèches) · Pilosité (barbe, moustache) · Détails (rousseurs, grains de beauté, cernes, rides, barbe
naissante, sous-vêtements) · Identité. Un bouton « Au hasard » propose un personnage complet. Les couleurs se prennent
dans des palettes **(choix)** : pas de teinte libre, pour rester crédible.

## Identité

Prénom, nom, date de naissance, lieu de naissance, taille. **(choix)** 18 à 90 ans (personnages adultes seulement) ;
2 à 24 lettres par nom (accents, espace, trait d'union, apostrophe) ; prénom + nom unique sur le serveur (sans tenir
compte de la casse ni des accents) ; taille 140 à 210 cm, sans effet sur le modèle.

## Carte d'identité

Objet remis à la création : photo (le personnage rendu par le jeu), identité, numéro. Clic droit : la regarder.
Clic droit sur un joueur à moins de 5 blocs : la lui montrer. La carte garde l'identité et l'apparence du jour de sa
délivrance. **(choix)** Le pseudo Minecraft n'y figure pas, et les noms au-dessus des têtes restent inchangés.

## Technique

- Fonctionnalité `character/` ; paquets 30 à 39. Serveur autoritaire : toute valeur est revalidée contre le catalogue.
- Données : `SavedData` `erinium_roleplay_characters` du monde principal, avec numéro de version.
- Le serveur envoie à chaque client l'apparence des joueurs connectés (quelques centaines d'octets). Le client compose le
  skin 512 × 512 à partir des calques du mod (teinte « rampe-v2 » du pack), en tâche de fond, avec mipmaps ; un mixin sur
  `PlayerInfo` (aucun événement Forge) le fait porter au joueur. Une couche de rendu dessine les cuboïdes des cheveux et
  de la barbe sur la tête ; un casque d'armure masque les cheveux.
- Ressources : `assets/erinium_roleplay/appearance/`, produites par `tools/Convertir-Apparence.py` depuis le pack
  (`sourceapparence/`, non versionné) ; les originaux de Killian ne sont jamais modifiés. **(choix)** Les ressources
  produites sont versionnées et vont dans le jar (le launcher est le seul canal de distribution).
- Gel du joueur : ce que `auth/` faisait pour lui seul monte dans `core/hold` ; `auth/` annonce par un événement de
  `core` qu'un joueur est prêt, et `character/` l'écoute. Les deux fonctionnalités ne se connaissent pas.
- Activation : `erinium_roleplay-character.toml`, `mode` = `AUTO` (serveur dédié ou jeu installé ; pas en
  développement), `ON`, `OFF`.
- Langues : tout texte est une clé fr + en, noms des options du pack compris.

## Approches écartées

- Aperçu dessiné en WebGL dans la page : il faudrait réécrire le rendu du jeu, avec un résultat différent de ce que
  les joueurs voient.
- Skin composé côté serveur et envoyé en image : 1 Mo par joueur et par changement, pour le même résultat.
- Écrans Minecraft natifs : contraires à la règle « tous les GUI sont des pages ».

## Preuve attendue

Tests unitaires (règles, catalogue, teinte comparée au Python), GameTests (parcours, droits, gel, persistance), un vrai
client qui crée un personnage, regarde sa carte et se voit à la troisième personne (`runClientCharacter`), filmé.
Limite connue : pas d'essai à deux clients réels dans ce lot.
