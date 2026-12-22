"""Actual PWA shell, synthetic Drive session; no third-party login or personal data."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
state={'signedIn':True}
class Server(SimpleHTTPRequestHandler):
 def json(self,status,body):
  self.send_response(status);self.send_header('Content-Type','application/json');self.end_headers();self.wfile.write(json.dumps(body).encode())
 def do_GET(self):
  if self.path=='/api/auth/google/config':return self.json(200,{'enabled':True})
  if self.path=='/api/auth/google/status':return self.json(200,{'csrfToken':'synthetic-only'}) if state['signedIn'] else self.json(401,{})
  if self.path=='/api/favorites':return self.json(200,{'revision':0,'slots':[]})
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
 for width in (320,390,1280):
  state['signedIn']=True
  ctx=b.new_context(viewport={'width':width,'height':845},service_workers='block',has_touch=width<500)
  page=ctx.new_page()
  page.route('**/*',lambda r:r.continue_() if r.request.url.startswith(base) else r.abort())
  requests=[];errors=[]
  page.on('request',lambda r:requests.append((r.method,r.url)))
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.add_init_script("""if(!localStorage.getItem('avatar-test-started')){localStorage.setItem('ignis-drive-account-avatar-v1','__proto__');localStorage.setItem('avatar-test-started','1');}""")
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda id:page.locator('#'+id)
  account=page.get_by_role('button',name='Conta (sessão iniciada)')
  expect(account).to_be_visible(timeout=20000)
  rect=account.bounding_box();assert rect['width']>=44 and rect['height']>=44 and rect['x']+rect['width']<=width
  expect(at('account-portrait')).to_have_attribute('data-avatar','compass')
  expect(at('account-portrait').locator('.avatar-session-check')).to_be_visible()
  account.click()
  page.get_by_text('Escolher avatar',exact=True).click()
  choices=page.get_by_role('group',name='Avatares ilustrados')
  expect(choices.get_by_role('button')).to_have_count(6)
  paths=set()
  for name in ['Bússola','Pinga-Lume','Serra','Piloto','Raposa','Rota noturna']:
   option=choices.get_by_role('button',name=name,exact=True)
   expect(option).to_be_visible()
   box=option.bounding_box();assert box['width']>=44 and box['height']>=44
   paths.add(option.locator('svg').inner_html())
  assert len(paths)==6
  before=sum(m!='GET' for m,u in requests)
  choice=choices.get_by_role('button',name='Raposa',exact=True)
  choice.focus();choice.press('Enter')
  expect(at('account-portrait')).to_have_attribute('data-avatar','fox')
  expect(choice).to_have_attribute('aria-pressed','true')
  assert sum(m!='GET' for m,u in requests)==before
  assert not any('accounts.google.com' in u for m,u in requests)
  def luminance(rgb):
   v=[x/255 for x in rgb]
   return sum(c*k for c,k in zip([x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4 for x in v],[.2126,.7152,.0722]))
  import re
  fg=choice.evaluate('(x)=>getComputedStyle(x).color')
  bg=choice.evaluate('(x)=>getComputedStyle(x).backgroundColor')
  a,bgval=sorted(luminance(list(map(int,re.findall(r'\d+',v)))) for v in [fg,bg])
  assert (bgval+.05)/(a+.05)>=4.5
  page.reload(wait_until='domcontentloaded')
  expect(at('account-portrait')).to_have_attribute('data-avatar','fox',timeout=20000)
  account.click()
  page.get_by_role('button',name='Terminar sessão').click()
  expect(page.get_by_role('button',name='Entrar',exact=True)).to_be_visible()
  expect(at('account-portrait').locator('.avatar-session-check')).to_have_count(0)
  expect(at('account-avatar-picker')).not_to_be_visible()
  assert page.evaluate("localStorage.getItem('ignis-drive-account-avatar-v1')")=='fox'
  assert not errors,errors
  print(f'PASS {width}px: 6 vector avatars, keyboard/touch layout, contrast, local preference, persistence, signed-in badge only, no network on selection')
  ctx.close()
