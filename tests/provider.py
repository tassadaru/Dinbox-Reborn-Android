"""A small simulated provider for tests in an emulator; see docs/BUILD.md. provider.py <folder with hd/ and sd/>"""
import http.server,time,os,json,sys,urllib.parse as U,datetime
T0=time.time(); B='http://127.0.0.1:8099'; D=sys.argv[1].rstrip('/')+'/'; ctl={'until':0,'empty':0,'allsd':0,'film404':0}; favs=set([8,30]); n=[0]
FILMS='Filme și seriale'
CH=[(7,'Antena 1','sd'),(8,'Antena 1 HD','hd'),(20,'Digi Sport 1 HD','hd'),(30,'Pro TV HD','hd'),(86,'AMC','sd'),(95,'Digi 4K','hd'),(117,'DW HD ENG','hd'),(300,'HBO HD','hd')]
CAT={5:[20],6:[300],7:[7,8,30]}
def chan(c):
    now=int(time.time()); return dict(id=c[0],name=c[1],icon='/i/%d.png'%c[0],category_id=1,url=B+'/tvmiddleware/api/channel/url/?cid=%d'%c[0],has_record=0,is_favorited=int(c[0] in favs),is_parent_control=0,has_subscription=1,show_in_all=1,program_id=1,program_name='Program '+c[1],program_begin_time=now-600,program_end_time=now+3000,program_genres=[],next_program_id=2,next_program_name='Urmeaza',next_program_begin_time=now+3000,next_program_end_time=now+6000,next_program_genres=[],program_category_id=1)
class S(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(s,f,*a): print(time.strftime('%H:%M:%S'),f%a,flush=True)
    def out(s,c,b,t='application/json'):
        if isinstance(b,(dict,list)): b=json.dumps(b).encode()
        s.send_response(c); s.send_header('Content-Type',t); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_POST(s): s.rfile.read(int(s.headers.get('Content-Length') or 0)); s.out(200,{'error':0})
    def do_GET(s):
        p=U.urlparse(s.path); q=dict(U.parse_qsl(p.query,keep_blank_values=True)); a=p.path; ref=time.time()<ctl['until']
        if a=='/ctl':
            for k,v in q.items():
                if k=='refuse': ctl['until']=time.time()+float(v)
                elif k=='fav': favs.clear(); favs.update(int(x) for x in v.split(',') if x)
                else: ctl[k]=int(v)
            return s.out(200,{'ctl':ctl,'favs':sorted(favs)})
        if '/tvmiddleware/api/' in a:
            e=a.split('/tvmiddleware/api/')[1].strip('/')
            if e=='login': return s.out(200,dict(error=0,authkey='testkey',status='ACTIVE',parent_code='0000',activation_days_left=99,firstname='Test',lastname='',ip_address='127.0.0.1',currency='eur',account_id=1))
            if e=='program/category/list': return s.out(200,dict(error=0,categories=[dict(id=5,name='Sport',icon_type='sport',icon=''),dict(id=6,name=FILMS,icon_type='',icon=''),dict(id=7,name='Generale',icon_type='',icon='')]))
            if e=='program/category/channel/list':
                c=q.get('category_id',''); return s.out(200,dict(error=0,programs=[chan(x) for x in CH if not c or x[0] in CAT.get(int(c),[])]))
            if e=='settings/save':
                if 'favorite_channel' in q: favs.add(int(q['favorite_channel']))
                if 'unfavorite_channel' in q: favs.discard(int(q['unfavorite_channel']))
                return s.out(200,{'error':0})
            if e=='channel/url': c=next(x for x in CH if x[0]==int(q['cid'])); n[0]+=1; return s.out(200,dict(error=0,uri='%s/%s%d/video.m3u8?st=%d'%(B,c[2],c[0],n[0])))
            if e=='program/list': now=int(time.time())//1800*1800; return s.out(200,dict(error=0,programs=[dict(id=i,name='Emisiunea %d'%i,begin_time=now+i*1800,end_time=now+i*1800+1800,genres=[]) for i in range(6)]))
            if e=='account/status': return s.out(200,dict(error=0,status='ACTIVE',status_reason=''))
            return s.out(200,dict(error=0,settings=[],clients=[],genres=[],videos=[],ads=[],documents=[],providers=[],applications=[],channels=[],programs=[]))
        if a.endswith('.m3u8'):
            k=a.split('/')[1][:2]
            if k=='hd' and ref or (ctl['allsd'] and k=='sd'): return s.out(402,b'pay','text/plain')
            if a.endswith('/video.m3u8'): return s.out(200,('#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=%d,CODECS="avc1.42c01e,mp4a.40.2",RESOLUTION=%s\nmono.m3u8?%s\n'%((900000,'640x360',p.query) if k=='hd' else (400000,'320x180',p.query))).encode(),'application/vnd.apple.mpegurl')
            if ctl['empty']: return s.out(200,b'#EXTM3U\n','application/vnd.apple.mpegurl')
            m=int((time.time()-T0)/6)+4; o='#EXTM3U\n#EXT-X-TARGETDURATION:7\n#EXT-X-VERSION:3\n#EXT-X-MEDIA-SEQUENCE:%d\n'%(m+(1000 if k=='hd' else 5000)-4)
            for i in range(m-4,m): o+='#EXT-X-PROGRAM-DATE-TIME:%sZ\n#EXTINF:6.000,\nseg-%d.ts\n'%(datetime.datetime.fromtimestamp(T0-24+i*6,datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%S.%f')[:-3],i)
            return s.out(200,o.encode(),'application/vnd.apple.mpegurl')
        if '/seg-' in a:
            i=int(a.split('seg-')[1][:-3]); k=a.split('/')[1][:2]; m=int((time.time()-T0)/6)+4
            if i<m-5: return s.out(404,b'','text/plain')
            return s.out(200,open(D+k+'/p%03d.ts'%(i%250),'rb').read(),'video/mp2t')
        s.out(404,b'','text/plain')
http.server.ThreadingHTTPServer(('127.0.0.1',8099),S).serve_forever()
