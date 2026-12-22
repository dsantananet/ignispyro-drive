"""Drive local POI and photos through Chromium, no real accounts or photos."""
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from threading import Thread
from pathlib import Path
from io import BytesIO
import functools,os
from PIL import Image
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path.startswith('/api/'):return self.send_error(404)
  super().do_GET()
 def log_message(self,*_):pass
pic=Image.new('RGB',(1400,950),'navy')
exif=Image.Exif();exif[270]='synthetic EXIF must not survive'
buf=BytesIO();pic.save(buf,format='JPEG',exif=exif)
photo={'name':'fiction.jpg','mimeType':'image/jpeg','buffer':buf.getvalue()}
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server,sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 b=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for mobile in (False,True):
  ctx=b.new_context(viewport={'width':390 if mobile else 1280,'height':845},has_touch=mobile)
  ctx.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or mobile and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  sent=[];errors=[]
  ctx.on('request',lambda r:sent.append((r.method,r.url)))
  page=ctx.new_page();page.on('pageerror',lambda e:errors.append(str(e)))
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda id:page.locator('#'+id)
  expect(at('free-start')).to_be_enabled(timeout=22000)
  box=at('drive-map').bounding_box();x,y=box['x']+box['width']*.52,box['y']+box['height']*.51
  if mobile:
   cdp=ctx.new_cdp_session(page)
   cdp.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x,'y':y}]})
   page.get_by_role('button',name='Adicionar ponto de interesse').wait_for(state='visible',timeout=6500)
   cdp.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
  else:page.mouse.click(x,y,button='right')
  page.get_by_role('button',name='Adicionar ponto de interesse').click()
  expect(at('poi-editor')).to_be_visible()
  expect(at('poi-coordinates')).not_to_have_value('')
  at('poi-name').fill('Hospital fictício')
  at('poi-category').select_option('hospital')
  at('poi-files').set_input_files([photo,photo,photo,photo])
  at('poi-save').click()
  expect(at('poi-edit-status')).to_have_text('Escolhe até três fotos no total.')
  at('poi-files').set_input_files([photo,photo,photo])
  at('poi-save').click()
  expect(at('poi-editor')).not_to_be_visible(timeout=12000)
  expect(at('poi-gallery-title')).to_have_text('Hospital fictício')
  expect(at('poi-gallery-photos').locator('summary')).to_have_count(3)
  assert at('poi-gallery').bounding_box()['y']>=at('drive-map').bounding_box()['y']+at('drive-map').bounding_box()['height']
  img=at('poi-gallery-photos').locator('summary img').first
  expect(img).to_have_attribute('src',__import__('re').compile('^blob:'))
  assert img.evaluate('(i) => i.naturalWidth<=800 && i.naturalHeight<=800')
  at('poi-gallery-photos').locator('summary').first.click()
  expect(at('poi-gallery-photos').locator('details[open] > img')).to_be_visible()
  copied=page.evaluate("""async()=>{const {localPOIStore}=await import('/local-poi-store.mjs');const rows=await localPOIStore().list();const p=rows[0].photos[0];return {size:p.size,metadata:(await p.text()).includes('synthetic EXIF must not survive')};}""")
  assert copied['size']<=200*1024 and not copied['metadata']
  expect(page.get_by_role('button',name='Ponto de interesse: Hospital fictício')).to_be_visible()
  at('poi-gallery-close').click()
  page.get_by_role('button',name='Ponto de interesse: Hospital fictício').click()
  expect(at('poi-gallery-title')).to_be_visible()
  at('open-place-search').click()
  at('place-text').fill('38.69000, -9.14000')
  at('place-query').get_by_role('button',name='Pesquisar').click()
  at('place-poi').click()
  expect(at('poi-gallery')).not_to_be_visible()
  expect(at('poi-coordinates')).to_have_value('38.69000, -9.14000')
  at('poi-cancel').click()
  page.evaluate('navigator.serviceWorker.ready')
  page.wait_for_function('!!navigator.serviceWorker.controller',timeout=25000)
  ctx.set_offline(True)
  page.reload(wait_until='domcontentloaded')
  at('poi-panel').locator('summary').click()
  page.get_by_role('button',name='Mostrar Hospital fictício no mapa').click()
  expect(at('poi-gallery-photos').locator('summary img')).to_have_count(3)
  page.get_by_role('button',name='Editar Hospital fictício').click()
  at('poi-name').fill('Hospital editado')
  at('poi-retained').get_by_role('checkbox',name='Manter foto 1').uncheck()
  at('poi-save').click()
  expect(at('poi-gallery-title')).to_have_text('Hospital editado')
  expect(at('poi-gallery-photos').locator('summary img')).to_have_count(2)
  page.get_by_role('button',name='Apagar Hospital editado').click()
  page.get_by_role('button',name='Cancelar eliminação').click()
  expect(at('poi-list')).to_contain_text('Hospital editado')
  page.get_by_role('button',name='Apagar Hospital editado').click()
  page.get_by_role('button',name='Confirmar eliminação de Hospital editado').click()
  expect(at('poi-gallery')).not_to_be_visible()
  expect(at('poi-list')).not_to_contain_text('Hospital editado')
  caps=page.evaluate('''async()=>{const {localPOIStore}=await import('/local-poi-store.mjs');const s=localPOIStore();let names=[];for(let i=0;i<50;i++){const id=crypto.randomUUID();names.push(id);await s.save({id,name:'Synthetic',category:'other',lon:0,lat:0,photos:[]});}let rejected=false;try{await s.save({id:crypto.randomUUID(),name:'Overflow',category:'other',lon:0,lat:0,photos:[]});}catch{rejected=true;}const size=(await s.list()).length;for(const id of names)await s.remove(id);return {size,rejected};}''')
  assert caps=={'size':50,'rejected':True}
  assert not any(m not in ['GET','HEAD'] for m,u in sent),sent
  assert not errors,errors
  print(('Mobile long press' if mobile else 'Desktop right click')+': map/import coordinates, private compressed 3-image gallery, real offline reload & edit/delete, no outbound writes')
  ctx.close()
