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
  page.route('**/api/geocode',lambda route:route.fulfill(json={'provider':'osm','results':[{'label':'Rua Fictícia','lon':-4.15,'lat':40.10}]}))
  at('open-place-search').click()
  at('place-text').fill('Rua Fictícia')
  assert not any('/api/geocode' in url for _,url,_ in calls)
  at('place-query').get_by_role('button',name='Pesquisar',exact=True).click()
  expect(at('place-status')).to_contain_text('Confirma')
  assert not any('/api/geocode' in url for _,url,_ in calls)
  at('place-public-consent').check()
  at('place-query').get_by_role('button',name='Pesquisar',exact=True).click()
  at('place-results').get_by_role('button',name='Rua Fictícia').click()
  expect(at('place-name')).to_contain_text('Rua Fictícia')
  expect(page.locator('.place-pin')).to_have_count(1)
  page.locator('#place-actions summary').click()
  at('place-start').click()
  expect(at('origin')).to_have_value('40.10000,-4.15000')
  at('place-favourite-slot').select_option('work')
  at('place-favourite').get_by_role('button',name='Guardar favorito').click()
  expect(at('place-favourite-note')).to_contain_text('só neste navegador')
  at('place-popover-close').click()
  at('drive-map').scroll_into_view_if_needed()
  box=at('drive-map').bounding_box();x=box['x']+box['width']*.25;y=box['y']+box['height']*.38
  page.mouse.click(x,y,button='right')
  expect(at('place-name')).to_contain_text('Ponto no mapa')
  expect(at('place-favourite-name')).to_be_focused()
  at('place-favourite-name').fill('Ponto de teste')
  at('place-favourite-slot').select_option('place1')
  at('place-favourite').get_by_role('button',name='Guardar favorito').click()
  assert page.evaluate("JSON.parse(localStorage.getItem('ignis-drive-favourites-v1')).place1.name")=='Ponto de teste'
  at('place-popover-close').click()
  at('drive-map').scroll_into_view_if_needed()
  box=at('drive-map').bounding_box();x=box['x']+box['width']*.36;y=box['y']+box['height']*.43
  page.mouse.move(x,y);page.mouse.down();page.mouse.move(x+18,y);page.wait_for_timeout(3100);page.mouse.up()
  expect(at('place-actions')).to_be_hidden()
  page.mouse.move(x,y);page.mouse.down();page.wait_for_timeout(3230);page.mouse.up()
  expect(at('place-name')).to_contain_text('Ponto no mapa')
  page.locator('#place-actions summary').click()
  at('place-end').click()
  expect(at('destination')).not_to_have_value('')
  assert page.evaluate("JSON.parse(localStorage.getItem('ignis-drive-favourites-v1')).work.name")=='Trabalho'
  assert sum('/api/geocode' in url for _,url,_ in calls)==1
  assert not any('/api/route' in url or '/api/community' in url and method=='POST' for method,url,_ in calls)
  assert errors==[],errors
  ctx.close();calls.clear();print(('Leaflet' if fallback else 'MapLibre')+': explicit search, private favorite, hold and pan cancellation, start/end without routing or reports')
 b.close()
