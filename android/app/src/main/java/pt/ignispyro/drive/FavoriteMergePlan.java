package pt.ignispyro.drive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Offline sync plan. No network, persistence, accounts or credentials here. */
final class FavoriteMergePlan {
    enum Choice { LOCAL, CLOUD, BOTH }
    static final class Conflict {
        final int slot;
        final FavoriteBook.Place local,cloud;
        private Conflict(int slot,FavoriteBook.Place local,FavoriteBook.Place cloud){
            this.slot=slot;this.local=local;this.cloud=cloud;
        }
    }
    private final FavoriteBook.Place[] merged=new FavoriteBook.Place[FavoriteBook.CAPACITY];
    private final List<Conflict> unresolved=new ArrayList<>();
    private final String localSnapshot;
    private final long cloudRevision,sessionEpoch;
    private FavoriteMergePlan(FavoriteBook local,FavoriteBook cloud,FavoriteBook baseline,long revision,long sessionEpoch){
        localSnapshot=local.encode();cloudRevision=revision;this.sessionEpoch=sessionEpoch;
        for(int i=0;i<FavoriteBook.CAPACITY;i++){
            FavoriteBook.Place a=local.get(i),b=cloud.get(i),old=baseline==null?null:baseline.get(i);
            if(same(a,b)){merged[i]=a;continue;}
            if(baseline==null){
                // First sync: never pretend that an empty slot is a request to delete.
                if(a==null||b==null){merged[i]=a==null?b:a;continue;}
            }else if(a!=null&&b!=null){
                if(same(a,old)){merged[i]=b;continue;}
                if(same(b,old)){merged[i]=a;continue;}
            }else if(old==null){
                merged[i]=a==null?b:a;continue;
            }
            // Two different edits, a first sync collision, or a deletion needing confirmation.
            unresolved.add(new Conflict(i,a,b));
        }
    }
    static FavoriteMergePlan compare(FavoriteBook local,FavoriteBook cloud,FavoriteBook baseline,long cloudRevision,long sessionEpoch){
        if(local==null||cloud==null||cloudRevision<0||cloudRevision>9_007_199_254_740_991L||sessionEpoch<=0)
            throw new IllegalArgumentException("Invalid snapshot");
        return new FavoriteMergePlan(local,cloud,baseline,cloudRevision,sessionEpoch);
    }
    static boolean same(FavoriteBook.Place a,FavoriteBook.Place b){
        return a==b||(a!=null&&b!=null&&a.name.equals(b.name)&&
            a.lat==b.lat&&a.lon==b.lon);
    }
    List<Conflict> conflicts(){return Collections.unmodifiableList(new ArrayList<>(unresolved));}
    boolean ready(){return unresolved.isEmpty();}
    long cloudRevision(){return cloudRevision;}
    boolean stillCurrent(FavoriteBook local,long revision,long sessionEpoch){
        return local!=null&&this.sessionEpoch==sessionEpoch&&localSnapshot.equals(local.encode())&&cloudRevision==revision;
    }
    boolean resolve(int slot,Choice choice){
        if(choice==null)return false;
        Conflict c=null;
        for(Conflict one:unresolved)if(one.slot==slot){c=one;break;}
        if(c==null)return false;
        if(choice==Choice.BOTH){
            if(c.local==null||c.cloud==null)merged[c.slot]=c.local==null?c.cloud:c.local;
            else{
                int spare=spareLocalSlot();
                if(spare<0)return false; // Never replace a different saved place.
                merged[c.slot]=c.local;
                merged[spare]=c.cloud;
            }
        }else merged[c.slot]=choice==Choice.LOCAL?c.local:c.cloud;
        unresolved.remove(c);
        return true;
    }
    int spareLocalSlot(){
        int reserved=0;
        for(Conflict conflict:unresolved)reserved|=1<<conflict.slot;
        for(int i=2;i<FavoriteBook.CAPACITY;i++)
            if(merged[i]==null&&(reserved&(1<<i))==0)return i;
        return -1;
    }
    FavoriteBook result(){
        if(!ready())throw new IllegalStateException("Conflicts require a choice");
        FavoriteBook result=new FavoriteBook();
        for(int i=0;i<merged.length;i++){
            FavoriteBook.Place p=merged[i];
            if(p!=null&&!result.put(i,p.name,p.lon,p.lat))throw new IllegalStateException("Invalid favorite snapshot");
        }
        return result;
    }
}
