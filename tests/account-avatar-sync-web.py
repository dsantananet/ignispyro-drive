"""Private avatar preference on the real Web entry, with two fixture accounts."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
state={'a':True,'b':True}; avatars={'a':'fox','b':None}; mutations=[]
class Server(SimpleHTTPRequestHandler):
 def json(self,status,body):
  self.send_response(status);self.send_header('Content-Type','application/json');self.end_headers();self.wfile.write(json.dumps(body).encode())
 def user(self):return self.headers.get('X-Synthetic-Account','a')
 def auth(self):return state[self.user()]
 def do_GET(self):
  if self.path=='/api/auth/google/config':return self.json(200,{'enabled':True,'avatarSync':True})
  if self.path=='/api/auth/google/status':return self.json(200,{'csrfToken':'synthetic-'+self.user()}) if self.auth() else self.json(401,{})
  if self.path=='/api/favorites':return self.json(200,{'revision':0,'slots':[]})
  if self.path=='/api/profile/avatar':return self.json(200,{'avatar':avatars[self.user()]}) if self.auth() else self.json(401,{})
  if self.path.startswith('/api/'):return self.send_error(404)
  super().do_GET()
 def do_PUT(self):
  assert self.path=='/api/profile/avatar'
  assert self.headers['X-Drive-CSRF']=='synthetic-'+self.user()
  data=json.loads(self.rfile.read(int(self.headers['Content-Length'])))
  assert list(data)==['avatar'];mutations.append((self.user(),data['avatar']))
  avatars[self.user()]=data['avatar'];self.json(200,data)
 def do_DELETE(self):
  assert self.path=='/api/profile/avatar' and self.headers['X-Drive-CSRF']=='synthetic-'+self.user()
  mutations.append((self.user(),None));avatars[self.user()]=None;self.json(200,{'avatar':None})
 def do_POST(self):
  if self.path=='/api/auth/google/logout':state[self.user()]=False;return self.json(200,{'signedOut':True})
  self.send_error(404)
 def log_message(self,*_):pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 def page_for(user,width):
  ctx=b.new_context(viewport={'width':width,'height':845},service_workers='block',extra_http_headers={'X-Synthetic-Account':user})
  page=ctx.new_page()
  page.route('**/*',lambda r:r.continue_() if r.request.url.startswith(base) else r.abort())
  page.add_init_script("if (!localStorage.getItem('ignis-drive-account-avatar-v1')) localStorage.setItem('ignis-drive-account-avatar-v1','mountain')")
  page.goto(base+'/',wait_until='domcontentloaded')
  return page
 pa=page_for('a',1280);pb=page_for('b',390)
 portrait=lambda page:page.locator('#account-portrait')
 button=lambda page:page.get_by_role('button',name='Conta (sessão iniciada)')
 expect(portrait(pa)).to_have_attribute('data-avatar','fox',timeout=20000)
 expect(portrait(pb)).to_have_attribute('data-avatar','mountain',timeout=20000)
 assert mutations==[]
 button(pa).click();pa.get_by_text('Escolher avatar',exact=True).click()
 pa.get_by_role('button',name='Rota noturna',exact=True).click()
 expect(portrait(pa)).to_have_attribute('data-avatar','night')
 assert mutations==[('a','night')]
 assert pa.evaluate("localStorage.getItem('ignis-drive-account-avatar-v1')")=='mountain'
 next_a=page_for('a',390)
 expect(portrait(next_a)).to_have_attribute('data-avatar','night',timeout=20000)
 expect(portrait(pb)).to_have_attribute('data-avatar','mountain')
 button(next_a).click();next_a.get_by_text('Escolher avatar',exact=True).click()
 next_a.get_by_role('button',name='Remover avatar da conta').click()
 expect(portrait(next_a)).to_have_attribute('data-avatar','mountain')
 assert mutations==[('a','night'),('a',None)]
 next_a.get_by_role('button',name='Terminar sessão').click()
 expect(next_a.get_by_role('button',name='Entrar',exact=True)).to_be_visible()
 expect(portrait(next_a).locator('.avatar-session-check')).to_have_count(0)
 expect(portrait(pb)).to_have_attribute('data-avatar','mountain')
 print('PASS 1280/390: read only on sign in, explicit sync & erase, another device same account, second account isolated, no storage overwrite, logout clears badge')
