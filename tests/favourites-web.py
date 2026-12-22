"""Actual PWA entry with local fixtures; no GPS, navigation download, or external traffic."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
calls=[]
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):return self.send_error(503)
  super().do_GET()
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  ctx=b.new_context(viewport={'width':390,'height':844},service_workers='block');page=ctx.new_page()
  errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
  page.on('request',lambda r:calls.append((r.method,r.url,r.post_data)))
  page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda name:page.locator('#'+name)
  expect(at('free-start')).to_be_enabled(timeout=20000)
  at('open-options').click()
  expect(at('favourite-slot').locator('option')).to_have_count(5)
  at('favourite-name').fill('Casa de teste')
  at('favourite-point').fill('40.1000,-4.15000')
  at('favourites-form').get_by_role('button',name='Guardar favorito').click()
  expect(at('favourite-status')).to_contain_text('só neste navegador')
  assert page.evaluate("JSON.parse(localStorage.getItem('ignis-drive-favourites-v1')).home.name")=='Casa de teste'
  at('open-options').click()
  pin=page.get_by_role('button',name='Favorito: Casa de teste')
  expect(pin).to_be_visible(timeout=20000);pin.click()
  popup=page.locator('.leaflet-popup-content' if fallback else '.maplibregl-popup-content')
  expect(popup).to_contain_text('Casa de teste')
  popup.get_by_role('button',name='Usar como destino').click()
  expect(at('destination')).to_have_value('40.10000,-4.15000')
  assert not any('/api/route' in url or body and '40.1' in body for method,url,body in calls)
  page.reload(wait_until='domcontentloaded')
  expect(pin).to_be_visible(timeout=20000)
  at('open-options').click()
  at('favourite-remove').click()
  expect(at('favourite-status')).to_contain_text('removido')
  expect(pin).to_have_count(0)
  assert page.evaluate("Object.keys(JSON.parse(localStorage.getItem('ignis-drive-favourites-v1'))).length")==0
  assert errors==[],errors
  ctx.close();print(('Leaflet' if fallback else 'MapLibre')+': save, private localStorage, marker/popup, destination only, persistence, remove')
 b.close()
