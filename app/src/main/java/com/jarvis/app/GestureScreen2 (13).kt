package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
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
         transform: scaleX(-1); opacity: 1; }
  #tint { position: fixed; left: 0; top: 0; right: 0; bottom: 0;
          background: transparent; }
  #st { position: fixed; left: 0; right: 0; top: 34px; text-align: center; font-size: 11px;
        letter-spacing: 2px; color: #d8f6ff; text-shadow: 0 0 6px #000; }

  #orb { position: fixed; display: none; border-radius: 50%; box-sizing: border-box;
         border: 6px solid #3de0ff; z-index: 10; pointer-events: none;
         background: radial-gradient(circle, rgba(61,224,255,0.15), rgba(0,12,28,0.35));
         box-shadow: 0 0 26px #3de0ff, inset 0 0 22px rgba(61,224,255,0.8); }
  #orb.dock { border-width: 4px; animation: pulse 2.2s infinite;
              transition: left 0.45s ease, top 0.45s ease, width 0.45s ease, height 0.45s ease; }
  #orb.hot { box-shadow: 0 0 44px #3de0ff, inset 0 0 34px #3de0ff; }
  #orb .o1 { position: absolute; left: 26%; top: 26%; right: 26%; bottom: 26%;
             border: 1px solid rgba(216,246,255,0.6); border-radius: 50%; }
  #orb .o2 { position: absolute; left: 12%; top: 12%; right: 12%; bottom: 12%;
             border: 2px dashed rgba(61,224,255,0.7); border-radius: 50%;
             animation: spin 8s linear infinite; }
  #orb b { position: absolute; left: 0; right: 0; top: 50%; transform: translateY(-50%);
           text-align: center; color: #d8f6ff; font-weight: normal; letter-spacing: 3px; }
  @keyframes spin { to { transform: rotate(360deg); } }
  @keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.7; } }

  #menu { position: fixed; width: 210px; display: none; z-index: 15; opacity: 0;
          transition: opacity 0.2s; }
  .row { position: relative; height: 46px; margin-bottom: 4px; box-sizing: border-box;
         border: 1.5px solid #3de0ff; border-radius: 12px; background: rgba(0,12,28,0.7);
         display: flex; align-items: center; padding: 0 12px; font-size: 12px;
         letter-spacing: 2px; overflow: hidden; transition: background 0.15s; }
  .row b { font-size: 20px; margin-right: 12px; font-weight: normal; }
  .row i { position: absolute; left: 0; bottom: 0; height: 4px; width: 0; background: #3de0ff; }
  .row.hot { background: rgba(61,224,255,0.3); box-shadow: 0 0 14px #3de0ff; }
  .row.fire { background: #3de0ff; color: #001; }

  #cur { position: fixed; left: 0; top: 0; width: 46px; height: 46px; z-index: 30;
         border: 3px solid #3de0ff; border-radius: 50%; box-sizing: border-box;
         box-shadow: 0 0 14px #3de0ff, inset 0 0 10px #3de0ff; pointer-events: none;
         display: none; transition: transform 0.08s, background 0.08s; }
  #cur.on { background: rgba(61,224,255,0.45); transform: scale(0.65); }
  #msg { position: fixed; left: 20px; right: 20px; bottom: 28px; text-align: center; opacity: 0;
         border: 1px solid #3de0ff; border-radius: 12px; background: rgba(0,12,28,0.75);
         padding: 10px; font-size: 13px; color: #d8f6ff; transition: opacity 0.3s; z-index: 40; }

  #news, #camw, #qt, #ch, #gl { position: fixed; left: 20px; top: 80px; width: 220px; max-width: 55vw; display: none;
          z-index: 8; box-sizing: border-box; border: 1px solid rgba(61,224,255,0.7); border-radius: 10px;
          overflow: hidden; transform-origin: 0 0;
          background: rgba(0,12,28,0.35); box-shadow: 0 0 12px rgba(61,224,255,0.35); }
  #news, #qt, #ch { -webkit-backdrop-filter: blur(5px); backdrop-filter: blur(5px); }
  #news.grab, #camw.grab, #qt.grab, #ch.grab, #gl.grab { box-shadow: 0 0 28px #3de0ff; }
  #news.grab, #qt.grab, #ch.grab { background: rgba(0,24,48,0.5); }
  .hd { display: flex; justify-content: space-between; align-items: center; padding: 5px 9px;
        font-size: 9px; letter-spacing: 2px; border-bottom: 1px solid rgba(61,224,255,0.35); }
  .hd i { font-style: normal; font-size: 13px; }
  .rz { position: absolute; right: 4px; bottom: 1px; font-size: 15px; color: #3de0ff;
        text-shadow: 0 0 6px #000; pointer-events: none; }
  #camw video { display: block; width: 100%; aspect-ratio: 4 / 3; object-fit: cover; transform: scaleX(-1); }
  #news .it { padding: 5px 9px; font-size: 10px; line-height: 1.3; color: #d8f6ff;
              border-bottom: 1px solid rgba(61,224,255,0.12);
              display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
  #news .it:last-child { border-bottom: none; padding-bottom: 14px; }
  #qt .r { display: flex; justify-content: space-between; padding: 4px 9px; font-size: 10px; color: #d8f6ff;
           border-bottom: 1px solid rgba(61,224,255,0.12); }
  #qt .r:last-child { border-bottom: none; padding-bottom: 16px; }
  #qt .up { color: #5dff9f; }
  #qt .dn { color: #ff7b7b; }
  #ch canvas { display: block; width: 100%; height: auto; }
  #gl { width: 280px; background: transparent; border: none; box-shadow: none; overflow: visible; }
  #gl.grab { box-shadow: none; background: transparent; }
  #gl .hd { position: absolute; right: 2px; top: 2px; z-index: 3; border: 0; padding: 0; }
  #gl .hd span { display: none; }
  #gl .hd i { opacity: 0.4; font-size: 16px; }
  #gl .rz { opacity: 0.4; }
  #gl .ex { position: absolute; left: 4px; top: 2px; z-index: 3; font-size: 16px; opacity: 0.4; color: #3de0ff; pointer-events: none; }
  #gl iframe { display: block; width: 100%; aspect-ratio: 1 / 1; border: 0; background: transparent; }

  #kb { position: fixed; left: 50%; bottom: 14px; width: 94vw; max-width: 760px; display: none; z-index: 20;
        transform: translateX(-50%) perspective(900px) rotateX(14deg); transform-origin: 50% 100%;
        box-sizing: border-box; padding: 8px; border: 1px solid rgba(61,224,255,0.7); border-radius: 16px;
        background: rgba(0,10,22,0.62); -webkit-backdrop-filter: blur(6px); backdrop-filter: blur(6px);
        box-shadow: 0 0 22px rgba(61,224,255,0.45), inset 0 0 18px rgba(61,224,255,0.18); }
  #kb .disp { min-height: 26px; margin: 0 4px 7px; padding: 4px 10px; font-size: 14px; color: #d8f6ff;
              border-bottom: 1px solid rgba(61,224,255,0.6); letter-spacing: 1px; overflow: hidden;
              white-space: nowrap; text-overflow: ellipsis; }
  #kb .disp.ph { color: rgba(61,224,255,0.5); }
  #kb .kr { display: flex; justify-content: center; gap: 5px; margin-bottom: 5px; }
  #kb .kr:nth-child(3) { padding: 0 3%; }
  #kb .kr:nth-child(4) { padding: 0 6%; }
  #kb .k { flex: 1; max-width: 62px; height: 40px; display: flex; align-items: center; justify-content: center;
           box-sizing: border-box; border: 1.5px solid #3de0ff; border-radius: 8px; font-size: 15px; color: #d8f6ff;
           background: rgba(0,24,44,0.55); box-shadow: inset 0 0 8px rgba(61,224,255,0.25);
           -webkit-user-select: none; user-select: none; transition: background 0.1s; }
  #kb .k.w { max-width: none; flex: 2.2; font-size: 11px; letter-spacing: 2px; }
  #kb .k.sp { max-width: none; flex: 6; font-size: 11px; letter-spacing: 3px; }
  #kb .k.go { background: rgba(61,224,255,0.28); }
  #kb .k.hit { background: #3de0ff; color: #001; box-shadow: 0 0 16px #3de0ff; }
  @media (max-height: 460px) and (orientation: landscape) { #kb .k { height: 33px; font-size: 14px; } #kb .kr { margin-bottom: 4px; } }
  @media (orientation: portrait) { #kb { width: 98vw; } #kb .k { height: 44px; font-size: 14px; } }
  html.blk, html.blk body { background: #000; }
  html.blk #cam { opacity: 0; }
  html.rear #cam, html.rear #camw video { transform: none; }
  @media (orientation: landscape) {
    #menu { width: 430px; column-count: 2; column-gap: 8px; }
    .row { break-inside: avoid; }
    #news, #camw, #qt, #ch { width: 250px; }
    #gl { width: 260px; }
  }
</style>
</head>
<body>
<video id="cam" playsinline muted autoplay></video>
<div id="tint"></div>
<div id="st">INICIANDO CÂMERA...</div>
<div id="orb"><div class="o2"></div><div class="o1"></div><b>J.A.R.V.I.S</b></div>
<div id="news"><div class="hd"><span>📰 FUNDOS IMOBILIÁRIOS</span><i>✕</i></div><div id="nlist"></div><div class="rz">◢</div></div>
<div id="qt"><div class="hd"><span>📈 FUNDOS · COTAÇÕES</span><i>✕</i></div><div id="qlist"></div><div class="rz">◢</div></div>
<div id="ch"><div class="hd"><span id="cht">📊 GRÁFICO · 30D</span><i>✕</i></div><canvas id="cv" width="440" height="220"></canvas><div class="rz">◢</div></div>
<div id="camw"><div class="hd"><span>◉ CÂMERA</span><i>✕</i></div><video id="cam2" playsinline muted autoplay></video><div class="rz">◢</div></div>
<div id="gl"><div class="hd"><span>🌍 GLOBO</span><i>✕</i></div><iframe id="glf"></iframe><div class="ex">⤢</div><div class="rz">◢</div></div>
<div id="kb"></div>
<div id="menu"></div>
<div id="cur"></div>
<div id="msg"></div>
<script type="module">
  import { HandLandmarker, FilesetResolver } from 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/+esm';

  var WASM = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm';
  var MODEL = 'https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task';
  var DWELL = 1100;  // ms apontando para um item do menu para escolher sem pinça
  var GAIN = 1.3;    // quanto o anel anda a mais que a mão

  var video = document.getElementById('cam');
  var cur = document.getElementById('cur');
  var orb = document.getElementById('orb');
  var orbTxt = orb.querySelector('b');
  var menuEl = document.getElementById('menu');
  var stEl = document.getElementById('st');
  var msgEl = document.getElementById('msg');
  var msgT = null;

  // ---- Itens do menu ----
  var ITEMS = [
    { ic: '🌍', lb: 'GLOBO', globe: true },
    { ic: '⛅', lb: 'CLIMA', cmd: 'clima' },
    { ic: '🔊', lb: 'VOLUME +', cmd: 'aumentar volume', keep: true },
    { ic: '🔉', lb: 'VOLUME -', cmd: 'diminuir volume', keep: true },
    { ic: '⏯', lb: 'PAUSAR', tg: ['pausar música', 'continuar música'], tl: ['PAUSAR', 'CONTINUAR'] },
    { ic: '⏭', lb: 'PRÓXIMA', cmd: 'próxima música', keep: true },
    { ic: '🔦', lb: 'LANTERNA', tg: ['ligar lanterna', 'apagar lanterna'], tl: ['LANTERNA', 'APAGAR'] },
    { ic: '⌨', lb: 'TECLADO', kbd: true },
    { ic: '📰', lb: 'NOTÍCIAS', news: true },
    { ic: '📷', lb: 'CÂMERA', cam: true },
    { ic: '📶', lb: 'WI-FI', cmd: 'wifi', close: true },
    { ic: '✕', lb: 'SAIR', exit: true }
  ];
  ITEMS.forEach(function (it) {
    var d = document.createElement('div');
    d.className = 'row';
    d.innerHTML = '<b>' + it.ic + '</b><span>' + it.lb + '</span><i></i>';
    menuEl.appendChild(d);
    it.el = d;
    it.bar = d.querySelector('i');
    it.lab = d.querySelector('span');
    it.state = 0;
  });

  var HINT_START = 'ABRA AS DUAS MÃOS PARA CHAMAR O JARVIS';
  var HINT_FOLLOW = 'SOLTE UMA DAS MÃOS PARA DEIXAR O ANEL AQUI';
  var HINT_DOCK = 'PINÇA NO ANEL PARA ABRIR O MENU';
  var HINT_MENU = 'APONTE E FAÇA PINÇA PARA ESCOLHER';
  function setHint(t) { stEl.textContent = t; }

  window.showMsg = function (t, ms) {
    msgEl.textContent = t;
    msgEl.style.opacity = '1';
    clearTimeout(msgT);
    msgT = setTimeout(function () { msgEl.style.opacity = '0'; }, ms || 4500);
  };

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

  // ---- Estado ----
  var state = 'none';          // none | follow | docked
  var menuOpen = false;
  var ox = 0, oy = 0, osz = 0; // centro e tamanho do anel grande
  var pinch = false, wasPinch = false;
  var has = false, cx = 0, cy = 0, hist = [];
  var twoSince = 0, lessSince = 0;
  var pinchB = false, gzoom = false, gPrevD = 0;
  var hover = null, hoverStart = 0, fired = null, orbStart = 0, orbLock = false;

  function setOrb() {
    orb.style.left = (ox - osz / 2) + 'px';
    orb.style.top = (oy - osz / 2) + 'px';
    orb.style.width = osz + 'px';
    orb.style.height = osz + 'px';
    orbTxt.style.fontSize = Math.max(8, osz / 16) + 'px';
    orbTxt.style.opacity = osz > 150 ? '1' : '0';
  }

  function summon(x, y) {
    state = 'follow';
    orb.classList.remove('dock');
    orb.style.display = 'block';
    ox = x; oy = y; osz = 140;
    setOrb();
    setHint(HINT_FOLLOW);
  }

  var trail = [];  // posições recentes do anel, para guardar onde você soltou

  function dock() {
    var W = window.innerWidth, H = window.innerHeight, r = 50;
    var now = performance.now(), best = null;
    for (var i = 0; i < trail.length; i++) { if (trail[i].t <= now - 450) { best = trail[i]; } }
    if (best) { ox = best.x; oy = best.y; }
    trail = [];
    ox = Math.max(16 + r, Math.min(W - 16 - r, ox));
    oy = Math.max(70 + r, Math.min(H - 70 - r, oy));
    osz = 100;
    orb.classList.add('dock');
    setOrb();
    state = 'docked';
    setHint(HINT_DOCK);
  }

  function rowAt(x, y) {
    for (var i = 0; i < ITEMS.length; i++) {
      var r = ITEMS[i].el.getBoundingClientRect();
      if (x >= r.left - 2 && x <= r.right + 2 && y >= r.top - 2 && y <= r.bottom + 2) { return ITEMS[i]; }
    }
    return null;
  }

  function setHover(it, now) {
    if (hover) { hover.el.classList.remove('hot'); hover.bar.style.width = '0'; }
    hover = it;
    hoverStart = now;
    if (it) { it.el.classList.add('hot'); }
  }

  function openMenu() {
    menuOpen = true;
    var W = window.innerWidth, H = window.innerHeight;
    menuEl.style.display = 'block';
    var mh = menuEl.offsetHeight;
    var left = ox < W / 2 ? 14 : W - 14 - menuEl.offsetWidth;
    var top = oy < H / 2 ? oy + osz / 2 + 10 : oy - osz / 2 - 10 - mh;
    top = Math.max(50, Math.min(H - mh - 10, top));
    menuEl.style.left = left + 'px';
    menuEl.style.top = top + 'px';
    requestAnimationFrame(function () { menuEl.style.opacity = '1'; });
    setHint(HINT_MENU);
  }

  function closeMenu() {
    menuOpen = false;
    orbLock = true;
    setHover(null, 0);
    fired = null;
    menuEl.style.opacity = '0';
    setTimeout(function () { if (!menuOpen) { menuEl.style.display = 'none'; } }, 220);
    if (state === 'docked') { setHint(HINT_DOCK); }
  }

  function select(it) {
    fired = it;
    it.bar.style.width = '0';
    it.el.classList.add('fire');
    setTimeout(function () { it.el.classList.remove('fire'); }, 350);
    if (it.exit) { if (window.Android) { Android.close(); } return; }
    if (it.kbd) { closeMenu(); openKb(); return; }
    if (it.news) { closeMenu(); openNews(); return; }
    if (it.cam) { closeMenu(); openCam(); return; }
    if (it.globe) { closeMenu(); openGlobe(); return; }
    var cmd = it.cmd;
    if (it.tg) {
      cmd = it.tg[it.state];
      it.state = 1 - it.state;
      it.lab.textContent = it.tl[it.state];
    }
    if (window.Android) { Android.cmd(cmd, !!it.close); }
    if (!it.keep) { closeMenu(); }
  }

  function onClick(x, y) {
    if (state !== 'docked') { return; }
    if (menuOpen) {
      var it = rowAt(x, y);
      if (it) { select(it); } else { closeMenu(); }
    } else if (Math.hypot(x - ox, y - oy) <= osz / 2 + 24) {
      openMenu();
    }
  }


  // ---- Teclado holográfico: pinça (ou toque) numa tecla para digitar ----
  var kbEl = document.getElementById('kb');
  var KB = { open: false, text: '' };
  var KROWS = [
    ['1','2','3','4','5','6','7','8','9','0'],
    ['Q','W','E','R','T','Y','U','I','O','P'],
    ['A','S','D','F','G','H','J','K','L','Ç'],
    ['Z','X','C','V','B','N','M','⌫'],
    ['✕','ESPAÇO','.','?','ENVIAR']
  ];
  (function buildKb() {
    var h = '<div class="disp ph" id="kdisp">ESCREVA AQUI</div>';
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
  var kdisp = document.getElementById('kdisp');

  function kbShow() {
    kdisp.textContent = KB.text || 'ESCREVA AQUI';
    if (KB.text) { kdisp.classList.remove('ph'); } else { kdisp.classList.add('ph'); }
  }
  function openKb() {
    KB.open = true;
    KB.text = '';
    kbShow();
    kbEl.style.display = 'block';
    setHint('PINÇA NAS TECLAS PARA ESCREVER');
  }
  function closeKb() {
    KB.open = false;
    kbEl.style.display = 'none';
    if (state === 'docked') { setHint(HINT_DOCK); }
  }
  function kbKey(k) {
    if (k === '✕') { closeKb(); return; }
    if (k === '⌫') { KB.text = KB.text.slice(0, -1); kbShow(); return; }
    if (k === 'ESPAÇO') { if (KB.text.length < 120) { KB.text += ' '; } kbShow(); return; }
    if (k === 'ENVIAR') {
      var t = KB.text.trim();
      if (!t) { return; }
      // com o globo aberto, o texto vira destino de rota; senão vai como comando pro Jarvis
      if (GL.open && glf.contentWindow) {
        glf.contentWindow.postMessage({ t: 'goto', q: t }, '*');
        window.showMsg('Calculando rota para ' + t + '...');
      } else if (window.Android) {
        window.showMsg('...', 15000);
        if (Android.ask) { Android.ask(t); } else { Android.cmd(t, false); }
      }
      KB.text = '';
      kbShow();
      closeKb();
      return;
    }
    if (KB.text.length < 120) { KB.text += k.toLowerCase(); }
    kbShow();
  }
  function kbPress(x, y) {
    if (!KB.open) { return false; }
    var el = document.elementFromPoint(x, y);
    while (el && el !== kbEl && !(el.getAttribute && el.getAttribute('data-k'))) { el = el.parentNode; }
    if (!el || el === kbEl) {
      var r = kbEl.getBoundingClientRect();
      return x >= r.left && x <= r.right && y >= r.top && y <= r.bottom;  // pinça no vazio do teclado: só engole o clique
    }
    el.classList.add('hit');
    setTimeout(function () { el.classList.remove('hit'); }, 140);
    kbKey(el.getAttribute('data-k'));
    return true;
  }
  kbEl.addEventListener('touchstart', function (e) {
    var t = e.touches && e.touches[0];
    if (t) { kbPress(t.clientX, t.clientY); e.stopPropagation(); e.preventDefault(); }
  }, { passive: false });

  // recados do globinho (status da rota)
  window.addEventListener('message', function (ev) {
    var d = ev.data || {};
    if (d.t === 'st' && d.m) { window.showMsg(d.m); }
  });

  // ---- Toque com o dedo: tocar no anel abre o menu, tocar numa opção escolhe ----
  document.addEventListener('touchstart', function (e) {
    var t = e.touches && e.touches[0];
    if (t) { onClick(t.clientX, t.clientY); }
  });

  // ---- Widgets flutuantes (notícias e câmera): arrasta, muda o tamanho e fecha com a pinça ----
  var newsEl = document.getElementById('news');
  var newsList = document.getElementById('nlist');
  var camwEl = document.getElementById('camw');
  var cam2 = document.getElementById('cam2');
  var camStream = null;
  var WGS = [
    { el: newsEl, open: false, scale: 1 },
    { el: camwEl, open: false, scale: 1 },
    { el: document.getElementById('qt'), open: false, scale: 1 },
    { el: document.getElementById('ch'), open: false, scale: 1 },
    { el: document.getElementById('gl'), open: false, scale: 1 }
  ];
  var GL = WGS[4];
  var glf = document.getElementById('glf');
  var moved = false, quotes = [], qi = 0, qTimer = null;
  var act = null;   // widget que a mão está segurando: { w, mode: 'drag' ou 'size', dx, dy, off, base }

  function setScale(w, k) {
    w.scale = k;
    w.el.style.transform = 'scale(' + k + ')';
  }

  function clampW(w) {
    var W = window.innerWidth, H = window.innerHeight;
    var r = w.el.getBoundingClientRect();
    var l = Math.max(0, Math.min(W - r.width, r.left));
    var t = Math.max(0, Math.min(H - r.height, r.top));
    w.el.style.left = l + 'px';
    w.el.style.top = t + 'px';
  }

  function showW(w, x, y) {
    w.open = true;
    setScale(w, 1);
    w.el.style.display = 'block';
    w.el.style.left = x + 'px';
    w.el.style.top = y + 'px';
    clampW(w);
  }

  function closeW(w) {
    w.open = false;
    w.el.classList.remove('grab');
    w.el.style.display = 'none';
    if (w === GL) { glf.srcdoc = ''; }
    var anyOpen = false;
    for (var qi = 0; qi < WGS.length; qi++) { if (WGS[qi].open) { anyOpen = true; } }
    if (!anyOpen) { document.documentElement.classList.remove('blk'); }
    if (act && act.w === w) { act = null; }
  }

  function place(w, x, y) {
    w.el.style.left = x + 'px';
    w.el.style.top = y + 'px';
    clampW(w);
  }

  function rectOf(w) { return w.el.getBoundingClientRect(); }

  // arruma os 3 painéis de fundos imobiliários na tela
  function layoutFii() {
    var W = window.innerWidth, H = window.innerHeight, g = 10, m = 12;
    var n = WGS[0], q = WGS[2], c = WGS[3];
    place(n, m, 60);
    if (W > H) {
      place(q, W - m - rectOf(q).width, 60);
      place(c, W - m - rectOf(c).width, rectOf(q).bottom + g);
    } else {
      place(q, m, rectOf(n).bottom + g);
      place(c, m, rectOf(q).bottom + g);
    }
  }

  function openNews() {
    document.documentElement.classList.add('blk');
    showW(WGS[0], 12, 60);
    showW(WGS[2], 12, 60);
    showW(WGS[3], 12, 60);
    moved = false;
    newsList.innerHTML = '';
    var d = document.createElement('div');
    d.className = 'it';
    d.textContent = 'CARREGANDO NOTÍCIAS...';
    newsList.appendChild(d);
    document.getElementById('qlist').innerHTML = '';
    var q = document.createElement('div');
    q.className = 'r';
    q.textContent = 'CARREGANDO COTAÇÕES...';
    document.getElementById('qlist').appendChild(q);
    layoutFii();
    if (window.Android) { Android.news(); }
  }

  function openCam() {
    var w = WGS[1];
    showW(w, 0, 0);
    document.documentElement.classList.add('blk');
    setScale(w, 1.4);
    var r = rectOf(w);
    place(w, (window.innerWidth - r.width) / 2, (window.innerHeight - r.height) / 2);
    if (camStream) {
      cam2.srcObject = camStream;
      var pp = cam2.play();
      if (pp && pp.catch) { pp.catch(function () {}); }
    }
  }

  function openGlobe() {
    if (GL.open) { return; }
    if (window.Android && Android.globeHtml) { glf.srcdoc = Android.globeHtml(); }
    showW(GL, 0, 0);
    var r = rectOf(GL);
    place(GL, window.innerWidth - r.width - 12, window.innerHeight - r.height - 110);
  }

  function drawChart(i) {
    var q = quotes[i];
    if (!q || !q.h || q.h.length < 2 || !WGS[3].open) { return; }
    document.getElementById('cht').textContent = '📊 ' + q.s + ' · 30D';
    var cv = document.getElementById('cv');
    var g = cv.getContext('2d');
    var w = cv.width, h = cv.height;
    g.clearRect(0, 0, w, h);
    var a = q.h;
    var mn = Math.min.apply(null, a), mx = Math.max.apply(null, a);
    if (mx === mn) { mx = mn + 1; }
    var px = 14, top = 46, bot = h - 14;
    g.strokeStyle = 'rgba(61,224,255,0.18)';
    g.lineWidth = 1;
    for (var k = 0; k < 4; k++) {
      var gy = top + (bot - top) * k / 3;
      g.beginPath();
      g.moveTo(px, gy);
      g.lineTo(w - px, gy);
      g.stroke();
    }
    var pts = [];
    for (var j = 0; j < a.length; j++) {
      pts.push([px + j * (w - 2 * px) / (a.length - 1), bot - (a[j] - mn) / (mx - mn) * (bot - top)]);
    }
    var gr = g.createLinearGradient(0, top, 0, bot);
    gr.addColorStop(0, 'rgba(61,224,255,0.35)');
    gr.addColorStop(1, 'rgba(61,224,255,0)');
    g.beginPath();
    g.moveTo(pts[0][0], bot);
    for (var m = 0; m < pts.length; m++) { g.lineTo(pts[m][0], pts[m][1]); }
    g.lineTo(pts[pts.length - 1][0], bot);
    g.closePath();
    g.fillStyle = gr;
    g.fill();
    g.beginPath();
    for (var n = 0; n < pts.length; n++) {
      if (n === 0) { g.moveTo(pts[n][0], pts[n][1]); } else { g.lineTo(pts[n][0], pts[n][1]); }
    }
    g.strokeStyle = '#3de0ff';
    g.lineWidth = 3;
    g.stroke();
    g.fillStyle = '#d8f6ff';
    g.font = '24px monospace';
    g.fillText('R\u0024 ' + q.p.toFixed(2).replace('.', ','), px, 30);
    g.font = '18px monospace';
    g.fillStyle = q.c >= 0 ? '#5dff9f' : '#ff7b7b';
    var txt = (q.c >= 0 ? '▲ ' : '▼ ') + Math.abs(q.c).toFixed(2).replace('.', ',') + '%';
    g.fillText(txt, w - px - g.measureText(txt).width, 30);
  }

  window.onQuotes = function (arr) {
    var ql = document.getElementById('qlist');
    ql.innerHTML = '';
    quotes = arr || [];
    if (!quotes.length) {
      var e = document.createElement('div');
      e.className = 'r';
      e.textContent = 'COTAÇÕES INDISPONÍVEIS';
      ql.appendChild(e);
      return;
    }
    for (var i = 0; i < quotes.length; i++) {
      var q = quotes[i];
      var r = document.createElement('div');
      r.className = 'r';
      var a = document.createElement('span');
      a.textContent = q.s;
      var b = document.createElement('span');
      b.className = q.c >= 0 ? 'up' : 'dn';
      b.textContent = q.p.toFixed(2).replace('.', ',') + (q.c >= 0 ? ' ▲' : ' ▼') + Math.abs(q.c).toFixed(1).replace('.', ',') + '%';
      r.appendChild(a);
      r.appendChild(b);
      ql.appendChild(r);
    }
    qi = 0;
    drawChart(0);
    if (qTimer) { clearInterval(qTimer); }
    qTimer = setInterval(function () { qi = (qi + 1) % quotes.length; drawChart(qi); }, 4000);
    if (!moved) { layoutFii(); }
  };

  window.onNews = function (arr) {
    if (!WGS[0].open) { return; }
    newsList.innerHTML = '';
    if (!arr || !arr.length) {
      var e = document.createElement('div');
      e.className = 'it';
      e.textContent = 'SEM NOTÍCIAS AGORA, SENHOR.';
      newsList.appendChild(e);
      return;
    }
    for (var i = 0; i < arr.length && i < 5; i++) {
      var d = document.createElement('div');
      d.className = 'it';
      d.textContent = (i + 1) + '. ' + arr[i];
      newsList.appendChild(d);
    }
    if (!moved) { layoutFii(); } else { clampW(WGS[0]); }
  };

  // true se a pinça pegou um widget (arrastar / mudar tamanho) ou fechou ele
  function wgHit(x, y) {
    var list = [];
    for (var i = 0; i < WGS.length; i++) { if (WGS[i].open) { list.push(WGS[i]); } }
    list.sort(function (a, b) { return (Number(b.el.style.zIndex) || 0) - (Number(a.el.style.zIndex) || 0); });
    for (var j = 0; j < list.length; j++) {
      var w = list[j];
      var r = w.el.getBoundingClientRect();
      if (x < r.left - 10 || x > r.right + 10 || y < r.top - 10 || y > r.bottom + 10) { continue; }
      for (var k = 0; k < WGS.length; k++) { WGS[k].el.style.zIndex = 7; }
      w.el.style.zIndex = 9;
      if (x > r.right - 40 && y < r.top + 34) { closeW(w); return true; }
      if (w === GL && x < r.left + 44 && y < r.top + 34) {
        closeW(GL);
        if (window.Android && Android.bigGlobe) { Android.bigGlobe(); }
        return true;
      }
      w.el.classList.add('grab');
      moved = true;
      if (x > r.right - 46 && y > r.bottom - 46) {
        act = { w: w, mode: 'size', base: w.el.offsetWidth, off: (x - r.left) - r.width };
      } else if (w === GL && Math.hypot(x - (r.left + r.right) / 2, y - (r.top + r.bottom) / 2) < Math.min(r.width, r.height) * 0.36) {
        // pinça no meio do globo gira; pinça na borda de fora move o globo todo
        act = { w: w, mode: 'spin', px: x, py: y };
      } else {
        act = { w: w, mode: 'drag', dx: x - r.left, dy: y - r.top };
      }
      return true;
    }
    return false;
  }

  function moveAct(x, y) {
    var w = act.w;
    if (act.mode === 'spin') {
      var rr = w.el.getBoundingClientRect();
      glf.contentWindow.postMessage({ t: 'drag', dx: (x - act.px) / rr.width * 0.8, dy: (y - act.py) / rr.height * 0.8 }, '*');
      act.px = x;
      act.py = y;
      return;
    }
    if (act.mode === 'drag') {
      w.el.style.left = (x - act.dx) + 'px';
      w.el.style.top = (y - act.dy) + 'px';
      clampW(w);
    } else {
      var r = w.el.getBoundingClientRect();
      var k = (x - r.left - act.off) / act.base;
      var maxW = (window.innerWidth - r.left) / act.base;
      var maxH = (window.innerHeight - r.top) / w.el.offsetHeight;
      k = Math.max(0.5, Math.min(2.5, maxW, maxH, k));
      setScale(w, k);
    }
  }

  // ---- Girou o telefone: reencaixa tudo ----
  var lastW = window.innerWidth, lastH = window.innerHeight;
  window.addEventListener('resize', function () {
    var W = window.innerWidth, H = window.innerHeight;
    if (!W || !H || !lastW || !lastH) { return; }
    var kx = W / lastW, ky = H / lastH;
    ox *= kx;
    oy *= ky;
    if (menuOpen) { closeMenu(); }
    if (state === 'docked') { dock(); } else if (state === 'follow') { setOrb(); }
    for (var i = 0; i < WGS.length; i++) {
      var w = WGS[i];
      if (!w.open) { continue; }
      var r = w.el.getBoundingClientRect();
      w.el.style.left = (r.left * kx) + 'px';
      w.el.style.top = (r.top * ky) + 'px';
      clampW(w);
    }
    lastW = W;
    lastH = H;
  });

  window.openNews = openNews;
  window.openCam = openCam;
  window.openGlobe = openGlobe;
  window.closeGlobe = function () { if (GL.open) { closeW(GL); } };
  // fecha só o que foi pedido (globo, notícias+cotações+gráfico, câmera); fechando tudo volta pra tela inicial
  window.closeSome = function (g, n, c) {
    var had = false;
    for (var z = 0; z < WGS.length; z++) { if (WGS[z].open) { had = true; } }
    if (g && GL.open) { closeW(GL); }
    if (n) {
      closeW(WGS[0]); closeW(WGS[2]); closeW(WGS[3]);
      if (qTimer) { clearInterval(qTimer); qTimer = null; }
    }
    if (c) { closeW(WGS[1]); }
    // fechou tudo que estava aberto: volta pra tela inicial do Jarvis
    var left = false;
    for (var y = 0; y < WGS.length; y++) { if (WGS[y].open) { left = true; } }
    if (had && !left && window.Android && Android.home) { Android.home(); }
  };

  // Foto do que a câmera está vendo (JPEG em base64) para o Jarvis analisar
  window.snap = function () {
    try {
      var vw = video.videoWidth, vh = video.videoHeight;
      if (!vw || !vh) { return ''; }
      var sc = Math.min(1, 640 / Math.max(vw, vh));
      var cv = document.createElement('canvas');
      cv.width = Math.round(vw * sc);
      cv.height = Math.round(vh * sc);
      cv.getContext('2d').drawImage(video, 0, 0, cv.width, cv.height);
      var u = cv.toDataURL('image/jpeg', 0.7);
      return u.indexOf(',') > 0 ? u.substring(u.indexOf(',') + 1) : '';
    } catch (e) { return ''; }
  };

  // Troca entre a câmera da frente e a traseira
  var facing = 'user';
  window.flipCam = async function (want) {
    var next = want || (facing === 'user' ? 'environment' : 'user');
    var old = facing;
    if (camStream) { camStream.getTracks().forEach(function (t) { t.stop(); }); }
    var ns = null;
    for (var k = 0; k < 2 && !ns; k++) {
      var f = k === 0 ? next : old;
      try {
        ns = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: f, width: { ideal: 480 }, height: { ideal: 640 } }, audio: false
        });
        facing = f;
      } catch (e) { ns = null; }
    }
    if (!ns) { setHint('NÃO CONSEGUI ABRIR A CÂMERA'); return; }
    camStream = ns;
    video.srcObject = ns;
    cam2.srcObject = ns;
    var p1 = video.play(); if (p1 && p1.catch) { p1.catch(function () {}); }
    var p2 = cam2.play(); if (p2 && p2.catch) { p2.catch(function () {}); }
    document.documentElement.classList.toggle('rear', facing === 'environment');
  };

  function frame(hl) {
    var now = performance.now();
    if (video.readyState >= 2) {
      var res = hl.detectForVideo(video, now);
      var hands = res.landmarks || [];
      var n = hands.length;
      var pts = [];
      for (var i = 0; i < n && i < 2; i++) { pts.push(toScreen(hands[i][9])); }

      if (n > 0) {
        var l = hands[0];
        var size = dist(l[0], l[9]) || 0.001;
        var pr = dist(l[4], l[8]) / size;
        pinch = pinch ? (pr < 0.5) : (pr < 0.3);
      } else { pinch = false; }
      if (n > 1) {
        var l2 = hands[1];
        var size2 = dist(l2[0], l2[9]) || 0.001;
        var pr2 = dist(l2[4], l2[8]) / size2;
        pinchB = pinchB ? (pr2 < 0.5) : (pr2 < 0.3);
      } else { pinchB = false; }

      // ---- Duas mãos em pinça em cima do globo: afasta e aproxima para dar zoom ----
      gzoom = false;
      if (n >= 2 && pinch && pinchB && GL.open) {
        var gr = GL.el.getBoundingClientRect();
        var in1 = pts[0].x > gr.left - 30 && pts[0].x < gr.right + 30 && pts[0].y > gr.top - 30 && pts[0].y < gr.bottom + 30;
        var in2 = pts[1].x > gr.left - 30 && pts[1].x < gr.right + 30 && pts[1].y > gr.top - 30 && pts[1].y < gr.bottom + 30;
        if (in1 && in2) {
          gzoom = true;
          var gd = Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y);
          if (gPrevD > 0) {
            var ratio = Math.max(0.85, Math.min(1.18, gd / gPrevD));
            glf.contentWindow.postMessage({ t: 'zoom', r: ratio }, '*');
          }
          gPrevD = gd;
        }
      }
      if (!gzoom) { gPrevD = 0; }

      // ---- Duas mãos abertas: chama o Jarvis; soltar uma: guarda no canto ----
      if (n >= 2 && !menuOpen && !gzoom) {
        lessSince = 0;
        if (!twoSince) { twoSince = now; }
        if (now - twoSince > 350 && state !== 'follow') {
          summon((pts[0].x + pts[1].x) / 2, (pts[0].y + pts[1].y) / 2);
        }
      } else {
        twoSince = 0;
        if (state === 'follow') {
          if (!lessSince) { lessSince = now; }
          if (now - lessSince > 400) { dock(); lessSince = 0; }
        }
      }
      if (state === 'follow' && n >= 2) {
        var mx = (pts[0].x + pts[1].x) / 2, my = (pts[0].y + pts[1].y) / 2;
        var d = Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y);
        var tsz = Math.max(110, Math.min(window.innerWidth * 0.92, d * 0.9));
        ox += (mx - ox) * 0.4;
        oy += (my - oy) * 0.4;
        osz += (tsz - osz) * 0.3;
        setOrb();
        trail.push({ t: now, x: ox, y: oy });
        while (trail.length > 1 && now - trail[0].t > 1000) { trail.shift(); }
      }

      // ---- Cursor (uma mão) ----
      if (n > 0 && state !== 'follow') {
        var p = pts[0];
        if (!has) { cx = p.x; cy = p.y; has = true; }
        cx += (p.x - cx) * 0.45;
        cy += (p.y - cy) * 0.45;
        cur.style.display = 'block';
        cur.style.left = (cx - 23) + 'px';
        cur.style.top = (cy - 23) + 'px';
        if (pinch) { cur.classList.add('on'); } else { cur.classList.remove('on'); }
        hist.push({ t: now, x: cx, y: cy });
        while (hist.length > 1 && now - hist[0].t > 700) { hist.shift(); }
      } else {
        has = false;
        cur.style.display = 'none';
        hist = [];
      }

      // ---- Clique (pinça) ----
      if (pinch && !wasPinch && has && state !== 'follow') {
        var q = hist[0];
        for (var k = 0; k < hist.length; k++) { if (hist[k].t <= now - 150) { q = hist[k]; } }
        var onOrb = state === 'docked' && !menuOpen && Math.hypot(q.x - ox, q.y - oy) <= osz / 2 + 24;
        if (KB.open && !menuOpen && !onOrb && kbPress(q.x, q.y)) { }
        else if (menuOpen || onOrb) { onClick(q.x, q.y); }
        else if (!wgHit(q.x, q.y)) { onClick(q.x, q.y); }
      }
      // segurando um widget com a pinça
      if (act) {
        if (pinch && has) {
          if (gzoom && act.mode === 'spin') { act.px = cx; act.py = cy; } else { moveAct(cx, cy); }
        }
        else { act.w.el.classList.remove('grab'); act = null; }
      }
      wasPinch = pinch;

      // ---- Apontar e esperar (sem pinça) ----
      if (state === 'docked' && has) {
        if (menuOpen) {
          var it = rowAt(cx, cy);
          if (it !== hover) { setHover(it, now); }
          if (!it) { fired = null; }
          if (it && it !== fired) {
            var pg = (now - hoverStart) / DWELL;
            it.bar.style.width = Math.min(100, pg * 100) + '%';
            if (pg >= 1) { select(it); }
          }
        } else {
          var over = Math.hypot(cx - ox, cy - oy) <= osz / 2 + 24;
          if (!over) { orbLock = false; }
          if (over && !orbLock) {
            if (!orbStart) { orbStart = now; orb.classList.add('hot'); }
            if (now - orbStart > 1500) { orbStart = 0; orb.classList.remove('hot'); openMenu(); }
          } else if (orbStart) { orbStart = 0; orb.classList.remove('hot'); }
        }
      } else {
        if (hover) { setHover(null, now); }
        if (orbStart) { orbStart = 0; orb.classList.remove('hot'); }
      }
    }
    requestAnimationFrame(function () { frame(hl); });
  }

  async function start() {
    try {
      var stream = null;
      for (var tryN = 0; tryN < 4 && !stream; tryN++) {
        try {
          stream = await navigator.mediaDevices.getUserMedia({
            video: { facingMode: 'user', width: { ideal: 480 }, height: { ideal: 640 } }, audio: false
          });
        } catch (eg) {
          if (tryN == 3) { throw eg; }
          await new Promise(function (r) { setTimeout(r, 800); });
        }
      }
      video.srcObject = stream;
      camStream = stream;
      cam2.srcObject = stream;
      await video.play();
      setHint('CARREGANDO RECONHECIMENTO DE MÃOS...');
      var fs = await FilesetResolver.forVisionTasks(WASM);
      var opts = { baseOptions: { modelAssetPath: MODEL, delegate: 'GPU' }, runningMode: 'VIDEO', numHands: 2 };
      var hl;
      try { hl = await HandLandmarker.createFromOptions(fs, opts); }
      catch (e1) { opts.baseOptions.delegate = 'CPU'; hl = await HandLandmarker.createFromOptions(fs, opts); }
      setHint(HINT_START);
      if (window.Android && Android.wantNews()) { openNews(); }
      if (window.Android && Android.wantCam()) { openCam(); }
      if (window.Android && Android.wantGlobe()) { openGlobe(); }
      frame(hl);
    } catch (e) {
      setHint('GESTOS INDISPONÍVEIS · ' + (e && e.message ? e.message : e));
    }
  }
  start();
