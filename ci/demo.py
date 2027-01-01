import json,time,sys
now=int(time.time()*1000);D=86400000;uid=[10**6]
def it(s):
    uid[0]+=1;return dict(id=uid[0],text=s.lstrip('!~'),done=s[0]=='~',urgent=s[0]=='!')
def n(i,kind,title,labels,ago,body='',items=(),pinned=False):
    return dict(id=now-40*D-i*1000,kind=kind,title=title,body=body,updated=int(now-ago),items=[it(x) for x in items],color=0,labels=labels,pinned=pinned)
H=3600000
notes=[
 n(1,'LIST','Groceries',['Home'],2*D,items=['Eggs','Oats','Peanut butter','Bananas','Milk','~Rice'],pinned=True),
 n(2,'TEXT','Ask why the board shows low power',['Work'],1000,'Maybe the cable is bent near the tray, or the connector needs a clean. Check the reading again after lunch before asking anyone.'),
 n(3,'LIST','Site visit prep',['Work'],2000,items=['!Print the port list','Bring console cable','Charge the laptop','Safety boots','Confirm the pass']),
 n(4,'LIST','Songs to learn',['Guitar'],2*D,items=['Good 4 u','Vampire','Fast Car','Wonderwall','Yellow','Blackbird','Creep','~Zombie']),
 n(5,'TEXT','Parcel tracker',['Apps','Ideas'],3*D,'Paste a tracking number and a widget shows where the parcel is. No account, no list of old parcels.'),
 n(6,'TEXT','Weekend trip',['Home'],4*D,'Leave by 8am. Lunch at the night market street, then the beach before it gets crowded.'),
 n(7,'LIST','House jobs',['Home'],11*D,items=['!Pay the internet bill','Cable tray for desk','New shower head, the wide one that fits the old pipe and does not leak when it is turned off','~Fix the door']),
 n(8,'TEXT','Post about train delays',['Blog'],14*D,'People only care if it is their train. Start with the morning I waited forty minutes, then explain the alert.'),
 n(9,'TEXT','',[],15*D,'Coffee place near the office with the good window seats, second floor.'),
 n(10,'LIST','',[],16*D,items=['Passport photo','New charger']),
 n(11,'LIST','Long list',[],45*D,items=[f'Thing number {k}' for k in range(1,41)]),
]
json.dump(dict(version=1,notes=notes,deleted=[],dirty=[]),open(sys.argv[1],'w'))
