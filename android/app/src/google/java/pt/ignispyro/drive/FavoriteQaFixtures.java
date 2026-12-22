package pt.ignispyro.drive;

/** Two synthetic books for test accounts. No access to preferences, real favourites or device GPS. */
final class FavoriteQaFixtures {
    private FavoriteQaFixtures(){}
    static FavoriteBook book(int scenario){
        FavoriteBook data=new FavoriteBook();
        if(scenario==0){
            data.put(0,"QA A · Praça simulada",-8.11,39.21);
            data.put(2,"QA A · Parque simulado",-8.12,39.22);
        }else if(scenario==1){
            data.put(0,"QA B · Largo simulado",-7.11,40.21);
            data.put(3,"QA B · Estação simulada",-7.12,40.22);
        }
        return data;
    }
}
