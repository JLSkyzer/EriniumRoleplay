# Personnage — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans.

**Goal:** création de personnage, apparence en jeu et carte d'identité, filmées.

**Spec:** `docs/superpowers/specs/2026-12-24-personnage-design.md`

## Global Constraints

- Forge 47.4.29, Java 17, mappings `official`, mixins `JAVA_16` ; français dans les commentaires, identifiants en anglais.
- Serveur autoritaire ; rien de `net.minecraft.client.*` hors de `client/` ou `<fonctionnalité>/client/`.
- Aucun texte brut : clés fr + en (`RawTextTest`, `LangParityTest` restent verts).
- Toute donnée persistante porte un numéro de version. Paquets 30 à 39.
- Une seule commande Gradle à la fois, par le lanceur, sur le mini PC.
- Originaux des packs jamais modifiés ; aucun commit de `sourceapparence/`.

## Review Focus

1. Demande de page forgée (option inconnue, couleur hors palette, identité hors règles, champ énorme) : refusée, rien
   n'est écrit.
2. Déconnexion en pleine création, ou pendant `/adminskin` : à la reconnexion le parcours reprend, jamais bloqué.
3. Deux joueurs qui prennent le même nom au même instant : un seul l'obtient.
4. Apparence dont une pièce n'existe plus dans le catalogue (pack mis à jour) : remplacée par le défaut, pas de plantage.
5. Serveur dédié : aucune classe cliente chargée.

## Tâches

- [ ] **T1 Apparence, logique pure.** `character/appearance/` : `Appearance` (record, JSON borné, validation contre
  `Catalog`), `Catalog` (lit `assets/.../appearance/catalog.json` du classpath), `TintRamp` (rampe-v2), `SkinComposer`
  (calques ARGB, alpha « source-over »). `tools/Convertir-Apparence.py` produit les ressources depuis un pack.
  Tests : rampe identique aux tables Python, valeurs forgées refusées, pièce disparue remplacée.
- [ ] **T2 Identité et données.** `character/logic/IdentityRules` (âge, noms, unicité), `character/data/`
  (`CharacterRecord`, `CharacterData` SavedData versionnée, emplacements). Tests unitaires et aller-retour NBT.
- [ ] **T3 Gel commun et parcours serveur.** `core/hold/`, `core/event/PlayerReadyEvent` ; `character/` : paquets,
  service (créer, choisir, modifier), commandes, objet carte d'identité, config. GameTests : parcours, gel, refus,
  droits, carte montrée, `/wipe`.
- [ ] **T4 Apparence en jeu.** Client : composition en tâche de fond et cache, mipmaps, mixin `PlayerInfo`, synchro,
  couche de cheveux, `PortraitPlayer`. Preuve : captures en jeu.
- [ ] **T5 Pages.** `html/character/` (éditeur, identité, choix du personnage), `html/card/` ; `WebScreen` transparent avec
  dessin du jeu dessous ; textes par `PageTexts`. Essai au navigateur avec un faux jeu écrit depuis le code qui émet.
- [ ] **T6 Pack complet.** Convertir `sourceapparence/pack-v2`, noms des options dans les deux langues, poids mesuré.
- [ ] **T7 Preuve et vidéo.** `runClientCharacter`, `Banc-Fenetre.ps1 -Banc personnage`, film, `ARCHITECTURE.md` §15,
  `tasks/`.
- [ ] **T8 Relecture finale** par un agent neuf, correctifs avec essais rouges d'abord.
