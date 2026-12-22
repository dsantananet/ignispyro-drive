package pt.ignispyro.drive;

interface AccountFavoriteHost {
    boolean canUseAccountUi();
    void message(String text);
    FavoriteBook copyLocalForExplicitImport();
    void accountSession(long epoch,long expiry);
    void accountPins(long epoch,FavoriteBook book);
    void hideAccountPins();
}
