"""Actual PWA entry with synthetic session and cloud favorites; never contacts Google."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
state={'signedIn':True}
fixture=[{'slot':0,'name':'Biblioteca exemplo','lat':38.71,'lon':-9.14},{'slot':1,'name':'Centro exemplo','lat':38.73,'lon':-9.16}]
class Server(SimpleHTTPRequestHandler):
 def json(self,status,body):
  self.send_response(status);self.send_header('Content-Type','application/json');self.end_headers();self.wfile.write(json.dumps(body).encode())
 def do_GET(self):
  if self.path=='/api/auth/google/config':return self.json(200,{'enabled':True})
  if self.path=='/api/auth/google/status':return self.json(200,{'csrfToken':'synthetic'}) if state['signedIn'] else self.json(401,{})
  if self.path=='/api/favorites':return self.json(200,{'revision':1,'slots':fixture}) if state['signedIn'] else self.json(401,{})
  if self.path.startswith('/api/'):return self.json(503,{})
  super().do_GET()
 def do_POST(self):
  if self.path=='/api/auth/google/logout':state['signedIn']=False;return self.json(200,{'signedOut':True})
  self.send_error(404)
 def log_message(self,*_):pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  state['signedIn']=True
  page=b.new_page(viewport={'width':390 if fallback else 1280,'height':845},service_workers='block')
  page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  calls=[]; errors=[]
  page.on('request',lambda r:calls.append((r.method,r.url)))
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.add_init_script("""if(!localStorage.getItem('ignis-drive-local-fixture-initialized')){localStorage.setItem('ignis-drive-favourites-v1',JSON.stringify({home:{name:'Casa teste existente',point:[-8,39]},place1:{name:'Outro local',point:[-8.1,39.1]}}));localStorage.setItem('ignis-drive-local-fixture-initialized','yes');}""")
  page.goto(base+'/',wait_until='domcontentloaded')
  cloud=page.get_by_role('button',name='Favorito da conta: Biblioteca exemplo')
  expect(cloud).to_be_visible(timeout=20000)
  expect(page.get_by_role('button',name='Favorito: Casa teste existente')).to_be_visible()
  expect(page.get_by_role('button',name='Favorito da conta: Centro exemplo')).to_be_visible()
  page.locator('#hybrid').click()
  expect(cloud).to_be_visible(timeout=12000)
  account=page.get_by_role('button',name='Conta (sessão iniciada)')
  account.click()
  page.get_by_role('button',name='Comparar favoritos locais e na nuvem').click()
  page.get_by_label('Guardar neste dispositivo: Casa').click()
  page.get_by_role('checkbox',name='Confirmo guardar a cópia neste navegador.').check()
  page.get_by_role('button',name='Substituir favorito neste dispositivo').click()
  assert page.evaluate("JSON.parse(localStorage.getItem('ignis-drive-favourites-v1')).home.name")=='Casa teste existente'
  page.get_by_label('Confirmo substituir apenas o favorito local «Casa teste existente».').check()
  page.get_by_role('button',name='Substituir favorito neste dispositivo').click()
  expect(page.get_by_text('Favorito guardado neste dispositivo. A nuvem não foi alterada.')).to_be_visible()
  assert page.evaluate("JSON.parse(localStorage.getItem('ignis-drive-favourites-v1')).place1.name")=='Outro local'
  page.get_by_role('button',name='Comparar favoritos locais e na nuvem').click()
  page.get_by_role('button',name='Mostrar no mapa: Trabalho').click()
  expect(page.locator('#map-picker')).not_to_have_attribute('open','')
  expect(page.get_by_role('button',name='Favorito da conta: Centro exemplo')).to_be_visible()
  expect(page.get_by_role('button',name='Favorito: Biblioteca exemplo')).to_be_visible()
  account.click()
  page.get_by_role('button',name='Terminar sessão').click()
  expect(page.get_by_role('button',name='Favorito da conta: Centro exemplo')).to_have_count(0)
  expect(page.get_by_role('button',name='Favorito: Biblioteca exemplo')).to_be_visible()
  page.reload(wait_until='domcontentloaded')
  expect(page.get_by_role('button',name='Favorito: Biblioteca exemplo')).to_be_visible(timeout=20000)
  expect(page.get_by_role('button',name='Favorito da conta: Centro exemplo')).to_have_count(0)
  assert not any('/api/favorites' in url and method!='GET' for method,url in calls)
  assert not errors,errors
  print(('Leaflet' if fallback else 'MapLibre')+': auto cloud markers, show on map, consent for replacement, keeps other local slots, reload/logout only local, zero writes to favorites API')
  page.close()
