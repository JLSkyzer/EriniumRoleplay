# Étude du 120 images par seconde pour les pages MCEF

Statut : **terminée** (2026-12-12) : critère atteint en trois tentatives, conclusion en bas de page. Borne fixée par le plan : au plus trois tentatives.
Critère d'acceptation : 120 ± 10 % mesurés par le banc (`tools\Lancer-Probe.ps1`) avec un fond de page qui reste `#ff0000`.

Contexte : la cadence ordinaire (30 ou 60) passe par `CefBrowserHost::SetWindowlessFrameRate` (CEF 116, documenté
1 à 60) ; le 60 est **mesuré** (voir `tasks/todo.md`). Au-delà de 60, seul un pilotage externe des images est possible
(`CefWindowInfo::external_begin_frame_enabled` + `CefBrowserHost::SendExternalBeginFrame`) : Chromium ne peint alors
qu'à chaque demande de l'appelant et ignore `windowless_frame_rate`.

Montage (développement seulement, non livré) : fork `erinium-java-cef`, commit `021f766` (variable d'environnement
`ERINIUM_EXTERNAL_BEGIN_FRAME` → fenêtre créée en pilotage externe ; méthode `sendExternalBeginFrame()`), classe
`Etude120` du banc : une demande d'image toutes les 1/cible s depuis le fil de rendu du jeu, mesure des peintures par
seconde (`onPaint`), lecture d'un pixel de fond une fois par seconde. Machine : Windows 11, jeu à environ 1 600 images/s.

## Tentative n°1 — pilotage externe, 120 demandes par seconde (2026-12-12, 07:55)

Mesuré : le pilotage externe **fonctionne** (la page ne peint que sur demande, premier tracé obtenu, fond `#ff0000`
sur les 20 relevés) mais Chromium en peint **60,0 par seconde** (19 relevés à 60,0, un à 59) alors que l'appelant en
demande 119,95 à 120,0 par seconde. Le plafond de 60 vient donc de Chromium, pas du plafond de l'appelant ni du jeu.

Hypothèse suivante : un limiteur d'images de Chromium (synchronisation verticale du compositeur ou limite de cadence)
s'applique même en pilotage externe. Tentative n°2 : options `--disable-frame-rate-limit` et `--disable-gpu-vsync`,
balayage 60 / 120 / 240 demandes par seconde.

## Tentative n°2 — options `--disable-frame-rate-limit` et `--disable-gpu-vsync` (2026-12-12, 08:06)

Mesuré, pilotage externe, huit relevés par taux (les deux premiers écartés) :

| Demandes/s (cible) | Demandes réelles/s | Peintures/s mesurées | Fond |
|---|---|---|---|
| 60 | 59,98 | 60,0 (8 relevés sur 8) | `#ff0000` |
| 120 | 119,98 | **60,0** (8 sur 8) | `#ff0000` |
| 240 | 239,90 | **60,0** (8 sur 8) | `#ff0000` |

Les options ont bien été transmises à Chromium (journal : « Options Chromium supplémentaires »). Le plafond reste
exactement à 60, quel que soit le rythme des demandes : ce n'est ni le jeu ni l'appelant. Il se comporte comme une limite
dure du rendu hors écran de CEF 116 (un seul tracé par intervalle de 1/60 s). Hypothèse suivante, la dernière permise par
la borne : le chemin de composition GPU impose cet intervalle ; tentative n°3 en composition logicielle
(`--disable-gpu`, `--disable-gpu-compositing`).

## Tentative n°3 — composition logicielle : `--disable-gpu`, `--disable-gpu-compositing`, `--disable-frame-rate-limit` (2026-12-12, 08:11)

Mesuré, pilotage externe, huit relevés par taux (les deux premiers écartés) :

| Demandes/s | Demandes réelles/s | Peintures/s mesurées | Fond |
|---|---|---|---|
| 60 | 59,98 | 60,0 | `#ff0000` |
| 120 | 119,96 | **120,0** (119 à 121) | `#ff0000` |
| 240 | 239,91 | **240,0** (239 à 241) | `#ff0000` |

Le plafond de 60 des tentatives n°1 et n°2 venait donc du **chemin de composition GPU** de Chromium en rendu hors écran :
en composition logicielle, une image est peinte à chaque demande.

## Vérifications de la tentative n°3 (2026-12-12, 08:30 environ)

Mesures du banc d'étude (une empreinte de toute la texture est calculée à chaque nouvelle peinture : la page déplace un carré
selon l'horloge de l'image, donc deux peintures successives doivent différer) et du temps processeur cumulé du jeu et de tous
ses processus fils (Chromium), médiane des huit relevés, jeu non plafonné (environ 1 600 images/s) :

| Mode | Demandes/s | Peintures/s | Images **distinctes**/s | Cœurs consommés (jeu + Chromium) |
|---|---|---|---|---|
| Logiciel | 60 | 60,0 | 59,98 | 3,67 |
| Logiciel | 120 | 119,0 | **118,92** | 2,86 |
| Logiciel | 240 | 239,0 | **238,86** | 2,90 |
| GPU | 60 | 59,0 | 57,99 | 1,31 |
| GPU | 120 | 60,0 | 59,98 | 1,37 |
| GPU | 240 | 60,0 | 59,98 | 1,36 |

- Les peintures à 120 et 240 sont de vraies images différentes (118,9 et 238,9 sur 119 et 239).
- Coût : environ **+1,5 cœur** de plus en composition logicielle qu'en GPU (page de 512 × 512 ; le jeu non plafonné pèse
  dans les deux cas). La première ligne (3,67) est biaisée par la chauffe du premier taux. Le coût d'une page plein écran n'est pas mesuré.
- Le fond reste `#ff0000` sur tous les relevés.

## Conclusion

**Le critère est atteint : le 120 est tenable avec CEF 116**, à deux conditions : pilotage externe des images (le jeu demande
une image à chaque 1/120 s) et composition logicielle de Chromium (`--disable-gpu`, `--disable-gpu-compositing`,
`--disable-frame-rate-limit`). En composition GPU, le plafond est de 60 quelles que soient les demandes (tentatives n°1 et n°2).

Conséquences retenues dans le mod :

- `GuiFrameRate.FPS_120` existe ; le défaut reste **60** (chemin GPU, sans surcoût).
- Le mode se décide **au démarrage du jeu** (options Chromium et fenêtres créées en pilotage externe) : choisir 120 à chaud
  n'applique que 60 jusqu'au redémarrage (`MCEF.needsRestartForGuiFrameRate()` le signale à l'interface).
- Le 120 ne dépasse jamais la cadence de rendu du jeu : une image est demandée au plus une fois par image du jeu.
- Coût à annoncer au joueur : environ un cœur et demi de plus (mesuré sur une petite page).

Montage de l'étude (jetable, non livré) : variable d'environnement dans le natif au commit `021f766` du fork, puis réglage
propre au commit `c477325`. Les mesures du mode livré (`tools\Lancer-Probe.ps1 -Cadence 120`) sont dans `tasks/todo.md`.
