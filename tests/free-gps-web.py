"""Browser entry point integration. GPS, Wake Lock, and tiles are mocked; no production requests."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from pathlib import Path
from threading import Thread
from urllib.parse import urlparse
import functools,os
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
calls=[]
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):
   calls.append(('GET',urlparse(self.path).path))
   return self.send_error(503)
  return super().do_GET()
 def do_POST(self):
  calls.append(('POST',self.path));return self.send_error(503)
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server, sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  calls.clear()
  context=browser.new_context(viewport={'width':390,'height':844},service_workers='block')
  page=context.new_page()
  errors=[];page.on('pageerror',lambda error:errors.append(str(error)))
  privacy=[];page.on('request',lambda r:privacy.append((r.method,r.url,r.post_data)))
  page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  page.add_init_script('''
   const events=window.gpsMock={watches:0, clears:0,wakes:0,releases:0,once:0,callbacks:{}};
   Object.defineProperty(navigator,'geolocation',{value:{
    watchPosition(next,err,options){const id=++events.watches;events.callbacks[id]={next,err};events.options=options;return id;},
    clearWatch(id){events.clears++;},
    getCurrentPosition(next,err){events.once++;events.onceNext=next;events.onceError=err;}
   }});
   Object.defineProperty(navigator,'wakeLock',{value:{request(kind){
    if(kind!=='screen')throw Error('wrong lock');
    events.wakes++;return Promise.resolve({release(){events.releases++;return Promise.resolve();}});
   }}});
   window.emitGPS=({speed=8,heading=96,accuracy=6,longitude=-7.412345,latitude=39.761234,stamp=0,id=events.watches}={})=>
    events.callbacks[id].next({timestamp:Date.now()+stamp,coords:{accuracy,longitude,latitude,speed,heading}});
  ''')
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda name:page.locator('#'+name)
  expect(at('free-start')).to_be_enabled(timeout=20000)
  assert page.evaluate('gpsMock.watches')==0 and page.evaluate('gpsMock.once')==0
  at('open-options').click()
  at('free-vehicle').select_option('motorcycle')
  at('community-open').click();at('community-stopped').check()
  at('free-start').click()
  expect(at('community-form')).to_be_hidden()
  expect(at('community-open')).to_be_disabled()
  expect(page.locator('#route button[type=submit]')).to_be_disabled()
  assert page.evaluate('gpsMock.watches')==1 and page.evaluate('gpsMock.wakes')==1
  expect(at('free-map-tools')).to_be_visible()
  expect(at('free-map-follow')).to_have_attribute('aria-pressed','true')
  page.evaluate('emitGPS()')
  vehicle=page.locator('.drive-live-vehicle')
  expect(vehicle).to_be_visible(timeout=20000)
  expect(vehicle).to_have_attribute('data-vehicle','motorcycle')
  expect(vehicle).to_have_attribute('data-course','96')
  expect(at('free-status')).to_contain_text('GPS livre a seguir')
  at('free-map-center').click()
  expect(at('free-follow')).to_have_attribute('aria-pressed','true')
  # A real map drag with mouse cancels camera follow, not GPS tracking.
  loc=at('drive-map').bounding_box()
  page.mouse.move(loc['x']+125,loc['y']+100);page.mouse.down()
  page.mouse.move(loc['x']+185,loc['y']+140,steps=6);page.mouse.up()
  expect(at('free-map-follow')).to_have_attribute('aria-pressed','false')
  expect(vehicle).to_be_visible()
  page.evaluate('emitGPS({speed:0,heading:175})')
  expect(vehicle).to_have_attribute('data-course','')
  expect(at('free-status')).to_contain_text('não disponível com fiabilidade')
  at('free-vehicle').select_option('truck');expect(vehicle).to_have_attribute('data-vehicle','truck')
  assert page.evaluate('gpsMock.watches')==1 and page.evaluate('gpsMock.once')==1
  at('free-map-follow').click();expect(at('free-map-follow')).to_have_attribute('aria-pressed','true')
  page.evaluate('emitGPS({accuracy:120})')
  expect(vehicle).to_be_visible();expect(at('free-status')).to_contain_text('Localização aproximada')
  page.evaluate('emitGPS({accuracy:6100})')
  expect(vehicle).to_have_count(0);expect(at('free-status')).to_contain_text('GPS pouco preciso')
  page.evaluate('emitGPS({stamp:-32000})');expect(vehicle).to_have_count(0)
  page.evaluate('emitGPS()');expect(vehicle).to_be_visible()
  at('free-map-stop').click();expect(at('free-map-tools')).to_be_hidden();expect(vehicle).to_have_count(0)
  assert page.evaluate('gpsMock.clears')==1 and page.evaluate('gpsMock.releases')==1
  expect(at('community-open')).to_be_enabled()
  expect(page.locator('#route button[type=submit]')).to_be_enabled()
  page.evaluate('emitGPS({id:1})')
  expect(vehicle).to_have_count(0)
  at('free-start').click();page.evaluate('emitGPS()');expect(vehicle).to_be_visible()
  page.evaluate("Object.defineProperty(document,'visibilityState',{configurable:true,value:'hidden'});document.dispatchEvent(new Event('visibilitychange'));")
  expect(vehicle).to_have_count(0);expect(at('free-status')).to_contain_text('parou ao saíres')
  assert page.evaluate('gpsMock.clears')==2 and page.evaluate('gpsMock.releases')==2
  page.evaluate("Object.defineProperty(document,'visibilityState',{configurable:true,value:'visible'});document.dispatchEvent(new Event('visibilitychange'));")
  expect(at('free-start')).to_be_enabled()
  at('free-start').click();page.evaluate('gpsMock.callbacks[3].err({code:1})')
  expect(at('free-status')).to_contain_text('Localização não autorizada')
  expect(at('free-start')).to_be_enabled()
  assert page.evaluate('gpsMock.watches')==3 and page.evaluate('gpsMock.clears')==3
  at('open-route').click()
  at('loc').click()
  page.evaluate('gpsMock.onceError({code:3})')
  expect(at('gps-status')).to_contain_text('a tempo')
  at('loc').click()
  page.evaluate('gpsMock.onceNext({timestamp:Date.now(),coords:{longitude:-7.412345,latitude:39.761234,accuracy:450}})')
  expect(at('gps-status')).to_contain_text('Partida aproximada')
  expect(at('origin')).to_have_value('39.76123,-7.41235')
  assert page.evaluate('localStorage.length + sessionStorage.length')==0
  # The moving viewport may request map tiles; GPS values are never a payload/route/report query.
  assert all(method=='GET' and data is None and '-7.412345' not in url and '39.761234' not in url for method,url,data in privacy)
  assert all(path.startswith('/api/traffic/') for _,path in calls), calls
  assert not errors,errors
  print('PASS', 'Leaflet fallback' if fallback else 'MapLibre', 'opt-in, reliable course, follow/pan/recenter, vehicle, stale/noisy GPS, community and route lock, Wake Lock release, no GPS payload or report/route calls')
  context.close()
 browser.close()
