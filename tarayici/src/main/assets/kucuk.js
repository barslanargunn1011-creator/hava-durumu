/* Küçük pencere: oynayan videoyu uygulamaya bildirir, istenince sayfada yalnızca onu bırakır. */
(function(){
  if(window.__bkucuk||!window.bkoruma)return; window.__bkucuk=1;
  var no=Math.random().toString(36).slice(2),v=null,son='',kap=null,sayfa=null;
  function yolla(t){if(t!==son){son=t;try{bkoruma.postMessage(t)}catch(e){}}}
  function oynuyor(w){return !w.paused&&!w.ended&&w.videoWidth>0&&(!w.muted||!!document.fullscreenElement||kap&&kap.e===w)}
  function bak(w){
    if(oynuyor(w)){v=w;yolla('V:1:'+no+':'+w.videoWidth+':'+w.videoHeight)}
    else if(w===v)yolla('V:0:'+no)
  }
  ['play','playing','pause','ended','emptied','volumechange','resize','loadedmetadata'].forEach(function(o){document.addEventListener(o,function(e){var w=e.target;if(w&&w.tagName==='VIDEO')bak(w)},true)});
  document.addEventListener('fullscreenchange',function(){if(v)bak(v)});
  // Oynatıcı sayfadan kaldırılırsa olay gelmeyebilir
  setInterval(function(){if(v&&!v.isConnected){v=null;yolla('V:0:'+no)}},2000);
  addEventListener('pagehide',function(){yolla('V:0:'+no)});
  // Yalnızca verilen öge görünür kalır ve pencereyi doldurur
  function doldur(e){
    if(kap)return; kap={e:e,c:e.controls,y:window.scrollY};
    if(e.tagName==='VIDEO')e.controls=false;
    e.setAttribute('data-bkucuk','v'); for(var a=e.parentElement;a;a=a.parentElement)a.setAttribute('data-bkucuk','a');
    try{
      if(!sayfa){sayfa=new CSSStyleSheet();sayfa.replaceSync("*{visibility:hidden!important}html,body{background:#000!important;overflow:hidden!important}"+
        "[data-bkucuk=a]{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;backdrop-filter:none!important;container-type:normal!important;translate:none!important;scale:none!important;rotate:none!important;clip-path:none!important;opacity:1!important}"+
        "[data-bkucuk=v]{visibility:visible!important;position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;min-width:0!important;min-height:0!important;max-width:none!important;max-height:none!important;margin:0!important;padding:0!important;border:0!important;transform:none!important;translate:none!important;opacity:1!important;object-fit:contain!important;background:#000!important;z-index:2147483647!important}")}
      document.adoptedStyleSheets=[].concat(Array.prototype.slice.call(document.adoptedStyleSheets),[sayfa])
    }catch(x){}
    if(window.parent!==window)window.parent.postMessage('bkucuk:ac','*')
  }
  function bosalt(){
    if(!kap)return; var k=kap;kap=null;
    try{document.adoptedStyleSheets=Array.prototype.filter.call(document.adoptedStyleSheets,function(x){return x!==sayfa})}catch(x){}
    Array.prototype.forEach.call(document.querySelectorAll('[data-bkucuk]'),function(e){e.removeAttribute('data-bkucuk')}); k.e.removeAttribute('data-bkucuk');
    if(k.e.tagName==='VIDEO')k.e.controls=k.c; setTimeout(function(){window.scrollTo(0,k.y)},60);
    if(window.parent!==window)window.parent.postMessage('bkucuk:kapa','*')
  }
  // Uygulamadan gelen komutlar
  bkoruma.onmessage=function(m){
    var d=m.data; if(!v)return;
    if(d==='ac')doldur(v);else if(d==='kapa')bosalt();else if(d==='dur')v.pause();else if(d==='oynat'){var p=v.play();if(p&&p.catch)p.catch(function(){})}
  };
  // Çerçevedeki oynatıcı üst sayfadan kendisine yer açmasını ister; en üstte uygulamanın izni aranır
  window.addEventListener('message',function(e){
    var d=e.data; if(d!=='bkucuk:ac'&&d!=='bkucuk:kapa')return; e.stopImmediatePropagation();
    if(window.top===window&&!window.__bkucukIzin&&d==='bkucuk:ac')return;
    var l=document.getElementsByTagName('iframe'); for(var i=0;i<l.length;i++)if(l[i].contentWindow===e.source){if(d==='bkucuk:ac')doldur(l[i]);else if(kap&&kap.e===l[i])bosalt()}
  },true);
})();
