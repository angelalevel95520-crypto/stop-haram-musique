package app.stopharammusique;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Après un redémarrage du téléphone : rappelle de remettre la protection en marche. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) && Store.wantOn(context)) {
            ProtectService.notifyStopped(context);
        }
    }
}
