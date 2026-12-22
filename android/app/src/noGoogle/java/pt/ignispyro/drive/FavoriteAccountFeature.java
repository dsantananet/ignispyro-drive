package pt.ignispyro.drive;

import android.app.Activity;

/** No Google account controls in standard builds. */
final class FavoriteAccountFeature implements AutoCloseable {
    FavoriteAccountFeature(Activity activity,AccountFavoriteHost host){}
    static boolean enabled(){return false;}
    void open(){}
    @Override public void close(){}
}
