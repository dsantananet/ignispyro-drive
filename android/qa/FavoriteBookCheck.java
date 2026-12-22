package pt.ignispyro.drive;
final class FavoriteBookCheck {
    static int checks;
    static void yes(boolean actual){checks++;if(!actual)throw new AssertionError(checks);}
    public static void main(String[] args){
        FavoriteBook b=new FavoriteBook();
        yes(b.places().isEmpty()&&"Casa".equals(FavoriteBook.slotLabel(0))&&"Trabalho".equals(FavoriteBook.slotLabel(1)));
        yes(!b.put(-1,"A",-9,39)&&!b.put(5,"A",-9,39));
        yes(!b.put(0," ",-9,39)&&!b.put(0,"x".repeat(41),-9,39));
        yes(!b.put(0,"A",Double.NaN,39)&&!b.put(0,"A",-81,39));
        yes(b.put(0,"Casa",-9.125,38.72)&&b.put(1,"Trabalho",-7.51,40.28));
        yes(b.put(2,"Café | 100% ★",-8.15,40.6)&&b.put(3,"Férias",-5.1,40.4)&&b.put(4,"Estádio",-7.62,39.82));
        yes(b.places().size()==5);
        FavoriteBook c=FavoriteBook.decode(b.encode());
        yes(c.places().size()==5&&"Café | 100% ★".equals(c.get(2).name)&&c.get(2).lon==-8.15);
        c.remove(2);yes(c.get(2)==null&&c.places().size()==4);
        yes(c.put(1," Escritório ",c.get(1).lon,c.get(1).lat)&&"Escritório".equals(c.get(1).name));
        yes(FavoriteBook.decode("2|%F|1|2\n80|Unknown|-7|40").places().isEmpty());
        yes(FavoriteBook.decode("0|Casa|-9|38.7\n0|Duplicado|-8|38.7").get(0).name.equals("Casa"));
        yes(FavoriteBook.canSend(0,100)&&!FavoriteBook.canSend(0,-100));
        yes(!FavoriteBook.canSend(5000,124999)&&FavoriteBook.canSend(5000,125000));
        yes(!FavoriteBook.canSend(5000,4000));
        yes(FavoriteBook.fresh(100,100)&&!FavoriteBook.fresh(100,99));
        yes(FavoriteBook.fresh(100,100+FavoriteBook.CACHE_TTL-1)&&!FavoriteBook.fresh(100,100+FavoriteBook.CACHE_TTL));
        System.out.println("Favorite storage, validation, quota and ETA cache: "+checks+" checks passed");
    }
}