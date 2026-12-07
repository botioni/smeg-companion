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
      if(o&&o.build&&o.build>PB){UPDONE=true;try{location.replace(B+(o.url||'/unit.html'));}catch(e){}}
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
