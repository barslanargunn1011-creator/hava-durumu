/* Oynayan videonun köşesine tam ekran düğmesi koyar; sitenin kendi düğmesi olmasa da çalışır. */
(function(){
  if(window.__btam)return; window.__btam=1;
  var yt=/(^|\.)youtube(-nocookie)?\.com$/.test(location.hostname);
  var v=null,kutu=null,dug=null,son=0,say=null;
  // Sayfa, içindeki oynatıcıya tam ekran izni vermeyi unutmuşsa ekle
  function izin(f){try{if(!f.hasAttribute('allowfullscreen'))f.setAttribute('allowfullscreen','');var a=f.getAttribute('allow')||'';if(a&&!/fullscreen/.test(a))f.setAttribute('allow',a+'; fullscreen')}catch(e){}}
  try{new MutationObserver(function(l){l.forEach(function(m){m.addedNodes.forEach(function(n){if(n.nodeName==='IFRAME')izin(n);else if(n.getElementsByTagName)Array.prototype.forEach.call(n.getElementsByTagName('iframe'),izin)})})}).observe(document,{childList:true,subtree:true})}catch(e){}
  function tam(){return document.fullscreenElement||document.webkitFullscreenElement}
  function yap(){
    kutu=document.createElement('div');kutu.style.cssText='all:initial;position:fixed;z-index:2147483647;width:48px;height:48px;display:none';
    var k=kutu.attachShadow?kutu.attachShadow({mode:'closed'}):kutu;dug=document.createElement('button');dug.setAttribute('aria-label','Videoyu tam ekran yap');
    dug.style.cssText='all:initial;display:flex;align-items:center;justify-content:center;width:44px;height:44px;margin:2px;border-radius:22px;background:rgba(15,17,22,.72);cursor:pointer';
    var s=document.createElementNS('http://www.w3.org/2000/svg','svg');s.setAttribute('viewBox','0 0 24 24');s.setAttribute('width','24');s.setAttribute('height','24');
    var p=document.createElementNS('http://www.w3.org/2000/svg','path');p.setAttribute('d','M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5');p.setAttribute('fill','none');p.setAttribute('stroke','#fff');p.setAttribute('stroke-width','2.2');p.setAttribute('stroke-linecap','round');p.setAttribute('stroke-linejoin','round');
    s.appendChild(p);dug.appendChild(s);k.appendChild(dug);
    ['touchstart','touchend','pointerdown','pointerup','mousedown','mouseup'].forEach(function(o){dug.addEventListener(o,function(e){e.stopPropagation()},{passive:true})});
    dug.addEventListener('click',function(e){e.preventDefault();e.stopPropagation();ac()});
  }
  // Tam ekran izni olmayan çerçeve, üst sayfadan kendisini büyütmesini ister
  var dolu=null;
  function doldur(w){if(dolu)return;dolu={w:w,c:w.getAttribute('style'),k:w.controls};w.controls=true;
    var o={position:'fixed',left:0,top:0,width:'100vw',height:'100vh','max-width':'none','max-height':'none',margin:0,transform:'none',background:'#000','object-fit':'contain','z-index':2147483646};
    for(var a in o)w.style.setProperty(a,o[a]+'','important');yon(w)}
  function bosalt(){if(!dolu)return;var d=dolu;dolu=null;if(d.c===null)d.w.removeAttribute('style');else d.w.setAttribute('style',d.c);d.w.controls=d.k}
  function yon(w){if(w.videoWidth>w.videoHeight)setTimeout(function(){try{bkoruma.postMessage('T:yatay')}catch(e){}},200)}
  window.addEventListener('message',function(e){
    var d=e.data;if(typeof d!=='string'||d.indexOf('btam:')!==0)return;e.stopImmediatePropagation();
    if(e.source===window.parent&&window.parent!==window){if(d==='btam:oldu'&&v)doldur(v);else if(d==='btam:bitti')bosalt();return}
    if(d!=='btam:iste')return;
    var l=document.getElementsByTagName('iframe'),f=null;for(var i=0;i<l.length;i++)if(l[i].contentWindow===e.source)f=l[i];
    if(!f||tam()||!f.requestFullscreen)return;var c=e.source,p=f.requestFullscreen();
    if(p&&p.then)p.then(function(){c.postMessage('btam:oldu','*');document.addEventListener('fullscreenchange',function b(){if(tam()!==f){document.removeEventListener('fullscreenchange',b);c.postMessage('btam:bitti','*')}})},function(){})
  },true);
  function ac(){
    if(!v||dolu)return; var w=v,eski=w.controls,izinli=document.fullscreenEnabled!==false&&document.webkitFullscreenEnabled!==false;
    // Oynatıcı çerçevesine izin verilmemişse üst sayfa büyütsün
    if(!izinli&&window.top!==window){window.parent.postMessage('btam:iste','*');gizle();return}
    var f=w.requestFullscreen||w.webkitRequestFullscreen; if(!f){if(w.webkitEnterFullscreen)w.webkitEnterFullscreen();return}
    function don(){if(tam()!==w){w.controls=eski;document.removeEventListener('fullscreenchange',don)}}
    w.controls=true; var r=f.call(w); document.addEventListener('fullscreenchange',don);
    if(r&&r.catch)r.catch(function(){w.controls=eski;document.removeEventListener('fullscreenchange',don);if(window.top!==window)window.parent.postMessage('btam:iste','*')});
    gizle()
  }
  function gizle(){if(kutu)kutu.style.display='none'}
  function yer(){
    if(dolu)return gizle();if(yt)return; // YouTube'un kendi düğmesi var, üstünü kapatma
    if(!v||!v.isConnected||v.ended||tam()||Date.now()-son>4500){gizle();if(!v||!v.isConnected){clearInterval(say);say=null}return}
    var r=v.getBoundingClientRect(),W=window.innerWidth,H=window.innerHeight;
    if(r.width<150||r.height<90||r.bottom<70||r.top>H-60||r.right<60||r.left>W-60){gizle();return}
    if(!kutu)yap(); if(kutu.parentNode!==document.documentElement)document.documentElement.appendChild(kutu);
    kutu.style.left=Math.max(4,Math.min(W-52,r.right-54))+'px';kutu.style.top=Math.max(4,r.top+6)+'px';kutu.style.display='block'
  }
  function goster(){son=Date.now();yer();if(!say&&v)say=setInterval(yer,350)}
  document.addEventListener('play',function(e){var t=e.target;if(!t||t.tagName!=='VIDEO'||(t.loop&&t.muted))return;v=t;goster()},true);
  document.addEventListener('playing',function(e){if(e.target&&e.target.tagName==='VIDEO'&&!(e.target.loop&&e.target.muted)&&v!==e.target){v=e.target;goster()}},true);
  ['touchstart','pointerdown'].forEach(function(o){document.addEventListener(o,function(){if(v)goster()},{passive:true,capture:true})});
  document.addEventListener('fullscreenchange',function(){var f=tam();if(f){gizle();var w=f.tagName==='VIDEO'?f:f.querySelector&&f.querySelector('video');if(w)yon(w)}});
  // Oynayan videonun görüntüsüne dokununca tam ekran; oynatıcının düğmeleri ve alt çubuğu eskisi gibi çalışır
  var bas=null;
  function hedef(x,y){
    var l=document.getElementsByTagName('video');
    for(var i=0;i<l.length;i++){var w=l[i],r=w.getBoundingClientRect();
      if(!w.paused&&!w.ended&&!w.muted&&r.width>=150&&r.height>=90&&x>r.left&&x<r.right&&y>r.top&&y<r.bottom-Math.max(56,r.height*.22))return w}
    return null
  }
  document.addEventListener('pointerdown',function(e){bas=e.isPrimary&&!tam()&&!dolu?hedef(e.clientX,e.clientY):null},true);
  document.addEventListener('click',function(e){
    var w=bas;bas=null; if(!w||!e.isTrusted||tam()||e.target===kutu||hedef(e.clientX,e.clientY)!==w)return;
    if(yt&&!/^\/(watch|embed)/.test(location.pathname))return;
    var t=e.target; if(t!==w&&t.closest&&t.closest('a,button,input,select,label,svg,[role=button],[role=slider],[role=menu],[role=menuitem],[role=dialog]'))return;
    // Üstte başka bir pencere (çerez uyarısı gibi) varsa ona karışma
    if(t!==w){var k=t,b=w.getBoundingClientRect(),q=k.getBoundingClientRect();if(q.width<b.width*.6||q.height<b.height*.5)return}
    e.preventDefault();e.stopImmediatePropagation();v=w;ac()
  },true);
})();
