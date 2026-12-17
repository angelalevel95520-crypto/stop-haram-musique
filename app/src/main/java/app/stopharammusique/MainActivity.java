package app.stopharammusique;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQ_PERM = 11;
    private static final int REQ_PROJ = 12;
    private static final int REQ_ADMIN = 13;

    private static final int GREEN = Color.parseColor("#1F5F4A");
    private static final int RED = Color.parseColor("#B3261E");
    private static final int GREY = Color.parseColor("#5A5A5A");

    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean unlocked = false;
    private boolean external = false; // vrai pendant qu'une fenêtre du téléphone est ouverte (autorisations...)
    private TextView statusTv, hearTv, errTv, accTv;
    private Button toggleBtn;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            h.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Empêche les captures d'écran et l'aperçu dans les applis récentes.
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        ProtectService.makeChannels(this);
        show();
    }

    @Override
    protected void onStop() {
        super.onStop();
        h.removeCallbacks(refresh);
        if (!external) unlocked = false; // le mot de passe est redemandé à chaque ouverture
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!unlocked) {
            show();
        } else {
            h.removeCallbacks(refresh);
            if (statusTv != null) h.post(refresh);
        }
        external = false;
    }

    // ---------- petits outils d'interface ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout page() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(28), dp(20), dp(28));
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        return col;
    }

    private TextView text(LinearLayout p, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        p.addView(t, lp);
        return t;
    }

    private Button button(LinearLayout p, String s, int color, View.OnClickListener l) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTextSize(17);
        bt.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        bt.setBackground(g);
        bt.setFilterTouchesWhenObscured(true); // refuse les clics si une autre appli se superpose
        bt.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(12);
        p.addView(bt, lp);
        return bt;
    }

    private EditText passField(LinearLayout p, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(20);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilterTouchesWhenObscured(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        p.addView(e, lp);
        return e;
    }

    // ---------- écrans ----------

    private void show() {
        h.removeCallbacks(refresh);
        if (!Store.hasPassword(this)) {
            setupScreen(false);
        } else if (!unlocked) {
            lockScreen();
        } else {
            mainScreen();
        }
    }

    private void setupScreen(final boolean change) {
        LinearLayout p = page();
        text(p, change ? "Nouveau code secret" : "Choisis ton code secret", 26, GREEN, true);
        text(p, "Ce code de 4 chiffres sert à ouvrir l'appli. Sans lui, personne ne peut changer les réglages ni arrêter la protection. Choisis un code que les enfants ne devinent pas.", 17, Color.BLACK, false);
        final EditText a = passField(p, "Code de 4 chiffres");
        final EditText b = passField(p, "Écris le même code encore une fois");
        final TextView msg = text(p, "", 16, RED, false);
        button(p, "Enregistrer", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String x = a.getText().toString();
                String y = b.getText().toString();
                if (x.length() < 4) {
                    msg.setText("Il faut 4 chiffres.");
                } else if (!x.equals(y)) {
                    msg.setText("Les deux codes ne sont pas pareils.");
                } else {
                    Store.setPassword(MainActivity.this, x);
                    unlocked = true;
                    Toast.makeText(MainActivity.this, "Code enregistré.", Toast.LENGTH_SHORT).show();
                    show();
                }
            }
        });
        if (change) {
            button(p, "Annuler", GREY, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    show();
                }
            });
        }
    }

    private void lockScreen() {
        LinearLayout p = page();
        text(p, "Stop Haram Musique", 28, GREEN, true);
        text(p, "Écris ton code secret pour ouvrir l'appli.", 18, Color.BLACK, false);
        final EditText a = passField(p, "Code secret");
        final TextView msg = text(p, "", 16, RED, false);
        long left = Store.lockSeconds(this);
        if (left > 0) msg.setText("Trop d'essais. Attends " + left + " secondes.");
        button(p, "Ouvrir", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Store.lockSeconds(MainActivity.this) > 0) {
                    msg.setText("Trop d'essais. Attends " + Store.lockSeconds(MainActivity.this) + " secondes.");
                    return;
                }
                if (Store.check(MainActivity.this, a.getText().toString())) {
                    unlocked = true;
                    show();
                } else {
                    long w = Store.lockSeconds(MainActivity.this);
                    msg.setText(w > 0 ? "Mauvais code. Attends " + w + " secondes." : "Mauvais code.");
                    a.setText("");
                }
            }
        });
    }

    private void mainScreen() {
        LinearLayout p = page();
        text(p, "Stop Haram Musique", 28, GREEN, true);
        statusTv = text(p, "", 24, GREEN, true);
        hearTv = text(p, "", 16, GREY, false);
        errTv = text(p, "", 16, RED, false);
        toggleBtn = button(p, "", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ProtectService.running) stopProtection();
                else startProtection();
            }
        });
        text(p, "Quand tu touches « Activer », le téléphone ouvre une fenêtre. Choisis « Tout l'écran » (ou « Partager l'écran entier »), puis touche « Démarrer ». L'appli n'enregistre rien et n'envoie rien : elle écoute seulement pour couper la musique.", 15, GREY, false);

        text(p, "Sensibilité", 20, Color.BLACK, true);
        text(p, "Si de la musique passe encore, va vers « Très sensible ». Si l'appli coupe des voix sans raison, va vers « Peu sensible ».", 15, GREY, false);
        SeekBar sb = new SeekBar(this);
        sb.setMax(4);
        sb.setProgress(Store.sensitivity(this) - 1);
        sb.setFilterTouchesWhenObscured(true);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                if (fromUser) Store.setSensitivity(MainActivity.this, v + 1);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) { }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        p.addView(sb, slp);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        TextView l1 = new TextView(this);
        l1.setText("Peu sensible");
        TextView l2 = new TextView(this);
        l2.setText("Très sensible");
        l2.setGravity(Gravity.END);
        labels.addView(l1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(l2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        p.addView(labels);

        text(p, "Que faire quand il y a de la musique ?", 20, Color.BLACK, true);
        RadioGroup rg = new RadioGroup(this);
        final RadioButton r0 = new RadioButton(this);
        r0.setText("Couper le son dès qu'il y a de la musique (conseillé)");
        r0.setTextSize(16);
        r0.setId(View.generateViewId());
        final RadioButton r1 = new RadioButton(this);
        r1.setText("Laisser le son quand quelqu'un parle");
        r1.setTextSize(16);
        r1.setId(View.generateViewId());
        rg.addView(r0);
        rg.addView(r1);
        if (Store.mode(this) == 0) r0.setChecked(true); else r1.setChecked(true);
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup g, int id) {
                Store.setMode(MainActivity.this, id == r0.getId() ? 0 : 1);
            }
        });
        p.addView(rg);
        text(p, "Le premier choix coupe aussi la musique de fond sous les voix : c'est le plus sûr. Le second laisse tout passer quand quelqu'un parle, donc un peu de musique peut rester.", 15, GREY, false);

        text(p, "Sites visités par l'enfant", 20, Color.BLACK, true);
        text(p, "L'appli note les sites ouverts dans le navigateur (Chrome, Samsung Internet, Firefox...). La liste reste seulement dans ce téléphone. Rien n'est envoyé nulle part. Elle s'efface toute seule après 30 jours. Les sites ouverts en navigation privée peuvent ne pas apparaître.", 15, GREY, false);
        accTv = text(p, "", 16, GREY, true);
        button(p, "Activer la liste des sites", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(MainActivity.this, "Cherche « Stop Haram Musique », touche-le, puis mets-le sur « Activé ».", Toast.LENGTH_LONG).show();
                external = true;
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        button(p, "Voir les sites visités", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sitesScreen();
            }
        });

        text(p, "Protection contre les enfants", 20, Color.BLACK, true);
        final DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        final ComponentName admin = new ComponentName(this, AdminReceiver.class);
        if (dpm.isAdminActive(admin)) {
            text(p, "✔ L'appli ne peut pas être désinstallée facilement.", 16, GREEN, false);
            button(p, "Retirer cette protection", GREY, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dpm.removeActiveAdmin(admin);
                    show();
                }
            });
        } else {
            text(p, "Empêche de désinstaller l'appli sans passer par les réglages cachés du téléphone.", 15, GREY, false);
            button(p, "Empêcher la désinstallation", GREEN, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
                    i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Empêche de désinstaller l'appli facilement. Cette autorisation ne donne aucun autre pouvoir à l'appli.");
                    external = true;
                    startActivityForResult(i, REQ_ADMIN);
                }
            });
        }
        button(p, "Ne pas laisser le téléphone arrêter l'appli", GREEN, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                    if (pm.isIgnoringBatteryOptimizations(getPackageName())) {
                        Toast.makeText(MainActivity.this, "C'est déjà réglé.", Toast.LENGTH_SHORT).show();
                    } else {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
                        external = true;
                        startActivity(i);
                    }
                } catch (Throwable t) {
                    external = true;
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            }
        });
        button(p, "Changer le code secret", GREY, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setupScreen(true);
            }
        });

        updateStatus();
        h.postDelayed(refresh, 500);
    }

    private void updateStatus() {
        if (statusTv == null) return;
        boolean on = ProtectService.running;
        statusTv.setText(on ? "🟢 Protection active" : "🔴 Protection arrêtée");
        statusTv.setTextColor(on ? GREEN : RED);
        toggleBtn.setText(on ? "Arrêter la protection" : "Activer la protection");
        if (on) {
            hearTv.setText("Ce que j'entends : musique " + Math.round(ProtectService.lastMusic * 100) + " %, voix "
                    + Math.round(ProtectService.lastSpeech * 100) + " %\nSon du téléphone : "
                    + (ProtectService.muted ? "coupé (musique)" : "normal"));
        } else {
            hearTv.setText("");
        }
        errTv.setText(ProtectService.error);
        if (accTv != null) {
            boolean acc = accessibilityOn();
            accTv.setText(acc ? "✔ La liste des sites est active." : "✖ La liste des sites n'est pas active.");
            accTv.setTextColor(acc ? GREEN : RED);
        }
    }

    private boolean accessibilityOn() {
        try {
            String v = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return v != null && v.contains(getPackageName() + "/") && v.contains("SiteLogService");
        } catch (Throwable t) {
            return false;
        }
    }

    private void sitesScreen() {
        h.removeCallbacks(refresh);
        LinearLayout p = page();
        text(p, "Sites visités", 26, GREEN, true);
        text(p, "Les 30 derniers jours. La liste reste dans ce téléphone et s'efface toute seule après 30 jours.", 15, GREY, false);
        button(p, "Retour", GREY, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show();
            }
        });
        java.util.List<String[]> rows = SiteDb.get(this).list();
        if (rows.isEmpty()) {
            text(p, "Aucun site noté pour le moment. Vérifie que « La liste des sites » est active sur l'écran d'accueil.", 17, Color.BLACK, false);
            return;
        }
        java.text.SimpleDateFormat dayFmt = new java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.FRENCH);
        java.text.SimpleDateFormat hourFmt = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRENCH);
        String lastDay = "";
        for (String[] r : rows) {
            java.util.Date d = new java.util.Date(Long.parseLong(r[0]));
            String day = dayFmt.format(d);
            if (!day.equals(lastDay)) {
                lastDay = day;
                text(p, day.substring(0, 1).toUpperCase(java.util.Locale.FRENCH) + day.substring(1), 18, GREEN, true);
            }
            text(p, hourFmt.format(d) + "   " + r[2], 16, Color.BLACK, false);
        }
    }

    // ---------- démarrage / arrêt ----------

    private void startProtection() {
        java.util.ArrayList<String> need = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) {
            external = true;
            requestPermissions(need.toArray(new String[0]), REQ_PERM);
            return;
        }
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        external = true;
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJ);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_PERM) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startProtection();
            } else {
                Toast.makeText(this, "Sans l'autorisation du micro/son, l'appli ne peut pas écouter.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PROJ) {
            if (res == RESULT_OK && data != null) {
                ProtectService.error = "";
                Store.setWantOn(this, true);
                Intent s = new Intent(this, ProtectService.class);
                s.putExtra("rc", res);
                s.putExtra("data", data);
                startForegroundService(s);
            } else {
                Toast.makeText(this, "Tu as refusé : la protection ne peut pas démarrer.", Toast.LENGTH_LONG).show();
            }
        } else if (req == REQ_ADMIN) {
            show();
        }
    }

    private void stopProtection() {
        Store.setWantOn(this, false);
        stopService(new Intent(this, ProtectService.class));
        updateStatus();
    }
}
