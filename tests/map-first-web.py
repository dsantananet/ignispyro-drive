"""Map-first responsive check with Chromium. All network requests stay on localhost."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from pathlib import Path
from threading import Thread
import functools,os
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):return self.send_error(503)
  return super().do_GET()
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server, sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  for width,height in [(320,640),(390,844),(430,932),(1280,900)]:
   context=browser.new_context(viewport={'width':width,'height':height},service_workers='block',has_touch=(width<500))
   page=context.new_page()
   errors=[];page.on('pageerror',lambda error:errors.append(str(error)))
   page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
   page.add_init_script('''
    window.positionRequests=0;
    Object.defineProperty(navigator,'geolocation',{value:{
     watchPosition(){window.positionRequests++;return 1},getCurrentPosition(){window.positionRequests++},clearWatch(){}
    }});
   ''')
   page.goto(base+'/',wait_until='domcontentloaded')
   at=lambda x:page.locator('#'+x)
   expect(page.locator('.leaflet-container' if fallback else '.maplibregl-canvas')).to_be_visible(timeout=20000)
   expect(at('free-start')).to_be_enabled(timeout=20000)
   expect(page.get_by_alt_text('IGNISPYRO')).to_be_visible()
   expect(at('origin')).to_be_hidden()
   expect(at('show-community')).to_be_hidden()
   for selector in ('#open-route','#free-start','#open-options','#streets','#hybrid','.leaflet-control-zoom-in' if fallback else '.maplibregl-ctrl-zoom-in'):
    node=page.locator(selector);expect(node).to_be_visible();target=node.bounding_box()
    assert target['height']>=44,(selector,target,width)
   header=page.locator('header').bounding_box(); area=at('drive-map').bounding_box()
   assert header['height']<70 and area['y']<150, (header,area,width)
   assert min(height-area['y'],area['height'])/height>=0.58, (area,height)
   assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'),width
   if width>=761: assert area['width']/width>=0.66,(area,width)
   page.get_by_role('link',name='© OpenStreetMap',exact=True).first.scroll_into_view_if_needed()
   expect(page.locator('.attribution-bar a').first).to_be_visible()
   at('open-sources').click();expect(at('map-sources')).to_have_attribute('open','')
   expect(page.get_by_role('link',name='DGT, ortofotos 2025')).to_be_visible()
   at('open-sources').click();expect(page.get_by_role('link',name='DGT, ortofotos 2025')).to_be_hidden()
   at('open-route').click();expect(at('open-route')).to_have_attribute('aria-expanded','true')
   expect(at('destination')).to_be_focused();expect(at('destination')).to_be_visible()
   at('open-route').click();expect(at('destination')).to_be_hidden()
   at('open-options').click();expect(at('open-options')).to_have_attribute('aria-expanded','true')
   expect(at('show-community')).to_be_visible();expect(at('community-open')).to_be_enabled()
   expect(at('free-vehicle')).to_be_visible()
   at('hybrid').click();expect(at('hybrid')).to_have_attribute('aria-pressed','true')
   expect(at('visible-ortho-credit')).to_be_visible()
   at('streets').click();expect(at('visible-ortho-credit')).to_be_hidden()
   assert page.evaluate('positionRequests')==0 and not errors,errors
   print('PASS',width,'x',height,'Leaflet' if fallback else 'MapLibre', 'map',round(area['width']),'x',round(area['height']),'first; 44px controls; panels, credits and no GPS access')
   context.close()
 browser.close()