</script>
</body>
</html>
"""

    companion object {
        // Tela de gestos que está aberta agora (o Jarvis usa pra enxergar pela câmera)
        @Volatile
        var current: GestureActivity? = null
    }

    // Pede uma foto da câmera à página. Devolve o JPEG em base64 (ou null se falhar)
    fun snapshot(cb: (String?) -> Unit) {
        runOnUiThread {
            if (isFinishing) {
                cb(null)
            } else {
                web.evaluateJavascript("window.snap()") { v ->
                    val b = (v ?: "").trim().trim('"')
                    cb(if (b.length > 200 && b != "null") b else null)
                }
            }
        }
    }

    fun openGlobe() {
        runOnUiThread { if (!isFinishing) web.evaluateJavascript("window.openGlobe()", null) }
    }

    // Volta pra tela inicial do Jarvis (a mesma de quando você abre o app)
    fun goHome() {
        if (isFinishing) return
        val i = Intent(this, MainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(i)
        finish()
    }

    fun closeWidgets(globe: Boolean, news: Boolean, cam: Boolean) {
        runOnUiThread {
            if (!isFinishing) web.evaluateJavascript("window.closeSome(" + globe + "," + news + "," + cam + ")", null)
        }
    }

    fun closeGlobe() {
        runOnUiThread { if (!isFinishing) web.evaluateJavascript("window.closeGlobe()", null) }
    }

    // want: "user" (frente), "environment" (traseira) ou null para alternar
    fun flip(want: String?) {
        runOnUiThread {
            if (!isFinishing) {
                val arg = if (want == null) "null" else "'" + want + "'"
                web.evaluateJavascript("window.flipCam(" + arg + ")", null)
            }
        }
    }

    inner class Bridge {
        @JavascriptInterface
        fun cmd(text: String, closeAfter: Boolean) {
            runOnUiThread { runCommand(text, closeAfter) }
        }

        // Igual ao lápis: manda o texto, a resposta aparece na tela e ele fala
        @JavascriptInterface
        fun ask(text: String) {
            runOnUiThread { askJarvis(text) }
        }

        @JavascriptInterface
        fun wantNews(): Boolean = intent.getBooleanExtra("news", false)

        @JavascriptInterface
        fun wantCam(): Boolean = intent.getBooleanExtra("cam", false)

        @JavascriptInterface
        fun home() {
            runOnUiThread { goHome() }
        }

        // Do globo pequeno (painel) para o globo grande, em tela cheia
        @JavascriptInterface
        fun bigGlobe() {
            runOnUiThread { startActivity(Intent(this@GestureActivity, GlobeActivity::class.java)) }
        }

        @JavascriptInterface
        fun wantGlobe(): Boolean = intent.getBooleanExtra("globe", false)

        // Página do globo no modo "painel" (sem gestos próprios: quem controla é esta tela)
        @JavascriptInterface
        fun globeHtml(): String = GlobeActivity.PAGE.replace("<head>", "<head><script>window.MINI=true;</script>")

        @JavascriptInterface
        fun news() {
            Thread {
                val h = try { Brain.headlines().toString() } catch (e: Exception) { "[]" }
                runOnUiThread {
                    if (!isFinishing) web.evaluateJavascript("window.onNews(" + h + ")", null)
                }
                val q = try { Brain.quotes().toString() } catch (e: Exception) { "[]" }
                runOnUiThread {
                    if (!isFinishing) web.evaluateJavascript("window.onQuotes(" + q + ")", null)
                }
            }.start()
        }

        @JavascriptInterface
        fun say(text: String) {
            runOnUiThread { if (ttsReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "n") }
        }

        @JavascriptInterface
        fun close() {
            runOnUiThread { finish() }
        }
    }

    private fun askJarvis(text: String) {
        Brain.runAsync(this, text) { r ->
            if (isFinishing) return@runAsync
            web.evaluateJavascript("window.showMsg(" + JSONObject.quote(r) + ", 15000)", null)
            ListenService.speak(r)
        }
    }

    private fun runCommand(text: String, closeAfter: Boolean) {
        Brain.runAsync(this, text) { r ->
            if (isFinishing) return@runAsync
            web.evaluateJavascript("window.showMsg(" + JSONObject.quote(r) + ")", null)
            if (closeAfter) {
                handler.postDelayed({ finish() }, 400)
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

    override fun onNewIntent(i: Intent?) {
        super.onNewIntent(i)
        setIntent(i)
        if (i?.getBooleanExtra("news", false) == true) web.evaluateJavascript("window.openNews()", null)
        if (i?.getBooleanExtra("cam", false) == true) web.evaluateJavascript("window.openCam()", null)
        if (i?.getBooleanExtra("globe", false) == true) web.evaluateJavascript("window.openGlobe()", null)
    }

    override fun onResume() {
        super.onResume()
        current = this
        ListenService.onGestureMsg = { user, text ->
            if (!isFinishing) {
                val line = (if (user) "VOCÊ ▸ " else "JARVIS ▸ ") + text
                web.evaluateJavascript("window.showMsg(" + JSONObject.quote(line) + ")", null)
            }
        }
        ListenService.setGesture(this, true)
    }

    override fun onPause() {
        if (current === this) current = null
        ListenService.setGesture(this, false)
        ListenService.onGestureMsg = null
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.loadUrl("about:blank")
        web.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
