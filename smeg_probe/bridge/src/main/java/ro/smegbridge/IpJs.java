package ro.smegbridge;

/** Conținutul ip.js: IP-ul curent (din config/PAN) + shim JSONP pentru QtWebKit vechi. */
final class IpJs {
    private static final String SHIM = "var B2='http://IP:8080';(function(){if(window.__smegJsonp)return;window.__smegJsonp=1;function X(){this.readyState=0;this.status=0;this.responseText='';this.timeout=3000;this._d=0;this._u='';}X.prototype.open=function(m,u){this._m=m;this._u=u;this.readyState=1;};X.prototype.setRequestHeader=function(){};X.prototype.getResponseHeader=function(){return null;};X.prototype.getAllResponseHeaders=function(){return '';};X.prototype.abort=function(){this._d=1;};X.prototype.send=function(){var s=this,u=this._u||'';if(!u){s._d=1;return;}if(u.indexOf('B=')===0)u=B+u.substring(2);else if(u.indexOf('http')!==0)u=B+u;var n='__c'+(++window.__k||(window.__k=1));s._fn=n;var done=function(ok,txt){if(s._d)return;s._d=1;s.readyState=4;s.status=ok?200:0;s.responseText=ok?txt:'';if(typeof s.onreadystatechange==='function'){try{s.onreadystatechange();}catch(e){}}if(ok&&typeof s.onload==='function'){try{s.onload();}catch(e){}}if(!ok&&typeof s.onerror==='function'){try{s.onerror();}catch(e){}}};window[n]=function(t){done(1,t);};var el=document.createElement('script');el.type='text/javascript';el.src=u+(u.indexOf('?')>=0?'&':'?')+'cb='+n;el.onerror=function(){done(0,'');};(document.getElementsByTagName('head')[0]||document.documentElement).appendChild(el);setTimeout(function(){if(!s._d)done(0,'');},s.timeout||3000);setTimeout(function(){try{delete window[n];}catch(e){window[n]=undefined;}},9000);};window.XMLHttpRequest=X;})();";
    private IpJs() { }
    static String content(String ip) {
        return "var B2='http://" + ip + ":8080';" + SHIM.substring(SHIM.indexOf(";(function()") + 1);
    }
}
