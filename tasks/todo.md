# État du projet

Mis à jour : 2026-12-12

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
Sources de départ : `toreworkandaddtothemod/mcef-2.1.6-1.20.1`. Phase actuelle : cadrage (brainstorming), aucun code produit.

## À faire (rien n'est décidé : à définir avec Killian)
- [ ] Valider le client en jeu : `runClient` (log de chargement du mod)
- [ ] Mettre la carte dans un monde de développement et la charger en 1.20.1
- [ ] Décider de l'intégration de WorldEdit (`sourcemodforintegration/`) et de la refonte de WorldGuard (`toreworkandaddtothemod/`), licences comprises
- [ ] Définir les premières fonctionnalités (voir `ARCHITECTURE.md` §4 pour le gabarit)
- [ ] Configurer un dépôt distant (aucun remote aujourd'hui)
