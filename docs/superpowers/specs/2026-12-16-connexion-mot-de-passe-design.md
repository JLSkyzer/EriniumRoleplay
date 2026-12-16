# Connexion par mot de passe — conception

Statut : **proposée** (2026-12-16), relue par un relecteur de sécurité indépendant (12 points, tous traités ci-dessous), à
approuver par Killian. Premier chantier du parcours « connexion → personnage → skin → identité » ; l'identité et l'apparence
viennent après et reposent sur lui.

## Intention

Le serveur est en mode « crack » (`online-mode=false`) : Minecraft n'y vérifie pas qui est le joueur, il ne connaît que le
pseudo. N'importe qui peut donc se connecter sous le pseudo d'un autre. Sans preuve d'identité, un personnage, un skin ou
un compte en banque n'appartiennent à personne. Le but : **un pseudo n'est jouable que par celui qui connaît son mot de passe**.

Particularité du mode crack : `ops.json` et les données du joueur sont lus par l'identifiant dérivé du pseudo. Quelqu'un qui
se connecte sous le pseudo d'un opérateur a donc ses droits **avant** d'avoir prouvé quoi que ce soit : tout ce qui suit
part du principe qu'un joueur non connecté est potentiellement un opérateur hostile.

## Quand le module est actif

Réglage `auth.mode` de la configuration : `AUTO` (défaut), `ON`, `OFF`. En `AUTO`, le module est actif sur un **serveur dédié
en `online-mode=false`** ; il est inactif sur un serveur dédié en `online-mode=true` (Mojang authentifie déjà), dans une partie
solo ou ouverte au LAN, et dans les GameTests (ces serveurs ne sont pas des serveurs dédiés). Les essais qui ont besoin du module
le forcent à `ON`. Décision ajoutée à la relecture du plan : sans elle, tout le client de développement et les 158 GameTests
existants se retrouveraient gelés.

## Parcours

1. Le joueur arrive. Tant qu'il n'est pas connecté, il est **gelé** et une page plein écran lui demande de s'inscrire (pseudo
   sans compte : mot de passe et confirmation) ou de se connecter (pseudo avec compte : mot de passe).
2. Il réussit : le gel est levé et le reste du jeu (plus tard : slot de personnage, skin, identité) prend le relais.
3. Il échoue trop de fois, ou ne répond pas dans le délai : il est renvoyé avec un message clair.

Le mot de passe se change ensuite par la commande `/motdepasse` (joueur connecté seulement), qui rouvre la page en mode
« changer » (ancien mot de passe exigé).

## Buts, hors-buts, anti-buts

Buts : un pseudo = un seul mot de passe ; aucun mot de passe en clair, ni stocké, ni journalisé, ni envoyé dans le chat ;
impossible de jouer, parler ou agir avant la connexion ; impossible de déloger un joueur connecté en prenant son pseudo ;
impossible de modifier les données d'un joueur depuis une session non connectée ; tous les textes en français et en anglais.

Hors-buts (volontairement absents de la première version) : récupération par courriel, double authentification,
connexion automatique des comptes Mojang, chiffrement du mot de passe sur le réseau,
salon d'attente où l'on s'authentifie avant de charger les données du joueur (voir « Limites »).

Anti-buts : un système qui enferme les joueurs honnêtes (page qui ne s'ouvre pas, délai trop court, verrouillage qu'un
attaquant déclenche à volonté) ; un système que le staff ne peut pas débloquer ; un mot de passe qui apparaît dans un journal.

## Contraintes

- Fonctionnalité `auth` selon le gabarit d'`ARCHITECTURE.md` §4 ; réseau : identifiants **20 à 29** ; page MCEF comme tout
  GUI du mod ; jamais de référence cliente depuis le code commun.
- Toute donnée persistante porte un numéro de version (§6).
- Aucune bibliothèque tierce : tout se fait avec le JDK.
- Textes : clés de langue `fr_fr.json` et `en_us.json`, pas de texte en dur (voir « Langues »).

## Approches considérées

- **A. Commandes dans le chat (`/login`, `/register`).** Le plus simple. Rejeté : le mot de passe passe par le chat et par
  le journal des commandes du serveur, il s'affiche dans la barre de saisie, et les joueurs le collent par erreur dans le chat.
- **B. Page MCEF avec champ mot de passe.** *Retenue.* Le mot de passe ne touche ni le chat ni le journal ; l'infrastructure
  (pont, paquets, banc) existe depuis le Cadastre. Coût : un client sans Chromium prêt ne peut pas se connecter (déjà vrai
  pour tout le mod).
