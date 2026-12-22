package pt.ignispyro.drive;

public final class FavoriteSyncMergeCheck {
    private static int n;
    private static void yes(boolean condition,String scenario){
        if(!condition)throw new AssertionError(scenario);n++;
    }
    private static FavoriteBook book(Object... pairs){
        FavoriteBook r=new FavoriteBook();
        for(int i=0;i<pairs.length;i+=2){
            int slot=(Integer)pairs[i];
            String name=(String)pairs[i+1];
            if(!r.put(slot,name,-7.2+slot*.01,39.6))throw new AssertionError("Fixture invalid");
        }
        return r;
    }
    public static void main(String[] args) {
        FavoriteBook local=book(0,"Casa local",2,"Pin local"), cloud=book(1,"Trabalho cloud",3,"Pin cloud");
        var first=FavoriteMergePlan.compare(local,cloud,null,1,1);
        yes(first.ready()&&first.result().places().size()==4,"first union of independent slots");
        yes(first.stillCurrent(local,1,1)&&first.cloudRevision()==1,"current baseline");
        yes(!first.stillCurrent(local,2,1),"remote edit demands a fresh preview");
        yes(!first.stillCurrent(local,1,2),"logout and new account invalidate cached review");
        yes(!first.stillCurrent(book(0,"changed"),1,1),"local edit demands a fresh preview");
        yes(first.result().get(0).name.equals("Casa local")&&first.result().get(1).name.equals("Trabalho cloud"),"preserve identities of named slots");
        var conflict=FavoriteMergePlan.compare(local,book(0,"Casa cloud"),null,2,1);
        yes(!conflict.ready()&&conflict.conflicts().size()==1,"first conflict made explicit");
        try{conflict.result();throw new AssertionError("Unresolved was merged");}
        catch(IllegalStateException expected){yes(true,"unresolved never committed");}
        yes(conflict.resolve(0,FavoriteMergePlan.Choice.BOTH)&&conflict.ready(),"resolve preserve both");
        FavoriteBook both=conflict.result();
        yes(both.get(0).name.equals("Casa local")&&both.get(3).name.equals("Casa cloud")&&both.get(2).name.equals("Pin local"),"copy cloud only to free extra slot");
        var full=FavoriteMergePlan.compare(book(0,"A",1,"B",2,"C",3,"D",4,"E"),book(0,"F"),null,3,1);
        yes(full.spareLocalSlot()==-1&&!full.resolve(0,FavoriteMergePlan.Choice.BOTH)&&!full.ready(),"full book never overwrites another slot");
        var locked=FavoriteMergePlan.compare(book(0,"A",2,"C",3,"D"),book(0,"F",4,"Remote E"),null,3,1);
        yes(locked.spareLocalSlot()==-1,"cloud slots are reserved before conflict copy");
        var concurrent=FavoriteMergePlan.compare(book(0,"A1",1,"B0"),book(0,"A0",1,"B1"),book(0,"A0",1,"B0"),4,1);
        yes(concurrent.ready()&&concurrent.result().get(0).name.equals("A1")&&concurrent.result().get(1).name.equals("B1"),"two unrelated edits merge");
        var deletion=FavoriteMergePlan.compare(book(),book(0,"A0"),book(0,"A0"),5,1);
        yes(!deletion.ready()&&deletion.conflicts().get(0).local==null,"deletion isn't inferred or silently propagated");
        yes(deletion.resolve(0,FavoriteMergePlan.Choice.BOTH)&&deletion.result().get(0).name.equals("A0"),"preserve when falling back");
        var deliberate=FavoriteMergePlan.compare(book(),book(0,"A0"),book(0,"A0"),6,1);
        yes(deliberate.resolve(0,FavoriteMergePlan.Choice.LOCAL)&&deliberate.result().get(0)==null,"explicit local deletion choice");
        var same=FavoriteMergePlan.compare(book(0,"A"),book(0,"A"),null,7,1);
        yes(same.ready()&&same.result().places().size()==1,"no duplicate when identical pin");
        var reserved=FavoriteMergePlan.compare(book(0,"A",2,"Local C",3,"D"),book(0,"F",2,"Cloud C"),null,8,1);
        yes(reserved.spareLocalSlot()==4,"unresolved extra slot not available");
        yes(reserved.resolve(0,FavoriteMergePlan.Choice.BOTH)&&!reserved.resolve(2,FavoriteMergePlan.Choice.BOTH),"all slots remain reserved after preservation");
        try{FavoriteMergePlan.compare(local,cloud,null,-1,1);throw new AssertionError("No version accepted");}
        catch(IllegalArgumentException expected){yes(true,"revision required");}
        yes(local.get(0).name.equals("Casa local")&&cloud.get(1).name.equals("Trabalho cloud"),"inputs untouched");
        System.out.println("Favourite account merge safety: "+n+" checks passed");
    }
}
