
window.onerror=function(m,u,l){try{if(window.report)report('js err: '+m+' @'+l);}catch(z){}return true;};
var B='http://10.165.237.41:8080';
var PB=0;var WIDE=0;var TOPP=62;var LEFTP=56;
try{var mt=location.search.match(/[?&]top=(\d+)/);if(mt)TOPP=parseInt(mt[1],10);var ml=location.search.match(/[?&]left=(\d+)/);if(ml)LEFTP=parseInt(ml[1],10);}catch(e){}
try{var qm=location.search.match(/[?&]api=([^&]+)/);if(qm){var qu=decodeURIComponent(qm[1]);if(/^http:\/\/(10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.\d+\.\d+|127\.0\.0\.1|localhost)(:\d+)?$/.test(qu))B=qu;}}catch(e){}
function $(i){return document.getElementById(i);}
function mkXHR(){if(window.XMLHttpRequest)return new XMLHttpRequest();try{return new ActiveXObject('Microsoft.XMLHTTP');}catch(z){}return null;}
function pj(t){if(window.JSON&&JSON.parse)return JSON.parse(t);t=String(t);if(/^[\],:{}\s]*$/.test(t.replace(/\\(?:["\\\/bfnrt]|u[0-9a-fA-F]{4})/g,'@').replace(/"[^"\\\n\r]*"|true|false|null|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?/g,']').replace(/(?:^|:|,)(?:\s*\[)+/g,'')))return (new Function('return ('+t+')'))();throw 1;}
function nop(){}
function ob(n){var o=window[n];if(!o)return null;try{return (typeof o==='function')?o():o;}catch(z){return null;}}
function clean(v){if(v===undefined||v===null)return '';var t=String(v).replace(/^\s+|\s+$/g,'');if(t===''||t==='0'||t.toLowerCase()==='none'||t.toLowerCase()==='null')return '';return t;}
function num(v){try{var n=parseFloat(v);if(isNaN(n))return v;return String(Math.round(n)).replace(/\B(?=(\d{3})+(?!\d))/g,' ');}catch(x){return v;}}
var C={};
function set(id,v){v=String(v);if(C[id]!==v){var el=$(id);if(el)el.innerHTML=esc(v);C[id]=v;}}
var BZ={};
function gate(k,ms){var t=(new Date()).getTime();if(BZ[k]&&t-BZ[k]<ms)return false;BZ[k]=t;return true;}
function esc(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;').replace(/'/g,'&#39;');}
function safeCol(c){return /^#[0-9a-fA-F]{6}$/.test(c||'')?c:'#32a4d7';}
function safePkg(p){return String(p||'').replace(/[^A-Za-z0-9._]/g,'');}
var ICD={},ICQ=[],ICB=0,ICF={},ICRX=new RegExp('^data:image/png;base64,[A-Za-z0-9+/=]+$');
function icoSrc(p){if(ICD[p])return ICD[p];try{var v=window.localStorage&&window.localStorage.getItem('ic_'+p);if(v&&ICRX.test(v)){ICD[p]=v;return v;}}catch(z){}return '';}
function icoStore(p,t){try{var ls=window.localStorage;if(!ls||t.length>9000)return;var ix=(ls.getItem('ic_idx')||'').split(','),out=[],i;
  for(i=0;i<ix.length;i++){if(ix[i]&&ix[i]!==p)out.push(ix[i]);}out.push(p);while(out.length>24){ls.removeItem('ic_'+out.shift());}
  ls.setItem('ic_'+p,t);ls.setItem('ic_idx',out.join(','));}catch(z){}}
function icoNext(){
  if(ICB||!ICQ.length)return;var p=ICQ.shift(),x;try{x=mkXHR();}catch(z){return;}if(!x)return;ICB=1;
  try{x.open('GET',B+'/api/icon64?p='+encodeURIComponent(p),true);try{x.timeout=4000;}catch(z){}
    x.onreadystatechange=function(){if(x.readyState!=4)return;x.onreadystatechange=nop;ICB=0;var t=x.responseText||'';
      if(x.status==200&&ICRX.test(t)){ICD[p]=t;icoStore(p,t);var im=document.getElementsByTagName('img'),i;
        for(i=0;i<im.length;i++){if(im[i].getAttribute('data-p')===p){im[i].src=t;im[i].style.display='';}}}
      else if(x.status!=404){ICF[p]=(ICF[p]||0)+1;if(ICF[p]<4){setTimeout(function(){ICQ.push(p);icoNext();},8000);}}
      setTimeout(icoNext,60);};
    x.send(null);}catch(z){ICB=0;}
}
function icoImg(it){var p=safePkg(it.pkg);if(!p)return '';var s=icoSrc(p);
  if(!s){var k,have=false;for(k=0;k<ICQ.length;k++){if(ICQ[k]===p)have=true;}if(!have){ICQ.push(p);setTimeout(icoNext,30);}}
  return '<img data-p="'+p+'"'+(s?' src="'+s+'"':' style="display:none"')+'>';}
var N=[],fails=0,nextTry=0,gotApi=false;
function skipNet(){if(gotApi)return false;return nextTry&&(new Date()).getTime()<nextTry;}
function setOff(on){var a=$('xb'),l=$('bl');if(a)a.style.display=on?'block':'none';if(l)l.style.opacity=on?'0.35':'1';var od=$('od');if(od)od.style.background=on?'#ff5c5c':'#34d399';var q=$('bat'),n=$('bn'),p=$('bp');if(q)q.style.borderColor=on?'#5d6b80':'#fff';if(n)n.style.background=on?'#5d6b80':'#fff';if(p)p.style.color=on?'#5d6b80':'#fff';if(on){set('bp','--');var f=$('bf');if(f)f.style.width='0px';for(var i=1;i<=4;i++){var s=$('s'+i);if(s)s.className='sg';}var g=$('bdg');if(g)g.style.display='none';}}
function netFail(){fails++;nextTry=(new Date()).getTime()+Math.min(30000,3000*fails);setOff(true);}
function netOk(){fails=0;nextTry=0;gotApi=true;setOff(false);}
function carFast(){
  var g=ob('GetCar');if(!g)return;
  try{var sp=parseFloat(g.Speed());var v=isNaN(sp)?0:Math.round(sp);set('sp',v);
    var w=Math.round(Math.min(1,Math.max(0,v/180))*100);if(C.w!==w){$('gb').style.width=w+'%';C.w=w;}}catch(x){}
}
function f1(v){var n=parseFloat(v);if(isNaN(n)||n<0)return '--';return n>=100?String(Math.round(n)):(Math.round(n*10)/10).toFixed(1);}
var TRIP=1;
function selTrip(n){TRIP=n;var a=$('tb1'),b=$('tb2');if(a)a.className=(n===1)?'g gs tb':'g tb';if(b)b.className=(n===2)?'g gs tb':'g tb';C.c='';C.k='';C.a='';try{carSlow();}catch(z){}}
function carSlow(){
  var g=ob('GetCar');if(!g)return;
  try{var am=Math.round(parseFloat(g.Autonomy()));var at=isNaN(am)?'--':String(am);set('au',at);var ae=$('au');if(ae){var fs=at.length>=4?'33px':'40px';if(ae.style.fontSize!==fs)ae.style.fontSize=fs;}}catch(x){}
  var un='l/100';try{var gu=ob('GetUnits');if(gu){var uc=clean(gu.Consumption());if(uc)un=uc;}}catch(z){}
  try{var tt=ob('GetCarTrip'+TRIP);if(tt){var cs=parseFloat(tt.Consumption()),av=parseFloat(tt.AverageSpeed());
    set('c',(isNaN(cs)||cs<=0)?'--':cs.toFixed(1));set('u',un);set('k',f1(tt.Mileage()));set('a',(isNaN(av)||av<=0)?'--':Math.round(av));}}catch(x){}
  try{var p0=ob('GetCurrentPosition');if(p0){var alv=p0.Altitude();set('al',(alv===undefined||alv===null||isNaN(parseFloat(alv))||parseFloat(alv)===0)?'--':Math.round(parseFloat(alv)));}}catch(x){}
  try{var p=ob('GetCurrentPosition');if(p){var st=clean(p.Street()),tw=clean(p.Town());
    if(MSGU&&(new Date()).getTime()<MSGU){}else if(st||tw){set('adr',st||tw);set('adr2',st?tw:'');}
    else{var la=p.Latitude(),lo=p.Longitude();if(la!==undefined&&lo!==undefined&&la!==null&&lo!==null&&(parseFloat(la)!==0||parseFloat(lo)!==0)){
      if(!HAVEADR){set('adr',parseFloat(la).toFixed(4)+', '+parseFloat(lo).toFixed(4));place(la,lo);}}else if(!HAVEADR){set('adr','fara pozitie GPS');}}}}catch(x){}
}
var HAVEADR=false;
function place(la,lo){
  if(skipNet()||!gate('pl',20000))return;
  try{var x=mkXHR();x.open('GET',B+'/api/place?lat='+la+'&lon='+lo+'&t='+(new Date()).getTime(),true);try{x.timeout=8000;}catch(e){}
    x.onreadystatechange=function(){if(x.readyState!=4)return;x.onreadystatechange=nop;if(x.status!=200)return;
      var o;try{o=pj(x.responseText);}catch(e){return;}if(o&&o.ok&&o.text){HAVEADR=true;var t=String(o.text),k=t.lastIndexOf(', ');if(k>0){set('adr',t.substring(0,k));set('adr2',t.substring(k+2));}else{set('adr',t);set('adr2','');}}};x.send(null);}catch(e){}
}
function phone(o){
  if(!o)return;
  if(o.battery!==undefined&&o.battery>=0){var f=$('bf');
    if(f){f.style.height=Math.round(Math.max(0,Math.min(100,o.battery))*0.26)+'px';f.style.background=o.battery>30?'#37d67a':(o.battery>10?'#f5c542':'#ff5c5c');}
    set('bp',o.battery+'%');}
  var lv=(o.signal===undefined||o.signal<0)?0:o.signal;
  for(var i=1;i<=4;i++){var b=$('s'+i);if(b)b.className=(i<=lv)?'sg on':'sg';}
}
function badge(n){var b=$('bdg');if(!b)return;if(n>0){b.innerHTML=n>99?'99+':n;b.style.display='block';}else b.style.display='none';}
var NV='';
function nt(){
  if(skipNet()||!gate('nt',6000))return;
  var x;try{x=mkXHR();}catch(z){return;}if(!x)return;
  try{x.open('GET',B+'/api/notifications?t='+(new Date()).getTime()+(NV!==''?'&v='+NV:''),true);try{x.timeout=3000;}catch(z){}
    x.onreadystatechange=function(){if(x.readyState!=4)return;BZ.nt=0;x.onreadystatechange=nop;
      if(x.status!=200){NV='';netFail();return;}netOk();
      var o;try{o=pj(x.responseText);}catch(q){return;}
      if(o.same){phone(o);return;}
      phone(o);N=o.items||[];if(N.length>20)N=N.slice(0,20);badge(N.length);if(o.v!==undefined)NV=o.v;};
    x.send(null);}catch(z){netFail();}
}
var NO=0,NMODE=0,DY=null,DRG=0;
function nMove(d){NO+=d;openN(1);}
function bScroll(d){var b=$('nbody');if(b)b.scrollTop+=d;}
function openN(keep){
  NMODE=0;if(!keep)NO=0;
  var tot=N.length,per=5,e,i,h='<div class="hd">Notificari ('+tot+')</div>';
  if(NO>tot-per)NO=tot-per;if(NO<0)NO=0;
  e=NO+per;if(e>tot)e=tot;
  for(i=NO;i<e;i++){var it=N[i],col=safeCol(it.color),ap=it.app||'?';
    h+='<div class="nr" style="top:'+(40+(i-NO)*56)+'px" onclick="showN('+i+')"><div class="ni" style="background:'+col+'">'+esc(ap.charAt(0).toUpperCase())+icoImg(it)+'</div>'
      +'<div class="na">'+esc(ap.toUpperCase())+'</div><div class="nm">'+esc(it.time||'')+'</div>'
      +'<div class="nt">'+(it.title?'<b>'+esc(it.title)+'</b>  ':'')+esc(it.text||'')+'</div></div>';}
  if(!tot)h+='<div style="position:absolute;left:0;right:0;top:140px;text-align:center;font-size:24px;color:#7fbbe8">Nicio notificare</div>';
  h+='<div class="g" style="left:240px;top:316px;width:180px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff" onclick="closeN()">INCHIDE</div>';
  if(tot>per){
    h+='<div class="g" style="left:20px;top:316px;width:90px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff;opacity:'+(NO>0?1:0.35)+'" onclick="nMove(-3)">&#9650;</div>';
    h+='<div class="g" style="left:548px;top:316px;width:90px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff;opacity:'+(NO<tot-per?1:0.35)+'" onclick="nMove(3)">&#9660;</div>';
    h+='<div style="position:absolute;left:440px;top:316px;width:100px;height:40px;line-height:40px;text-align:center;font-size:18px;color:#7fbbe8">'+(NO+1)+'-'+e+' / '+tot+'</div>';}
  $('ovp').innerHTML=h;$('ovl').style.display='block';
}
function showN(i){
  if(DRG)return;
  var it=N[i];if(!it)return;NMODE=1;var col=safeCol(it.color),ap=it.app||'?';
  var body=String(it.lines||it.text||'');
  var h='<div class="hd" style="background:'+col+'">'+esc(ap)+(it.time?'&nbsp;&nbsp;&nbsp;<span style="font-size:17px">'+esc(it.time)+'</span>':'')+'</div>'
   +'<div class="ni" style="left:16px;top:56px;width:48px;height:48px;line-height:48px;font-size:26px;background:'+col+'">'+esc(ap.charAt(0).toUpperCase())+icoImg(it)+'</div>'
   +'<div style="position:absolute;left:80px;right:16px;top:54px;font-size:27px;line-height:34px;font-weight:bold;color:#0abbef;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">'+esc(it.title||ap)+'</div>'
   +'<div id="nbody" style="position:absolute;left:16px;right:16px;top:116px;height:188px;overflow:hidden;font-size:22px;line-height:28px;color:#f0f4f2">'+(body?esc(body).split(String.fromCharCode(10)).join('<br>'):'(fara continut)')+'</div>'
   +'<div class="g" style="left:110px;top:316px;width:200px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff" onclick="openN(1)">INAPOI</div>'
   +'<div class="g" style="left:20px;top:316px;width:70px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff" onclick="bScroll(-84)">&#9650;</div>'
   +'<div class="g" style="left:568px;top:316px;width:70px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff" onclick="bScroll(84)">&#9660;</div>'
   +'<div class="g" style="left:350px;top:316px;width:200px;height:40px;line-height:40px;text-align:center;font-size:22px;color:#fff" onclick="closeN()">INCHIDE</div>';
  $('ovp').innerHTML=h;$('ovl').style.display='block';
}
function closeN(){$('ovl').style.display='none';}
function dgY(e){try{if(e.touches&&e.touches.length)return e.touches[0].clientY;}catch(z){}return e.clientY;}
function dgStart(e){DY=dgY(e);DRG=0;}
function dgMove(e){
  if(DY===null)return;var y=dgY(e),dy=y-DY;
  if(NMODE){var b=$('nbody');if(b&&(dy>3||dy<-3)){b.scrollTop-=dy;DY=y;DRG=1;}}
  else if(dy>=40||dy<=-40){nMove(dy<0?1:-1);DY=y;DRG=1;}
}
function dgEnd(){DY=null;if(DRG)setTimeout(function(){DRG=0;},120);}
(function(){var o=$('ovp');if(!o)return;
  o.onmousedown=dgStart;o.onmousemove=dgMove;o.onmouseup=dgEnd;o.onmouseout=function(e){};
  o.ontouchstart=dgStart;o.ontouchmove=function(e){dgMove(e);try{e.preventDefault();}catch(z){}};o.ontouchend=dgEnd;})();
var MSGU=0;
function toast(t){MSGU=(new Date()).getTime()+8000;set('adr',t);set('adr2','');}
function report(msg){try{var x=mkXHR();x.open('GET',B+'/api/report?msg='+encodeURIComponent(msg),true);x.send(null);}catch(e){}}
var lastPosRep='';
function reportPos(){
  try{
    if(!window.GetCurrentPosition)return;
    var p=ob('GetCurrentPosition');if(!p)return;
    function v(k){try{return (typeof p[k]==='function')?p[k]():p[k];}catch(e){return 'ERR';}}
    var s='pos Street='+v('Street')+' Town='+v('Town')+' Country='+v('Country')+' Alt='+v('Altitude')+' Lat='+v('Latitude')+' Lon='+v('Longitude');
    try{if(window.GetCar)s+=' fuel='+GetCar().FuelType();}catch(e){}
    if(s===lastPosRep)return;
    lastPosRep=s;report(s);
  }catch(e){}
}
var LASTNM='';
function nmea(){
  if(skipNet()||!gate('nm',6000))return;
  var x;try{x=mkXHR();}catch(e){return;}if(!x)return;
  try{
    x.open('GET',B+'/api/nmea?t='+(new Date()).getTime(),true);try{x.timeout=4000;}catch(e){}
    x.onreadystatechange=function(){
      if(x.readyState!=4)return;BZ.nm=0;x.onreadystatechange=nop;if(x.status!=200)return;
      LASTNM=x.responseText;var o;try{o=pj(x.responseText);}catch(e){return;}
      if(!o||!o.fix)return;
      if((C.al===undefined||C.al==='--')&&o.alt!==null&&o.alt!==undefined&&!isNaN(parseFloat(o.alt)))set('al',Math.round(parseFloat(o.alt)));
      if(!HAVEADR&&(!C.adr||C.adr==='--'||C.adr==='fara pozitie GPS')&&o.lat!==undefined&&o.lon!==undefined){
        set('adr',parseFloat(o.lat).toFixed(4)+', '+parseFloat(o.lon).toFixed(4));place(o.lat,o.lon);}
    };
    x.send(null);
  }catch(e){}
}
function phoneStatus(){
  if(skipNet()||!gate('st',6000))return;
  var x;try{x=mkXHR();}catch(z){return;}if(!x)return;
  try{
    x.open('GET',B+'/api/status?t='+(new Date()).getTime(),true);try{x.timeout=3000;}catch(z){}
    x.onreadystatechange=function(){
      if(x.readyState!=4)return;BZ.st=0;x.onreadystatechange=nop;
      if(x.status!=200){netFail();return;}
      netOk();var o;try{o=pj(x.responseText);}catch(q){return;}phone(o);
    };
    x.send(null);
  }catch(z){}
}
function commands(){
  if(skipNet()||!gate('cm',6000))return;
  var x;try{x=mkXHR();}catch(z){return;}if(!x)return;
  try{
    x.open('GET',B+'/api/commands?t='+(new Date()).getTime(),true);try{x.timeout=3000;}catch(z){}
    x.onreadystatechange=function(){
      if(x.readyState!=4)return;BZ.cm=0;x.onreadystatechange=nop;if(x.status!=200)return;
      var a;try{a=pj(x.responseText);}catch(q){return;}
      if(!a||!a.length)return;
      for(var i=0;i<a.length;i++){
        var c=a[i];
        /* confirmam inainte de apel: daca apelul blocheaza sau pica, comanda nu se relanseaza la infinit */
        try{var k=mkXHR();k.open('GET',B+'/api/ack?id='+encodeURIComponent(c.id),true);k.send(null);}catch(z){}
        try{
          var jb=window.JavascriptBinding;
          if(!jb){toast('Navigare: JavascriptBinding lipseste');report('nav '+c.id+' no JavascriptBinding; ua='+navigator.userAgent);continue;}
          if(!jb.LaunchGuidance){var names=[];for(var kk in jb){names.push(kk);}toast('Navigare: LaunchGuidance lipseste');report('nav '+c.id+' no LaunchGuidance; members='+names.join(','));continue;}
          var la=parseFloat(c.lat),lo=parseFloat(c.lng);
          if(isNaN(la)||isNaN(lo)){toast('Navigare: coordonate invalide');report('nav '+c.id+' bad coords '+c.lat+','+c.lng);continue;}
          toast('Navigare: trimit '+la+', '+lo);
          report('nav '+c.id+' call lon='+lo+' lat='+la+' type='+(typeof jb.LaunchGuidance));
          var rv=jb.LaunchGuidance(lo,la);
          toast('Navigare: cerere trimisa'+(c.label?' catre '+c.label:'')+(rv===undefined?'':' ('+rv+')'));
          report('nav '+c.id+' done ret='+rv);
        }catch(z){toast('Navigare: eroare '+z);report('nav '+c.id+' err '+z);}
      }
    };
    x.send(null);
  }catch(z){}
}
var UPDONE=false;
function checkUpdate(){
  if(UPDONE||location.protocol!=='file:')return;
  var x;try{x=mkXHR();}catch(e){return;}if(!x)return;
  try{
    x.open('GET',B+'/api/pageinfo?p=unit&t='+(new Date()).getTime(),true);try{x.timeout=2000;}catch(e){}
    x.onreadystatechange=function(){
      if(x.readyState!=4||x.status!=200)return;
      var o;try{o=pj(x.responseText);}catch(e){return;}
      if(o&&o.build&&o.build>PB&&o.serve){
        UPDONE=true;
        var u=B+(o.url||'/unit.html')+(WIDE?'?wide=1':'');
        var y;try{y=mkXHR();}catch(e){UPDONE=false;return;}if(!y){UPDONE=false;return;}
        try{
          y.open('GET',u+(WIDE?'&':'?')+'t='+(new Date()).getTime(),true);try{y.timeout=5000;}catch(e){}
          y.onreadystatechange=function(){
            if(y.readyState!=4)return;
            var t=y.responseText||'';
            if(y.status==200&&t.length>5000&&t.indexOf('checkUpdate')>=0){try{location.replace(u);}catch(e){UPDONE=false;}}
            else UPDONE=false;
          };
          y.send(null);
        }catch(e){UPDONE=false;}
      }
    };
    x.send(null);
  }catch(e){}
}
function fitPage(){
  var w=$('w');if(!w)return;
  w.style.left=LEFTP+'px';w.style.top=TOPP+'px';
}
try{if(location.protocol!=='file:'){var vx=mkXHR();vx.open('GET',B+'/api/viewport?w='+window.innerWidth+'&h='+window.innerHeight+'&sw='+(screen.width||0)+'&sh='+(screen.height||0)+'&ua='+encodeURIComponent(navigator.userAgent||''),true);vx.send(null);}}catch(e){}
try{fitPage();setTimeout(fitPage,150);setTimeout(fitPage,700);setTimeout(fitPage,2200);window.scrollTo(0,0);window.onresize=fitPage;}catch(e){}
setOff(true);carFast();carSlow();nt();phoneStatus();
setTimeout(reportPos,4000);
setTimeout(function(){if(!gotApi)setOff(true);},6000);
var tk=0;
setInterval(function(){
  tk++;
  carFast();
  if(tk%5===0)carSlow();
  if(tk%15===0)nt();
  if(tk%20===3)phoneStatus();
  if(tk%30===2)nmea();
  if(tk%30===4)reportPos();
  if(tk%15===6)commands();
  if(tk%30===0)checkUpdate();
},1000);
