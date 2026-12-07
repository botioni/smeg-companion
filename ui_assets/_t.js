function pj(t){t=String(t);if(/^[\],:{}\s]*$/.test(t.replace(/\\(?:["\\\/bfnrt]|u[0-9a-fA-F]{4})/g,'@').replace(/"[^"\\\n\r]*"|true|false|null|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?/g,']').replace(/(?:^|:|,)(?:\s*\[)+/g,'')))return (new Function('return ('+t+')'))();throw 1;}

console.log(JSON.stringify(pj('{"a":[1,2,{"b":"x n"}],"c":true,"d":-1.5e2}')));
try{pj('{"a":(function(){globalThis.PWN=1})()}');console.log('EXEC!');}catch(e){console.log('rejected',typeof globalThis.PWN);}
try{pj('{"a":1};globalThis.PWN=2;({');console.log('EXEC2!');}catch(e){console.log('rejected2',typeof globalThis.PWN);}
var B='def';
function ok(u){B='def';var qm=['x',u];var qu=decodeURIComponent(qm[1]);if(/^http:\/\/(10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.\d+\.\d+|127\.0\.0\.1|localhost)(:\d+)?$/.test(qu))B=qu;return B;}
console.log(ok('http://100.66.4.51:8080'),ok('http://evil.com:8080'),ok('http://10.1.2.3:8080'),ok('http://127.0.0.1:8010'));
