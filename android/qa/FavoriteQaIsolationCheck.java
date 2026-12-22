package pt.ignispyro.drive;

public final class FavoriteQaIsolationCheck {
    private static int n;
    private static void test(boolean yes,String message){if(!yes)throw new AssertionError(message);n++;}
    public static void main(String[] args)throws Exception{
        FavoriteBook a=FavoriteQaFixtures.book(0),b=FavoriteQaFixtures.book(1);
        test(a.places().size()==2&&b.places().size()==2,"two scenarios with separated fixture names");
        test(!FavoriteMergePlan.same(a.get(0),b.get(0)),"account fixtures create an overlapping-slot test");
        test(a.get(0).name.startsWith("QA A")&&b.get(0).name.startsWith("QA B"),"test names cannot be mistaken for real account favorites");
        test(FavoriteQaFixtures.book(7).places().isEmpty(),"no generic/default synthetic payload");
        a.remove(0);test(FavoriteQaFixtures.book(0).get(0)!=null,"fresh fixture never reads saved coordinates");
        test(GoogleAccountPolicy.firstParty("https://drive-qa.ignispyro.pt")&&!GoogleAccountPolicy.firstParty("https://drive.ignispyro.pt"),"QA auth cannot call production");
        try{
            FavoriteSyncService.read("https://drive.ignispyro.pt","fixtureCredentialFake_01",true);
            throw new AssertionError("QA favourite request ever reached production");
        }catch(FavoriteSyncService.Failure expected){test(expected.status==503,"QA favourites cannot call production");}
        System.out.println("Google QA fixture and hostname isolation: "+n+" checks passed");
    }
}
