package app.stopharammusique;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Réglages + mot de passe. Tout reste dans le stockage privé de l'appli. */
final class Store {
    private static final int ITER = 150000;

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("shm", Context.MODE_PRIVATE);
    }

    static boolean hasPassword(Context c) {
        return p(c).contains("hash");
    }

    private static byte[] derive(String pw, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, ITER, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }

    static void setPassword(Context c, String pw) {
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] h = derive(pw, salt);
            p(c).edit()
                    .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString("hash", Base64.encodeToString(h, Base64.NO_WRAP))
                    .putInt("fails", 0).putLong("lockUntil", 0).apply();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Secondes à attendre avant un nouvel essai (0 = on peut essayer). */
    static long lockSeconds(Context c) {
        long left = p(c).getLong("lockUntil", 0) - System.currentTimeMillis();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    static boolean check(Context c, String pw) {
        if (lockSeconds(c) > 0) return false;
        try {
            SharedPreferences sp = p(c);
            byte[] salt = Base64.decode(sp.getString("salt", ""), Base64.NO_WRAP);
            byte[] want = Base64.decode(sp.getString("hash", ""), Base64.NO_WRAP);
            boolean ok = MessageDigest.isEqual(want, derive(pw, salt));
            if (ok) {
                sp.edit().putInt("fails", 0).putLong("lockUntil", 0).apply();
            } else {
                int f = sp.getInt("fails", 0) + 1;
                SharedPreferences.Editor e = sp.edit().putInt("fails", f);
                if (f >= 4) {
                    long wait = Math.min(15 * 60, 15L << Math.min(f - 4, 6));
                    e.putLong("lockUntil", System.currentTimeMillis() + wait * 1000);
                }
                e.apply();
            }
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    static int sensitivity(Context c) { return p(c).getInt("sens", 5); }
    static void setSensitivity(Context c, int v) { p(c).edit().putInt("sens", v).apply(); }

    /** 0 = couper dès qu'il y a de la musique ; 1 = laisser passer quand quelqu'un parle. */
    static int mode(Context c) { return p(c).getInt("mode", 0); }
    static void setMode(Context c, int v) { p(c).edit().putInt("mode", v).apply(); }

    static boolean wantOn(Context c) { return p(c).getBoolean("on", false); }
    static void setWantOn(Context c, boolean v) { p(c).edit().putBoolean("on", v).apply(); }
}
