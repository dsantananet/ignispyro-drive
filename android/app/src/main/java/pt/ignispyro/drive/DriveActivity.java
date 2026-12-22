package pt.ignispyro.drive;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.geojson.Point;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.android.style.layers.SymbolLayer;
import android.graphics.PointF;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.ArrayAdapter;
import android.widget.CheckedTextView;
import android.widget.Toast;
import android.view.View;
import android.view.ViewGroup;
import android.os.Build;
import org.maplibre.android.camera.CameraPosition;
import android.graphics.RectF;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.sources.VectorSource;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Locale;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.RasterLayer;
import org.maplibre.android.style.sources.RasterSource;
import org.maplibre.android.style.sources.TileSet;

import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.LineString;
import static org.maplibre.android.style.layers.PropertyFactory.*;
import android.app.AlertDialog;
import android.widget.ScrollView;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class DriveActivity extends Activity {
    private static final String STREET_STYLE = "https://tiles.openfreemap.org/styles/liberty";
    private static final String WMS = "?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=%s"
        + "&STYLES=&CRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=TRUE";
    private static final String PT = "https://geo.dgterritorio.gov.pt/wms/ortos2025";
    private static final String ES = "https://www.ign.es/wms-inspire/pnoa-ma";
    private static final int NAVY = Color.rgb(10,31,51);
    private MapView mapView;
    private MapLibreMap map;
    private final ExecutorService routes = Executors.newSingleThreadExecutor();
    private Button routeButton, followButton;
    private LinearLayout destinationControls, routeControls, mapPanel;
    private static final int GPS_PERMISSION=482;
    private boolean foreground, tracking, findingOrigin;
    private boolean freeTracking, freeCentered;
    private Button freeButton,recenterButton,vehicleButton,communityLiveButton;
    private boolean freeCommunity;
    private int vehicle;
    private double freeHeading=Double.NaN;
    private final FreeGps freeGps=new FreeGps();
    private static final String[] VEHICLES={"Carro","Mota","Carrinha","Camião"};
    private static final int[] VEHICLE_ART={R.drawable.vehicle_car,R.drawable.vehicle_motorcycle,
        R.drawable.vehicle_van,R.drawable.vehicle_truck};
    private static final int GPS_ORIGIN=GpsDispatch.ORIGIN, GPS_FOLLOW=GpsDispatch.ROUTE,
        GPS_REPORT=GpsDispatch.REPORT, GPS_FREE=GpsDispatch.FREE;
    private final GpsPermissionFlow gpsPermission=new GpsPermissionFlow();
    private final GpsPermissionFlow.Host gpsHost=new GpsPermissionFlow.Host(){
        @Override public void request(){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION},GPS_PERMISSION);}
        @Override public void perform(int action){performGps(action);}
        @Override public void denied(int action){gpsDenied(action);}
    };
    private final Runnable originTimeout=()->{ if(findingOrigin)stopFindingOrigin("GPS não localizado. Toca na partida no mapa."); };
    private Progress gpsProgress;
    private Progress.Point fix;
    private LocationManager gps;
    private final Handler gpsUi=new Handler(Looper.getMainLooper());
    private final Runnable gpsTimeout=()->{
        if(!tracking||!foreground)return;
        fix=null;
        if(recenterButton!=null)recenterButton.setEnabled(false);
        if(map!=null)map.getStyle(this::drawPosition);
        this.routingStatus.setText(freeTracking?"Sem posição GPS recente. Aguarda ao ar livre.":"Sem atualização GPS recente. Instruções em pausa.");
    };
    private final LocationListener listener=new LocationListener() {
        @Override public void onLocationChanged(Location location) { onFix(location); }
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {
            if(tracking) stopFollowing("GPS indisponível. Ativa a localização para iniciar navegação.");
            if(findingOrigin)stopFindingOrigin("GPS indisponível. Toca na partida no mapa.");
        }
        @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
    };
    private Button stepsButton;
    private TextView routingStatus;
    private RouteService.Result currentRoute;
    private LatLng origin, destination;
    private boolean selecting;
    private int routeGeneration;
    private Button hybridButton;
    private TextView notice;
    private boolean hybrid;
    private boolean styleReady;
    private static final String TRAFFIC_ID="ignispyro-traffic";
    private static final String INCIDENT_ID="ignispyro-incidents";
    private boolean showTraffic;
    private Button trafficButton;
    private TextView trafficStatus;
    private final Runnable trafficRefresh = new Runnable() {
        @Override public void run(){
            if(!foreground||!showTraffic)return;
            updateTrafficStatus();
            gpsUi.postDelayed(this,2500);
        }
    };

    private static final String COMMUNITY="ignispyro-community";
    private static final String[] REPORT_TYPES={"accident","jam","hazard","closure"};
    private static final String[] REPORT_NAMES={"Acidente","Engarrafamento","Obstáculo","Corte de estrada"};
    private final ExecutorService communityIo=Executors.newSingleThreadExecutor();
    private java.util.List<CommunityService.Report> reports=new ArrayList<>();
    private boolean selectReportPin, posting, reading;
    private String reportType;
    private LocationManager reportGps;
    private TextView communityStatus;
    private final Runnable reportsTick=new Runnable(){
        @Override public void run(){if(!foreground)return;refreshReports();gpsUi.postDelayed(this,30000);}
    };
    private final Runnable reportGpsTimeout=()->{ stopReportGps(); setCommunityMessage("GPS sem posição precisa. Usa um ponto no mapa."); };
    private final LocationListener reportLocation=new LocationListener(){
        @Override public void onLocationChanged(Location location){acceptReportGps(location);}
        @Override public void onProviderEnabled(String provider){}
        @Override public void onProviderDisabled(String provider){reportGpsTimeout.run();}
        @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        MapLibre.getInstance(this);
        hybrid = saved != null && saved.getBoolean("hybrid");
        showTraffic=saved==null || saved.getBoolean("showTraffic",true);
        vehicle=Math.max(0,Math.min(VEHICLES.length-1,getPreferences(MODE_PRIVATE).getInt("vehicle",0)));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        LinearLayout banner = new LinearLayout(this);
        banner.setBackgroundColor(NAVY);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(10), dp(2), dp(10), dp(2));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ignispyro_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("IGNISPYRO");
        banner.addView(logo, new LinearLayout.LayoutParams(dp(44),dp(36)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ignispyro_drive);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp(32), dp(32));
        iconSize.leftMargin = dp(8);
        banner.addView(icon, iconSize);
        TextView title = new TextView(this);
        title.setText("IGNISPYRO Drive"); title.setTextColor(Color.WHITE);
        title.setTextSize(20); title.setPadding(dp(8),0,0,0);
        banner.addView(title);
        root.addView(banner);

        mapPanel=new LinearLayout(this);
        mapPanel.setOrientation(LinearLayout.VERTICAL);
        mapPanel.setVisibility(android.view.View.GONE);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        mapPanel.addView(controls);
        button(controls,"Ibéria", () -> center(40.0,-5.0,5.0));
        button(controls,"Portugal", () -> center(39.6,-8.0,7.3));
        button(controls,"Espanha", () -> center(40.2,-3.6,7.3));
        hybridButton = button(controls,"Híbrido", () -> {
            hybrid = !hybrid;
            updateBasemap();
        });
        hybridButton.setEnabled(false);

        mapView = new MapView(this);
        mapView.onCreate(saved);
        root.addView(mapView,new LinearLayout.LayoutParams(-1,0,1f));
        notice = new TextView(this);
        notice.setText("A carregar mapa de Portugal e Espanha…");
        notice.setTextSize(12); notice.setPadding(dp(12),dp(3),dp(12),dp(3));
        mapPanel.addView(notice);
        LinearLayout trafficControls=new LinearLayout(this);
        trafficControls.setGravity(Gravity.CENTER_VERTICAL);
        trafficButton=button(trafficControls,showTraffic?"Ocultar trânsito":"Trânsito",this::toggleTraffic);
        trafficButton.setEnabled(false);
        trafficStatus=new TextView(this);
        trafficStatus.setTextSize(12);
        trafficStatus.setText(showTraffic?"A preparar trânsito TomTom":"Trânsito desligado");
        trafficStatus.setPadding(dp(6),0,dp(9),0);
        trafficControls.addView(trafficStatus,new LinearLayout.LayoutParams(0,-2,3f));
        mapPanel.addView(trafficControls);
        LinearLayout communityControls=new LinearLayout(this);
        communityLiveButton=button(communityControls,"Relatos ao vivo",this::toggleFreeCommunity);
        communityLiveButton.setVisibility(android.view.View.GONE);
        communityStatus=new TextView(this);communityStatus.setTextSize(12);
        communityStatus.setText("Relatos comunitários por confirmar");
        communityControls.addView(communityStatus,new LinearLayout.LayoutParams(0,-2,3f));
        mapPanel.addView(communityControls);
        LinearLayout vehicleControls=new LinearLayout(this);
        vehicleButton=button(vehicleControls,"Veículo: "+VEHICLES[vehicle],this::chooseVehicle);
        mapPanel.addView(vehicleControls);
        root.addView(mapPanel);

        routingStatus = new TextView(this);
        routingStatus.setPadding(dp(12),dp(4),dp(12),dp(4));
        routingStatus.setText(BuildConfig.ROUTING_BASE.isEmpty()
            ? "Navegação indisponível: servidor de rotas por configurar."
            : "Escolhe Condução livre ou Navegar.");
        root.addView(routingStatus);
        LinearLayout routing = new LinearLayout(this);
        routing.setGravity(Gravity.CENTER);
        stepsButton = button(routing,"Instruções", this::showSteps);
        stepsButton.setEnabled(false);
        followButton=button(routing,"Iniciar navegação",this::toggleFollowing);
        followButton.setEnabled(false);
        button(routing,"Limpar", this::clearRoute);
        root.addView(routing);
        routeControls=routing;
        routeControls.setVisibility(android.view.View.GONE);
        LinearLayout freeControls=new LinearLayout(this);
        freeButton=button(freeControls,"Condução livre",this::toggleFree);
        routeButton=button(freeControls,"Navegar",this::chooseRoute);routeButton.setEnabled(false);
        recenterButton=button(freeControls,"Recentrar",this::recenterFree);
        Button reportButton=button(freeControls,"Reportar",this::chooseReport);
        reportButton.setMinimumHeight(dp(48));
        button(freeControls,"Menu do mapa",this::toggleMapPanel);
        freeButton.setEnabled(false);recenterButton.setEnabled(false);
        recenterButton.setVisibility(android.view.View.GONE);
        root.addView(freeControls);
        destinationControls=new LinearLayout(this);
        button(destinationControls,"Pesquisar localidade de destino",this::searchDestination);
        destinationControls.setVisibility(android.view.View.GONE);
        root.addView(destinationControls);
        setContentView(root);

        mapView.addOnDidFailLoadingMapListener(error -> {
            styleReady = false;
            hybridButton.setEnabled(false);
            notice.setText("Mapa indisponível. Verifica a ligação à Internet.");
            routingStatus.setText("Mapa indisponível. Verifica a ligação.");
            trafficButton.setEnabled(false);
        });
        mapView.getMapAsync(ready -> {
            map = ready;
            routeButton.setEnabled(RouteService.isValidBase(BuildConfig.ROUTING_BASE));
            freeButton.setEnabled(true);
            map.addOnCameraMoveStartedListener(reason->{
                if(freeTracking && reason==MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE){
                    freeCentered=false;recenterButton.setEnabled(fix!=null);
                }
            });
            map.addOnCameraIdleListener(()->{if(!tracking&&foreground){gpsUi.removeCallbacks(reportsTick);gpsUi.postDelayed(reportsTick,1000);}});
            map.addOnMapClickListener(this::mapClick);
            if (saved == null) center(39.9,-6.8,7.4);
            map.setStyle(new Style.Builder().fromUri(STREET_STYLE), style -> { addOrthophotos(style); drawRoute(style); drawPosition(style);
                trafficButton.setEnabled(RouteService.isValidBase(BuildConfig.ROUTING_BASE));
                if(!trafficButton.isEnabled()) trafficStatus.setText("Trânsito indisponível");
                else applyTraffic(style);
                drawCommunity(style);
                if(foreground){gpsUi.removeCallbacks(reportsTick);gpsUi.post(reportsTick);}
            });
        });
    }
    private int dp(float px) { return Math.round(px * getResources().getDisplayMetrics().density); }
    private Button button(LinearLayout row,String title,Runnable run) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false);
        b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(6),0,dp(6),0);
        b.setOnClickListener(v -> run.run());
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1f));
        return b;
    }
    private void center(double lat,double lon,double zoom) {
        if (map != null) map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(lat,lon),zoom));
    }
    private void addOrthophotos(Style style) {
        // Insert below roads and labels rather than over them.
        String anchor = null;
        for (Layer layer : style.getLayers()) {
            String id = layer.getId();
            if (id.startsWith("waterway") || id.startsWith("road")) { anchor = id; break; }
        }
        // If a remote style changes its ordering, prefer streets to a map with unreadable labels.
        if (anchor == null) {
            notice.setText("Mapa de estrada • Híbrido indisponível");
            return;
        }
        TileSet fallback = new TileSet("2.2.0",
            "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/{z}/{y}/{x}.jpg");
        fallback.setAttribution("Sentinel-2 cloudless - <a href='https://s2maps.eu/'>s2maps.eu</a> by <a href='https://eox.at/'>EOX IT Services GmbH</a> (Contains modified Copernicus Sentinel data 2016), CC BY 4.0");
        fallback.setMinZoom(0f); fallback.setMaxZoom(13f);
        style.addSource(new RasterSource("ortho-eox",fallback,256));
        style.addLayerBelow(new RasterLayer("ortho-eox","ortho-eox").withProperties((hybrid ? visibility(org.maplibre.android.style.layers.Property.VISIBLE) : visibility(org.maplibre.android.style.layers.Property.NONE))),anchor);
        addOrtho(style,"ortho-pt",PT,"Ortos2025-RGB", "Ortofotos: © DGT 2025, CC BY 4.0",anchor);
        addOrtho(style,"ortho-es",ES,"OI.OrthoimageCoverage", "Ortofotos: © Instituto Geográfico Nacional (IGN), CC BY 4.0",anchor);
        styleReady = true;
        hybridButton.setEnabled(true);
        updateBasemap();
    }
    private void addOrtho(Style style,String id,String endpoint,String layer,String attribution,String anchor) {
        TileSet tileSet = new TileSet("2.2.0",endpoint + String.format(java.util.Locale.ROOT,WMS,layer));
        tileSet.setAttribution(attribution);
        tileSet.setMinZoom(5f);
        tileSet.setMaxZoom(18f);
        style.addSource(new RasterSource(id,tileSet,256));
        style.addLayerBelow(new RasterLayer(id,id).withProperties((hybrid ? visibility(org.maplibre.android.style.layers.Property.VISIBLE) : visibility(org.maplibre.android.style.layers.Property.NONE))),anchor);
    }
    private void updateBasemap() {
        if (!styleReady || map == null) return;
        map.getStyle(style -> {
            for (String id : new String[] {"ortho-eox","ortho-pt","ortho-es"}) {
                Layer layer = style.getLayer(id);
                if (layer != null) layer.setProperties((hybrid ? visibility(org.maplibre.android.style.layers.Property.VISIBLE) : visibility(org.maplibre.android.style.layers.Property.NONE)));
            }
            hybridButton.setText(hybrid ? "Estradas" : "Híbrido");
            notice.setText(hybrid ? "Híbrido • Ortofotos DGT/IGN e fundo EOX"
                                  : "Mapa de estrada");
        });
    }
    private void toggleTraffic() {
        if(map==null || !RouteService.isValidBase(BuildConfig.ROUTING_BASE))return;
        showTraffic=!showTraffic;
        trafficButton.setText(showTraffic?"Ocultar trânsito":"Trânsito");
        if(showTraffic&&map.getCameraPosition().zoom<7.0)
            map.animateCamera(CameraUpdateFactory.zoomTo(8.0));
        map.getStyle(this::applyTraffic);
    }
    private void applyTraffic(Style style) {
            if(showTraffic&&style.getSource(TRAFFIC_ID)==null){
                TileSet tiles=new TileSet("2.2.0",BuildConfig.ROUTING_BASE.replaceAll("/+$","")+
                    "/api/traffic/flow/{z}/{x}/{y}.pbf");
                tiles.setMinZoom(7f); tiles.setMaxZoom(17f);
                tiles.setAttribution("© TomTom Traffic");
                style.addSource(new VectorSource(TRAFFIC_ID,tiles));
                // No data is transparent, never green. Supports SDK camelCase and wire snake_case.
                String speed="[\"coalesce\",[\"get\",\"relativeSpeed\"],[\"get\",\"relative_speed\"],-1]";
                String closed="[\"coalesce\",[\"get\",\"roadClosure\"],[\"get\",\"road_closure\"],false]";
                String color="[\"case\",[\"==\","+closed+",true],\"#111111\","+
                    "[\"<=\",[\"number\","+speed+",-1],1],[\"step\",[\"number\","+speed+",-1],\"rgba(0,0,0,0)\",0,\"#CB2222\","+
                    "0.15,\"#E87513\",0.35,\"#D9A700\",0.75,\"#159447\"],\"rgba(0,0,0,0)\"]";
                LineLayer lines=new LineLayer(TRAFFIC_ID,TRAFFIC_ID).withSourceLayer("Traffic flow")
                    .withProperties(lineColor(Expression.raw(color)),lineWidth(3.5f));
                String anchor=null;
                for(Layer candidate:style.getLayers()){
                    if("ignispyro-route".equals(candidate.getId()) || "ignispyro-gps".equals(candidate.getId())){
                        anchor=candidate.getId(); break;
                    }
                    if(candidate instanceof org.maplibre.android.style.layers.SymbolLayer &&
                       (candidate.getId().contains("road")||candidate.getId().contains("place"))){
                        anchor=candidate.getId(); break;
                    }
                }
                if(anchor==null)style.addLayer(lines); else style.addLayerBelow(lines,anchor);
                TileSet incidentTiles=new TileSet("2.2.0",BuildConfig.ROUTING_BASE.replaceAll("/+$","")+
                    "/api/traffic/incidents/{z}/{x}/{y}.pbf");
                incidentTiles.setMinZoom(7f); incidentTiles.setMaxZoom(17f);
                incidentTiles.setAttribution("© TomTom Traffic");
                style.addSource(new VectorSource(INCIDENT_ID,incidentTiles));
                LineLayer incidents=new LineLayer(INCIDENT_ID+"-lines",INCIDENT_ID)
                    .withSourceLayer("Traffic incident flow")
                    .withProperties(lineColor("#943DB6"),lineWidth(2f),lineDasharray(new Float[]{2f,2f}));
                CircleLayer points=new CircleLayer(INCIDENT_ID+"-points",INCIDENT_ID)
                    .withSourceLayer("Traffic incident points").withProperties(circleColor("#943DB6"),
                        circleRadius(5.5f),circleStrokeColor("#FFFFFF"),circleStrokeWidth(1.5f));
                if(anchor==null){ style.addLayer(incidents); style.addLayer(points); }
                else{ style.addLayerBelow(incidents,anchor); style.addLayerBelow(points,anchor); }
            } else if(!showTraffic) {
                if(style.getLayer(TRAFFIC_ID)!=null)style.removeLayer(TRAFFIC_ID);
                if(style.getSource(TRAFFIC_ID)!=null)style.removeSource(TRAFFIC_ID);
                if(style.getLayer(INCIDENT_ID+"-lines")!=null)style.removeLayer(INCIDENT_ID+"-lines");
                if(style.getLayer(INCIDENT_ID+"-points")!=null)style.removeLayer(INCIDENT_ID+"-points");
                if(style.getSource(INCIDENT_ID)!=null)style.removeSource(INCIDENT_ID);
            }
            trafficStatus.setText(showTraffic?"A verificar trânsito":
                "Trânsito desligado");
            gpsUi.removeCallbacks(trafficRefresh);
            if(showTraffic)gpsUi.postDelayed(trafficRefresh,700);
    }
    private void updateTrafficStatus(){
        if(map==null||mapView.getWidth()<=0||mapView.getHeight()<=0)return;
        if(map.getCameraPosition().zoom<7.0){
            trafficStatus.setText("Aproxima o mapa para ver trânsito");
            return;
        }
        try {
            boolean usable=false;
            for(Feature f:map.queryRenderedFeatures(new RectF(0,0,mapView.getWidth(),mapView.getHeight()),TRAFFIC_ID)){
                if(f.properties()==null)continue;
                for(String p:new String[]{"relativeSpeed","relative_speed","roadClosure","road_closure"}){
                    com.google.gson.JsonElement value=f.properties().get(p);
                    if(value==null||!value.isJsonPrimitive())continue;
                    if(p.startsWith("relative")&&value.getAsJsonPrimitive().isNumber()&&
                       value.getAsDouble()>=0&&value.getAsDouble()<=1)usable=true;
                    if(!p.startsWith("relative")&&value.getAsJsonPrimitive().isBoolean()&&value.getAsBoolean())usable=true;
                }
                if(usable)break;
            }
            boolean incidents=!map.queryRenderedFeatures(new RectF(0,0,mapView.getWidth(),mapView.getHeight()),
                INCIDENT_ID+"-lines",INCIDENT_ID+"-points").isEmpty();
            trafficStatus.setText((usable?"TomTom: troços com dados":"Fluxo sem dados nesta vista")+
                (incidents?" • Incidentes assinalados a roxo":" • Incidentes sem dados ou indisponíveis"));
        } catch(RuntimeException ignored){
            trafficStatus.setText("Trânsito indisponível");
        }
    }
    private void setCommunityMessage(String message){if(communityStatus!=null)communityStatus.setText(message);}
    private static String reportName(String type){
        for(int i=0;i<REPORT_TYPES.length;i++)if(REPORT_TYPES[i].equals(type))return REPORT_NAMES[i];
        return "Relato";
    }
    private void chooseReport(){
        if(tracking||selecting){
            String message="Pára em segurança e pausa o GPS ou termina a seleção antes de reportar.";
            setCommunityMessage(message);Toast.makeText(this,message,Toast.LENGTH_LONG).show();return;
        }
        if(posting||map==null)return;
        if(!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){setCommunityMessage("Relatos indisponíveis.");return;}
        selectReportPin=false;
        stopReportGps();
        new AlertDialog.Builder(this).setTitle("Reportar só com o veículo parado")
            .setItems(REPORT_NAMES,(dialog,i)->{
                reportType=REPORT_TYPES[i];
                new AlertDialog.Builder(this).setTitle("Onde aconteceu?")
                    .setItems(new String[]{"Usar posição GPS","Tocar no mapa"},(location,j)->{
                        if(j==0){setCommunityMessage("A obter posição GPS…");requestGps(GPS_REPORT);}
                        else{selectReportPin=true;setCommunityMessage("Toca no mapa para marcar o relato.");
                            Toast.makeText(this,"Toca no mapa para marcar o relato.",Toast.LENGTH_LONG).show();}
                    }).setNegativeButton("Cancelar",null).show();
            }).setNegativeButton("Cancelar",null).show();
    }
    private void startReportGps(){
        reportGps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            if(reportGps==null||!reportGps.isProviderEnabled(LocationManager.GPS_PROVIDER)){reportGpsTimeout.run();return;}
            Location recent=reportGps.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(recent!=null && acceptReportGps(recent))return;
            reportGps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,reportLocation);
            gpsUi.postDelayed(reportGpsTimeout,12000);
        }catch(SecurityException|IllegalArgumentException ex){reportGpsTimeout.run();}
    }
    private boolean acceptReportGps(Location location){
        long age=SystemClock.elapsedRealtime()-location.getElapsedRealtimeNanos()/1_000_000;
        if(!foreground||reportGps==null||tracking||age<0||age>8000||!location.hasAccuracy()||
            !(location.getAccuracy()>0&&location.getAccuracy()<=30))return false;
        stopReportGps();
        if(location.hasSpeed()&&location.getSpeed()>1.5f){
            setCommunityMessage("Só é possível reportar com o veículo parado.");return true;
        }
        confirmReport(location.getLongitude(),location.getLatitude());
        return true;
    }
    private void stopReportGps(){
        gpsUi.removeCallbacks(reportGpsTimeout);
        if(reportGps!=null){try{reportGps.removeUpdates(reportLocation);}catch(SecurityException ignored){}reportGps=null;}
    }
    private void confirmReport(double lon,double lat){
        if(!foreground||tracking||posting||reportType==null)return;
        if(!CommunityService.covered(lon,lat)){setCommunityMessage("Ponto fora da zona de relatos.");return;}
        String type=reportType;
        String pos=String.format(Locale.ROOT,"%.4f, %.4f",lat,lon);
        new AlertDialog.Builder(this).setTitle("Confirmar "+reportName(type).toLowerCase(Locale.ROOT))
            .setMessage("Ponto: "+pos+"\n\nEnvia apenas um tipo de ocorrência e um ponto, sem nome ou conta. Fica público por confirmar até 60 minutos. Envia apenas se estiveres parado.")
            .setPositiveButton("Estou parado: enviar",(d,w)->{
                if(foreground&&!tracking&&!posting)postReport(type,lon,lat);
            }).setNegativeButton("Cancelar",null).show();
    }
    private void postReport(String type,double lon,double lat){
        posting=true;setCommunityMessage("A enviar relato…");
        communityIo.submit(()->{
            try{
                CommunityService.Report r=CommunityService.submit(BuildConfig.ROUTING_BASE,type,lon,lat);
                runOnUiThread(()->{
                    if(isDestroyed())return;posting=false;
                    for(int i=reports.size()-1;i>=0;i--)if(reports.get(i).id.equals(r.id))reports.remove(i);
                    reports.add(r);
                    if(map!=null)map.getStyle(this::drawCommunity);
                    setCommunityMessage("Enviado · por confirmar · até 60 min");
                    if(foreground)Toast.makeText(this,"Enviado. Relato por confirmar.",Toast.LENGTH_LONG).show();
                    gpsUi.removeCallbacks(reportsTick);gpsUi.postDelayed(reportsTick,6000);
                });
            }catch(Exception e){
                runOnUiThread(()->{ if(isDestroyed())return;posting=false;
                    int status=e instanceof CommunityService.ApiError?((CommunityService.ApiError)e).status:0;
                    String message=status==429?"Limite temporário. Tenta mais tarde.":
                        status==422?"Ponto ou tipo de relato não aceite.":"Não foi possível enviar. Tenta mais tarde.";
                    setCommunityMessage(message);
                    if(foreground)Toast.makeText(this,message,Toast.LENGTH_LONG).show();
                });
            }
        });
    }
    private void refreshReports(){
        if(map==null||!foreground)return;
        if((tracking&&!(freeTracking&&freeCommunity))||reading||posting||!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){
            map.getStyle(this::drawCommunity);return;
        }
        map.getStyle(this::drawCommunity);
        LatLng center=map.getCameraPosition().target;
        if(center==null||!CommunityService.covered(center.getLongitude(),center.getLatitude())||map.getCameraPosition().zoom<7.0){
            setCommunityMessage("Aproxima o mapa para ver relatos por confirmar.");
            return;
        }
        LatLng top=map.getProjection().fromScreenLocation(new PointF(0,0));
        LatLng bottom=map.getProjection().fromScreenLocation(new PointF(mapView.getWidth(),mapView.getHeight()));
        double dx=Math.min(1.0,Math.max(0.02,Math.abs(top.getLongitude()-bottom.getLongitude())/2));
        double dy=Math.min(1.0,Math.max(0.02,Math.abs(top.getLatitude()-bottom.getLatitude())/2));
        final double[] bbox=freeTracking?FreeGps.communityArea(center.getLongitude(),center.getLatitude()):new double[]{
            Math.max(-32,center.getLongitude()-dx),Math.max(27,center.getLatitude()-dy),
            Math.min(5,center.getLongitude()+dx),Math.min(45,center.getLatitude()+dy)};
        reading=true;
        communityIo.submit(()->{
            try{
                java.util.List<CommunityService.Report> result=CommunityService.fetch(BuildConfig.ROUTING_BASE,bbox[0],bbox[1],bbox[2],bbox[3],System.currentTimeMillis());
                runOnUiThread(()->{if(isDestroyed())return;reading=false;if(!foreground||(tracking&&!(freeTracking&&freeCommunity)))return;
                    reports=result;
                    map.getStyle(this::drawCommunity);
                    if(!posting&&!selectReportPin)setCommunityMessage(result.isEmpty()?"Sem relatos nesta vista":
                        "Relatos comunitários por confirmar");
                });
            }catch(Exception e1){
                runOnUiThread(()->{if(isDestroyed())return;reading=false;if(!foreground)return;
                    map.getStyle(this::drawCommunity);
                    if(!posting&&!selectReportPin)setCommunityMessage("Relatos indisponíveis nesta vista");
                });
            }
        });
    }
    private void drawCommunity(Style style){
        long now=System.currentTimeMillis();
        ArrayList<Feature> data=new ArrayList<>();
        for(CommunityService.Report r:reports)if(r.expires>now){
            Feature f=Feature.fromGeometry(Point.fromLngLat(r.lon,r.lat));
            f.addStringProperty("type",r.type);f.addStringProperty("label",reportName(r.type)+" · por confirmar");
            f.addNumberProperty("expires",r.expires);
            data.add(f);
        }
        FeatureCollection collection=FeatureCollection.fromFeatures(data);
        GeoJsonSource source=style.getSourceAs(COMMUNITY);
        if(source==null){
            style.addSource(new GeoJsonSource(COMMUNITY,collection));
            style.addLayer(new CircleLayer(COMMUNITY,COMMUNITY).withProperties(circleColor("#1B6180"),
                circleRadius(10f),circleStrokeColor("#FFFFFF"),circleStrokeWidth(2f)));
            style.addLayer(new SymbolLayer(COMMUNITY+"-label",COMMUNITY).withProperties(
                textField(Expression.raw("[\"match\",[\"get\",\"type\"],\"accident\",\"A\",\"jam\",\"E\",\"hazard\",\"O\",\"closure\",\"C\",\"?\"]")),
                textColor("#FFFFFF"),textSize(9f),textAllowOverlap(true),textIgnorePlacement(true)));
        }else source.setGeoJson(collection);
    }
    private boolean showCommunityDetails(LatLng selected){
        if(map==null)return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        for(Feature f:map.queryRenderedFeatures(new RectF(p.x-dp(12),p.y-dp(12),p.x+dp(12),p.y+dp(12)),COMMUNITY)){
            Number expiry=f.getNumberProperty("expires");
            if(expiry==null||expiry.longValue()<=System.currentTimeMillis())continue;
            long minutes=Math.max(1,(expiry.longValue()-System.currentTimeMillis()+59999)/60000);
            new AlertDialog.Builder(this).setTitle(f.getStringProperty("label"))
                .setMessage("Enviado pela comunidade, não confirmado. Expira em cerca de "+minutes+" min. Não altera a rota.")
                .setPositiveButton("Fechar",null).show();
            return true;
        }
        return false;
    }
    private void toggleMapPanel(){
        mapPanel.setVisibility(mapPanel.getVisibility()==android.view.View.VISIBLE?android.view.View.GONE:android.view.View.VISIBLE);
    }
    private void chooseRoute() {
        selectReportPin=false;
        stopReportGps();
        clearRoute();
        routeControls.setVisibility(android.view.View.VISIBLE);
        mapPanel.setVisibility(android.view.View.GONE);
        selecting = true;
        routingStatus.setText("A procurar partida por GPS. Ou toca na partida no mapa.");
        requestGps(GPS_ORIGIN);
    }
    private void clearRoute() {
        ++routeGeneration;
        gpsPermission.cancel();
        stopFindingOrigin(null);
        stopFollowing(null);
        followButton.setEnabled(false);
        routeControls.setVisibility(android.view.View.GONE);
        destinationControls.setVisibility(android.view.View.GONE);
        selecting = false;
        currentRoute = null; origin = null; destination = null;
        stepsButton.setEnabled(false);
        routingStatus.setText(RouteService.isValidBase(BuildConfig.ROUTING_BASE)
            ? "Escolhe Navegar para criar uma rota."
            : "Navegação indisponível: servidor de rotas por configurar.");
        if (map != null) map.getStyle(this::drawRoute);
    }
    private boolean mapClick(LatLng selected) {
        if(selectReportPin){
            selectReportPin=false;
            confirmReport(selected.getLongitude(),selected.getLatitude());
            return true;
        }
        if (!selecting) return showCommunityDetails(selected);
        if (!RouteService.inIberia(selected.getLongitude(),selected.getLatitude())) {
            routingStatus.setText("Seleciona um ponto em Portugal ou Espanha peninsular.");
            return true;
        }
        if (origin == null) {
            gpsPermission.cancel();
            stopFindingOrigin(null);
            origin = selected;
            destinationControls.setVisibility(android.view.View.VISIBLE);
            routingStatus.setText(pointText("Partida",origin) + " • Toca no destino.");
            return true;
        }
        if (origin.equals(selected)) {
            routingStatus.setText("Escolhe um destino diferente da partida.");
            return true;
        }
        destination = selected;
        destinationControls.setVisibility(android.view.View.GONE);
        selecting = false;
        final LatLng a = origin, b = destination;
        final int request = ++routeGeneration;
        routingStatus.setText("A calcular o percurso…");
        routes.submit(() -> {
            try {
                RouteService.Result result = RouteService.fetch(BuildConfig.ROUTING_BASE,
                    a.getLongitude(),a.getLatitude(),b.getLongitude(),b.getLatitude());
                runOnUiThread(() -> {
                    if (isDestroyed() || request != routeGeneration) return;
                    currentRoute = result;
                    gpsProgress=new Progress(result.path,result.maneuvers);
                    followButton.setEnabled(gpsProgress.isUsable());
                    map.getStyle(this::drawRoute);
                    stepsButton.setEnabled(!result.steps.isEmpty());
                    routingStatus.setText(String.format(new java.util.Locale("pt","PT"),
                        "%.1f km • %d min estimados • sem trânsito em tempo real",
                        result.distance / 1000, Math.round(result.duration / 60))+
                        (gpsProgress.isUsable()?" • Toca em Iniciar navegação":" • GPS não disponível para este traçado"));
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (isDestroyed() || request != routeGeneration) return;
                    routingStatus.setText(failure instanceof RouteService.NoRoute
                        ? "Não foi encontrada rota entre estes pontos."
                        : failure instanceof RouteService.Unavailable && ((RouteService.Unavailable)failure).status==429
                        ? "Limite temporário de rotas. Tenta mais tarde."
                        : "Não foi possível calcular a rota. Tenta novamente.");
                });
            }
        });
        return true;
    }
    private void searchDestination(){
        if(!selecting||origin==null)return;
        EditText query=new EditText(this);
        query.setSingleLine(true); query.setHint("Ex.: Guarda, Castelo Branco, Madrid");
        new AlertDialog.Builder(this).setTitle("Destino por localidade")
            .setMessage("Pesquisa offline GeoNames (CC BY 4.0). Não procura moradas completas.")
            .setView(query).setNegativeButton("Cancelar",null)
            .setPositiveButton("Pesquisar",(dialog,which)->showDestinations(query.getText().toString())).show();
    }
    private void showDestinations(String query){
        if(!selecting||origin==null)return;
        String term=searchTerm(query).trim();
        if(term.length()<2){routingStatus.setText("Escreve pelo menos duas letras ou toca no destino no mapa.");return;}
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<LatLng> places=new ArrayList<>();
        try(InputStream input=getResources().openRawResource(R.raw.geo_iberia);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=input.read(buf))!=-1;)bytes.write(buf,0,n);
            JSONArray rows=new JSONArray(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            // Exact names first; preserve the maintained order for matching locality names.
            for(int pass=0;pass<2&&places.size()<10;pass++)for(int i=0;i<rows.length()&&places.size()<10;i++){
                JSONArray row=rows.getJSONArray(i);
                String name=row.getString(0), ascii=row.getString(1), country=row.getString(2);
                if("PT".equals(country)&&"Lisbon".equals(name))name="Lisboa";
                double lon=row.getDouble(3),lat=row.getDouble(4);
                if(!RouteService.inIberia(lon,lat))continue;
                String first=searchTerm(name), second=searchTerm(ascii);
                boolean exact=term.equals(first)||term.equals(second);
                if(pass==0?!exact:exact||(!first.contains(term)&&!second.contains(term)))continue;
                String label=name+" ("+country+")";
                if(labels.contains(label))continue;
                labels.add(label); places.add(new LatLng(lat,lon));
            }
        }catch(Exception e){routingStatus.setText("Pesquisa indisponível. Toca no destino no mapa.");return;}
        if(places.isEmpty()){routingStatus.setText("Localidade não encontrada. Toca no destino no mapa.");return;}
        new AlertDialog.Builder(this).setTitle("Escolhe o destino")
            .setItems(labels.toArray(new String[0]),(dialog,index)->mapClick(places.get(index)))
            .setNegativeButton("Cancelar",null).show();
    }
    private static String searchTerm(String value){
        return Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}+","")
            .toLowerCase(Locale.ROOT);
    }
    private String pointText(String name,LatLng point) {
        return String.format(java.util.Locale.US,"%s %.4f, %.4f",name,point.getLatitude(),point.getLongitude());
    }
    private void drawRoute(Style style) {
        String id = "ignispyro-route";
        GeoJsonSource source = style.getSourceAs(id);
        if (currentRoute == null || freeTracking) {
            if (source != null) {
                style.removeLayer(id);
                style.removeSource(id);
            }
            return;
        }
        Feature feature = Feature.fromGeometry(LineString.fromJson(currentRoute.geometry));
        if (source == null) {
            style.addSource(new GeoJsonSource(id,feature));
            style.addLayer(new LineLayer(id,id).withProperties(lineColor("#155DDC"),
                lineWidth(6f),lineCap(org.maplibre.android.style.layers.Property.LINE_CAP_ROUND),lineJoin(org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND)));
        } else {
            source.setGeoJson(feature);
        }
    }
    private void toggleFollowing() {
        if(tracking){stopFollowing("Seguimento GPS pausado."); return;}
        if(!foreground||currentRoute==null||gpsProgress==null||!gpsProgress.isUsable())return;
        requestGps(GPS_FOLLOW);
    }
    private void requestGps(int action){
        gpsPermission.begin(action,foreground,hasPrecisePermission(),gpsHost);
    }
    private boolean hasPrecisePermission(){
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void resumeGpsPermission(){
        gpsPermission.resume(foreground,hasPrecisePermission(),gpsHost);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==GPS_PERMISSION)gpsPermission.result(foreground,hasPrecisePermission(),gpsHost);
    }
    private void gpsDenied(int action){
        if(action==GPS_REPORT)setCommunityMessage("GPS sem permissão. Reporta com um ponto no mapa.");
        else routingStatus.setText(action==GPS_FREE?"Condução livre requer localização precisa durante a utilização.":
            action==GPS_ORIGIN?"GPS sem permissão. Toca na partida no mapa.":
            "Autoriza a localização precisa durante a utilização para navegar.");
    }
    private void performGps(int action){
        switch(GpsDispatch.select(action,tracking,selecting,origin==null,reportType!=null,
            currentRoute!=null && gpsProgress!=null && gpsProgress.isUsable())){
            case REPORT: startReportGps(); break;
            case ORIGIN: startFindingOrigin(); break;
            case ROUTE: startFollowing(); break;
            case FREE: startFree(); break;
            default: break;
        }
    }
    private void startFindingOrigin(){
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            if(gps==null||!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                stopFindingOrigin("GPS desligado. Toca na partida no mapa.");
                return;
            }
            findingOrigin=true;
            Location recent=gps.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(recent!=null && setGpsOrigin(recent))return;
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,listener);
            gpsUi.postDelayed(originTimeout,15000);
        }catch(SecurityException|IllegalArgumentException ex){
            stopFindingOrigin("GPS indisponível. Toca na partida no mapa.");
        }
    }
    private void stopFindingOrigin(String status){
        if(findingOrigin && gps!=null){
            try{gps.removeUpdates(listener);}catch(SecurityException ignored){}
            gps=null;
        }
        findingOrigin=false;
        gpsUi.removeCallbacks(originTimeout);
        if(status!=null)routingStatus.setText(status);
    }
    private boolean setGpsOrigin(Location location){
        long age=SystemClock.elapsedRealtime()-location.getElapsedRealtimeNanos()/1_000_000;
        if(!foreground||!findingOrigin||!selecting||origin!=null||age<0||age>8000||
           !location.hasAccuracy()||!(location.getAccuracy()>0&&location.getAccuracy()<=30)||
           !RouteService.inIberia(location.getLongitude(),location.getLatitude()))return false;
        origin=new LatLng(location.getLatitude(),location.getLongitude());
        stopFindingOrigin(null);
        center(origin.getLatitude(),origin.getLongitude(),Math.max(9.0,map.getCameraPosition().zoom));
        destinationControls.setVisibility(android.view.View.VISIBLE);
        routingStatus.setText("Partida GPS definida. Toca no destino ou pesquisa uma localidade.");
        return true;
    }
    private void startFollowing(){
        if(!foreground||currentRoute==null) return;
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try {
            if(gps==null||!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                routingStatus.setText("Ativa a localização do telemóvel para seguir a rota.");
                return;
            }
            tracking=true;
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,listener);
            gpsUi.postDelayed(gpsTimeout,8500);
            followButton.setText("Pausar GPS");
            routingStatus.setText("A aguardar posição GPS. Começa junto da partida.");
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch(SecurityException|IllegalArgumentException ex) {
            stopFollowing("GPS indisponível ou localização precisa não autorizada.");
        }
    }
    private void stopFollowing(String status) {
        tracking=false;
        boolean wasFree=freeTracking;
        freeTracking=false;freeCentered=false;freeHeading=Double.NaN;freeGps.reset();
        if(wasFree&&routeControls!=null)routeControls.setVisibility(currentRoute==null?android.view.View.GONE:android.view.View.VISIBLE);
        if(wasFree&&routeButton!=null)routeButton.setVisibility(android.view.View.VISIBLE);
        freeCommunity=false;
        if(communityLiveButton!=null){communityLiveButton.setText("Relatos ao vivo");communityLiveButton.setVisibility(android.view.View.GONE);}
        if(wasFree&&foreground){gpsUi.removeCallbacks(reportsTick);gpsUi.post(reportsTick);}
        if(wasFree&&map!=null)map.getStyle(this::drawRoute);
        if(freeButton!=null)freeButton.setText("Condução livre");
        if(recenterButton!=null){recenterButton.setEnabled(false);recenterButton.setVisibility(android.view.View.GONE);}
        gpsUi.removeCallbacks(gpsTimeout);
        if(gps!=null) {
            try { gps.removeUpdates(listener); } catch(SecurityException ignored) {}
            gps=null;
        }
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(followButton!=null) followButton.setText("Iniciar navegação");
        fix=null;
        if(map!=null)map.getStyle(this::drawPosition);
        if(status!=null&&routingStatus!=null)routingStatus.setText(status);
    }
    private void onFix(Location location){
        if(findingOrigin){setGpsOrigin(location);return;}
        if(freeTracking){onFreeFix(location);return;}
        if(!foreground||!tracking||gpsProgress==null||currentRoute==null)return;
        long fixMs=location.getElapsedRealtimeNanos()/1_000_000;
        long nowMs=SystemClock.elapsedRealtime();
        Progress.Point position=new Progress.Point(location.getLongitude(),location.getLatitude());
        int step=gpsProgress.update(position,location.hasAccuracy()?location.getAccuracy():Double.NaN,fixMs,nowMs);
        if(step==Progress.UNRELIABLE) {
            fix=null;
            map.getStyle(this::drawPosition);
            routingStatus.setText("GPS sem precisão suficiente. Instruções em pausa.");
            return;
        }
        gpsUi.removeCallbacks(gpsTimeout);
        gpsUi.postDelayed(gpsTimeout,Math.max(1,8500-(nowMs-fixMs)));
        boolean firstFix=fix==null;
        fix=position;
        freeHeading=FreeGps.heading(location.hasSpeed()?location.getSpeed():Double.NaN,
            location.hasBearing()?location.getBearing():Double.NaN,headingAccuracy(location));
        map.getStyle(this::drawPosition);
        if(firstFix && step>=0 && map.getCameraPosition().zoom<13.0)
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(position.lat,position.lon),13.0));
        else map.moveCamera(CameraUpdateFactory.newLatLng(new LatLng(position.lat,position.lon)));
        if(step==Progress.OFF_ROUTE) routingStatus.setText("Fora do percurso ou longe da partida. Não há recálculo automático.");
        else if(step==Progress.FINISHED) stopFollowing("Chegaste ao destino.");
        else routingStatus.setText(currentRoute.steps.get(step));
    }
    private void toggleFree(){
        if(freeTracking){stopFollowing("Condução livre parada.");return;}
        if(tracking){routingStatus.setText("Pára a navegação da rota antes de iniciar condução livre.");return;}
        if(selecting){routingStatus.setText("Termina a seleção da rota, ou toca em Limpar, antes de condução livre.");return;}
        selectReportPin=false;stopReportGps();
        requestGps(GPS_FREE);
    }
    private void toggleFreeCommunity(){
        if(!freeTracking)return;
        if(freeCommunity){
            freeCommunity=false;communityLiveButton.setText("Relatos ao vivo");
            setCommunityMessage("Atualização de relatos parada; os existentes expiram.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Relatos ao vivo na zona")
            .setMessage("Com o veículo parado, podes ativar relatos comunitários na condução livre. A pesquisa envia apenas uma área aproximada do mapa; não envia coordenadas GPS exatas ou um trajeto. Os relatos são por confirmar.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Ativar nesta sessão",(dialog,w)->{
                if(!freeTracking||!foreground)return;
                freeCommunity=true;communityLiveButton.setText("Pausar relatos");
                gpsUi.removeCallbacks(reportsTick);gpsUi.post(reportsTick);
            }).show();
    }
    private void startFree(){
        if(!foreground||map==null)return;
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            if(gps==null||!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                routingStatus.setText("Ativa a localização do telemóvel para a condução livre.");return;
            }
            freeTracking=true;freeCentered=true;tracking=true;freeGps.reset();
            freeButton.setText("Parar GPS");
            routeControls.setVisibility(android.view.View.GONE);
            routeButton.setVisibility(android.view.View.GONE);
            recenterButton.setVisibility(android.view.View.VISIBLE);
            mapPanel.setVisibility(android.view.View.GONE);
            communityLiveButton.setVisibility(android.view.View.VISIBLE);
            setCommunityMessage("Relatos ao vivo opcionais durante GPS.");
            map.getStyle(this::drawRoute);
            routingStatus.setText("Condução livre ativa · à espera de GPS preciso. Não precisa de destino.");
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,listener);
            gpsUi.postDelayed(gpsTimeout,8500);
            Location recent=gps.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(recent!=null && FreeGps.precise(recent.hasAccuracy()?recent.getAccuracy():Double.NaN,
                recent.getElapsedRealtimeNanos()/1_000_000,SystemClock.elapsedRealtime()))onFreeFix(recent);
        }catch(SecurityException|IllegalArgumentException ex){
            stopFollowing("GPS indisponível ou localização precisa não autorizada.");
        }
    }
    private void onFreeFix(Location location){
        if(!foreground||!freeTracking||map==null)return;
        long stamp=location.getElapsedRealtimeNanos()/1_000_000;
        long now=SystemClock.elapsedRealtime();
        if(freeGps.alreadySeen(stamp))return;
        if(!freeGps.accept(location.getLongitude(),location.getLatitude(),
            location.hasAccuracy()?location.getAccuracy():Double.NaN,stamp,now)){
            fix=null;recenterButton.setEnabled(false);
            map.getStyle(this::drawPosition);
            routingStatus.setText(location.hasAccuracy()&&location.getAccuracy()>35?
                "GPS recebido com precisão de ±"+Math.round(location.getAccuracy())+" m. Aguarda melhor sinal.":
                "Sem posição GPS recente ou válida. Aguarda melhor sinal.");
            return;
        }
        fix=new Progress.Point(location.getLongitude(),location.getLatitude());
        freeHeading=FreeGps.heading(location.hasSpeed()?location.getSpeed():Double.NaN,
            location.hasBearing()?location.getBearing():Double.NaN,headingAccuracy(location));
        map.getStyle(this::drawPosition);
        gpsUi.removeCallbacks(gpsTimeout);
        gpsUi.postDelayed(gpsTimeout,Math.max(1,8500-(now-stamp)));
        recenterButton.setEnabled(!freeCentered);
        if(freeCentered)moveFreeCamera();
        routingStatus.setText(String.format(new Locale("pt","PT"),"Condução livre · GPS ±%d m%s",
            Math.round(location.getAccuracy()),freeCentered?"":" · mapa livre"));
    }
    private static double headingAccuracy(Location location){
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O&&location.hasBearingAccuracy())
            return location.getBearingAccuracyDegrees();
        return Double.NaN;
    }
    private void recenterFree(){
        if(!freeTracking||fix==null)return;
        freeCentered=true;recenterButton.setEnabled(false);moveFreeCamera();
    }
    private void moveFreeCamera(){
        if(map==null||fix==null)return;
        CameraPosition current=map.getCameraPosition();
        CameraPosition.Builder next=new CameraPosition.Builder(current)
            .target(new LatLng(fix.lat,fix.lon)).zoom(Math.max(14.5,current.zoom));
        if(!Double.isNaN(freeHeading))next.bearing(freeHeading);
        map.moveCamera(CameraUpdateFactory.newCameraPosition(next.build()));
    }
    private void chooseVehicle(){
        ArrayAdapter<String> rows=new ArrayAdapter<String>(this,android.R.layout.select_dialog_singlechoice,VEHICLES){
            @Override public View getView(int index,View recycled,ViewGroup parent){
                View row=super.getView(index,recycled,parent);
                if(row instanceof CheckedTextView){
                    Drawable art=getDrawable(VEHICLE_ART[index]);
                    if(art!=null){
                        art.setBounds(0,0,dp(34),dp(34));
                        ((CheckedTextView)row).setCompoundDrawablesRelative(art,null,null,null);
                        ((CheckedTextView)row).setCompoundDrawablePadding(dp(12));
                        row.setMinimumHeight(dp(52));
                    }
                }
                return row;
            }
        };
        new AlertDialog.Builder(this).setTitle("Veículo no mapa (só ícone)")
            .setSingleChoiceItems(rows,vehicle,(dialog,index)->{
                vehicle=index;vehicleButton.setText("Veículo: "+VEHICLES[vehicle]);
                getPreferences(MODE_PRIVATE).edit().putInt("vehicle",vehicle).apply();
                if(map!=null)map.getStyle(this::drawPosition);
                dialog.dismiss();
            }).setNegativeButton("Fechar",null).show();
    }
    private Bitmap vehicleIcon(int type){
        Bitmap icon=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        Drawable art=getDrawable(VEHICLE_ART[type]);
        if(art!=null){art.setBounds(0,0,64,64);art.draw(new Canvas(icon));}
        return icon;
    }
    private void drawPosition(Style style) {
        String id="ignispyro-gps";
        GeoJsonSource source=style.getSourceAs(id);
        if(fix==null) {
            if(source!=null){if(style.getLayer(id+"-vehicle")!=null)style.removeLayer(id+"-vehicle");style.removeLayer(id);style.removeSource(id);}
            return;
        }
        Feature feature=Feature.fromGeometry(Point.fromLngLat(fix.lon,fix.lat));
        if(source==null){
            style.addSource(new GeoJsonSource(id,feature));
            style.addLayer(new CircleLayer(id,id).withProperties(circleColor("#1F78FF"),circleRadius(8f),
                circleStrokeColor("#FFFFFF"),circleStrokeWidth(3f)));
        } else source.setGeoJson(feature);
        String vehicleId=id+"-vehicle";
        if(tracking){
            for(int index=0;index<VEHICLES.length;index++)if(style.getImage("drive-vehicle-"+index)==null)
                style.addImage("drive-vehicle-"+index,vehicleIcon(index));
            Layer marker=style.getLayer(vehicleId);
            boolean oriented=!Double.isNaN(freeHeading);
            org.maplibre.android.style.layers.PropertyValue<String> alignment=oriented
                ?iconRotationAlignment(org.maplibre.android.style.layers.Property.ICON_ROTATION_ALIGNMENT_MAP)
                :iconRotationAlignment(org.maplibre.android.style.layers.Property.ICON_ROTATION_ALIGNMENT_VIEWPORT);
            if(marker==null)style.addLayer(new SymbolLayer(vehicleId,id).withProperties(
                iconImage("drive-vehicle-"+vehicle),iconSize(0.56f),iconAllowOverlap(true),iconIgnorePlacement(true),
                alignment,iconRotate(oriented?(float)freeHeading:0f)));
            else marker.setProperties(iconImage("drive-vehicle-"+vehicle),alignment,
                iconRotate(oriented?(float)freeHeading:0f));
        }else if(style.getLayer(vehicleId)!=null)style.removeLayer(vehicleId);
    }
    private void showSteps() {
        if (currentRoute == null) return;
        TextView list = new TextView(this);
        list.setPadding(dp(24),dp(12),dp(24),dp(12));
        list.setTextSize(16);
        list.setText(android.text.TextUtils.join("\n\n",currentRoute.steps));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        new AlertDialog.Builder(this).setTitle("Instruções do percurso")
            .setView(scroll).setPositiveButton("Fechar",null).show();
    }
    @Override public void onStart(){ super.onStart(); mapView.onStart(); }
    @Override public void onResume(){ super.onResume(); foreground=true; mapView.onResume(); resumeGpsPermission(); gpsUi.removeCallbacks(reportsTick); gpsUi.post(reportsTick); if(showTraffic)gpsUi.post(trafficRefresh); }
    @Override public void onPause(){ foreground=false; stopReportGps(); selectReportPin=false; gpsUi.removeCallbacks(reportsTick); stopFindingOrigin(null); gpsUi.removeCallbacks(trafficRefresh); if(tracking)stopFollowing(freeTracking?"Condução livre parada. Toca para retomar.":"Seguimento em pausa. Toca em Iniciar navegação para retomar."); mapView.onPause(); super.onPause(); }
    @Override public void onStop(){ mapView.onStop(); super.onStop(); }
    @Override public void onDestroy(){ ++routeGeneration; routes.shutdownNow(); communityIo.shutdownNow(); mapView.onDestroy(); super.onDestroy(); }
    @Override public void onLowMemory(){ super.onLowMemory(); mapView.onLowMemory(); }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out); mapView.onSaveInstanceState(out); out.putBoolean("hybrid",hybrid); out.putBoolean("showTraffic",showTraffic);
    }
}