- **C. Les deux.** Rejeté : la commande de secours rouvrirait le défaut de A.

Pour le gel : **liste noire d'événements Forge** (rejeté : elle ne couvre pas tous les paquets que le client peut envoyer,
véhicules, créatif, inventaire, blocs de commande…) contre **liste blanche de paquets** (retenue : tout paquet de jeu d'un
joueur non connecté est jeté, sauf ceux qui sont nommés).

## Conception

### Comptes

Un compte = pseudo canonique (tel qu'inscrit, casse comprise) + sel aléatoire de 16 octets + empreinte PBKDF2-HMAC-SHA256
(600 000 itérations, 32 octets, paramètres stockés avec l'empreinte pour pouvoir les relever) + date de création + drapeau
« changement obligatoire ». Clé de recherche : pseudo en minuscules (`Locale.ROOT`).
Fichier `<serveur>/erinium_roleplay/auth/accounts.json`, `format-version: 1`, hors du monde (un monde réinitialisé ne doit pas
effacer les mots de passe). Comparaison à temps constant.

Écriture : un seul fil écrivain, fichier temporaire synchronisé sur disque puis renommage. L'inscription réserve le pseudo de
façon atomique sur le fil du serveur (l'empreinte, elle, est calculée ailleurs) et **annule la réservation si l'écriture
échoue** (sinon le compte disparaîtrait au redémarrage et le pseudo pourrait être pris).

**Fermeture sûre.** Si le fichier de comptes est illisible au démarrage, le module passe en mode **bloqué** : connexion et
inscription sont refusées avec un message clair, une alerte est écrite au journal, et le serveur ne bascule **jamais** vers
« aucun compte » (tout pseudo deviendrait inscriptible, celui d'un opérateur compris). Le fichier illisible n'est jamais écrasé.

### Pseudos

Un pseudo valide correspond à `[A-Za-z0-9_]{3,16}`, vérifié par le mod (sans compter sur Minecraft). À l'inscription sont
refusés : un pseudo qui ne diffère d'un compte existant que par la casse, ou par des lettres qui se ressemblent
(`l`, `I`, `1` ; `O`, `0`) ; un pseudo **réservé**, c'est-à-dire présent dans `ops.json` ou dans la liste de la configuration
(« pseudo réservé, contactez le staff »). Les comptes du staff sont créés à l'avance (voir « Staff »), sans quoi le premier
venu s'inscrirait sous le nom d'un opérateur et en aurait les droits.

À la connexion, un pseudo qui n'est pas **exactement** celui du compte (casse comprise) est refusé : sans cela, « Bob » et
« bob » auraient deux identifiants hors ligne, donc deux personnages.

### Règles du mot de passe

8 à 128 caractères, différent du pseudo, absent d'une courte liste intégrée de mots de passe courants (quelques centaines,
écrite pour le projet). Aucune autre règle de composition.

### Gel avant connexion

Le serveur fait foi ; la page n'est qu'un confort.

- **État de session.** « Connecté » est un drapeau porté par l'**instance** du joueur de la session, faux par défaut
  (absent = gelé). Il n'est ni rattaché au pseudo, ni à l'identifiant, ni conservé d'une session à l'autre : on se reconnecte à
  chaque session, y compris après un redémarrage. Au retour du calcul d'empreinte (qui est asynchrone), le résultat n'est
  appliqué que si la même instance est toujours en place et reliée au réseau ; un seul essai en vol par session.
- **Filtre de paquets (liste blanche).** Un gestionnaire inséré dans le canal réseau du joueur, avant le traitement des
  paquets, jette tout paquet de jeu entrant d'une session non connectée, sauf : signal de vie, réponse de latence,
  confirmation de téléportation, réglages du client, session de discussion, état du paquet de ressources, et le paquet
  d'authentification du mod. Ce filtre remplace une liste d'événements Forge à tenir à jour : un paquet oublié serait une porte.
- **Paquets du mod.** Une garde unique dans `core/network/Network` rejette tout paquet du mod d'une session non connectée,
  sauf celui d'authentification, pour qu'un futur paquet ne puisse pas l'oublier.
- **Commandes.** Aucune commande avant connexion, y compris `/motdepasse` et `/auth` (un opérateur hostile non connecté ne
  doit rien pouvoir lancer). `/auth` exige « connecté **et** niveau 3 », ou la console.
- **Effets de présence.** Une session non connectée ne déclenche ni plaque de pression, ni fil-piège, ni portail, ni dégât,
  et n'est pas attaquable, par des moyens **sans état persistant** (le constructeur choisit lesquels). Les événements Forge
  restent en filet de sécurité (casse, pose, attaques, ramassage, jets, conteneurs, chat).
- **Aucun état persistant n'est modifié par une session non connectée.** Invulnérabilité, mode de jeu, position, effets :
  tout ce qui s'écrit dans les données du joueur est interdit, car un arrêt brutal sauverait cet état chez le vrai propriétaire
  du pseudo. En plus, la **sauvegarde des données d'un joueur non connecté est ignorée** (petit mixin sur l'écriture des
  données du joueur), y compris pendant l'enregistrement automatique : une session hostile ne peut rien écraser.

### Délai, essais, verrouillage

- 5 minutes pour se connecter (le temps que Chromium finisse de s'installer au premier lancement).
- Le compteur d'échecs est **par couple (pseudo, adresse)**, avec verrouillage de ce couple et délai doublé à chaque
  verrouillage : un attaquant ne peut pas verrouiller le propriétaire depuis une autre adresse.
- Par pseudo, tous visiteurs confondus, les échecs ralentissent les essais (délai croissant jusqu'à quelques secondes) sans
  jamais bloquer.
- Plafond d'échecs par adresse sur 10 minutes, réglable ou désactivable (un tunnel, un proxy, une box ou un réseau d'école
  partagent une adresse ; les adresses IPv6 sont regroupées par /64). Valeurs par défaut dans la configuration.
- Le staff peut lever un verrou : `/auth unlock <pseudo>`.

### Saturation

- Au plus 2 sessions non connectées simultanées par adresse ; 3 inscriptions par adresse et par jour ; plafond total de comptes
  (configuration).
- File de calcul d'empreintes **bornée** : au-delà, la demande est refusée tout de suite (« réessayez ») ; contrôles bon marché
  (taille, cadence, état de session) avant de mettre en file ; limite de paquets d'authentification par session.

### Prise et occupation de pseudo (mixin sur la connexion)

Un mixin sur `PlayerList#canPlayerLogin` (aucun événement Forge ne se place avant le renvoi du joueur en place ; justifié en
tête de classe, `ARCHITECTURE.md` §7) :

1. refuse une connexion sous un pseudo dont la casse diffère du compte (voir plus haut) ;
2. refuse une connexion sous le pseudo d'un joueur **déjà connecté** (sans cela, Minecraft renvoie le joueur en place, et
   n'importe qui peut déloger quelqu'un en prenant son nom) ;
3. si la session en place **n'est pas connectée**, elle est renvoyée au profit de la nouvelle : un squatteur non connecté ne
   peut donc pas empêcher le vrai propriétaire d'entrer.

Un second mixin (écriture des données du joueur, voir « Gel ») est également justifié et validé en lançant le jeu.

### Réseau et fuites

Deux paquets, client → serveur (inscrire, connecter, changer ; tailles bornées) et serveur → client (état de la page : mode,
erreur, essais restants). **Le paquet ne porte jamais de pseudo** : le serveur utilise celui de la connexion. Mot de passe
tenu dans un tableau effacé après usage ; `toString()` des paquets et des demandes qui masque le mot de passe ; aucune exception
ni trace ne reprend la valeur ; le pont de la page ne journalise pas les demandes ; champ de saisie sans remplissage
automatique. Toute demande est revalidée par le serveur et limitée en cadence.

### Page

Plein écran, **non fermable** par Échap ni par aucun autre moyen tant que le joueur n'est pas connecté (le serveur la rouvre
si elle disparaît). Champ mot de passe masqué avec bouton « afficher », confirmation à l'inscription, erreurs précises. Les
chaînes de la page viennent des fichiers de langue du client, remises à la page à l'ouverture : ce mécanisme servira aussi à
traduire la page du Cadastre. La page dit si le pseudo a un compte (inscription ou connexion) : ce n'est pas un secret, le
pseudo est celui du joueur et s'affiche dans la liste des joueurs.

### Staff

- `/auth create <pseudo>` : crée un compte pour un pseudo (notamment un pseudo réservé) avec un **mot de passe temporaire
  aléatoire**, affiché au seul auteur de la commande, changement obligatoire à la première connexion.
- `/auth reset <pseudo>` : même principe sur un compte existant (nouveau mot de passe temporaire, changement obligatoire),
  et la session en cours de ce pseudo est fermée. Il ne **supprime pas** le compte : un compte supprimé s'offrirait au premier
  venu, qui prendrait l'identité et les données de la victime.
- `/auth unlock <pseudo>` : lève un verrouillage.
- Chaque action est journalisée (qui, quand, quel pseudo). Niveau d'opérateur 3 et console pour l'instant ; ces commandes
  passeront sur une permission d'`erinium_rank_renewed` quand ce mod sera branché (chantier de l'identité).

