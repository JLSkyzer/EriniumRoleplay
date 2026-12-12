# Leçons

Format : [date] | ce qui a mal tourné | cause | règle pour l'éviter

Ne garder que ce qui ne concerne que ce dépôt ; la forme générale d'un piège va dans `D:\BDC`.

- [2026-12-12] | Gradle lancé depuis un dossier tiers | un `cd` réussi dans un sous-dossier persiste d'un appel d'outil à l'autre | commencer chaque commande Gradle par un `cd` absolu vers la racine du projet
- [2026-12-12] | Le verrou Minecraft d'une autre session (OneForAllSurvival) a été vidé à 04:53:40, à l'instant où elle venait de le prendre | ma commande de secours (`python ... open(verrou,'wb').write(b'')`) vidait le fichier **sans contrôler que la ligne était la mienne**, 2 s après que mon script l'avait déjà vidé | ne jamais vider le verrou en bloc : le libérer seulement si la ligne contient sa propre marque (`pid <le mien>`), une seule fois, dans le `finally` du script qui l'a pris ; ne pas ajouter de second vidage « par sécurité » après coup
