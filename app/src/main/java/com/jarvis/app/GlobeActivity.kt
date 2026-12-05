package com.jarvis.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView

class GlobeActivity : Activity() {
    private lateinit var web: WebView

    private val html = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.css">
<style>
  html, body { margin: 0; height: 100%; overflow: hidden; background: transparent; }
  #g { position: fixed; left: 0; top: 0; right: 0; bottom: 0; }
  #t { position: fixed; left: 0; right: 0; bottom: 28px; text-align: center;
       color: #7fd8ee; font: 11px monospace; letter-spacing: 2px; opacity: 0.85; }
  #map { position: fixed; left: 0; top: 0; right: 0; bottom: 0; z-index: 5;
         display: none; opacity: 0; transition: opacity 0.4s; background: #00080d; }
  .leaflet-tile-pane { filter: invert(1) sepia(1) hue-rotate(165deg) saturate(2.5) brightness(0.9); }
  .leaflet-container { background: #00080d; font: 10px monospace; }
  #back { position: fixed; left: 12px; top: 52px; z-index: 10; display: none;
          color: #3de0ff; border: 1px solid #3de0ff; background: rgba(0,12,24,0.7);
          font: 13px monospace; letter-spacing: 2px; padding: 8px 14px; border-radius: 20px; }
</style>
</head>
<body>
<div id="g"></div>
<div id="map"></div>
<div id="back">&#9664; GLOBO</div>
<div id="t">ARRASTE PARA GIRAR · PINCE PARA ZOOM · APROXIME PARA ABRIR O MAPA</div>
<script src="https://cdn.jsdelivr.net/npm/globe.gl"></script>
<script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.js"></script>
<script>
  var IMG = 'https://cdn.jsdelivr.net/npm/three-globe/example/img/';
  var MOON = 'https://cdn.jsdelivr.net/gh/mrdoob/three.js@r150/examples/textures/planets/moon_1024.jpg';
  var el = document.getElementById('g');
  var mapEl = document.getElementById('map');
  var backEl = document.getElementById('back');

  // ---- Terra com fotos de satélite e relevo ----
  var world = Globe()(el)
    .backgroundColor('rgba(0,0,0,0)')
    .globeImageUrl(IMG + 'earth-blue-marble.jpg')
    .bumpImageUrl(IMG + 'earth-topology.png')
    .showAtmosphere(true)
    .atmosphereColor('#6bb6ff')
    .atmosphereAltitude(0.18)
    .width(window.innerWidth)
    .height(window.innerHeight);

  var m = world.globeMaterial();

  var ctl = world.controls();
  ctl.autoRotate = true;
  ctl.autoRotateSpeed = 0.7;
  ctl.enableZoom = true;
  ctl.maxDistance = 4500;

  var cam = world.camera();
  cam.far = 20000;
  cam.updateProjectionMatrix();

  world.pointOfView({ lat: -22.9, lng: -43.2, altitude: 2.3 });

  // ---- Sol, Lua e nuvens ----
  var sun = null, moon = null, clouds = null, flares = [], angle = 0, T = null;

  function findGlobe() {
    var found = null;
    world.scene().traverse(function (o) {
      if (o.isMesh && o.material === m) { found = o; }
    });
    return found;
  }

  function loadImg(url, cb) {
    var im = new Image();
    im.crossOrigin = 'anonymous';
    im.onload = function () { cb(im); };
    im.onerror = function () { cb(null); };
    im.src = url;
  }

  // cria uma textura usando a mesma classe que o globo já usa
  function tex(src) {
    var t = new T(src);
    t.needsUpdate = true;
    if (m.map && m.map.colorSpace) { t.colorSpace = m.map.colorSpace; }
    if (m.map && m.map.encoding) { t.encoding = m.map.encoding; }
    return t;
  }

  function body(base, scale) {
    var mesh = base.clone();
    mesh.material = m.clone();
    mesh.scale.set(scale, scale, scale);
    world.scene().add(mesh);
    return mesh;
  }

  // superfície do Sol: manchas quentes e frias desenhadas na hora
  function sunCanvas() {
    var c = document.createElement('canvas');
    c.width = 512;
    c.height = 256;
    var x = c.getContext('2d');
    x.fillStyle = '#ff9d1c';
    x.fillRect(0, 0, 512, 256);
    for (var i = 0; i < 1500; i++) {
      var px = Math.random() * 512;
      var py = Math.random() * 256;
      var r = 4 + Math.random() * 16;
      var g = x.createRadialGradient(px, py, 0, px, py, r);
      if (Math.random() > 0.5) {
        g.addColorStop(0, 'rgba(255,240,150,0.55)');
      } else {
        g.addColorStop(0, 'rgba(190,60,0,0.45)');
      }
      g.addColorStop(1, 'rgba(255,150,0,0)');
      x.fillStyle = g;
      x.beginPath();
      x.arc(px, py, r, 0, 6.2832);
      x.fill();
    }
    return c;
  }

