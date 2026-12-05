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
<style>
  html, body { margin: 0; height: 100%; overflow: hidden; background: transparent; }
  #g { position: fixed; left: 0; top: 0; right: 0; bottom: 0; }
  #t { position: fixed; left: 0; right: 0; bottom: 28px; text-align: center;
       color: #7fd8ee; font: 11px monospace; letter-spacing: 2px; opacity: 0.85; }
</style>
</head>
<body>
<div id="g"></div>
<div id="t">ARRASTE PARA GIRAR · PINCE PARA ZOOM · AFASTE PARA VER O SOL E A LUA</div>
<script src="https://cdn.jsdelivr.net/npm/globe.gl"></script>
<script>
  var BLUE = '#3de0ff';
  var el = document.getElementById('g');
  var world = Globe()(el)
    .backgroundColor('rgba(0,0,0,0)')
    .showAtmosphere(true)
    .atmosphereColor(BLUE)
    .atmosphereAltitude(0.2)
    .width(window.innerWidth)
    .height(window.innerHeight);

  var m = world.globeMaterial();
  m.color.set('#031c2c');
  m.transparent = true;
  m.opacity = 0.6;

  var ctl = world.controls();
  ctl.autoRotate = true;
  ctl.autoRotateSpeed = 0.7;
  ctl.enableZoom = true;
  ctl.maxDistance = 4500;

  var cam = world.camera();
  cam.far = 20000;
  cam.updateProjectionMatrix();

  world.pointOfView({ lat: -22.9, lng: -43.2, altitude: 2.3 });

  fetch('https://raw.githubusercontent.com/vasturiano/globe.gl/master/example/datasets/ne_110m_admin_0_countries.geojson')
    .then(function (r) { return r.json(); })
    .then(function (c) {
      world.hexPolygonsData(c.features)
        .hexPolygonResolution(3)
        .hexPolygonMargin(0.35)
        .hexPolygonColor(function () { return 'rgba(61,224,255,0.9)'; });
    })
    .catch(function () {
      document.getElementById('t').innerText = 'SEM INTERNET PARA CARREGAR O MAPA';
    });

  // ---- Sol e Lua ----
  var sun = null, corona = null, moon = null, angle = 0;

  function findGlobe() {
    var found = null;
    world.scene().traverse(function (o) {
      if (o.isMesh && o.material === m) { found = o; }
    });
    return found;
  }

  function addBody(base, color, scale, opacity, glass) {
    var mesh = base.clone();
    var mat = m.clone();
    mat.color.set('#000000');
    if (mat.emissive) { mat.emissive.set(color); }
    mat.transparent = glass;
    mat.opacity = opacity;
    mat.depthWrite = !glass;
    mesh.material = mat;
    mesh.scale.set(scale, scale, scale);
    world.scene().add(mesh);
    return mesh;
  }

  function loop() {
    angle += 0.004;
    moon.position.set(Math.cos(angle) * 450, 110, Math.sin(angle) * 450);
    requestAnimationFrame(loop);
  }

  function build(base) {
    sun = addBody(base, '#ffc21a', 1.6, 1, false);
    sun.position.set(1500, 300, -1300);
    corona = addBody(base, '#ffb000', 2.2, 0.25, true);
    corona.position.copy(sun.position);
    moon = addBody(base, '#eef3f8', 0.27, 1, false);
    loop();
  }

  var tries = 0;
  var wait = setInterval(function () {
    var base = findGlobe();
    tries++;
    if (base) {
      clearInterval(wait);
      build(base);
    } else if (tries > 50) {
      clearInterval(wait);
    }
  }, 100);

  window.addEventListener('resize', function () {
    world.width(window.innerWidth).height(window.innerHeight);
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
