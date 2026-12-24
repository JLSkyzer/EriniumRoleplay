'use strict';
/*
 * La page des personnages : création, retouche, choix et carte d'identité. Elle n'a aucun texte : le jeu envoie les clés
 * character.* traduites. Elle ne décide de rien : le serveur rejuge tout ce qu'elle demande.
 */
(function () {
  var root = document.getElementById('root');
  var S = {};            // clés traduites
  var data = null;       // dernier état envoyé par le jeu
  var look = null;       // apparence en cours
  var who = { first_name: '', last_name: '', day: '', month: '', year: '', birth_place: '', height: 175 };
  var tab = 'body';
  var step = 'appearance';
  var error = '';
  var waiting = false;

  var TABS = ['body', 'face', 'hair', 'facial', 'details'];
  var CATEGORY_FIELD = { body: 'body', underwear: 'underwear', eyes: 'eyes', nose: 'nose', mouth: 'mouth', brows: 'brows' };

  function send(message) {
    if (window.cefQuery) {
      window.cefQuery({ request: JSON.stringify(message), onSuccess: function () {}, onFailure: function () {} });
    }
  }

  function t(key) {
    var text = S['character.' + key];
    if (text === undefined) { return key; }
    var args = arguments;
    var next = 1;
    return text.replace(/%(\d\$)?s/g, function (m, index) {
      return args[index ? parseInt(index, 10) : next++];
    });
  }

  function optionName(category, id) {
    return t('option.' + category + '.' + id.split('/').join('.'));
  }

  /* ---------------------------------------------------------------- éléments */

  function el(tag, attributes, children) {
    var node = document.createElement(tag);
    Object.keys(attributes || {}).forEach(function (key) {
      var value = attributes[key];
      if (value === undefined || value === false || value === null) { return; }
      if (key === 'text') { node.textContent = value; }
      else if (key.indexOf('on') === 0) { node.addEventListener(key.slice(2), value); }
      else { node.setAttribute(key, value === true ? '' : value); }
    });
    (children || []).forEach(function (child) { if (child) { node.appendChild(child); } });
    return node;
  }

  function svg(markup) {
    var holder = document.createElement('div');
    holder.innerHTML = markup;
    return holder.firstChild;
  }

  /* ---------------------------------------------------------------- catalogue */

  function ids(category, sex) {
    return data.catalog[category].filter(function (o) { return o.layers[sex]; }).map(function (o) { return o.id; });
  }

  function hairIds(slot, sex) {
    return data.catalog.hair.filter(function (h) { return h.slot === slot && h.sexes.indexOf(sex) >= 0; })
      .map(function (h) { return h.id; });
  }

  /* Comme Catalog.normalize côté serveur : une valeur que ce sexe n'a pas revient au défaut. */
  function normalize() {
    var sex = look.sex;
    var palettes = data.catalog.palettes;
    function pick(value, list) { return list.indexOf(value) >= 0 ? value : list[0]; }
    function optional(value, list) { return list.indexOf(value) >= 0 ? value : ''; }
    Object.keys(CATEGORY_FIELD).forEach(function (c) { look[c] = pick(look[c], ids(c, sex)); });
    look.details = ids('details', sex).filter(function (d) { return look.details.indexOf(d) >= 0; });
    look.hair = optional(look.hair, hairIds('hair', sex));
    look.beard = optional(look.beard, hairIds('beard', sex));
    look.mustache = optional(look.mustache, hairIds('mustache', sex));
    look.skin = pick(look.skin, palettes.skin);
    look.iris = pick(look.iris, palettes.iris);
    look.hair_color = pick(look.hair_color, palettes.hair);
    look.underwear_color = pick(look.underwear_color, palettes.cloth);
  }

  function choose(field, value) {
    look[field] = value;
    if (field === 'sex') {
      var hairs = hairIds('hair', value);
      if (hairs.indexOf(look.hair) < 0) { look.hair = hairs[0] || ''; }
    }
    normalize();
    send({ a: 'preview', appearance: look });
    render();
  }

  /* ---------------------------------------------------------------- contrôles */

  function group(title, content, value) {
    return el('section', { class: 'group' }, [
      el('h2', { text: title }, value ? [el('span', { text: value })] : []),
      content
    ]);
  }

  function pills(field, values, label) {
    return el('div', { class: 'pills' }, values.map(function (v) {
      return el('button', { type: 'button', class: look[field] === v ? 'on' : '', text: label(v),
        onclick: function () { choose(field, v); } });
    }));
  }

  function swatches(field, palette, optional) {
    var list = data.catalog.palettes[palette].slice();
    if (optional) { list.unshift(''); }
    return el('div', { class: 'swatches' }, list.map(function (color) {
      return el('button', {
        type: 'button',
        class: 'swatch' + (color ? '' : ' none') + (look[field] === color ? ' on' : ''),
        style: color ? 'background-color:' + color : undefined,
        'aria-label': color || t('none'),
        onclick: function () { choose(field, color); }
      });
    }));
  }

  function choices(field, category, list, optional) {
    var all = optional ? [''].concat(list) : list;
    return el('div', { class: 'choices' }, all.map(function (id) {
      var name = id ? optionName(category, id) : t('none');
      var image = id ? el('img', { src: 'thumb/' + category + '/' + id + (category === 'hair' ? '' : '_' + look.sex) + '.png', alt: '' }) : null;
      return el('button', { type: 'button', class: 'choice' + (look[field] === id ? ' on' : ''),
        onclick: function () { choose(field, id); } }, [image, el('span', { text: name })]);
    }));
  }

  function toggles() {
    return el('div', { class: 'pills' }, ids('details', look.sex).map(function (id) {
      var on = look.details.indexOf(id) >= 0;
      return el('button', { type: 'button', class: on ? 'on' : '', text: optionName('details', id), onclick: function () {
        choose('details', on ? look.details.filter(function (d) { return d !== id; }) : look.details.concat(id));
      } });
    }));
  }

  function graySlider() {
    var value = el('span', { text: look.gray + ' %' });
    var input = el('input', { type: 'range', min: 0, max: 100, step: 5, value: look.gray,
      oninput: function () {
        look.gray = parseInt(this.value, 10);
        value.textContent = look.gray + ' %';
        send({ a: 'preview', appearance: look });
      } });
    return el('section', { class: 'group' }, [el('h2', { text: t('field.gray') }, [value]), input]);
  }

  function tabContent() {
    var sex = look.sex;
    switch (tab) {
      case 'body':
        return [
          group(t('field.sex'), pills('sex', ['m', 'f'], function (v) { return t('sex.' + v); })),
          group(t('field.body'), choices('body', 'body', ids('body', sex))),
          group(t('field.skin'), swatches('skin', 'skin'))
        ];
      case 'face':
        return [
          group(t('field.eyes'), choices('eyes', 'eyes', ids('eyes', sex))),
          group(t('field.iris'), swatches('iris', 'iris')),
          group(t('field.brows'), choices('brows', 'brows', ids('brows', sex))),
          group(t('field.nose'), choices('nose', 'nose', ids('nose', sex))),
          group(t('field.mouth'), choices('mouth', 'mouth', ids('mouth', sex)))
        ];
      case 'hair':
        return [
          group(t('field.hair'), choices('hair', 'hair', hairIds('hair', sex), true)),
          group(t('field.hair_color'), swatches('hair_color', 'hair')),
          graySlider(),
          group(t('field.streaks'), swatches('streaks', 'hair', true))
        ];
      case 'facial':
        if (!hairIds('beard', sex).length && !hairIds('mustache', sex).length) {
          return [el('p', { class: 'note', text: t('hint.no_facial') })];
        }
        return [
          group(t('field.beard'), choices('beard', 'hair', hairIds('beard', sex), true)),
          group(t('field.mustache'), choices('mustache', 'hair', hairIds('mustache', sex), true))
        ];
      default:
        return [
          group(t('field.details'), toggles()),
          group(t('field.underwear'), choices('underwear', 'underwear', ids('underwear', sex))),
          group(t('field.underwear_color'), swatches('underwear_color', 'cloth'))
        ];
    }
  }

  /* ---------------------------------------------------------------- carte */

  var SEAL = '<svg viewBox="0 0 48 48" aria-hidden="true"><circle cx="24" cy="24" r="22" fill="none" stroke="#dcab4a" stroke-width="2"/>'
    + '<circle cx="24" cy="24" r="17" fill="none" stroke="#dcab4a" stroke-width=".8" stroke-dasharray="2 2"/>'
    + '<path d="M9 31l9-13 5 7 4-5 12 11z" fill="#e2795f"/><path d="M10 34c5-3 8 2 14 0s8-3 14-1" fill="none" stroke="#63c3d4" stroke-width="2.4" stroke-linecap="round"/>'
    + '<circle cx="31" cy="14" r="3" fill="#dcab4a"/></svg>';

  /* Guillochis : des sinusoïdes déphasées, comme le fond de sécurité d'une vraie carte. */
  function guilloche() {
    var paths = '';
    for (var k = 0; k < 16; k++) {
      var d = 'M0 ' + (60 + k * 13);
      for (var x = 0; x <= 540; x += 6) {
        var y = 60 + k * 13 + Math.sin(x / 34 + k * .55) * 12 + Math.sin(x / 13 - k * .3) * 3;
        d += ' L' + x + ' ' + y.toFixed(1);
      }
      paths += '<path d="' + d + '" fill="none" stroke="' + (k % 2 ? '#2b93a6' : '#c9806a') + '" stroke-opacity=".22" stroke-width="1"/>';
    }
    return paths;
  }

  /* Fond de la carte, percé à l'emplacement de la photo (viewBox 540 x 340.5, soit le format ID-1). */
  function cardBack() {
    var hole = 'M22 75h146v177H22z';
    return svg('<svg class="back" viewBox="0 0 540 340.5" preserveAspectRatio="none" aria-hidden="true">'
      + '<defs><clipPath id="paper"><path clip-rule="evenodd" d="M0 0H540V340.5H0z ' + hole + '"/></clipPath>'
      + '<linearGradient id="holo" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#63c3d4"/><stop offset=".5" stop-color="#e8c6f0"/><stop offset="1" stop-color="#dcab4a"/></linearGradient></defs>'
      + '<g clip-path="url(#paper)"><rect width="540" height="340.5" fill="#dde6e5"/>' + guilloche()
      + '<rect width="540" height="56" fill="#17303c"/><rect y="56" width="540" height="5" fill="#dcab4a"/>'
      + '<circle cx="478" cy="236" r="30" fill="url(#holo)" opacity=".55"/><circle cx="478" cy="236" r="21" fill="none" stroke="#fff" stroke-opacity=".8" stroke-dasharray="3 3"/>'
      + '<rect y="265" width="540" height="75.5" fill="#f4f7f6" fill-opacity=".86"/></g>'
      + '<rect x="21" y="74" width="148" height="179" fill="none" stroke="#17303c" stroke-opacity=".45" stroke-width="2"/></svg>');
  }

  function plain(text) {
    return text.normalize('NFD').replace(/[̀-ͯ]/g, '').toUpperCase().replace(/[^A-Z0-9]+/g, '<');
  }

  /* Les deux lignes lisibles par machine, sur 30 caractères, construites des champs de la carte. */
  function mrz(card) {
    function pad(s) { return (s + '<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<').slice(0, 30); }
    var birth = card.birth_date ? card.birth_date.slice(2).split('-').join('') : '';
    return pad('IDCRV' + plain(card.last_name || '') + '<<' + plain(card.first_name || '')) + '\n'
      + pad(plain(card.number || '') + '<' + birth + (card.sex || '').toUpperCase());
  }

  function frenchDate(iso) {
    if (!iso) { return ''; }
    var p = iso.split('-');
    return data.lang === 'en' ? iso : p[2] + '.' + p[1] + '.' + p[0];
  }

  function cardElement(card, photoKey) {
    function entry(label, value, wide, id) {
      return el('div', { class: wide ? 'wide' : '' }, [el('dt', { text: label }), el('dd', { id: id, text: value })]);
    }
    return el('div', { class: 'card' }, [
      cardBack(),
      el('header', {}, [el('div', {}, [el('strong', { text: t('card.title') }), el('span', { text: t('card.authority') })]),
        el('b', { text: card.number || '' })]),
      el('div', { class: 'photo', 'data-portrait': photoKey, 'data-focus': 'photo' }),
      el('dl', {}, [
        entry(t('identity.last_name'), (card.last_name || '').toUpperCase(), true, 'c-last'),
        entry(t('identity.first_name'), card.first_name || '', true, 'c-first'),
        entry(t('card.born'), frenchDate(card.birth_date), false, 'c-born'),
        entry(t('identity.birth_place'), card.birth_place || '', false, 'c-place'),
        entry(t('identity.height'), card.height ? card.height + ' cm' : '', false, 'c-height'),
        entry(t('card.sex'), card.sex ? t('sex.' + card.sex) : '', false, 'c-sex')
      ]),
      el('div', { class: 'mrz', id: 'c-mrz', text: mrz(card) })
    ]);
  }

  function isoDate() {
    if (who.year.length !== 4 || !who.month || !who.day) { return ''; }
    return who.year + '-' + ('0' + who.month).slice(-2) + '-' + ('0' + who.day).slice(-2);
  }

  function draft() {
    return { first_name: who.first_name, last_name: who.last_name, birth_date: isoDate(), birth_place: who.birth_place,
      height: who.height, sex: look.sex, number: '' };
  }

  function refreshCard() {
    var card = draft();
    var set = function (id, value) { var n = document.getElementById(id); if (n) { n.textContent = value; } };
    set('c-last', card.last_name.toUpperCase());
    set('c-first', card.first_name);
    set('c-born', frenchDate(card.birth_date));
    set('c-place', card.birth_place);
    set('c-height', card.height + ' cm');
    set('c-mrz', mrz(card));
    var submit = document.getElementById('submit');
    if (submit) { submit.disabled = !complete() || waiting; }
  }

  function complete() {
    return who.first_name.trim().length >= 2 && who.last_name.trim().length >= 2 && isoDate() !== ''
      && who.birth_place.trim().length >= 2;
  }

  /* ---------------------------------------------------------------- formulaire */

  function field(key, inputs, extra) {
    return el('label', { class: 'field' + (error === key ? ' bad' : '') }, [
      el('span', { text: t('identity.' + key) }, extra ? [extra] : [])
    ].concat(inputs));
  }

  function textInput(name, max, placeholder, digits) {
    return el('input', { type: 'text', id: 'f-' + name, value: who[name], maxlength: max, spellcheck: 'false',
      autocomplete: 'off', placeholder: placeholder,
      oninput: function () {
        if (digits) { this.value = this.value.replace(/\D/g, ''); }
        who[name] = this.value;
        if (digits && this.value.length === max) {
          var next = { day: 'f-month', month: 'f-year' }[name];
          if (next) { document.getElementById(next).focus(); }
        }
        refreshCard();
      },
      onkeydown: function (e) { if (e.key === 'Enter') { submit(); } } });
  }

  function identityForm() {
    var height = el('span', { text: who.height + ' cm' });
    return [
      field('first_name', [textInput('first_name', 24)]),
      field('last_name', [textInput('last_name', 24)]),
      field('birth_date', [el('div', { class: 'date' }, [
        textInput('day', 2, t('identity.day'), true),
        textInput('month', 2, t('identity.month'), true),
        textInput('year', 4, t('identity.year'), true)])]),
      field('birth_place', [textInput('birth_place', 30)]),
      field('height', [el('input', { type: 'range', min: 140, max: 210, value: who.height, oninput: function () {
        who.height = parseInt(this.value, 10);
        height.textContent = who.height + ' cm';
        refreshCard();
      } })], height),
      el('p', { class: 'note', text: t('identity.rules') })
    ];
  }

  function submit() {
    if (waiting || !complete()) { return; }
    waiting = true;
    error = '';
    send({ a: 'create', appearance: look, identity: { first_name: who.first_name.trim(), last_name: who.last_name.trim(),
      birth_date: isoDate(), birth_place: who.birth_place.trim(), height: who.height } });
    render();
  }

  /* ---------------------------------------------------------------- écrans */

  function top(steps) {
    return el('header', { class: 'top' }, [
      el('div', { class: 'brand' }, [svg(SEAL), el('div', {}, [
        el('h1', { text: t('page.title') }), el('p', { text: t('card.authority') })])]),
      steps ? el('ol', { class: 'steps' }, ['appearance', 'identity'].map(function (name, i) {
        return el('li', { class: step === name ? 'now' : '' }, [el('b', { text: i + 1 }), el('span', { text: t('step.' + name) })]);
      })) : null
    ]);
  }

  function button(cls, key, action, disabled, id) {
    return el('button', { type: 'button', class: cls, text: t('action.' + key), onclick: action, disabled: disabled, id: id });
  }

  function message() {
    return error ? el('div', { class: 'error', role: 'alert' }, [el('span', { text: t('error.' + error) })]) : null;
  }

  function stage() {
    var node = el('div', { class: 'stage', 'data-portrait': 'me', 'data-focus': tab === 'face' || tab === 'facial' ? 'face' : tab === 'hair' ? 'head' : 'body' });
    var last = null;
    node.addEventListener('mousedown', function (e) { last = e.clientX; });
    window.onmouseup = function () { last = null; };
    window.onmousemove = function (e) {
      if (last !== null && e.clientX !== last) {
        send({ a: 'turn', dx: e.clientX - last });
        last = e.clientX;
      }
    };
    node.addEventListener('wheel', function (e) { send({ a: 'zoom', d: e.deltaY < 0 ? 1 : -1 }); });
    return node;
  }

  function editor() {
    var editing = data.phase === 'edit';
    var parts = [top(!editing)];
    if (step === 'appearance') {
      var tabs = el('nav', { class: 'tabs' }, TABS.map(function (name) {
        return el('button', { type: 'button', class: tab === name ? 'on' : '', text: t('tab.' + name),
          onclick: function () { tab = name; render(); } });
      }));
      parts.push(el('aside', { class: 'panel' }, [tabs, el('div', { class: 'scroll', id: 'scroll-' + tab }, tabContent())]));
      parts.push(stage());
      parts.push(el('p', { class: 'turn-hint', text: error ? '' : t('hint.turn') }));
      var actions = [button('secondary', 'random', function () { send({ a: 'random', sex: look.sex }); })];
      if (editing) {
        actions.push(button('secondary', 'cancel', function () { send({ a: 'cancel' }); }));
        actions.push(button('primary', 'save', function () { waiting = true; send({ a: 'edit', appearance: look }); }, waiting));
      } else {
        if (data.characters.length) { actions.push(button('secondary', 'back', function () { send({ a: 'back' }); })); }
        else { actions.push(button('secondary', 'quit', function () { send({ a: 'quit' }); })); }
        actions.push(button('primary', 'continue', function () { step = 'identity'; error = ''; render(); }));
      }
      parts.push(el('div', { class: 'actions' }, actions));
    } else {
      parts.push(el('aside', { class: 'panel' }, [el('div', { class: 'scroll', id: 'scroll-identity' }, identityForm()
        .concat(el('p', { class: 'note', text: t('hint.permanent') })))]));
      parts.push(el('div', { class: 'card-slot' }, [cardElement(draft(), 'me')]));
      parts.push(el('div', { class: 'actions' }, [
        button('secondary', 'back', function () { step = 'appearance'; error = ''; render(); }),
        button('primary', 'create', submit, !complete() || waiting, 'submit')
      ]));
    }
    parts.push(message());
    return parts;
  }

  function selection() {
    var people = data.characters.map(function (c) {
      return el('button', { type: 'button', class: 'person', onclick: function () {
        if (!waiting) { waiting = true; send({ a: 'select', id: c.id }); }
      } }, [
        el('div', { class: 'portrait', 'data-portrait': c.id, 'data-focus': 'body' }),
        el('div', { class: 'label' }, [el('strong', { text: c.first_name + ' ' + c.last_name }), el('small', { text: c.number })])
      ]);
    });
    if (data.characters.length < data.slots) {
      people.push(el('button', { type: 'button', class: 'person add', onclick: function () { send({ a: 'new' }); } },
        [el('b', { text: '+' }), el('span', { text: t('action.new') })]));
    }
    return [top(false), el('div', { class: 'veil' }, [
      el('h2', { text: t('select.title') }),
      el('div', { class: 'people' }, people),
      el('p', { class: 'shown-by', text: t('select.slots', data.characters.length, data.slots) }),
      button('secondary', 'quit', function () { send({ a: 'quit' }); })
    ]), message()];
  }

  function viewing() {
    var card = data.card;
    card.sex = card.appearance.sex;
    return [el('div', { class: 'veil' }, [
      data.shown ? el('p', { class: 'shown-by', text: t('card.shown_to_you') }) : null,
      cardElement(card, 'card'),
      button('primary', 'close', function () { send({ a: 'close' }); })
    ])];
  }

  /* Dit au jeu où dessiner chaque personnage (pixels de la page). */
  function reportViews() {
    var views = Array.prototype.map.call(document.querySelectorAll('[data-portrait]'), function (node) {
      var r = node.getBoundingClientRect();
      return { key: node.getAttribute('data-portrait'), focus: node.getAttribute('data-focus'),
        rect: [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)] };
    });
    send({ a: 'view', views: views });
  }

  function render() {
    var scrolled = root.querySelector('.scroll');
    var keep = scrolled ? { id: scrolled.id, top: scrolled.scrollTop } : null;
    var focused = document.activeElement && document.activeElement.id;
    root.textContent = '';
    var parts = data.phase === 'card' ? viewing() : data.phase === 'select' ? selection() : editor();
    parts.forEach(function (part) { if (part) { root.appendChild(part); } });
    if (keep) {
      var next = document.getElementById(keep.id);
      if (next) { next.scrollTop = keep.top; }
    }
    if (focused && document.getElementById(focused)) { document.getElementById(focused).focus(); }
    // Deux images plus tard : la page est peinte avant que le jeu déplace le personnage, qui sinon apparaît un instant à
    // sa nouvelle place par-dessus l'ancienne page.
    requestAnimationFrame(function () { requestAnimationFrame(reportViews); });
  }

  window.erinium = {
    recevoir: function (message) {
      if (message.random) {
        look = message.random;
        send({ a: 'preview', appearance: look });
        render();
        return;
      }
      var entering = !data || data.phase !== message.phase;
      data = message;
      S = message.strings;
      document.documentElement.lang = message.lang;
      error = message.error || '';
      waiting = false;
      if (entering) {
        look = message.appearance || null;
        step = 'appearance';
        tab = 'body';
      }
      if (look === null && message.initial) { look = message.initial; }
      /* Un nom refusé renvoie à l'identité ; une apparence refusée à l'apparence. */
      if (error === 'appearance') { step = 'appearance'; }
      else if (error) { step = 'identity'; }
      render();
    }
  };

  window.addEventListener('resize', function () { if (data) { requestAnimationFrame(reportViews); } });
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Enter' && data && data.phase === 'card') { send({ a: 'close' }); }
  });
  send({ a: 'ready' });
})();
