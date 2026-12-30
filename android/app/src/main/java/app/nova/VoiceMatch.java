package app.nova;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Compares the speaker's voice print with the owner's. A filter, not real security. */
final class VoiceMatch {
    static final int SAMPLES = 5;
    private final SharedPreferences store;
    private final List<double[]> samples = new ArrayList<>();

    VoiceMatch(Context context) {
        store = context.getSharedPreferences("voice", Context.MODE_PRIVATE);
    }

    boolean enrolled() {
        return store.contains("print");
    }

    static double[] vector(JSONObject result) throws Exception {
        JSONArray values = result.optJSONArray("spk");
        if (values == null) return null;
        double[] v = new double[values.length()];
        for (int i = 0; i < v.length; i++) v[i] = values.getDouble(i);
        return unit(v);
    }

    /** Returns how many more samples are needed; saves the voice print at zero. */
    int add(double[] sample) {
        samples.add(sample);
        if (samples.size() < SAMPLES) return SAMPLES - samples.size();
        double[] mean = new double[sample.length];
        for (double[] s : samples) for (int i = 0; i < mean.length; i++) mean[i] += s[i];
        mean = unit(mean);
        double lowest = 1;
        for (double[] s : samples) lowest = Math.min(lowest, dot(s, mean));
        JSONArray saved = new JSONArray();
        try {
            for (double x : mean) saved.put(x);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        float limit = (float) Math.max(0.3, Math.min(0.7, lowest - 0.12));
        store.edit().putString("print", saved.toString()).putFloat("limit", limit).apply();
        samples.clear();
        return 0;
    }

    double score(double[] sample) throws Exception {
        JSONArray saved = new JSONArray(store.getString("print", "[]"));
        double[] owner = new double[saved.length()];
        for (int i = 0; i < owner.length; i++) owner[i] = saved.getDouble(i);
        return owner.length == sample.length ? dot(owner, sample) : 0;
    }

    float limit() {
        return store.getFloat("limit", 0.5f);
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += a[i] * b[i];
        return sum;
    }

    private static double[] unit(double[] v) {
        double length = Math.sqrt(dot(v, v));
        for (int i = 0; i < v.length; i++) v[i] /= length == 0 ? 1 : length;
        return v;
    }
}
