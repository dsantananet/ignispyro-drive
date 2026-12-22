"""Browser integration for community reports. Uses only localhost and mock alerts."""
from datetime import datetime, timedelta, timezone
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
from threading import Thread
from urllib.parse import urlparse, parse_qs
import functools, json, os, re, uuid
from playwright.sync_api import sync_playwright, expect
root=Path(__file__).resolve().parents[1]
state={"gets":[],"posts":[],"deletes":[],"routes":[],"status":201,"get_status":200,"expires_soon":False}
def date(delta=0):
 return (datetime.now(timezone.utc)+timedelta(seconds=delta)).isoformat()
def report(kind,lon,lat,expires=3600):
 return {"id":str(uuid.uuid4()),"type":kind,"lon":lon,"lat":lat,"status":"unconfirmed","createdAt":date(-1),"expiresAt":date(expires)}
class Server(SimpleHTTPRequestHandler):
 def emit(self,status,body=None):
  data=json.dumps(body).encode() if body is not None else b''
  self.send_response(status);self.send_header("Content-Type","application/json");self.send_header("Content-Length",str(len(data)));self.send_header("Cache-Control","no-store")
  self.end_headers();self.wfile.write(data)
 def read(self): return json.loads(self.rfile.read(int(self.headers['content-length'])))
 def do_GET(self):
  if self.path.startswith('/api/community/reports?'):
   query=parse_qs(urlparse(self.path).query);state['gets'].append(query)
   if state['get_status']!=200:return self.emit(state['get_status'],{"error":"unavailable"})
   w,s,e,n=map(float,query['bbox'][0].split(','));lon,lat=(w+e)/2,(s+n)/2
   expires=4 if state['expires_soon'] else 3600
   data=[report(state["kind"],lon,lat,expires),report("closure",lon,lat,-10)]
   return self.emit(200,{"reports":data,"truncated":False})
  if self.path.startswith('/api/traffic/'):return self.emit(503)
  return super().do_GET()
 def do_POST(self):
  if self.path=='/api/route':
   body=self.read();state['routes'].append(body);a,b=body['start'],body['end']
   return self.emit(200,{'code':'Ok','provider':'tomtom','liveTraffic':True,'routes':[{'distance':10000,'duration':900,'geometry':{'type':'LineString','coordinates':[a,b]},'legs':[{'steps':[{'maneuver':{'type':'depart','location':a},'distance':10000},{'maneuver':{'type':'arrive','location':b},'distance':0}]}]}]})
  assert self.path=='/api/community/reports',self.path
  body=self.read();state['posts'].append(body)
  assert sorted(body)==['consent','lat','lon','type'] and body['consent'] is True
  if state['status'] in (422,429,503):return self.emit(state['status'],{"error":"test"})
  item=report(body['type'],body['lon'],body['lat'])
  state['recent']=item
  if state['status']==200:return self.emit(200,{"report":item,"duplicate":True})
  return self.emit(201,{"report":item,"deleteToken":"mock-private-token"})
 def do_DELETE(self):
  assert self.path=='/api/community/reports'
  state['deletes'].append(self.read());return self.emit(204)
 def log_message(self,*_): pass

