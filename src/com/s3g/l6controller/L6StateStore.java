package com.s3g.l6controller;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Versioned local persistence. Mixer writes remain explicit and separate. */
final class L6StateStore {
    static final class Settings {
        static final int SKIN_BLUE = 0;
        static final int SKIN_LIGHT_GRAY = 1;
        static final int SKIN_HIGH_CONTRAST = 2;

        int midiChannel;
        long morphMs = 1500;
        int selectedEqChannel;
        int motionTarget = L6Parameters.channel(L6Parameters.LEVEL, 0);
        int selectedLfo;
        int skin = SKIN_BLUE;
    }

    private static final String PREFS = "s3g_l6_controller";
    private static final String KEY = "state_v1";
    private final SharedPreferences preferences;

    L6StateStore(Context context) {
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    void save(L6Engine engine, Settings settings) {
        try {
            JSONObject root = new JSONObject();
            root.put("version", 1);
            root.put("midiChannel", settings.midiChannel);
            root.put("morphMs", settings.morphMs);
            root.put("selectedEqChannel", settings.selectedEqChannel);
            root.put("motionTarget", settings.motionTarget);
            root.put("selectedLfo", settings.selectedLfo);
            root.put("skin", settings.skin);
            root.put("motionModes", integers(engine.copyMotionModes()));
            root.put("base", integers(engine.copyBase()));
            root.put("auxLinked", engine.auxLinked());
            root.put("stereoAuxLinked", engine.stereoAuxLinked());

            JSONObject crossfade = new JSONObject();
            crossfade.put("a", engine.crossfadeA());
            crossfade.put("b", engine.crossfadeB());
            crossfade.put("value", engine.crossfadeValue());
            crossfade.put("curve", engine.crossfadeCurve());
            crossfade.put("trimA", engine.crossfadeTrimA());
            crossfade.put("trimB", engine.crossfadeTrimB());
            root.put("crossfade", crossfade);

            JSONArray scenes = new JSONArray();
            for (int slot = 0; slot < L6Engine.SCENE_SLOTS; ++slot) {
                if (!engine.scenePresent(slot)) {
                    scenes.put(JSONObject.NULL);
                } else {
                    JSONObject scene = new JSONObject();
                    scene.put("name", engine.sceneName(slot));
                    scene.put("values", integers(engine.copyScene(slot)));
                    scenes.put(scene);
                }
            }
            root.put("scenes", scenes);

            JSONArray lfos = new JSONArray();
            for (int slot = 0; slot < L6Engine.LFO_SLOTS; ++slot) {
                L6Engine.Lfo lfo = engine.lfo(slot);
                JSONObject object = new JSONObject();
                object.put("target", lfo.target);
                object.put("enabled", lfo.enabled);
                object.put("shape", lfo.shape);
                object.put("mode", lfo.mode);
                object.put("range", lfo.range);
                object.put("depth", lfo.depth);
                object.put("rateHz", lfo.rateHz);
                lfos.put(object);
            }
            root.put("lfos", lfos);

            JSONArray automation = new JSONArray();
            for (int parameter = 0; parameter < L6Parameters.COUNT; ++parameter) {
                L6Engine.AutomationData data = engine.automationData(parameter);
                if (data == null || data.value.length == 0) continue;
                JSONObject object = new JSONObject();
                object.put("parameter", parameter);
                object.put("durationMs", data.durationMs);
                object.put("playing", data.playing);
                object.put("times", longs(data.timeMs));
                object.put("values", integers(data.value));
                automation.put(object);
            }
            root.put("automation", automation);
            preferences.edit().putString(KEY, root.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    Settings load(L6Engine engine, long now) {
        Settings settings = new Settings();
        String text = preferences.getString(KEY, null);
        if (text == null) return settings;
        try {
            JSONObject root = new JSONObject(text);
            if (root.optInt("version", 0) != 1) return settings;
            settings.midiChannel = bounded(root.optInt("midiChannel", 0), 0, 15);
            settings.morphMs = bounded(root.optLong("morphMs", 1500), 0, 30_000);
            settings.selectedEqChannel = bounded(root.optInt("selectedEqChannel", 0), 0, 5);
            settings.motionTarget = bounded(root.optInt("motionTarget", settings.motionTarget),
                    0, L6Parameters.COUNT - 1);
            if (!L6Parameters.isContinuous(settings.motionTarget)) {
                settings.motionTarget = L6Parameters.channel(L6Parameters.LEVEL, 0);
            }
            settings.selectedLfo = bounded(root.optInt("selectedLfo", 0), 0,
                    L6Engine.LFO_SLOTS - 1);
            settings.skin = bounded(root.optInt("skin", Settings.SKIN_BLUE),
                    Settings.SKIN_BLUE, Settings.SKIN_HIGH_CONTRAST);
            engine.setAuxLinked(root.optBoolean("auxLinked", false));
            // Older states predate this switch and always used the stereo-pair convention.
            engine.setStereoAuxLinked(root.optBoolean("stereoAuxLinked", true));

            JSONObject crossfade = root.optJSONObject("crossfade");
            if (crossfade != null) {
                int a = bounded(crossfade.optInt("a", 2), 0, 5);
                int b = bounded(crossfade.optInt("b", 3), 0, 5);
                if (a == b) b = (a + 1) % 6;
                engine.setCrossfadePair(a, b);
                engine.setCrossfadeCurve(crossfade.optInt("curve", 0));
                engine.setCrossfadeTrims(crossfade.optInt("trimA", 127),
                        crossfade.optInt("trimB", 127), now);
                engine.setCrossfade(crossfade.optInt("value", 64), now);
            }

            JSONArray sceneArray = root.optJSONArray("scenes");
            if (sceneArray != null) {
                for (int slot = 0; slot < Math.min(sceneArray.length(), L6Engine.SCENE_SLOTS); ++slot) {
                    JSONObject scene = sceneArray.optJSONObject(slot);
                    if (scene == null) continue;
                    int[] values = readIntegers(scene.optJSONArray("values"), L6Parameters.COUNT);
                    if (values != null) engine.restoreScene(slot,
                            scene.optString("name", "SCENE " + (slot + 1)), values);
                }
            }

            JSONArray lfoArray = root.optJSONArray("lfos");
            if (lfoArray != null) {
                for (int slot = 0; slot < Math.min(lfoArray.length(), L6Engine.LFO_SLOTS); ++slot) {
                    JSONObject lfo = lfoArray.optJSONObject(slot);
                    if (lfo == null) continue;
                    int target = bounded(lfo.optInt("target", 0), 0, L6Parameters.COUNT - 1);
                    if (!L6Parameters.isContinuous(target)) target = L6Parameters.channel(L6Parameters.PAN, slot % 6);
                    engine.configureLfo(slot, target, lfo.optBoolean("enabled", false),
                            lfo.optInt("shape", 0), lfo.optInt("mode", 0),
                            lfo.optInt("range", L6Engine.LFO_RANGE_OFFSET),
                            lfo.optInt("depth", 24), lfo.optDouble("rateHz", 0.25), now);
                }
            }

            JSONArray automation = root.optJSONArray("automation");
            if (automation != null) {
                for (int index = 0; index < automation.length(); ++index) {
                    JSONObject object = automation.optJSONObject(index);
                    if (object == null) continue;
                    int parameter = object.optInt("parameter", -1);
                    if (parameter < 0 || parameter >= L6Parameters.COUNT) continue;
                    long[] times = readLongs(object.optJSONArray("times"));
                    int[] values = readIntegers(object.optJSONArray("values"), -1);
                    if (times == null || values == null || times.length != values.length) continue;
                    engine.restoreAutomation(parameter, new L6Engine.AutomationData(
                            object.optLong("durationMs", 0), times, values,
                            object.optBoolean("playing", false)), now);
                }
            }

            int[] motionModes = readIntegers(root.optJSONArray("motionModes"),
                    L6Parameters.COUNT);
            if (motionModes != null) engine.restoreMotionModes(motionModes, now);

            int[] base = readIntegers(root.optJSONArray("base"), L6Parameters.COUNT);
            if (base != null) engine.restoreBase(base);
        } catch (JSONException ignored) {
        }
        return settings;
    }

    private static JSONArray integers(int[] values) {
        JSONArray result = new JSONArray();
        if (values != null) for (int value : values) result.put(value);
        return result;
    }

    private static JSONArray longs(long[] values) {
        JSONArray result = new JSONArray();
        if (values != null) for (long value : values) result.put(value);
        return result;
    }

    private static int[] readIntegers(JSONArray array, int expected) {
        if (array == null || (expected >= 0 && array.length() != expected)) return null;
        int[] result = new int[array.length()];
        for (int index = 0; index < result.length; ++index) result[index] = array.optInt(index, 0);
        return result;
    }

    private static long[] readLongs(JSONArray array) {
        if (array == null) return null;
        long[] result = new long[array.length()];
        for (int index = 0; index < result.length; ++index) result[index] = array.optLong(index, 0);
        return result;
    }

    private static int bounded(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    private static long bounded(long value, long low, long high) {
        return Math.max(low, Math.min(high, value));
    }
}
