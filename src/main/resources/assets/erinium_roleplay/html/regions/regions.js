/*
 * Page des régions. Le serveur envoie l'état (RegionPageState) ; la page l'affiche et demande des changements, sans
 * jamais les appliquer elle-même. Tout texte venu du serveur passe par esc() avant d'entrer dans le document.
 */
(function () {
  'use strict';

  var ENVOI_REFUSE = 'Le jeu ne répond pas.';
  var GROUPES = { all: 'Pour tout le monde', nonmembers: 'Pour les non-membres', members: 'Pour les membres',
    owners: 'Pour les propriétaires', nonowners: 'Pour les non-propriétaires' };
  var MESSAGES = { greeting: true, farewell: true };
  var PORTEE_F7 = 128;
  var CHOIX_ACCES = [['members', 'Les membres'], ['everyone', 'Tout le monde']];
  var MOTS = { allow: 'autorisé', deny: 'refusé' };

  var $ = function (s) { return document.querySelector(s); };
  var carte = $('#carte');

  /* L'état reçu et ce que la page seule retient : la sélection, l'onglet, les recherches. */
  var etat = null, types = {}, choisie = null, onglet = 'general';
  var recherche = '', rechercheRegle = '', posees = false, cadrage = null;
  /* La région dont ce joueur vient de demander la suppression : sa disparition n'est pas une surprise. */
  var suppression = null;

  function esc(s) {
    return String(s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function demander(a, champs) {
    var demande = { a: a };
    if (etat && a !== 'open') { demande.monde = etat.monde; }
    Object.keys(champs || {}).forEach(function (k) { demande[k] = champs[k]; });
    if (typeof window.cefQuery !== 'function') { dire(ENVOI_REFUSE, false); return; }
    window.cefQuery({ request: JSON.stringify(demande), onFailure: function () { dire(ENVOI_REFUSE, false); } });
  }
  function agir(a, champs, region) {
    var complet = { region: region || choisie };
    Object.keys(champs || {}).forEach(function (k) { complet[k] = champs[k]; });
    demander(a, complet);
  }

  var minuterie;
  function dire(texte, ok) {
    var m = $('#message');
    m.textContent = texte;
    m.classList.add('visible');
    m.classList.toggle('refus', ok === false);
    clearTimeout(minuterie);
    minuterie = setTimeout(function () { m.classList.remove('visible'); }, 3200);
  }

  window.erinium = {
    recevoir: function (message) {
      if (message.t === 'message') {
        if (!message.ok) { suppression = null; }
        dire(message.texte, message.ok);
      } else if (message.t === 'etat') {
        recevoirEtat(message);
      }
    }
  };

  function recevoirEtat(nouveau) {
    if (nouveau.flags) {
      types = {};
      nouveau.flags.forEach(function (f) { types[f.id] = f; });
    }
    var avant = etat && etat.choisie ? etat.choisie.id : null;
    if (etat && etat.monde !== nouveau.monde) {
      cadrage = null;
      choisie = null;
    }
    var perdue = etat && choisie && choisie !== suppression && etat.monde === nouveau.monde;
    etat = nouveau;
    if (perdue && !trouver(choisie)) {
      dire(staff() ? 'Cette région n’existe plus' : 'Cette région ne vous est plus accessible', false);
    }
    var annoncee = nouveau.choisie ? nouveau.choisie.id : null;
    if (annoncee && annoncee !== avant && trouver(annoncee)) {
      choisie = annoncee;
    } else if (!trouver(choisie) || !annoncee) {
      if (!trouver(choisie)) { choisie = parDefaut(); }
      if (choisie) { demander('select', { region: choisie }); }
    }
    rendre();
  }

  function trouver(id) {
    return etat && id ? etat.regions.filter(function (r) { return r.id === id; })[0] : undefined;
  }
  /* La région où se tient le joueur (la plus prioritaire), sinon la première de la liste. */
  function parDefaut() {
    var triees = etat.regions.filter(function (r) { return r.forme !== 'global'; }).sort(ordre);
    var ici = triees.filter(function (r) { return r.ici; })[0];
    var premiere = ici || triees[0] || etat.regions[0];
    return premiere ? premiere.id : null;
  }
  /* Les règles du monde entier en tête, puis par priorité. */
  function ordre(a, b) {
    return (b.forme === 'global') - (a.forme === 'global') || b.priorite - a.priorite || a.id.localeCompare(b.id);
  }
  function fiche() {
    return etat.choisie && etat.choisie.id === choisie ? etat.choisie : null;
  }
  function staff() {
    return etat.role === 'staff';
  }

  function nomMonde(id) {
    var nom = id.replace(/^minecraft:/, '');
    return nom === 'overworld' ? 'Monde principal' : nom === 'the_nether' ? 'Nether'
      : nom === 'the_end' ? 'End' : id;
  }

  function enSaisie() {
    var actif = document.activeElement, tete = $('#fiche .fiche-tete');
    return !!(actif && actif.tagName === 'INPUT' && actif.dataset.saisie && $('#fiche').contains(actif)
      && tete && tete.getAttribute('data-region-fiche') === choisie);
  }

  function rendre() {
    if (!etat) { return; }
    var actif = document.activeElement, garde = null;
    if (actif && actif.id && actif.tagName === 'INPUT' && $('#fiche').contains(actif)) {
      garde = { id: actif.id, debut: actif.selectionStart, fin: actif.selectionEnd };
    }
    var differer = trouver(choisie) && enSaisie();
    $('#monde').innerHTML = etat.mondes.map(function (m) {
      return '<option value="' + esc(m) + '"' + (m === etat.monde ? ' selected' : '') + '>' + esc(nomMonde(m)) + '</option>';
    }).join('');
    $('#note').textContent = etat.manquantes
      ? etat.manquantes + ' région(s) non affichée(s) : la liste est trop longue'
      : etat.regions.length + ' région(s)';
    $('#nouvelle').hidden = !staff();
    rendreListe();
    rendrePlan();
    if (differer) { return; }
    rendreFiche();
    if (garde) {
      var champ = document.getElementById(garde.id);
      if (champ) {
        champ.focus();
        try { champ.setSelectionRange(garde.debut, garde.fin); } catch (e) { /* champ sans curseur */ }
      }
    }
  }

  function personnes(r) {
    return r.proprios.concat(r.membres).map(function (p) { return p.nom; }).concat(r.groupes);
  }

  function rendreListe() {
    var q = recherche.toLowerCase();
    var liste = etat.regions.filter(function (r) {
      return !q || r.id.toLowerCase().indexOf(q) >= 0
        || personnes(r).some(function (p) { return p.toLowerCase().indexOf(q) >= 0; });
    }).sort(ordre);
    var ul = $('#liste'), haut = ul.scrollTop;
    ul.innerHTML = liste.length ? liste.map(function (r) {
      return '<li><button type="button" data-region="' + esc(r.id) + '" aria-current="' + (r.id === choisie) + '">'
        + '<span class="nom">' + esc(r.id) + '</span>'
        + (r.ici && r.forme !== 'global' ? '<span class="ici">ici</span>' : '')
        + '<span class="prio">' + Number(r.priorite) + '</span></button></li>';
    }).join('') : '<li class="vide">' + (etat.regions.length ? 'Aucune région ne correspond.'
      : staff() ? 'Aucune région dans ce monde.' : 'Vous n’êtes propriétaire d’aucune région.') + '</li>';
    ul.scrollTop = haut;
  }

  /* ---- Plan ---- */

  function dessinables() {
    return etat.regions.filter(function (r) { return r.points.length >= 2; })
      .sort(function (a, b) { return a.priorite - b.priorite; });
  }
  /* Le point du monde au centre et le nombre de blocs par pixel ; cadrage nul : montrer toutes les régions. */
  function cadre() {
    var boite = carte.getBoundingClientRect(), width = boite.width || 1, height = boite.height || 1;
    var c = cadrage;
    if (!c) {
      var points = [etat.moi];
      dessinables().forEach(function (r) { r.points.forEach(function (p) { points.push(p); }); });
      var x1 = Infinity, x2 = -Infinity, z1 = Infinity, z2 = -Infinity;
      points.forEach(function (p) {
        x1 = Math.min(x1, p[0]); x2 = Math.max(x2, p[0]); z1 = Math.min(z1, p[1]); z2 = Math.max(z2, p[1]);
      });
      c = { cx: (x1 + x2) / 2, cz: (z1 + z2) / 2, e: Math.max((x2 - x1 + 60) / width, (z2 - z1 + 60) / height) };
    }
    return { cx: c.cx, cz: c.cz, e: c.e, x: c.cx - width * c.e / 2, y: c.cz - height * c.e / 2,
      w: width * c.e, h: height * c.e };
  }
  function centre(points) {
    var somme = points.reduce(function (s, p) { return [s[0] + p[0], s[1] + p[1]]; }, [0, 0]);
    return [somme[0] / points.length, somme[1] / points.length];
  }
  function rendrePlan() {
    if (!etat) { return; }
    var c = cadre(), bloc = c.e;
    carte.setAttribute('viewBox', c.x + ' ' + c.y + ' ' + c.w + ' ' + c.h);
    var maille = bloc * 40 > 50 ? Math.pow(2, Math.ceil(Math.log(bloc * 40 / 50) / Math.LN2)) * 50 : 50;
    var s = '<defs><pattern id="grille" width="' + maille + '" height="' + maille + '" patternUnits="userSpaceOnUse">'
      + '<path d="M' + maille + ' 0H0V' + maille + '" fill="none" stroke="#23404d" stroke-width="' + bloc + '"/></pattern></defs>'
      + '<rect x="' + c.x + '" y="' + c.y + '" width="' + c.w + '" height="' + c.h + '" fill="url(#grille)"/>';
    var liste = dessinables();
    liste.forEach(function (r) {
      var points = r.points.map(function (p) { return Number(p[0]) + ',' + Number(p[1]); }).join(' ');
      s += '<polygon class="region' + (r.id === choisie ? ' choisie' : '') + '" data-region="' + esc(r.id)
        + '" points="' + points + '"><title>' + esc(r.id) + '</title></polygon>';
    });
    liste.forEach(function (r) {
      var milieu = centre(r.points), large = Math.max.apply(null, r.points.map(function (p) { return p[0]; }))
        - Math.min.apply(null, r.points.map(function (p) { return p[0]; }));
      /* Un nom plus large que sa région encombrerait le plan : il reste dans la liste et l'infobulle. */
      if (r.id !== choisie && large / bloc < 28) { return; }
      var haut = Math.min.apply(null, r.points.map(function (p) { return p[1]; }));
      s += '<text class="etiquette' + (r.id === choisie ? ' choisie' : '') + '" x="' + milieu[0] + '" y="'
        + (haut + 12 * bloc) + '" text-anchor="middle" dominant-baseline="middle" font-size="' + 14 * bloc + '">'
        + esc(r.id) + '</text>';
    });
    s += '<g transform="translate(' + Number(etat.moi[0]) + ' ' + Number(etat.moi[1]) + ') scale(' + bloc + ')">'
      + '<circle r="7" fill="#fff" stroke="#13252e" stroke-width="3"/>'
      + '<text class="etiquette" y="20" text-anchor="middle" font-size="12">vous</text></g>';
    carte.innerHTML = s;
    var pas = [5, 10, 25, 50, 100, 200, 500, 1000, 2000, 5000].filter(function (v) { return v / bloc >= 50; })[0] || 10000;
    $('#barre').style.width = pas / bloc + 'px';
    $('#longueur').textContent = pas + ' blocs';
  }
  function zoomer(facteur, px, pz) {
    if (!etat) { return; }
    var c = cadre(), e = Math.min(50, Math.max(0.12, c.e * facteur)), f = e / c.e;
    var x = px === undefined ? c.cx : px, z = pz === undefined ? c.cz : pz;
    cadrage = { cx: x + (c.cx - x) * f, cz: z + (c.cz - z) * f, e: e };
    rendrePlan();
  }
  carte.addEventListener('wheel', function (e) {
    e.preventDefault();
    var p = new DOMPoint(e.clientX, e.clientY).matrixTransform(carte.getScreenCTM().inverse());
    zoomer(e.deltaY < 0 ? 0.85 : 1.18, p.x, p.y);
  }, { passive: false });
  var prise = null;
  carte.addEventListener('pointerdown', function (e) {
    if (!etat) { return; }
    prise = { x: e.clientX, y: e.clientY, cadrage: cadre(), region: e.target.getAttribute('data-region'), bouge: false };
    carte.setPointerCapture(e.pointerId);
  });
  carte.addEventListener('pointermove', function (e) {
    if (!prise) { return; }
    var dx = e.clientX - prise.x, dy = e.clientY - prise.y;
    if (!prise.bouge && Math.hypot(dx, dy) < 4) { return; }
    prise.bouge = true;
    carte.classList.add('glisse');
    var d = prise.cadrage;
    cadrage = { cx: d.cx - dx * d.e, cz: d.cz - dy * d.e, e: d.e };
    rendrePlan();
  });
  carte.addEventListener('pointerup', function () {
    if (prise && !prise.bouge && prise.region) { choisir(prise.region); }
    prise = null;
    carte.classList.remove('glisse');
  });
  carte.addEventListener('pointercancel', function () {
    prise = null;
    carte.classList.remove('glisse');
  });

  /* ---- Fiche ---- */

  function choisir(id) {
    if (!trouver(id)) { return; }
    choisie = id;
    $('#fiche').innerHTML = '';
    rendre();
    demander('select', { region: id });
  }

  function descend(id, ancetre) {
    var vus = {};
    for (var r = trouver(id); r && r.parent && !vus[r.parent]; r = trouver(r.parent)) {
      if (r.parent === ancetre) { return true; }
      vus[r.parent] = true;
    }
    return false;
  }

  function ongletGeneral(r) {
    var champs = '<div class="champ"><span>Priorité</span>' + (staff() && r.forme !== 'global'
      ? '<input type="number" step="1" id="priorite" value="' + Number(r.priorite) + '" aria-label="Priorité">'
      : '<span class="valeur">' + Number(r.priorite) + '</span>') + '</div>';
    champs += '<div class="champ"><span>Région parente</span>';
    if (staff() && r.forme !== 'global') {
      var parents = [''].concat(etat.regions.filter(function (p) {
        return p.id !== r.id && p.forme !== 'global' && !descend(p.id, r.id);
      }).map(function (p) { return p.id; }));
      if (r.parent && parents.indexOf(r.parent) < 0) { parents.push(r.parent); }
      champs += '<select id="parent" aria-label="Région parente">' + parents.map(function (p) {
        return '<option value="' + esc(p) + '"' + (p === (r.parent || '') ? ' selected' : '') + '>' + esc(p || 'aucune') + '</option>';
      }).join('') + '</select></div>';
    } else {
      champs += '<span>' + esc(r.parent || 'aucune') + '</span></div>';
    }
    if (r.forme === 'global') {
      return champs + '<p class="vide" style="margin-top:.8rem">Cette région couvre tout le monde.</p>';
    }
    var xs = r.points.map(function (p) { return p[0]; }), zs = r.points.map(function (p) { return p[1]; });
    var bord = r.forme === 'polygon' ? 1 : 0;
    champs += '<div class="champ"><span>Forme</span><span>'
      + (r.forme === 'polygon' ? 'polygone à ' + r.points.length + ' points' : 'pavé') + '</span></div>'
      + '<div class="champ"><span>Emprise au sol</span><span class="valeur">'
      + (Math.max.apply(null, xs) - Math.min.apply(null, xs) + bord) + ' × '
      + (Math.max.apply(null, zs) - Math.min.apply(null, zs) + bord) + ' blocs</span></div>'
      + '<div class="champ"><span>Hauteur</span><span class="valeur">de y ' + Number(r.y[0]) + ' à y ' + Number(r.y[1]) + '</span></div>';
    if (staff()) {
      champs += '<p style="margin-top:.8rem"><button type="button" class="secondaire" data-action="redefinir">'
        + 'Remplacer la forme par ma sélection WorldEdit</button></p>';
    }
    return champs;
  }

  function groupePersonnes(r, role, titre, liste, peut, vide) {
    var html = '<h3>' + titre + '</h3>';
    html += liste.length ? liste.map(function (p) {
      return '<div class="personne"><span class="tete">' + esc(Array.from(p.nom)[0] || '?') + '</span><span class="pseudo">'
        + esc(p.nom) + '</span>' + (peut ? '<button type="button" data-retirer="' + role + '" data-id="' + esc(p.id) + '">Retirer</button>' : '')
        + '</div>';
    }).join('') : '<p class="vide">' + vide + '</p>';
    if (peut) {
      html += '<form class="ajout" data-ajout="' + role + '"><input id="ajout-' + role + '" maxlength="16" autocomplete="off" spellcheck="false"'
        + ' placeholder="Pseudo du joueur" aria-label="Pseudo du joueur à ajouter aux ' + titre.toLowerCase() + '">'
        + '<button class="secondaire">Ajouter</button></form>';
    }
    return html;
  }
  function ongletPersonnes(r) {
    var html = groupePersonnes(r, 'owners', 'Propriétaires', r.proprios, staff(), 'Aucun propriétaire.')
      + groupePersonnes(r, 'members', 'Membres', r.membres, true, 'Aucun membre.');
    if (r.groupes.length) {
      html += '<h3>Groupes</h3><p class="vide">' + r.groupes.map(esc).join(', ') + '</p>';
    }
    return html;
  }

  function mot(v) {
    return MOTS[v] || '« ' + String(v) + ' »';
  }

  function segments(attribut, flag, choix, courant, desactive) {
    return '<span class="segments">' + choix.map(function (c) {
      return '<button type="button" ' + attribut + '="' + esc(flag) + '" data-v="' + esc(c[0]) + '" aria-pressed="'
        + (courant === c[0]) + '"' + (desactive ? ' disabled' : '') + '>' + c[1] + '</button>';
    }).join('') + '</span>';
  }

  function commandeFlag(id, nom, meta, regle) {
    var v = regle && regle.v !== undefined ? regle.v : '';
    if (meta.type === 'state') {
      return { droite: segments('data-etat', id, [['', 'Non réglé'], ['allow', 'Autorisé'], ['deny', 'Refusé']], v), dessous: '' };
    }
    if (meta.type === 'boolean') {
      return { droite: segments('data-etat', id, [['', 'Non réglé'], ['true', 'Oui'], ['false', 'Non']], v), dessous: '' };
    }
    if (meta.type === 'choice') {
      var choix = [''].concat(meta.choix || []);
      if (v && choix.indexOf(v) < 0) { choix.push(v); }
      return { droite: '', dessous: '<select id="flag-' + esc(id) + '" data-valeur="' + esc(id) + '" aria-label="' + esc(nom) + '">'
        + choix.map(function (c) {
          return '<option value="' + esc(c) + '"' + (c === v ? ' selected' : '') + '>' + esc(c || 'Non réglé') + '</option>';
        }).join('') + '</select>' };
    }
    if (meta.type === 'location') {
      return { droite: '<span><button type="button" class="secondaire" data-ici="' + esc(id) + '">Ici</button>'
        + (v ? ' <button type="button" class="lien" data-oter="' + esc(id) + '">Retirer</button>' : '') + '</span>',
        dessous: v ? '<p class="detail">' + esc(v) + '</p>' : '' };
    }
    var indication = meta.type === 'set' ? 'Valeurs séparées par des virgules'
      : meta.type === 'number' ? 'Un nombre' : 'Aucun texte';
    return { droite: '', dessous: '<input type="text" id="flag-' + esc(id) + '" data-valeur="' + esc(id) + '" maxlength="256" value="'
      + esc(v) + '" placeholder="' + indication + '" aria-label="' + esc(nom) + '" autocomplete="off" spellcheck="false">' };
  }

  function ligneRegle(flag, regle, acces) {
    var meta = types[flag.id];
    var nom = flag.nom, commande = { droite: '', dessous: '' }, detail = '';
    var posee = regle && regle.v !== undefined;
    if (acces) {
      /* Réglage d'accès d'un propriétaire : membres ou tout le monde. */
      commande.droite = segments('data-acces', flag.id, CHOIX_ACCES, acces.choix, acces.verrou);
      posee = acces.choix === 'everyone';
      detail = acces.verrou ? 'Verrouillé par le staff' : '';
    } else {
      commande = commandeFlag(flag.id, nom, meta, regle);
      if (!posee && regle && regle.herite) {
        detail = 'Hérité de ' + esc(regle.herite.de) + ' : ' + esc(mot(regle.herite.v));
      } else if (!posee) {
        detail = esc(flag.aide || 'Non réglé');
      } else if (flag.aide) {
        detail = esc(flag.aide);
      }
    }
    var pourQui = '';
    if (!acces && staff() && posee) {
      var courant = regle.groupe || meta.groupeDefaut || 'all';
      pourQui = '<select id="groupe-' + esc(flag.id) + '" data-groupe="' + esc(flag.id) + '" aria-label="' + esc(nom) + ' : pour qui">'
        + Object.keys(GROUPES).map(function (g) {
          return '<option value="' + g + '"' + (g === courant ? ' selected' : '') + '>' + GROUPES[g] + '</option>';
        }).join('') + '</select>';
    }
    return '<div class="regle' + (posee ? ' posee' : '') + '"><div class="ligne"><span class="libelle" title="' + esc(flag.id) + '">'
      + esc(nom) + '</span>' + commande.droite + '</div>' + commande.dessous + pourQui
      + (detail ? '<p class="detail">' + detail + '</p>' : '') + '</div>';
  }

  function lignesRegles() {
    var f = fiche();
    if (!f) { return '<p class="vide">Chargement…</p>'; }
    var q = rechercheRegle.toLowerCase(), html = '';
    var themes = window.CATALOGUE.themes.slice(), connus = {};
    themes.forEach(function (t) { t.flags.forEach(function (x) { connus[x.id] = true; }); });
    var autres = Object.keys(types).filter(function (id) { return !connus[id]; })
      .map(function (id) { return { id: id, nom: id }; });
    if (autres.length) { themes.push({ nom: 'Autres', flags: autres }); }
    themes.forEach(function (theme) {
      var lignes = theme.flags.filter(function (flag) {
        var regle = f.regles[flag.id], acces = !staff() && f.acces ? f.acces[flag.id] : null;
        if (staff() ? !types[flag.id] : !acces && !(types[flag.id] && MESSAGES[flag.id])) { return false; }
        if (posees && !(regle && regle.v !== undefined)) { return false; }
        return !q || (flag.nom + ' ' + flag.id).toLowerCase().indexOf(q) >= 0;
      });
      if (!lignes.length) { return; }
      html += '<h3>' + esc(theme.nom) + '</h3>' + lignes.map(function (flag) {
        return ligneRegle(flag, f.regles[flag.id], !staff() && f.acces ? f.acces[flag.id] : null);
      }).join('');
    });
    return html || '<p class="vide">Aucune règle ne correspond.</p>';
  }

  function ongletRegles() {
    return '<div class="filtres"><input type="search" id="chercheRegle" placeholder="Chercher une règle" aria-label="Chercher une règle"'
      + ' autocomplete="off" spellcheck="false" value="' + esc(rechercheRegle) + '">'
      + '<label><input type="checkbox" id="posees"' + (posees ? ' checked' : '') + '> Seulement celles réglées ici</label></div>'
      + '<div id="regles">' + lignesRegles() + '</div>';
  }

  function rendreFiche() {
    var r = trouver(choisie), aside = $('#fiche');
    if (!r) {
      aside.innerHTML = '<p class="vide">' + (etat.regions.length ? 'Choisissez une région.'
        : staff() ? 'Aucune région dans ce monde.' : 'Vous n’êtes propriétaire d’aucune région dans ce monde.') + '</p>';
      return;
    }
    var corps = aside.querySelector('.corps'), haut = corps ? corps.scrollTop : 0;
    var contenu = onglet === 'general' ? ongletGeneral(r) : onglet === 'personnes' ? ongletPersonnes(r) : ongletRegles();
    var situation = r.forme === 'global' ? 'Le monde entier' : r.ici ? 'Vous êtes dedans'
      : r.distance >= 0 ? 'Vous êtes à ' + Number(r.distance) + ' blocs' : 'Vous êtes dehors';
    aside.innerHTML = '<div class="fiche-tete" data-region-fiche="' + esc(r.id) + '"><h2>' + esc(r.id) + '</h2><p>' + situation + '</p><div class="onglets" role="tablist">'
      + [['general', 'Général'], ['personnes', 'Personnes (' + personnes(r).length + ')'], ['regles', 'Règles (' + Number(r.regles) + ')']]
        .map(function (o) {
          return '<button type="button" role="tab" data-onglet="' + o[0] + '" aria-selected="' + (onglet === o[0]) + '">' + o[1] + '</button>';
        }).join('') + '</div></div><div class="corps">' + contenu + '</div>'
      + (r.forme === 'global' ? '' : '<div class="pied"><button type="button" class="secondaire" data-action="voir"'
        + (r.distance < 0 || r.distance > PORTEE_F7 ? ' disabled title="Trop loin pour être affichée"' : '') + '>Voir en jeu</button>'
        + (staff() ? '<button type="button" class="secondaire" data-action="tp">M’y téléporter</button>'
          + '<button type="button" class="lien" data-action="supprimer">Supprimer la région</button>' : '') + '</div>');
    aside.querySelector('.corps').scrollTop = haut;
    /* Chaque champ retient sa région : une saisie validée pendant que la sélection change ne part pas vers une autre. */
    aside.querySelectorAll('input, select, form').forEach(function (e) { e.dataset.pour = r.id; });
  }

  /* ---- Boîtes de dialogue ---- */

  var validation = null;
  function ouvrirBoite(html, valider) {
    $('#boite').innerHTML = '<form id="formBoite">' + html + '</form>';
    validation = valider;
    $('#voile').hidden = false;
    var premier = $('#boite input, #boite button');
    if (premier) { premier.focus(); }
  }
  function fermerBoite() {
    $('#voile').hidden = true;
    $('#boite').innerHTML = '';
    validation = null;
  }

  function nouvelle() {
    ouvrirBoite('<h2>Nouvelle région</h2><p>Elle prend la forme de votre sélection WorldEdit.</p>'
      + '<div class="champ"><span>Nom</span><input id="nomNouvelle" required maxlength="64" autocomplete="off" spellcheck="false" placeholder="boulangerie" aria-label="Nom"></div>'
      + '<div class="champ"><span>Priorité</span><input id="prioNouvelle" type="number" step="1" value="0" aria-label="Priorité"></div>'
      + '<div class="actions"><button type="button" class="secondaire" data-action="annuler">Annuler</button>'
      + '<button class="principal">Créer la région</button></div>', function () {
      var nom = $('#nomNouvelle').value.trim();
      if (!nom) { return false; }
      demander('create', { region: nom, priorite: $('#prioNouvelle').value || '0' });
      return true;
    });
  }
  function supprimer() {
    var id = choisie;
    var enfants = etat.regions.filter(function (r) { return r.parent === id; }).map(function (r) { return r.id; });
    ouvrirBoite('<h2>Supprimer « ' + esc(id) + ' » ?</h2><p>La région, ses membres et ses règles seront effacés. Les blocs ne bougent pas.</p>'
      + (enfants.length ? '<p>Ses régions enfants (' + enfants.map(esc).join(', ') + ') seront conservées, sans parente.</p>' : '')
      + '<div class="actions"><button type="button" class="secondaire" data-action="annuler">Annuler</button>'
      + '<button class="danger">Supprimer la région</button></div>', function () {
      suppression = id;
      demander('delete', { region: id });
      return true;
    });
  }

  /* ---- Évènements ---- */

  document.addEventListener('click', function (e) {
    var b = e.target.closest('button');
    if (!b || b.disabled) { return; }
    var d = b.dataset;
    if (d.action === 'fermer') { demander('fermer'); }
    else if (d.action === 'annuler') { fermerBoite(); }
    else if (!etat) { return; }
    else if (d.region) { choisir(d.region); }
    else if (d.onglet) { onglet = d.onglet; $('#fiche').innerHTML = ''; rendreFiche(); }
    else if (d.zoom) { zoomer(Number(d.zoom)); }
    else if (d.action === 'recentrer') { cadrage = null; rendrePlan(); }
    else if (d.action === 'nouvelle') { nouvelle(); }
    else if (d.action === 'supprimer') { supprimer(); }
    else if (d.action === 'voir') { agir('voir'); }
    else if (d.action === 'tp') { agir('teleport'); }
    else if (d.action === 'redefinir') { agir('redefine'); }
    else if (d.retirer) { agir('remove_person', { role: d.retirer, id: d.id }); }
    else if (d.etat !== undefined) { agir('flag', d.v ? { flag: d.etat, valeur: d.v } : { flag: d.etat }); }
    else if (d.acces !== undefined) { agir('owner_access', { flag: d.acces, choix: d.v }); }
    else if (d.ici !== undefined) { agir('flag', { flag: d.ici, valeur: 'here' }); }
    else if (d.oter !== undefined) { agir('flag', { flag: d.oter }); }
  });

  document.addEventListener('input', function (e) {
    var t = e.target;
    if (t.id === 'recherche') {
      recherche = t.value;
      if (etat) { rendreListe(); }
    } else if (t.id === 'chercheRegle') {
      rechercheRegle = t.value;
      $('#regles').innerHTML = lignesRegles();
    } else if (t.id !== 'posees') {
      t.dataset.saisie = '1';
    }
  });

  document.addEventListener('change', function (e) {
    var t = e.target;
    if (t.id === 'monde') { demander('open', { monde: t.value }); return; }
    if (!etat) { return; }
    delete t.dataset.saisie;
    if (t.id === 'posees') { posees = t.checked; $('#regles').innerHTML = lignesRegles(); }
    else if (t.id === 'priorite') { agir('priority', { valeur: t.value }, t.dataset.pour); }
    else if (t.id === 'parent') { agir('parent', { valeur: t.value }, t.dataset.pour); }
    else if (t.dataset.valeur !== undefined) {
      var v = t.value.trim();
      agir('flag', v ? { flag: t.dataset.valeur, valeur: v } : { flag: t.dataset.valeur }, t.dataset.pour);
    } else if (t.dataset.groupe !== undefined) {
      var f = fiche(), regle = f && f.regles[t.dataset.groupe];
      if (regle && regle.v !== undefined) {
        agir('flag', { flag: t.dataset.groupe, groupe: t.value }, t.dataset.pour);
      }
    }
  });

  /* Une saisie abandonnée (valeur remise comme avant) ne déclenche aucun changement : la fiche reprend l'état reçu. */
  document.addEventListener('focusout', function (e) {
    var t = e.target;
    if (t.tagName === 'INPUT' && t.dataset.saisie && $('#fiche').contains(t)) {
      delete t.dataset.saisie;
      setTimeout(function () { if (etat && !enSaisie()) { rendre(); } }, 200);
    }
  });

  document.addEventListener('submit', function (e) {
    e.preventDefault();
    if (e.target.id === 'formBoite') {
      if (validation && validation()) { fermerBoite(); }
      return;
    }
    var role = e.target.dataset.ajout;
    if (!role) { return; }
    var champ = e.target.querySelector('input'), nom = champ.value.trim();
    if (!nom) { return; }
    agir('add_person', { role: role, nom: nom }, e.target.dataset.pour);
    champ.value = '';
    delete champ.dataset.saisie;
  });

  /* Entrée dans un champ de règle : le jeu n'envoie pas de caractère de retour, la page valide elle-même. */
  document.addEventListener('keydown', function (e) {
    var t = e.target;
    if (e.key !== 'Enter' || t.tagName !== 'INPUT') { return; }
    if (t.form) {
      e.preventDefault();
      t.form.requestSubmit();
    } else if (t.id === 'priorite' || t.dataset.valeur !== undefined) {
      e.preventDefault();
      t.blur();
    }
  });

  new ResizeObserver(function () { rendrePlan(); }).observe(carte);
  demander('open');
})();
