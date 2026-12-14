package com.s3g.l6controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Platform-independent state, automation, modulation, linking and scenes. */
final class L6Engine {
    interface Output {
        void sendParameter(int parameter, int value);
        void stateChanged();
    }

    static final int AUTOMATION_OFF = 0;
    static final int AUTOMATION_ARMED = 1;
    static final int AUTOMATION_RECORDING = 2;
    static final int AUTOMATION_PLAYING = 3;

    static final int LFO_SINE = 0;
    static final int LFO_TRIANGLE = 1;
    static final int LFO_SQUARE = 2;
    static final int LFO_SAW = 3;
    static final int LFO_SHAPES = 4;

    static final int LFO_BIPOLAR = 0;
    static final int LFO_POSITIVE = 1;
    static final int LFO_NEGATIVE = 2;
    static final int LFO_MODES = 3;

    static final int LFO_RANGE_OFFSET = 0;
    static final int LFO_RANGE_FULL = 1;

    static final int CROSSFADE_LINEAR = 0;
    static final int CROSSFADE_EQUAL_POWER = 1;

    static final int MOTION_TOUCH = 0;
    static final int MOTION_LFO = 1;

    static final int LFO_SLOTS = 8;
    static final int SCENE_SLOTS = 8;
    static final int STEREO_AUX_PAIRS = 3;

    private static final long ECHO_WINDOW_NS = 250_000_000L;
    private static final long MIN_AUTOMATION_NS = 100_000_000L;
    private static final long AUTOMATION_POINT_NS = 8_000_000L;

    static final class Lfo {
        int target;
        boolean enabled;
        int shape = LFO_SINE;
        int mode = LFO_BIPOLAR;
        int range = LFO_RANGE_OFFSET;
        int depth = 24;
        double rateHz = 0.25;
        long phaseOrigin;

        Lfo copy() {
            Lfo result = new Lfo();
            result.target = target;
            result.enabled = enabled;
            result.shape = shape;
            result.mode = mode;
            result.range = range;
            result.depth = depth;
            result.rateHz = rateHz;
            result.phaseOrigin = phaseOrigin;
            return result;
        }
    }

    static final class AutomationData {
        final long durationMs;
        final long[] timeMs;
        final int[] value;
        final boolean playing;

        AutomationData(long durationMs, long[] timeMs, int[] value, boolean playing) {
            this.durationMs = durationMs;
            this.timeMs = timeMs;
            this.value = value;
            this.playing = playing;
        }
    }

    private static final class Point {
        final long time;
        final int value;

        Point(long time, int value) {
            this.time = time;
            this.value = value;
        }
    }

    private static final class AutomationLane {
        final List<Point> points = new ArrayList<>();
        int state = AUTOMATION_OFF;
        long recordOrigin;
        long playOrigin;
        long duration;

        int valueAt(long now) {
            if (points.isEmpty()) return 0;
            if (points.size() == 1 || duration <= 0) return points.get(0).value;
            long phase = Math.floorMod(now - playOrigin, duration);
            Point before = points.get(0);
            for (int index = 1; index < points.size(); ++index) {
                Point after = points.get(index);
                if (phase <= after.time) {
                    long span = Math.max(1, after.time - before.time);
                    double amount = (phase - before.time) / (double) span;
                    return L6Parameters.clamp((int) Math.round(
                            before.value + (after.value - before.value) * amount));
                }
                before = after;
            }
            Point first = points.get(0);
            long wrappedTime = first.time + duration;
            long span = Math.max(1, wrappedTime - before.time);
            double amount = (phase - before.time) / (double) span;
            return L6Parameters.clamp((int) Math.round(
                    before.value + (first.value - before.value) * amount));
        }
    }

    private final Output output;
    private final int[] base = Arrays.copyOf(L6Parameters.DEFAULT_VALUE, L6Parameters.COUNT);
    private final int[] effective = Arrays.copyOf(base, base.length);
    private final int[] lastSent = new int[L6Parameters.COUNT];
    private final long[] lastSentAt = new long[L6Parameters.COUNT];
    private final boolean[] touched = new boolean[L6Parameters.COUNT];
    private final AutomationLane[] automation = new AutomationLane[L6Parameters.COUNT];
    private final Lfo[] lfos = new Lfo[LFO_SLOTS];
    private final int[][] scenes = new int[SCENE_SLOTS][];
    private final String[] sceneNames = new String[SCENE_SLOTS];
    private final boolean[] soloed = new boolean[L6Parameters.CHANNELS];
    private final int[] motionMode = new int[L6Parameters.COUNT];

