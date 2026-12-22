package pt.ignispyro.drive;

interface AccountFavoriteHost {
    boolean canUseAccountUi();
    void message(String text);
    FavoriteBook copyLocalForExplicitImport();
    boolean saveDeviceCopy(FavoriteBook.Place source,int slot);
    void accountSession(long epoch,long expiry,AccountProfile profile);
    void accountPins(long epoch,FavoriteBook book);
    void hideAccountPins();
    int avatarChoice();
    void setAvatarChoice(int choice);
    void showAccountAvatar(long epoch,int choice);
}
