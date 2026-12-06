package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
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
  .ring { position: fixed; left: 0; top: 0; width: 64px; height: 64px; z-index: 20;
          border: 3px solid #3de0ff; border-radius: 50%; box-sizing: border-box;
          box-shadow: 0 0 14px #3de0ff, inset 0 0 10px #3de0ff; pointer-events: none;
          display: none; transition: transform 0.08s, background 0.08s; }
  .ring.on { background: rgba(61,224,255,0.35); transform: scale(0.65) !important; }
</style>
</head>
<body>
<div id="g"></div>
<div id="map"></div>
<div id="back">&#9664; GLOBO</div>
<video id="cam" playsinline muted autoplay style="position:fixed;left:0;top:0;width:2px;height:2px;opacity:0.01;pointer-events:none"></video>
<div class="ring" id="r1"></div>
<div class="ring" id="r2"></div>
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
<script type="module">
  import { HandLandmarker, FilesetResolver } from 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/+esm';

  var WASM = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm';
  var MODEL = 'https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task';
  var tip = document.getElementById('t');
  var video = document.getElementById('cam');
  var rings = [document.getElementById('r1'), document.getElementById('r2')];
  var st = [{ has: false }, { has: false }];
  var prevD = null, zAcc = 0, lastPinch = 0;

  function say(m) { tip.textContent = m; }
  function dist(a, b) { return Math.hypot(a.x - b.x, a.y - b.y); }

  function dragGlobe(dx, dy) {
    var pov = world.pointOfView();
    var lat = Math.max(-85, Math.min(85, pov.lat + dy * 60 * pov.altitude));
    var lng = pov.lng - dx * 100 * pov.altitude;
    world.pointOfView({ lat: lat, lng: lng }, 0);
  }

  function zoomGlobe(ratio) {
    var pov = world.pointOfView();
    var alt = Math.max(0.02, Math.min(8, pov.altitude / ratio));
    world.pointOfView({ altitude: alt }, 0);
    if (alt < 0.3 && !mapOpen) { openMap(pov.lat, pov.lng); }
  }

  function zoomMap(ratio) {
    zAcc += Math.log(ratio) / Math.log(2);
    if (zAcc > 0.5) { map.zoomIn(1); zAcc = 0; }
    else if (zAcc < -0.5) { map.zoomOut(1); zAcc = 0; }
  }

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
        var r = rings[i];
        r.style.display = 'block';
        r.style.left = (s.x * window.innerWidth - 32) + 'px';
        r.style.top = (s.y * window.innerHeight - 32) + 'px';
        if (s.pinch) { r.classList.add('on'); pin.push(s); } else { r.classList.remove('on'); }
      }

      if (pin.length > 0) { lastPinch = now; }

      if (pin.length === 1) {
        prevD = null;
        var p = pin[0];
        if (p.wasPinch) {
          var dx = p.x - p.px, dy = p.y - p.py;
          if (Math.abs(dx) > 0.002 || Math.abs(dy) > 0.002) {
            if (mapOpen) { map.panBy([-dx * window.innerWidth, -dy * window.innerHeight], { animate: false }); }
            else { dragGlobe(dx, dy); }
          }
        }
      } else if (pin.length === 2) {
        var d = Math.hypot(pin[0].x - pin[1].x, pin[0].y - pin[1].y);
        if (prevD) {
          var ratio = Math.max(0.8, Math.min(1.25, d / prevD));
          if (mapOpen) { zoomMap(ratio); } else { zoomGlobe(ratio); }
        }
        prevD = d;
      } else {
        prevD = null;
        zAcc = 0;
      }

      for (var j = 0; j < 2; j++) { st[j].wasPinch = !!(st[j].has && st[j].pinch); }

      if (!mapOpen) { ctl.autoRotate = (now - lastPinch > 3000); }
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
    // Globinho do canto: sem gestos de mão, sem texto, mais perto e girando
    document.getElementById('t').style.display = 'none';
    ctl.autoRotateSpeed = 1.2;
    world.pointOfView({ altitude: 1.7 }, 0);
    // Recebe os gestos da tela de mãos (arrastar e zoom) e deixa de girar sozinho um tempinho
    var holdT = null;
    window.addEventListener('message', function (ev) {
      var d = ev.data || {};
      if (d.t !== 'drag' && d.t !== 'zoom') { return; }
      ctl.autoRotate = false;
      clearTimeout(holdT);
      holdT = setTimeout(function () { if (!mapOpen) { ctl.autoRotate = true; } }, 3000);
      if (d.t === 'drag') {
        if (mapOpen) { map.panBy([-d.dx * window.innerWidth, -d.dy * window.innerHeight], { animate: false }); }
        else { dragGlobe(d.dx, d.dy); }
      } else {
        if (mapOpen) { zoomMap(d.r); } else { zoomGlobe(d.r); }
      }
    });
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
        root.setBackgroundColor(Color.parseColor("#CC00080d"))

        web = WebView(this)
        web.setBackgroundColor(Color.TRANSPARENT)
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
        }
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

        // A câmera precisa estar liberada antes de carregar a página (gestos de mão)
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            loadPage()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 7)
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