    private boolean auxLinked;
    private boolean stereoAuxLinked = true;
    private final int[] auxAmount = new int[L6Parameters.CHANNELS];
    private final int[] auxBalance = new int[L6Parameters.CHANNELS];

    private int crossfadeA = 2;
    private int crossfadeB = 3;
    private int crossfadeValue = 64;
    private int crossfadeTrimA = 127;
    private int crossfadeTrimB = 127;
    private int crossfadeCurve = CROSSFADE_LINEAR;

    private boolean morphing;
    private long morphOrigin;
    private long morphDuration;
    private int[] morphStart;
    private int[] morphTarget;

    L6Engine(Output output) {
        this.output = output;
        Arrays.fill(lastSent, -1);
        Arrays.fill(auxBalance, 64);
        for (int parameter = 0; parameter < automation.length; ++parameter) {
            automation[parameter] = new AutomationLane();
        }
        for (int slot = 0; slot < lfos.length; ++slot) {
            lfos[slot] = new Lfo();
            lfos[slot].target = L6Parameters.channel(L6Parameters.PAN, slot % 6);
        }
        for (int slot = 0; slot < sceneNames.length; ++slot) {
            sceneNames[slot] = "SCENE " + (slot + 1);
        }
        syncAllAuxDerived();
    }

    int value(int parameter) {
        return validParameter(parameter) ? effective[parameter] : 0;
    }

    int baseValue(int parameter) {
        return validParameter(parameter) ? base[parameter] : 0;
    }

    int[] copyBase() {
        return Arrays.copyOf(base, base.length);
    }

    void restoreBase(int[] values) {
        if (values == null || values.length != L6Parameters.COUNT) return;
        for (int parameter = 0; parameter < values.length; ++parameter) {
            base[parameter] = L6Parameters.clamp(values[parameter]);
            effective[parameter] = base[parameter];
        }
        syncAllAuxDerived();
        changed();
    }

    void receiveController(int controller, int value, long now) {
        int parameter = L6Parameters.parameterForFactoryCc(controller);
        if (parameter < 0) return;
        value = L6Parameters.clamp(value);
        if (lastSent[parameter] == value && now - lastSentAt[parameter] <= ECHO_WINDOW_NS) {
            effective[parameter] = value;
            changed();
            return;
        }
        if (touched[parameter]) return;
        base[parameter] = value;
        effective[parameter] = value;
        if (L6Parameters.groupOf(parameter) == L6Parameters.AUX_1
                || L6Parameters.groupOf(parameter) == L6Parameters.AUX_2) {
            syncAuxDerived(L6Parameters.channelOf(parameter));
        }
        changed();
    }

    void beginTouch(int parameter, long now) {
        if (!validParameter(parameter)) return;
        touched[parameter] = true;
        AutomationLane lane = automation[parameter];
        if (lane.state == AUTOMATION_ARMED) {
            lane.points.clear();
            lane.recordOrigin = now;
            lane.state = AUTOMATION_RECORDING;
            lane.points.add(new Point(0, effective[parameter]));
        }
        changed();
    }

    void touch(int parameter, int value, long now) {
        if (!validParameter(parameter)) return;
        value = L6Parameters.isToggle(parameter) ? (value >= 64 ? 127 : 0)
                : L6Parameters.clamp(value);
        base[parameter] = value;
        AutomationLane lane = automation[parameter];
        if (lane.state == AUTOMATION_RECORDING) recordPoint(lane, value, now);
        emit(parameter, value, now, false);
    }

    void endTouch(int parameter, long now) {
        if (!validParameter(parameter)) return;
        touched[parameter] = false;
        AutomationLane lane = automation[parameter];
        if (lane.state == AUTOMATION_RECORDING) {
            recordPoint(lane, base[parameter], now);
            lane.duration = Math.max(MIN_AUTOMATION_NS, now - lane.recordOrigin);
            lane.playOrigin = now;
            lane.state = AUTOMATION_PLAYING;
        }
        changed();
    }

    void toggle(int parameter, long now) {
        if (!validParameter(parameter)) return;
        beginTouch(parameter, now);
        touch(parameter, base[parameter] >= 64 ? 0 : 127, now);
        endTouch(parameter, now);
    }

