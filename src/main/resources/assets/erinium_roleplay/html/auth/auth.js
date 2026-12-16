/*
 * Page de connexion. Le jeu envoie l'état (phase, pseudo, temps restant, dernier résultat) accompagné des textes déjà
 * traduits dans la langue du joueur (« strings »). La page n'a aucun texte à elle et ne décide de rien : elle affiche,
 * et transmet ce que le joueur tape. Les mots de passe ne sont gardés nulle part : les champs sont vidés à l'envoi.
 */
(function () {
  'use strict';

  var $ = function (s) { return document.querySelector(s); };
  var T = {};
  var state = null, shown = '', busy = false, revealed = false, remaining = 0, clock = null;

  var inputs = [$('#input-1'), $('#input-2'), $('#input-3')];
  var rows = [$('#row-1'), $('#row-2'), $('#row-3')];
  var labels = [$('#label-1'), $('#label-2'), $('#label-3')];

  /* Un texte reçu, avec ses {variables} remplacées ; une clé inconnue s'affiche telle quelle (défaut visible). */
  function text(key, vars) {
    var raw = T[key] === undefined ? key : T[key];
    return raw.replace(/\{(\w+)\}/g, function (m, name) { return vars && vars[name] !== undefined ? vars[name] : m; });
  }

  function note(message, info) {
    var n = $('#note');
    n.textContent = message || '';
    n.classList.toggle('info', !!info);
  }

  function request(action, first, second) {
    if (typeof window.cefQuery !== 'function') { note(text('auth.page.offline')); return false; }
    window.cefQuery({
      request: JSON.stringify({ a: action, p: first || '', s: second || '' }),
      onFailure: function () { busy = false; refresh(); note(text('auth.page.offline')); }
    });
    return true;
  }

  function refresh() {
    $('#submit').disabled = busy;
  }

  /* Ce que la phase change : titre, champs, aide, mention de réinitialisation, bouton fermer. */
  function layout(s) {
    var phase = s.phase, free = !!s.free;
    var fields = { register: ['auth.page.field.password', 'auth.page.field.confirm'],
      login: ['auth.page.field.password'],
      change: ['auth.page.field.current', 'auth.page.field.new', 'auth.page.field.confirm'], blocked: [] }[phase] || [];
    $('#title').textContent = text('auth.page.title.' + phase);
    $('#plate').textContent = s.name;
    $('#plate').setAttribute('aria-label', text('auth.page.account', { name: s.name }));
    $('#intro').textContent = text(phase === 'change' && free ? 'auth.page.intro.change_free' : 'auth.page.intro.' + phase);
    for (var i = 0; i < inputs.length; i++) {
      rows[i].hidden = i >= fields.length;
      labels[i].textContent = i < fields.length ? text(fields[i]) : '';
      inputs[i].value = '';
    }
    $('#reveal').hidden = fields.length === 0;
    $('#hint').hidden = phase !== 'register' && phase !== 'change';
    $('#hint').textContent = text('auth.page.hint.rules', { min: s.min });
    $('#forgot').hidden = phase !== 'login';
    $('#forgot').textContent = text('auth.page.forgot');
    $('#quit').hidden = free;
    $('#quit').textContent = text('auth.page.quit');
    $('#close').hidden = !free;
    $('#close').textContent = text('auth.page.close');
    $('#submit').hidden = fields.length === 0;
    $('#submit').textContent = text('auth.page.submit.' + phase);
    setReveal(revealed);
    $('#panel').hidden = false;
    if (fields.length > 0) { inputs[0].focus(); }
  }

  function setReveal(on) {
    revealed = on;
    inputs.forEach(function (input) { input.type = on ? 'text' : 'password'; });
    $('#reveal').setAttribute('aria-pressed', on ? 'true' : 'false');
    $('#reveal').textContent = text(on ? 'auth.page.hide' : 'auth.page.show');
  }

  function showResult(result) {
    if (!result || result === 'OK') { note(''); return; }
    note(text('auth.page.result.' + result, { min: state.min }), result === 'MUST_CHANGE');
  }

  function drawClock() {
    var el = $('#clock');
    el.hidden = !!(state && state.free) || !state;
    if (el.hidden) { return; }
    var seconds = Math.max(0, remaining), pad = seconds % 60 < 10 ? '0' : '';
    el.textContent = text('auth.page.timer', { time: Math.floor(seconds / 60) + ':' + pad + (seconds % 60) });
    el.classList.toggle('urgent', seconds <= 30);
  }

  function receive(s) {
    T = s.strings || {};
    document.documentElement.lang = s.lang || 'en';
    var key = s.phase + '|' + !!s.free;
    state = s;
    if (key !== shown) { shown = key; layout(s); }
    busy = false;
    refresh();
    showResult(s.result);
    remaining = s.remaining || 0;
    drawClock();
    if (!clock) {
      clock = setInterval(function () { remaining -= 1; drawClock(); }, 1000);
    }
  }

  function submit(event) {
    event.preventDefault();
    if (busy || !state) { return; }
    var phase = state.phase, first = inputs[0].value, second = inputs[1].value, third = inputs[2].value;
    if (first === '' || (phase !== 'login' && second === '')) { return; }
    var repeated = phase === 'register' ? first === second : phase !== 'change' || second === third;
    if (!repeated) { note(text('auth.page.result.MISMATCH')); return; }
    busy = true;
    refresh();
    note(text('auth.page.working'), true);
    inputs.forEach(function (input) { input.value = ''; });
    if (!request(phase, first, phase === 'login' ? '' : second)) { busy = false; refresh(); }
  }

  $('#form').addEventListener('submit', submit);
  /* Sous MCEF, Entrée n'envoie pas de caractère « retour chariot » : la validation implicite du formulaire ne part
     pas. On écoute la touche elle-même, comme le fait le cadastre. */
  $('#form').addEventListener('keydown', function (event) {
    if (event.key === 'Enter' && event.target.tagName === 'INPUT') { submit(event); }
  });

  $('#reveal').addEventListener('click', function () { setReveal(!revealed); });
  $('#close').addEventListener('click', function () { request('close'); });
  $('#quit').addEventListener('click', function () { request('quit'); });

  window.erinium = { recevoir: receive };

  /* Le jeu ne peut pousser l'état qu'une fois la page chargée : elle le réclame. */
  request('ready');
})();
