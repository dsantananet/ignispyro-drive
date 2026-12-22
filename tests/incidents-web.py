"""Actual PWA entry with local mock vector tiles only."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
def v(x):
 out=bytearray()
 while x>127:out.append(x&127|128);x>>=7
 return bytes(out)+bytes([x])
def integer(f,x):return v(f*8)+v(x)
def blob(f,x):
 if isinstance(x,str):x=x.encode()
 return v(f*8+2)+v(len(x))+x
def packed(f,items):return blob(f,b''.join(map(v,items)))
def vectors():
 keys=['id','icon_category_0','description_0','start_time']
 values=['fixture-accident','accident','Acesso interrompido <img src=ignored>','2026-12-22T11:00:00Z','fixture-works','roadWorks','Obras junto à via']
 point=lambda i,x,y,t:integer(1,i)+packed(2,t)+integer(3,1)+packed(4,[9,x*2,y*2])
 layer=blob(1,'Traffic incident points')+blob(2,point(1,1590,1850,[0,0,1,1,2,2,3,3]))+blob(2,point(2,2180,2250,[0,4,1,5,2,6]))+b''.join(blob(3,k) for k in keys)+b''.join(blob(4,blob(1,a)) for a in values)+integer(5,4096)+integer(15,2)
 return blob(3,layer)
calls=[]
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):
   calls.append(self.path)
   if not self.path.startswith('/api/traffic/incidents/'):return self.send_error(503)
   data=vectors();self.send_response(200);self.send_header('content-type','application/vnd.mapbox-vector-tile');self.send_header('content-length',str(len(data)));self.end_headers();self.wfile.write(data);return
  return super().do_GET()
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 ctx=browser.new_context(viewport={'width':390,'height':844},service_workers='block');page=ctx.new_page()
 failures=[];page.on('pageerror',lambda e:failures.append(str(e)))
 page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) else r.continue_())
 page.goto(base+'/',wait_until='domcontentloaded')
 expect(page.locator('.maplibregl-canvas')).to_be_visible(timeout=20000)
 page.evaluate('''
 (()=>{
 const original=maplibregl.Map.prototype.addSource;
 maplibregl.Map.prototype.addSource=function(id,source){if(id==='drive-incidents')window.qaMap=this;return original.call(this,id,source);};
 })();
 ''')
 page.locator('#open-options').click();page.locator('#show-live-incidents').check()
 page.evaluate("qaMap.jumpTo({center:[(1949.5/4096)*360-180,Math.atan(Math.sinh(Math.PI*(1-2*1571.5/4096)))*180/Math.PI],zoom:12})")
 incident=page.locator('#visible-incident-list')
 expect(incident.get_by_role('button',name='Acidente')).to_be_visible(timeout=20000)
 expect(incident.get_by_role('button',name='Obras')).to_be_visible()
 accident=incident.get_by_role('button',name='Acidente');accident.focus();page.keyboard.press('Enter')
 popup=page.locator('.maplibregl-popup-content')
 expect(popup).to_contain_text('Acidente')
 expect(popup).to_contain_text('Acesso interrompido <img src=ignored>')
 expect(popup).to_contain_text('Início: 2026-12-22 11:00 UTC')
 expect(popup).to_contain_text('Fonte: TomTom')
 expect(popup.locator('img')).to_have_count(0)
 page.locator('#open-options').click()
 canvas=page.locator('.maplibregl-canvas')
 canvas.scroll_into_view_if_needed()
 bounds=canvas.bounding_box()
 pos=page.evaluate('''(()=>{
 const f=qaMap.queryRenderedFeatures({layers:['drive-incident-points']}).find(f=>f.properties.icon_category_0==='roadWorks');
 const p=qaMap.project(f.geometry.coordinates);return {x:p.x,y:p.y};
 })()''')
 page.mouse.click(bounds['x']+pos['x'],bounds['y']+pos['y'])
 expect(popup).to_contain_text('Obras junto à via')
 expect(popup).not_to_contain_text('Início:')
 page.locator('#open-options').click()
 box=page.locator('#show-live-incidents');box.uncheck()
 expect(incident.locator('button')).to_have_count(0)
 expect(popup).to_have_count(0)
 assert any(x.startswith('/api/traffic/incidents/') for x in calls)
 assert not any('/detail' in x for x in calls)
 assert failures==[],failures
 print('PASS vector tiles distinct types, accessible keyboard and click details, escaped text, source/start optional, disable, no details service')
 browser.close()