## Suite demandée par Killian (2026-12-16) : reconnexion automatique par adresse IP

Hors de cette version, à concevoir après elle : un joueur qui se reconnecte depuis la **même adresse IP** dans un délai fixé
après sa déconnexion serait connecté sans retaper son mot de passe. Points à trancher à ce moment-là : durée du délai ; état tenu
en mémoire seulement (perdu au redémarrage) ou conservé ; refus du mécanisme derrière un tunnel ou un proxy, où tous les
joueurs partagent une adresse (n'importe qui pourrait alors prendre n'importe quel pseudo récemment connecté) ; refus si la
dernière session s'est terminée sur un renvoi pour échecs ; un réglage pour le désactiver. Le risque principal est une adresse
partagée (famille, école, VPN) : quelqu'un de la même adresse peut prendre le pseudo récemment déconnecté d'un autre pendant le délai.

## Mot de passe oublié

La page l'affiche : « Mot de passe oublié : demandez une réinitialisation au staff ». Le joueur ne peut pas fermer la page ; il
attend le staff (`/auth reset`) ou se déconnecte du serveur par le menu de son jeu.

## Langues

Toutes les chaînes de cette fonctionnalité sont des clés dans `fr_fr.json` et `en_us.json` dès le premier commit. Un test
unitaire échoue si une clé existe dans un fichier et pas dans l'autre. L'audit du reste du projet est le chantier suivant.

