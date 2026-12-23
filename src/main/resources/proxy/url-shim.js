// Inserted into the pages of the bots: sends their root-relative requests through the panel.
(function(){
  var base=__BASE__;
  function prefixed(p){return p===base||p.startsWith(base+'/');}
  function rw(value){
    var u=value instanceof URL?value.href:value;
    if(typeof u!=='string')return value;
    if(u.startsWith('/')&&!u.startsWith('//'))return prefixed(u)?u:base+u;
    try{
      var parsed=new URL(u,location.href);
      if(parsed.host===location.host&&
         (parsed.origin===location.origin||parsed.protocol==='ws:'||parsed.protocol==='wss:')&&
         !prefixed(parsed.pathname)){
        parsed.pathname=base+parsed.pathname;return parsed.href;
      }
    }catch(e){}
    return value;
  }
  window.__botUiUrl=rw;
  var fetchOriginal=window.fetch;
  window.fetch=function(input,options){
    if(input instanceof Request)input=new Request(rw(input.url),input);
    else input=rw(input);
    return fetchOriginal.call(window,input,options);
  };
  var openOriginal=XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open=function(method,url){
    arguments[1]=rw(url);return openOriginal.apply(this,arguments);
  };
  var WS=window.WebSocket;
  function PatchedWS(url,protocols){
    return protocols!==undefined?new WS(rw(url),protocols):new WS(rw(url));
  }
  PatchedWS.prototype=WS.prototype;
  ['CONNECTING','OPEN','CLOSING','CLOSED'].forEach(function(key){PatchedWS[key]=WS[key];});
  window.WebSocket=PatchedWS;
  // Elements created by scripts, e.g. the iframe with the Twitch login.
  [[HTMLIFrameElement,'src'],[HTMLImageElement,'src'],[HTMLMediaElement,'src'],[HTMLAnchorElement,'href']].forEach(function(entry){
    var prototype=entry[0].prototype,property=Object.getOwnPropertyDescriptor(prototype,entry[1]);
    Object.defineProperty(prototype,entry[1],{
      configurable:true,enumerable:property.enumerable,get:property.get,
      set:function(value){property.set.call(this,typeof value==='string'&&value.startsWith('/')?rw(value):value);}
    });
  });
  var AudioOriginal=window.Audio;
  window.Audio=function(url){return url===undefined?new AudioOriginal():new AudioOriginal(rw(url));};
})();
