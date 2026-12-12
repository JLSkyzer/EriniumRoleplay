# Leçons

Format : [date] | ce qui a mal tourné | cause | règle pour l'éviter

Ne garder que ce qui ne concerne que ce dépôt ; la forme générale d'un piège va dans `D:\BDC`.

- [2026-12-12] | Gradle lancé depuis un dossier tiers | un `cd` réussi dans un sous-dossier persiste d'un appel d'outil à l'autre | commencer chaque commande Gradle par un `cd` absolu vers la racine du projet
