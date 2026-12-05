package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import org.json.JSONObject
import java.util.Locale

class GestureActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var web: WebView
    private lateinit var tts: TextToSpeech
    private var ttsReady = false
    private val handler = Handler(Looper.getMainLooper())

    private val html = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
<style>
  html, body { margin: 0; height: 100%; overflow: hidden; background: #00050f;
               font-family: monospace; color: #3de0ff; }
  #cam { position: fixed; left: 0; top: 0; width: 100%; height: 100%; object-fit: cover;
         transform: scaleX(-1); opacity: 0.5; }
  #tint { position: fixed; left: 0; top: 0; right: 0; bottom: 0;
          background: linear-gradient(180deg, rgba(22,54,230,0.55), rgba(5,10,69,0.75)); }
  #st { position: fixed; left: 0; right: 0; top: 34px; text-align: center; font-size: 11px;
        letter-spacing: 2px; color: #7fd8ee; }
  .btn { position: fixed; width: 88px; height: 88px; box-sizing: border-box;
         border: 2px solid #3de0ff; border-radius: 18px; background: rgba(0,12,28,0.55);
         display: flex; flex-direction: column; align-items: center; justify-content: center;
         font-size: 26px; box-shadow: 0 0 12px rgba(61,224,255,0.5); overflow: hidden;
         transition: background 0.15s, box-shadow 0.15s; }
  .btn span { font-size: 10px; letter-spacing: 1px; margin-top: 4px; }
  .btn i { position: absolute; left: 0; bottom: 0; height: 6px; width: 0; background: #3de0ff; }
  .btn.hot { background: rgba(61,224,255,0.25); box-shadow: 0 0 24px #3de0ff; }
  .btn.fire { background: #3de0ff; color: #001; }
  #ring { position: fixed; left: 0; top: 0; width: 76px; height: 76px; z-index: 30;
          border: 3px solid #3de0ff; border-radius: 50%; box-sizing: border-box;
          box-shadow: 0 0 16px #3de0ff, inset 0 0 12px #3de0ff; pointer-events: none;
          display: none; transition: transform 0.08s, background 0.08s; }
  #ring.on { background: rgba(61,224,255,0.4); transform: scale(0.65) !important; }
  #msg { position: fixed; left: 20px; right: 20px; bottom: 28px; text-align: center; opacity: 0;
         border: 1px solid #3de0ff; border-radius: 12px; background: rgba(0,12,28,0.7);
         padding: 10px; font-size: 13px; color: #d8f6ff; transition: opacity 0.3s; }
</style>
</head>
<body>
<video id="cam" playsinline muted autoplay></video>
<div id="tint"></div>
<div id="st">INICIANDO CÂMERA...</div>
<div id="ring"></div>
<div id="msg"></div>
<script type="module">
  import { HandLandmarker, FilesetResolver } from 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/+esm';

  var WASM = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm';
  var MODEL = 'https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task';
  var DWELL = 900;   // ms segurando o anel em cima do botão
  var GAIN = 1.35;   // quanto o anel anda a mais que a mão (facilita chegar nos cantos)

  var video = document.getElementById('cam');
  var ring = document.getElementById('ring');
  var stEl = document.getElementById('st');
  var msgEl = document.getElementById('msg');
  var msgT = null;

  // ---- Botões: cantos e laterais ----
  var BTN = [
    { ic: '🌍', lb: 'GLOBO', cmd: 'abrir globo', close: true, pos: 'left:12px;top:70px' },
    { ic: '⛅', lb: 'CLIMA', cmd: 'clima', pos: 'right:12px;top:70px' },
    { ic: '🔊', lb: 'VOL +', cmd: 'aumentar volume', pos: 'left:12px;top:36%' },
    { ic: '🔉', lb: 'VOL -', cmd: 'diminuir volume', pos: 'left:12px;top:calc(36% + 100px)' },
    { ic: '⏭', lb: 'PRÓXIMA', cmd: 'próxima música', pos: 'right:12px;top:36%' },
    { ic: '📶', lb: 'WI-FI', cmd: 'wifi', close: true, pos: 'right:12px;top:calc(36% + 100px)' },
    { ic: '⏯', lb: 'PAUSAR', tg: ['pausar música', 'continuar música'], tl: ['PAUSAR', 'CONTINUAR'], pos: 'left:12px;bottom:110px' },
    { ic: '🔦', lb: 'LANTERNA', tg: ['ligar lanterna', 'apagar lanterna'], tl: ['LANTERNA', 'APAGAR'], pos: 'right:12px;bottom:110px' },
    { ic: '✕', lb: 'SAIR', exit: true, pos: 'left:50%;top:70px;margin-left:-44px' }
  ];
  BTN.forEach(function (b) {
    var d = document.createElement('div');
    d.className = 'btn';
    d.style.cssText = b.pos;
    d.innerHTML = b.ic + '<span>' + b.lb + '</span><i></i>';
    document.body.appendChild(d);
    b.el = d;
    b.bar = d.querySelector('i');
    b.lab = d.querySelector('span');
    b.state = 0;
  });

  window.showMsg = function (t) {
    msgEl.textContent = t;
    msgEl.style.opacity = '1';
    clearTimeout(msgT);
    msgT = setTimeout(function () { msgEl.style.opacity = '0'; }, 4500);
  };

  function fire(b) {
    b.el.classList.add('fire');
    setTimeout(function () { b.el.classList.remove('fire'); }, 350);
    if (b.exit) { if (window.Android) { Android.close(); } return; }
    var cmd = b.cmd;
    if (b.tg) {
      cmd = b.tg[b.state];
      b.state = 1 - b.state;
      b.lab.textContent = b.tl[b.state];
    }
    if (window.Android) { Android.cmd(cmd, !!b.close); }
  }

  function dist(a, c) { return Math.hypot(a.x - c.x, a.y - c.y); }

  function toScreen(lm) {
    var W = window.innerWidth, H = window.innerHeight;
    var vw = video.videoWidth || 480, vh = video.videoHeight || 640;
    var sc = Math.max(W / vw, H / vh), dw = vw * sc, dh = vh * sc;
    var x = (W - dw) / 2 + (1 - lm.x) * dw;
    var y = (H - dh) / 2 + lm.y * dh;
    x = W / 2 + (x - W / 2) * GAIN;
    y = H / 2 + (y - H / 2) * GAIN;
    return { x: Math.max(0, Math.min(W, x)), y: Math.max(0, Math.min(H, y)) };
  }

  var has = false, sx = 0, sy = 0, pinch = false;
  var hover = null, hoverStart = 0, fired = null;

  function btnAt(x, y) {
    for (var i = 0; i < BTN.length; i++) {
      var r = BTN[i].el.getBoundingClientRect();
      if (x >= r.left - 8 && x <= r.right + 8 && y >= r.top - 8 && y <= r.bottom + 8) { return BTN[i]; }
    }
    return null;
  }

  function setHover(b, now) {
    if (hover) { hover.el.classList.remove('hot'); hover.bar.style.width = '0'; }
    hover = b;
    hoverStart = now;
    if (b) { b.el.classList.add('hot'); }
  }

  function frame(hl) {
    var now = performance.now();
    if (video.readyState >= 2) {
      var res = hl.detectForVideo(video, now);
      var hands = res.landmarks || [];
      if (hands.length === 0) {
        has = false;
        ring.style.display = 'none';
        setHover(null, now);
        fired = null;
      } else {
        var l = hands[0];
        var size = dist(l[0], l[9]) || 0.001;
        var pr = dist(l[4], l[8]) / size;
        pinch = pinch ? (pr < 0.5) : (pr < 0.3);
        var p = toScreen(l[8]);
        if (!has) { sx = p.x; sy = p.y; has = true; }
        sx = sx + (p.x - sx) * 0.45;
        sy = sy + (p.y - sy) * 0.45;
        ring.style.display = 'block';
        ring.style.left = (sx - 38) + 'px';
        ring.style.top = (sy - 38) + 'px';
        if (pinch) { ring.classList.add('on'); } else { ring.classList.remove('on'); }

        var b = btnAt(sx, sy);
        if (b !== hover) { setHover(b, now); }
        if (!b) { fired = null; }
        if (b && b !== fired) {
          var prog = (now - hoverStart) / DWELL;
          b.bar.style.width = Math.min(100, prog * 100) + '%';
          if (prog >= 1 || (pinch && now - hoverStart > 150)) {
            fired = b;
            b.bar.style.width = '0';
            fire(b);
          }
        }
      }
    }
    requestAnimationFrame(function () { frame(hl); });
  }

  async function start() {
    try {
      var stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'user', width: { ideal: 480 }, height: { ideal: 640 } }, audio: false
      });
      video.srcObject = stream;
      await video.play();
      stEl.textContent = 'CARREGANDO RECONHECIMENTO DE MÃOS...';
      var fs = await FilesetResolver.forVisionTasks(WASM);
      var opts = { baseOptions: { modelAssetPath: MODEL, delegate: 'GPU' }, runningMode: 'VIDEO', numHands: 1 };
      var hl;
      try { hl = await HandLandmarker.createFromOptions(fs, opts); }
      catch (e1) { opts.baseOptions.delegate = 'CPU'; hl = await HandLandmarker.createFromOptions(fs, opts); }
      stEl.textContent = 'APONTE O ANEL PARA UM BOTÃO · OU FAÇA PINÇA';
      frame(hl);
    } catch (e) {
      stEl.textContent = 'GESTOS INDISPONÍVEIS · ' + (e && e.message ? e.message : e);
    }
  }
  start();
