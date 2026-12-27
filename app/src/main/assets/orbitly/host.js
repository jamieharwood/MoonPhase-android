/* Hosts one Orbitly web card inside the Android WebView, using the web renderers unchanged. */
(function () {
  'use strict';

  var card = (location.search.match(/[?&]card=([^&]+)/) || [])[1] || '';
  var maximized = /[?&]max=1(?:&|$)/.test(location.search);
  var bridge = window.OrbitlyBridge;

  function bridgeText(name) {
    try { return bridge && bridge[name] ? String(bridge[name]()) : ''; }
    catch (e) { return ''; }
  }

  var originalFetch = window.fetch.bind(window);
  window.fetch = function (input) {
    var url = String(input && input.url ? input.url : input);
    var path = url.replace(/^https?:\/\/[^/]+/, '');
    var raw = '';
    if (path.indexOf('world-110m.json') !== -1) {
      return originalFetch('vendor/world-110m.json');
    }
    try { raw = bridge ? String(bridge.api(path) || '') : ''; } catch (e) { raw = ''; }
    if (!raw) {
      return Promise.resolve({
        ok: false, status: 404,
        json: function () { return Promise.resolve(null); },
        headers: { get: function () { return null; } }
      });
    }
    return Promise.resolve({
      ok: true, status: 200,
      json: function () { return Promise.resolve(JSON.parse(raw)); },
      headers: { get: function () { return null; } }
    });
  };

  function applyChrome() {
    var theme = bridgeText('theme') || 'dark';
    document.documentElement.setAttribute('data-theme', theme);
    if (bridgeText('night') === 'on') document.documentElement.setAttribute('data-night', 'on');
    var loc = bridgeText('locationJson');
    if (loc) {
      try { localStorage.setItem('orbitly.location', loc); } catch (e) {}
    }
    var moon = bridgeText('moonJson');
    if (moon) {
      try { window.ORBITLY_MOON = JSON.parse(moon); } catch (e) {}
    }
  }

  var SCRIPTS = {
    moon: ['i18n.js', 'flight.js', 'spaceart.js', 'moon-scene.js'],
    radiant: ['i18n.js', 'location.js', 'vendor/astronomy.browser.min.js', 'meteor-showers.js'],
    tides: ['i18n.js', 'location.js', 'tides.js'],
    tonight: ['i18n.js', 'location.js', 'vendor/astronomy.browser.min.js', 'tonight-sky.js', 'tonight.js'],
    solar: ['i18n.js', 'location.js', 'vendor/astronomy.browser.min.js', 'orrery-math.js', 'orrery.js'],
    swx: ['i18n.js', 'location.js', 'feeds.js'],
    'solar-activity': ['i18n.js', 'feeds.js', 'solar-activity.js'],
    near: ['i18n.js', 'vendor/satellite.min.js', 'near-earth-math.js', 'feeds.js', 'near-earth.js'],
    passes: ['i18n.js', 'location.js', 'vendor/astronomy.browser.min.js', 'vendor/satellite.min.js', 'feeds.js', 'sky-map.js', 'passes.js', 'sky-dome.js'],
    asteroids: ['i18n.js', 'encounter-math.js', 'encounter.js', 'feeds.js', 'small-bodies.js']
  };

  var IDS = {
    moon: 'card-moon', radiant: 'card-radiant', tides: 'card-tides', tonight: 'card-tonight',
    solar: 'card-solar', swx: 'swx', 'solar-activity': 'solar-activity', near: 'card-near',
    passes: 'card-passes', asteroids: 'card-asteroids'
  };

  function load(list, done) {
    var i = 0;
    function next() {
      if (i >= list.length) { done(); return; }
      var s = document.createElement('script');
      s.src = list[i++];
      s.onload = next;
      s.onerror = next;
      document.body.appendChild(s);
    }
    next();
  }

  function boot() {
    applyChrome();
    if (maximized) document.documentElement.setAttribute('data-max', '1');
    var id = IDS[card];
    var section = id && document.getElementById(id);
    if (section) {
      section.hidden = false;
      section.classList.add('is-host');
      if (maximized) section.classList.add('is-maximized');
    }
    load(SCRIPTS[card] || [], function () {
      if (card === 'near' && window.OrbitlyFeeds) {
        OrbitlyFeeds.poll('/api/satellites/elements', {
          intervalMs: 6 * 60 * 60 * 1000,
          onData: function () {},
          onError: function () {}
        });
      }
      window.dispatchEvent(new Event('resize'));
      document.dispatchEvent(new CustomEvent('orbitly:card-layout', { detail: { id: id, maximized: maximized } }));
      requestAnimationFrame(function () { window.dispatchEvent(new Event('resize')); });
      if (card === 'tides' || maximized) {
        var kicks = 0;
        (function kick() {
          window.dispatchEvent(new Event('resize'));
          document.dispatchEvent(new CustomEvent('orbitly:card-layout', { detail: { id: id, maximized: maximized } }));
          if (++kicks < 8) setTimeout(kick, 120);
        })();
      }
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
