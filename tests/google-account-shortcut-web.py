"""QA smoke test on actual Drive entry; no real OAuth, location or writes."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Server(SimpleHTTPRequestHandler):
 def json(self,status,body):
  self.send_response(status);self.send_header('Content-Type','application/json');self.end_headers();self.wfile.write(json.dumps(body).encode())
 def do_GET(self):
  if self.path=='/api/auth/google/config':return self.json(200,{'enabled':True})
  if self.path=='/api/auth/google/status':return self.json(200,{'authenticated':False})
  if self.path.startswith('/api/'):return self.json(503,{})
  super().do_GET()
 def log_message(self,*_):pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for width in (320,390,1280):
  page=b.new_page(viewport={'width':width,'height':845},service_workers='block')
  page.route('**/*',lambda r:r.continue_() if r.request.url.startswith(base) else r.abort())
  requests=[];errors=[]
  page.on('request',lambda r:requests.append((r.method,r.url)))
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.goto(base+'/',wait_until='domcontentloaded')
  button=page.get_by_role('button',name='Entrar',exact=True)
  expect(button).to_be_visible(timeout=20000)
  rect=button.bounding_box()
  assert rect['width']>=44 and rect['height']>=44 and rect['x']+rect['width']<=width
  if width==1280:button.focus();button.press('Enter')
  else:button.click()
  title=page.get_by_role('heading',name='Favoritos por conta')
  expect(title).to_be_focused()
  expect(button).to_have_attribute('aria-expanded','true')
  expect(page.get_by_role('button',name='Preparar início de sessão Google')).to_be_visible()
  assert not any(method!='GET' and '/api/auth/google/' in url or 'accounts.google.com' in url for method,url in requests)
  assert not errors,errors
  page.close()
 page=b.new_page(viewport={'width':390,'height':845},service_workers='block')
 page.route('**/api/auth/google/status',lambda r:r.fulfill(status=200,json={'csrfToken':'synthetic-session-only'}))
 page.route('**/*',lambda r:r.fallback() if r.request.url.startswith(base) else r.abort())
 page.goto(base+'/',wait_until='domcontentloaded')
 expect(page.get_by_role('button',name='Conta (sessão iniciada)')).to_be_visible(timeout=20000)
 page.locator('#open-options').click()
 expect(page.get_by_role('button',name='Comparar favoritos locais e na nuvem')).to_be_visible()
 expect(page.get_by_role('button',name='Terminar sessão')).to_be_visible()
 assert 'synthetic-session-only' not in page.locator('header').inner_text()
 print('PASS restored session label, old Favoritos path, sync/logout controls and no exposed account data')
 print('PASS 320/390/1280px: header accessible, mobile drawer, keyboard/focus, no external Google start or sync')
