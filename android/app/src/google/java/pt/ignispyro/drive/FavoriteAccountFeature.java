package pt.ignispyro.drive;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit QA-only account surface. Never overwrites or imports the device's anonymous slots. */
final class FavoriteAccountFeature implements AutoCloseable,GoogleAccountController.Ui {
    private final Activity activity;
    private final AccountFavoriteHost host;
    private final GoogleAccountController account;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService avatarIo=Executors.newSingleThreadExecutor();
    private final AvatarSessionState avatarState=new AvatarSessionState();
    private final Handler main=new Handler(Looper.getMainLooper());
    private long epoch;
    private AlertDialog profileDialog;
    private Runnable profileExpiry;
    private void closeProfileDialog(){
        if(profileDialog!=null){profileDialog.dismiss();profileDialog=null;}
    }
    private void clearProfileUi(){
        closeProfileDialog();
        if(profileExpiry!=null){main.removeCallbacks(profileExpiry);profileExpiry=null;}
    }
    private volatile long operation;
    private volatile boolean closed;
    private boolean restoreTried,restoring,busy;
    private int scenario=-1;
    private FavoriteMergePlan merge;
    private FavoriteSyncService.Snapshot reviewed;
    FavoriteAccountFeature(Activity activity,AccountFavoriteHost host){
        this.activity=activity;this.host=host;
        account=new GoogleAccountController(activity);
    }
    static boolean enabled(){
        return (BuildConfig.DRIVE_GOOGLE_QA||BuildConfig.DRIVE_GOOGLE_PROD)&&GoogleCredentialAdapter.configured()&&
            GoogleAccountPolicy.firstParty(BuildConfig.DRIVE_GOOGLE_AUTH_ORIGIN);
    }
    private boolean usable(){return !closed&&enabled()&&!activity.isFinishing()&&!activity.isDestroyed()&&host.canUseAccountUi();}
    private boolean en(){return "en".equals(Locale.getDefault().getLanguage());}
    private String tr(String pt,String en){return en()?en:pt;}
    private String base(){return BuildConfig.DRIVE_GOOGLE_AUTH_ORIGIN;}
    private void note(String pt,String en){host.message(tr(pt,en));}
    void open(){
        if(!usable()||busy)return;
        if(!restoreTried){
            restoreTried=true;restoring=true;busy=true;account.restore(this);return;
        }
        options();
    }
    private void options(){
        if(!usable()||busy)return;
        boolean authenticated=account.approvedSession(epoch,true)!=null;
        if(!authenticated){
            epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();
            new AlertDialog.Builder(activity).setTitle((BuildConfig.DRIVE_GOOGLE_QA?tr("Favoritos de conta · teste","Account favourites · test"):tr("Favoritos da conta Google","Google Account favourites")))
                .setMessage(tr("Os favoritos deste aparelho permanecem locais. A conta Google é usada só para iniciar sessão. Não acedemos ao Gmail ou Google Drive.",
                    "This device’s favourites stay local. Your Google account is only used to sign in. Gmail and Google Drive are not accessed."))
                .setPositiveButton(tr("Escolher Conta Google","Choose Google Account"),(d,w)->{
                    if(!usable()||busy)return;
                    busy=true;account.signIn(this);
                })
                .setNegativeButton(tr("Fechar","Close"),null).show();
            return;
        }
        AccountProfile currentProfile=account.profile(epoch);
        String title=tr("Favoritos da conta Google","Google Account favourites");
        if(currentProfile!=null&&!currentProfile.name.isEmpty())title+=" : "+currentProfile.name;
        closeProfileDialog();
        profileDialog=new AlertDialog.Builder(activity).setTitle(BuildConfig.DRIVE_GOOGLE_QA?title+" (QA)":title)
            .setItems(new String[]{tr("Consultar favoritos da conta","View account favourites"),(BuildConfig.DRIVE_GOOGLE_QA?tr("Rever e guardar favoritos fictícios","Review and save test favourites"):tr("Enviar deste aparelho para a nuvem","Send from this device to the cloud")),
                tr("Apagar todos os favoritos na conta","Delete all account favourites"),tr("Terminar sessão Google nesta app","Sign out of Google in this app"),
                tr("Dados da conta","Account details"),tr("Importar da nuvem para este aparelho","Import from the cloud to this device"),
                tr("Escolher avatar","Choose avatar")},
                (d,i)->{
                    if(!usable()||busy)return;
                    if(i==0)readCloud(false,false);
                    else if(i==1)confirmTransfer();
                    else if(i==2)readCloud(false,true);
                    else if(i==3)logout();
                    else if(i==4)showProfileDetails();
                    else if(i==5)confirmCloudCopyEntry();
                    else chooseAvatar();
                }).setNegativeButton(tr("Fechar","Close"),null).show();
    }
    private void confirmCloudCopyEntry(){
        if(BuildConfig.DRIVE_GOOGLE_QA){
            note("A variante de testes só permite consultar os favoritos fictícios.","The test variant only allows viewing synthetic favourites.");
            return;
        }
        final long stamp=epoch;
        if(!currentCloud(stamp))return;
        new AlertDialog.Builder(activity).setTitle(tr("Importar da nuvem para este aparelho","Import from the cloud to this device"))
            .setMessage(tr("Abre a lista, escolhe um favorito e toca em Guardar neste dispositivo. Só se guardam cópias que confirmares, em lugares livres. A nuvem não muda.",
                "Open the list, choose a favourite and tap Save on this device. Only confirmed items are copied into free slots. The cloud is unchanged."))
            .setPositiveButton(tr("Escolher favoritos","Choose favourites"),(d,w)->{if(currentCloud(stamp))readCloud(false,false);})
            .setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private int dp(float v){return Math.round(v*activity.getResources().getDisplayMetrics().density);}
    private void chooseAvatar(){
        long stamp=epoch;if(!currentCloud(stamp))return;
        android.widget.LinearLayout box=new android.widget.LinearLayout(activity);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);box.setPadding(dp(16),dp(10),dp(16),dp(8));
        android.widget.TextView hint=new android.widget.TextView(activity);
        hint.setText(tr("O estilo da conta pode aparecer no telemóvel e na web. Só enviamos o estilo escolhido; não enviamos foto, nome ou email.",
            "The account style can appear here and on the web. Only the chosen style is sent, not your photo, name or email."));box.addView(hint);
        int selected=avatarState.visible(stamp,host.avatarChoice());
        for(int row=0;row<2;row++){
            android.widget.LinearLayout line=new android.widget.LinearLayout(activity);line.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            for(int col=0;col<3;col++){
                final int choice=row*3+col;
                android.widget.LinearLayout tile=new android.widget.LinearLayout(activity);
                tile.setOrientation(android.widget.LinearLayout.VERTICAL);tile.setGravity(android.view.Gravity.CENTER);
                tile.setPadding(dp(2),dp(5),dp(2),dp(5));
                android.widget.ImageView pic=new android.widget.ImageView(activity);
                pic.setImageBitmap(DriveAvatar.draw(dp(54),choice,false));
                tile.addView(pic,new android.widget.LinearLayout.LayoutParams(dp(54),dp(54)));
                android.widget.TextView name=new android.widget.TextView(activity);
                name.setGravity(android.view.Gravity.CENTER);name.setTextSize(12);
                String label=DriveAvatar.label(choice,en());
                name.setText(choice==selected?label+" ✓":label);tile.addView(name);
                tile.setFocusable(true);tile.setContentDescription(choice==selected?label+", "+tr("selecionado","selected"):label);
                tile.setOnClickListener(v->{
                    if(!currentCloud(stamp)){closeProfileDialog();return;}
                    confirmAvatar(stamp,choice,label);
                });
                line.addView(tile,new android.widget.LinearLayout.LayoutParams(0,dp(88),1));
            }
            box.addView(line);
        }
        closeProfileDialog();
        profileDialog=new AlertDialog.Builder(activity).setTitle(tr("Escolher avatar","Choose avatar")).setView(box)
            .setNegativeButton(tr("Fechar","Close"),null).show();
    }
    private void confirmAvatar(long stamp,int choice,String label){
        if(!currentCloud(stamp))return;
        closeProfileDialog();
        profileDialog=new AlertDialog.Builder(activity).setTitle(label)
            .setMessage(tr("Guardar o estilo na conta IGNISPYRO para o partilhares entre dispositivos, ou escolher um estilo de recurso só neste aparelho?",
                "Save this style in your IGNISPYRO account to use across devices, or set a fallback style on this device only?"))
            .setPositiveButton(tr("Guardar na conta","Save to account"),(d,w)->{
                if(currentCloud(stamp))syncAvatar(stamp,choice);
            })
            .setNeutralButton(tr("Só neste aparelho","This device only"),(d,w)->{
                if(!currentCloud(stamp))return;
                host.setAvatarChoice(choice);
                note("Estilo de recurso local guardado. O estilo da conta não foi alterado.",
                    "Local fallback saved. The account style was not changed.");
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private void syncAvatar(long stamp,Integer selected){
        var auth=account.approvedSession(stamp,true);
        if(auth==null||closed)return;
        long request=avatarState.next(stamp);if(request==0)return;
        avatarIo.execute(()->{
            if(!avatarState.current(stamp,request))return;
            try{
                int value=selected==null?AvatarSyncService.read(base(),auth.token):AvatarSyncService.write(base(),auth.token,selected);
                main.post(()->{
                    if(closed||account.approvedSession(stamp,true)==null||!avatarState.accept(stamp,request,value))return;
                    host.showAccountAvatar(stamp,value);
                    if(selected!=null)note("Avatar guardado na conta.","Avatar saved to the account.");
                });
            }catch(Exception failure){
                main.post(()->{
                    if(closed||account.approvedSession(stamp,true)==null||!avatarState.current(stamp,request))return;
                    if(selected!=null)note("Sincronização do avatar indisponível. Nada foi confirmado na conta; podes escolher um estilo só neste aparelho.",
                        "Avatar sync unavailable. No account change was confirmed; you can choose a local fallback.");
                });
            }
        });
    }
    private void showProfileDetails(){
        if(!currentCloud(epoch))return;
        AccountProfile profile=account.profile(epoch);
        String name=profile!=null&&!profile.name.isEmpty()?profile.name:tr("Sessão Google ativa","Signed in with Google");
        String email=profile!=null?profile.email:"";
        closeProfileDialog();
        boolean missing=profile==null||profile.name.isEmpty();
        AlertDialog.Builder details=new AlertDialog.Builder(activity).setTitle(tr("Dados da conta","Account details"))
            .setMessage(missing?tr("Nesta sessão antiga não tenho o teu nome nem avatar. Atualiza o perfil escolhendo a mesma conta Google. Não apaga os favoritos locais nem os da nuvem.",
                "This older session does not include your name or avatar. Refresh the profile by choosing the same Google account. This does not delete favourites on the device or in the cloud."):
                (email.isEmpty()?name:name+"\n"+email))
            .setNegativeButton(tr("Fechar","Close"),null);
        if(missing){
            long stamp=epoch;
            details.setPositiveButton(tr("Atualizar perfil da conta","Refresh account profile"),(d,w)->{
                if(!currentCloud(stamp))return;
                ++operation;busy=true;epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();
                account.signIn(this);
            });
        }
        profileDialog=details.show();
    }
    @Override public void signedIn(long sessionEpoch){
        if(closed)return;
        epoch=sessionEpoch;restoring=false;busy=false;reviewed=null;merge=null;
        GoogleSessionService.Session session=account.approvedSession(epoch,true);
        clearProfileUi();
        if(session!=null){
            avatarState.start(epoch);
            host.accountSession(epoch,session.expiry,account.profile(epoch));
            syncAvatar(epoch,null);
            profileExpiry=()->{account.expireProfile(sessionEpoch);avatarState.clear();closeProfileDialog();};
            main.postDelayed(profileExpiry,Math.max(1L,(session.expiry-System.currentTimeMillis()/1000)*1000L+250L));
        }
        if(usable())options();
    }
    @Override public void localOnly(boolean cancelled){
        if(closed)return;
        boolean fromRestore=restoring;restoring=false;busy=false;epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();
        if(!usable())return;
        if(cancelled){note("Início de sessão cancelado; os favoritos continuam locais.","Sign-in cancelled; favourites stay local.");return;}
        if(!fromRestore){note("Não foi possível iniciar sessão. A sincronização pode ainda estar desligada; os favoritos continuam locais.",
            "Could not sign in. Sync may not have been enabled yet; device favourites stay local.");return;}
        options();
    }
    @Override public void failed(boolean cancelled,String code){
        if(closed)return;
        restoring=false;busy=false;epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();
        if(!usable())return;
        if(cancelled){note("Início de sessão cancelado; os favoritos continuam locais.","Sign-in cancelled; favourites stay local.");return;}
        if(!BuildConfig.DRIVE_GOOGLE_QA){note("Não foi possível iniciar sessão. Os favoritos locais mantêm-se.","Could not sign in. Local favourites are unchanged.");return;}
        new AlertDialog.Builder(activity).setTitle(tr("Início de sessão QA não concluído","QA sign-in not completed"))
            .setMessage(tr("Código técnico (sem dados pessoais): ","Technical code (no personal data): ")+code)
            .setPositiveButton(tr("Fechar","Close"),null).show();
    }
    @Override public void signedOut(boolean confirmed){
        if(closed)return;
        busy=false;
        if(usable())note(confirmed?"Sessão terminada. Favoritos no aparelho mantidos.":"Sessão local terminada; a sessão remota expira automaticamente. Favoritos no aparelho mantidos.",
            confirmed?"Signed out. Device favourites were kept.":"Signed out locally; the remote session expires automatically. Device favourites were kept.");
    }
    private void logout(){
        if(!usable()||busy)return;
        ++operation;busy=true;epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();account.signOut(this);
    }
    private FavoriteBook localForReview(){
        return BuildConfig.DRIVE_GOOGLE_QA?FavoriteQaFixtures.book(scenario):host.copyLocalForExplicitImport();
    }
    private void confirmTransfer(){
        if(!BuildConfig.DRIVE_GOOGLE_QA){
            new AlertDialog.Builder(activity).setTitle(tr("Rever importação de favoritos","Review favourite import"))
                .setMessage(tr("Só consulta a conta neste passo. Revê os cinco lugares antes de autorizar o envio dos nomes e pontos selecionados ao IGNISPYRO, associados a esta conta. Nada é enviado ao Google Drive e a lista do aparelho fica intacta.",
                    "This step only reads the account. Review the five slots before authorising upload of selected names and points to IGNISPYRO, linked to this account. Nothing is sent to Google Drive and your device list is unchanged."))
                .setPositiveButton(tr("Consultar e rever","Read and review"),(d,w)->readCloud(true,false))
                .setNegativeButton(tr("Cancelar","Cancel"),null).show();
            return;
        }
        new AlertDialog.Builder(activity).setTitle(tr("Dados fictícios para teste","Synthetic test favourites"))
            .setItems(new String[]{tr("Usar cenário fictício A","Use synthetic scenario A"),tr("Usar cenário fictício B","Use synthetic scenario B")},(d,i)->{
                if(!usable()||busy)return;
                scenario=i;
                new AlertDialog.Builder(activity).setTitle(tr("Consultar conta de testes","Read the test account"))
                    .setMessage(tr("Esta variante nunca lê favoritos reais do aparelho nem GPS. Só serão usados pontos fictícios, guardados no ambiente de testes do IGNISPYRO se confirmares no fim.",
                        "This build never reads actual device favourites or GPS. Only synthetic points are used and are stored in the separate IGNISPYRO test environment if you confirm at the end."))
                    .setPositiveButton(tr("Consultar testes","Read test account"),(a,w)->readCloud(true,false))
                    .setNegativeButton(tr("Cancelar","Cancel"),null).show();
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private void readCloud(boolean sync,boolean delete){
        if(!usable()||busy)return;
        final long stamp=epoch;
        final var auth=account.approvedSession(stamp,true);
        if(auth==null){note("A sessão expirou. Entra de novo na conta.","Session expired. Sign in again.");options();return;}
        busy=true;final long request=++operation;
        io.execute(()->{
            try{
                var result=FavoriteSyncService.read(base(),auth.token,true);
                main.post(()->{if(!complete(stamp,request))return;
                    if(sync){
                        var local=localForReview();reviewed=result;
                        merge=FavoriteMergePlan.compare(local,result.book(),null,result.revision,stamp);
                        reviewNext();
                    }else if(delete){
                        showDelete(stamp,result);
                    }else{
                        if(account.approvedSession(stamp,true)==null)return;
                        host.accountPins(stamp,result.book());
                        showCloud(result);
                    }
                });
            }catch(Exception e){main.post(()->failure(stamp,request,e));}
        });
    }
    private boolean complete(long stamp,long request){
        if(closed||stamp!=epoch||request!=operation)return false;
        busy=false;return usable();
    }
    private void failure(long stamp,long request,Exception e){
        if(!complete(stamp,request))return;
        int code=e instanceof FavoriteSyncService.Failure?((FavoriteSyncService.Failure)e).status:0;
        if(code==409){
            merge=null;reviewed=null;
            note("A conta mudou noutro dispositivo. Consulta e revê de novo; não substituímos nada.","The account changed elsewhere. Review it again; nothing was overwritten.");
        }else if(code==401||code==403){
            epoch=0;reviewed=null;merge=null;avatarState.clear();clearProfileUi();host.hideAccountPins();
            note("A sessão já não permite sincronizar. Entra novamente.","This session can no longer sync. Sign in again.");
        }else if(code==404){
            note("A sincronização ainda não está ativa. Os favoritos locais mantêm-se.","Sync is not active yet. Device favourites were kept.");
        }else if(code==429){
            note("Limite temporário. Tenta mais tarde.","Temporary limit. Try again later.");
        }else note("Não foi possível concluir. Os favoritos do aparelho não foram alterados.","Could not complete the request. Device favourites were not changed.");
    }
    private String category(int slot){
        return en()?(slot==0?"Home":slot==1?"Work":"Place "+(slot-1)):FavoriteBook.slotLabel(slot);
    }
    private void showCloud(FavoriteSyncService.Snapshot snapshot){
        final long shownEpoch=epoch;
        var places=snapshot.book().places();
        AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle(tr("Favoritos da conta","Account favourites")+" ("+places.size()+")");
        if(places.isEmpty())dialog.setMessage(tr("Esta conta não tem favoritos guardados.","This account has no saved favourites."));
        else{
            String[] names=new String[places.size()];
            for(int i=0;i<names.length;i++){var p=places.get(i);names[i]=category(p.slot)+" · "+p.name;}
            dialog.setItems(names,(d,i)->{
                if(!currentCloud(shownEpoch))return;
                FavoriteBook.Place p=places.get(i);
                AlertDialog.Builder details=new AlertDialog.Builder(activity).setTitle(p.name)
                    .setMessage((BuildConfig.DRIVE_GOOGLE_QA?tr("Favorito privado no ambiente de testes. Não é usado para navegar.",
                        "Private favourite in the test environment. Not used for navigation."):tr("Favorito privado da conta.","Private account favourite.")))
                    .setNegativeButton(tr("Fechar","Close"),null);
                if(!BuildConfig.DRIVE_GOOGLE_QA)details.setPositiveButton(
                    tr("Guardar neste dispositivo","Save on this device"),(a,w)->chooseDeviceSlot(shownEpoch,p));
                details.show();
            });
        }
        dialog.setNeutralButton(tr("Mostrar no mapa","Show on map"),(d,w)->{
            if(usable()&&account.approvedSession(shownEpoch,true)!=null)host.accountPins(shownEpoch,snapshot.book());
        }).setNegativeButton(tr("Fechar","Close"),null).show();
    }
    private boolean currentCloud(long stamp){
        return usable()&&!busy&&stamp!=0&&epoch==stamp&&account.approvedSession(stamp,true)!=null;
    }
    private void chooseDeviceSlot(long stamp,FavoriteBook.Place source){
        if(BuildConfig.DRIVE_GOOGLE_QA||!currentCloud(stamp))return;
        FavoriteBook local=host.copyLocalForExplicitImport();
        ArrayList<Integer> free=new ArrayList<>();
        if(local.get(source.slot)==null)free.add(source.slot);
        for(int i=0;i<FavoriteBook.CAPACITY;i++)if(i!=source.slot&&local.get(i)==null)free.add(i);
        if(free.isEmpty()){
            note("Não há lugares livres no dispositivo. Nenhum favorito foi substituído.",
                "There are no free slots on this device. No favourite was replaced.");return;
        }
        String[] labels=new String[free.size()];
        for(int i=0;i<free.size();i++)labels[i]=category(free.get(i));
        new AlertDialog.Builder(activity).setTitle(tr("Escolher lugar neste dispositivo","Choose a slot on this device"))
            .setItems(labels,(d,i)->confirmDeviceCopy(stamp,source,free.get(i)))
            .setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private void confirmDeviceCopy(long stamp,FavoriteBook.Place source,int slot){
        if(!currentCloud(stamp))return;
        new AlertDialog.Builder(activity).setTitle(tr("Guardar neste dispositivo","Save on this device"))
            .setMessage(tr("Esta cópia só fica neste dispositivo e funciona offline. Fica visível a quem usar a app neste aparelho, mesmo depois de terminares sessão. Não substitui outros favoritos nem altera a conta. A atualização automática dos tempos fica desligada.",
                "This copy stays on this device and works offline. Anyone who uses the app here can see it after you sign out. It does not replace favourites or change the account. Automatic journey-time updates will be switched off."))
            .setPositiveButton(tr("Guardar cópia","Save copy"),(d,w)->{
                if(!currentCloud(stamp))return;
                if(host.saveDeviceCopy(source,slot))note("Favorito guardado neste dispositivo e disponível no mapa offline.",
                    "Favourite saved on this device and available on the map offline.");
                else note("Já existe uma cópia ou o lugar foi ocupado. Não se alterou nenhum favorito.",
                    "A copy already exists or this slot is occupied. No favourites were changed.");
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private void reviewNext(){
        if(!usable()||merge==null||reviewed==null)return;
        if(merge.ready()){showMergePreview();return;}
        var conflict=merge.conflicts().get(0);
        ArrayList<String> labels=new ArrayList<>();
        labels.add(tr("Deste aparelho: ","This device: ")+label(conflict.local));
        labels.add(tr("Da conta: ","Account: ")+label(conflict.cloud));
        if(conflict.local==null||conflict.cloud==null||merge.spareLocalSlot()>=0)labels.add(tr("Manter ambos sem apagar","Keep both without deleting"));
        final var choices=FavoriteMergePlan.Choice.values();
        new AlertDialog.Builder(activity).setTitle(tr("Resolver diferença: ","Resolve difference: ")+category(conflict.slot))
            .setItems(labels.toArray(new String[0]),(d,i)->{if(merge!=null&&merge.resolve(conflict.slot,choices[i]))reviewNext();})
            .setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private String label(FavoriteBook.Place value){return value==null?tr("Vazio","Empty"):value.name;}
    private void showMergePreview(){
        final var proposal=merge;final var source=reviewed;final long stamp=epoch;
        final var finalBook=proposal.result();
        StringBuilder preview=new StringBuilder(BuildConfig.DRIVE_GOOGLE_QA?tr("Depois de confirmares, estes nomes e pontos fictícios serão guardados no ambiente de testes do IGNISPYRO. Não altera os favoritos locais.",
            "After you confirm, these synthetic names and points will be saved in the IGNISPYRO test environment. Device favourites will not change."):tr("Confirma os nomes e pontos que serão enviados para a tua conta IGNISPYRO. A lista local não muda.","Confirm the names and points to send to your IGNISPYRO account. The device list is unchanged."));
        for(int i=0;i<FavoriteBook.CAPACITY;i++)preview.append('\n').append(category(i)).append(": ").append(label(finalBook.get(i)));
        new AlertDialog.Builder(activity).setTitle(tr("Confirmar sincronização","Confirm sync")).setMessage(preview)
            .setPositiveButton(tr("Guardar na conta","Save to account"),(d,w)->{
                if(!usable()||busy||proposal!=merge)return;
                if(!proposal.stillCurrent(localForReview(),source.revision,stamp)){
                    note("A lista local ou a sessão mudou. Revê os favoritos antes de enviar.","The device list or session changed. Review favourites before sending.");
                    return;
                }
                final var auth=account.approvedSession(stamp,true);
                if(auth==null){note("A sessão expirou. Entra de novo na conta.","Session expired. Sign in again.");return;}
                enqueueWrite(stamp,auth,source.revision,finalBook);
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    private void enqueueWrite(long stamp,GoogleSessionService.Session auth,long revision,FavoriteBook b){
        busy=true;final long request=++operation;
        io.execute(()->{
            try{
                var response=FavoriteSyncService.write(base(),auth.token,revision,b,true);
                main.post(()->{if(!complete(stamp,request))return;
                    reviewed=null;merge=null;
                    note("Favoritos guardados na conta. A lista local ficou como estava.","Favourites saved to the account. The device list was not changed.");
                });
            }catch(Exception e){main.post(()->failure(stamp,request,e));}
        });
    }
    private void showDelete(long stamp,FavoriteSyncService.Snapshot source){
        new AlertDialog.Builder(activity).setTitle(tr("Apagar os favoritos da conta?","Delete account favourites?"))
            .setMessage(tr("Isto apaga os favoritos guardados nesta conta. Não apaga os favoritos do aparelho.",
                "This deletes favourites stored in this account. It does not delete device favourites."))
            .setPositiveButton(tr("Apagar da conta","Delete from account"),(d,w)->{
                if(!usable()||busy)return;
                final var auth=account.approvedSession(stamp,true);if(auth==null)return;
                busy=true;final long request=++operation;
                io.execute(()->{
                    try{
                        var deleted=FavoriteSyncService.deleteCloud(base(),auth.token,source.revision,true);
                        main.post(()->{if(!complete(stamp,request))return;
                            reviewed=null;merge=null;
                            host.accountPins(stamp,new FavoriteBook());
                            note("Favoritos apagados da conta. A lista local ficou como estava.","Account favourites deleted. The device list was not changed.");
                        });
                    }catch(Exception e){main.post(()->failure(stamp,request,e));}
                });
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
    }
    @Override public void close(){
        closed=true;++operation;epoch=0;avatarState.clear();clearProfileUi();account.close();io.shutdownNow();avatarIo.shutdownNow();reviewed=null;merge=null;
    }
}
