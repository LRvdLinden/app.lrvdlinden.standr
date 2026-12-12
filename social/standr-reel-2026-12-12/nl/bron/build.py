# Bouwt reel.built.html (1080x1080) en reel916.built.html (1080x1920) uit reel.html.
icons={
'⚡':'<svg width="36" height="36" viewBox="0 0 24 24"><path d="M13 2 4 14h7l-1 8 9-12h-7z" fill="#4E8A12"/></svg>',
'🔥':'<svg width="36" height="36" viewBox="0 0 24 24"><path d="M12 2c1 4 6 6 6 12a6 6 0 0 1-12 0c0-3 2-5 3-6 0 2 1 3 2 3 0-4-1-6 1-9z" fill="#A020B8"/></svg>',
'💧':'<svg width="36" height="36" viewBox="0 0 24 24"><path d="M12 2s7 8 7 13a7 7 0 0 1-14 0c0-5 7-13 7-13z" fill="#1F63D1"/></svg>',
'♨️':'<svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="#D2541E" stroke-width="2.4" stroke-linecap="round"><rect x="3" y="6" width="18" height="13" rx="3"/><path d="M8 9v7M12 9v7M16 9v7"/></svg>',
}
s=open('reel.html').read()
for k,v in icons.items(): s=s.replace(k,v)
s=s.replace('ICON','file:///home/claude/standr/App/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png')
open('reel.built.html','w').write(s)
extra='''
.scene{justify-content:center!important;padding:250px 0!important}
h1{font-size:108px}
.tiles{gap:30px;margin-top:80px;width:900px}
.tile{padding:40px 38px;border-radius:40px}
.tile .ic{width:76px;height:76px;border-radius:22px}.tile .ic svg{width:42px;height:42px}
.tile .n{font-size:36px;margin-top:22px}.tile .u{font-size:28px}.tile .c{font-size:62px;margin-top:16px}
.chart{margin-top:80px;width:920px;height:760px}.bars{top:130px;bottom:90px}
.months{font-size:28px}.legend{font-size:28px}.total{font-size:52px}
.card{width:900px;margin-top:80px!important;padding:44px 46px}.row{font-size:36px;padding:20px 0}.big{font-size:72px}
.hw{width:900px;margin-top:70px;padding:38px 42px 24px}.hwtop small{font-size:30px}.tag{font-size:26px}.hw b{font-size:140px}#spark{height:220px}
.live{width:900px;margin-top:36px}.lv{padding:36px 34px}.lv small{font-size:28px}.lv b{font-size:66px}.auto{font-size:26px}
.btns{flex-direction:column;align-items:center;gap:24px;margin-top:70px}.btn{font-size:36px;padding:28px 44px;border-radius:26px}
.url{font-size:40px;margin-top:40px}
#s6i{width:280px!important;height:280px!important;border-radius:64px!important}
.brand img{width:150px;height:150px;border-radius:34px}.brand b{font-size:120px}
'''
s2=s.replace('html,body{width:1080px;height:1080px;overflow:hidden}','html,body{width:1080px;height:1920px;overflow:hidden}').replace('</style>',extra+'</style>',1)
open('reel916.built.html','w').write(s2)
