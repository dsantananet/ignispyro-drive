package pt.ignispyro.drive;
final class AccountMapStateCheck {
    static int n;
    static void t(boolean v,String label){if(!v)throw new AssertionError(label);n++;}
    public static void main(String[] args){
        FavoriteBook local=new FavoriteBook();local.put(0,"Local unchanged",-8.2,39.2);
        FavoriteBook a=new FavoriteBook();a.put(0,"A home",-8.1,39.2);a.put(1,"A work",-8.2,39.4);
        FavoriteBook b=new FavoriteBook();b.put(0,"B home",-7.4,39.5);
        AccountMapState s=new AccountMapState();
        t(s.book(1000).places().isEmpty()&&!s.put(1,a,1000),"no account without lease");
        s.start(1,1100);
        t(s.active(1000)&&s.book(1000).places().isEmpty(),"sign in never shows private pins automatically");
        t(s.put(1,a,1000)&&s.book(1000).places().size()==2,"first account pins explicitly shown");
        s.book(1000).remove(0);
        t("A home".equals(s.book(1000).get(0).name),"mutable map output cannot modify stored book");
        s.start(2,1200);
        t(s.book(1000).places().isEmpty()&&!s.put(1,a,1000),"change account clears existing pins and stale response");
        t(s.put(2,b,1000)&&"B home".equals(s.book(1000).get(0).name)&&s.book(1000).get(1)==null,"B never inherits A");
        t(!s.active(1200)&&s.book(1200).places().isEmpty()&&!s.put(2,b,1200),"expiry removes and blocks future pins");
        s.clear();
        t(!s.active(900)&&s.book(900).places().isEmpty(),"logout invalidates even if earlier clock");
        t("Local unchanged".equals(local.get(0).name),"anonymous list stays unchanged");
        System.out.println("Account map explicit display, account isolation, expiry and local protection: "+n+" checks passed");
    }
}