package pt.ignispyro.drive;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class PrivatePoiFeature implements AutoCloseable {
    static final int PICK=6162;
    private static final String KEY="places-v1";
    private final Activity host;
    private final Runnable changed;
    private final SharedPreferences prefs;
    private final File photos;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private PrivatePoiBook book;
    private Draft draft;
    private boolean closed;
    private record Draft(String id,String name,int type,double lat,double lon,String photo,String original) {}
    PrivatePoiFeature(Activity host,Runnable changed){
        this.host=host;this.changed=changed;
        prefs=host.getSharedPreferences("private-poi",Activity.MODE_PRIVATE);
        photos=new File(host.getNoBackupFilesDir(),"private-poi-photos");
        book=PrivatePoiBook.decode(prefs.getString(KEY,null));
    }
    List<PrivatePoiBook.Place> all(){return book.all();}
    PrivatePoiBook.Place get(String id){return book.get(id);}
    private String tr(String pt,String en){return "en".equals(Locale.getDefault().getLanguage())?en:pt;}
    private String[] types(){return new String[]{tr("Restaurante","Restaurant"),tr("Hospital","Hospital"),tr("Escola","School"),tr("Farmácia","Pharmacy"),tr("Outro","Other")};}
    private void toast(String pt,String en){Toast.makeText(host,tr(pt,en),Toast.LENGTH_SHORT).show();}
    private int dp(float v){return Math.round(v*host.getResources().getDisplayMetrics().density);}
    void list(Runnable add){
        var items=all();String[] labels=new String[items.size()+1];
        labels[0]=tr("Adicionar ponto pelo mapa","Add a point from the map");
        for(int i=0;i<items.size();i++){var p=items.get(i);labels[i+1]=types()[PrivatePoiBook.category(p.category)]+" · "+p.name;}
        new AlertDialog.Builder(host).setTitle(tr("Pontos de interesse neste aparelho","Points of interest on this device")+" ("+items.size()+"/50)")
            .setItems(labels,(d,i)->{if(i==0)add.run();else details(items.get(i-1));})
            .setNegativeButton(tr("Fechar","Close"),null).show();
    }
    void add(double lat,double lon,String name){
        if(closed||SearchPoint.of(lat,lon)==null)return;
        if(all().size()>=PrivatePoiBook.LIMIT){toast("Limite de 50 pontos neste aparelho.","Limit of 50 points on this device.");return;}
        abandon();
        draft=new Draft(PrivatePoiBook.id(),name,4,lat,lon,null,null);edit();
    }
    private void removePhoto(String file){if(PrivatePoiBook.safePhoto(file))new File(photos,file).delete();}
    private void removeReplaced(String before,String after){
        var kept=PrivatePoiBook.photos(after);
        for(String file:PrivatePoiBook.photos(before))if(!kept.contains(file))removePhoto(file);
    }
    private void abandon(){
        if(draft!=null)removeReplaced(draft.photo(),draft.original());
        draft=null;
    }
    void details(PrivatePoiBook.Place p){
        if(p==null||closed||get(p.id)!=p)return;
        LinearLayout content=body();
        TextView info=new TextView(host);info.setText(types()[PrivatePoiBook.category(p.category)]+"\n"+
            String.format(Locale.ROOT,"%.6f, %.6f",p.lat,p.lon)+"\n"+tr("Só neste aparelho","Only on this device"));content.addView(info);
        int photosCount=PrivatePoiBook.photos(p.photo).size();
        if(photosCount>0){
            Button gallery=new Button(host);gallery.setText(tr("Ver fotografias","View photos")+" ("+photosCount+")");
            gallery.setOnClickListener(v->gallery(p));content.addView(gallery);
        }
        new AlertDialog.Builder(host).setTitle(p.name).setView(content)
            .setPositiveButton(tr("Editar","Edit"),(d,w)->{
                if(get(p.id)!=p)return;
                abandon();draft=new Draft(p.id,p.name,PrivatePoiBook.category(p.category),p.lat,p.lon,p.photo,p.photo);edit();
            })
            .setNeutralButton(tr("Apagar","Delete"),(d,w)->new AlertDialog.Builder(host).setTitle(tr("Apagar este ponto e a foto?","Delete this point and photo?"))
                .setPositiveButton(tr("Apagar","Delete"),(x,j)->{
                    if(get(p.id)!=p)return;
                    PrivatePoiBook next=PrivatePoiBook.decode(book.encode());next.remove(p.id);
                    if(save(next))removeReplaced(p.photo,null);
                }).setNegativeButton(tr("Cancelar","Cancel"),null).show())
            .setNegativeButton(tr("Fechar","Close"),null).show();
    }
    private void gallery(PrivatePoiBook.Place p){
        if(get(p.id)!=p)return;
        LinearLayout items=body();
        int i=0;
        for(String file:PrivatePoiBook.photos(p.photo)){
            Button photo=new Button(host);photo.setText(tr("Fotografia","Photo")+" "+(++i));
            photo.setOnClickListener(v->{
                if(get(p.id)!=p)return;
                LinearLayout large=body();preview(large,file,360);
                new AlertDialog.Builder(host).setTitle(tr("Fotografia privada","Private photo")).setView(large)
                    .setPositiveButton(tr("Fechar","Close"),null).show();
            });items.addView(photo);
            preview(items,file,80);
        }
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);scroll.addView(items);
        new AlertDialog.Builder(host).setTitle(tr("Fotografias","Photos")).setView(scroll)
            .setPositiveButton(tr("Fechar","Close"),null).show();
    }
    private LinearLayout body(){
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),dp(8),dp(20),dp(8));return box;
    }
    private void preview(LinearLayout box,String photo,int height){
        if(!PrivatePoiBook.safePhoto(photo))return;
        android.graphics.Bitmap image=BitmapFactory.decodeFile(new File(photos,photo).getPath());
        if(image==null)return;
        ImageView view=new ImageView(host);view.setAdjustViewBounds(true);view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setContentDescription(tr("Foto privada do ponto","Private photo for this point"));view.setImageBitmap(image);
        box.addView(view,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(height)));
    }
    private void edit(){
        Draft value=draft;if(closed||value==null)return;
        LinearLayout box=body();
        TextView info=new TextView(host);info.setText(tr("Ponto e fotografias só neste aparelho. Quem usar a app neste aparelho pode vê-los; não sincronizam.","Point and photos stay on this device, visible to anyone using the app here. They do not sync."));box.addView(info);
        EditText name=new EditText(host);name.setSingleLine(true);name.setHint(tr("Nome do ponto","Point name"));
        name.setText(value.name());name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(72)});box.addView(name);
        Spinner type=new Spinner(host);type.setContentDescription(tr("Categoria","Category"));type.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,types()));type.setSelection(value.type());box.addView(type);
        var photos=PrivatePoiBook.photos(value.photo());
        for(String photo:photos)preview(box,photo,75);
        Button choose=new Button(host);choose.setText(tr("Adicionar fotografia","Add photo")+" ("+photos.size()+"/3)");
        choose.setEnabled(photos.size()<PrivatePoiBook.PHOTOS);box.addView(choose);
        Button remove=new Button(host);remove.setText(tr("Remover uma fotografia","Remove a photo"));if(!photos.isEmpty())box.addView(remove);
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle(tr("Ponto de interesse","Point of interest")).setView(scroll)
            .setPositiveButton(tr("Guardar neste aparelho","Save on this device"),null)
            .setNegativeButton(tr("Cancelar","Cancel"),(d,w)->abandon()).setOnCancelListener(d->abandon()).show();
        choose.setOnClickListener(v->{
            draft=new Draft(value.id(),name.getText().toString(),type.getSelectedItemPosition(),value.lat(),value.lon(),value.photo(),value.original());
            Intent intent=new Intent(Build.VERSION.SDK_INT>=33?"android.provider.action.PICK_IMAGES":Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("image/*");if(Build.VERSION.SDK_INT<33)intent.addCategory(Intent.CATEGORY_OPENABLE);
            try{host.startActivityForResult(intent,PICK);dialog.dismiss();}
            catch(RuntimeException e){toast("Não consegui abrir o seletor de fotos.","Could not open the photo picker.");}
        });
        remove.setOnClickListener(v->{
            String[] labels=new String[photos.size()];
            for(int i=0;i<labels.length;i++)labels[i]=tr("Fotografia","Photo")+" "+(i+1);
            new AlertDialog.Builder(host).setTitle(tr("Remover fotografia","Remove photo")).setItems(labels,(d,i)->{
                String removed=photos.remove(i);
                if(!PrivatePoiBook.photos(value.original()).contains(removed))removePhoto(removed);
                draft=new Draft(value.id(),name.getText().toString(),type.getSelectedItemPosition(),value.lat(),value.lon(),PrivatePoiBook.photosEncoded(photos),value.original());
                dialog.dismiss();edit();
            }).setNegativeButton(tr("Cancelar","Cancel"),null).show();
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            PrivatePoiBook next=PrivatePoiBook.decode(book.encode());
            if(!next.put(value.id(),name.getText().toString(),PrivatePoiBook.CATEGORIES[type.getSelectedItemPosition()],value.lat(),value.lon(),value.photo())){
                name.setError(tr("Indica um nome válido e confirma que há espaço.","Enter a valid name and check available slots."));return;
            }
            if(save(next)){
                removeReplaced(value.original(),value.photo());
                draft=null;dialog.dismiss();
            }
        });
    }
    private boolean save(PrivatePoiBook next){
        if(!prefs.edit().putString(KEY,next.encode()).commit()){
            toast("Não consegui guardar neste aparelho.","Could not save on this device.");return false;
        }
        book=next;changed.run();return true;
    }
    void result(int result,Intent data){
        Draft expected=draft;if(closed||expected==null)return;
        Uri uri=result==Activity.RESULT_OK&&data!=null?data.getData():null;
        if(uri==null){edit();return;}
        io.execute(()->{
            String output=null;
            try(InputStream in=host.getContentResolver().openInputStream(uri)){output=PrivatePoiPhoto.write(in,photos);}
            catch(Exception|OutOfMemoryError ignored){/* no provider details or filename */}
            String photo=output;
            host.runOnUiThread(()->{
                if(closed||host.isFinishing()||draft!=expected){removePhoto(photo);return;}
                if(photo==null){toast("Não consegui usar essa foto. Escolhe uma imagem até 16 MB.","Could not use that photo. Choose an image up to 16 MB.");}
                else{
                    var fresh=PrivatePoiBook.photos(expected.photo());
                    if(fresh.size()>=PrivatePoiBook.PHOTOS)removePhoto(photo);
                    else{
                        fresh.add(photo);
                        draft=new Draft(expected.id(),expected.name(),expected.type(),expected.lat(),expected.lon(),PrivatePoiBook.photosEncoded(fresh),expected.original());
                    }
                }
                edit();
            });
        });
    }
    @Override public void close(){closed=true;abandon();io.shutdown();}
}