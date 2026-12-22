"""Actual PWA shell, two viewports. Destination is intercepted locally."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
import functools,os
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
portal='https://ignispyro.pt/'
class Handler(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):return self.send_error(404)
  super().do_GET()
 def log_message(self,*_):pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Handler,directory=str(root/'dist'))) as server,sync_playwright() as pw:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=pw.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for width in (320,1280):
  ctx=b.new_context(viewport={'width':width,'height':845},service_workers='block')
  refs=[]
  def intercept(route):
   if route.request.url==portal:
    refs.append(route.request.header_value('referer'))
    route.fulfill(status=200,content_type='text/html',body='<title>Portal fixture</title><h1>Portal fixture</h1>')
   elif route.request.url.startswith(base):route.continue_()
   else:route.abort()
  ctx.route('**/*',intercept)
  page=ctx.new_page()
  page.goto(base+'/',wait_until='domcontentloaded')
  link=page.get_by_role('link',name='Abrir portal IGNISPYRO',exact=True)
  expect(link).to_be_visible(timeout=16000)
  box=link.bounding_box();assert box['height']>=44 and box['x']+box['width']<=width
  expect(link).to_have_attribute('rel','noopener noreferrer')
  link.focus()
  with ctx.expect_page() as target:link.press('Enter')
  external=target.value
  expect(external.get_by_role('heading',name='Portal fixture')).to_be_visible()
  assert page.url==base+'/' and external.url==portal and refs==[None]
  assert external.evaluate("window.opener === null")
  print(f'PASS {width}px: accessible official link, preserves Drive, no opener or referrer')
  ctx.close()