## Limites connues (à dire à Killian et aux joueurs)

- En mode crack, **le trafic n'est pas chiffré** : un attaquant qui observe le réseau d'un joueur peut lire son mot de passe.
  Comme sur tous les serveurs crack. Les joueurs ne doivent pas réutiliser un mot de passe ailleurs. Une vraie réponse existe
  plus tard : le launcher, seul accès au serveur, peut embarquer la clé publique du serveur et chiffrer le paquet ; le format
  des paquets porte un numéro de version pour le permettre.
- **Fuite à la connexion sous le pseudo d'un autre.** Minecraft charge les données du vrai propriétaire du pseudo avant que
  notre code ne s'exécute : un attaquant qui se connecte sous son pseudo peut voir, dans les premiers paquets, sa dernière
  position, son inventaire et sa santé, avant d'être gelé et renvoyé. Il ne peut **rien modifier** (voir « Gel »). La
  correction complète est un salon d'attente (s'authentifier avant de charger les données, puis reconnexion automatique par le
  client) : hors de cette version, à décider plus tard si le risque compte pour le serveur.
- Un client modifié peut ignorer la page ; il reste gelé et renvoyé, car le serveur fait tout respecter.
- La sécurité d'un compte vaut celle du mot de passe choisi et de la confiance accordée au staff qui peut le réinitialiser.
- L'ordre exact des événements de connexion de Minecraft 1.20.1 et de Forge 47 (vérification du pseudo, remplacement d'un
  doublon, chargement des données, événement d'arrivée) est tenu de mémoire : il se **valide en lançant le jeu**.

## Preuves attendues

Tests unitaires (empreinte et vérification ; pseudos : validité, casse, ressemblances, réservés ; règles du mot de passe ;
politique d'essais, de verrouillage et de saturation ; parité des fichiers de langue ; chargement d'un fichier illisible =
mode bloqué ; masquage du mot de passe dans `toString()`). GameTests (une session non connectée ne peut ni casser, ni poser,
ni parler, ni faire de commande, ni se déplacer, ni déclencher plaque ou portail ; ses données ne sont pas sauvées ; une bonne
connexion lève le gel ; essais ratés, verrouillage par couple ; résultat d'empreinte tardif ignoré après déconnexion).
Lancement réel : banc de la page (inscription, connexion, mauvais mot de passe, Échap sans effet, frappe au clavier), et
serveur plus deux clients de même pseudo pour les mixins (doublon refusé, squatteur non connecté remplacé). Ce qui ne sera pas
prouvé : le comportement sous attaque réseau.

## Laissé au constructeur

Noms de classes, mise en page de la page (même charte que le Cadastre), textes exacts des messages, valeurs par défaut
fines de la configuration, mécanisme exact d'immobilisation sans état persistant, organisation des GameTests.
