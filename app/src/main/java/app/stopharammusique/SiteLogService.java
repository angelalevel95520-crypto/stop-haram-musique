package app.stopharammusique;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/** Lit l'adresse affichée en haut du navigateur et la note dans la liste. Rien n'est envoyé nulle part. */
public class SiteLogService extends AccessibilityService {
    private static final String[][] BARS = {
            {"com.android.chrome", "com.android.chrome:id/url_bar"},
            {"com.chrome.beta", "com.chrome.beta:id/url_bar"},
            {"com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser:id/location_bar_edit_text"},
            {"org.mozilla.firefox", "org.mozilla.firefox:id/mozac_browser_toolbar_url_view"},
            {"com.microsoft.emmx", "com.microsoft.emmx:id/url_bar"},
            {"com.brave.browser", "com.brave.browser:id/url_bar"},
            {"com.opera.browser", "com.opera.browser:id/url_field"},
            {"com.kiwibrowser.browser", "com.kiwibrowser.browser:id/url_bar"},
            {"com.vivaldi.browser", "com.vivaldi.browser:id/url_bar"},
            {"com.duckduckgo.mobile.android", "com.duckduckgo.mobile.android:id/omnibarTextInput"},
    };

    private String lastSite = "";
    private long lastTs = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        try {
            if (e == null || e.getPackageName() == null) return;
            String pkg = e.getPackageName().toString();
            String id = null;
            for (String[] b : BARS) {
                if (b[0].equals(pkg)) { id = b[1]; break; }
            }
            if (id == null) return;
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
            if (nodes == null) return;
            for (AccessibilityNodeInfo n : nodes) {
                CharSequence t = n.getText();
                if (t != null) note(pkg, t.toString());
            }
        } catch (Throwable ignored) {
        }
    }

    private void note(String pkg, String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("https://")) s = s.substring(8);
        else if (s.startsWith("http://")) s = s.substring(7);
        if (s.startsWith("www.")) s = s.substring(4);
        if (s.length() < 3 || s.length() > 300) return;
        if (s.contains(" ") || !s.contains(".")) return; // ce n'est pas une adresse de site
        if (s.startsWith("about:") || s.startsWith("chrome:")) return;
        if (s.length() > 120) s = s.substring(0, 120);
        long now = System.currentTimeMillis();
        if (s.equals(lastSite) && now - lastTs < 10 * 60 * 1000L) return;
        lastSite = s;
        lastTs = now;
        SiteDb.get(this).add(pkg, s);
    }

    @Override
    public void onInterrupt() { }
}
