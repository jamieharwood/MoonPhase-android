/* Moon scene extracted from the web app.js drawing routines. */
(function () {
'use strict';

  function cssVar(name, fallback) {
    var value = getComputedStyle(document.body).getPropertyValue(name).trim();
    return value || fallback;
  }
  function t(key) {
    if (window.I18n && typeof I18n.t === 'function') return I18n.t.apply(I18n, arguments);
    return key;
  }
  function phaseLabel(name) { return name; }
  // ── Animated moon graphic ─────────────────────────────────────────────────
  var GRAPHIC_KEY = 'moonphase-graphic';
  var SYNODIC_DAYS = 29.530588853;
  var KNOWN_NEW_MOON_JD = 2451550.1;
  var moonCanvas = document.getElementById('moon-canvas');
  var moonCtx = moonCanvas ? moonCanvas.getContext('2d') : null;
  var phaseOffset = 0;
  var moonPhaseLabel = '';

  function mulberry32(seed) {
    var a = seed >>> 0;
    return function () {
      a = (a + 0x6D2B79F5) >>> 0;
      var t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  var moonRand = mulberry32(0x5eed);
  var moonCraters = [];
  var moonMaria = [];
  var moonStars = [];
  var featureIndex;
  for (featureIndex = 0; featureIndex < 36; featureIndex++) {
    moonCraters.push({
      lon: moonRand() * Math.PI * 2,
      lat: (moonRand() - 0.5) * Math.PI * 0.82,
      r: 0.018 + moonRand() * 0.055,
      shade: 0.72 + moonRand() * 0.28
    });
  }
  for (featureIndex = 0; featureIndex < 5; featureIndex++) {
    moonMaria.push({
      lon: moonRand() * Math.PI * 2,
      lat: (moonRand() - 0.5) * Math.PI * 0.55,
      r: 0.12 + moonRand() * 0.16
    });
  }
  for (featureIndex = 0; featureIndex < 42; featureIndex++) {
    moonStars.push({
      x: moonRand(),
      y: moonRand(),
      s: 0.4 + moonRand() * 1.4,
      p: moonRand() * Math.PI * 2,
      v: 0.6 + moonRand() * 1.8
    });
  }

  function julianDayNumber(date) {
    var day = date.getUTCDate();
    var month = date.getUTCMonth() + 1;
    var year = date.getUTCFullYear();
    var a = Math.floor((14 - month) / 12);
    var y = year + 4800 - a;
    var m = month + 12 * a - 3;
    return day + Math.floor((153 * m + 2) / 5) + 365 * y + Math.floor(y / 4) - Math.floor(y / 100) + Math.floor(y / 400) - 32045;
  }

  function wrapPhase(fraction) {
    fraction = fraction % 1;
    if (fraction < 0) fraction += 1;
    return fraction;
  }

  function epochPhase(date) {
    var frac = (date.getUTCHours() + date.getUTCMinutes() / 60 + date.getUTCSeconds() / 3600 + date.getUTCMilliseconds() / 3600000) / 24;
    var jd = julianDayNumber(date) - 0.5 + frac;
    return wrapPhase((jd - KNOWN_NEW_MOON_JD) / SYNODIC_DAYS);
  }

  function phaseFromSnapshot(data) {
    if (!data) return null;
    var illum = data.moonIlluminationPercent;
    var age = typeof data.moonAgeDays === 'number' ? data.moonAgeDays : null;
    // Northern hemisphere, matching NASA: waxing lights the right limb, waning the left.
    // Age is days since new moon, so it — not the phase name — decides which limb is lit.
    // Illumination sets the terminator width (a gibbous is more than half lit, a crescent less).
    if (typeof illum === 'number') {
      var c = 1 - 2 * (Math.max(0, Math.min(100, illum)) / 100);
      c = Math.max(-1, Math.min(1, c));
      var fromNew = Math.acos(c) / (2 * Math.PI);
      var waning = age != null ? age > SYNODIC_DAYS / 2 : waningName(data.moonPhaseName);
      return waning ? wrapPhase(1 - fromNew) : fromNew;
    }
    if (age != null) return wrapPhase(age / SYNODIC_DAYS);
    return phaseFromName(data.moonPhaseName);
  }

  function waningName(name) {
    name = String(name || '').toLowerCase();
    return name.indexOf('waning') !== -1 || name.indexOf('last quarter') !== -1 || name.indexOf('third quarter') !== -1;
  }

  function phaseFromName(name) {
    name = String(name || '').toLowerCase();
    if (!name) return null;
    if (name.indexOf('new') !== -1) return 0;
    if (name.indexOf('waxing crescent') !== -1) return 0.125;
    if (name.indexOf('first quarter') !== -1) return 0.25;
    if (name.indexOf('waxing gibbous') !== -1) return 0.375;
    if (name.indexOf('full') !== -1) return 0.5;
    if (name.indexOf('waning gibbous') !== -1) return 0.625;
    if (name.indexOf('last quarter') !== -1 || name.indexOf('third quarter') !== -1) return 0.75;
    if (name.indexOf('waning crescent') !== -1) return 0.875;
    return null;
  }

  function syncMoonPhase(data) {
    if (data && data.moonPhaseName) moonPhaseLabel = data.moonPhaseName;
    var server = phaseFromSnapshot(data);
    if (server != null) phaseOffset = wrapPhase(server - epochPhase(new Date()));
    if (moonCanvas) {
      moonCanvas.setAttribute('aria-label', t('w_moon_canvas', moonPhaseLabel ? phaseLabel(moonPhaseLabel) : t('w_moon')));
    }
  }

  function currentMoonPhase(date) {
    return wrapPhase(epochPhase(date) + phaseOffset);
  }

  // ── Lunar cycle: progress bar, phase strip, next new / full moon ─────────
  var PHASE_STRIP = [ // [illuminated fraction, waxing?] — New → Full → New
    [0, true], [0.25, true], [0.5, true], [0.75, true],
    [1, true], [0.75, false], [0.5, false], [0.25, false]
  ];

  /** SVG path for the lit part of a disc. Waxing lights the right limb (northern hemisphere). */
  function litPath(cx, cy, r, f, waxing) {
    if (f <= 0.001) return '';
    var top = cx + ' ' + (cy - r), bot = cx + ' ' + (cy + r);
    if (f >= 0.999) return 'M' + top + 'A' + r + ' ' + r + ' 0 1 1 ' + bot + 'A' + r + ' ' + r + ' 0 1 1 ' + top + 'Z';
    var rx = Math.max(Math.abs(r * (2 * f - 1)), 0.01);
    var limb = waxing ? 1 : 0;
    var term = waxing ? (f >= 0.5 ? 1 : 0) : (f >= 0.5 ? 0 : 1);
    return 'M' + top + 'A' + r + ' ' + r + ' 0 0 ' + limb + ' ' + bot + 'A' + rx + ' ' + r + ' 0 0 ' + term + ' ' + top + 'Z';
  }

  var phaseStripIndex = -1;
  function renderPhaseStrip(current) {
    var strip = document.getElementById('phase-strip');
    if (!strip || current === phaseStripIndex) return;
    phaseStripIndex = current;
    strip.innerHTML = PHASE_STRIP.map(function (p, i) {
      var lit = litPath(13, 13, 8, p[0], p[1]);
      return '<svg class="phase-icon' + (i === current ? ' current' : '') + '" viewBox="0 0 26 26">'
        + '<circle class="phase-dark" cx="13" cy="13" r="8"/>'
        + (lit ? '<path class="phase-lit" d="' + lit + '"/>' : '')
        + (i === current ? '<circle class="phase-ring" cx="13" cy="13" r="11.5"/>' : '')
        + '</svg>';
    }).join('');
  }

  /** "24 Dec · 26 days" from an ISO instant (exact, from the server) or a day count (estimate, marked ≈). */
  function fmtMoonDate(when, approxDays) {
    var at = null, approx = false;
    if (typeof when === 'string' && when) {
      at = new Date(when);
      if (isNaN(at.getTime())) at = null;
    }
    if (!at && typeof approxDays === 'number' && approxDays >= 0) {
      at = new Date(Date.now() + approxDays * 86400000);
      approx = true;
    }
    if (!at) return '—';
    var days = Math.round((at.getTime() - Date.now()) / 86400000);
    var date = at.toLocaleDateString(I18n.lang, { day: 'numeric', month: 'short' });
    if (days <= 0) return (approx ? '≈ ' : '') + t('stat_tonight');
    if (days === 1) return (approx ? '≈ ' : '') + t('w_tomorrow_date', date);
    return (approx ? '≈ ' : '') + date + ' · ' + t('days_in', days);
  }

  /** Moonrise / moonset as local "HH:mm", with "+1" when it falls on a later local day. */
  function fmtMoonEvent(when) {
    if (typeof when !== 'string' || !when) return t('w_moon_no_event');
    var at = new Date(when);
    if (isNaN(at.getTime())) return '—';
    var time = at.toLocaleTimeString(I18n.lang, { hour: '2-digit', minute: '2-digit', hour12: false });
    var today = new Date(); today.setHours(0, 0, 0, 0);
    var day = new Date(at.getTime()); day.setHours(0, 0, 0, 0);
    var plus = Math.round((day - today) / 86400000);
    return plus > 0 ? time + ' +' + plus : time;
  }

  function renderMoonCycle(data) {
    var age = typeof data.moonAgeDays === 'number' ? data.moonAgeDays : null;
    setText('moon-cycle-day', age != null ? t('moon_cycle_day', age, SYNODIC_DAYS.toLocaleString(I18n.lang, { maximumFractionDigits: 1 })) : '—');
    var pct = age != null ? Math.max(0, Math.min(100, age / SYNODIC_DAYS * 100)) : 0;
    var fill = document.getElementById('moon-cycle-fill');
    if (fill) fill.style.width = pct.toFixed(1) + '%';
    var track = document.getElementById('moon-cycle-track');
    if (track) track.setAttribute('aria-valuenow', String(Math.round(pct)));

    // Strip index from the server's phase name (authoritative), else from the synced phase.
    var named = phaseFromName(data.moonPhaseName);
    var phase = currentMoonPhase(new Date());
    renderPhaseStrip(Math.round((named != null ? named : phase) * 8) % 8);

    // Exact times from the server's true-phase ephemeris; estimate only for older servers.
    setText('moon-next-full', fmtMoonDate(data.nextFullMoon, data.daysUntilFullMoon));
    setText('moon-next-new', fmtMoonDate(data.nextNewMoon, (1 - phase) * SYNODIC_DAYS));
  }

  // Animated is the default. The choice is saved only when the visitor picks one,
  // so a visitor who never chose follows the default.
  function applyGraphic(mode) {
    if (mode !== 'ascii') mode = 'animated';
    document.documentElement.setAttribute('data-moon-graphic', mode);
    document.querySelectorAll('.graphic-btn').forEach(function (btn) {
      btn.setAttribute('aria-pressed', btn.getAttribute('data-graphic') === mode ? 'true' : 'false');
    });
    if (moonCanvas) moonCanvas.setAttribute('aria-hidden', mode === 'ascii' ? 'true' : 'false');
    var asciiEl = document.getElementById('moon-ascii');
    if (asciiEl) asciiEl.setAttribute('aria-hidden', mode === 'animated' ? 'true' : 'false');
  }

  applyGraphic(document.documentElement.getAttribute('data-moon-graphic') || 'animated');
  document.querySelectorAll('.graphic-btn').forEach(function (btn) {
    btn.addEventListener('click', function () {
      applyGraphic(btn.getAttribute('data-graphic'));
      try { localStorage.setItem(GRAPHIC_KEY, document.documentElement.getAttribute('data-moon-graphic')); } catch (e) {}
    });
  });

  // Shadow the unlit limb. phase 0 = new, 0.25 = first quarter (right half lit),
  // 0.5 = full, 0.75 = third quarter (left half lit). Northern hemisphere / NASA.
  function fillPhaseShadow(ctx, cx, cy, R, phase) {
    var cos = Math.cos(phase * Math.PI * 2);
    var rx = Math.max(Math.abs(cos) * R, 0.5);
    ctx.beginPath();
    if (phase <= 0.5) {
      ctx.arc(cx, cy, R, -Math.PI / 2, Math.PI / 2, true);
      ctx.ellipse(cx, cy, rx, R, 0, Math.PI / 2, -Math.PI / 2, cos > 0);
    } else {
      ctx.arc(cx, cy, R, -Math.PI / 2, Math.PI / 2, false);
      ctx.ellipse(cx, cy, rx, R, 0, Math.PI / 2, -Math.PI / 2, -cos > 0);
    }
    ctx.closePath();
    ctx.fill();
  }

  function smoothstep(u) {
    u = Math.max(0, Math.min(1, u));
    return u * u * (3 - 2 * u);
  }
  function landingPose(t, padX, fromX, fromY, groundedY, shipH) {
    var keys = [
      { t: 0, x: fromX, y: fromY, angle: 0.62, thrust: 0.65 },
      { t: 0.18, x: fromX * 0.62 + padX * 0.38, y: fromY * 0.62 + (groundedY - shipH) * 0.38, angle: 0.3, thrust: 0.8 },
      { t: 0.36, x: padX, y: groundedY - shipH * 0.95, angle: 0.05, thrust: 1 },
      { t: 0.54, x: padX, y: groundedY, angle: 0, thrust: 0.9 },
      { t: 0.62, x: padX, y: groundedY, angle: 0, thrust: 0 },
      { t: 0.8, x: padX, y: groundedY, angle: 0, thrust: 0 },
      { t: 0.9, x: padX + shipH * 0.15, y: groundedY - shipH * 1.15, angle: -0.22, thrust: 1 },
      { t: 1, x: fromX, y: fromY, angle: 0.62, thrust: 0.65 }
    ];
    var i = 0;
    while (i < keys.length - 2 && t > keys[i + 1].t) i++;
    var a = keys[i];
    var b = keys[i + 1];
    var u = smoothstep((t - a.t) / (b.t - a.t));
    return {
      x: a.x + (b.x - a.x) * u,
      y: a.y + (b.y - a.y) * u,
      angle: a.angle + (b.angle - a.angle) * u,
      thrust: a.thrust + (b.thrust - a.thrust) * u
    };
  }
  function drawMoonBase(ctx, x, y, scale, now, thrustNearby) {
    if (scale < 6) return;
    ctx.save();
    ctx.translate(x, y);
    ctx.beginPath();
    ctx.ellipse(0, scale * 0.02, scale * 0.62, scale * 0.2, 0, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(40, 36, 32, 0.28)';
    ctx.fill();
    ctx.beginPath();
    ctx.ellipse(0, 0, scale * 0.46, scale * 0.16, 0, 0, Math.PI * 2);
    ctx.fillStyle = '#3e4450';
    ctx.fill();
    ctx.lineWidth = Math.max(1, scale * 0.035);
    ctx.strokeStyle = thrustNearby > 0.4 ? 'rgba(255, 214, 120, 0.95)' : 'rgba(214, 222, 232, 0.8)';
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(-scale * 0.3, 0);
    ctx.lineTo(scale * 0.3, 0);
    ctx.moveTo(0, -scale * 0.1);
    ctx.lineTo(0, scale * 0.1);
    ctx.strokeStyle = 'rgba(255, 206, 96, 0.85)';
    ctx.lineWidth = Math.max(1, scale * 0.025);
    ctx.stroke();
    ctx.strokeStyle = '#9aa6b2';
    ctx.lineWidth = Math.max(1, scale * 0.04);
    ctx.beginPath();
    ctx.moveTo(-scale * 0.34, -scale * 0.02);
    ctx.lineTo(-scale * 0.62, -scale * 0.08);
    ctx.stroke();
    ctx.fillStyle = '#e7eef5';
    ctx.beginPath();
    ctx.ellipse(-scale * 0.72, -scale * 0.1, scale * 0.24, scale * 0.11, -0.2, 0, Math.PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#7f93a6';
    ctx.lineWidth = 1;
    ctx.stroke();
    ctx.fillStyle = '#c5d0dc';
    ctx.fillRect(-scale * 0.9, -scale * 0.12, scale * 0.16, scale * 0.07);
    ctx.beginPath();
    ctx.arc(-scale * 0.28, -scale * 0.08, scale * 0.13, Math.PI, 0);
    ctx.lineTo(-scale * 0.15, -scale * 0.08);
    ctx.fillStyle = 'rgba(186, 224, 255, 0.92)';
    ctx.fill();
    ctx.strokeStyle = '#8eb4d0';
    ctx.stroke();
    ctx.save();
    ctx.translate(scale * 0.42, -scale * 0.18);
    ctx.rotate(-0.45);
    ctx.fillStyle = '#16385f';
    ctx.fillRect(0, -scale * 0.07, scale * 0.4, scale * 0.14);
    ctx.strokeStyle = 'rgba(130, 196, 255, 0.7)';
    ctx.strokeRect(0, -scale * 0.07, scale * 0.4, scale * 0.14);
    ctx.restore();
    ctx.beginPath();
    ctx.moveTo(scale * 0.16, 0);
    ctx.lineTo(scale * 0.2, -scale * 0.42);
    ctx.strokeStyle = '#d5dbe3';
    ctx.lineWidth = Math.max(1, scale * 0.03);
    ctx.stroke();
    var beaconOn = Math.sin(now / 260) > 0;
    ctx.beginPath();
    ctx.arc(scale * 0.2, -scale * 0.42, scale * 0.04, 0, Math.PI * 2);
    ctx.fillStyle = beaconOn ? '#ff3b3b' : '#6e2424';
    ctx.fill();
    if (beaconOn) {
      ctx.beginPath();
      ctx.arc(scale * 0.2, -scale * 0.42, scale * 0.09, 0, Math.PI * 2);
      ctx.fillStyle = 'rgba(255, 60, 60, 0.28)';
      ctx.fill();
    }
    ctx.restore();
  }
  function drawLandingDust(ctx, x, y, scale, amount, now) {
    if (amount < 0.08) return;
    var i;
    ctx.save();
    for (i = 0; i < 12; i++) {
      var ang = (i / 12) * Math.PI * 2 + now / 320;
      var dist = scale * (0.35 + 0.7 * (0.5 + 0.5 * Math.sin(now / 160 + i))) * amount;
      ctx.globalAlpha = 0.18 * amount;
      ctx.fillStyle = '#d9c7aa';
      ctx.beginPath();
      ctx.ellipse(x + Math.cos(ang) * dist, y + Math.sin(ang) * dist * 0.32, scale * 0.08, scale * 0.03, ang, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.restore();
  }
  function drawRocket(ctx, x, y, height, angle, thrust, now) {
    window.OrbitlySpaceArt.rocket(ctx, x, y, height, angle, thrust, now);
  }
  /**
   * One frame of the animated moon. opts (all optional): loopNow, the landing loop's own clock
   * (it waits while the rocket is out on an outing); rocketAway, leaving the pad empty;
   * lunar, the Earth's shadow on a lunar eclipse day; solar, the Sun behind the Moon on a
   * solar eclipse day (see flight.js).
   */
  function drawAnimatedMoon(now, opts) {
    if (!moonCtx || !moonCanvas) return;
    opts = opts || {};
    var loopNow = opts.loopNow == null ? now : opts.loopNow;
    var solar = opts.solar;
    var rect = moonCanvas.getBoundingClientRect();
    var cssW = Math.max(1, Math.round(rect.width));
    var cssH = Math.max(1, Math.round(rect.height));
    if (cssW < 2 || cssH < 2) return;
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    var pw = Math.round(cssW * dpr);
    var ph = Math.round(cssH * dpr);
    if (moonCanvas.width !== pw || moonCanvas.height !== ph) {
      moonCanvas.width = pw;
      moonCanvas.height = ph;
    }
    var ctx = moonCtx;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, cssW, cssH);

    var theme = document.documentElement.getAttribute('data-theme') || 'dark';
    var lightTheme = theme === 'light' || theme === 'mission' || theme === 'daylight';
    var starColor = lightTheme ? 'rgba(40, 60, 90, 0.55)' : 'rgba(255, 255, 255, 0.9)';
    var starIndex;
    for (starIndex = 0; starIndex < moonStars.length; starIndex++) {
      var starDot = moonStars[starIndex];
      var twinkle = 0.25 + 0.75 * Math.abs(Math.sin(now / 700 * starDot.v + starDot.p));
      ctx.globalAlpha = twinkle;
      ctx.fillStyle = starColor;
      ctx.beginPath();
      ctx.arc(((starDot.x + now / 90000) % 1) * cssW, starDot.y * cssH, starDot.s, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.globalAlpha = 1;

    var cx = cssW / 2;
    var cy = cssH / 2 + Math.sin(now / 2400) * 2;
    var radius = Math.min(cssW, cssH) * 0.36;
    var phase = currentMoonPhase(new Date());
    var pulse = 0.65 + 0.35 * Math.sin(now / 1100);
    var glow = cssVar('--moon-glow', 'rgba(240, 230, 140, 0.45)');
    if (!glow || glow === 'transparent') glow = lightTheme ? 'rgba(90, 110, 140, 0.28)' : 'rgba(240, 230, 140, 0.4)';

    var halo = ctx.createRadialGradient(cx, cy, radius * 0.7, cx, cy, radius * 1.7);
    halo.addColorStop(0, glow);
    halo.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.globalAlpha = 0.55 + 0.45 * pulse;
    ctx.fillStyle = halo;
    ctx.beginPath();
    ctx.arc(cx, cy, radius * 1.7, 0, Math.PI * 2);
    ctx.fill();
    ctx.globalAlpha = 1;

    if (solar) {
      // The Sun behind the Moon: the Moon stays put, so the Sun moves the other way. Its glare
      // and corona are kept inside the canvas, so they fade out rather than being cut off.
      var sunR = radius / solar.moon;
      var sunX = cx - solar.dx * sunR, sunY = cy - solar.dy * sunR;
      var room = Math.min(sunX, cssW - sunX, sunY, cssH - sunY) / sunR;
      window.OrbitlySpaceArt.sun(ctx, sunX, sunY, sunR, solar, Math.max(1.1, room));
    }

    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.clip();

    var lightX = Math.sin(phase * Math.PI * 2) * radius * 0.42;
    var disc = ctx.createRadialGradient(cx + lightX * 0.3, cy - radius * 0.28, radius * 0.08, cx, cy, radius);
    disc.addColorStop(0, '#fffdf8');
    disc.addColorStop(0.5, '#e7dcc0');
    disc.addColorStop(1, '#b6a684');
    ctx.fillStyle = disc;
    ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);

    var rot = Math.sin(now / 4200) * 0.28;
    var tilt = Math.sin(now / 6100) * 0.08;
    function project(lon, lat) {
      var x = Math.cos(lat) * Math.sin(lon + rot);
      var y = Math.sin(lat + tilt);
      var z = Math.cos(lat) * Math.cos(lon + rot);
      return { x: cx + x * radius, y: cy - y * radius, z: z };
    }

    var feature;
    ctx.fillStyle = 'rgba(120, 110, 96, 0.28)';
    for (feature = 0; feature < moonMaria.length; feature++) {
      var mare = moonMaria[feature];
      var marePoint = project(mare.lon, mare.lat);
      if (marePoint.z <= 0.05) continue;
      ctx.beginPath();
      ctx.ellipse(marePoint.x, marePoint.y, mare.r * radius * marePoint.z, mare.r * radius * 0.72 * marePoint.z, rot, 0, Math.PI * 2);
      ctx.fill();
    }
    for (feature = 0; feature < moonCraters.length; feature++) {
      var crater = moonCraters[feature];
      var craterPoint = project(crater.lon, crater.lat);
      if (craterPoint.z <= 0.08) continue;
      var craterRadius = crater.r * radius * craterPoint.z;
      ctx.beginPath();
      ctx.arc(craterPoint.x, craterPoint.y, craterRadius, 0, Math.PI * 2);
      ctx.fillStyle = 'rgba(90, 82, 70, ' + (0.35 * crater.shade) + ')';
      ctx.fill();
      ctx.beginPath();
      ctx.arc(craterPoint.x - craterRadius * 0.2, craterPoint.y - craterRadius * 0.2, craterRadius * 0.55, 0, Math.PI * 2);
      ctx.fillStyle = 'rgba(255, 250, 236, 0.18)';
      ctx.fill();
    }

    var sheen = now / 2600;
    ctx.beginPath();
    ctx.arc(cx + Math.cos(sheen) * radius * 0.34, cy + Math.sin(sheen * 0.8) * radius * 0.18, radius * 0.09, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255,255,255,0.22)';
    ctx.fill();

    ctx.fillStyle = 'rgba(7, 10, 20, 0.84)';
    fillPhaseShadow(ctx, cx, cy, radius, phase);

    var limb = ctx.createRadialGradient(cx, cy, radius * 0.72, cx, cy, radius);
    limb.addColorStop(0, 'rgba(0,0,0,0)');
    limb.addColorStop(1, 'rgba(0,0,0,0.38)');
    ctx.fillStyle = limb;
    ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);
    if (solar && solar.covered > 0) {
      // Against the Sun the Moon is a black disc, its night side towards us.
      ctx.fillStyle = 'rgba(10, 11, 16, ' + Math.min(1, solar.appear * (0.55 + 0.45 * solar.covered)) + ')';
      ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);
    }

    var base = project(0.22, -0.38);
    var baseScale = radius * 0.34 * Math.max(base.z, 0.35);
    var shipH = Math.max(26, radius * 0.46);
    var groundedY = base.y - shipH * 0.4;
    var fromX = Math.min(cssW - 18, cx + radius * 0.95);
    var fromY = Math.max(14, cy - radius * 0.95);
    var loopMs = window.OrbitlyFlight.LANDING_LOOP_MS;
    var pose = landingPose((((loopNow % loopMs) + loopMs) % loopMs) / loopMs, base.x, fromX, fromY, groundedY, shipH);
    var closeness = opts.rocketAway ? 0 : 1 - Math.min(1, Math.hypot(pose.x - base.x, pose.y - groundedY) / (shipH * 1.4));
    drawMoonBase(ctx, base.x, base.y, baseScale, now, pose.thrust * closeness);
    if (opts.lunar) window.OrbitlySpaceArt.earthShadow(ctx, cx, cy, radius, opts.lunar);
    ctx.restore();

    if (!opts.rocketAway) {
      drawLandingDust(ctx, base.x, base.y, baseScale, pose.thrust * closeness, now);
      drawRocket(ctx, pose.x, pose.y, shipH, pose.angle, pose.thrust, now);
    }

    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.strokeStyle = 'rgba(255, 248, 230, 0.35)';
    ctx.lineWidth = 1.2;
    ctx.stroke();
  }


  var moonData = window.ORBITLY_MOON || null;
  syncMoonPhase(moonData);
  function moonFrame(now) {
    drawAnimatedMoon(now, { loopNow: now });
    requestAnimationFrame(moonFrame);
  }
  if (moonCanvas) requestAnimationFrame(moonFrame);

})();
