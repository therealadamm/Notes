import subprocess,time,re,json,os,xml.etree.ElementTree as E
os.makedirs('shots',exist_ok=True)
def sh(*a): return subprocess.run(['adb',*a],capture_output=True,text=True).stdout
P='com.adam.catat'
def nodes():
    for _ in range(4):
        sh('shell','uiautomator','dump','/sdcard/u.xml'); x=sh('shell','cat','/sdcard/u.xml')
        try: return [(n.get('text') or n.get('content-desc'),[int(v) for v in re.findall(r'\d+',n.get('bounds'))]) for n in E.fromstring(x[x.index('<?xml'):]).iter('node')]
        except Exception: time.sleep(1)
    return []
def find(t,last=False):
    m=[b for s,b in nodes() if s==t] or [b for s,b in nodes() if s and s.startswith(t)]
    if not m: raise SystemExit(f'not on screen: {t} :: {[s for s,_ in nodes() if s]}')
    b=m[-1 if last else 0]; return (b[0]+b[2])//2,(b[1]+b[3])//2
def tap(t,**k): x,y=find(t,**k); sh('shell','input','tap',str(x),str(y)); time.sleep(1)
def swipe(t,dx,**k): x,y=find(t,**k); x0=540; sh('shell','input','swipe',str(x0),str(y),str(x0+dx),str(y),'250'); time.sleep(1)
def hold(t,dy,ms=900):
    x,y=find(t); s=lambda a,yy:sh('shell','input','motionevent',a,str(x),str(int(yy)))
    s('DOWN',y); time.sleep(.8)
    for i in range(1,13): s('MOVE',y+dy*i/12)
    shot('drag'); time.sleep(ms/1000-.9 if ms>900 else 0); s('UP',y+dy); time.sleep(1)
def undo(note=False): sh('shell','input','tap','950','2237' if note else '2047'); time.sleep(1)
def up(d=700): sh('shell','input','swipe','540',str(1500),'540',str(1500-d),'600'); time.sleep(1.5)
k=[0]
def shot(n):
    k[0]+=1; open(f'shots/{k[0]:02d}-{n}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def data(): time.sleep(1); return {(n['title'] or n['body'][:12] or n['items'][0]['text']):n for n in json.loads(sh('shell','run-as',P,'cat','files/notes.json'))['notes']}
def order(t): return [i['text'] for i in data()[t]['items'] if not i['done']]
def check(name,ok): print('PASS' if ok else 'FAIL',name,flush=True)
def back(): sh('shell','input','keyevent','4'); time.sleep(1)

before=json.load(open('demo.json'))['notes']
sh('push','demo.json','/data/local/tmp/demo.json')
sh('shell','run-as',P,'mkdir','-p','files'); sh('shell','run-as',P,'cp','/data/local/tmp/demo.json','files/notes.json')
sh('shell','am','start','-W','-n',P+'/.MainActivity'); time.sleep(6); shot('home')
tap('Tick Eggs'); check('tick on home',next(i for i in data()['Groceries']['items'] if i['text']=='Eggs')['done'])
tap('Notes'); shot('labels'); tap('Work'); shot('label'); tap('Work'); tap('All notes')
up(); swipe('Site visit prep',450,last=True); check('swipe pins',data()['Site visit prep']['pinned']); shot('pinned')
swipe('Ask why the board',-450); shot('undo'); undo(); check('undo',not data()['Ask why the board shows low power']['deleted']); swipe('Ask why the board',-450); check('swipe deletes, text kept',data()['Ask why the board shows low power'].get('deleted') and len(data()['Ask why the board shows low power']['body'])>50)
time.sleep(4); up(-3000); up(-3000); tap('Notes'); tap('Recently deleted'); shot('bin1'); tap('Restore'); tap('Back'); check('back from bin',not data()['Ask why the board shows low power']['deleted']); time.sleep(4); up(1000); up(300); shot('scrolled')
tap('Songs to learn'); shot('list')
hold('Good 4 u',330); check('drag '+str(order('Songs to learn')[:4]),order('Songs to learn')[:3]==['Vampire','Fast Car','Good 4 u'])
swipe('Creep',-450); undo(True); check('item undo',order('Songs to learn')[-1]=='Creep'); swipe('Creep',-450); check('item swiped away','Creep' not in order('Songs to learn')); time.sleep(4); tap('Add item'); sh('shell','input','text','Creep'); sh('shell','input','keyevent','66'); time.sleep(1); back(); check('item back',order('Songs to learn')[-1]=='Creep')
tap('Vampire'); sh('shell','input','text','%slive'); time.sleep(1); shot('edit'); check('edit '+order('Songs to learn')[0],order('Songs to learn')[0]=='Vampire live')
tap('Move down'); check('arrow',order('Songs to learn')[1]=='Vampire live')
sh('shell','input','keyevent','66'); time.sleep(1); check('enter ends edit','\n' not in order('Songs to learn')[1])
tap('Add item'); sh('shell','input','text','Drops'); sh('shell','input','keyevent','66'); time.sleep(1); check('add',order('Songs to learn')[-1]=='Drops')
back(); tap('More'); shot('more'); tap('Labels'); shot('labelpanel'); tap('Back')
tap('Search'); sh('shell','input','text','cable'); time.sleep(1); shot('search'); tap('Clear search'); back()
tap('New note'); sh('shell','input','text','Test%sidea'); time.sleep(1); shot('new'); tap('Back'); check('new note saved','Test idea' in data())
tap('New checklist'); tap('Back'); check('empty list not kept',len(data())==len(before)+1)
up(-1000); up(-1000); up(500); shot('before'); swipe('Test idea',-450); time.sleep(5); up(-1000); up(-1000); tap('Notes'); tap('Recently deleted'); shot('bin'); tap('Restore'); time.sleep(1); check('restore',not data()['Test idea']['deleted']); tap('Back')
for _ in range(6): sh('shell','input','swipe','540','1700','540','300','300')
time.sleep(1); shot('bottom'); tap('Long list'); hold('Thing number 3',1500,4000); o=order('Long list'); check(f'edge scroll, moved to {o.index("Thing number 3")}',o.index('Thing number 3')>15); shot('afterlong'); tap('Back')
sh('shell','am','force-stop',P); sh('shell','am','start','-W','-a','com.adam.catat.NEW_NOTE','-n',P+'/.MainActivity'); time.sleep(4); shot('tile'); back(); back()
d=data(); ids={n['id'] for n in d.values()}; check('every original note still there',all(n['id'] in ids for n in before)); check('no text lost',all(next(x for x in d.values() if x['id']==n['id'])['body']==n['body'] for n in before))
check('40 items intact',len(d['Long list']['items'])==40)
log=sh('logcat','-d'); check('no crash','FATAL EXCEPTION' not in log); open('shots/crash.log','w').write(log[log.find('FATAL EXCEPTION'):][:4000] if 'FATAL EXCEPTION' in log else '')
