package com.mkm.reader

/** Script injected into every EPUB chapter: makes each English word tappable and applies the reading style. */
val READER_JS = """
(function () {
  var hl = true;
  var RE = /[A-Za-z]+(?:['\u2019][A-Za-z]+)*/g;

  function css(S) {
    return "html,body{background:" + S.bg + " !important;color:" + S.fg + " !important;-webkit-tap-highlight-color:transparent;}"
      + "body{font-family:" + S.font + " !important;font-size:" + S.size + "px !important;line-height:" + S.lh + " !important;"
      + "padding:20px " + S.margin + "px 120px " + S.margin + "px !important;margin:0 !important;"
      + "text-align:" + (S.justify ? "justify" : "left") + " !important;overflow-wrap:break-word;-webkit-text-size-adjust:100%;}"
      + "p,div,span,li,td,th,blockquote,h1,h2,h3,h4,h5,h6,section,em,strong,i,b{color:inherit !important;font-family:inherit !important;background-color:transparent !important;}"
      + "h1,h2,h3{text-align:left !important;}"
      + "a{color:" + S.accent + " !important;}"
      + "img{max-width:100% !important;height:auto !important;}svg{max-width:100% !important;}"
      + ".w{border-radius:4px;}"
      + "body .w.unk{background-color:" + S.hlc + " !important;}"
      + "body .w.tap{background-color:" + S.hlc2 + " !important;}";
  }

  function style(S) {
    var el = document.getElementById('mkm-style');
    if (!el) {
      el = document.createElement('style');
      el.id = 'mkm-style';
      (document.head || document.documentElement).appendChild(el);
    }
    el.textContent = css(S);
  }

  function inLink(n) {
    while (n) {
      if (n.nodeName && n.nodeName.toLowerCase() === 'a') return true;
      n = n.parentNode;
    }
    return false;
  }

  function wrap() {
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
    var list = [], n;
    while ((n = walker.nextNode())) {
      var p = n.parentNode;
      if (!p) continue;
      var t = p.nodeName.toLowerCase();
      if (t === 'script' || t === 'style' || t === 'textarea') continue;
      if (inLink(p)) continue;
      if (!/[A-Za-z]/.test(n.nodeValue)) continue;
      list.push(n);
    }
    for (var i = 0; i < list.length; i++) {
      var node = list[i], s = node.nodeValue;
      var frag = document.createDocumentFragment();
      var last = 0, m;
      RE.lastIndex = 0;
      while ((m = RE.exec(s))) {
        if (m.index > last) frag.appendChild(document.createTextNode(s.slice(last, m.index)));
        var sp = document.createElement('span');
        sp.className = 'w';
        sp.textContent = m[0];
        frag.appendChild(sp);
        last = m.index + m[0].length;
      }
      if (last < s.length) frag.appendChild(document.createTextNode(s.slice(last)));
      node.parentNode.replaceChild(frag, node);
    }
  }

  window.setMarks = function (list) {
    window.__U = list;
    var set = {}, i;
    for (i = 0; i < list.length; i++) set[list[i]] = 1;
    var ws = document.querySelectorAll('.w');
    for (i = 0; i < ws.length; i++) {
      var k = ws[i].textContent.toLowerCase().replace(/\u2019/g, "'");
      if (hl && set[k]) ws[i].classList.add('unk'); else ws[i].classList.remove('unk');
    }
  };

  window.applySettings = function (S) {
    window.__S = S;
    hl = !!S.hl;
    style(S);
    window.setMarks(window.__U || []);
  };

  window.clearTap = function () {
    var old = document.querySelector('.w.tap');
    if (old) old.classList.remove('tap');
  };

  window.textFromView = function () {
    var ws = document.querySelectorAll('.w');
    if (!ws.length) return '';
    for (var i = 0; i < ws.length; i++) {
      if (ws[i].getBoundingClientRect().top >= 0) {
        var r = document.createRange();
        r.setStartBefore(ws[i]);
        r.setEndAfter(ws[ws.length - 1]);
        return r.toString();
      }
    }
    return '';
  };

  function init() {
    hl = !!window.__S.hl;
    style(window.__S);
    wrap();
    document.addEventListener('click', function (e) {
      var t = e.target;
      while (t && t !== document.body) {
        if (t.nodeName && t.nodeName.toLowerCase() === 'a') return;
        if (t.classList && t.classList.contains('w')) {
          e.preventDefault();
          window.clearTap();
          t.classList.add('tap');
          Android.onWord(t.textContent);
          return;
        }
        t = t.parentNode;
      }
    }, true);
    Android.onReady();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
"""
