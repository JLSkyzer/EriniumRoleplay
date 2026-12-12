# Leçons

Format : [date] | ce qui a mal tourné | cause | règle pour l'éviter

Ne garder que ce qui ne concerne que ce dépôt ; la forme générale d'un piège va dans `D:\BDC`.

- [2026-12-12] | Gradle lancé depuis un dossier tiers | un `cd` réussi dans un sous-dossier persiste d'un appel d'outil à l'autre | commencer chaque commande Gradle par un `cd` absolu vers la racine du projet
- [2026-12-12] | Le verrou Minecraft d'une autre session (OneForAllSurvival) a été vidé à 04:53:40, à l'instant où elle venait de le prendre | ma commande de secours (`python ... open(verrou,'wb').write(b'')`) vidait le fichier **sans contrôler que la ligne était la mienne**, 2 s après que mon script l'avait déjà vidé | ne jamais vider le verrou en bloc : le libérer seulement si la ligne contient sa propre marque (`pid <le mien>`), une seule fois, dans le `finally` du script qui l'a pris ; ne pas ajouter de second vidage « par sécurité » après coup
- [2026-12-12] | Cadence d'une page lue à 0 peinture/s au premier run du banc, puis film « 60 » à 30 | (1) le banc mesurait le démarrage à froid de Chromium (plusieurs secondes sans peinture) ; (2) il laissait la cadence globale à 30 après son étape 3, les pages ouvertes ensuite l'héritaient | attendre la première peinture avant de mesurer ; poser explicitement la cadence voulue avant d'ouvrir des pages d'un essai ; la cadence se pose à la première `onPaint`, mais l'échec d'un appel plus précoce n'a PAS été mesuré : ne pas l'affirmer
- [2026-12-12] | CI du fork rouge à plusieurs reprises (arm64, tag, Maven) | trois pièges de la CI : JDK Temurin 17 absent pour Windows arm64, CMake d'origine qui télécharge toujours le CEF x64, GitHub refuse un tag de 40 caractères hexadécimaux, Cloudflare refuse les envois de plus de 100 Mo (413) | un workflow de natifs se valide par un tag jetable avant de s'y fier ; préfixer le tag (`natifs-<commit>`) ; ne pas publier de gros binaires par le Maven derrière Cloudflare

