package pt.ignispyro.drive;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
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
    private Button routeButton;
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

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        MapLibre.getInstance(this);
        hybrid = saved != null && saved.getBoolean("hybrid");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        LinearLayout banner = new LinearLayout(this);
        banner.setBackgroundColor(NAVY);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(12), dp(6), dp(12), dp(6));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ignispyro_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("IGNISPYRO");
        banner.addView(logo, new LinearLayout.LayoutParams(dp(54),dp(45)));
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

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        root.addView(controls);
        button(controls,"Ibéria", () -> center(40.0,-5.0,5.0));
        button(controls,"Portugal", () -> center(39.6,-8.0,6.2));
        button(controls,"Espanha", () -> center(40.2,-3.6,5.9));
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
        root.addView(notice);

        routingStatus = new TextView(this);
        routingStatus.setPadding(dp(12),dp(4),dp(12),dp(4));
        routingStatus.setText(BuildConfig.ROUTING_BASE.isEmpty()
            ? "Navegação indisponível: servidor de rotas por configurar."
            : "Planeia um percurso rodoviário dentro da aplicação.");
        root.addView(routingStatus);
        LinearLayout routing = new LinearLayout(this);
        routing.setGravity(Gravity.CENTER);
        routeButton = button(routing,"Nova rota", this::chooseRoute);
        routeButton.setEnabled(false);
        stepsButton = button(routing,"Instruções", this::showSteps);
        stepsButton.setEnabled(false);
        button(routing,"Limpar", this::clearRoute);
        root.addView(routing);
        setContentView(root);

        mapView.addOnDidFailLoadingMapListener(error -> {
            styleReady = false;
            hybridButton.setEnabled(false);
            notice.setText("Mapa indisponível. Verifica a ligação à Internet.");
        });
        mapView.getMapAsync(ready -> {
            map = ready;
            routeButton.setEnabled(RouteService.isValidBase(BuildConfig.ROUTING_BASE));
            map.addOnMapClickListener(this::mapClick);
            if (saved == null) center(40.0,-5.0,5.0);
            map.setStyle(new Style.Builder().fromUri(STREET_STYLE), style -> { addOrthophotos(style); drawRoute(style); });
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
            notice.setText("Mapa de estrada • Híbrido indisponível • Sem trânsito em tempo real");
            return;
        }
        TileSet fallback = new TileSet("2.2.0",
            "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/{z}/{y}/{x}.jpg");
        fallback.setAttribution("Sentinel-2 cloudless - <a href='https://s2maps.eu/'>s2maps.eu</a> by <a href='https://eox.at/'>EOX IT Services GmbH</a> (Contains modified Copernicus Sentinel data 2016 &amp; 2017), CC BY 4.0");
        fallback.setMinZoom(0f); fallback.setMaxZoom(13f);
        style.addSource(new RasterSource("ortho-eox",fallback,256));
        style.addLayerBelow(new RasterLayer("ortho-eox","ortho-eox").withProperties(visibility(hybrid ? "visible" : "none")),anchor);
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
        style.addLayerBelow(new RasterLayer(id,id).withProperties(visibility(hybrid ? "visible" : "none")),anchor);
    }
    private void updateBasemap() {
        if (!styleReady || map == null) return;
        map.getStyle(style -> {
            for (String id : new String[] {"ortho-eox","ortho-pt","ortho-es"}) {
                Layer layer = style.getLayer(id);
                if (layer != null) layer.setProperties(org.maplibre.android.style.layers.PropertyFactory.visibility(
                    hybrid ? org.maplibre.android.style.layers.Property.VISIBLE : org.maplibre.android.style.layers.Property.NONE));
            }
            hybridButton.setText(hybrid ? "Estradas" : "Híbrido");
            notice.setText(hybrid ? "Híbrido • Ortofotos DGT/IGN e fundo EOX • Sem trânsito em tempo real"
                                  : "Mapa de estrada • Sem trânsito em tempo real");
        });
    }
    private void chooseRoute() {
        clearRoute();
        selecting = true;
        routingStatus.setText("Toca no mapa para marcar o ponto de partida.");
    }
    private void clearRoute() {
        ++routeGeneration;
        selecting = false;
        currentRoute = null; origin = null; destination = null;
        stepsButton.setEnabled(false);
        routingStatus.setText(RouteService.isValidBase(BuildConfig.ROUTING_BASE)
            ? "Escolhe Nova rota para começar."
            : "Navegação indisponível: servidor de rotas por configurar.");
        if (map != null) map.getStyle(this::drawRoute);
    }
    private boolean mapClick(LatLng selected) {
        if (!selecting) return false;
        if (!RouteService.inIberia(selected.getLongitude(),selected.getLatitude())) {
            routingStatus.setText("Seleciona um ponto em Portugal ou Espanha peninsular.");
            return true;
        }
        if (origin == null) {
            origin = selected;
            routingStatus.setText(pointText("Partida",origin) + " • Toca no destino.");
            return true;
        }
        if (origin.equals(selected)) {
            routingStatus.setText("Escolhe um destino diferente da partida.");
            return true;
        }
        destination = selected;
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
                    map.getStyle(this::drawRoute);
                    stepsButton.setEnabled(!result.steps.isEmpty());
                    routingStatus.setText(String.format(new java.util.Locale("pt","PT"),
                        "%.1f km • %d min estimados • sem trânsito em tempo real",
                        result.distance / 1000, Math.round(result.duration / 60)));
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (isDestroyed() || request != routeGeneration) return;
                    routingStatus.setText(failure instanceof RouteService.NoRoute
                        ? "Não foi encontrada rota entre estes pontos."
                        : "Não foi possível calcular a rota. Tenta novamente.");
                });
            }
        });
        return true;
    }
    private String pointText(String name,LatLng point) {
        return String.format(java.util.Locale.US,"%s %.4f, %.4f",name,point.getLatitude(),point.getLongitude());
    }
    private void drawRoute(Style style) {
        String id = "ignispyro-route";
        GeoJsonSource source = style.getSourceAs(id);
        if (currentRoute == null) {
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
                lineWidth(6f),lineCap("round"),lineJoin("round")));
        } else {
            source.setGeoJson(feature);
        }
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
    @Override public void onResume(){ super.onResume(); mapView.onResume(); }
    @Override public void onPause(){ mapView.onPause(); super.onPause(); }
    @Override public void onStop(){ mapView.onStop(); super.onStop(); }
    @Override public void onDestroy(){ ++routeGeneration; routes.shutdownNow(); mapView.onDestroy(); super.onDestroy(); }
    @Override public void onLowMemory(){ super.onLowMemory(); mapView.onLowMemory(); }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out); mapView.onSaveInstanceState(out); out.putBoolean("hybrid",hybrid);
    }
}
