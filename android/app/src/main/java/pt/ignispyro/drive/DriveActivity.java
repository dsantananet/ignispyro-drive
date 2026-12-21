package pt.ignispyro.drive;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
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

public final class DriveActivity extends Activity {
    private static final String STREET_STYLE = "https://tiles.openfreemap.org/styles/liberty";
    private static final String WMS = "?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=%s"
        + "&STYLES=&CRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=TRUE";
    private static final String PT = "https://cartografia.dgterritorio.gov.pt/wms/ortos2025";
    private static final String ES = "https://www.ign.es/wms-inspire/pnoa-ma";
    private static final int NAVY = Color.rgb(10,31,51);
    private MapView mapView;
    private MapLibreMap map;
    private EditText destination;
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

        destination = new EditText(this);
        destination.setSingleLine(true);
        destination.setHint("Destino para navegação externa");
        destination.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        destination.setOnEditorActionListener((view,action,event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                navigate(false); return true;
            }
            return false;
        });
        root.addView(destination,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout routing = new LinearLayout(this);
        routing.setGravity(Gravity.CENTER);
        button(routing,"Abrir no Waze", () -> navigate(true));
        button(routing,"Abrir no Maps", () -> navigate(false));
        root.addView(routing);
        setContentView(root);

        mapView.addOnDidFailLoadingMapListener(error -> {
            styleReady = false;
            hybridButton.setEnabled(false);
            notice.setText("Mapa indisponível. Verifica a ligação à Internet.");
        });
        mapView.getMapAsync(ready -> {
            map = ready;
            if (saved == null) center(40.0,-5.0,5.0);
            map.setStyle(new Style.Builder().fromUri(STREET_STYLE), this::addOrthophotos);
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
        style.addLayerBelow(new RasterLayer(id,id),anchor);
    }
    private void updateBasemap() {
        if (!styleReady || map == null) return;
        map.getStyle(style -> {
            for (String id : new String[] {"ortho-pt","ortho-es"}) {
                Layer layer = style.getLayer(id);
                if (layer != null) layer.setProperties(org.maplibre.android.style.layers.PropertyFactory.visibility(
                    hybrid ? org.maplibre.android.style.layers.Property.VISIBLE : org.maplibre.android.style.layers.Property.NONE));
            }
            hybridButton.setText(hybrid ? "Estradas" : "Híbrido");
            notice.setText(hybrid ? "Híbrido • Ortofotos DGT/IGN • Sem trânsito em tempo real"
                                  : "Mapa de estrada • Sem trânsito em tempo real");
        });
    }
    private void navigate(boolean waze) {
        String query = destination.getText().toString().trim();
        if (query.isEmpty()) { destination.setError("Indica o destino"); return; }
        InputMethodManager keyboard = (InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(destination.getWindowToken(),0);
        Uri uri = waze ? Uri.parse("https://waze.com/ul").buildUpon()
                        .appendQueryParameter("q",query).appendQueryParameter("navigate","yes")
                        .appendQueryParameter("utm_source","IgnisPyroDrive").build()
                       : Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                        .appendQueryParameter("api","1").appendQueryParameter("destination",query)
                        .appendQueryParameter("travelmode","driving").build();
        try { startActivity(new Intent(Intent.ACTION_VIEW,uri)); }
        catch (ActivityNotFoundException error) {
            Toast.makeText(this,"Não há aplicação para abrir a rota.",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onStart(){ super.onStart(); mapView.onStart(); }
    @Override public void onResume(){ super.onResume(); mapView.onResume(); }
    @Override public void onPause(){ mapView.onPause(); super.onPause(); }
    @Override public void onStop(){ mapView.onStop(); super.onStop(); }
    @Override public void onDestroy(){ mapView.onDestroy(); super.onDestroy(); }
    @Override public void onLowMemory(){ super.onLowMemory(); mapView.onLowMemory(); }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out); mapView.onSaveInstanceState(out); out.putBoolean("hybrid",hybrid);
    }
}
