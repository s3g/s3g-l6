package com.s3g.l6controller;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class L6CoreTest {
    private static int checks;

    private static final class EventOutput implements L6Engine.Output {
        final List<String> events = new ArrayList<>();

        @Override
        public void sendParameter(int parameter, int value) {
            events.add(parameter + ":" + value);
        }

        @Override
        public void stateChanged() {
        }
    }

    public static void main(String[] arguments) {
        testFactoryMap();
        testMidiParser();
        testMotionBanks();
        testAuxLink();
        testStereoAuxPairs();
        testStereoAuxToggle();
        testStereoAuxMotion();
        testVirtualSolo();
        testCrossfade();
        testSceneMorph();
        testAutomation();
        testConcurrentAutomation();
        testLfo();
        testMotionModes();
        System.out.println("L6 core checks passed: " + checks);
    }

    private static void testFactoryMap() {
        check(L6Parameters.COUNT == 66, "L6 exposes 66 mapped parameters");
        Set<Integer> used = new HashSet<>();
        for (int cc : L6Parameters.FACTORY_CC) {
            check(L6Parameters.recognizedCc(cc), "factory CC is recognized: " + cc);
            check(used.add(cc), "factory CC is unique: " + cc);
        }
        check(L6Parameters.FACTORY_CC[L6Parameters.channel(L6Parameters.LEVEL, 0)] == 83,
                "channel 1 level is CC83");
        check(L6Parameters.FACTORY_CC[L6Parameters.channel(L6Parameters.MUTE, 3)] == 102,
                "channel 4 mute skips reserved CCs");
        check(L6Parameters.FACTORY_CC[L6Parameters.COMPRESSOR] == 119,
                "compressor is CC119");
    }

    private static void testMidiParser() {
        final List<String> messages = new ArrayList<>();
        MidiStreamParser parser = new MidiStreamParser(new MidiStreamParser.Receiver() {
            @Override
            public void controlChange(int channel, int controller, int value, long timestamp) {
                messages.add("cc:" + channel + ":" + controller + ":" + value);
            }

            @Override
            public void programChange(int channel, int program, long timestamp) {
                messages.add("pc:" + channel + ":" + program);
            }
        });
        byte[] controllerMessages = {(byte) 0xb2, 83, 64, (byte) 0xf8, 84, 65};
        parser.accept(controllerMessages, 0, controllerMessages.length, 1);
        parser.accept(new byte[] {(byte) 0xc2, 2}, 0, 2, 2);
        check(messages.size() == 3, "parser emits CC running status and program change");
        check("cc:2:83:64".equals(messages.get(0)), "parser decodes first CC");
        check("cc:2:84:65".equals(messages.get(1)), "parser preserves running status");
        check("pc:2:2".equals(messages.get(2)), "parser decodes scene program change");
    }

    private static void testMotionBanks() {
        Set<Integer> parameters = new HashSet<>();
        check(L6Parameters.MOTION_BANK_GROUPS.length == 8,
                "motion page exposes eight parameter banks");
        for (int bank = 0; bank < L6Parameters.MOTION_BANK_GROUPS.length; ++bank) {
            for (int item = 0; item < L6Parameters.motionBankItemCount(bank); ++item) {
                int parameter = L6Parameters.motionBankParameter(bank, item);
                check(L6Parameters.isContinuous(parameter),
                        "motion bank item is continuous");
                check(parameters.add(parameter), "motion bank item is unique");
                check(L6Parameters.motionBankForParameter(parameter) == bank,
                        "motion bank lookup round-trips");
            }
        }
        check(parameters.size() == 45,
                "motion banks expose 42 channel controls and three stereo AUX pairs");
        for (int channel = 0; channel < L6Parameters.CHANNELS; ++channel) {
            int aux1 = L6Parameters.channel(L6Parameters.AUX_1, channel);
            int aux2 = L6Parameters.channel(L6Parameters.AUX_2, channel);
            check(L6Parameters.motionBankForParameter(aux1)
                            == L6Parameters.motionBankForParameter(aux2),
                    "both mono AUX routes resolve to the shared stereo AUX bank");
            check(L6Parameters.motionBankItemForParameter(aux1) == channel / 2
                            && L6Parameters.motionBankItemForParameter(aux2) == channel / 2,
                    "both mono AUX routes resolve to their stereo channel pair");
        }

        parameters.clear();
        check(L6Parameters.MOTION_MONO_AUX_BANK_GROUPS.length == 9,
                "dual-mono motion exposes separate AUX 1 and AUX 2 banks");
        for (int bank = 0; bank < L6Parameters.MOTION_MONO_AUX_BANK_GROUPS.length; ++bank) {
            for (int item = 0; item < L6Parameters.motionBankItemCount(bank, false); ++item) {
                int parameter = L6Parameters.motionBankParameter(bank, item, false);
                check(parameters.add(parameter), "dual-mono motion bank item is unique");
                check(L6Parameters.motionBankForParameter(parameter, false) == bank,
                        "dual-mono motion bank lookup round-trips");
            }
        }
        check(parameters.size() == 54,
                "dual-mono motion exposes all 12 independent AUX routes");
        for (int channel = 0; channel < L6Parameters.CHANNELS; ++channel) {
            int aux1 = L6Parameters.channel(L6Parameters.AUX_1, channel);
            int aux2 = L6Parameters.channel(L6Parameters.AUX_2, channel);
            check(L6Parameters.motionBankForParameter(aux1, false)
                            != L6Parameters.motionBankForParameter(aux2, false),
                    "dual-mono AUX routes resolve to separate banks");
            check(L6Parameters.motionBankItemForParameter(aux1, false) == channel
                            && L6Parameters.motionBankItemForParameter(aux2, false) == channel,
                    "dual-mono AUX routes retain their channel index");
        }
    }

    private static void testAuxLink() {
        L6Engine engine = new L6Engine(new EventOutput());
        engine.setAuxLinked(true);
        engine.setAuxAmount(0, 100, 1);
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_1, 0)) == 100,
                "linked AUX center writes AUX1");
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_2, 0)) == 100,
                "linked AUX center writes AUX2");
        engine.setAuxBalance(0, 0, 2);
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_1, 0)) == 100,
                "left AUX balance keeps AUX1");
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_2, 0)) == 0,
                "left AUX balance attenuates AUX2");
        engine.setAuxBalance(0, 127, 3);
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_1, 0)) == 0,
                "right AUX balance attenuates AUX1");
        check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_2, 0)) == 100,
                "right AUX balance keeps AUX2");
    }

    private static void testStereoAuxPairs() {
        L6Engine engine = new L6Engine(new EventOutput());
        for (int pair = 0; pair < L6Engine.STEREO_AUX_PAIRS; ++pair) {
            int left = pair * 2;
            int right = left + 1;
            int value = 70 + pair * 10;
            engine.setStereoAuxAmount(pair, value, pair + 1);
            check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_1, left)) == value,
                    "stereo pair " + (pair + 1) + " routes left channel to AUX1");
            check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_2, right)) == value,
                    "stereo pair " + (pair + 1) + " routes right channel to AUX2");
            check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_2, left)) == 0,
                    "stereo pair " + (pair + 1) + " clears left-to-AUX2 cross route");
            check(engine.baseValue(L6Parameters.channel(L6Parameters.AUX_1, right)) == 0,
                    "stereo pair " + (pair + 1) + " clears right-to-AUX1 cross route");
            check(engine.stereoAuxAmount(pair) == value,
                    "stereo pair " + (pair + 1) + " reports its ganged amount");
        }
    }

    private static void testStereoAuxToggle() {
        EventOutput output = new EventOutput();
        L6Engine engine = new L6Engine(output);
        check(engine.stereoAuxLinked(), "stereo AUX convention defaults on");
        int leader = L6Parameters.channel(L6Parameters.AUX_1, 0);
        int follower = L6Parameters.channel(L6Parameters.AUX_2, 1);
        engine.touch(leader, 24, 1);
        engine.touch(follower, 92, 1);
        int eventCount = output.events.size();
        engine.setStereoAuxLinked(false);
        check(output.events.size() == eventCount,
                "switching AUX layout sends no MIDI and preserves live values");
        engine.setStereoAuxAmount(0, 70, 2);
        check(engine.baseValue(leader) == 24 && engine.baseValue(follower) == 92,
                "stereo pair control is inactive in dual-mono mode");
        engine.configureLfo(0, leader, true, L6Engine.LFO_SINE,
                L6Engine.LFO_BIPOLAR, L6Engine.LFO_RANGE_FULL, 127, 1.0,
                2_000_000_000L);
        engine.tick(2_250_000_000L);
        check(engine.value(leader) == 127 && engine.value(follower) == 92,
                "dual-mono motion does not mirror AUX 1 onto AUX 2");
    }

    private static void testStereoAuxMotion() {
        L6Engine engine = new L6Engine(new EventOutput());
        int pair = 1;
        int left = pair * 2;
        int right = left + 1;
        int leader = L6Parameters.channel(L6Parameters.AUX_1, left);
        int follower = L6Parameters.channel(L6Parameters.AUX_2, right);

        engine.armAutomation(leader);
        engine.beginStereoAuxTouch(pair, 0);
        engine.touchStereoAux(pair, 10, 0);
        engine.touchStereoAux(pair, 110, 1_000_000_000L);
        engine.endStereoAuxTouch(pair, 1_000_000_000L);
        engine.tick(1_500_000_000L);
        check(engine.automationState(leader) == L6Engine.AUTOMATION_PLAYING,
                "stereo AUX pair records one shared automation lane");
        check(engine.value(leader) >= 56 && engine.value(leader) <= 64,
                "stereo AUX automation interpolates its leader route");
        check(engine.value(follower) == engine.value(leader),
                "stereo AUX automation mirrors to the paired follower route");
        check(engine.stereoAuxMotionValue(pair) == engine.value(leader),
                "stereo AUX display follows the live automation value");
        check(engine.value(L6Parameters.channel(L6Parameters.AUX_2, left)) == 0
                        && engine.value(L6Parameters.channel(L6Parameters.AUX_1, right)) == 0,
                "stereo AUX motion leaves the two crossed routes cleared");

        engine.configureLfo(0, leader, true, L6Engine.LFO_SINE,
                L6Engine.LFO_BIPOLAR, L6Engine.LFO_RANGE_FULL, 127, 1.0,
                2_000_000_000L);
        engine.tick(2_250_000_000L);
        check(engine.value(leader) == 127 && engine.value(follower) == 127,
                "stereo AUX LFO drives both sides of the pair together");
    }

    private static void testVirtualSolo() {
        L6Engine engine = new L6Engine(new EventOutput());
        int mute1 = L6Parameters.channel(L6Parameters.MUTE, 0);
        int mute2 = L6Parameters.channel(L6Parameters.MUTE, 1);
        int mute3 = L6Parameters.channel(L6Parameters.MUTE, 2);
        engine.touch(mute1, 127, 0);
        engine.touch(mute2, 0, 0);
        engine.touch(mute3, 0, 0);

        engine.toggleSolo(1, 1);
        check(engine.soloActive() && engine.soloed(1), "virtual solo selects a channel");
        check(engine.value(mute1) == 127, "virtual solo mutes non-solo channel");
        check(engine.value(mute2) == 0, "virtual solo leaves selected channel audible");
        check(engine.value(mute3) == 127, "virtual solo mutes every other channel");

        engine.toggleSolo(2, 2);
        check(engine.value(mute2) == 0 && engine.value(mute3) == 0,
                "virtual solo supports multiple selected channels");
        engine.toggleSolo(1, 3);
        check(engine.value(mute2) == 127 && engine.value(mute3) == 0,
                "removing one solo keeps the remaining solo active");
        engine.toggleSolo(2, 4);
        check(!engine.soloActive(), "clearing final solo exits virtual solo mode");
        check(engine.value(mute1) == 127 && engine.value(mute2) == 0
                        && engine.value(mute3) == 0,
                "leaving virtual solo restores underlying mute values");
    }

    private static void testCrossfade() {
        L6Engine engine = new L6Engine(new EventOutput());
        engine.setCrossfadePair(2, 5);
        engine.setCrossfadeCurve(L6Engine.CROSSFADE_LINEAR);
        engine.setCrossfadeTrims(127, 100, 1);
        engine.setCrossfade(0, 2);
        check(engine.baseValue(L6Parameters.channel(L6Parameters.LEVEL, 2)) == 127,
                "crossfade A endpoint reaches trim");
        check(engine.baseValue(L6Parameters.channel(L6Parameters.LEVEL, 5)) == 0,
                "crossfade A endpoint mutes B");
        engine.setCrossfade(127, 3);
        check(engine.baseValue(L6Parameters.channel(L6Parameters.LEVEL, 2)) == 0,
                "crossfade B endpoint mutes A");
        check(engine.baseValue(L6Parameters.channel(L6Parameters.LEVEL, 5)) == 100,
                "crossfade B endpoint reaches trim");
    }

    private static void testSceneMorph() {
        EventOutput output = new EventOutput();
        L6Engine engine = new L6Engine(output);
        int parameter = L6Parameters.channel(L6Parameters.PAN, 0);
        engine.touch(parameter, 10, 0);
        engine.captureScene(0);
        engine.touch(parameter, 100, 1);
        check(engine.recallScene(0, 1000, 1_000_000_000L), "stored scene recalls");
        engine.tick(1_500_000_000L);
        check(Math.abs(engine.baseValue(parameter) - 55) <= 1,
                "scene reaches midpoint during morph");
        engine.tick(2_000_000_000L);
        check(engine.baseValue(parameter) == 10, "scene reaches target");
        check(!engine.morphing(), "scene morph completes");
    }

    private static void testAutomation() {
        L6Engine engine = new L6Engine(new EventOutput());
        int parameter = L6Parameters.channel(L6Parameters.EQ_HIGH, 0);
        engine.armAutomation(parameter);
        engine.beginTouch(parameter, 0);
        engine.touch(parameter, 0, 0);
        engine.touch(parameter, 127, 1_000_000_000L);
        engine.endTouch(parameter, 1_000_000_000L);
        check(engine.automationState(parameter) == L6Engine.AUTOMATION_PLAYING,
                "touch recording enters loop playback");
        engine.tick(1_500_000_000L);
        check(engine.value(parameter) >= 60 && engine.value(parameter) <= 68,
                "automation interpolates recorded values");
        L6Engine.AutomationData data = engine.automationData(parameter);
        check(data != null && data.value.length >= 2 && data.durationMs == 1000,
                "automation data is persistable");
    }

    private static void testConcurrentAutomation() {
        L6Engine engine = new L6Engine(new EventOutput());
        int first = L6Parameters.channel(L6Parameters.LEVEL, 0);
        int second = L6Parameters.channel(L6Parameters.LEVEL, 1);
        engine.armAutomation(first);
        engine.armAutomation(second);
        engine.beginTouch(first, 0);
        engine.beginTouch(second, 0);
        engine.touch(first, 10, 0);
        engine.touch(second, 110, 0);
        engine.touch(first, 110, 1_000_000_000L);
        engine.touch(second, 10, 1_000_000_000L);
        engine.endTouch(first, 1_000_000_000L);
        engine.endTouch(second, 1_000_000_000L);
        engine.tick(1_500_000_000L);
        check(engine.automationState(first) == L6Engine.AUTOMATION_PLAYING
                        && engine.automationState(second) == L6Engine.AUTOMATION_PLAYING,
                "two simultaneous fader gestures create independent automation loops");
        check(engine.value(first) >= 56 && engine.value(first) <= 64,
                "first concurrent automation lane interpolates independently");
        check(engine.value(second) >= 56 && engine.value(second) <= 64,
                "second concurrent automation lane interpolates independently");
    }

    private static void testLfo() {
        L6Engine engine = new L6Engine(new EventOutput());
        int parameter = L6Parameters.channel(L6Parameters.PAN, 0);
        engine.configureLfo(0, parameter, true, L6Engine.LFO_SINE,
                L6Engine.LFO_BIPOLAR, L6Engine.LFO_RANGE_OFFSET, 127, 1.0, 0);
        engine.tick(250_000_000L);
        check(engine.value(parameter) == 127, "bipolar sine LFO reaches positive peak");
        engine.tick(750_000_000L);
        check(engine.value(parameter) <= 1, "bipolar sine LFO reaches negative peak");
        engine.touch(parameter, 30, 800_000_000L);
        engine.setLfoRange(0, L6Engine.LFO_RANGE_FULL);
        engine.tick(1_250_000_000L);
        check(engine.value(parameter) == 127,
                "full-range LFO reaches 127 independently of the base value");
        engine.tick(1_750_000_000L);
        check(engine.value(parameter) == 0,
                "full-range LFO reaches zero independently of depth and base");
        engine.setLfoRange(0, L6Engine.LFO_RANGE_OFFSET);
        engine.tick(2_250_000_000L);
        check(engine.value(parameter) >= 92 && engine.value(parameter) <= 94,
                "offset LFO applies depth relative to the base value");
    }

    private static void testMotionModes() {
        L6Engine engine = new L6Engine(new EventOutput());
        int parameter = L6Parameters.channel(L6Parameters.LEVEL, 0);
        engine.configureLfo(0, parameter, true, L6Engine.LFO_SINE,
                L6Engine.LFO_BIPOLAR, L6Engine.LFO_RANGE_OFFSET, 127, 1.0, 0);
        check(engine.motionMode(parameter) == L6Engine.MOTION_LFO,
                "enabled LFO selects LFO mode for its item");

        engine.setMotionMode(parameter, L6Engine.MOTION_TOUCH, 0, 1);
        check(engine.motionMode(parameter) == L6Engine.MOTION_TOUCH,
                "item switch selects touch mode");
        check(!engine.lfo(0).enabled, "touch mode suppresses assigned LFO output");

        engine.armAutomation(parameter);
        engine.beginTouch(parameter, 10);
        engine.touch(parameter, 20, 10);
        engine.touch(parameter, 100, 1_000_000_010L);
        engine.endTouch(parameter, 1_000_000_010L);
        check(engine.automationState(parameter) == L6Engine.AUTOMATION_PLAYING,
                "touch mode records automation");
        int recordedPoints = engine.automationData(parameter).value.length;

        engine.setMotionMode(parameter, L6Engine.MOTION_LFO, 0, 2_000_000_010L);
        check(engine.motionMode(parameter) == L6Engine.MOTION_LFO,
                "item switch selects LFO mode");
        check(engine.lfo(0).target == parameter, "LFO mode assigns selected slot");
        check(engine.automationState(parameter) == L6Engine.AUTOMATION_OFF,
                "LFO mode stops touch automation playback");
        check(engine.automationData(parameter).value.length == recordedPoints,
                "mode switch preserves recorded automation points");

        engine.setMotionMode(parameter, L6Engine.MOTION_TOUCH, 0, 3_000_000_010L);
        engine.toggleAutomationPlayback(parameter, 3_000_000_010L);
        check(engine.automationState(parameter) == L6Engine.AUTOMATION_PLAYING,
                "preserved automation can resume after switching back to touch");
    }

    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
}
