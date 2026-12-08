import sys
sys.argv=['x','http://127.0.0.1:8091/unit.html','ui_assets/_scr_list.png','53']
exec(open('ui_assets/unit_qt_test.py',encoding='utf-8').read().split('with sync_playwright()')[0])
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={'width':800,'height':480})
    def h(route):
        r=route.fetch(); ct=r.headers.get('content-type','')
        route.fulfill(response=r,body=old_webkit(r.text())) if 'text/html' in ct else route.fulfill(response=r)
    pg.route('**/*',h); pg.goto(URL); pg.wait_for_timeout(2000)
    pg.evaluate("""N=[];for(var i=0;i<9;i++)N.push({app:'App'+i,color:'#2aabee',title:'Titlu '+i,time:'12:0'+i,text:'Mesaj numarul '+i,lines:'L1,L2,L3,L4,L5,L6,L7,L8,L9,L10,L11,L12'.split(',').join(String.fromCharCode(10))});badge(9);openN();""")
    pg.screenshot(path='ui_assets/_scr_list.png')
    # buton jos
    pg.evaluate("nMove(3)"); print('NO dupa jos:',pg.evaluate("NO"))
    # tragere: mousedown/move/up pe ovp
    pg.mouse.move(400,250); pg.mouse.down(); pg.mouse.move(400,190,steps=6); pg.mouse.up()
    print('NO dupa tragere in sus:',pg.evaluate("NO"))
    pg.screenshot(path='ui_assets/_scr_list2.png')
    pg.evaluate("DRG=0;showN(2)"); 
    pg.evaluate("bScroll(84)"); print('scrollTop corp:',pg.evaluate("$('nbody').scrollTop"))
    pg.screenshot(path='ui_assets/_scr_body.png'); b.close()
