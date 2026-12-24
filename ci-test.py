import json, time, subprocess, urllib.request, websocket
page=[p for p in json.load(urllib.request.urlopen('http://127.0.0.1:9222/json')) if p['type']=='page'][0]
ws=websocket.create_connection(page['webSocketDebuggerUrl'],suppress_origin=True,timeout=90)
n=0
def cdp(method,**params):
    global n; n+=1; me=n
    ws.send(json.dumps({'id':me,'method':method,'params':params}))
    while True:
        m=json.loads(ws.recv())
        if m.get('id')==me: return m.get('result',{})
def js(e): return cdp('Runtime.evaluate',expression=e,returnByValue=True,awaitPromise=True).get('result',{}).get('value')
def shot(name): open('results/%s.png'%name,'wb').write(subprocess.check_output(['adb','exec-out','screencap','-p']))
def sh(*a): subprocess.run(['adb','shell',*a],check=True)
print(js(open('ci-seed.js').read()))
def reload(soft):
    js("(()=>{const s=JSON.parse(localStorage.getItem('myaccounts.v2'));s.settings.softCards=%s;localStorage.setItem('myaccounts.v2',JSON.stringify(s))})()"%('true' if soft else 'false'))
    cdp('Page.reload'); time.sleep(12)
def run(tag,soft):
    reload(soft); shot(tag+'-0-home')
    js("document.querySelector('.ma-deck-card.is-front').click()"); time.sleep(5); shot(tag+'-1-section')
    print(tag,'cells',js("document.querySelectorAll('.ma-cell').length"),'bitmap decos',js("document.querySelectorAll('.ma-cell img.ma-deco-img').length"),'soft class',js("document.documentElement.classList.contains('ma-soft')"))
    js("window.__f=[];window.__go=1;(function t(p){requestAnimationFrame(function(n){if(p)__f.push(n-p);if(__go)t(n)})})()")
    for i in range(6): sh('input','swipe','540','1900','540','500','250'); time.sleep(.3)
    shot(tag+'-2-down')
    for i in range(3): sh('input','swipe','540','700','540','1800','250'); time.sleep(.3)
    shot(tag+'-3-up')
    print(tag,'frames',js("(()=>{__go=0;const a=__f.slice().sort((x,y)=>x-y);const q=p=>Math.round(a[Math.floor((a.length-1)*p)]);return JSON.stringify({n:a.length,median:q(.5),p90:q(.9),over50ms:a.filter(x=>x>50).length})})()"))
    before=js("document.querySelector('.ma-screen').scrollTop")
    js("document.querySelectorAll('.ma-cell')[12].click()"); time.sleep(4); shot(tag+'-4-record')
    sh('input','keyevent','4'); time.sleep(4); shot(tag+'-5-back')
    print(tag,'scroll before',before,'after back',js("document.querySelector('.ma-screen').scrollTop"))
    sh('input','keyevent','4'); time.sleep(4)
run('gpu',False)
run('soft',True)