with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server, sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  kind,label=('shoulder_vehicle','Veículo na berma') if fallback else ('slow','Abrandamento')
  state.update(gets=[],posts=[],deletes=[],routes=[],status=201,get_status=200,expires_soon=False,kind=kind)
  context=browser.new_context(viewport={'width':390,'height':844},permissions=['geolocation'],geolocation={'latitude':39.82001,'longitude':-7.49001,'accuracy':7},service_workers='block')
  page=context.new_page()
  errors=[];page.on('pageerror',lambda error:errors.append(str(error)))
  page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  page.add_init_script('''window.gpsReads=0; const g=navigator.geolocation; const read=g.getCurrentPosition.bind(g); g.getCurrentPosition=(...args)=>{window.gpsReads++;read(...args)};''')
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda name:page.locator('#'+name)
  at('open-options').click()
  expect(at('community-open')).to_be_enabled(timeout=20000)
  assert not state['gets'] and not state['posts'] and page.evaluate('gpsReads')==0
  zoom=page.locator('.leaflet-control-zoom-in' if fallback else '.maplibregl-ctrl-zoom-in')
  for _ in range(6):
   zoom.click(); page.wait_for_timeout(330 if fallback else 355)
  at('show-community').check()
  expect(at('community-feed-status')).to_contain_text('1 alerta da comunidade')
  marker=page.get_by_role('button',name=label+' · Por confirmar')
  expect(marker).to_have_count(1)
  marker.click()
  popup=page.locator('.leaflet-popup-content' if fallback else '.maplibregl-popup-content')
  expect(popup).to_contain_text('Válido até')
  expect(page.get_by_role('button',name='Estrada cortada · Por confirmar')).to_have_count(0)
  at('show-community').uncheck();expect(marker).to_have_count(0)
  if not fallback:
   state['expires_soon']=True
   at('show-community').check();expect(marker).to_have_count(1)
   expect(marker).to_have_count(0,timeout=6500)
   state['expires_soon']=False
   expect(at('community-feed-status')).to_contain_text('Sem alertas da comunidade recentes')
   at('show-community').uncheck()
   state['get_status']=503
   at('show-community').check();expect(at('community-feed-status')).to_contain_text('indisponíveis')
   at('show-community').uncheck();state['get_status']=429
   at('show-community').check();expect(at('community-feed-status')).to_contain_text('Limite temporário')
   prior=len(state['gets'])
   at('show-community').uncheck();at('show-community').check();page.wait_for_timeout(700)
   assert len(state['gets'])==prior
   at('show-community').uncheck();state['get_status']=200
  at('community-open').click()
  expect(at('community-pick')).to_be_disabled();expect(at('community-gps')).to_be_disabled()
  at('community-stopped').check();at('community-type').select_option('closure')
  if fallback:at('community-center').click()
  else:
   at('community-pick').click()
   expect(at('drive-map')).to_have_class(re.compile('community-picking'))
   at('drive-map').click(position={'x':90,'y':115})
  expect(at('community-point')).to_contain_text('Ponto no mapa')
  assert page.evaluate('gpsReads')==0 and not state['posts']
  expect(at('community-send')).to_be_disabled()
  at('community-consent').check();at('community-send').click()
  expect(at('community-status')).to_contain_text('Alerta enviado · Por confirmar.')
  assert state['posts'][0]['type']=='closure' and abs(state['posts'][0]['lat'])<90
  assert not state['routes']
  assert not re.search('mock-private-token',page.content())
  assert page.evaluate('localStorage.length + sessionStorage.length')==0
  at('community-delete').click();expect(at('community-status')).to_have_text('Alerta retirado.')
  assert state['deletes']==[{'id':state['recent']['id'],'deleteToken':'mock-private-token'}]
  at('community-open').click();at('community-stopped').check()
  at('community-type').select_option(kind)
  at('community-gps').click();expect(at('community-point')).to_contain_text('GPS pontual')
  assert page.evaluate('gpsReads')==1 and len(state['posts'])==1
  at('community-consent').check();state['status']=429
  at('community-send').click();expect(at('community-status')).to_contain_text('Limite temporário')
  assert state['posts'][-1]=={'type':kind,'lon':-7.49001,'lat':39.82001,'consent':True}
  state['status']=503
  at('community-send').click();expect(at('community-status')).to_contain_text('Não foi possível confirmar')
  state['status']=200
  at('community-send').click();expect(at('community-status')).to_contain_text('Já existe um relato semelhante')
  expect(at('community-delete')).to_be_hidden()
  assert not state['routes']
  at('open-route').click()
  at('origin').fill('39.82001,-7.49001');at('destination').fill('39.8,-7.65')
  page.get_by_role('button',name='Calcular itinerário').click()
  expect(at('start-navigation')).to_be_visible(timeout=20000)
  at('community-open').click();at('community-stopped').check()
  at('start-navigation').click()
  expect(at('community-form')).to_be_hidden()
  expect(at('community-open')).to_be_disabled()
  at('stop-navigation').click()
  expect(at('community-open')).to_be_enabled()
  assert len(state['routes'])==1 and len(state['posts'])==4 and not errors, errors
  print('PASS', 'Leaflet fallback' if fallback else 'MapLibre', 'map markers/popups, consent, pin/GPS, expiry exclusion, duplicate, 429/503, withdrawal, navigation lock, no production requests')
  context.close()
 browser.close()
