"""Run locally with current Chromium and Playwright installed; all external calls aborted."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from pathlib import Path
from threading import Thread
import functools, json, os
from playwright.sync_api import sync_playwright, expect
root=Path(__file__).resolve().parents[1]
state={"version":1,"route_status":200,"tile_status":503,"posts":[],"flow":0,"incidents":0}
origin=[-3.7,40.4]; middle=[-5,40.1]; dest=[-7.5,39.8]
coords=[origin,middle,dest]
route={"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":coords},"duration":15100,"distance":388000,"legs":[{"steps":[{"maneuver":{"type":"depart","location":origin},"name":"Estrada de teste","distance":188000},{"maneuver":{"type":"turn","modifier":"left","location":middle},"name":"Estrada 2","distance":200000},{"maneuver":{"type":"arrive","location":dest},"distance":0}]}]}]}
class Server(SimpleHTTPRequestHandler):
 def emit(self,status,mime,body,**headers):
  self.send_response(status);self.send_header("Content-Type",mime);self.send_header("Content-Length",str(len(body)));self.send_header("Cache-Control","no-store")
  for k,v in headers.items():self.send_header(k,v)
  self.end_headers();self.wfile.write(body)
 def do_GET(self):
  if self.path=='/sw.js':
   self.emit(200,'text/javascript',(root/'dist'/'sw.js').read_bytes()+f'\n/* {state["version"]} */\n'.encode());return
  if self.path.startswith('/api/traffic/'):
   layer='incidents' if '/incidents/' in self.path else 'flow';state[layer]+=1
   self.emit(state["tile_status"] if layer=='flow' else 503,'application/vnd.mapbox-vector-tile',b'');return
  return super().do_GET()
 def do_POST(self):
  assert self.path=='/api/route'
  state['posts'].append(json.loads(self.rfile.read(int(self.headers['content-length']))))
  self.emit(state['route_status'],'application/json',json.dumps(route).encode())
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server, sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 context=browser.new_context(viewport={'width':390,'height':844},permissions=['geolocation'],geolocation={'latitude':origin[1],'longitude':origin[0],'accuracy':8})
 page=context.new_page()
 page.route('**/*',lambda r: r.continue_() if r.request.url.startswith(base) else r.abort())
 errors=[];page.on('pageerror',lambda error:errors.append(str(error)))
 page.on('console',lambda msg:print('CONSOLE',msg.type,msg.text) if msg.type in ('warning','error') and 'Failed to load resource' not in msg.text else None)
 page.goto(base+'/',wait_until='domcontentloaded')
 expect(page.locator('.maplibregl-canvas')).to_be_visible(timeout=20000)
 page.wait_for_function('navigator.serviceWorker.controller !== null')
 page.locator('#open-route').click()
 page.locator('#origin').fill('40.4,-3.7');page.locator('#destination').fill('39.8,-7.5')
 page.get_by_role('button',name='Calcular itinerário').click()
 expect(page.locator('#route-instructions li')).to_have_count(3)
 expect(page.locator('#route-status')).to_contain_text('estimativa sem trânsito')
 page.locator('#start-navigation').click()
 expect(page.locator('.nav-gps')).to_be_visible()
 page.locator('#hybrid').click()
 expect(page.locator('#hybrid')).to_have_attribute('aria-pressed','true')
 expect(page.locator('.nav-gps')).to_be_visible()
 expect(page.locator('#route-instructions li')).to_have_count(3)
 # Inspect the actual rendered route with a WebGL screenshot: violet line survives switching style.
 def violet_count():
  from PIL import Image
  from io import BytesIO
  im=Image.open(BytesIO(page.locator('#drive-map canvas').screenshot()))
  return sum(1 for rgb in (im.convert('RGB').get_flattened_data() if hasattr(im,'get_flattened_data') else im.convert('RGB').getdata()) if rgb==(112,65,236))
 page.wait_for_timeout(500)
 credit=page.locator('.maplibregl-compact-show .maplibregl-ctrl-attrib-button')
 if credit.count():credit.click()
 for _ in range(10):
  if violet_count()>10:break
  page.wait_for_timeout(250)
 else:
  page.locator('#drive-map canvas').screenshot(path='/tmp/drive-integration-map.png');raise AssertionError(('No rendered route after style switch',errors))
 assert state['posts']==[{'start':origin,'end':dest}]
 assert state['incidents']==0
 # Simulate zooming to a detailed viewport without touching route data.
 for _ in range(5):
  page.locator('.maplibregl-ctrl-zoom-in').click();page.wait_for_timeout(350)
 expect(page.locator('#traffic-status')).to_have_attribute('data-state','unavailable',timeout=20000)
 assert state['flow']>0
 page.locator('#open-options').click();page.locator('#show-live-incidents').check()
 expect(page.locator('#incident-status')).to_have_attribute('data-state','unavailable',timeout=20000)
 assert state['incidents']>0
 state['version']=2
 page.evaluate('navigator.serviceWorker.getRegistration().then(r=>r.update())')
 expect(page.locator('#update-drive')).to_be_visible()
 expect(page.locator('#update-drive')).to_be_disabled()
 expect(page.locator('#route-instructions li')).to_have_count(3)
 page.locator('#stop-navigation').click();page.locator('#clear-route').click()
 expect(page.locator('#update-drive')).to_be_enabled()
 with page.expect_navigation(wait_until='domcontentloaded'):
  page.locator('#update-drive').click()
 expect(page.locator('#update-drive')).to_be_hidden()
 state['route_status']=503
 page.locator('#open-route').click()
 page.locator('#origin').fill('40.4,-3.7');page.locator('#destination').fill('39.8,-7.5')
 page.get_by_role('button',name='Calcular itinerário').click()
 expect(page.locator('#route-status')).to_contain_text('ainda não está disponível')
 expect(page.locator('#route-instructions li')).to_have_count(0)
 state['route_status']=200
 route.update(provider='tomtom',liveTraffic=True)
 route['routes'][0]['legs'][0]['steps'][1].update(instruction='Entra na via mais à esquerda.')
 page.get_by_role('button',name='Calcular itinerário').click()
 expect(page.locator('#route-status')).to_contain_text('estimativa com trânsito TomTom')
 expect(page.locator('#route-instructions li').nth(1)).to_contain_text('Entra na via mais à esquerda.')
 state['route_status']=429
 state['tile_status']=429
 page.get_by_role('button',name='Calcular itinerário').click()
 expect(page.locator('#route-status')).to_contain_text('Demasiados pedidos')
 expect(page.locator('#route-instructions li')).to_have_count(0)
 assert not errors,errors
 print('PASS Chromium mobile entry: mocked route, GPS, rendered route survives OSM→hybrid, missing flow/incidents, opt-in and update held while route active')
 browser.close()
