package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView

class GlobeActivity : Activity() {
    private lateinit var web: WebView

    companion object {
    val PAGE: String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/maplibre-gl@5/dist/maplibre-gl.css">
<style>
  html, body { margin: 0; height: 100%; overflow: hidden; background: #000; }
  #map { position: fixed; left: 0; top: 0; right: 0; bottom: 0; background: #000; }
  .maplibregl-ctrl-attrib { background: rgba(0,0,0,0.6) !important; color: #777 !important; font: 9px monospace; }
  .maplibregl-ctrl-attrib a { color: #888 !important; }
  #t { position: fixed; left: 0; right: 0; bottom: 8px; text-align: center; pointer-events: none;
       color: #8a6a2a; font: 10px monospace; letter-spacing: 2px; z-index: 6; }
  #ui { position: fixed; left: 12px; right: 72px; top: 48px; z-index: 10; font-family: monospace; }
  #bar { display: flex; border: 1px solid #ffb21e; border-radius: 22px; background: rgba(0,0,0,0.85);
         box-shadow: 0 0 12px rgba(255,178,30,0.35); overflow: hidden; }
  #q { flex: 1; min-width: 0; background: transparent; border: 0; outline: 0; color: #ffd27a;
       font: 14px monospace; padding: 11px 14px; letter-spacing: 1px; }
  #q::placeholder { color: #8a6a2a; }
  #go { background: #ffb21e; color: #000; border: 0; font: bold 13px monospace; letter-spacing: 2px; padding: 0 16px; }
  #st { margin-top: 6px; color: #ffb21e; font-size: 11px; letter-spacing: 1px; text-shadow: 0 0 6px #000; }
  #hud { display: none; margin-top: 8px; width: 150px; border: 1px solid rgba(255,178,30,0.7);
         background: rgba(0,0,0,0.8); color: #ffd27a; padding: 8px 10px; font-size: 11px; letter-spacing: 1px; }
  #hud .row { display: flex; justify-content: space-between; align-items: baseline; margin: 3px 0; }
  #hud .row span { color: #8a6a2a; font-size: 9px; }
  #hud b { font-size: 14px; color: #fff; }
  #hN { color: #8a6a2a; font-size: 9px; margin-top: 4px; max-height: 26px; overflow: hidden; }
  #clr { margin-top: 6px; color: #ffb21e; font-size: 10px; text-align: center; border-top: 1px solid #3a2a0a; padding-top: 6px; }
  #me { position: fixed; right: 14px; bottom: 120px; z-index: 10; width: 46px; height: 46px; border-radius: 50%;
        border: 1px solid #ffb21e; background: rgba(0,0,0,0.85); color: #ffb21e; font-size: 22px; }
  .chip { background: rgba(0,0,0,0.85); color: #b8923f; border: 1px solid #8b6b2b; border-radius: 12px;
          font: 11px monospace; padding: 3px 8px; white-space: nowrap; }
  .chip.on { background: #ffb21e; color: #000; border-color: #ffb21e; font-weight: bold; box-shadow: 0 0 10px #ffb21e; }
  .me { width: 16px; height: 16px; border-radius: 50%; background: #fff; border: 3px solid #ffb21e;
        box-shadow: 0 0 14px #ffb21e; }
  .dest { width: 18px; height: 18px; border-radius: 50% 50% 50% 0; transform: rotate(-45deg); background: #ffb21e;
          border: 2px solid #fff; box-shadow: 0 0 14px #ffb21e; }
  .ring { position: fixed; left: 0; top: 0; width: 64px; height: 64px; z-index: 20;
          border: 3px solid #ffb21e; border-radius: 50%; box-sizing: border-box;
          box-shadow: 0 0 14px #ffb21e, inset 0 0 10px #ffb21e; pointer-events: none;
          display: none; transition: transform 0.08s, background 0.08s; }
  .ring.on { background: rgba(255,178,30,0.35); transform: scale(0.65) !important; }
  #kb { position: fixed; left: 50%; bottom: 6px; width: 92vw; max-width: 760px; display: none; z-index: 15;
        transform: translateX(-50%) perspective(620px) rotateX(20deg); transform-origin: 50% 100%;
        box-sizing: border-box; padding: 8px 10px 4px 10px; border: 1px solid rgba(40,224,230,0.9); border-radius: 6px 26px 6px 6px;
        background: rgba(0,6,10,0.78);
        box-shadow: 0 0 14px rgba(40,224,230,0.55), inset 0 0 14px rgba(40,224,230,0.15); }
  #kb .kr { display: flex; justify-content: center; gap: 3px; margin-bottom: 4px; }
  #kb .kr:nth-child(2) { padding: 0 2%; }
  #kb .kr:nth-child(3) { padding: 0 4%; }
  #kb .kr:nth-child(4) { padding: 0 7%; }
  #kb .k { flex: 1; max-width: 62px; height: 32px; display: flex; align-items: center; justify-content: center;
           box-sizing: border-box; border: 1px solid rgba(40,224,230,0.85); border-radius: 3px; font: 13px monospace; letter-spacing: 1px; color: #aef7fb;
           background: transparent; text-shadow: 0 0 6px #28e0e6;
           box-shadow: 0 0 5px rgba(40,224,230,0.35), inset 0 0 5px rgba(40,224,230,0.12);
           -webkit-user-select: none; user-select: none; }
  #kb .k.w { max-width: none; flex: 2.2; font-size: 10px; letter-spacing: 2px; }
  #kb .k.sp { max-width: none; flex: 6; font-size: 10px; letter-spacing: 3px; }
  #kb .k.go { background: rgba(40,224,230,0.18); }
  #kb .k.hit { background: #28e0e6; color: #001; text-shadow: none; box-shadow: 0 0 16px #28e0e6; }
  @media (max-height: 460px) and (orientation: landscape) { #kb .k { height: 28px; font-size: 12px; } #kb .kr { margin-bottom: 3px; } }
</style>
</head>
<body>
<div id="map"></div>
<div id="ui">
  <div id="bar"><input id="q" type="search" placeholder="PARA ONDE, SENHOR?" autocomplete="off"><button id="go">IR</button></div>
  <div id="st"></div>
  <div id="hud">
    <div class="row"><span>TEMPO</span><b id="hT">-</b></div>
    <div class="row"><span>DISTÂNCIA</span><b id="hD">-</b></div>
    <div class="row"><span>CHEGADA</span><b id="hC">-</b></div>
    <div id="hN"></div>
    <div id="clr">LIMPAR ROTA</div>
  </div>
</div>
<button id="me">&#9678;</button>
<video id="cam" playsinline muted autoplay style="position:fixed;left:0;top:0;width:2px;height:2px;opacity:0.01;pointer-events:none"></video>
<div id="kb"></div>
<div class="ring" id="r1"></div>
<div class="ring" id="r2"></div>
<div id="t"></div>
<script src="https://cdn.jsdelivr.net/npm/maplibre-gl@5/dist/maplibre-gl.js"></script>
<script>
  var MINI = !!window.MINI;
  var GOLD = '#ffb21e';
  var stEl = document.getElementById('st');
  function status(m) {
    stEl.textContent = m || '';
    if (MINI && m) { try { window.parent.postMessage({ t: 'st', m: m }, '*'); } catch (e) {} }
  }

  if (typeof maplibregl === 'undefined') {
    status('MAPA NÃO CARREGOU · VERIFIQUE A INTERNET');
  }

  // largura das linhas conforme o zoom
  function W(k) {
    return ['interpolate', ['exponential', 1.5], ['zoom'], 3, 0.3 * k, 8, 0.8 * k, 12, 1.8 * k, 15, 4 * k, 18, 14 * k];
  }
  function cls(list) { return ['match', ['get', 'class'], list, true, false]; }
  var RC = { 'line-cap': 'round', 'line-join': 'round' };

  var STYLE = {
    version: 8,
    sources: { ofm: { type: 'vector', url: 'https://tiles.openfreemap.org/planet' } },
    layers: [
      { id: 'bg', type: 'background', paint: { 'background-color': '#000000' } },
      { id: 'water', type: 'fill', source: 'ofm', 'source-layer': 'water', paint: { 'fill-color': '#1d1d1d' } },
      { id: 'waterway', type: 'line', source: 'ofm', 'source-layer': 'waterway', minzoom: 8,
        paint: { 'line-color': '#1d1d1d', 'line-width': W(1.2) } },
      { id: 'bnd4', type: 'line', source: 'ofm', 'source-layer': 'boundary', minzoom: 4,
        filter: ['all', ['==', ['get', 'admin_level'], 4], ['!=', ['get', 'maritime'], 1]],
        paint: { 'line-color': '#3a3a3a', 'line-width': 0.6, 'line-dasharray': [2, 3] } },
      { id: 'bnd2', type: 'line', source: 'ofm', 'source-layer': 'boundary',
        filter: ['all', ['<=', ['get', 'admin_level'], 2], ['!=', ['get', 'maritime'], 1]],
        paint: { 'line-color': '#5a5a5a', 'line-width': 0.8, 'line-dasharray': [3, 2] } },
      { id: 'r-minor', type: 'line', source: 'ofm', 'source-layer': 'transportation', minzoom: 12,
        filter: cls(['minor', 'service', 'track']), layout: RC,
        paint: { 'line-color': '#383838', 'line-width': W(0.7) } },
      { id: 'r-tert', type: 'line', source: 'ofm', 'source-layer': 'transportation', minzoom: 9,
        filter: cls(['tertiary']), layout: RC,
        paint: { 'line-color': '#484848', 'line-width': W(0.9) } },
      { id: 'r-sec', type: 'line', source: 'ofm', 'source-layer': 'transportation', minzoom: 7,
        filter: cls(['secondary']), layout: RC,
        paint: { 'line-color': '#555555', 'line-width': W(1) } },
      { id: 'r-pri', type: 'line', source: 'ofm', 'source-layer': 'transportation', minzoom: 5,
        filter: cls(['primary']), layout: RC,
        paint: { 'line-color': '#666666', 'line-width': W(1.1) } },
      { id: 'r-maj', type: 'line', source: 'ofm', 'source-layer': 'transportation', minzoom: 3,
        filter: cls(['motorway', 'trunk']), layout: RC,
        paint: { 'line-color': '#7a7a7a', 'line-width': W(1.3) } },
      { id: 'b-line', type: 'line', source: 'ofm', 'source-layer': 'building', minzoom: 15,
        paint: { 'line-color': '#9a9a9a', 'line-opacity': 0.35, 'line-width': 0.5 } },
      { id: 'b3d', type: 'fill-extrusion', source: 'ofm', 'source-layer': 'building', minzoom: 14,
        paint: {
          'fill-extrusion-color': '#4a4a4a',
          'fill-extrusion-height': ['interpolate', ['linear'], ['zoom'], 14, 0, 15, ['coalesce', ['get', 'render_height'], 6]],
          'fill-extrusion-base': ['interpolate', ['linear'], ['zoom'], 14, 0, 15, ['coalesce', ['get', 'render_min_height'], 0]],
          'fill-extrusion-opacity': 0.88,
          'fill-extrusion-vertical-gradient': true
        } }
    ]
  };

  var map = new maplibregl.Map({
    container: 'map',
    style: STYLE,
    center: [-43.2, -22.9],
    zoom: MINI ? 1.3 : 1.6,
    minZoom: 0.8,
    maxPitch: 75,
    attributionControl: { compact: true }
  });

  var EMPTY = { type: 'FeatureCollection', features: [] };

  map.on('style.load', function () {
    try { map.setProjection({ type: 'globe' }); } catch (e) {}
    try { map.setLight({ anchor: 'viewport', color: '#ffffff', intensity: 0.55, position: [1.15, 210, 40] }); } catch (e2) {}
  });

  map.on('load', function () {
    map.addSource('routes', { type: 'geojson', data: EMPTY });
    map.addLayer({ id: 'route-alt', type: 'line', source: 'routes', filter: ['==', ['get', 'sel'], 0], layout: RC,
      paint: { 'line-color': '#8b6b2b', 'line-width': ['interpolate', ['linear'], ['zoom'], 8, 2, 18, 8], 'line-dasharray': [1, 2] } });
    map.addLayer({ id: 'route-glow', type: 'line', source: 'routes', filter: ['==', ['get', 'sel'], 1], layout: RC,
      paint: { 'line-color': '#ff9100', 'line-opacity': 0.4, 'line-blur': 6,
               'line-width': ['interpolate', ['linear'], ['zoom'], 6, 8, 18, 34] } });
    map.addLayer({ id: 'route-core', type: 'line', source: 'routes', filter: ['==', ['get', 'sel'], 1], layout: RC,
      paint: { 'line-color': GOLD, 'line-width': ['interpolate', ['linear'], ['zoom'], 6, 3, 18, 11] } });
    map.addLayer({ id: 'route-inner', type: 'line', source: 'routes', filter: ['==', ['get', 'sel'], 1], layout: RC,
      paint: { 'line-color': '#fff1c9', 'line-width': ['interpolate', ['linear'], ['zoom'], 6, 1, 18, 3.5] } });
  });

  // inclina para ver os prédios só quando está perto
  var autoPitch = true, pitchT = null;
  map.on('zoomend', function () {
    if (MINI) { return; }
    clearTimeout(pitchT);
    pitchT = setTimeout(function () {
      if (!autoPitch || map.isMoving()) { return; }
      var z = map.getZoom();
      var want = z >= 14 ? 60 : (z >= 11 ? 40 : 0);
      if (Math.abs(map.getPitch() - want) > 8) { map.easeTo({ pitch: want, duration: 600 }); }
    }, 700);
  });

  // ---------- Minha posição ----------
  var me = null, meMarker = null, firstFix = true;
  if (!MINI && navigator.geolocation) {
    navigator.geolocation.watchPosition(function (p) {
      me = { lat: p.coords.latitude, lng: p.coords.longitude };
      if (!meMarker) {
        var d = document.createElement('div');
        d.className = 'me';
        meMarker = new maplibregl.Marker({ element: d }).setLngLat([me.lng, me.lat]).addTo(map);
      } else {
        meMarker.setLngLat([me.lng, me.lat]);
      }
      if (firstFix) {
        firstFix = false;
        map.flyTo({ center: [me.lng, me.lat], zoom: 15.5, pitch: 60, duration: 3500 });
      }
    }, function () {
      status('SEM GPS · LIGUE A LOCALIZAÇÃO DO CELULAR');
    }, { enableHighAccuracy: true, maximumAge: 3000, timeout: 20000 });
  }

  document.getElementById('me').addEventListener('click', function () {
    if (!me) { status('SEM GPS AINDA'); return; }
    autoPitch = true;
    map.flyTo({ center: [me.lng, me.lat], zoom: 16, pitch: 60, duration: 1500 });
  });

  // ---------- Rota ----------
  var R = [], S = 0, chips = [], destMarker = null;

  function fmtT(s) {
    var m = Math.round(s / 60);
    if (m < 60) { return m + ' min'; }
    var h = Math.floor(m / 60);
    var r = m % 60;
    return h + ' h ' + (r < 10 ? '0' : '') + r + ' min';
  }
  function fmtD(m) {
    return m < 1000 ? Math.round(m) + ' m' : (m / 1000).toFixed(1) + ' km';
  }
  function fmtClock(sec) {
    var d = new Date(Date.now() + sec * 1000);
    var h = d.getHours(), mi = d.getMinutes();
    return (h < 10 ? '0' : '') + h + ':' + (mi < 10 ? '0' : '') + mi;
  }

  async function geocode(q) {
    var c = me ? me : { lat: map.getCenter().lat, lng: map.getCenter().lng };
    try {
      var u = 'https://photon.komoot.io/api/?limit=1&lat=' + c.lat + '&lon=' + c.lng + '&q=' + encodeURIComponent(q);
      var r = await fetch(u);
      var j = await r.json();
      if (j.features && j.features.length) {
        var f = j.features[0];
        var p = f.properties || {};
        return { lng: f.geometry.coordinates[0], lat: f.geometry.coordinates[1],
                 name: [p.name, p.street, p.city].filter(Boolean).join(', ') };
      }
    } catch (e) {}
    try {
      var r2 = await fetch('https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=' + encodeURIComponent(q));
      var j2 = await r2.json();
      if (j2.length) { return { lng: parseFloat(j2[0].lon), lat: parseFloat(j2[0].lat), name: j2[0].display_name }; }
    } catch (e3) {}
    return null;
  }

  async function getRoutes(a, b) {
    var bases = [
      'https://router.project-osrm.org/route/v1/driving/',
      'https://routing.openstreetmap.de/routed-car/route/v1/driving/'
    ];
    var tail = a[0] + ',' + a[1] + ';' + b[0] + ',' + b[1] + '?overview=full&geometries=geojson&alternatives=true';
    for (var i = 0; i < bases.length; i++) {
      try {
        var r = await fetch(bases[i] + tail);
        var j = await r.json();
        if (j.routes && j.routes.length) { return j.routes; }
      } catch (e) {}
    }
    return [];
  }

  function clearChips() {
    chips.forEach(function (c) { c.remove(); });
    chips = [];
  }

  function draw() {
    var fs = R.map(function (r, i) {
      return { type: 'Feature', properties: { sel: i === S ? 1 : 0 }, geometry: r.geometry };
    });
    map.getSource('routes').setData({ type: 'FeatureCollection', features: fs });
    chips.forEach(function (c, i) { c.getElement().classList.toggle('on', i === S); });
    var r = R[S];
    document.getElementById('hT').textContent = fmtT(r.duration);
    document.getElementById('hD').textContent = fmtD(r.distance);
    document.getElementById('hC').textContent = fmtClock(r.duration);
  }

  function showRoutes(routes, from, dest) {
    R = routes;
    S = 0;
    clearChips();
    routes.forEach(function (r, i) {
      var cs = r.geometry.coordinates;
      var mid = cs[Math.floor(cs.length / 2)];
      var el = document.createElement('div');
      el.className = 'chip';
      el.textContent = fmtT(r.duration);
      el.addEventListener('click', function (ev) { ev.stopPropagation(); S = i; draw(); });
      chips.push(new maplibregl.Marker({ element: el }).setLngLat(mid).addTo(map));
    });
    if (destMarker) { destMarker.remove(); }
    var d = document.createElement('div');
    d.className = 'dest';
    destMarker = new maplibregl.Marker({ element: d, anchor: 'bottom' }).setLngLat([dest.lng, dest.lat]).addTo(map);
    document.getElementById('hN').textContent = dest.name || '';
    document.getElementById('hud').style.display = 'block';
    draw();
    var b = new maplibregl.LngLatBounds();
    routes.forEach(function (r) { r.geometry.coordinates.forEach(function (c) { b.extend(c); }); });
    autoPitch = false;
    var pad = MINI ? { top: 20, bottom: 20, left: 20, right: 20 } : { top: 190, bottom: 100, left: 40, right: 40 };
    map.fitBounds(b, { padding: pad, pitch: 45, bearing: 0, maxZoom: 17, duration: 2000 });
    if (MINI) { try { window.parent.postMessage({ t: 'st', m: 'Rota: ' + fmtT(routes[0].duration) + ' · ' + fmtD(routes[0].distance) }, '*'); } catch (e2) {} }
  }

  function clearRoute() {
    R = [];
    clearChips();
    if (destMarker) { destMarker.remove(); destMarker = null; }
    map.getSource('routes').setData(EMPTY);
    document.getElementById('hud').style.display = 'none';
    autoPitch = true;
  }

  async function goTo(q) {
    q = (q || '').trim();
    if (!q) { return; }
    try {
      status('PROCURANDO...');
      var dest = await geocode(q);
      if (!dest) { status('LOCAL NÃO ENCONTRADO'); return; }
      var from = me ? [me.lng, me.lat] : [map.getCenter().lng, map.getCenter().lat];
      status(me ? 'CALCULANDO ROTA...' : 'SEM GPS · SAINDO DO CENTRO DO MAPA');
      var routes = await getRoutes(from, [dest.lng, dest.lat]);
      if (!routes.length) { status('SEM ROTA POR ESTRADA ATÉ LÁ'); return; }
      status('');
      showRoutes(routes, from, dest);
    } catch (e) {
      status('ERRO: ' + (e && e.message ? e.message : e));
    }
  }
  window.goTo = goTo;

  var qEl = document.getElementById('q');
  function submit() { qEl.blur(); goTo(qEl.value); }
  document.getElementById('go').addEventListener('click', submit);
  qEl.addEventListener('keydown', function (ev) { if (ev.key === 'Enter') { submit(); } });
  document.getElementById('clr').addEventListener('click', clearRoute);


  // ---------- Teclado holográfico (pinça ou toque) ----------
  var kbEl = document.getElementById('kb');
  var KROWS = [
    ['1','2','3','4','5','6','7','8','9','0'],
    ['Q','W','E','R','T','Y','U','I','O','P'],
    ['A','S','D','F','G','H','J','K','L','Ç'],
    ['Z','X','C','V','B','N','M','⌫'],
    ['✕','ESPAÇO','.',',','ENVIAR']
  ];
  (function () {
    var h = '';
    KROWS.forEach(function (row) {
      h += '<div class="kr">';
      row.forEach(function (k) {
        var c = 'k';
        if (k === 'ESPAÇO') { c += ' sp'; } else if (k === 'ENVIAR') { c += ' w go'; } else if (k === '✕' || k === '⌫') { c += ' w'; }
        h += '<div class="' + c + '" data-k="' + k + '">' + k + '</div>';
      });
      h += '</div>';
    });
    kbEl.innerHTML = h;
  })();
  // não deixa o teclado do Android aparecer: quem escreve é o holográfico
  qEl.setAttribute('readonly', 'readonly');
  qEl.setAttribute('inputmode', 'none');
  function openKb() { kbEl.style.display = 'block'; }
  function closeKb() { kbEl.style.display = 'none'; }
  function kbKey(k) {
    if (k === '✕') { closeKb(); return; }
    if (k === '⌫') { qEl.value = qEl.value.slice(0, -1); return; }
    if (k === 'ESPAÇO') { qEl.value += ' '; return; }
    if (k === 'ENVIAR') { closeKb(); submit(); return; }
    if (qEl.value.length < 100) { qEl.value += k.toLowerCase(); }
  }
  // usado pela mão (pinça) e pelo toque: true se o clique foi "engolido" pela interface
  window.uiPress = function (x, y) {
    var el = document.elementFromPoint(x, y);
    if (!el) { return false; }
    var k = el;
    while (k && k !== kbEl && !(k.getAttribute && k.getAttribute('data-k'))) { k = k.parentNode; }
    if (k && k !== kbEl) {
      k.classList.add('hit');
      setTimeout(function () { k.classList.remove('hit'); }, 140);
      kbKey(k.getAttribute('data-k'));
      return true;
    }
    if (el === kbEl) { return true; }
    if (el === qEl) { openKb(); return true; }
    var b = el.closest ? el.closest('#go,#me,#clr,.chip') : null;
    if (b) { b.click(); return true; }
    return false;
  };
  kbEl.addEventListener('touchstart', function (e) {
    var t = e.touches && e.touches[0];
    if (t) { window.uiPress(t.clientX, t.clientY); e.preventDefault(); }
  }, { passive: false });
  qEl.addEventListener('click', openKb);
  document.getElementById('go').addEventListener('click', closeKb);

  window.addEventListener('resize', function () { map.resize(); });

  // ---------- Globinho do canto (MINI) ----------
  if (MINI) {
    document.getElementById('ui').style.display = 'none';
    document.getElementById('me').style.display = 'none';
    document.body.style.background = 'transparent';
    document.documentElement.style.background = 'transparent';
    document.getElementById('map').style.background = 'transparent';
    var hold = false, holdT = null;
    (function spin() {
      if (!hold && !map.isMoving()) {
        var c = map.getCenter();
        map.jumpTo({ center: [c.lng + 0., c.lat] });
      }
      requestAnimationFrame(spin);
    })();
    window.addEventListener('message', function (ev) {
      var d = ev.data || {};
      if (d.t === 'goto') {
        hold = true;
        clearTimeout(holdT);
        holdT = setTimeout(function () { hold = false; }, 60000);
        goTo(d.q);
        return;
      }
      if (d.t !== 'drag' && d.t !== 'zoom') { return; }
      hold = true;
      clearTimeout(holdT);
      holdT = setTimeout(function () { hold = false; }, 3000);
      if (d.t === 'drag') {
        map.panBy([-d.dx * window.innerWidth, -d.dy * window.innerHeight], { animate: false });
      } else {
        map.jumpTo({ zoom: Math.max(0.8, map.getZoom() + Math.log(d.r) / Math.LN2 * 0.8) });
      }
    });
  }
</script>
<script type="module">
  import { HandLandmarker, FilesetResolver } from 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/+esm';

  var WASM = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm';
  var MODEL = 'https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task';
  var tip = document.getElementById('t');
  var video = document.getElementById('cam');
  var rings = [document.getElementById('r1'), document.getElementById('r2')];
  var st = [{ has: false }, { has: false }];
  var prevD = null;

  function say(m) { tip.textContent = m; }
  function dist(a, b) { return Math.hypot(a.x - b.x, a.y - b.y); }

  function frame(hl) {
    var now = performance.now();
    if (video.readyState >= 2) {
      var res = hl.detectForVideo(video, now);
      var hands = res.landmarks || [];
      var pin = [];
      for (var i = 0; i < 2; i++) {
        var s = st[i];
        if (i >= hands.length) { s.has = false; s.wasPinch = false; rings[i].style.display = 'none'; continue; }
        var l = hands[i];
        var size = dist(l[0], l[9]) || 0.001;
        var pr = dist(l[4], l[8]) / size;
        s.pinch = s.pinch ? (pr < 0.5) : (pr < 0.3);
        var nx = 1 - l[9].x, ny = l[9].y;
        if (!s.has) { s.x = nx; s.y = ny; s.has = true; s.wasPinch = false; }
        s.px = s.x; s.py = s.y;
        s.x = s.x + (nx - s.x) * 0.5;
        s.y = s.y + (ny - s.y) * 0.5;
        if (!s.pinch) { s.ui = false; }
        else if (!s.wasPinch) { s.ui = window.uiPress ? window.uiPress(s.px * window.innerWidth, s.py * window.innerHeight) : false; }
        var r = rings[i];
        r.style.display = 'block';
        r.style.left = (s.x * window.innerWidth - 32) + 'px';
        r.style.top = (s.y * window.innerHeight - 32) + 'px';
        if (s.pinch) { r.classList.add('on'); if (!s.ui) { pin.push(s); } } else { r.classList.remove('on'); }
      }

      if (pin.length === 1) {
        prevD = null;
        var p = pin[0];
        if (p.wasPinch) {
          var dx = p.x - p.px, dy = p.y - p.py;
          if (Math.abs(dx) > 0.002 || Math.abs(dy) > 0.002) {
            map.panBy([-dx * window.innerWidth, -dy * window.innerHeight], { animate: false });
          }
        }
      } else if (pin.length === 2) {
        var d = Math.hypot(pin[0].x - pin[1].x, pin[0].y - pin[1].y);
        if (prevD) {
          var ratio = Math.max(0.8, Math.min(1.25, d / prevD));
          map.jumpTo({ zoom: Math.max(0.8, map.getZoom() + Math.log(ratio) / Math.LN2 * 0.8) });
        }
        prevD = d;
      } else {
        prevD = null;
      }

      for (var j = 0; j < 2; j++) { st[j].wasPinch = !!(st[j].has && st[j].pinch); }
    }
    requestAnimationFrame(function () { frame(hl); });
  }

  async function start() {
    try {
      say('INICIANDO GESTOS...');
      var stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 480, height: 360 }, audio: false });
      video.srcObject = stream;
      await video.play();
      var fs = await FilesetResolver.forVisionTasks(WASM);
      var opts = { baseOptions: { modelAssetPath: MODEL, delegate: 'GPU' }, runningMode: 'VIDEO', numHands: 2 };
      var hl;
      try { hl = await HandLandmarker.createFromOptions(fs, opts); }
      catch (e1) { opts.baseOptions.delegate = 'CPU'; hl = await HandLandmarker.createFromOptions(fs, opts); }
      say('GESTOS ATIVOS · PINÇA PARA PEGAR · 2 MÃOS PARA ZOOM');
      frame(hl);
    } catch (e) {
      say('GESTOS INDISPONÍVEIS · ' + (e && e.message ? e.message : e));
    }
  }
  if (window.MINI) {
    tip.style.display = 'none';
  } else {
    start();
  }
</script>
</body>
</html>
"""
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val d = resources.displayMetrics.density

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    } else {
                        request.deny()
                    }
                }
            }

            // Deixa a página usar o GPS (para sair da sua posição na rota)
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                val ok = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                callback.invoke(origin, ok, false)
            }
        }
        root.addView(web, FrameLayout.LayoutParams(-1, -1))

        val close = TextView(this)
        close.text = "✕"
        close.textSize = 22f
        close.gravity = Gravity.CENTER
        close.setTextColor(Color.parseColor("#ffb21e"))
        val lp = FrameLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt())
        lp.gravity = Gravity.TOP or Gravity.END
        lp.topMargin = (44 * d).toInt()
        lp.rightMargin = (12 * d).toInt()
        close.setOnClickListener { finish() }
        root.addView(close, lp)

        setContentView(root)

        // Câmera (gestos de mão) e localização (GPS) precisam estar liberadas antes de carregar a página
        val need = arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) {
            loadPage()
        } else {
            requestPermissions(need.toTypedArray(), 7)
        }
    }

    private fun loadPage() {
        web.loadDataWithBaseURL("https://jarvis.local/", PAGE, "text/html", "utf-8", null)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 7) loadPage()
    }

    // Mantém o Jarvis ouvindo direto enquanto o globo está aberto (igual à tela da câmera)
    override fun onResume() {
        super.onResume()
        ListenService.setGesture(this, true)
    }

    override fun onPause() {
        ListenService.setGesture(this, false)
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