    void armAutomation(int parameter) {
        if (!validParameter(parameter) || !L6Parameters.isContinuous(parameter)) return;
        selectTouchMode(parameter);
        AutomationLane lane = automation[parameter];
        lane.state = lane.state == AUTOMATION_ARMED ? AUTOMATION_OFF : AUTOMATION_ARMED;
        changed();
    }

    void toggleAutomationPlayback(int parameter, long now) {
        if (!validParameter(parameter)) return;
        AutomationLane lane = automation[parameter];
        if (lane.points.isEmpty()) return;
        if (lane.state == AUTOMATION_PLAYING) {
            lane.state = AUTOMATION_OFF;
        } else {
            selectTouchMode(parameter);
            lane.playOrigin = now;
            lane.state = AUTOMATION_PLAYING;
        }
        changed();
    }

    void clearAutomation(int parameter) {
        if (!validParameter(parameter)) return;
        AutomationLane lane = automation[parameter];
        lane.points.clear();
        lane.duration = 0;
        lane.state = AUTOMATION_OFF;
        changed();
    }

    int automationState(int parameter) {
        return validParameter(parameter) ? automation[parameter].state : AUTOMATION_OFF;
    }

    AutomationData automationData(int parameter) {
        if (!validParameter(parameter)) return null;
        AutomationLane lane = automation[parameter];
        long[] times = new long[lane.points.size()];
        int[] values = new int[lane.points.size()];
        for (int index = 0; index < lane.points.size(); ++index) {
            times[index] = lane.points.get(index).time / 1_000_000L;
            values[index] = lane.points.get(index).value;
        }
        return new AutomationData(lane.duration / 1_000_000L, times, values,
                lane.state == AUTOMATION_PLAYING);
    }

    void restoreAutomation(int parameter, AutomationData data, long now) {
        if (!validParameter(parameter) || data == null || data.timeMs.length != data.value.length) return;
        AutomationLane lane = automation[parameter];
        lane.points.clear();
        for (int index = 0; index < data.timeMs.length; ++index) {
            lane.points.add(new Point(Math.max(0, data.timeMs[index]) * 1_000_000L,
                    L6Parameters.clamp(data.value[index])));
        }
        lane.duration = Math.max(0, data.durationMs) * 1_000_000L;
        lane.playOrigin = now;
        lane.state = data.playing && !lane.points.isEmpty()
                ? AUTOMATION_PLAYING : AUTOMATION_OFF;
        if (lane.state == AUTOMATION_PLAYING) selectTouchMode(parameter);
    }

    int motionMode(int parameter) {
        return validParameter(parameter) ? motionMode[parameter] : MOTION_TOUCH;
    }

    int[] copyMotionModes() {
        return Arrays.copyOf(motionMode, motionMode.length);
    }

    void restoreMotionModes(int[] modes, long now) {
        if (modes == null || modes.length != L6Parameters.COUNT) return;
        for (int parameter = 0; parameter < modes.length; ++parameter) {
            motionMode[parameter] = L6Parameters.isContinuous(parameter)
                    && modes[parameter] == MOTION_LFO ? MOTION_LFO : MOTION_TOUCH;
        }
        for (int parameter = 0; parameter < motionMode.length; ++parameter) {
            if (motionMode[parameter] == MOTION_LFO) {
                automation[parameter].state = AUTOMATION_OFF;
            } else {
                disableLfosFor(parameter);
            }
        }
        tick(now);
        changed();
    }

    void setMotionMode(int parameter, int mode, int lfoSlot, long now) {
        if (!validParameter(parameter) || !L6Parameters.isContinuous(parameter)) return;
        if (mode == MOTION_LFO) {
            motionMode[parameter] = MOTION_LFO;
            automation[parameter].state = AUTOMATION_OFF;
            if (validLfo(lfoSlot)) lfos[lfoSlot].target = parameter;
        } else {
            selectTouchMode(parameter);
        }
        tick(now);
        changed();
    }

    Lfo lfo(int slot) {
        return validLfo(slot) ? lfos[slot].copy() : null;
    }

