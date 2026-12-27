# Erinium Roleplay

Mod **Forge 1.20.1** pour un serveur roleplay Minecraft sur une ville moderne : connexion par mot de passe, personnages avec
fiche, apparence et carte d'identité, vêtements, protection des zones.

## Ce qu'il faut installer

| | Chez le joueur | Sur le serveur |
|---|---|---|
| Forge 1.20.1 (47.4.x), Java 17 | oui | oui |
| Ce mod | oui | oui |
| [erinium_mcef](https://github.com/JLSkyzer/erinium-mcef/releases) 1.1.1 (pages web) | oui | non |
| WorldEdit 7.2.15 | oui | oui |
| erinium_rank_renewed 1.0.1 (rangs et permissions) | facultatif | facultatif |

Ne pas installer le MCEF officiel à côté : les deux fournissent les mêmes classes.

## Construire

1. Placer `worldedit-mod-7.2.15.jar` dans `sourcemodforintegration/worldedit/` (le jar n'est pas versionné).
2. `.\gradlew build` : compile, lance les tests, jar dans `build/libs`.

L'architecture est décrite dans [ARCHITECTURE.md](ARCHITECTURE.md).

## Licences

- **Code** : [GPL-3.0-or-later](LICENSE).
- **Composants repris** (cœur de WorldGuard, SquirrelID, SnakeYAML) : leurs propres licences, voir
  [THIRD_PARTY.md](THIRD_PARTY.md).
- **Créations graphiques** (textures, modèles et calques d'apparence, de cheveux et de vêtements, icônes) : **tous droits
  réservés**. Elles ne sont pas couvertes par la GPL et ne peuvent pas être réutilisées sans accord.

La carte Colorado River n'est pas incluse : elle appartient à ses auteurs.
