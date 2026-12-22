package pt.ignispyro.drive;

/** Private in-memory map snapshot; never touches local preferences, route ETAs or transport. */
final class AccountMapState {
    private long epoch,expiry;
    private String places="";
    void start(long epoch,long expiresSeconds){
        clear();
        this.epoch=epoch;this.expiry=expiresSeconds;
    }
    boolean put(long epoch,FavoriteBook book,long now){
        if(!active(now)||this.epoch!=epoch||book==null)return false;
        places=book.encode();return true;
    }
    long generation(){return epoch;}
    boolean active(long now){return epoch>0&&now>0&&expiry>now;}
    FavoriteBook book(long now){return FavoriteBook.decode(active(now)?places:"");}
    void clear(){epoch=expiry=0;places="";}
}
