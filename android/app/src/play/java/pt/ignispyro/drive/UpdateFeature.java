package pt.ignispyro.drive;

import android.app.Activity;

/** Play distribution has no external updater, release link, polling, or installation permission. */
final class UpdateFeature implements AutoCloseable {
    UpdateFeature(Activity activity,UpdateHost host){}
    static boolean available(){return false;}
    void resume(){}
    void manual(){}
    @Override public void close(){}
}
