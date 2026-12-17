package app.stopharammusique;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/** Sert uniquement à empêcher la désinstallation facile de l'appli. N'a aucun autre pouvoir. */
public class AdminReceiver extends DeviceAdminReceiver {
    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return "Si tu retires cette protection, l'appli pourra être désinstallée.";
    }
}
