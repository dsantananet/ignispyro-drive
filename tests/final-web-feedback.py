"""Map/popup, fixed zoom and private feedback against local fixtures only."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
screens=Path(os.environ.get('SCREEN_DIR','/tmp/ignis-drive-0317-review'))
screens.mkdir(parents=True,exist_ok=True)
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):return self.send_error(503)
  super().do_GET()
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  for width,height in ((390,844),(1366,900)):
   ctx=browser.new_context(viewport={'width':width,'height':height},service_workers='block',has_touch=width<760)
   page=ctx.new_page();sent=[];errors=[]
   def respond(r):
    if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js'):return r.abort()
    if r.request.url.endswith('/api/feedback'):
     sent.append(r.request.post_data_json);return r.fulfill(status=503 if len(sent)==1 else 201,json={'status':'accepted'})
    return r.continue_()
   page.route('**/*',respond);page.on('pageerror',lambda e:errors.append(str(e)))
   page.goto(base+'/',wait_until='domcontentloaded')
   at=lambda name:page.locator('#'+name)
   expect(at('free-start')).to_be_enabled(timeout=20000)
   expect(at('map-zoom-in')).to_be_enabled();expect(at('map-zoom-out')).to_be_enabled()
   assert page.get_by_role('button',name='Aproximar mapa',exact=True).count()==1
   assert not page.locator('.maplibregl-ctrl-zoom-in,.leaflet-control-zoom-in').count()
   at('map-zoom-in').press('Enter');at('map-zoom-out').click()
   if width>=761:
    at('open-options').click(); box=at('drive-map').bounding_box(); y=page.evaluate('scrollY')
    scrolled=page.locator('.drive-sidebar').evaluate('(n)=>{n.scrollTop=500; return n.scrollTop;}')
    assert scrolled>50 and abs(at('drive-map').bounding_box()['y']-box['y'])<=1 and page.evaluate('scrollY')==y
   else:
    at('open-options').click();expect(at('close-map-picker')).to_be_visible();at('close-map-picker').click()
   box=at('drive-map').bounding_box();x=box['x']+box['width']*.45;y=box['y']+box['height']*.43
   scroll_before=page.evaluate('scrollY')
   if width>=761:
    page.mouse.click(x,y,button='right')
   else:
    cdp=ctx.new_cdp_session(page)
    cdp.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x,'y':y,'id':0}]})
    page.wait_for_timeout(3200)
    cdp.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
   expect(at('place-actions')).to_be_visible()
   if width>=761:expect(at('place-favourite-name')).to_be_focused()
   assert page.evaluate('scrollY')==scroll_before
   pop=at('place-actions').bounding_box()
   assert pop['x']>=box['x'] and pop['x']+pop['width']<=box['x']+box['width']+1
   assert pop['y']>=box['y'] and pop['y']+pop['height']<=box['y']+box['height']+1
   at('place-favourite-name').fill('Favorito de teste')
   at('place-favourite-slot').select_option('home')
   screenshot=screens/f'popup-{width}-{fallback}.png'
   page.screenshot(path=str(screenshot))
   at('place-favourite').get_by_role('button',name='Guardar favorito').click()
   expect(at('place-favourite-note')).to_contain_text('só neste navegador')
   at('place-popover-close').click()
   at('open-feedback').click();expect(at('feedback-dialog')).to_be_visible();assert len(sent)==0
   assert at('feedback-ratings').locator('fieldset').count()==5
   for name,value in [('interface',4),('gps','skip'),('navigation',3),('alerts','skip'),('overall',5)]:
    at('feedback-form').locator(f'input[name={name}][value="{value}"]').check()
   at('feedback-suggestion').fill('Sugestão de teste.')
   page.screenshot(path=str(screens/f'feedback-{width}-{fallback}.png'))
   at('feedback-form').get_by_role('button',name='Enviar avaliação').click()
   expect(at('feedback-status')).to_contain_text('Não foi possível confirmar')
   at('feedback-form').get_by_role('button',name='Enviar avaliação').click()
   expect(at('feedback-status')).to_contain_text('avaliação foi enviada')
   assert len(sent)==2 and sent[0]==sent[1]
   assert set(sent[1])=={'ratings','suggestion','client','version','submissionId'} and sent[1]['ratings']['gps'] is None
   page.keyboard.press('Escape');expect(at('feedback-dialog')).to_be_hidden()
   assert not errors,errors
   ctx.close();print(f'PASS {width} { "Leaflet" if fallback else "MapLibre" } map zoom, in-map popup/scroll, keyboard, 5-question optional assessment and retry idempotency')
 browser.close()
