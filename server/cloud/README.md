# IGNISPYRO Drive: cloud-only data services

Development candidate, not deployed. A same-origin Cloudflare Worker serves the PWA and proxies routes and traffic; no dependency on Torre or the NAS. This branch neither configures a TomTom account nor makes provider requests.

## Deployment gates

- Confirm in MyTomTom that the **IGNISPYRO Freemium** key has Routing API Orbis v3 and Traffic API Orbis v2 enabled and enough shared project/account allowance. Freemium is a monthly per-API allowance that blocks requests once used; do not upgrade or enable paid balance. The Worker ceilings below are independent safety limits, not the account allowance. Check the Analytics page for other jobs sharing the key; lower the ceilings if necessary.
- Confirm that the applicable rights allow traffic overlay on the base map actually selected in DRIVE (including OSM / external imagery), client use and any CDN caching. Keep TomTom attribution and all base-map attribution visible, and do not enable edge caching unless explicitly permitted. Do not retain or redistribute raw traffic data or route logs.
- Keep secrets out of Git, JS, APKs and URLs. After deployment authorization, enter `TOMTOM_API_KEY` as a Cloudflare Worker secret through the approved Cloudflare UI or interactive `wrangler secret put TOMTOM_API_KEY`. Optional `TOMTOM_TRAFFIC_API_KEY` can isolate a separate authorised Traffic key; otherwise both APIs use `TOMTOM_API_KEY`. Do not include full request parameters/body in logs; route endpoints transmit rounded coordinates to TomTom only when requested.
- Confirm active domain ownership and explicit production deployment approval. Bind `PUBLIC_ORIGIN` to the final HTTPS origin; attach the SQLite Durable Object and edge rate limiter. No provider/auth checks were performed from this branch. Before public activation, exercise the authorised scope on staging with known Lisbon–Madrid geometry, live traffic in the ETA, and actual vector traffic near Lisbon/Madrid plus a closure if present.

## API and limits

- `POST /api/route` accepts JSON `{start:[longitude,latitude],end:[longitude,latitude]}` with the exact `Origin` header and Cloudflare's edge client-IP metadata. Sends one POST to [Orbis Routing v3](https://docs.tomtom.com/routing-api/documentation/tomtom-orbis-maps/v3/calculate-route) with car, fastest, live traffic, [guidance](https://docs.tomtom.com/routing-api/documentation/tomtom-orbis-maps/v3/guidance-instructions), IPA and Portuguese (Portugal). Shape used by the PWA is unchanged: `code: "Ok"`, one route, metres/seconds, GeoJSON LineString and one leg with OSRM-style maneuver entries. Metadata `provider: "tomtom", liveTraffic: true` means traffic was requested in route calculation, not that any specific road segment was measured or closure known. TomTom Maps v1 uses a different path, coordinate order and schema and is **not** tried automatically.
- Authorised optional OSRM fallback requires all of `OSRM_FALLBACK=enabled`, an organisation-controlled HTTPS `OSRM_BASE`, and secret `OSRM_ACCESS_TOKEN`; it is never used for a genuine TomTom no-route/matching failure or a local quota refusal. No public demo servers. Fallback returns `provider: "osrm", liveTraffic: false`; display this explicitly before enabling it in production. OSRM may be unaware of current incidents. Disable fallback unless the client can adequately distinguish this reduced mode.
- Android legacy prototypes that call raw `/route/v1/driving/…` must be changed to send the same `/api/route` POST; HTTP raw OSRM endpoints are not exposed. The existing MapKit iOS version is separate. This patch changes the Worker, not the clients.
- `GET /api/traffic/flow/{z}/{x}/{y}.pbf` proxies [Orbis v2 Vector Flow Tiles](https://docs.tomtom.com/traffic-api/documentation/tomtom-orbis-maps/v2/traffic-flow/vector-flow-tiles), layer `Traffic flow`: `relative_speed` ranges 0–1 relative to free flow; boolean `road_closure=true` is a closure. Missing flow data is not free traffic. Do not use the TomTom Maps legacy field `traffic_level` or infer delay in seconds from these tiles.
- `GET /api/traffic/incidents/{z}/{x}/{y}.pbf` proxies [Orbis v2 Vector Incident Tiles](https://docs.tomtom.com/traffic-api/documentation/tomtom-orbis-maps/v2/traffic-incidents/vector-incident-tiles), layers `Traffic incident flow` and `Traffic incident points`. Uses the `timeValidity(present)` attributes filter and `icon_category`, `magnitude_of_delay` and `delay_in_seconds` tags. `icon_category=roadClosed` is a complete closure report; `laneClosed` is not. Neither empty tiles nor failures imply roads are open. Adding the incident URL/layers to the map UI is separate.
- Endpoint zooms 7–17 and approved regional bounding boxes (mainland Iberia, Azores, Madeira and Canaries). An atomic monthly UTC counter reserves each provider call before contact, including failed provider attempts; prospective budgets: 18,000 TomTom routes, 18,000 authorised OSRM fallback routes, 130,000 flow tiles, 50,000 incident tiles. Flow/incident share the product traffic allowance at TomTom, despite independent Worker counters. Cloudflare local per-client rate-limiter is additional; no vendor billing writes. A quota/binding failure hard-fails.
- Only honour upstream cache policy. Private/uncacheable provider results do not enter shared edge cache; eligible public tiles are edge-cached at most 60 s and only if `TOMTOM_EDGE_CACHE=granted`; cache keyed by endpoint type and z/x/y. Routing is never cached. No background prefetch.
- [Official TomTom Freemium plan notes](https://docs.tomtom.com/platform/documentation/my-tomtom/plans-balance-and-top-ups).

## Verify without credentials

```sh
node server/cloud/qa.mjs
# Optional: run the existing PWA's actual fetchRoute normalization against the Worker with stub provider
DRIVE_ROUTE_CLIENT=/path/to/PWA/dist/routing.mjs node server/cloud/qa.mjs
```

These tests verify the Worker fetch entry point, request schemas/headers, OSRM response shape and manoeuvres, isolated quotas, cache separation, key redaction, and failover. They don't verify real provider entitlement or geography, browser tile interactivity, Cloudflare deployment, billing or physical devices.

## Fora deste candidato

- Incêndios ativos: não publicar SGIF interno, pontos de ignição privados ou dados de terceiros sem autorização específica. Nenhuma fonte de incêndios foi ligada. Distinguir «sem dados» de «zero ocorrências» e mostrar a origem/hora de atualização.
- Atualizações: manter a revalidação dos recursos do front-end e nunca forçar um reload durante a navegação. Android e iPhone devem usar distribuição assinada por canal aprovado (teste interno Google Play/TestFlight), não atualização silenciosa por URL.
- O domínio/segredos estão fora deste repositório, e o GitHub Actions apenas testa e empacota. Rever também as quotas do Cloudflare.