    void configureLfo(int slot, int target, boolean enabled, int shape, int mode,
                      int range, int depth, double rateHz, long now) {
        if (!validLfo(slot) || !validParameter(target) || !L6Parameters.isContinuous(target)) return;
        Lfo lfo = lfos[slot];
        lfo.target = target;
        lfo.enabled = enabled;
        lfo.shape = Math.floorMod(shape, LFO_SHAPES);
        lfo.mode = Math.floorMod(mode, LFO_MODES);
        lfo.range = range == LFO_RANGE_FULL ? LFO_RANGE_FULL : LFO_RANGE_OFFSET;
        lfo.depth = L6Parameters.clamp(depth);
        lfo.rateHz = Math.max(0.02, Math.min(10.0, rateHz));
        if (lfo.phaseOrigin == 0) lfo.phaseOrigin = now;
        if (enabled) selectLfoMode(target);
        changed();
    }

    void setLfoEnabled(int slot, boolean enabled, long now) {
        if (!validLfo(slot)) return;
        lfos[slot].enabled = enabled;
        if (enabled) {
            selectLfoMode(lfos[slot].target);
            lfos[slot].phaseOrigin = now;
        }
        changed();
    }

    void setLfoTarget(int slot, int target) {
        if (!validLfo(slot) || !validParameter(target) || !L6Parameters.isContinuous(target)) return;
        lfos[slot].target = target;
        selectLfoMode(target);
        changed();
    }

    void setLfoShape(int slot, int shape) {
        if (!validLfo(slot)) return;
        lfos[slot].shape = Math.floorMod(shape, LFO_SHAPES);
        changed();
    }

    void setLfoMode(int slot, int mode) {
        if (!validLfo(slot)) return;
        lfos[slot].mode = Math.floorMod(mode, LFO_MODES);
        changed();
    }

    void setLfoRange(int slot, int range) {
        if (!validLfo(slot)) return;
        lfos[slot].range = range == LFO_RANGE_FULL ? LFO_RANGE_FULL : LFO_RANGE_OFFSET;
        changed();
    }

    void setLfoDepth(int slot, int depth) {
        if (!validLfo(slot)) return;
        lfos[slot].depth = L6Parameters.clamp(depth);
        changed();
    }

    void setLfoRate(int slot, double rateHz) {
        if (!validLfo(slot)) return;
        lfos[slot].rateHz = Math.max(0.02, Math.min(10.0, rateHz));
        changed();
    }

    boolean scenePresent(int slot) {
        return validScene(slot) && scenes[slot] != null;
    }

    String sceneName(int slot) {
        return validScene(slot) ? sceneNames[slot] : "";
    }

    void setSceneName(int slot, String name) {
        if (!validScene(slot)) return;
        String clean = name == null ? "" : name.trim();
        sceneNames[slot] = clean.isEmpty() ? "SCENE " + (slot + 1) : clean;
    }

    void captureScene(int slot) {
        if (!validScene(slot)) return;
        scenes[slot] = Arrays.copyOf(base, base.length);
        changed();
    }

    int[] copyScene(int slot) {
        return scenePresent(slot) ? Arrays.copyOf(scenes[slot], scenes[slot].length) : null;
    }

    void restoreScene(int slot, String name, int[] values) {
        if (!validScene(slot) || values == null || values.length != L6Parameters.COUNT) return;
        scenes[slot] = new int[values.length];
        for (int index = 0; index < values.length; ++index) {
            scenes[slot][index] = L6Parameters.clamp(values[index]);
        }
        setSceneName(slot, name);
    }

    boolean recallScene(int slot, long durationMs, long now) {
        if (!scenePresent(slot)) return false;
        stopAutomationPlayback();
        if (durationMs <= 0) {
            morphing = false;
            System.arraycopy(scenes[slot], 0, base, 0, base.length);
            tick(now);
        } else {
            morphStart = Arrays.copyOf(base, base.length);
            morphTarget = Arrays.copyOf(scenes[slot], base.length);
            morphOrigin = now;
            morphDuration = Math.max(1, durationMs) * 1_000_000L;
            morphing = true;
        }
        changed();
        return true;
    }

    boolean morphing() {
        return morphing;
    }

    boolean auxLinked() {
        return auxLinked;
    }

    void setAuxLinked(boolean linked) {
        auxLinked = linked;
        syncAllAuxDerived();
        changed();
    }

    boolean stereoAuxLinked() {
        return stereoAuxLinked;
    }

    /** Changes only the controller layout; it never rewrites or emits AUX values. */
    void setStereoAuxLinked(boolean linked) {
        stereoAuxLinked = linked;
        changed();
    }

    int auxAmount(int channel) {
        return validChannel(channel) ? auxAmount[channel] : 0;
    }