</script>
</body>
</html>
"""

    inner class Bridge {
        @JavascriptInterface
        fun cmd(text: String, closeAfter: Boolean) {
            runOnUiThread { runCommand(text, closeAfter) }
        }

        @JavascriptInterface
        fun close() {
            runOnUiThread { finish() }
        }
    }

    private fun runCommand(text: String, closeAfter: Boolean) {
        Brain.runAsync(this, text) { r ->
            if (isFinishing) return@runAsync
            web.evaluateJavascript("window.showMsg(" + JSONObject.quote(r) + ")", null)
            if (closeAfter) {
                handler.postDelayed({ finish() }, 400)
            } else if (ttsReady) {
                tts.speak(r, TextToSpeech.QUEUE_FLUSH, null, "g")
            }
        }
    }

    override fun onInit(s: Int) {
        if (s == TextToSpeech.SUCCESS) {
            tts.language = Locale("pt", "BR")
            tts.setPitch(0.75f)
            tts.setSpeechRate(0.92f)
            ttsReady = true
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tts = TextToSpeech(this, this)

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#00050f"))

        web = WebView(this)
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.addJavascriptInterface(Bridge(), "Android")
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
        setContentView(root)

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            loadPage()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 8)
        }
    }

    private fun loadPage() {
        web.loadDataWithBaseURL("https://jarvis.local/", html, "text/html", "utf-8", null)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 8) loadPage()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.loadUrl("about:blank")
        web.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
