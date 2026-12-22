"""Local integration test: mocked satellite/operational state, never calls production."""
from datetime import datetime, timedelta, timezone
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
from pathlib import Path
from threading import Thread
import functools,os,json
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
state={'mode':'partial','requests':[]}
def utc(delta=timedelta()):
 return (datetime.now(timezone.utc)+delta).isoformat().replace('+00:00','Z')
def point(sat,lon=-4.15,delta=timedelta(minutes=-25),value=42.25,confirmed=False):
 return {'type':'Feature','geometry':{'type':'Point','coordinates':[lon,40.1]},
  'properties':{'kind':'satellite_thermal_detection','provider':'NASA FIRMS','satellite':sat,
                'observedAt':utc(delta),'frpMW':value,'confirmedIgnition':confirmed}}
class Server(SimpleHTTPRequestHandler):
 def do_GET(self):
  if self.path=='/api/fires/official':
   state['requests'].append(self.path)
   ok=state['mode']=='partial'
   body=json.dumps({'type':'FeatureCollection','status':'available' if ok else 'stale','checkedAt':utc(),
     'sources':{'activeIncidents':{'status':'available' if ok else 'stale'}},'features':[
     {'type':'Feature','geometry':{'type':'Point','coordinates':[-4.7,40.5]},
      'properties':{'kind':'reported_rural_fire','locationType':'reported_incident_location','status':'in_progress','updatedAt':utc()}}
     ] if ok else []}).encode()
   self.send_response(200 if ok else 503);self.send_header('content-type','application/json');self.send_header('content-length',str(len(body)));self.end_headers();self.wfile.write(body);return
  if self.path.startswith('/api/fires/'):
   state['requests'].append(self.path)
   available=state['mode']=='partial'
   body=json.dumps({'type':'FeatureCollection','status':'partial' if available else 'unavailable','features':[
    point('NOAA-20'),point('NOAA-21',lon=-3.6),point('NOAA-20',confirmed=True),point('NOAA-20',delta=timedelta(hours=-26))
   ] if available else [],'sources':[
    {'satellite':'NOAA-20','provider':'NASA FIRMS','status':'available' if available else 'stale','fileModifiedAt':utc(timedelta(minutes=-30) if available else timedelta(hours=-3))},
    {'satellite':'NOAA-21','provider':'NASA FIRMS','status':'unavailable','fileModifiedAt':None}
   ]}).encode()
   self.send_response(200 if available else 503);self.send_header('content-type','application/json');self.send_header('content-length',str(len(body)));self.end_headers();self.wfile.write(body);return
  if self.path.startswith('/api/'):return self.send_error(503)
  super().do_GET()
 def log_message(self,*_): pass
with ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Server,directory=str(root/'dist'))) as server, sync_playwright() as p:
 Thread(target=server.serve_forever,daemon=True).start()
 base=f'http://127.0.0.1:{server.server_port}'
 browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-dev-shm-usage'])
 for fallback in (False,True):
  state.update(mode='partial',requests=[])
  ctx=browser.new_context(viewport={'width':390,'height':844},service_workers='block');page=ctx.new_page()
  errors=[];page.on('pageerror',lambda e: errors.append(str(e)))
  page.route('**/*',lambda r:r.abort() if not r.request.url.startswith(base) or fallback and r.request.url.endswith('/maplibre-gl-csp.js') else r.continue_())
  page.goto(base+'/',wait_until='domcontentloaded')
  at=lambda name:page.locator('#'+name)
  expect(at('show-frp')).to_be_enabled(timeout=20000)
  assert len(state['requests'])==0;expect(at('visible-frp-credit')).to_be_hidden()
  at('open-options').click();at('show-frp').check()
  expect(at('frp-status')).to_have_text('Dados parciais. 1 deteção térmica.')
  expect(at('frp-source-status')).to_contain_text('NOAA-21: Indisponível')
  expect(at('operational-fire-status')).to_contain_text('VOST/SGIF')
  expect(at('visible-frp-credit')).to_be_visible()
  marker=page.locator('button.frp-marker')
  expect(marker).to_have_count(1)
  at('open-options').click()
  marker.click()
  popup=page.locator('.leaflet-popup-content' if fallback else '.maplibregl-popup-content')
  expect(popup).to_contain_text('42,25 MW')
  expect(popup).to_contain_text('UTC')
  expect(popup).to_contain_text('Não é um ponto de ignição confirmado.')
  at('open-options').click()
  at('show-frp').uncheck();expect(marker).to_have_count(0)
  expect(at('visible-frp-credit')).to_be_hidden()
  state['mode']='unavailable';at('show-frp').check()
  expect(at('frp-status')).to_contain_text('indisponível ou desatualizado')
  expect(at('frp-source-status')).to_contain_text('NOAA-20: Desatualizada')
  assert all(x=='/api/fires/satellite' for x in state['requests']),state
  at('show-frp').uncheck()
  state['mode']='partial'
  at('show-official-fires').check()
  expect(at('official-fire-feed')).to_have_text('1 ocorrência rural publicada.')
  expect(at('operational-fire-status')).to_contain_text('Pontos de início confirmados: fonte confirmada indisponível.')
  expect(at('visible-fogos-credit')).to_be_visible()
  at('open-options').click()
  fire=page.locator('button.official-fire-marker');expect(fire).to_have_count(1)
  fire.click()
  expect(popup).to_contain_text('Localização publicada aproximada da ocorrência, não é uma ignição confirmada.')
  expect(popup).to_contain_text('Fonte: Fogos.pt')
  at('open-options').click();at('show-official-fires').uncheck()
  state['mode']='unavailable';at('show-official-fires').check()
  expect(at('official-fire-feed')).to_contain_text('desatualizada')
  expect(fire).to_have_count(0)
  assert len([x for x in state['requests'] if x=='/api/fires/official'])==2
  assert errors==[],errors
  ctx.close()
  print(('Leaflet' if fallback else 'MapLibre')+': FRP opt-in, NASA visible credit, popup MW/UTC, dedup/expiry, partial/stale; Fogos.pt separate and verified popup, no private input')
 browser.close()