    int auxBalance(int channel) {
        return validChannel(channel) ? auxBalance[channel] : 64;
    }

    /**
     * Returns the shared send amount for a stereo channel pair. The left
     * channel feeds AUX 1 and the right channel feeds AUX 2.
     */
    int stereoAuxAmount(int pair) {
        if (!validStereoPair(pair)) return 0;
        int leftChannel = pair * 2;
        int rightChannel = leftChannel + 1;
        int left = base[L6Parameters.channel(L6Parameters.AUX_1, leftChannel)];
        int right = base[L6Parameters.channel(L6Parameters.AUX_2, rightChannel)];
        return Math.max(left, right);
    }

    /**
     * Gangs the intended stereo routes and clears the two crossed routes so
     * the paired mono buses carry left and right rather than two mono sums.
     */
    void setStereoAuxAmount(int pair, int value, long now) {
        if (!stereoAuxLinked || !validStereoPair(pair)) return;
        value = L6Parameters.clamp(value);
        int leftChannel = pair * 2;
        int rightChannel = leftChannel + 1;
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_1, leftChannel), value, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_2, rightChannel), value, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_2, leftChannel), 0, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_1, rightChannel), 0, now);
        syncAuxDerived(leftChannel);
        syncAuxDerived(rightChannel);
    }

    int stereoAuxMotionValue(int pair) {
        if (!validStereoPair(pair)) return 0;
        int leader = stereoAuxLeader(pair);
        return stereoAuxMotionActive(pair) ? effective[leader] : stereoAuxAmount(pair);
    }

    void beginStereoAuxTouch(int pair, long now) {
        if (!stereoAuxLinked || !validStereoPair(pair)) return;
        beginTouch(stereoAuxLeader(pair), now);
    }

    void touchStereoAux(int pair, int value, long now) {
        if (!stereoAuxLinked || !validStereoPair(pair)) return;
        value = L6Parameters.clamp(value);
        int leftChannel = pair * 2;
        int rightChannel = leftChannel + 1;
        touch(stereoAuxLeader(pair), value, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_2, rightChannel), value, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_2, leftChannel), 0, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_1, rightChannel), 0, now);
        syncAuxDerived(leftChannel);
        syncAuxDerived(rightChannel);
    }

    void endStereoAuxTouch(int pair, long now) {
        if (!stereoAuxLinked || !validStereoPair(pair)) return;
        endTouch(stereoAuxLeader(pair), now);
    }

    boolean soloed(int channel) {
        return validChannel(channel) && soloed[channel];
    }

    boolean soloActive() {
        for (boolean selected : soloed) {
            if (selected) return true;
        }
        return false;
    }

    void toggleSolo(int channel, long now) {
        if (!validChannel(channel)) return;
        soloed[channel] = !soloed[channel];
        tick(now);
        changed();
    }

    void clearSolo(long now) {
        if (!soloActive()) return;
        Arrays.fill(soloed, false);
        tick(now);
        changed();
    }

    void setAuxAmount(int channel, int value, long now) {
        if (!validChannel(channel)) return;
        auxAmount[channel] = L6Parameters.clamp(value);
        applyAux(channel, now);
    }

    void setAuxBalance(int channel, int value, long now) {
        if (!validChannel(channel)) return;
        auxBalance[channel] = L6Parameters.clamp(value);
        applyAux(channel, now);
    }

    int crossfadeA() {
        return crossfadeA;
    }

    int crossfadeB() {
        return crossfadeB;
    }

    int crossfadeValue() {
        return crossfadeValue;
    }

    int crossfadeCurve() {
        return crossfadeCurve;
    }

    int crossfadeTrimA() {
        return crossfadeTrimA;
    }

    int crossfadeTrimB() {
        return crossfadeTrimB;
    }

    void setCrossfadePair(int channelA, int channelB) {
        if (!validChannel(channelA) || !validChannel(channelB) || channelA == channelB) return;
        crossfadeA = channelA;
        crossfadeB = channelB;
        changed();
    }

    void setCrossfadeCurve(int curve) {
        crossfadeCurve = curve == CROSSFADE_EQUAL_POWER
                ? CROSSFADE_EQUAL_POWER : CROSSFADE_LINEAR;
        changed();
    }

    void setCrossfadeTrims(int trimA, int trimB, long now) {
        crossfadeTrimA = L6Parameters.clamp(trimA);
        crossfadeTrimB = L6Parameters.clamp(trimB);
        setCrossfade(crossfadeValue, now);
    }

    void setCrossfade(int value, long now) {
        crossfadeValue = L6Parameters.clamp(value);
        double position = crossfadeValue / 127.0;
        double gainA;
        double gainB;
        if (crossfadeCurve == CROSSFADE_EQUAL_POWER) {
            gainA = Math.cos(position * Math.PI * 0.5);
            gainB = Math.sin(position * Math.PI * 0.5);
        } else {
            gainA = 1.0 - position;
            gainB = position;
        }
        setBaseAndEmit(L6Parameters.channel(L6Parameters.LEVEL, crossfadeA),
                (int) Math.round(crossfadeTrimA * gainA), now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.LEVEL, crossfadeB),
                (int) Math.round(crossfadeTrimB * gainB), now);
    }

    void pushState(long now) {
        for (int parameter = 0; parameter < base.length; ++parameter) {
            emit(parameter, base[parameter], now, true);
        }
    }

    boolean tick(long now) {
        boolean wasMorphing = morphing;
        boolean soloing = soloActive();
        if (morphing) {
            double amount = Math.min(1.0, Math.max(0.0,
                    (now - morphOrigin) / (double) morphDuration));
            for (int parameter = 0; parameter < base.length; ++parameter) {
                base[parameter] = L6Parameters.clamp((int) Math.round(
                        morphStart[parameter]
                                + (morphTarget[parameter] - morphStart[parameter]) * amount));
            }
            if (amount >= 1.0) morphing = false;
        }

        boolean emitted = false;
        for (int parameter = 0; parameter < base.length; ++parameter) {
            int value = base[parameter];
            AutomationLane lane = automation[parameter];
            if (!touched[parameter] && motionMode[parameter] == MOTION_TOUCH
                    && lane.state == AUTOMATION_PLAYING && !lane.points.isEmpty()) {
                value = lane.valueAt(now);
            }
            if (!touched[parameter] && motionMode[parameter] == MOTION_LFO) {
                value = modulatedValue(parameter, value, now);
            }
            if (soloing && L6Parameters.groupOf(parameter) == L6Parameters.MUTE) {
                value = soloed[L6Parameters.channelOf(parameter)] ? 0 : 127;
            }
            int previous = effective[parameter];
            emit(parameter, value, now, false);
            emitted |= previous != effective[parameter];
        }
        for (int pair = 0; stereoAuxLinked && pair < STEREO_AUX_PAIRS; ++pair) {
            if (!stereoAuxMotionActive(pair)) continue;
            int leader = stereoAuxLeader(pair);
            int follower = L6Parameters.channel(L6Parameters.AUX_2, pair * 2 + 1);
            int previous = effective[follower];
            emit(follower, effective[leader], now, false);
            emitted |= previous != effective[follower];
        }
        if (wasMorphing != morphing) changed();
        return emitted;
    }

    private int modulatedValue(int parameter, int value, long now) {
        double result = value;
        for (Lfo lfo : lfos) {
            if (!lfo.enabled || lfo.target != parameter) continue;
            double phase = ((now - lfo.phaseOrigin) * 1e-9 * lfo.rateHz) % 1.0;
            if (phase < 0) phase += 1.0;
            double wave = wave(lfo.shape, phase);
            if (lfo.range == LFO_RANGE_FULL) {
                result = (wave + 1.0) * 63.5;
                continue;
            }
            if (lfo.mode == LFO_POSITIVE) {
                result += (wave + 1.0) * 0.5 * lfo.depth;
            } else if (lfo.mode == LFO_NEGATIVE) {
                result -= (wave + 1.0) * 0.5 * lfo.depth;
            } else {
                result += wave * lfo.depth * 0.5;
            }
        }
        return L6Parameters.clamp((int) Math.round(result));
    }

    private static double wave(int shape, double phase) {
        switch (shape) {
            case LFO_TRIANGLE:
                return 1.0 - 4.0 * Math.abs(phase - 0.5);
            case LFO_SQUARE:
                return phase < 0.5 ? 1.0 : -1.0;
            case LFO_SAW:
                return phase * 2.0 - 1.0;
            case LFO_SINE:
            default:
                return Math.sin(phase * Math.PI * 2.0);
        }
    }

    private void applyAux(int channel, long now) {
        if (!auxLinked || !validChannel(channel)) return;
        int amount = auxAmount[channel];
        int balance = auxBalance[channel];
        int first = amount;
        int second = amount;
        if (balance < 64) {
            second = Math.round(amount * balance / 64f);
        } else if (balance > 64) {
            first = Math.round(amount * (127 - balance) / 63f);
        }
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_1, channel), first, now);
        setBaseAndEmit(L6Parameters.channel(L6Parameters.AUX_2, channel), second, now);
    }

    private void syncAllAuxDerived() {
        for (int channel = 0; channel < L6Parameters.CHANNELS; ++channel) {
            syncAuxDerived(channel);
        }
    }

    private void syncAuxDerived(int channel) {
        int first = base[L6Parameters.channel(L6Parameters.AUX_1, channel)];
        int second = base[L6Parameters.channel(L6Parameters.AUX_2, channel)];
        auxAmount[channel] = Math.max(first, second);
        if (first == second) {
            auxBalance[channel] = 64;
        } else if (first > second && first > 0) {
            auxBalance[channel] = Math.round(second * 64f / first);
        } else if (second > 0) {
            auxBalance[channel] = 127 - Math.round(first * 63f / second);
        }
    }

    private void recordPoint(AutomationLane lane, int value, long now) {
        long time = Math.max(0, now - lane.recordOrigin);
        if (!lane.points.isEmpty()) {
            Point previous = lane.points.get(lane.points.size() - 1);
            if (previous.value == value && time - previous.time < AUTOMATION_POINT_NS) return;
        }
        lane.points.add(new Point(time, L6Parameters.clamp(value)));
    }

    private void stopAutomationPlayback() {
        for (AutomationLane lane : automation) {
            if (lane.state == AUTOMATION_PLAYING || lane.state == AUTOMATION_ARMED) {
                lane.state = AUTOMATION_OFF;
            }
        }
    }

    private void selectTouchMode(int parameter) {
        if (!validParameter(parameter) || !L6Parameters.isContinuous(parameter)) return;
        motionMode[parameter] = MOTION_TOUCH;
        disableLfosFor(parameter);
    }

    private void selectLfoMode(int parameter) {
        if (!validParameter(parameter) || !L6Parameters.isContinuous(parameter)) return;
        motionMode[parameter] = MOTION_LFO;
        automation[parameter].state = AUTOMATION_OFF;
    }

    private void disableLfosFor(int parameter) {
        for (Lfo lfo : lfos) {
            if (lfo.target == parameter) lfo.enabled = false;
        }
    }

    private int stereoAuxLeader(int pair) {
        return L6Parameters.channel(L6Parameters.AUX_1, pair * 2);
    }

    private boolean stereoAuxMotionActive(int pair) {
        if (!stereoAuxLinked) return false;
        int leader = stereoAuxLeader(pair);
        AutomationLane lane = automation[leader];
        if (touched[leader]) return true;
        if (motionMode[leader] == MOTION_TOUCH && lane.state == AUTOMATION_PLAYING
                && !lane.points.isEmpty()) return true;
        if (motionMode[leader] != MOTION_LFO) return false;
        for (Lfo lfo : lfos) {
            if (lfo.enabled && lfo.target == leader) return true;
        }
        return false;
    }

    private void setBaseAndEmit(int parameter, int value, long now) {
        value = L6Parameters.clamp(value);
        base[parameter] = value;
        emit(parameter, value, now, false);
    }

    private void emit(int parameter, int value, long now, boolean force) {
        value = L6Parameters.clamp(value);
        if (!force && effective[parameter] == value) return;
        effective[parameter] = value;
        lastSent[parameter] = value;
        lastSentAt[parameter] = now;
        if (output != null) output.sendParameter(parameter, value);
        changed();
    }

    private void changed() {
        if (output != null) output.stateChanged();
    }

    private static boolean validParameter(int parameter) {
        return parameter >= 0 && parameter < L6Parameters.COUNT;
    }

    private static boolean validChannel(int channel) {
        return channel >= 0 && channel < L6Parameters.CHANNELS;
    }

    private static boolean validStereoPair(int pair) {
        return pair >= 0 && pair < STEREO_AUX_PAIRS;
    }

    private static boolean validLfo(int slot) {
        return slot >= 0 && slot < LFO_SLOTS;
    }

    private static boolean validScene(int slot) {
        return slot >= 0 && slot < SCENE_SLOTS;
    }
}
