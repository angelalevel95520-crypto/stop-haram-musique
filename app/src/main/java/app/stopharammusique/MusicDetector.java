package app.stopharammusique;

import android.content.Context;

import org.tensorflow.lite.Interpreter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Modèle YAMNet (Google) : reconnaît 521 sons, dont la musique et la voix. Tout se passe dans le téléphone. */
final class MusicDetector {
    static final int WIN = 15600; // 0,975 s à 16 000 Hz

    private final Interpreter itp;
    private final ByteBuffer in;
    private final float[][] out = new float[1][521];

    float music;
    float speech;

    MusicDetector(Context c) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (InputStream is = c.getAssets().open("yamnet.tflite")) {
            byte[] b = new byte[65536];
            int n;
            while ((n = is.read(b)) > 0) bo.write(b, 0, n);
        }
        byte[] bytes = bo.toByteArray();
        ByteBuffer model = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
        model.put(bytes);
        model.rewind();
        Interpreter.Options o = new Interpreter.Options();
        o.setNumThreads(2);
        itp = new Interpreter(model, o);
        in = ByteBuffer.allocateDirect(WIN * 4).order(ByteOrder.nativeOrder());
    }

    private static boolean isMusicClass(int i) {
        if (i == 132 || i == 261 || i == 262 || i == 263 || i == 265 || i == 267) return true;
        if (i >= 133 && i <= 194) return true;      // instruments
        if (i >= 203 && i <= 208) return true;
        if (i >= 211 && i <= 248) return i != 229;   // genres (sauf « Middle Eastern »)
        if (i == 251 || i == 252) return true;
        if (i >= 255 && i <= 258) return true;
        if (i == 260 || i == 264 || i == 266) return true;
        return i >= 268 && i <= 276;
    }

    /** wave : WIN échantillons entre -1 et 1. */
    synchronized void run(float[] wave) {
        in.rewind();
        for (int i = 0; i < WIN; i++) in.putFloat(wave[i]);
        in.rewind();
        itp.run(in, out);
        float[] s = out[0];
        float m = 0, sum = 0;
        for (int i = 0; i < 521; i++) {
            if (isMusicClass(i)) {
                sum += s[i];
                if (s[i] > m) m = s[i];
            }
        }
        music = Math.max(m, Math.min(1f, sum * 0.8f));
        speech = Math.max(s[0], Math.max(s[1], s[2]));
    }

    void close() {
        try { itp.close(); } catch (Exception ignored) { }
    }
}
