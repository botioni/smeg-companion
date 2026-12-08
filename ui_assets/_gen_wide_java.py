import re
src=open('_gen_layout_preview.py',encoding='utf-8').read()
m=re.search(r"R=\[(.*?)\]\nfor a,b",src,re.S)
R=eval('['+m.group(1)+']')
R=[r for r in R if r[0]!=r[1] and not r[0].startswith('var LEFTP')]
BS=chr(92)
def j(s): return '"'+s.replace(BS,BS+BS).replace('"',BS+'"')+'"'
body=',\n        '.join('{%s, %s}'%(j(a),j(b)) for a,b in R)
T='''package PKG;

/** Layout lat al paginii unit (panoul incepe la x=8, ocupa si zona butonului din stanga). */
final class WideLayout {
    private WideLayout() { }

    private static final String[][] R = {
        BODY
    };

    static String apply(String html) {
        for (String[] r : R) html = html.replace(r[0], r[1]);
        return html.replaceAll("var LEFTP=BSd+;", "var LEFTP=8;");
    }
}
'''.replace('BS',BS+BS)
for pkg,path in (('ro.smegprobe','smeg_probe/app/src/main/java/ro/smegprobe'),('ro.smegbridge','smeg_probe/bridge/src/main/java/ro/smegbridge')):
    open('../'+path+'/WideLayout.java','w',encoding='utf-8').write(T.replace('PKG',pkg).replace('BODY',body))
print(len(R))
