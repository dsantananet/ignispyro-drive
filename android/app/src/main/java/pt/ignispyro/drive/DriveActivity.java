package pt.ignispyro.drive;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.widget.CheckBox;
import android.view.Window;
import android.view.WindowManager;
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
import android.graphics.Paint;
import android.graphics.Path;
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
import android.widget.FrameLayout;
import android.widget.ImageButton;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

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
    private HoldMapView mapView;
    private static final String MAP_SEARCH_PIN="ignispyro-local-search-pin";
    private SearchPoint selectedSearchPoint;
    private String selectedSearchLabel;
    private final ExecutorService addressIo=Executors.newSingleThreadExecutor();
    private int addressGeneration;
    private LinearLayout chromeRoot;
    private FrameLayout mapStage;
    private LinearLayout mapActions;
    private LinearLayout mapLeftActions;
    private AlertDialog feedbackDialog;
    private final ExecutorService feedbackIo=Executors.newSingleThreadExecutor();
    private boolean feedbackSending;
    private Button updateButton, updateOptionsButton;
    private UpdateFeature updateFeature;
    private ImageButton gpsOverlay;
    private Dialog reportSheet;
    private android.widget.ImageView vehicleOverlay;
    private int overlayVehicle=-1;
    private boolean miniMap,mapResumed;
    private final java.util.IdentityHashMap<View,Integer> miniHidden=new java.util.IdentityHashMap<>();
    private static final int[] VEHICLE_FALLBACK={R.drawable.vehicle_car,R.drawable.vehicle_motorcycle,
        R.drawable.vehicle_van,R.drawable.vehicle_truck};
    private MapLibreMap map;
    private final ExecutorService routes = Executors.newSingleThreadExecutor();
    private Button routeButton, followButton;
    private ImageButton speakerButton;
    private Button voiceLanguageButton;
    private final VoiceGuidance voicePolicy=new VoiceGuidance();
    private android.speech.tts.TextToSpeech speech;
    private boolean voiceEnabled,speechInitialized,speechInitFinished,speechReady;
    private String voiceLanguage=VoiceGuidance.PT;
    private int announcementId;
    private long routeReadyAt;
    private LinearLayout destinationControls, routeControls, mapPanel;
    private Dialog mapOptions;
    private static final int GPS_PERMISSION=482;
    private boolean foreground, tracking, findingOrigin;
    private boolean freeTracking;
    private Button freeButton,vehicleButton,communityLiveButton;
    private final FollowCamera followCamera=new FollowCamera();
    private FavoriteBook favorites;
    private Dialog favoriteDialog;
    private FavoriteAccountFeature accountFavorites;
    private PrivatePoiFeature privatePoi;
    private static final String PRIVATE_POI="ignispyro-private-poi";
    private ImageButton accountHeader;
    private AccountProfile accountProfile;
    private int cloudAvatar=AvatarSyncService.NONE;
    private final AccountMapState accountMap=new AccountMapState();
    private final Runnable expireAccountMap=this::hideAccountMap;
    private static final String ACCOUNT_FAVORITES="ignispyro-account-favorites";
    private LinearLayout favoritesRows;
    private TextView etaStatusView;
    private CheckBox autoEtaCheck;
    private int favoritePin=-1;
    private String favoritePinName,etaStatus="Tempos ainda não atualizados.";
    private LatLng favoriteTarget;
    private boolean favoriteAutoGuide,autoEta,etaOpened,etaBusy;
    private volatile long etaGeneration;
    private final ExecutorService etaIo=Executors.newSingleThreadExecutor();
    private LocationManager etaManager;
    private RouteService.CancelRoute etaCancel;
    private final String[] etaFail=new String[FavoriteBook.CAPACITY];
    private final long[] etaTime=new long[FavoriteBook.CAPACITY];
    private final int[] etaMinutes=new int[FavoriteBook.CAPACITY];
    private final boolean[] etaTraffic=new boolean[FavoriteBook.CAPACITY];
    private final Runnable etaTimeout=()->{
        stopEtaLocation();etaBusy=false;
        etaMessage("Sem posição GPS recente. Tenta ao ar livre.");
    };
    private final LocationListener etaListener=new LocationListener(){
        @Override public void onLocationChanged(Location location){captureEtaOrigin(location);}
        @Override public void onProviderEnabled(String provider){}
        @Override public void onProviderDisabled(String provider){etaTimeout.run();}
        @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    };
    private final Runnable favoritePinTimeout=()->{
        if(favoritePin>=0){favoritePin=-1;voiceToast("Seleção expirada. Abre Favoritos novamente.");}
    };
    private long routeGpsStamp;
    private final FollowCamera.Surface cameraSurface=new FollowCamera.Surface(){
        public double zoom(){return map.getCameraPosition().zoom;}
        public double bearing(){return map.getCameraPosition().bearing;}
        public int width(){return mapStage.getWidth();}
        public int height(){return mapStage.getHeight();}
        public void move(FollowCamera.Frame frame){
            CameraPosition next=new CameraPosition.Builder(map.getCameraPosition())
                .target(new LatLng(frame.lat,frame.lon)).zoom(frame.zoom)
                .bearing(frame.bearing).padding(frame.padding).build();
            map.moveCamera(CameraUpdateFactory.newCameraPosition(next));
        }
    };
    private boolean freeCommunity;
    private int vehicle;
    private double freeHeading=Double.NaN;
    private final FreeGps freeGps=new FreeGps();
    private static final String[] VEHICLES={"Carro","Mota","Carrinha","Camião"};
    private static final int[] VEHICLE_ART={R.raw.vehicle36_car,R.raw.vehicle36_motorcycle,
        R.raw.vehicle36_van,R.raw.vehicle36_truck};
    private final Bitmap[] spriteBitmaps=new Bitmap[4];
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
    private static final int APPROX_MARKER=-2;
    private final ApproxPosition approximate=new ApproxPosition();
    private ApproxPosition.Sample lastApproxCamera;
    private final Runnable approxTick=this::refreshApproximation;
    private final LocationListener approximateListener=new LocationListener(){
        @Override public void onLocationChanged(Location location){
            if(!tracking||!navigationVisible())return;
            int source=LocationManager.NETWORK_PROVIDER.equals(location.getProvider())?
                ApproxPosition.NETWORK:ApproxPosition.FUSED;
            offerApproximate(location,source);
        }
        @Override public void onProviderEnabled(String provider){}
        @Override public void onProviderDisabled(String provider){
            approximate.remove(LocationManager.NETWORK_PROVIDER.equals(provider)?
                ApproxPosition.NETWORK:ApproxPosition.FUSED);
            lastApproxCamera=null;
            if(tracking&&fix==null)refreshApproximation();
        }
        @Override public void onStatusChanged(String provider,int status,Bundle extras){}
    };
    private final Runnable gpsTimeout=()->{
        if(!tracking||!navigationVisible())return;
        pauseVoice();
        fix=null;
        followCamera.lost();
        lastApproxCamera=null;
        refreshApproximation();
    };
    private final LocationListener listener=new LocationListener() {
        @Override public void onLocationChanged(Location location) { onFix(location); }
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {
            if(tracking){
                pauseVoice();
                fix=null;lastReportLocation=null;
                approximate.remove(ApproxPosition.WEAK_GNSS);
                followCamera.lost();lastApproxCamera=null;
                refreshApproximation();
            }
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
    private static final String FAVORITE_MARKERS="ignispyro-favorite-markers";
    private static final String[] REPORT_TYPES={"accident","jam","slow","shoulder_vehicle","hazard","closure"};
    private static final String[] REPORT_NAMES={"Acidente","Engarrafamento","Trânsito lento","Veículo na berma","Obstáculo","Corte de estrada"};
    private final ExecutorService communityIo=Executors.newSingleThreadExecutor();
    private java.util.List<CommunityService.Report> reports=new ArrayList<>();
    private boolean selectReportPin, posting, reading;
    private Location lastReportLocation;
    private boolean pendingParked,pendingPassenger;
    private long pendingPinStart;
    private static final long REPORT_PIN_WINDOW_MS=60_000L;
    private final Runnable expireReportPin=()->{
        if(cancelReportPin())showReportMessage("Seleção expirada. Abre Reportar novamente.");
    };
    private boolean cancelReportPin(){
        gpsUi.removeCallbacks(expireReportPin);
        if(!selectReportPin)return false;
        selectReportPin=false;
        if(tracking&&fix!=null){
            followCamera.recenter();
            applyFollowCamera();
        }
        return true;
    }
    private String reportType;
    private TextView communityStatus;
    private final Runnable reportsTick=new Runnable(){
        @Override public void run(){if(!foreground)return;refreshReports();gpsUi.postDelayed(this,30000);}
    };
    private static final String FRP_LAYER="ignispyro-frp-satellite";
    private final ExecutorService fireIo=Executors.newSingleThreadExecutor();
    private boolean frpEnabled,frpLoading;
    private SnapshotFires.Result frp;
    private TextView frpStatus,officialStatus;
    private Button officialButton;
    private boolean officialEnabled,officialLoading;
    private OfficialFires.Result official;
    private static final String OFFICIAL_LAYER="ignispyro-official-fires";
    private final Runnable officialTick=new Runnable(){
        @Override public void run(){if(!foreground||!officialEnabled)return;refreshOfficial();gpsUi.postDelayed(this,3*60_000L);}
    };
    private Button frpButton;
    private final Runnable frpTick=new Runnable(){
        @Override public void run(){
            if(!foreground||!frpEnabled)return;
            refreshFrp();
            gpsUi.postDelayed(this,30*60*1000L);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        MapLibre.getInstance(this);
        privatePoi=new PrivatePoiFeature(this,()->{if(map!=null)map.getStyle(this::drawPrivatePoi);});
        hybrid = saved != null && saved.getBoolean("hybrid");
        showTraffic=saved==null || saved.getBoolean("showTraffic",true);
        favorites=FavoriteBook.decode(getPreferences(MODE_PRIVATE).getString("favorites-v1",""));
        autoEta=getPreferences(MODE_PRIVATE).getBoolean("favorite-auto-eta",false);
        for(int i=0;i<FavoriteBook.CAPACITY;i++){
            etaTime[i]=getPreferences(MODE_PRIVATE).getLong("favorite-eta-age-"+i,0);
            etaMinutes[i]=getPreferences(MODE_PRIVATE).getInt("favorite-eta-minutes-"+i,0);
            etaTraffic[i]=getPreferences(MODE_PRIVATE).getBoolean("favorite-eta-live-"+i,false);
        }
        vehicle=Math.max(0,Math.min(VEHICLES.length-1,getPreferences(MODE_PRIVATE).getInt("vehicle",0)));
        voiceEnabled=getPreferences(MODE_PRIVATE).getBoolean("voiceEnabled",false);
        voiceLanguage=getPreferences(MODE_PRIVATE).getString("voiceLanguage",VoiceGuidance.PT);
        if(!VoiceGuidance.knownLocale(voiceLanguage))voiceLanguage=VoiceGuidance.PT;
        if(FavoriteAccountFeature.enabled()){
            accountFavorites=new FavoriteAccountFeature(this,new AccountFavoriteHost(){
                @Override public boolean canUseAccountUi(){return foreground&&!miniMap&&!tracking&&!selecting&&!selectReportPin&&favoritePin<0;}
                @Override public void message(String text){voiceToast(text);}
                @Override public FavoriteBook copyLocalForExplicitImport(){return FavoriteBook.decode(favorites.encode());}
                @Override public boolean saveDeviceCopy(FavoriteBook.Place source,int slot){
                    FavoriteBook candidate=FavoriteBook.decode(favorites.encode());
                    if(!candidate.copyIntoFreeSlot(source,slot))return false;
                    favorites=candidate;
                    autoEta=false;
                    getPreferences(MODE_PRIVATE).edit().putBoolean("favorite-auto-eta",false).apply();
                    saveFavorite(slot);
                    return true;
                }
                @Override public void accountSession(long epoch,long expiry,AccountProfile profile){accountProfile=profile;showAccountSession(epoch,expiry);}
                @Override public void accountPins(long epoch,FavoriteBook book){
                    if(accountMap.put(epoch,book,nowAccount())&&map!=null)map.getStyle(DriveActivity.this::drawAccountMarkers);
                }
                @Override public void hideAccountPins(){hideAccountMap();}
                @Override public int avatarChoice(){return avatarStyle();}
                @Override public void showAccountAvatar(long epoch,int choice){
                    if(accountMap.generation()!=epoch||!accountMap.active(nowAccount()))return;
                    cloudAvatar=choice;updateAccountHeader();
                }
                @Override public void setAvatarChoice(int choice){
                    getPreferences(MODE_PRIVATE).edit().putInt("avatar-style",DriveAvatar.choice(choice)).apply();
                    updateAccountHeader();
                }
            });
        }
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
        // Enlarge the arrow/flame, not the untouched launcher artwork or GPS marker.
        final int driveMarkSize=dp(44);
        icon.setScaleType(ImageView.ScaleType.MATRIX);
        icon.setCropToPadding(true);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Drawable mark=icon.getDrawable();
        if(mark!=null&&mark.getIntrinsicWidth()>0&&mark.getIntrinsicHeight()>0){
            float scale=driveMarkSize*1.22f/Math.max(mark.getIntrinsicWidth(),mark.getIntrinsicHeight());
            android.graphics.Matrix matrix=new android.graphics.Matrix();
            matrix.setScale(scale,scale);
            matrix.postTranslate((driveMarkSize-mark.getIntrinsicWidth()*scale)/2,
                (driveMarkSize-mark.getIntrinsicHeight()*scale)/2);
            icon.setImageMatrix(matrix);
        }
        LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(driveMarkSize,driveMarkSize);
        iconSize.leftMargin = dp(4);
        banner.addView(icon, iconSize);
        TextView title = new TextView(this);
        title.setText("IGNISPYRO Drive"); title.setTextColor(Color.WHITE);
        title.setTextSize(17); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END); title.setPadding(dp(8),0,0,0);
        banner.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton favoriteShortcut=new ImageButton(this);
        favoriteShortcut.setImageResource(android.R.drawable.btn_star_big_on);
        favoriteShortcut.setBackgroundColor(Color.TRANSPARENT);favoriteShortcut.setContentDescription("Abrir favoritos");
        favoriteShortcut.setOnClickListener(v->showFavorites());
        if(accountFavorites!=null){
            accountHeader=new ImageButton(this);
            accountHeader.setImageResource(R.drawable.drive_account);
            accountHeader.setBackgroundColor(Color.TRANSPARENT);accountHeader.setFocusable(true);
            accountHeader.setPadding(dp(10),dp(10),dp(10),dp(10));
            accountHeader.setScaleType(ImageView.ScaleType.FIT_CENTER);
            accountHeader.setOnClickListener(v->openFavoriteAccount());
            banner.addView(accountHeader,new LinearLayout.LayoutParams(dp(48),dp(48)));
            updateAccountHeader();
        }
        banner.addView(favoriteShortcut,new LinearLayout.LayoutParams(dp(48),dp(48)));
        root.addView(banner);

        mapPanel=new LinearLayout(this);
        mapPanel.setOrientation(LinearLayout.VERTICAL);
        mapPanel.setPadding(dp(12),dp(10),dp(12),dp(14));
        section("Opções do mapa",true);
        section("Mapa de base",false);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        mapPanel.addView(controls);
        button(controls,"Ibéria", () -> overview(40.0,-5.0,5.0));
        button(controls,"Portugal", () -> overview(39.6,-8.0,7.3));
        button(controls,"Espanha", () -> overview(40.2,-3.6,7.3));
        hybridButton = button(controls,"Híbrido", () -> {
            hybrid = !hybrid;
            updateBasemap();
        });
        hybridButton.setEnabled(false);

        mapView = new HoldMapView(this,new HoldMapView.Listener(){
            @Override public boolean canHold(){return canChooseMapPoint();}
            @Override public void held(float x,float y){heldMapPoint(x,y);}
        });
        mapView.onCreate(saved);
        chromeRoot=root;
        FrameLayout stage=new FrameLayout(this);
        mapStage=stage;
        stage.addView(mapView,new FrameLayout.LayoutParams(-1,-1));
        vehicleOverlay=new android.widget.ImageView(this);
        vehicleOverlay.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        vehicleOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        vehicleOverlay.setVisibility(View.INVISIBLE);
        stage.addView(vehicleOverlay,new FrameLayout.LayoutParams(dp(58),dp(58),Gravity.TOP|Gravity.START));
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            updateVehicleMarker();
            if(r-l!=or-ol||b-t!=ob-ot){
                if(!applyFollowCamera()&&tracking&&fix==null&&approximate.best(SystemClock.elapsedRealtime())!=null)
                    refreshApproximation();
            }
            if(Build.VERSION.SDK_INT>=31&&!miniMap)updatePictureInPicture();
        });
        mapActions=new LinearLayout(this);
        mapActions.setOrientation(LinearLayout.VERTICAL);
        mapActions.setPadding(dp(7),dp(7),dp(7),dp(7));
        gpsOverlay=gpsFab();
        gpsOverlay.setEnabled(false);
        mapActions.addView(gpsOverlay,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout.LayoutParams reportSize=new LinearLayout.LayoutParams(dp(52),dp(52));
        reportSize.topMargin=dp(12);
        mapActions.addView(reportFab(),reportSize);
        mapLeftActions=new LinearLayout(this);
        mapLeftActions.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams leftPosition=new FrameLayout.LayoutParams(dp(48),-2,Gravity.TOP|Gravity.START);
        leftPosition.setMargins(dp(12),dp(12),dp(12),0);
        mapLeftActions.addView(searchFab(),new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout.LayoutParams plusSize=new LinearLayout.LayoutParams(dp(48),dp(44));plusSize.topMargin=dp(12);
        mapLeftActions.addView(zoomButton(true),plusSize);
        LinearLayout.LayoutParams minusSize=new LinearLayout.LayoutParams(dp(48),dp(44));minusSize.topMargin=dp(4);
        mapLeftActions.addView(zoomButton(false),minusSize);
        stage.addView(mapLeftActions,leftPosition);
        FrameLayout.LayoutParams floating=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL);
        floating.setMarginEnd(dp(6));
        stage.addView(mapActions,floating);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1f));
        notice = new TextView(this);
        notice.setText("A carregar mapa de Portugal e Espanha…");
        notice.setTextSize(12); notice.setPadding(dp(12),dp(3),dp(12),dp(3));
        mapPanel.addView(notice);
        section("Trânsito e relatos",false);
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
        communityStatus.setText("Relatos por confirmar: toca num ícone para ver detalhes.");
        communityControls.addView(communityStatus,new LinearLayout.LayoutParams(0,-2,3f));
        mapPanel.addView(communityControls);
        TextView communityLegend=new TextView(this);
        communityLegend.setPadding(dp(6),0,dp(6),dp(5));communityLegend.setTextSize(12);
        communityLegend.setText("Relatos por confirmar: toca num ícone para ver detalhes.");
        mapPanel.addView(communityLegend);
        LinearLayout incidentControls=new LinearLayout(this);
        Button incidentList=button(incidentControls,incidentEnglish()?"Incidents on the map":"Incidentes no mapa",this::listRoadIncidents);
        incidentList.setMinHeight(dp(48));
        mapPanel.addView(incidentControls);
        LinearLayout feedbackControls=new LinearLayout(this);
        button(feedbackControls,incidentEnglish()?"Rate the app":"Avaliar a app",this::showFeedback);
        mapPanel.addView(feedbackControls);
        Button poiMenu=new Button(this);
        poiMenu.setText(incidentEnglish()?"Private points of interest":"Pontos de interesse privados");
        poiMenu.setOnClickListener(v->{
            if(!canChooseMapPoint())return;
            if(mapOptions!=null)mapOptions.dismiss();
            privatePoi.list(()->{
                LatLng p=map.getCameraPosition().target;
                if(p!=null)privatePoi.add(p.getLatitude(),p.getLongitude(),null);
            });
        });
        mapPanel.addView(poiMenu);
        if(UpdateFeature.available()){
            updateFeature=new UpdateFeature(this,new UpdateHost(){
                @Override public boolean foregroundForUpdates(){return foreground&&!miniMap;}
                @Override public boolean safeForUpdateDialog(){return foreground&&!miniMap&&!tracking&&!selecting&&!selectReportPin&&favoritePin<0;}
                @Override public void updateIndication(boolean available){
                    if(updateButton!=null)updateButton.setText(available?(incidentEnglish()?"Update available":"Atualização disponível"):
                        (incidentEnglish()?"Check for updates":"Verificar atualizações"));
                    if(updateOptionsButton!=null)updateOptionsButton.setText(available?(incidentEnglish()?"Options • update":"Opções • atualização"):
                        (incidentEnglish()?"Options":"Opções"));
                }
                @Override public void updateMessage(String message){voiceToast(message);}
            });
            LinearLayout updateControls=new LinearLayout(this);
            updateButton=button(updateControls,incidentEnglish()?"Check for updates":"Verificar atualizações",()->{
                dismissMapPanel();if(updateFeature!=null)updateFeature.manual();
            });
            mapPanel.addView(updateControls);
        }
        section("Navegação",false);
        LinearLayout vehicleControls=new LinearLayout(this);
        vehicleButton=button(vehicleControls,"Veículo: "+VEHICLES[vehicle],this::chooseVehicle);
        voiceLanguageButton=button(vehicleControls,"Voz: "+voiceLanguage,this::chooseVoiceLanguage);
        mapPanel.addView(vehicleControls);
        LinearLayout locationControls=new LinearLayout(this);
        button(locationControls,"Favoritos",this::showFavorites);
        if(accountFavorites!=null){
            LinearLayout accounts=new LinearLayout(this);
            button(accounts,BuildConfig.DRIVE_GOOGLE_QA?(incidentEnglish()?"Google Account (QA)":"Conta Google (QA)"):(incidentEnglish()?"Google Account":"Conta Google"),this::openFavoriteAccount);
            mapPanel.addView(accounts);
        }
        button(locationControls,"Precisão da localização",this::locationSettings);
        mapPanel.addView(locationControls);
        section("Incêndios e satélite",false);
        LinearLayout fireControls=new LinearLayout(this);
        frpButton=button(fireControls,"FRP satélite (24 h)",this::toggleFrp);
        officialButton=button(fireControls,"Fogos.pt",this::toggleOfficial);
        button(fireControls,"Legenda",this::showFireLegend);
        mapPanel.addView(fireControls);
        frpStatus=new TextView(this);
        frpStatus.setTextSize(12);
        frpStatus.setPadding(dp(9),dp(2),dp(9),dp(5));
        frpStatus.setText("FRP desligado");
        mapPanel.addView(frpStatus);
        officialStatus=new TextView(this);officialStatus.setTextSize(12);
        officialStatus.setPadding(dp(9),dp(2),dp(9),dp(5));officialStatus.setText("Fogos.pt desligado");
        mapPanel.addView(officialStatus);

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
        speakerButton=new ImageButton(this);
        speakerButton.setMinimumWidth(dp(46));
        speakerButton.setMinimumHeight(dp(48));
        speakerButton.setOnClickListener(v->toggleVoice());
        speakerButton.setOnLongClickListener(v->{chooseVoiceLanguage();return true;});
        routing.addView(speakerButton,new LinearLayout.LayoutParams(dp(46),dp(48)));
        updateSpeaker();
        root.addView(routing);
        routeControls=routing;
        routeControls.setVisibility(android.view.View.GONE);
        LinearLayout freeControls=new LinearLayout(this);
        freeButton=button(freeControls,"Condução livre",this::toggleFree);
        routeButton=button(freeControls,"Navegar",this::chooseRoute);routeButton.setEnabled(false);
        Button mapButton=button(freeControls,"Opções",this::toggleMapPanel);
        updateOptionsButton=mapButton;
        freeControls.setPadding(dp(3),dp(3),dp(3),dp(5));
        pill(freeButton,0xFF22674F);pill(routeButton,0xFF233F58);
        pill(mapButton,0xFF233F58);
        primaryWidth(freeButton,1.35f);primaryWidth(routeButton,1f);primaryWidth(mapButton,0.9f);
        freeButton.setEnabled(false);
        root.addView(freeControls);
        destinationControls=new LinearLayout(this);
        button(destinationControls,"Pesquisar destino",this::openAddressSearch);
        button(destinationControls,"Favoritos",this::showFavorites);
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
            map.addOnCameraMoveListener(this::updateVehicleMarker);
            routeButton.setEnabled(RouteService.isValidBase(BuildConfig.ROUTING_BASE));
            freeButton.setEnabled(true);
            gpsOverlay.setEnabled(true);
            map.addOnCameraMoveStartedListener(reason->{
                if(tracking && reason==MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE)followCamera.gesture();
            });
            map.addOnCameraIdleListener(()->{if(!tracking&&foreground){gpsUi.removeCallbacks(reportsTick);gpsUi.postDelayed(reportsTick,1000);}});
            map.addOnMapClickListener(this::mapClick);
            if (saved == null) center(39.9,-6.8,7.4);
            map.setStyle(new Style.Builder().fromUri(STREET_STYLE), style -> { addOrthophotos(style); drawRoute(style); updateVehicleMarker();
                trafficButton.setEnabled(RouteService.isValidBase(BuildConfig.ROUTING_BASE));
                if(!trafficButton.isEnabled()) trafficStatus.setText("Trânsito indisponível");
                else applyTraffic(style);
                drawCommunity(style);
                drawFrp(style);drawOfficial(style);drawFavoriteMarkers(style);drawAccountMarkers(style);drawPrivatePoi(style);drawSearchPin(style);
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
                IncidentIcons.add(style,false);
                SymbolLayer points=new SymbolLayer(INCIDENT_ID+"-points",INCIDENT_ID)
                    .withSourceLayer("Traffic incident points").withProperties(
                        iconImage(Expression.raw(IncidentCatalog.iconExpression(false))),iconAllowOverlap(true),iconIgnorePlacement(true));
                if(anchor==null)style.addLayer(incidents);else style.addLayerBelow(incidents,anchor);
                if(style.getLayer("ignispyro-gps")!=null) style.addLayerBelow(points,"ignispyro-gps");
                else style.addLayer(points);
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
                (incidents?" • Toca num ícone TomTom para ver o incidente":" • Incidentes sem dados ou indisponíveis"));
        } catch(RuntimeException ignored){
            trafficStatus.setText("Trânsito indisponível");
        }
    }
    private ImageButton reportFab(){
        ImageButton button=new ImageButton(this);
        button.setContentDescription("Reportar uma situação na estrada");
        button.setOnClickListener(v->chooseReport());
        button.setPadding(dp(12),dp(12),dp(12),dp(12));
        button.setElevation(dp(6));
        GradientDrawable fill=new GradientDrawable();fill.setColor(0xFFA44926);fill.setShape(GradientDrawable.OVAL);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44FFFFFF),fill,null));
        Bitmap bitmap=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.WHITE);
        Path shape=new Path();shape.moveTo(24,5);shape.lineTo(45,40);shape.quadTo(46,43,42,43);
        shape.lineTo(6,43);shape.quadTo(2,43,3,40);shape.close();
        canvas.drawPath(shape,paint);
        paint.setColor(0xFFA44926);
        canvas.drawRoundRect(22,20,26,32,1,1,paint);canvas.drawCircle(24,36,2,paint);
        button.setImageBitmap(bitmap);button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return button;
    }
    private void pill(Button button,int fill){
        GradientDrawable bg=new GradientDrawable();bg.setColor(fill);bg.setCornerRadius(dp(24));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33FFFFFF),bg,null));
        button.setTextColor(Color.WHITE);
        button.setMinimumHeight(dp(48));button.setPadding(dp(5),dp(4),dp(5),dp(4));
        button.setTextSize(13);
        android.widget.LinearLayout.LayoutParams params=(android.widget.LinearLayout.LayoutParams)button.getLayoutParams();
        params.setMargins(dp(2),0,dp(2),0);button.setLayoutParams(params);
    }
    private void setCommunityMessage(String message){if(communityStatus!=null)communityStatus.setText(message);}
    private static String reportName(String type){
        for(int i=0;i<REPORT_TYPES.length;i++)if(REPORT_TYPES[i].equals(type))return REPORT_NAMES[i];
        return "Relato";
    }
    private void chooseReport(){
        if(miniMap||posting||map==null)return;
        favoritePin=-1;gpsUi.removeCallbacks(favoritePinTimeout);
        if(!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){showReportMessage("Relatos indisponíveis.");return;}
        selectReportPin=false;
        Location initial=reportFix();
        ReportGate.Motion motion=reportMotion();
        boolean positionAvailable=initial!=null;
        boolean consentSaved=getPreferences(MODE_PRIVATE).getBoolean("reportConsentV2",false);
        Dialog dialog=new Dialog(this);
        reportSheet=dialog;
        dialog.setOnDismissListener(ignored->{if(reportSheet==dialog)reportSheet=null;});
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(16),dp(12),dp(16),dp(17));
        GradientDrawable surface=new GradientDrawable();surface.setColor(0xFFF6F9FC);surface.setCornerRadius(dp(25));
        sheet.setBackground(surface);
        TextView title=new TextView(this);title.setText("O que queres reportar?");
        title.setTextSize(21);title.setTextColor(0xFF0A1F33);
        title.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        sheet.addView(title);
        TextView note=new TextView(this);note.setTextSize(13);note.setTextColor(0xFF284052);
        note.setText("As opções enviam o ponto escolhido por confirmar durante até 60 min, sem nome ou conta. Só usa parado ou como passageiro.");
        sheet.addView(note);
        CheckBox usePin=new CheckBox(this);
        usePin.setText(positionAvailable?"Marcar no mapa em vez do GPS":"Sem GPS recente: marcar no mapa");
        usePin.setTextColor(0xFF0A1F33);
        usePin.setChecked(!positionAvailable);
        usePin.setEnabled(positionAvailable);
        sheet.addView(usePin);
        TextView pointSummary=new TextView(this);pointSummary.setTextSize(12);pointSummary.setTextColor(0xFF284052);
        if(initial!=null){
            pointSummary.setText(String.format(Locale.ROOT,"GPS: %.4f, %.4f (±%d m)",initial.getLatitude(),initial.getLongitude(),
                Math.round(initial.getAccuracy())));
            sheet.addView(pointSummary);
            usePin.setOnCheckedChangeListener((box,checked)->pointSummary.setVisibility(checked?View.GONE:View.VISIBLE));
        }
        CheckBox consent=new CheckBox(this);consent.setText("Aceito publicar este ponto e o tipo de relato");
        consent.setTextColor(0xFF0A1F33);consent.setChecked(consentSaved);
        if(!consentSaved)sheet.addView(consent);
        CheckBox safety=new CheckBox(this);
        safety.setTextColor(0xFF0A1F33);
        safety.setText(motion==ReportGate.Motion.MOVING?"Sou passageiro, não estou a conduzir":"Estou parado");
        if(motion!=ReportGate.Motion.PARKED)sheet.addView(safety);
        String[] glyph={"!","E","L","V","O","×"};
        for(int row=0;row<REPORT_TYPES.length/2;row++){
            LinearLayout bRow=new LinearLayout(this);
            for(int col=0;col<2;col++){
                int index=row*2+col;
                Button choice=button(bRow,glyph[index]+"   "+REPORT_NAMES[index],()->{
                    if(!consent.isChecked()){showReportMessage("Confirma primeiro a publicação do ponto.");return;}
                    boolean parked=safety.isChecked()&&motion!=ReportGate.Motion.MOVING;
                    boolean passenger=safety.isChecked()&&motion==ReportGate.Motion.MOVING;
                    if(!ReportGate.canSend(reportMotion(),parked,passenger)){
                        showReportMessage("Confirma que estás parado ou que és passageiro. Se o estado mudou, volta a abrir Reportar.");
                        return;
                    }
                    if(!foreground||posting)return;
                    getPreferences(MODE_PRIVATE).edit().putBoolean("reportConsentV2",true).apply();
                    reportType=REPORT_TYPES[index];
                    if(usePin.isChecked()||initial==null||!usableReportFix(initial)){
                        pendingParked=parked;pendingPassenger=passenger;pendingPinStart=SystemClock.elapsedRealtime();
                        selectReportPin=true;
                        gpsUi.removeCallbacks(expireReportPin);
                        gpsUi.postDelayed(expireReportPin,REPORT_PIN_WINDOW_MS);
                        if(tracking)gpsOverlay.setContentDescription("Cancelar pino e recentrar GPS");
                        dialog.dismiss();
                        showReportMessage("Toca no mapa para enviar o relato nesse ponto.");
                    }else{
                        dialog.dismiss();
                        submitReportPoint(reportType,initial.getLongitude(),initial.getLatitude(),parked,passenger);
                    }
                });
                pill(choice,0xFF233F58);
                choice.setMinimumHeight(dp(54));
            }
            sheet.addView(bRow);
        }
        LinearLayout cancel=new LinearLayout(this);
        pill(button(cancel,"Cancelar",dialog::dismiss),0xFF455A6C);
        sheet.addView(cancel);
        dialog.setContentView(sheet);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private void showReportMessage(String message){
        setCommunityMessage(message);
        if(foreground)Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }
    private static long reportStamp(Location location){
        return location.getElapsedRealtimeNanos()/1_000_000;
    }
    private boolean usableReportFix(Location location){
        return location!=null&&LocationManager.GPS_PROVIDER.equals(location.getProvider())&&location.hasAccuracy()&&
            ReportGate.usable(location.getAccuracy(),reportStamp(location),SystemClock.elapsedRealtime())&&
            CommunityService.covered(location.getLongitude(),location.getLatitude());
    }
    private Location reportFix(){
        if(tracking&&fix==null)return null;
        if(usableReportFix(lastReportLocation))return lastReportLocation;
        if(!hasPrecisePermission())return null;
        try{
            LocationManager loc=(LocationManager)getSystemService(LOCATION_SERVICE);
            if(loc==null||!loc.isProviderEnabled(LocationManager.GPS_PROVIDER))return null;
            Location cached=loc.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            return usableReportFix(cached)?cached:null;
        }catch(SecurityException|IllegalArgumentException ex){return null;}
    }
    private ReportGate.Motion reportMotion(){
        if(lastReportLocation!=null && ReportGate.recent(reportStamp(lastReportLocation),SystemClock.elapsedRealtime()))
            return motionOf(lastReportLocation);
        return motionOf(reportFix());
    }
    private ReportGate.Motion motionOf(Location position){
        if(position==null)return ReportGate.Motion.UNKNOWN;
        double speed=position.hasSpeed()?position.getSpeed():Double.NaN;
        long stamp=reportStamp(position),now=SystemClock.elapsedRealtime();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O&&position.hasSpeedAccuracy())
            return ReportGate.motion(speed,position.getSpeedAccuracyMetersPerSecond(),stamp,now);
        return ReportGate.motion(speed,Double.NaN,stamp,now);
    }
    private void submitReportPoint(String type,double lon,double lat,boolean parked,boolean passenger){
        if(!foreground||posting||type==null)return;
        if(!CommunityService.covered(lon,lat)){showReportMessage("Ponto fora da zona de relatos.");return;}
        if(!ReportGate.canSend(reportMotion(),parked,passenger)){
            showReportMessage("A posição ou o movimento mudou. Volta a abrir Reportar quando for seguro.");return;
        }
        postReport(type,lon,lat);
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
        if((tracking&&!freeCommunity)||reading||posting||!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){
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
        final double[] bbox=tracking?FreeGps.communityArea(center.getLongitude(),center.getLatitude()):new double[]{
            Math.max(-32,center.getLongitude()-dx),Math.max(27,center.getLatitude()-dy),
            Math.min(5,center.getLongitude()+dx),Math.min(45,center.getLatitude()+dy)};
        reading=true;
        communityIo.submit(()->{
            try{
                java.util.List<CommunityService.Report> result=CommunityService.fetch(BuildConfig.ROUTING_BASE,bbox[0],bbox[1],bbox[2],bbox[3],System.currentTimeMillis());
                runOnUiThread(()->{if(isDestroyed())return;reading=false;if(!foreground||(tracking&&!freeCommunity))return;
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
            f.addStringProperty("type",r.type);f.addStringProperty("id",r.id);f.addNumberProperty("created",r.created);
            f.addNumberProperty("expires",r.expires);
            data.add(f);
        }
        FeatureCollection collection=FeatureCollection.fromFeatures(data);
        GeoJsonSource source=style.getSourceAs(COMMUNITY);
        if(source==null){
            style.addSource(new GeoJsonSource(COMMUNITY,collection));
            IncidentIcons.add(style,true);
            style.addLayer(new SymbolLayer(COMMUNITY,COMMUNITY).withProperties(
                iconImage(Expression.raw(IncidentCatalog.iconExpression(true))),iconAllowOverlap(true),iconIgnorePlacement(true)));
        }else source.setGeoJson(collection);
    }
    private void toggleOfficial(){
        officialEnabled=!officialEnabled;
        officialButton.setText(officialEnabled?"Ocultar Fogos.pt":"Fogos.pt");
        gpsUi.removeCallbacks(officialTick);
        official=null;
        officialStatus.setText(officialEnabled?"A consultar Fogos.pt…":"Fogos.pt desligado");
        if(map!=null)map.getStyle(this::drawOfficial);
        if(officialEnabled)gpsUi.post(officialTick);
    }
    private void refreshOfficial(){
        if(!officialEnabled||officialLoading||!foreground||map==null)return;
        officialLoading=true;
        fireIo.submit(()->{
            OfficialFires.Result loaded;
            try{loaded=OfficialFires.fetch(BuildConfig.ROUTING_BASE);}
            catch(Exception e){loaded=OfficialFires.unavailable();}
            final OfficialFires.Result result=loaded;
            runOnUiThread(()->{
                if(isDestroyed())return;officialLoading=false;
                if(!foreground||!officialEnabled)return;
                official=result;
                String label="unavailable".equals(result.state)?"Fogos.pt indisponível":
                    result.features.isEmpty()?"Fogos.pt: sem ocorrências rurais elegíveis devolvidas":
                        "Fogos.pt: "+result.features.size()+" ocorrências rurais";
                if("partial".equals(result.state))label+=" · cobertura parcial";
                if(!result.checkedAt.isEmpty())label+=" · "+result.checkedAt+" UTC";
                officialStatus.setText(label);
                map.getStyle(this::drawOfficial);
            });
        });
    }
    private void drawOfficial(Style style){
        GeoJsonSource source=style.getSourceAs(OFFICIAL_LAYER);
        if(!officialEnabled||official==null||"unavailable".equals(official.state)){
            if(source!=null){style.removeLayer(OFFICIAL_LAYER);style.removeSource(OFFICIAL_LAYER);}return;
        }
        FeatureCollection data=FeatureCollection.fromFeatures(official.features);
        if(source==null){
            style.addSource(new GeoJsonSource(OFFICIAL_LAYER,data));
            CircleLayer marker=new CircleLayer(OFFICIAL_LAYER,OFFICIAL_LAYER).withProperties(circleColor("#AC321C"),
                circleRadius(7f),circleStrokeColor("#FFFFFF"),circleStrokeWidth(2f));
            String anchor=style.getLayer("ignispyro-route")!=null?"ignispyro-route":
                style.getLayer("ignispyro-gps")!=null?"ignispyro-gps":null;
            if(anchor==null)style.addLayer(marker);else style.addLayerBelow(marker,anchor);
        }else source.setGeoJson(data);
    }
    private boolean showOfficialDetails(LatLng selected){
        if(!officialEnabled||official==null||map==null||"unavailable".equals(official.state))return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        for(Feature f:map.queryRenderedFeatures(new RectF(p.x-dp(12),p.y-dp(12),p.x+dp(12),p.y+dp(12)),OFFICIAL_LAYER)){
            String status=f.getStringProperty("statusLabel"), utc=f.getStringProperty("utc");
            String info="Fonte: Fogos.pt. Localização aproximada da ocorrência, não uma ignição verificada.";
            if(status!=null&&!status.isEmpty())info+="\nEstado: "+status;
            if(utc!=null&&!utc.isEmpty())info+="\nAtualizado: "+utc+" UTC";
            new AlertDialog.Builder(this).setTitle("Ocorrência rural")
                .setMessage(info+"\nNão confirma perímetro, área ardida ou corte de estrada.").setPositiveButton("Fechar",null).show();
            return true;
        }
        return false;
    }
    private void toggleFrp(){
        frpEnabled=!frpEnabled;
        frpButton.setText(frpEnabled?"Ocultar FRP":"FRP satélite (24 h)");
        gpsUi.removeCallbacks(frpTick);
        if(frpEnabled){frp=null;frpStatus.setText("A consultar deteções FRP…");gpsUi.post(frpTick);}
        else{frp=null;frpStatus.setText("FRP desligado");}
        if(map!=null)map.getStyle(this::drawFrp);
    }
    private void showFireLegend(){
        new AlertDialog.Builder(this).setTitle("FRP satélite (24 h)")
            .setMessage("Pontos âmbar: deteções térmicas NASA FIRMS VIIRS (NOAA-20/21). FRP é a potência radiativa medida em MW. A posição é aproximada e pode não corresponder a um incêndio ativo. Não indica ignição, perímetro, área ardida ou corte de estrada.\n\nCírculos vermelhos: localizações aproximadas de ocorrências rurais publicadas em Fogos.pt. Não indicam ignição comprovada, perímetro, área ardida ou cortes.")
            .setPositiveButton("Fechar",null).show();
    }
    private void refreshFrp(){
        if(!frpEnabled||frpLoading||!foreground||map==null)return;
        if(!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){
            frpStatus.setText("FRP satélite indisponível");
            return;
        }
        frpLoading=true;
        fireIo.submit(()->{
            SnapshotFires.Result loaded;
            try{loaded=SnapshotFires.fetch(BuildConfig.ROUTING_BASE);}
            catch(Exception e){loaded=null;}
            final SnapshotFires.Result result=loaded;
            runOnUiThread(()->{
                if(isDestroyed())return;
                frpLoading=false;
                if(!foreground||!frpEnabled)return;
                frp=result;
                String text=result==null?"FRP satélite indisponível":
                    result.state==SnapshotFires.State.FRESH?
                    (result.features.isEmpty()?"FRP atualizado · sem deteções recebidas":"FRP atualizado · "+result.features.size()+" deteções"):
                    result.state==SnapshotFires.State.PARTIAL?"FRP parcialmente desatualizado ou incompleto":
                    "FRP satélite indisponível";
                frpStatus.setText(text);
                map.getStyle(this::drawFrp);
            });
        });
    }
    private void drawFrp(Style style){
        GeoJsonSource source=style.getSourceAs(FRP_LAYER);
        if(!frpEnabled||frp==null){
            if(source!=null){style.removeLayer(FRP_LAYER);style.removeSource(FRP_LAYER);}
            return;
        }
        long cutoff=System.currentTimeMillis()-24*60*60*1000L;
        ArrayList<Feature> current=new ArrayList<>();
        for(Feature f:frp.features){Number stamp=f.getNumberProperty("observation");if(stamp!=null&&stamp.longValue()>=cutoff)current.add(f);}
        FeatureCollection data=FeatureCollection.fromFeatures(current);
        if(source==null){
            style.addSource(new GeoJsonSource(FRP_LAYER,data));
            CircleLayer marker=new CircleLayer(FRP_LAYER,FRP_LAYER).withProperties(circleColor("#8120A3"),
                circleRadius(5.5f),circleStrokeColor("#FFFFFF"),circleStrokeWidth(1.7f));
            String anchor=style.getLayer("ignispyro-route")!=null?"ignispyro-route":
                style.getLayer("ignispyro-gps")!=null?"ignispyro-gps":null;
            if(anchor==null)style.addLayer(marker);else style.addLayerBelow(marker,anchor);
        }else source.setGeoJson(data);
    }
    private boolean showFrpDetails(LatLng selected){
        if(!frpEnabled||map==null||frp==null)return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        for(Feature f:map.queryRenderedFeatures(new RectF(p.x-dp(12),p.y-dp(12),p.x+dp(12),p.y+dp(12)),FRP_LAYER)){
            Number power=f.getNumberProperty("mw");
            if(power==null)continue;
            String detail=String.format(new Locale("pt","PT"),"%s · VIIRS%nFRP: %.1f MW%nObservação: %s UTC%nFonte: NASA FIRMS",
                f.getStringProperty("platform"),power.doubleValue(),f.getStringProperty("dateUtc"));
            new AlertDialog.Builder(this).setTitle("Deteção térmica por satélite")
                .setMessage(detail+"\n\nNão confirma incêndio ativo, início, perímetro ou corte de estrada.")
                .setPositiveButton("Fechar",null).show();
            return true;
        }
        return false;
    }
    private boolean incidentEnglish(){return "en".equals(Locale.getDefault().getLanguage());}
    private String incidentText(Feature feature,String key,int limit){
        if(feature.properties()==null)return "";
        com.google.gson.JsonElement value=feature.properties().get(key);
        return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()
            ?IncidentCatalog.cleanText(value.getAsString(),limit):"";
    }
    private String incidentClock(long millis,boolean english){
        return new java.text.SimpleDateFormat("dd/MM HH:mm z",english?Locale.UK:Locale.forLanguageTag("pt-PT"))
            .format(new java.util.Date(millis));
    }
    private String incidentTime(Feature f,String key,boolean english){
        String v=incidentText(f,key,40);
        Long parsed=IncidentCatalog.timestamp(v);
        return parsed==null?"":incidentClock(parsed,english);
    }
    private Number incidentNumber(Feature feature,String key){
        if(feature.properties()==null)return null;
        com.google.gson.JsonElement value=feature.properties().get(key);
        return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isNumber()?value.getAsNumber():null;
    }
    private void incidentWhen(StringBuilder details, String label, String value){
        if(!value.isEmpty())details.append('\n').append(label).append(value);
    }
    private boolean showRoadDetails(LatLng selected){
        if(map==null)return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        RectF hit=new RectF(p.x-dp(13),p.y-dp(13),p.x+dp(13),p.y+dp(13));
        return showRoadDetails(hit,false);
    }
    private void listRoadIncidents(){
        dismissMapPanel();
        if(map==null||mapView.getWidth()<=0||mapView.getHeight()<=0||
            !showRoadDetails(new RectF(0,0,mapView.getWidth(),mapView.getHeight()),true)){
            boolean en=incidentEnglish();
            new AlertDialog.Builder(this).setTitle(en?"Incidents on the map":"Incidentes no mapa")
                .setMessage(en?"No incidents visible in this view. This does not mean there are none.":"Não há incidentes visíveis nesta vista. Isso não significa que não existam.")
                .setPositiveButton(en?"Close":"Fechar",null).show();
        }
    }
    private boolean showRoadDetails(RectF hit,boolean wholeMap){
        boolean en=incidentEnglish();
        int max=wholeMap?20:8;
        java.util.LinkedHashMap<String,String[]> details=new java.util.LinkedHashMap<>();
        long now=System.currentTimeMillis();
        for(Feature f:map.queryRenderedFeatures(hit,COMMUNITY)){
            Number expiry=f.getNumberProperty("expires"),created=f.getNumberProperty("created");
            if(expiry==null||expiry.longValue()<=now)continue;
            String title=IncidentCatalog.label(incidentText(f,"type",32),true,en);
            String source=en?"IGNISPYRO community":"Comunidade IGNISPYRO";
            StringBuilder body=new StringBuilder(en?"Source: ":"Fonte: ").append(source)
                .append(en?"\nUnconfirmed report. Does not change the route.":"\nRelato por confirmar. Não altera a rota.");
            if(created!=null)incidentWhen(body,en?"Reported: ":"Enviado: ",incidentClock(created.longValue(),en));
            incidentWhen(body,en?"Expires: ":"Expira: ",incidentClock(expiry.longValue(),en));
            String key="community:"+incidentText(f,"id",120)+":"+title;
            if(!details.containsKey(key))details.put(key,new String[]{title,source,body.toString()});
            if(details.size()>=(wholeMap?8:4))break;
        }
        for(String layer:new String[]{INCIDENT_ID+"-points",INCIDENT_ID+"-lines"}){
            if(details.size()>=max)break;
            int count=0;
            for(Feature f:map.queryRenderedFeatures(hit,layer)){
                String kind=incidentText(f,"icon_category_0",32);
                String title=IncidentCatalog.label(kind,false,en);
                String description=incidentText(f,"description_0",360);
                if(description.isEmpty())description=en?"No description supplied by TomTom.":"A TomTom não forneceu uma descrição.";
                StringBuilder body=new StringBuilder(en?"Source: TomTom Traffic\n\n":"Fonte: TomTom Traffic\n\n").append(description);
                String when=incidentTime(f,"last_report_time",en);
                if(!when.isEmpty())incidentWhen(body,en?"Last reported: ":"Último relato: ",when);
                incidentWhen(body,en?"Started: ":"Início: ",incidentTime(f,"start_time",en));
                incidentWhen(body,en?"Estimated end: ":"Fim previsto: ",incidentTime(f,"end_time",en));
                Number delay=incidentNumber(f,"delay_in_seconds");
                if(delay!=null)incidentWhen(body,en?"Estimated delay: ":"Atraso estimado: ",IncidentCatalog.minutes(delay.intValue(),en));
                String id=incidentText(f,"id",120);
                String key="tomtom:"+(id.isEmpty()?kind+":"+description:id);
                if(!details.containsKey(key))details.put(key,new String[]{title,"TomTom Traffic",body.toString()});
                if(++count>=max||details.size()>=max)break;
            }
        }
        if(details.isEmpty())return false;
        String[][] options=details.values().toArray(new String[0][]);
        if(options.length==1){showRoadCard(options[0],en);return true;}
        String[] names=new String[options.length];
        for(int i=0;i<options.length;i++)names[i]=options[i][0]+" · "+options[i][1];
        new AlertDialog.Builder(this).setTitle(wholeMap?(en?"Incidents on the map":"Incidentes no mapa"):(en?"Incidents at this location":"Incidentes neste ponto"))
            .setItems(names,(dialog,i)->showRoadCard(options[i],en))
            .setNegativeButton(en?"Close":"Fechar",null).show();
        return true;
    }
    private void showRoadCard(String[] details,boolean en){
        new AlertDialog.Builder(this).setTitle(details[0]).setMessage(details[2])
            .setPositiveButton(en?"Close":"Fechar",null).show();
    }
    private void showFeedback(){
        if(!foreground||miniMap)return;
        if(feedbackDialog!=null&&feedbackDialog.isShowing())return;
        dismissMapPanel();
        boolean en=incidentEnglish();
        final String[] questions=en?new String[]{"Interface","GPS and location","Navigation and directions","Alerts and traffic","Overall"}:
            new String[]{"Interface","GPS e localização","Navegação e instruções","Alertas e trânsito","Avaliação geral"};
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(10),dp(18),dp(6));
        TextView info=new TextView(this);
        info.setText(en?"Optional and anonymous. Responses are kept for up to 90 days. No GPS, account or device ID is sent. Do not include personal data. Only answer when parked or as a passenger.":
            "Opcional e anónima. As respostas são guardadas até 90 dias. Não envia GPS, conta nem identificador do dispositivo. Não incluas dados pessoais. Responde só se estiveres parado ou se fores passageiro.");
        form.addView(info);
        TextView scale=new TextView(this);
        scale.setText(en?"1 = poor · 5 = very good · — = not used":"1 = fraco · 5 = muito bom · — = não utilizei");
        scale.setPadding(0,dp(8),0,dp(4));form.addView(scale);
        final Integer[] ratings=new Integer[5];
        final boolean[] answered=new boolean[5];
        for(int i=0;i<questions.length;i++){
            int question=i;
            boolean canSkip=i!=0&&i!=4;
            TextView label=new TextView(this);label.setText(questions[i]);
            label.setPadding(0,dp(5),0,0);form.addView(label);
            android.widget.RadioGroup row=new android.widget.RadioGroup(this);
            row.setOrientation(LinearLayout.HORIZONTAL);form.addView(row,new LinearLayout.LayoutParams(-1,-2));
            for(int score=1;score<=(canSkip?6:5);score++){
                final int choice=score;
                android.widget.RadioButton opt=new android.widget.RadioButton(this);
                opt.setId(View.generateViewId());opt.setText(score==6?"—":Integer.toString(score));
                opt.setTextSize(12);opt.setPadding(0,0,0,0);opt.setMinWidth(0);opt.setMinimumWidth(0);opt.setMinHeight(dp(44));
                opt.setContentDescription(questions[i]+": "+(score==6?(en?"Not used":"Não utilizei"):score+" "+(en?"of 5":"de 5")));
                row.addView(opt,new android.widget.RadioGroup.LayoutParams(0,-2,1));
                opt.setOnClickListener(v->{ratings[question]=choice==6?null:choice;answered[question]=true;});
            }
        }
        EditText suggestion=new EditText(this);
        suggestion.setHint(en?"Suggestion (optional)":"Sugestão (opcional)");
        suggestion.setContentDescription(en?"Suggestion (optional)":"Sugestão (opcional)");
        suggestion.setMinLines(2);suggestion.setMaxLines(4);
        suggestion.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        suggestion.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(FeedbackService.TEXT_LIMIT)});
        form.addView(suggestion,new LinearLayout.LayoutParams(-1,-2));
        android.widget.RadioGroup safe=new android.widget.RadioGroup(this);
        safe.setOrientation(LinearLayout.VERTICAL);
        android.widget.RadioButton parked=new android.widget.RadioButton(this);
        parked.setId(View.generateViewId());parked.setText(en?"I’m parked":"Estou parado");
        android.widget.RadioButton passenger=new android.widget.RadioButton(this);
        passenger.setId(View.generateViewId());passenger.setText(en?"I’m a passenger":"Sou passageiro");
        safe.addView(parked);safe.addView(passenger);form.addView(safe);
        TextView status=new TextView(this);status.setPadding(0,dp(4),0,dp(4));form.addView(status);
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        FeedbackService.Draft draft=new FeedbackService.Draft();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(en?"Rate the app":"Avaliar a app")
            .setView(scroll).setNegativeButton(en?"Close":"Fechar",null).setPositiveButton(en?"Submit":"Enviar",null).create();
        feedbackDialog=dialog;
        dialog.setOnDismissListener(d->{if(feedbackDialog==dialog)feedbackDialog=null;});
        dialog.setOnShowListener(d->{
            Button send=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            send.setOnClickListener(v->{
                if(feedbackSending||!foreground||miniMap)return;
                for(boolean answer:answered)if(!answer){
                    status.setText(en?"Answer all five questions. Select — if not used.":"Responde às cinco perguntas. Escolhe — quando não utilizaste.");
                    return;
                }
                boolean asPassenger=passenger.isChecked(),asParked=parked.isChecked();
                if(!FeedbackService.allowed(asParked,asPassenger,reportMotion())){
                    status.setText(en?"Only send when parked or as a passenger.":"Envia só se estiveres parado ou se fores passageiro.");
                    return;
                }
                FeedbackService.Payload submission=draft.prepare(ratings,suggestion.getText().toString(),BuildConfig.VERSION_NAME);
                if(submission==null){status.setText(en?"Check the ratings and suggestion.":"Revê as classificações e a sugestão.");return;}
                feedbackSending=true;send.setEnabled(false);
                status.setText(en?"Sending…":"A enviar…");
                feedbackIo.submit(()->{
                    try{
                        FeedbackService.send(BuildConfig.ROUTING_BASE,submission);
                        runOnUiThread(()->{
                            feedbackSending=false;
                            if(isDestroyed()||!foreground||miniMap||!dialog.isShowing())return;
                            dialog.dismiss();
                            new AlertDialog.Builder(this).setTitle(en?"Thank you":"Obrigado")
                                .setMessage(en?"Your feedback was received.":"A tua avaliação foi recebida.")
                                .setPositiveButton(en?"Close":"Fechar",null).show();
                        });
                    }catch(Exception e){
                        runOnUiThread(()->{
                            feedbackSending=false;
                            if(isDestroyed()||!foreground||miniMap||!dialog.isShowing())return;
                            send.setEnabled(true);
                            int code=e instanceof FeedbackService.Error?((FeedbackService.Error)e).status:0;
                            status.setText(code==429?(en?"Limit reached. Try later.":"Limite atingido. Tenta mais tarde."):
                                code==400?(en?"Feedback not accepted. Remove any personal details and check the answers.":"Avaliação não aceite. Retira eventuais dados pessoais e revê as respostas."):
                                (en?"Could not send. You can try again.":"Não foi possível enviar. Podes tentar novamente."));
                        });
                    }
                });
            });
        });
        dialog.show();
    }

    private void dismissMapPanel(){if(mapOptions!=null)mapOptions.dismiss();}
    private void toggleMapPanel(){
        if(mapOptions!=null&&mapOptions.isShowing()){mapOptions.dismiss();return;}
        Dialog dialog=new Dialog(this);
        mapOptions=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        GradientDrawable surface=new GradientDrawable();surface.setColor(0xFFF6F9FC);surface.setCornerRadius(dp(24));
        ScrollView scroll=new ScrollView(this);scroll.setBackground(surface);
        scroll.addView(mapPanel);
        dialog.setContentView(scroll);
        dialog.setOnDismissListener(d->{scroll.removeView(mapPanel);if(mapOptions==dialog)mapOptions=null;});
        Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setGravity(Gravity.BOTTOM);}
        dialog.show();
        if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private void chooseRoute(){chooseRoute(null);}
    private void chooseRoute(LatLng savedDestination) {
        selectReportPin=false;
        clearRoute();
        favoriteTarget=savedDestination;
        routeControls.setVisibility(android.view.View.VISIBLE);
        dismissMapPanel();
        selecting = true;
        routingStatus.setText("A procurar partida por GPS. Ou toca na partida no mapa.");
        requestGps(GPS_ORIGIN);
    }
    private void clearRoute() {
        favoriteTarget=null;favoriteAutoGuide=false;favoritePin=-1;
        gpsUi.removeCallbacks(favoritePinTimeout);
        ++routeGeneration;
        voicePolicy.reset();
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
        if(miniMap)return true;
        if(favoritePin>=0){
            if(tracking||!RouteService.inIberia(selected.getLongitude(),selected.getLatitude())){
                voiceToast("Marca o favorito no mapa de Portugal ou Espanha, sem navegação ativa.");return true;
            }
            int slot=favoritePin;favoritePin=-1;gpsUi.removeCallbacks(favoritePinTimeout);
            if(favorites.put(slot,favoritePinName,selected.getLongitude(),selected.getLatitude())){
                saveFavorite(slot);voiceToast("Favorito guardado neste telemóvel.");
            }
            showFavorites();return true;
        }
        if(selectReportPin){
            cancelReportPin();
            if(SystemClock.elapsedRealtime()-pendingPinStart>=REPORT_PIN_WINDOW_MS){showReportMessage("Seleção expirada. Abre Reportar novamente.");return true;}
            submitReportPoint(reportType,selected.getLongitude(),selected.getLatitude(),pendingParked,pendingPassenger);
            return true;
        }
        if (!selecting) return showSearchPin(selected)||showPrivatePoi(selected)||showAccountMarker(selected)||showFavoriteMarker(selected)||showRoadDetails(selected)||showOfficialDetails(selected)||showFrpDetails(selected);
        if (!RouteService.inIberia(selected.getLongitude(),selected.getLatitude())) {
            routingStatus.setText("Seleciona um ponto em Portugal ou Espanha peninsular.");
            return true;
        }
        if (origin == null) {
            gpsPermission.cancel();
            stopFindingOrigin(null);
            origin = selected;
            if(favoriteTarget!=null)return mapClick(favoriteTarget);
            destinationControls.setVisibility(android.view.View.VISIBLE);
            routingStatus.setText(pointText("Partida",origin) + " • Toca no destino.");
            return true;
        }
        if (origin.equals(selected)) {
            favoriteTarget=null;favoriteAutoGuide=false;
            destinationControls.setVisibility(View.VISIBLE);
            routingStatus.setText("Escolhe um destino diferente da partida.");
            return true;
        }
        destination=selected;
        final boolean guideFavorite=favoriteAutoGuide;
        favoriteTarget=null;favoriteAutoGuide=false;
        destinationControls.setVisibility(android.view.View.GONE);
        selecting = false;
        final LatLng a = origin, b = destination;
        final int request = ++routeGeneration;
        final String requestLanguage=voiceLanguage;
        routingStatus.setText("A calcular o percurso…");
        routes.submit(() -> {
            try {
                RouteService.Result result = RouteService.fetch(BuildConfig.ROUTING_BASE,
                    a.getLongitude(),a.getLatitude(),b.getLongitude(),b.getLatitude(),requestLanguage);
                runOnUiThread(() -> {
                    if (isDestroyed() || request != routeGeneration) return;
                    voicePolicy.reset();
                    routeReadyAt=SystemClock.elapsedRealtime();
                    currentRoute = result;
                    gpsProgress=new Progress(result.path,result.maneuvers);
                    followButton.setEnabled(gpsProgress.isUsable());
                    map.getStyle(this::drawRoute);
                    stepsButton.setEnabled(!result.steps.isEmpty());
                    routingStatus.setText(String.format(new java.util.Locale("pt","PT"),
                        "%.1f km · %d min estimados · %s",
                        result.distance / 1000, Math.round(result.duration / 60),
                        result.liveTraffic?"trânsito considerado":"sem trânsito em tempo real")+
                        (gpsProgress.isUsable()?" · Toca em Iniciar navegação":" · GPS não disponível para este traçado"));
                    if(guideFavorite&&foreground&&gpsProgress.isUsable())requestGps(GPS_FOLLOW);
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
    private void openFavoriteAccount(){
        if(accountFavorites==null||!foreground||miniMap)return;
        if(tracking||selecting||selectReportPin||favoritePin>=0){
            voiceToast(incidentEnglish()?"Pause navigation and finish any selection first.":"Pausa a navegação e termina a seleção antes de abrir a conta.");
            return;
        }
        dismissMapPanel();
        if(favoriteDialog!=null)favoriteDialog.dismiss();
        accountFavorites.open();
    }
    private void showFavorites(){
        if(!foreground||miniMap)return;
        dismissMapPanel();
        if(favoriteDialog!=null&&favoriteDialog.isShowing())return;
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(13),dp(8),dp(13),dp(4));
        TextView privacy=new TextView(this);
        privacy.setText("Até cinco destinos, guardados só neste telemóvel. Atualizar envia a posição GPS precisa e os pontos dos favoritos ao serviço de rotas.");
        privacy.setPadding(dp(4),dp(2),dp(4),dp(9));content.addView(privacy);
        favoritesRows=new LinearLayout(this);favoritesRows.setOrientation(LinearLayout.VERTICAL);content.addView(favoritesRows);
        etaStatusView=new TextView(this);etaStatusView.setText(etaStatus);etaStatusView.setPadding(dp(4),dp(8),dp(4),dp(4));
        content.addView(etaStatusView);
        LinearLayout actions=new LinearLayout(this);button(actions,"Atualizar tempos",()->beginFavoriteEta(false));content.addView(actions);
        if(accountFavorites!=null){
            LinearLayout accounts=new LinearLayout(this);
            button(accounts,BuildConfig.DRIVE_GOOGLE_QA?(incidentEnglish()?"Google Account (QA)":"Conta Google (QA)"):(incidentEnglish()?"Google Account":"Conta Google"),this::openFavoriteAccount);
            content.addView(accounts);
        }
        autoEtaCheck=new CheckBox(this);
        autoEtaCheck.setText("Atualizar tempos ao abrir");autoEtaCheck.setChecked(autoEta);
        autoEtaCheck.setOnClickListener(v->{
            if(!autoEtaCheck.isChecked()){setAutoEta(false);cancelFavoriteEta();return;}
            autoEtaCheck.setChecked(autoEta);
            new AlertDialog.Builder(this).setTitle("Atualizar automaticamente?")
                .setMessage("Ao abrir a app, se houver GPS preciso e favoritos, o serviço de rotas recebe a tua posição e até cinco destinos para estimar os tempos. O nome não é enviado. Não há consultas com a app fechada.")
                .setNegativeButton("Não",null).setPositiveButton("Ativar",(d,w)->{
                    setAutoEta(true);beginFavoriteEta(false);
                }).show();
        });
        content.addView(autoEtaCheck);
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        favoriteDialog=new AlertDialog.Builder(this).setTitle("Favoritos").setView(scroll).setNegativeButton("Fechar",null).create();
        favoriteDialog.setOnDismissListener(d->{favoriteDialog=null;favoritesRows=null;etaStatusView=null;autoEtaCheck=null;});
        renderFavorites();favoriteDialog.show();
    }
    private void setAutoEta(boolean enabled){
        autoEta=enabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean("favorite-auto-eta",enabled).apply();
        if(autoEtaCheck!=null)autoEtaCheck.setChecked(enabled);
    }
    private void renderFavorites(){
        if(favoritesRows==null)return;
        favoritesRows.removeAllViews();
        long now=System.currentTimeMillis();
        for(int i=0;i<FavoriteBook.CAPACITY;i++){
            final int slot=i;FavoriteBook.Place place=favorites.get(i);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);favoritesRows.addView(row);
            Button navigate=button(row,place==null?"Definir "+FavoriteBook.slotLabel(i):place.name+" · Navegar",
                ()->{if(place==null)editFavorite(slot);else navigateFavorite(place);});
            primaryWidth(navigate,1);
            if(place!=null){
                button(row,"Editar",()->editFavorite(slot));
                TextView etaText=new TextView(this);etaText.setPadding(dp(8),0,dp(8),dp(5));
                if(FavoriteBook.fresh(etaTime[i],now)){
                    long age=(now-etaTime[i])/60_000L;
                    etaText.setText(etaMinutes[i]+" min estimados · "+(etaTraffic[i]?"trânsito considerado":"sem trânsito em tempo real")+
                        (age<1?" · há menos de 1 min":" · há "+age+" min")+
                        (etaFail[i]==null?"":" · última consulta falhou"));
                }else etaText.setText(etaFail[i]==null?"Sem estimativa recente":etaFail[i]);
                favoritesRows.addView(etaText);
            }
        }
        if(etaStatusView!=null)etaStatusView.setText(etaStatus);
    }
    private void editFavorite(int slot){
        FavoriteBook.Place old=favorites.get(slot);
        EditText label=new EditText(this);label.setSingleLine(true);
        label.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        label.setText(old==null?FavoriteBook.slotLabel(slot):old.name);
        AlertDialog.Builder edit=new AlertDialog.Builder(this).setTitle(old==null?"Novo favorito":"Editar favorito")
            .setView(label).setNegativeButton("Cancelar",null)
            .setPositiveButton(old==null?"Escolher no mapa":"Guardar nome",(d,w)->{
                String name=FavoriteBook.name(label.getText().toString());
                if(name.isEmpty()){voiceToast("Escreve um nome.");return;}
                if(old==null)chooseFavoritePoint(slot,name);
                else if(favorites.put(slot,name,old.lon,old.lat))saveFavorite(slot);
            });
        if(old!=null)edit.setNeutralButton("Mais opções",(d,w)->new AlertDialog.Builder(this).setTitle("Alterar favorito")
            .setItems(new String[]{"Mudar ponto no mapa","Remover favorito"},(j,index)->{
                if(index==0)chooseFavoritePoint(slot,old.name);
                else new AlertDialog.Builder(this).setTitle("Remover este favorito?")
                    .setNegativeButton("Cancelar",null).setPositiveButton("Remover",(a,b)->{
                        favorites.remove(slot);saveFavorite(slot);
                    }).show();
            }).show());
        edit.show();
    }
    private void chooseFavoritePoint(int slot,String name){
        if(tracking){voiceToast("Pausa a navegação antes de escolher um ponto.");return;}
        if(favoriteDialog!=null)favoriteDialog.dismiss();
        cancelReportPin();favoritePin=slot;favoritePinName=name;
        gpsUi.removeCallbacks(favoritePinTimeout);gpsUi.postDelayed(favoritePinTimeout,90_000);
        routingStatus.setText("Toca no mapa para guardar "+name+" como favorito.");
    }
    private void saveFavorite(int slot){
        cancelFavoriteEta();
        etaTime[slot]=0;etaFail[slot]=null;
        getPreferences(MODE_PRIVATE).edit().putString("favorites-v1",favorites.encode())
            .remove("favorite-eta-age-"+slot).remove("favorite-eta-minutes-"+slot).remove("favorite-eta-live-"+slot).apply();
        etaMessage("Favoritos guardados neste telemóvel.");
        if(map!=null)map.getStyle(this::drawFavoriteMarkers);
    }
    private long nowAccount(){return System.currentTimeMillis()/1000;}
    private void showAccountSession(long epoch,long expiry){
        cloudAvatar=AvatarSyncService.NONE;
        accountMap.start(epoch,expiry);
        updateAccountHeader();
        gpsUi.removeCallbacks(expireAccountMap);
        gpsUi.postDelayed(expireAccountMap,Math.max(1,(expiry-nowAccount())*1000L+250L));
        if(map!=null)map.getStyle(this::drawAccountMarkers);
    }
    private void hideAccountMap(){
        gpsUi.removeCallbacks(expireAccountMap);
        accountMap.clear();accountProfile=null;cloudAvatar=AvatarSyncService.NONE;updateAccountHeader();
        if(map!=null&&!isDestroyed())map.getStyle(this::drawAccountMarkers);
    }
    private int avatarStyle(){return DriveAvatar.choice(getPreferences(MODE_PRIVATE).getInt("avatar-style",0));}
    private void updateAccountHeader(){
        if(accountHeader==null)return;
        boolean active=accountMap.active(nowAccount());
        accountHeader.setImageResource(active?R.drawable.drive_account_active:R.drawable.drive_account);
        AccountProfile profile=active?accountProfile:null;
        if(active)accountHeader.setImageBitmap(DriveAvatar.draw(dp(34),cloudAvatar==AvatarSyncService.NONE?avatarStyle():cloudAvatar,true));
        String identity=profile!=null&&!profile.name.isEmpty()?": "+profile.name:"";
        accountHeader.setContentDescription(active?(incidentEnglish()?"Google Account, signed in":"Conta Google, sessão iniciada")+identity:
            (incidentEnglish()?"Google Account, sign-in options":"Conta Google, opções de início de sessão"));
    }
    private void drawAccountMarkers(Style style){
        if(accountFavorites==null)return;
        FeatureCollection data=FavoriteMapData.collection(accountMap.book(nowAccount()));
        GeoJsonSource source=style.getSourceAs(ACCOUNT_FAVORITES);
        if(source!=null){source.setGeoJson(data);return;}
        FavoriteMarkers.images(style);
        style.addSource(new GeoJsonSource(ACCOUNT_FAVORITES,data));
        SymbolLayer symbols=new SymbolLayer(ACCOUNT_FAVORITES,ACCOUNT_FAVORITES)
            .withProperties(iconImage(Expression.get("icon")),org.maplibre.android.style.layers.PropertyFactory.iconSize(1f),iconAnchor(org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM),
                iconOffset(new Float[]{13f,-3f}),iconAllowOverlap(true),iconIgnorePlacement(true));
        style.addLayer(symbols);
    }
    private boolean showAccountMarker(LatLng selected){
        if(accountFavorites==null||map==null||!accountMap.active(nowAccount()))return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        final long visibleEpoch=accountMap.generation();
        FavoriteBook pins=accountMap.book(nowAccount());
        for(Feature f:map.queryRenderedFeatures(favoriteMarkerHit(p),ACCOUNT_FAVORITES)){
            Number slot=incidentNumber(f,"slot");
            FavoriteBook.Place place=slot!=null?pins.get(slot.intValue()):null;
            if(place==null)continue;
            boolean en=incidentEnglish();
            new AlertDialog.Builder(this).setTitle(place.name)
                .setMessage(en?"Private account favourite. Only choosing routing sends this point to the routing service.":
                    "Favorito privado da conta. O ponto só é enviado ao serviço de rotas se escolheres navegar.")
                .setPositiveButton(en?"Use as destination":"Usar como destino",(d,w)->{
                    if(accountMap.generation()==visibleEpoch&&accountMap.active(nowAccount())&&!tracking)manualRoutePoint(new LatLng(place.lat,place.lon),false);
                }).setNegativeButton(en?"Close":"Fechar",null).show();
            return true;
        }
        return false;
    }
    private void drawFavoriteMarkers(Style style){
        FeatureCollection data=FavoriteMapData.collection(favorites);
        GeoJsonSource source=style.getSourceAs(FAVORITE_MARKERS);
        if(source!=null){source.setGeoJson(data);return;}
        FavoriteMarkers.images(style);
        style.addSource(new GeoJsonSource(FAVORITE_MARKERS,data));
        SymbolLayer symbols=new SymbolLayer(FAVORITE_MARKERS,FAVORITE_MARKERS)
            .withProperties(iconImage(Expression.get("icon")),org.maplibre.android.style.layers.PropertyFactory.iconSize(1f),iconAnchor(org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM),iconAllowOverlap(true),iconIgnorePlacement(true));
        if(style.getLayer("ignispyro-gps")!=null)style.addLayerBelow(symbols,"ignispyro-gps");
        else style.addLayer(symbols);
    }
    private RectF favoriteMarkerHit(PointF p){
        int slack=dp(FavoriteMarkers.HIT_SLACK_DP);
        return new RectF(p.x-slack,p.y-slack,p.x+slack,p.y+slack);
    }
    private boolean showFavoriteMarker(LatLng selected){
        if(map==null)return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        RectF hit=favoriteMarkerHit(p);
        java.util.LinkedHashMap<Integer,FavoriteBook.Place> items=new java.util.LinkedHashMap<>();
        for(Feature f:map.queryRenderedFeatures(hit,FAVORITE_MARKERS)){
            Number slot=incidentNumber(f,"slot");
            FavoriteBook.Place place=slot!=null?favorites.get(slot.intValue()):null;
            if(place!=null)items.put(place.slot,place);
        }
        if(items.isEmpty())return false;
        boolean en=incidentEnglish();
        FavoriteBook.Place[] places=items.values().toArray(new FavoriteBook.Place[0]);
        if(places.length==1){showFavoriteCard(places[0],en);return true;}
        String[] names=new String[places.length];
        for(int i=0;i<places.length;i++) names[i]=places[i].name;
        new AlertDialog.Builder(this).setTitle(en?"Private favourites":"Favoritos privados")
            .setItems(names,(dialog,i)->showFavoriteCard(places[i],en))
            .setNegativeButton(en?"Close":"Fechar",null).show();
        return true;
    }
    private void showFavoriteCard(FavoriteBook.Place place,boolean en){
        new AlertDialog.Builder(this).setTitle(place.name)
            .setMessage(en?"Private favourite · Saved only on this phone":"Favorito privado · Guardado só neste telemóvel")
            .setPositiveButton(en?"Navigate":"Navegar",(d,w)->navigateFavorite(place))
            .setNeutralButton(en?"Options":"Opções",(d,w)->new AlertDialog.Builder(this).setTitle(place.name)
                .setItems(en?new String[]{"Edit favourite","Create private POI"}:new String[]{"Editar favorito","Criar ponto de interesse privado"},
                    (a,i)->{if(i==0)editFavorite(place.slot);else if(canChooseMapPoint())privatePoi.add(place.lat,place.lon,place.name);})
                .setNegativeButton(en?"Close":"Fechar",null).show())
            .setNegativeButton(en?"Close":"Fechar",null).show();
    }

    private void navigateFavorite(FavoriteBook.Place place){
        if(tracking){voiceToast("Pausa a navegação atual antes de escolher outro destino.");return;}
        if(map==null)return;
        if(favoriteDialog!=null)favoriteDialog.dismiss();
        cancelFavoriteEta();
        chooseRoute(new LatLng(place.lat,place.lon));
    }
    private void etaMessage(String text){etaStatus=text;renderFavorites();}
    private void beginFavoriteEta(boolean automatic){
        if(!foreground||miniMap||etaBusy||(automatic&&!autoEta))return;
        if(tracking||selecting){if(!automatic)etaMessage("Termina a seleção ou pausa a navegação para atualizar tempos.");return;}
        if(favorites.places().isEmpty()){etaMessage("Guarda pelo menos um destino.");return;}
        if(!hasPrecisePermission()){etaMessage("Sem GPS preciso. Confirma a permissão nas Opções.");return;}
        long now=System.currentTimeMillis();
        if(!FavoriteBook.canSend(getPreferences(MODE_PRIVATE).getLong("favorite-eta-last",0),now)){
            etaMessage("Os tempos só podem ser atualizados a cada dois minutos.");return;
        }
        etaManager=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(etaManager==null){etaMessage("Localização indisponível.");return;}
        try{
            if(!etaManager.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                stopEtaLocation();etaMessage("Sem GPS preciso para atualizar tempos.");return;
            }
            etaBusy=true;etaMessage("A obter posição GPS precisa…");
            Location recent=etaManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(recent!=null&&captureEtaOrigin(recent))return;
            etaManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,etaListener);
            gpsUi.postDelayed(etaTimeout,12000);
        }catch(SecurityException|IllegalArgumentException ex){
            stopEtaLocation();etaBusy=false;etaMessage("Não foi possível obter GPS preciso.");
        }
    }
    private void stopEtaLocation(){
        gpsUi.removeCallbacks(etaTimeout);
        if(etaManager!=null){
            try{etaManager.removeUpdates(etaListener);}catch(SecurityException ignored){}
            etaManager=null;
        }
    }
    private void cancelFavoriteEta(){
        ++etaGeneration;stopEtaLocation();
        if(etaBusy)etaStatus="Atualização de tempos interrompida.";
        etaBusy=false;
        if(etaCancel!=null){RouteService.CancelRoute old=etaCancel;etaCancel=null;new Thread(old::cancel,"cancel-eta").start();}
    }
    private boolean captureEtaOrigin(Location location){
        long stamp=location.getElapsedRealtimeNanos()/1_000_000;
        if(!foreground||miniMap||!etaBusy||etaManager==null||!LocationManager.GPS_PROVIDER.equals(location.getProvider())||
            !location.hasAccuracy()||location.getAccuracy()>30||!FreeGps.precise(location.getAccuracy(),stamp,SystemClock.elapsedRealtime())||
            !RouteService.inIberia(location.getLongitude(),location.getLatitude()))return false;
        stopEtaLocation();
        long now=System.currentTimeMillis();
        if(!FavoriteBook.canSend(getPreferences(MODE_PRIVATE).getLong("favorite-eta-last",0),now)){
            etaBusy=false;etaMessage("Aguarda dois minutos antes de atualizar de novo.");return true;
        }
        final java.util.List<FavoriteBook.Place> batch=favorites.places();
        final long generation=++etaGeneration;
        final RouteService.CancelRoute cancel=new RouteService.CancelRoute();etaCancel=cancel;
        final double lon=location.getLongitude(),lat=location.getLatitude();
        final String language=voiceLanguage;
        getPreferences(MODE_PRIVATE).edit().putLong("favorite-eta-last",now).apply();
        etaMessage("A estimar tempos para "+batch.size()+" favorito(s)…");
        etaIo.submit(()->{
            boolean limited=false;int ok=0;
            for(FavoriteBook.Place place:batch){
                if(generation!=etaGeneration||cancel.cancelled()||Thread.currentThread().isInterrupted())return;
                try{
                    RouteService.Result r=RouteService.fetch(BuildConfig.ROUTING_BASE,lon,lat,place.lon,place.lat,language,cancel);
                    final int mins=(int)Math.max(1,Math.min(999,Math.round(r.duration/60)));
                    final long observed=System.currentTimeMillis();
                    runOnUiThread(()->{
                        if(generation!=etaGeneration||!foreground||favorites.get(place.slot)!=place)return;
                        etaTime[place.slot]=observed;etaMinutes[place.slot]=mins;etaTraffic[place.slot]=r.liveTraffic;
                        etaFail[place.slot]=null;
                        getPreferences(MODE_PRIVATE).edit().putLong("favorite-eta-age-"+place.slot,observed)
                            .putInt("favorite-eta-minutes-"+place.slot,mins).putBoolean("favorite-eta-live-"+place.slot,r.liveTraffic).apply();
                        renderFavorites();
                    });ok++;
                }catch(Exception failure){
                    limited=failure instanceof RouteService.Unavailable&&((RouteService.Unavailable)failure).status==429;
                    final String label=limited?"Limite temporário de consultas":
                        failure instanceof RouteService.NoRoute?"Sem rota encontrada":"Estimativa indisponível";
                    runOnUiThread(()->{
                        if(generation!=etaGeneration||!foreground||favorites.get(place.slot)!=place)return;
                        etaFail[place.slot]=label;renderFavorites();
                    });
                    if(limited)break;
                }
            }
            final String result=limited?"Limite temporário de consultas. Tenta mais tarde.":
                ok>0?"Estimativas calculadas para a hora atual.":"Não foi possível atualizar os tempos.";
            runOnUiThread(()->{
                if(generation!=etaGeneration||!foreground)return;
                etaCancel=null;etaBusy=false;etaMessage(result);
            });
        });
        return true;
    }
    private boolean canChooseMapPoint(){
        return foreground&&!miniMap&&!tracking&&!selectReportPin&&favoritePin<0&&map!=null;
    }
    private void heldMapPoint(float x,float y){
        if(!canChooseMapPoint())return;
        LatLng latLng=map.getProjection().fromScreenLocation(new PointF(x,y));
        SearchPoint point=SearchPoint.of(latLng.getLatitude(),latLng.getLongitude());
        if(point==null){voiceToast("Seleciona um ponto em Portugal ou Espanha peninsular.");return;}
        selectMapPoint(point,null,false);
    }
    private Button zoomButton(boolean plus){
        boolean en=incidentEnglish();
        Button button=new Button(this);
        button.setText(plus?"+":"−");button.setTextSize(25);button.setTextColor(Color.WHITE);
        button.setPadding(0,0,0,dp(2));button.setMinWidth(0);button.setMinimumWidth(0);
        button.setMinHeight(0);button.setMinimumHeight(0);button.setGravity(Gravity.CENTER);
        button.setContentDescription(plus?(en?"Zoom in":"Aproximar mapa"):(en?"Zoom out":"Afastar mapa"));
        button.setElevation(dp(4));
        GradientDrawable fill=new GradientDrawable();fill.setColor(0xe6112536);fill.setCornerRadius(dp(12));
        fill.setStroke(dp(1),0xaaFFFFFF);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44FFFFFF),fill,null));
        button.setOnClickListener(v->changeMapZoom(plus?1:-1));
        return button;
    }
    private void changeMapZoom(int direction){
        if(!foreground||miniMap||map==null)return;
        double current=map.getCameraPosition().zoom;
        double zoom=FollowCamera.stepZoom(current,map.getMinZoomLevel(),map.getMaxZoomLevel(),direction);
        if(!Double.isFinite(zoom)||zoom==current)return;
        // A button is not a GPS fix and does not cancel tracking, voice or route progress.
        if(tracking&&followCamera.following())followCamera.zoomChoice(zoom);
        map.moveCamera(CameraUpdateFactory.zoomTo(zoom));
    }


    private ImageButton searchFab(){
        ImageButton button=new ImageButton(this);
        button.setContentDescription(incidentEnglish()?"Search for an address or coordinates":"Pesquisar morada ou coordenadas");
        button.setPadding(dp(13),dp(13),dp(13),dp(13));
        button.setElevation(dp(4));
        GradientDrawable fill=new GradientDrawable();fill.setColor(0xe60e2233);fill.setShape(GradientDrawable.OVAL);
        fill.setStroke(dp(1),0xaaFFFFFF);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44FFFFFF),fill,null));
        Bitmap bitmap=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4.5f);paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawCircle(20,19,11,paint);canvas.drawLine(28,27,40,39,paint);
        button.setImageBitmap(bitmap);button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setOnClickListener(v->openAddressSearch());return button;
    }
    private void openAddressSearch(){
        if(!canChooseMapPoint()){voiceToast("Pausa a navegação antes de pesquisar.");return;}
        boolean en=incidentEnglish();
        final EditText query=new EditText(this);
        query.setSingleLine(true);query.setHint(en?"Public street, place or coordinates":"Rua, local público ou coordenadas");
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        AlertDialog form=new AlertDialog.Builder(this).setTitle(en?"Find a place":"Pesquisar no mapa")
            .setMessage(en?"Coordinates and place names stay on this phone. Online searches are for public streets and places only, without house numbers.":"Coordenadas e localidades ficam no telemóvel. Pesquisa online só para ruas e locais públicos, sem números de porta.")
            .setView(query).setNegativeButton(en?"Cancel":"Cancelar",null)
            .setNeutralButton(en?"Map centre":"Centro do mapa",(d,w)->{
                if(!canChooseMapPoint())return;
                LatLng centre=map.getCameraPosition().target;
                SearchPoint point=centre==null?null:SearchPoint.of(centre.getLatitude(),centre.getLongitude());
                if(point!=null)selectMapPoint(point,null,false);else voiceToast(en?"Centre the map in mainland Portugal or Spain.":"Centra o mapa em Portugal ou Espanha peninsular.");
            })
            .setPositiveButton(en?"Search":"Pesquisar",(d,w)->addressLookup(query.getText().toString())).create();
        query.setOnEditorActionListener((v,id,event)->{
            if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
            form.dismiss();addressLookup(query.getText().toString());return true;
        });
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        form.show();
    }
    private void addressLookup(String value){
        if(!canChooseMapPoint())return;
        boolean en=incidentEnglish();
        String query=IncidentCatalog.cleanText(value,120);
        SearchPoint coordinates=SearchPoint.coordinates(query);
        if(coordinates!=null){selectMapPoint(coordinates,null,true);return;}
        if(SearchPoint.looksLikeCoordinates(query)){
            voiceToast(en?"Coordinates outside mainland Portugal or Spain.":"Coordenadas fora de Portugal ou Espanha peninsular.");return;
        }
        if(query.length()<3){voiceToast(en?"Enter at least three characters.":"Escreve pelo menos três caracteres.");return;}
        searchAddressResults(query,en);
    }
    private void selectMapPoint(SearchPoint p,String name,boolean moveMap){
        if(!canChooseMapPoint())return;
        selectedSearchPoint=p;selectedSearchLabel=name;
        map.getStyle(this::drawSearchPin);
        if(moveMap)center(p.lat,p.lon,Math.max(14.5,map.getCameraPosition().zoom));
        showMapPoint(p,name);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PrivatePoiFeature.PICK&&privatePoi!=null)privatePoi.result(resultCode,data);
    }
    private void drawPrivatePoi(Style style){
        java.util.ArrayList<Feature> marks=new java.util.ArrayList<>();
        for(PrivatePoiBook.Place p:privatePoi.all()){
            Feature f=Feature.fromGeometry(Point.fromLngLat(p.lon,p.lat));f.addStringProperty("poi-id",p.id);
            marks.add(f);
        }
        FeatureCollection data=FeatureCollection.fromFeatures(marks);
        GeoJsonSource existing=style.getSourceAs(PRIVATE_POI);if(existing!=null){existing.setGeoJson(data);return;}
        style.addImage("private-poi-marker",FavoriteMarkers.make(4));
        style.addSource(new GeoJsonSource(PRIVATE_POI,data));
        style.addLayer(new SymbolLayer(PRIVATE_POI,PRIVATE_POI).withProperties(iconImage("private-poi-marker"),
            iconAnchor(org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM),iconAllowOverlap(true),iconIgnorePlacement(true)));
    }
    private boolean showPrivatePoi(LatLng selected){
        if(!canChooseMapPoint())return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        for(Feature f:map.queryRenderedFeatures(favoriteMarkerHit(p),PRIVATE_POI)){
            var place=privatePoi.get(f.getStringProperty("poi-id"));
            if(place!=null){privatePoi.details(place);return true;}
        }
        return false;
    }
    private void drawSearchPin(Style style){
        FeatureCollection data=selectedSearchPoint==null?FeatureCollection.fromFeatures(new Feature[0]):
            FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(selectedSearchPoint.lon,selectedSearchPoint.lat)));
        GeoJsonSource source=style.getSourceAs(MAP_SEARCH_PIN);
        if(source!=null){source.setGeoJson(data);return;}
        style.addSource(new GeoJsonSource(MAP_SEARCH_PIN,data));
        style.addImage(FavoriteMarkers.POI,FavoriteMarkers.make(3));
        SymbolLayer marker=new SymbolLayer(MAP_SEARCH_PIN,MAP_SEARCH_PIN)
            .withProperties(iconImage(FavoriteMarkers.POI),org.maplibre.android.style.layers.PropertyFactory.iconSize(1f),
                iconAnchor(org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM),
                iconAllowOverlap(true),iconIgnorePlacement(true));
        style.addLayer(marker);
    }
    private boolean showSearchPin(LatLng selected){
        if(!canChooseMapPoint()||selectedSearchPoint==null)return false;
        PointF p=map.getProjection().toScreenLocation(selected);
        if(map.queryRenderedFeatures(favoriteMarkerHit(p),MAP_SEARCH_PIN).isEmpty())return false;
        showMapPoint(selectedSearchPoint,selectedSearchLabel);return true;
    }
    private void showMapPoint(SearchPoint p,String name){
        if(!canChooseMapPoint())return;
        boolean en=incidentEnglish();
        String title=name==null?(en?"Point on the map":"Ponto no mapa"):name;
        String[] options=en?new String[]{"Navigate from my GPS position","Set as route start","Set as route destination","Save to favourites","Copy coordinates","Remove pin","Create private POI"}:
            new String[]{"Navegar a partir do meu GPS","Definir como partida","Definir como destino","Guardar nos favoritos","Copiar coordenadas","Retirar marcador","Criar ponto de interesse privado"};
        new AlertDialog.Builder(this).setTitle(title+"\n"+p.formatted()).setItems(options,(dialog,i)->{
            if(!canChooseMapPoint())return;
            LatLng position=new LatLng(p.lat,p.lon);
            switch(i){
                case 0: chooseRoute(position);break;
                case 1: manualRoutePoint(position,true);break;
                case 2: manualRoutePoint(position,false);break;
                case 3: saveMapPoint(p,name,en);break;
                case 4:
                    android.content.ClipboardManager copy=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    android.content.ClipData clip=android.content.ClipData.newPlainText(en?"Coordinates":"Coordenadas",p.formatted());
                    if(Build.VERSION.SDK_INT>=33){
                        android.os.PersistableBundle privateClip=new android.os.PersistableBundle();
                        privateClip.putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true);
                        clip.getDescription().setExtras(privateClip);
                    }
                    if(copy!=null){copy.setPrimaryClip(clip);voiceToast(en?"Coordinates copied":"Coordenadas copiadas");}
                    break;
                case 5: selectedSearchPoint=null; selectedSearchLabel=null;map.getStyle(this::drawSearchPin);break;
                case 6: privatePoi.add(p.lat,p.lon,name);break;
            }
        }).setNegativeButton(en?"Close":"Fechar",null).show();
    }
    private void manualRoutePoint(LatLng p,boolean start){
        if(!canChooseMapPoint()||!RouteService.isValidBase(BuildConfig.ROUTING_BASE))return;
        if(!start&&selecting&&origin!=null){mapClick(p);return;}
        if(start&&selecting&&origin==null&&favoriteTarget!=null){mapClick(p);return;}
        clearRoute();
        selecting=true;routeControls.setVisibility(View.VISIBLE);
        if(start){
            mapClick(p);
        }else{
            favoriteTarget=p;destinationControls.setVisibility(View.GONE);
            routingStatus.setText(incidentEnglish()?"Tap the map to set the starting point.":"Toca no mapa para marcar o ponto de partida.");
        }
    }
    private void saveMapPoint(SearchPoint p,String name,boolean en){
        if(!canChooseMapPoint())return;
        String[] slots=new String[FavoriteBook.CAPACITY];
        for(int i=0;i<slots.length;i++){
            FavoriteBook.Place old=favorites.get(i);
            String base=en?(i==0?"Home":i==1?"Work":"Place "+(i-1)):FavoriteBook.slotLabel(i);
            slots[i]=old==null?base:base+" · "+old.name;
        }
        new AlertDialog.Builder(this).setTitle(en?"Save point on this phone":"Guardar ponto neste telemóvel")
            .setItems(slots,(dialog,slot)->editPinnedFavorite(p,name,slot,en))
            .setNegativeButton(en?"Cancel":"Cancelar",null).show();
    }
    private void editPinnedFavorite(SearchPoint p,String name,int slot,boolean en){
        if(!canChooseMapPoint())return;
        FavoriteBook.Place old=favorites.get(slot);
        String slotName=en?(slot==0?"Home":slot==1?"Work":"Place "+(slot-1)):FavoriteBook.slotLabel(slot);
        String clean=FavoriteBook.name(name);
        String defaultName=old!=null?old.name:(slot<2||clean.isEmpty()||clean.length()>40?slotName:clean);
        EditText field=new EditText(this);
        field.setSingleLine(true);field.setHint(en?"Favourite name":"Nome do favorito");
        field.setContentDescription(en?"Favourite name":"Nome do favorito");
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        field.setText(defaultName);
        String note=old==null?(en?"Stored only on this phone.":"Guardado só neste telemóvel."):
            (en?"This replaces the previous point in this slot.":"O ponto anterior deste favorito será substituído.");
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle(slotName).setMessage(note).setView(field)
            .setNegativeButton(en?"Cancel":"Cancelar",null).setPositiveButton(en?"Save":"Guardar",null).create();
        confirm.setOnShowListener(dialog->confirm.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!canChooseMapPoint())return;
            String label=FavoriteBook.name(field.getText().toString());
            if(!favorites.put(slot,label,p.lon,p.lat)){field.setError(en?"Enter a name":"Escreve um nome");return;}
            saveFavorite(slot);selectedSearchPoint=null;selectedSearchLabel=null;map.getStyle(this::drawSearchPin);
            confirm.dismiss();voiceToast(en?"Favourite saved":"Favorito guardado");
        }));
        confirm.show();
    }
    private void searchAddressResults(String query,boolean en){
        ArrayList<LocalitySearch.Hit> offline=readLocalities(query);
        if(offline.isEmpty()){confirmPublicSearch(query,en);return;}
        showAddressChoices(offline,en,en?"Places · GeoNames (offline)":"Localidades · GeoNames (offline)",query);
    }
    private static final String OSM_POLICY="https://operations.osmfoundation.org/policies/nominatim/";
    private static final String OSM_COPYRIGHT="https://www.openstreetmap.org/copyright";
    private void openOsmInfo(String url){
        try{
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)));
        }catch(android.content.ActivityNotFoundException ignored){}
    }
    private void confirmPublicSearch(String query,boolean en){
        if(!canChooseMapPoint())return;
        if(!AddressService.publicQuery(query)){
            voiceToast(en?"Use a public street or place name, without numbers or personal data.":"Usa só uma rua ou local público, sem números nem dados pessoais.");
            return;
        }
        new AlertDialog.Builder(this).setTitle(en?"Search public places online?":"Pesquisar um local público online?")
            .setMessage(en?"Only what you typed goes to OpenStreetMap Nominatim through IGNISPYRO. Do not send private addresses, house numbers or personal data. GPS and favourites are not sent. Use for occasional searches only.":"Só o texto escrito é enviado à Nominatim do OpenStreetMap através do IGNISPYRO. Não envies moradas privadas, números de porta nem dados pessoais. O GPS e os favoritos não são enviados. Usa apenas para pesquisas pontuais.")
            .setNeutralButton(en?"Usage policy":"Política de utilização",(d,w)->openOsmInfo(OSM_POLICY))
            .setNegativeButton(en?"Cancel":"Cancelar",null)
            .setPositiveButton(en?"Search public place":"Pesquisar local público",(d,w)->requestAddress(query,en))
            .show();
    }
    private void requestAddress(String query,boolean en){
        if(!canChooseMapPoint())return;
        if(!RouteService.isValidBase(BuildConfig.ROUTING_BASE)){
            voiceToast(en?"Address lookup unavailable. Try coordinates or the map.":"Pesquisa de moradas indisponível. Tenta coordenadas ou o mapa.");return;
        }
        final int request=++addressGeneration;
        final AlertDialog progress=new AlertDialog.Builder(this).setTitle(en?"Looking up the address":"A procurar morada")
            .setMessage(en?"Searching with OpenStreetMap Nominatim via IGNISPYRO.":"Pesquisa OpenStreetMap Nominatim através do IGNISPYRO.")
            .setNegativeButton(en?"Cancel":"Cancelar",(d,w)->++addressGeneration).create();
        progress.setOnCancelListener(d->++addressGeneration);
        progress.show();
        addressIo.submit(()->{
            try{
                ArrayList<LocalitySearch.Hit> hits=AddressService.fetch(BuildConfig.ROUTING_BASE,query,en);
                runOnUiThread(()->{
                    progress.dismiss();
                    if(request!=addressGeneration||isDestroyed()||!canChooseMapPoint())return;
                    if(hits.isEmpty())voiceToast(en?"No matching address. Try including the town or postcode.":"Morada não encontrada. Experimenta incluir a localidade ou o código postal.");
                    else showOsmChoices(hits,en);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    progress.dismiss();
                    if(request!=addressGeneration||isDestroyed()||!canChooseMapPoint())return;
                    int status=e instanceof AddressService.Error?((AddressService.Error)e).status:0;
                    if(status==429)voiceToast(en?"Search limit reached. Try later or use coordinates.":"Limite de pesquisa atingido. Tenta mais tarde ou usa coordenadas.");
                    else if(status==400)voiceToast(en?"Search rejected. Use a public place or street, with no personal details.":"Pesquisa não aceite. Usa só ruas ou locais públicos, sem dados pessoais.");
                    else voiceToast(en?"Address lookup unavailable. Try coordinates or the map.":"Pesquisa de moradas indisponível. Tenta coordenadas ou o mapa.");
                });
            }
        });
    }
    private ArrayList<LocalitySearch.Hit> readLocalities(String term){
        try(InputStream input=getResources().openRawResource(R.raw.geo_iberia);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=input.read(buf))!=-1;)bytes.write(buf,0,n);
            return LocalitySearch.find(new JSONArray(new String(bytes.toByteArray(),StandardCharsets.UTF_8)),term);
        }catch(Exception e){return new ArrayList<>();}
    }
    private void showAddressChoices(ArrayList<LocalitySearch.Hit> hits,boolean en,String caption,String optionalOnlineQuery){
        if(!canChooseMapPoint())return;
        String[] labels=new String[hits.size()];
        for(int i=0;i<hits.size();i++)labels[i]=hits.get(i).label;
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(caption)
            .setItems(labels,(d,i)->{LocalitySearch.Hit hit=hits.get(i);selectMapPoint(hit.point,hit.label,true);})
            .setNegativeButton(en?"Cancel":"Cancelar",null);
        if(optionalOnlineQuery!=null)dialog.setNeutralButton(en?"Public places online":"Locais públicos online",(d,i)->confirmPublicSearch(optionalOnlineQuery,en));
        dialog.show();
    }
    private void showOsmChoices(ArrayList<LocalitySearch.Hit> hits,boolean en){
        if(!canChooseMapPoint())return;
        String[] labels=new String[hits.size()];
        for(int i=0;i<labels.length;i++)labels[i]=hits.get(i).label;
        new AlertDialog.Builder(this)
            .setTitle((en?"Public places":"Locais públicos")+"\n© OpenStreetMap contributors · ODbL")
            .setItems(labels,(d,i)->{LocalitySearch.Hit hit=hits.get(i);selectMapPoint(hit.point,hit.label,true);})
            .setNeutralButton(en?"OSM licence":"Licença OSM",(d,w)->openOsmInfo(OSM_COPYRIGHT))
            .setNegativeButton(en?"Close":"Fechar",null).show();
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
        if(action==GPS_FREE&&foreground&&!tracking&&hasApproximatePermission()&&!hasPrecisePermission()){
            startFree();return;
        }
        gpsPermission.begin(action,foreground,hasPrecisePermission(),gpsHost);
    }
    private boolean hasApproximatePermission(){
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
            ||hasPrecisePermission();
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
        if(action==GPS_FREE&&foreground&&hasApproximatePermission()){startFree();return;}
        if(action==GPS_REPORT)setCommunityMessage("GPS sem permissão. Reporta com um ponto no mapa.");
        else if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)
            routingStatus.setText("Só tens localização aproximada. Ativa «Usar localização precisa» nas permissões do Android para navegar.");
        else routingStatus.setText(action==GPS_FREE?"Condução livre requer localização precisa durante a utilização.":
            action==GPS_ORIGIN?"GPS sem permissão. Toca na partida no mapa.":
            "Autoriza a localização precisa durante a utilização para navegar.");
    }
    private void performGps(int action){
        switch(GpsDispatch.select(action,tracking,selecting,origin==null,reportType!=null,
            currentRoute!=null && gpsProgress!=null && gpsProgress.isUsable())){
            case REPORT: break;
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
        if(favoriteTarget!=null){favoriteAutoGuide=true;mapClick(favoriteTarget);return true;}
        destinationControls.setVisibility(android.view.View.VISIBLE);
        routingStatus.setText("Partida GPS definida. Toca no destino ou pesquisa uma localidade.");
        return true;
    }
    private void startFollowing(){
        if(!foreground||currentRoute==null) return;
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try {
            if(gps==null||!locationOn()){
                routingStatus.setText("Ativa a localização do Android para seguir a rota.");
                return;
            }
            cancelFavoriteEta();
            tracking=true;routeGpsStamp=0;fix=null;
            followCamera.start();
            gpsOverlay.setContentDescription("Recentrar GPS");
            updatePictureInPicture();
            followButton.setText("Pausar GPS");
            communityLiveButton.setVisibility(android.view.View.VISIBLE);
            routingStatus.setText("A localizar. As instruções só começam com GPS preciso.");
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if(!startTrackingProviders()){
                stopFollowing("Localização indisponível. Vê Precisão da localização nas Opções.");
                return;
            }
            gpsUi.postDelayed(gpsTimeout,8500);
            Location latest=hasPrecisePermission()&&providerOn(LocationManager.GPS_PROVIDER)?
                gps.getLastKnownLocation(LocationManager.GPS_PROVIDER):null;
            if(latest!=null&&latest.hasAccuracy()&&latest.getAccuracy()<=30&&
                FreeGps.precise(latest.getAccuracy(),latest.getElapsedRealtimeNanos()/1_000_000,SystemClock.elapsedRealtime()))
                onFix(latest);
        } catch(SecurityException|IllegalArgumentException ex) {
            stopFollowing("GPS indisponível ou localização precisa não autorizada.");
        }
    }
    private void stopFollowing(String status) {
        pauseVoice();
        tracking=false;
        if(miniMap){setMiniMap(false);finish();}
        updatePictureInPicture();
        boolean wasFree=freeTracking;
        freeTracking=false;freeHeading=Double.NaN;freeGps.reset();followCamera.stop();
        if(wasFree&&routeControls!=null)routeControls.setVisibility(currentRoute==null?android.view.View.GONE:android.view.View.VISIBLE);
        if(wasFree&&routeButton!=null)routeButton.setVisibility(android.view.View.VISIBLE);
        freeCommunity=false;
        if(communityLiveButton!=null){communityLiveButton.setText("Relatos ao vivo");communityLiveButton.setVisibility(android.view.View.GONE);}
        if(wasFree&&foreground){gpsUi.removeCallbacks(reportsTick);gpsUi.post(reportsTick);}
        if(wasFree&&map!=null)map.getStyle(this::drawRoute);
        if(freeButton!=null)freeButton.setText("Condução livre");
        if(gpsOverlay!=null)gpsOverlay.setContentDescription("Localizar e acompanhar GPS");
        gpsUi.removeCallbacks(gpsTimeout);
        gpsUi.removeCallbacks(approxTick);
        approximate.clear();lastApproxCamera=null;
        if(gps!=null) {
            try{gps.removeUpdates(listener);}catch(SecurityException ignored){}
            try{gps.removeUpdates(approximateListener);}catch(SecurityException ignored){}
            gps=null;
        }
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(followButton!=null) followButton.setText("Iniciar navegação");
        fix=null;
        updateVehicleMarker();
        if(status!=null&&routingStatus!=null)routingStatus.setText(status);
    }
    private void onFix(Location location){
        if(!LocationManager.GPS_PROVIDER.equals(location.getProvider()))return;
        if(foreground&&ReportGate.recent(reportStamp(location),SystemClock.elapsedRealtime())&&
            (lastReportLocation==null||reportStamp(location)>reportStamp(lastReportLocation)))lastReportLocation=new Location(location);
        if(findingOrigin){setGpsOrigin(location);return;}
        if(freeTracking){onFreeFix(location);return;}
        if(!navigationVisible()||!tracking||gpsProgress==null||currentRoute==null)return;
        long fixMs=location.getElapsedRealtimeNanos()/1_000_000;
        long nowMs=SystemClock.elapsedRealtime();
        if(fixMs<=routeGpsStamp||fixMs>nowMs)return;
        routeGpsStamp=fixMs;
        Progress.Point position=new Progress.Point(location.getLongitude(),location.getLatitude());
        int step=gpsProgress.update(position,location.hasAccuracy()?location.getAccuracy():Double.NaN,fixMs,nowMs);
        if(step==Progress.UNRELIABLE) {
            pauseVoice();
            fix=null;followCamera.lost();lastApproxCamera=null;
            offerApproximate(location,ApproxPosition.WEAK_GNSS);
            refreshApproximation();
            return;
        }
        gpsUi.removeCallbacks(gpsTimeout);
        gpsUi.postDelayed(gpsTimeout,Math.max(1,8500-(nowMs-fixMs)));
        fix=position;
        freeHeading=FreeGps.heading(location.hasSpeed()?location.getSpeed():Double.NaN,
            location.hasBearing()?location.getBearing():Double.NaN,headingAccuracy(location));
        followCamera.fix(fix.lat,fix.lon,freeHeading,fixMs,nowMs);
        applyFollowCamera();
        updateVehicleMarker();
        if(step==Progress.OFF_ROUTE){
            pauseVoice();
            routingStatus.setText("Fora do percurso ou longe da partida. Não há recálculo automático.");
        }else if(step==Progress.FINISHED)stopFollowing("Chegaste ao destino.");
        else {
            routingStatus.setText(currentRoute.steps.get(step));
            speakRouteStep(location,step,fixMs,nowMs);
        }
    }
    private void toggleFree(){
        if(freeTracking){stopFollowing("Condução livre parada.");return;}
        if(tracking){routingStatus.setText("Pára a navegação da rota antes de iniciar condução livre.");return;}
        if(selecting){routingStatus.setText("Termina a seleção da rota, ou toca em Limpar, antes de condução livre.");return;}
        selectReportPin=false;
        requestGps(GPS_FREE);
    }
    private void toggleFreeCommunity(){
        if(!tracking)return;
        if(freeCommunity){
            freeCommunity=false;communityLiveButton.setText("Relatos ao vivo");
            setCommunityMessage("Atualização de relatos parada; os existentes expiram.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Relatos ao vivo na zona")
            .setMessage("Com o veículo parado, podes ativar relatos comunitários durante a navegação. A pesquisa envia apenas uma área aproximada do mapa; não envia coordenadas GPS exatas ou um trajeto. Os relatos são por confirmar.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Ativar nesta sessão",(dialog,w)->{
                if(!tracking||!foreground)return;
                freeCommunity=true;communityLiveButton.setText("Pausar relatos");
                gpsUi.removeCallbacks(reportsTick);gpsUi.post(reportsTick);
            }).show();
    }
    private void startFree(){
        if(!foreground||map==null)return;
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            if(gps==null||!locationOn()){
                routingStatus.setText("Ativa a localização do Android para a Condução Livre.");return;
            }
            cancelFavoriteEta();
            freeTracking=true;tracking=true;fix=null;freeGps.reset();followCamera.start();
            gpsOverlay.setContentDescription("Recentrar GPS");
            updatePictureInPicture();
            freeButton.setText("Parar GPS");
            routeControls.setVisibility(android.view.View.GONE);
            routeButton.setVisibility(android.view.View.GONE);
            dismissMapPanel();
            communityLiveButton.setVisibility(android.view.View.VISIBLE);
            setCommunityMessage("Relatos ao vivo opcionais durante GPS.");
            map.getStyle(this::drawRoute);
            routingStatus.setText("A localizar. O mapa também aceita uma posição aproximada.");
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if(!startTrackingProviders()){
                stopFollowing("Localização indisponível. Vê Precisão da localização nas Opções.");
                return;
            }
            gpsUi.postDelayed(gpsTimeout,8500);
            Location recent=hasPrecisePermission()&&providerOn(LocationManager.GPS_PROVIDER)?
                gps.getLastKnownLocation(LocationManager.GPS_PROVIDER):null;
            if(recent!=null && FreeGps.precise(recent.hasAccuracy()?recent.getAccuracy():Double.NaN,
                recent.getElapsedRealtimeNanos()/1_000_000,SystemClock.elapsedRealtime()))onFix(recent);
        }catch(SecurityException|IllegalArgumentException ex){
            stopFollowing("GPS indisponível ou localização precisa não autorizada.");
        }
    }
    private void onFreeFix(Location location){
        if(!navigationVisible()||!freeTracking||map==null)return;
        long stamp=location.getElapsedRealtimeNanos()/1_000_000;
        long now=SystemClock.elapsedRealtime();
        if(freeGps.alreadySeen(stamp))return;
        if(!freeGps.accept(location.getLongitude(),location.getLatitude(),
            location.hasAccuracy()?location.getAccuracy():Double.NaN,stamp,now)){
            fix=null;followCamera.lost();lastApproxCamera=null;
            offerApproximate(location,ApproxPosition.WEAK_GNSS);
            refreshApproximation();
            return;
        }
        fix=new Progress.Point(location.getLongitude(),location.getLatitude());
        freeHeading=FreeGps.heading(location.hasSpeed()?location.getSpeed():Double.NaN,
            location.hasBearing()?location.getBearing():Double.NaN,headingAccuracy(location));
        followCamera.fix(fix.lat,fix.lon,freeHeading,stamp,now);
        applyFollowCamera();
        updateVehicleMarker();
        gpsUi.removeCallbacks(gpsTimeout);
        gpsUi.postDelayed(gpsTimeout,Math.max(1,8500-(now-stamp)));
        routingStatus.setText(String.format(new Locale("pt","PT"),"Condução livre · GPS ±%d m%s",
            Math.round(location.getAccuracy()),followCamera.following()?"":" · mapa livre"));
    }
    private static double headingAccuracy(Location location){
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O&&location.hasBearingAccuracy())
            return location.getBearingAccuracyDegrees();
        return Double.NaN;
    }
    private void locateOrRecenter(){
        if(!foreground||miniMap||map==null)return;
        if(!tracking){toggleFree();return;}
        cancelReportPin();
        followCamera.recenter();
        gpsOverlay.setContentDescription("Recentrar GPS");
        if(!applyFollowCamera()){
            lastApproxCamera=null;
            refreshApproximation();
        }
    }
    private boolean applyFollowCamera(){
        return map!=null&&mapStage!=null&&navigationVisible()&&
            followCamera.apply(cameraSurface,SystemClock.elapsedRealtime(),miniMap,selectReportPin);
    }
    private void overview(double lat,double lon,double zoom){
        followCamera.gesture();
        center(lat,lon,zoom);
        dismissMapPanel();
    }
    private void primaryWidth(Button b,float weight){
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)b.getLayoutParams();
        lp.width=0;lp.weight=weight;b.setLayoutParams(lp);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(7),0,dp(7),0);
    }
    private void section(String text,boolean title){
        TextView heading=new TextView(this);
        heading.setText(text);heading.setTextColor(NAVY);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
        heading.setTextSize(title?21:15);
        heading.setPadding(dp(5),dp(title?3:12),dp(5),dp(4));
        if(Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        mapPanel.addView(heading);
    }
    private ImageButton gpsFab(){
        ImageButton b=new ImageButton(this);
        b.setImageResource(R.drawable.drive_recenter);
        b.setContentDescription("Localizar e acompanhar GPS");
        if(Build.VERSION.SDK_INT>=26)b.setTooltipText("Localizar / Recentrar GPS");
        b.setOnClickListener(v->locateOrRecenter());
        b.setElevation(dp(6));
        GradientDrawable fill=new GradientDrawable();fill.setColor(0xFF22674F);fill.setShape(GradientDrawable.OVAL);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44FFFFFF),fill,null));
        return b;
    }
    private void chooseVehicle(){
        ArrayAdapter<String> rows=new ArrayAdapter<String>(this,android.R.layout.select_dialog_singlechoice,VEHICLES){
            @Override public View getView(int index,View recycled,ViewGroup parent){
                View row=super.getView(index,recycled,parent);
                if(row instanceof CheckedTextView){
                    Drawable art=vehicleDrawable(index);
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
                updateVehicleMarker();
                dialog.dismiss();
            }).setNegativeButton("Fechar",null).show();
    }
    private Drawable vehicleDrawable(int type){
        if(spriteBitmaps[type]==null){
            try(InputStream input=getResources().openRawResource(VEHICLE_ART[type]);
                ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] bytes=new byte[4096];for(int n;(n=input.read(bytes))!=-1;)data.write(bytes,0,n);
                byte[] raw=android.util.Base64.decode(data.toByteArray(),android.util.Base64.DEFAULT);
                spriteBitmaps[type]=android.graphics.BitmapFactory.decodeByteArray(raw,0,raw.length);
            }catch(Exception ignored){return getDrawable(VEHICLE_FALLBACK[type]);}
        }
        Bitmap b=spriteBitmaps[type];return b==null?getDrawable(VEHICLE_FALLBACK[type]):new android.graphics.drawable.BitmapDrawable(getResources(),b);
    }
    private void updateVehicleMarker(){
        if(vehicleOverlay==null)return;
        if(map==null||!tracking||!navigationVisible()||mapStage.getWidth()==0){
            vehicleOverlay.setVisibility(View.INVISIBLE);return;
        }
        ApproxPosition.Sample coarse=fix==null&&locationOn()?approximate.best(SystemClock.elapsedRealtime()):null;
        if(fix==null&&coarse==null){vehicleOverlay.setVisibility(View.INVISIBLE);return;}
        double lat=coarse!=null?coarse.lat:fix.lat,lon=coarse!=null?coarse.lon:fix.lon;
        PointF p=map.getProjection().toScreenLocation(new LatLng(lat,lon));
        if(!Float.isFinite(p.x)||!Float.isFinite(p.y)||p.x<0||p.y<0||
            p.x>mapStage.getWidth()||p.y>mapStage.getHeight()){
            vehicleOverlay.setVisibility(View.INVISIBLE);return;
        }
        int displayed=coarse!=null?APPROX_MARKER:vehicle;
        if(overlayVehicle!=displayed){
            if(displayed==APPROX_MARKER){
                vehicleOverlay.setScaleType(android.widget.ImageView.ScaleType.CENTER);
                vehicleOverlay.setImageResource(R.drawable.drive_network_dot);
            }else{
                vehicleOverlay.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                vehicleOverlay.setImageDrawable(vehicleDrawable(vehicle));
            }
            overlayVehicle=displayed;
        }
        vehicleOverlay.setTranslationX(p.x-dp(29));
        vehicleOverlay.setTranslationY(p.y-dp(29));
        vehicleOverlay.setRotation(coarse!=null||Double.isNaN(freeHeading)?0f:
            (float)(freeHeading-map.getCameraPosition().bearing));
        vehicleOverlay.setVisibility(View.VISIBLE);
    }
    private boolean locationOn(){
        if(gps==null)return false;
        if(Build.VERSION.SDK_INT>=28)return gps.isLocationEnabled();
        return providerOn(LocationManager.GPS_PROVIDER)||providerOn(LocationManager.NETWORK_PROVIDER);
    }
    private boolean providerOn(String name){
        if(gps==null)return false;
        try{return gps.isProviderEnabled(name);}catch(IllegalArgumentException|SecurityException ex){return false;}
    }
    private boolean startTrackingProviders(){
        approximate.clear();lastApproxCamera=null;
        boolean precise=false,fused=false,network=false;
        if(hasPrecisePermission()&&gps.getAllProviders().contains(LocationManager.GPS_PROVIDER)){
            try{
                gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0f,listener);
                precise=true;
            }catch(SecurityException|IllegalArgumentException ignored){}
        }
        if(hasApproximatePermission()){
            if(Build.VERSION.SDK_INT>=31)fused=subscribeApproximate(LocationManager.FUSED_PROVIDER,ApproxPosition.FUSED);
            network=subscribeApproximate(LocationManager.NETWORK_PROVIDER,ApproxPosition.NETWORK);
        }
        return precise||fused||network;
    }
    private boolean subscribeApproximate(String name,int source){
        if(!providerOn(name))return false;
        try{
            gps.requestLocationUpdates(name,2500,0f,approximateListener);
            Location previous=gps.getLastKnownLocation(name);
            if(previous!=null)offerApproximate(previous,source);
            return true;
        }catch(SecurityException|IllegalArgumentException ex){return false;}
    }
    private void offerApproximate(Location position,int source){
        if(!position.hasAccuracy())return;
        if(approximate.accept(position.getLatitude(),position.getLongitude(),position.getAccuracy(),
            position.getElapsedRealtimeNanos()/1_000_000,SystemClock.elapsedRealtime(),source)&&fix==null)
            refreshApproximation();
    }
    private void refreshApproximation(){
        gpsUi.removeCallbacks(approxTick);
        if(!tracking||!navigationVisible()||fix!=null)return;
        long now=SystemClock.elapsedRealtime();
        ApproxPosition.Sample coarse=locationOn()?approximate.best(now):null;
        if(coarse==null){
            lastApproxCamera=null;
            routingStatus.setText(!locationOn()?"Ativa a localização do Android nas Opções.":
                "Sem posição recente. Vê Precisão da localização nas Opções.");
        }else{
            long seconds=coarse.age(now)/1000;
            String age=seconds<3?"agora":seconds+" s";
            String measured=coarse.radius>=1000?
                String.format(new Locale("pt","PT"),"%.1f km",coarse.radius/1000):
                Math.round(coarse.radius)+" m";
            routingStatus.setText("Posição aproximada · ±"+measured+" · "+age+
                (freeTracking?"":" · instruções em pausa"));
            if(map!=null&&mapStage.getWidth()>0&&mapStage.getHeight()>0&&followCamera.following()&&
                !selectReportPin&&lastApproxCamera!=coarse){
                CameraPosition next=new CameraPosition.Builder(map.getCameraPosition())
                    .target(new LatLng(coarse.lat,coarse.lon)).zoom(followCamera.approximateZoom(coarse.zoom()))
                    .bearing(0).tilt(0).padding(new double[]{0,0,0,0}).build();
                map.moveCamera(CameraUpdateFactory.newCameraPosition(next));
                lastApproxCamera=coarse;
            }
            gpsUi.postDelayed(approxTick,Math.max(1,Math.min(2500,ApproxPosition.TTL_MS-coarse.age(now))));
        }
        updateVehicleMarker();
    }
    private void locationSettings(){
        if(!foreground||miniMap)return;
        new AlertDialog.Builder(this).setTitle("Precisão da localização")
            .setMessage("Em interiores, o Android pode estimar a posição por Wi-Fi e rede móvel. A estimativa não substitui o GPS preciso para navegar ou reportar.")
            .setItems(new String[]{"Localização e precisão do Android","Permissões do IGNISPYRO Drive"},(d,index)->{
                try{
                    android.content.Intent intent=new android.content.Intent(index==0?
                        android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS:
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    if(index==1)intent.setData(android.net.Uri.parse("package:"+getPackageName()));
                    startActivity(intent);
                }catch(android.content.ActivityNotFoundException ex){voiceToast("Abre as definições de localização do Android.");}
            }).setNegativeButton("Fechar",null).show();
    }
    private boolean supportsMiniMap(){
        return Build.VERSION.SDK_INT>=26 &&
            getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }
    private boolean navigationVisible(){
        return foreground||(Build.VERSION.SDK_INT>=26&&miniMap&&isInPictureInPictureMode());
    }
    @android.annotation.TargetApi(26)
    private android.app.PictureInPictureParams pipParams(){
        android.app.PictureInPictureParams.Builder cfg=new android.app.PictureInPictureParams.Builder()
            .setAspectRatio(new android.util.Rational(4,3));
        if(mapStage!=null){
            android.graphics.Rect bounds=new android.graphics.Rect();
            if(mapStage.getGlobalVisibleRect(bounds))cfg.setSourceRectHint(bounds);
        }
        if(Build.VERSION.SDK_INT>=31)cfg.setAutoEnterEnabled(tracking).setSeamlessResizeEnabled(false);
        return cfg.build();
    }
    private void updatePictureInPicture(){
        if(Build.VERSION.SDK_INT>=31&&supportsMiniMap())setPictureInPictureParams(pipParams());
    }
    @Override protected void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(Build.VERSION.SDK_INT>=26&&Build.VERSION.SDK_INT<31&&supportsMiniMap()&&tracking&&!isInPictureInPictureMode())
            enterPictureInPictureMode(pipParams());
    }
    @Override public void onPictureInPictureModeChanged(boolean inPip,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(inPip,config);
        if(inPip&&!tracking){finish();return;}
        setMiniMap(inPip);
    }
    private void setMiniMap(boolean enabled){
        if(mapLeftActions!=null)mapLeftActions.setVisibility(enabled?View.GONE:View.VISIBLE);
        if(miniMap==enabled||chromeRoot==null)return;
        miniMap=enabled;
        if(enabled){
            selectReportPin=false; gpsUi.removeCallbacks(expireReportPin);
            if(reportSheet!=null)reportSheet.dismiss();
            if(feedbackDialog!=null)feedbackDialog.dismiss();
            dismissMapPanel();
            for(int i=0;i<chromeRoot.getChildCount();i++){
                View view=chromeRoot.getChildAt(i);
                if(view==mapStage||view==routingStatus)continue;
                miniHidden.put(view,view.getVisibility());view.setVisibility(View.GONE);
            }
            mapActions.setVisibility(View.GONE);
            if(tracking)followCamera.recenter();
            routingStatus.setTextSize(10f);routingStatus.setMaxLines(1);
        }else{
            for(java.util.Map.Entry<View,Integer> item:miniHidden.entrySet())item.getKey().setVisibility(item.getValue());
            miniHidden.clear();
            mapActions.setVisibility(View.VISIBLE);
            routingStatus.setTextSize(14f);routingStatus.setMaxLines(Integer.MAX_VALUE);
        }
        if(!applyFollowCamera()&&tracking&&fix==null){lastApproxCamera=null;refreshApproximation();}
        updateVehicleMarker();
    }
    private void chooseVoiceLanguage(){
        if(!foreground||miniMap)return;
        new AlertDialog.Builder(this).setTitle("Idioma da voz")
            .setSingleChoiceItems(new String[]{"Português (Portugal)","English (United Kingdom)"},
                VoiceGuidance.EN.equals(voiceLanguage)?1:0,(dialog,index)->{
                    String chosen=index==1?VoiceGuidance.EN:VoiceGuidance.PT;
                    if(!chosen.equals(voiceLanguage)){
                        pauseVoice();voiceLanguage=chosen;
                        getPreferences(MODE_PRIVATE).edit().putString("voiceLanguage",voiceLanguage).apply();
                        updateSpeaker();
                        if(voiceEnabled)ensureSpeech(true);
                    }
                    dialog.dismiss();
                }).setNegativeButton("Fechar",null).show();
    }
    private void updateSpeaker(){
        if(speakerButton!=null){
            speakerButton.setImageResource(voiceEnabled?android.R.drawable.ic_lock_silent_mode_off:
                android.R.drawable.ic_lock_silent_mode);
            speakerButton.setContentDescription(voiceEnabled?"Desligar voz de navegação":"Ligar voz de navegação");
            if(Build.VERSION.SDK_INT>=26)speakerButton.setTooltipText(voiceEnabled?"Com voz":"Sem voz");
        }
        if(voiceLanguageButton!=null)voiceLanguageButton.setText("Voz: "+voiceLanguage);
    }
    private void toggleVoice(){
        if(!foreground||miniMap)return;
        voiceEnabled=!voiceEnabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean("voiceEnabled",voiceEnabled).apply();
        updateSpeaker();
        if(voiceEnabled)ensureSpeech(true);
        else pauseVoice();
    }
    private void ensureSpeech(boolean explain){
        if(!voiceEnabled)return;
        if(speech==null){
            speech=new android.speech.tts.TextToSpeech(getApplicationContext(),
                status->gpsUi.post(()->{
                    if(speech==null||isDestroyed())return;
                    speechInitFinished=true;
                    speechInitialized=status==android.speech.tts.TextToSpeech.SUCCESS;
                    selectLocalVoice(explain);
                }));
        }else if(speechInitFinished)selectLocalVoice(explain);
        else if(explain&&!speechReady)voiceToast("A preparar o motor de voz do Android.");
    }
    private void voiceToast(String message){
        if(foreground&&!miniMap)Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }
    private void selectLocalVoice(boolean explain){
        speechReady=false;
        if(!voiceEnabled)return;
        Locale locale=Locale.forLanguageTag(voiceLanguage);
        int availability=speechInitialized?speech.isLanguageAvailable(locale):
            android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED;
        if(availability==android.speech.tts.TextToSpeech.LANG_MISSING_DATA||
            availability==android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED){
            if(explain)voiceToast("Voz "+voiceLanguage+" indisponível. Instala os dados de voz nas definições do Android.");
            return;
        }
        java.util.Set<android.speech.tts.Voice> voices=speech.getVoices();
        android.speech.tts.Voice best=null;
        if(voices!=null)for(android.speech.tts.Voice candidate:voices){
            if(candidate.isNetworkConnectionRequired()||!locale.equals(candidate.getLocale())||
                (candidate.getFeatures()!=null&&candidate.getFeatures().contains("notInstalled")))continue;
            if(best==null||candidate.getQuality()>best.getQuality()||
                (candidate.getQuality()==best.getQuality()&&candidate.getLatency()<best.getLatency()))best=candidate;
        }
        if(best!=null&&speech.setVoice(best)==android.speech.tts.TextToSpeech.SUCCESS){
            int audio=speech.setAudioAttributes(new android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
            speechReady=audio==android.speech.tts.TextToSpeech.SUCCESS;
            if(explain)voiceToast(speechReady?"Voz "+voiceLanguage+" ligada.":"O Android não conseguiu ativar o áudio de navegação.");
        }else if(explain)voiceToast("Instala uma voz "+voiceLanguage+" offline nas definições do Android.");
    }
    private void pauseVoice(){
        voicePolicy.pause();
        if(speech!=null&&speechReady)speech.stop();
    }
    private void speakRouteStep(Location location,int step,long stamp,long now){
        if(!voiceEnabled||!speechReady||speech==null||!navigationVisible()||!tracking||freeTracking||
            destination==null)return;
        if(routeReadyAt<=0||now-routeReadyAt>8*60*60_000L){pauseVoice();return;}
        java.util.List<String> phrases=VoiceGuidance.EN.equals(voiceLanguage)?
            currentRoute.englishSpeech:currentRoute.portugueseSpeech;
        double speed=location.hasSpeed()?location.getSpeed():Double.NaN;
        double course=FreeGps.heading(speed,location.hasBearing()?location.getBearing():Double.NaN,headingAccuracy(location));
        VoiceGuidance.Cue cue=voicePolicy.next(phrases,step,gpsProgress.projectedAlong(),gpsProgress.distanceToStep(step),
            location.hasAccuracy()?location.getAccuracy():Double.NaN,speed,course,gpsProgress.forwardBearing(),
            stamp,now,voiceLanguage,true);
        if(cue!=null&&speech.speak(cue.text,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"drive-"+(++announcementId))
            ==android.speech.tts.TextToSpeech.SUCCESS)voicePolicy.spoken(cue);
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
    @Override public void onResume(){ super.onResume(); foreground=true; if(!mapResumed){mapView.onResume();mapResumed=true;} resumeGpsPermission(); applyFollowCamera(); if(voiceEnabled)ensureSpeech(false); if(!etaOpened){etaOpened=true;if(autoEta)gpsUi.post(()->beginFavoriteEta(true));} if(frpEnabled){gpsUi.removeCallbacks(frpTick);gpsUi.post(frpTick);} if(officialEnabled){gpsUi.removeCallbacks(officialTick);gpsUi.post(officialTick);} gpsUi.removeCallbacks(reportsTick); gpsUi.post(reportsTick); if(showTraffic)gpsUi.post(trafficRefresh); if(updateFeature!=null)updateFeature.resume(); }
    @Override public void onPause(){ foreground=false; ++addressGeneration; mapView.cancelPending(); cancelFavoriteEta(); favoritePin=-1;gpsUi.removeCallbacks(favoritePinTimeout); if(Build.VERSION.SDK_INT<26||!isInPictureInPictureMode())pauseVoice(); gpsUi.removeCallbacks(expireReportPin); lastReportLocation=null; gpsUi.removeCallbacks(frpTick); gpsUi.removeCallbacks(officialTick); selectReportPin=false; gpsUi.removeCallbacks(reportsTick); stopFindingOrigin(null); gpsUi.removeCallbacks(trafficRefresh); super.onPause(); }
    @Override public void onStop(){
        pauseVoice();
        if(tracking)stopFollowing(freeTracking?"Condução livre parada. Toca para retomar.":"Seguimento em pausa. Toca em Iniciar navegação para retomar.");
        if(mapResumed){mapView.onPause();mapResumed=false;}
        mapView.onStop();super.onStop();
    }
    @Override public void onDestroy(){ ++routeGeneration; ++addressGeneration; gpsUi.removeCallbacks(expireAccountMap); if(accountFavorites!=null)accountFavorites.close();
        if(privatePoi!=null)privatePoi.close(); if(updateFeature!=null)updateFeature.close(); addressIo.shutdownNow(); feedbackIo.shutdownNow(); routes.shutdownNow(); etaIo.shutdownNow(); communityIo.shutdownNow(); fireIo.shutdownNow(); if(speech!=null){speech.shutdown();speech=null;} mapView.onDestroy(); super.onDestroy(); }
    @Override public void onLowMemory(){ super.onLowMemory(); mapView.onLowMemory(); }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out); mapView.onSaveInstanceState(out); out.putBoolean("hybrid",hybrid); out.putBoolean("showTraffic",showTraffic);
    }
}