  function buildSun(base) {
    sun = body(base, 1.6);
    var mat = sun.material;
    mat.map = null;
    mat.bumpMap = null;
    mat.transparent = false;
    mat.opacity = 1;
    mat.shininess = 0;
    mat.color.set('#000000');
    mat.emissive.set('#ffffff');
    mat.emissiveMap = tex(sunCanvas());
    mat.emissiveIntensity = 1.1;
    mat.needsUpdate = true;
    sun.position.set(1500, 300, -1300);

    // brilho em volta do Sol (camadas macias, somando luz)
    for (var i = 0; i < 6; i++) {
      var f = body(base, 1.6 * (1.12 + i * 0.22));
      var fm = f.material;
      fm.map = null;
      fm.bumpMap = null;
      fm.color.set('#000000');
      fm.emissive.set('#ff9a1a');
      fm.transparent = true;
      fm.opacity = 0.2 / (1 + i * 0.5);
      fm.depthWrite = false;
      fm.blending = 2;
      fm.needsUpdate = true;
      f.position.copy(sun.position);
      flares.push(f);
    }
  }

  function buildMoon(base, img) {
    moon = body(base, 0.27);
    var mat = moon.material;
    mat.transparent = false;
    mat.opacity = 1;
    mat.shininess = 2;
    mat.color.set('#ffffff');
    mat.emissive.set('#000000');
    if (img) {
      var t = tex(img);
      mat.map = t;
      mat.bumpMap = t;
      mat.bumpScale = 3;
    } else {
      mat.map = null;
      mat.bumpMap = null;
      mat.color.set('#cfd4da');
    }
    mat.needsUpdate = true;
  }

  function buildClouds(base, img) {
    if (!img) { return; }
    clouds = body(base, 1.012);
    var mat = clouds.material;
    mat.map = tex(img);
    mat.bumpMap = null;
    mat.transparent = true;
    mat.opacity = 0.55;
    mat.depthWrite = false;
    mat.shininess = 0;
    mat.color.set('#ffffff');
    mat.needsUpdate = true;
  }

  function loop() {
    angle += 0.004;
    moon.position.set(Math.cos(angle) * 450, 110, Math.sin(angle) * 450);
    moon.rotation.y += 0.002;
    sun.rotation.y += 0.0015;
    if (clouds) { clouds.rotation.y += 0.0004; }
    requestAnimationFrame(loop);
  }

  function build(base) {
    buildSun(base);
    var pending = 2, moonImg = null, cloudImg = null;
    function done() {
      pending--;
      if (pending === 0) {
        buildMoon(base, moonImg);
        buildClouds(base, cloudImg);
        loop();
      }
    }
    loadImg(MOON, function (i) { moonImg = i; done(); });
    loadImg(IMG + 'clouds.png', function (i) { cloudImg = i; done(); });
  }

  // espera o globo e a foto da Terra carregarem antes de criar o resto
  var tries = 0;
  var wait = setInterval(function () {
    var base = findGlobe();
    tries++;
    if (base && m.map) {
      clearInterval(wait);
      T = m.map.constructor;
      build(base);
    } else if (tries > 150) {
      clearInterval(wait);
    }
  }, 100);

  // ---- Mapa (abre quando chega bem perto do globo) ----
  var map = null;
  var mapOpen = false;

  function openMap(lat, lng) {
    if (mapOpen) { return; }
    mapOpen = true;
    ctl.autoRotate = false;
    if (!map) {
      map = L.map('map', { zoomControl: false, minZoom: 3, worldCopyJump: true });
      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 18,
        attribution: '© OpenStreetMap'
      }).addTo(map);
      map.on('zoomend', function () {
        if (mapOpen && map.getZoom() <= 3) { closeMap(); }
      });
    }
    mapEl.style.display = 'block';
    map.invalidateSize();
    map.setView([lat, lng], 5, { animate: false });
    setTimeout(function () { mapEl.style.opacity = '1'; }, 30);
    backEl.style.display = 'block';
    if (world.pauseAnimation) { world.pauseAnimation(); }
  }

  function closeMap() {
    if (!mapOpen) { return; }
    mapOpen = false;
    var c = map.getCenter();
    mapEl.style.opacity = '0';
    backEl.style.display = 'none';
    setTimeout(function () { if (!mapOpen) { mapEl.style.display = 'none'; } }, 400);
    if (world.resumeAnimation) { world.resumeAnimation(); }
    world.pointOfView({ lat: c.lat, lng: c.lng, altitude: 1.0 }, 0);
    ctl.autoRotate = true;
  }

  backEl.addEventListener('click', closeMap);

  ctl.addEventListener('change', function () {
    if (mapOpen) { return; }
    var pov = world.pointOfView();
    if (pov && pov.altitude < 0.3) { openMap(pov.lat, pov.lng); }
  });

  window.addEventListener('resize', function () {
    world.width(window.innerWidth).height(window.innerHeight);
    if (map) { map.invalidateSize(); }
  });
</script>
</body>
</html>
"""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val d = resources.displayMetrics.density

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#CC00080d"))

        web = WebView(this)
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webChromeClient = WebChromeClient()
        root.addView(web, FrameLayout.LayoutParams(-1, -1))

        val close = TextView(this)
        close.text = "✕"
        close.textSize = 22f
        close.gravity = Gravity.CENTER
        close.setTextColor(Color.parseColor("#3de0ff"))
        val lp = FrameLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt())
        lp.gravity = Gravity.TOP or Gravity.END
        lp.topMargin = (44 * d).toInt()
        lp.rightMargin = (12 * d).toInt()
        close.setOnClickListener { finish() }
        root.addView(close, lp)

        setContentView(root)
        web.loadDataWithBaseURL("https://jarvis.local/", html, "text/html", "utf-8", null)
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
