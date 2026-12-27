import json,re,subprocess,time,os
os.makedirs('shots',exist_ok=True); PKG='com.adam.catat'; F=f'/data/data/{PKG}/files/notes.json'
def adb(*a,**k): return subprocess.run(['adb',*a],capture_output=True,timeout=120,**k).stdout
def sh(c): return adb('shell',c).decode(errors='ignore')
def shot(n): time.sleep(1.5); open(f'shots/{n}.png','wb').write(adb('exec-out','screencap','-p')); print('shot',n,sh('dumpsys activity activities | grep -m1 topResumedActivity').strip()[-60:],flush=True)
def nodes():
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        if 'responding' in x: sh('settings put global hide_error_dialogs 1'); sh('am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS'); sh('input keyevent 4'); time.sleep(2); continue
        if '<node' in x: return re.findall(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        time.sleep(1)
    return []
def tap(t,k=0,part=False):
    time.sleep(.8); hits=[n for n in nodes() if t in n[:2] or (part and (t in n[0] or t in n[1]))]
    if len(hits)<=k: print('MISSING',t,[n[:2] for n in nodes() if n[0] or n[1]][:40],flush=True); return False
    _,_,a,b,c,d=hits[k]; sh(f'input tap {(int(a)+int(c))//2} {(int(b)+int(d))//2}'); time.sleep(1); return True
def seen(): return [n[0] or n[1] for n in nodes() if n[0] or n[1]]
def start(): sh(f'am start -W -n {PKG}/.MainActivity'); time.sleep(3)
def load(f):
    sh(f'am force-stop {PKG}'); adb('push',f,'/data/local/tmp/n.json'); own=sh(f'stat -c %U /data/data/{PKG}').strip()
    sh(f'mkdir -p /data/data/{PKG}/files; cp /data/local/tmp/n.json {F}; chown -R {own}:{own} /data/data/{PKG}/files; restorecon -R /data/data/{PKG}/files')
def data(): sh('sleep 1'); return {n['id']:n for n in json.loads(sh(f'cat {F}'))['notes'] if n.pop('deleted',0) is not 1}
def back(): sh('input keyevent 4'); time.sleep(1)
import traceback
try:
    adb('root'); time.sleep(4); adb('wait-for-device'); sh('settings put global hide_error_dialogs 1'); time.sleep(20)
    print(adb('install','-r','old.apk')); load('.github/tmp/notes.json'); start(); time.sleep(8); start(); shot('01-update-banner'); print('banner','New version ready' in seen(), sh('ping -c1 -W3 api.github.com')[-200:])
    print(adb('install','-r','new.apk')); load('.github/tmp/notes.json'); before=data(); start(); shot('02-home'); print(seen())
    print('untouched by opening', data()==before)
    sh('input swipe 540 1700 540 500 300'); shot('03-scrolled'); 
    tap('What school skipped about work'); shot('04-note'); back(); shot('05-back-keeps-scroll')
    sh('input swipe 540 700 540 2100 200'); sh('input swipe 540 700 540 2100 200')
    tap('Home'); shot('06-label'); print(seen())
    tap('Take a note'); time.sleep(1.5); sh('input text new%sidea%shere'); time.sleep(1); shot('07-new-in-label'); back(); 
    if 'Title' in seen(): back()
    d=data(); new=[n for i,n in d.items() if i not in before]; print('NEW',new); shot('08-label-after')
    print('others identical', all(d.get(i)==n for i,n in before.items()))
    tap('Search in Home'); sh('input text guitar'); shot('09-none'); tap('Search all notes'); tap('Clear search')
    tap('Search',part=True); sh('input text cable'); time.sleep(1); shot('10-search-keyboard'); back(); shot('11-search'); print(seen())
    tap('Clear search'); print('cleared',seen()[:12]); shot('11b-cleared'); start()
    pass
    print('home?',seen()[:4]); tap('Songs to learn')
    tap('Labels'); shot('12-labels'); tap('Ideas'); tap('Pin'); tap('Mark urgent'); shot('13-edited'); back(); shot('14-home-after')
    d2=data(); ch=[n for i,n in d2.items() if d.get(i)!=n]; print('CHANGED',ch)
    tap('Done: Pay the internet bill') or tap('Pay the internet bill'); shot('15-urgent')
    back() if 'Notes' not in seen() else None
    sh('input swipe 540 700 540 2100 200'); tap('Groceries'); tap('Add to home screen'); time.sleep(2); shot('16-widget-dialog'); print(seen())
    tap('Add to home screen'); time.sleep(3); sh('input keyevent 3'); time.sleep(2); shot('17-widget'); print(seen())
    tap('Add'); time.sleep(1.5); sh('input text honey'); sh('input keyevent 66'); shot('18-quick-add'); tap('Done'); shot('19-widget-after')
    start(); shot('20-home-on-widget')
    load('.github/tmp/big.json'); start(); shot('21-big'); sh('input swipe 540 1800 540 300 100'); shot('22-big-scrolled')
    load('.github/tmp/notes.json'); sh('settings put system font_scale 1.3'); start(); shot('23-big-font'); sh('settings put system font_scale 1.0')
    sh(f'pm clear {PKG}'); start(); shot('24-empty')
except Exception: traceback.print_exc()
log=adb('logcat','-d').decode(errors='ignore').splitlines()
for i,l in enumerate(log):
    if 'FATAL EXCEPTION' in l: print('CRASH'); print('\n'.join(log[i:i+14]))
print('END')
