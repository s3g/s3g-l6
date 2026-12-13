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
        testAuxLink();
        testCrossfade();
        testSceneMorph();
        testAutomation();
        testLfo();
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

    private static void testLfo() {
        L6Engine engine = new L6Engine(new EventOutput());
        int parameter = L6Parameters.channel(L6Parameters.PAN, 0);
        engine.configureLfo(0, parameter, true, L6Engine.LFO_SINE,
                L6Engine.LFO_BIPOLAR, 127, 1.0, 0);
        engine.tick(250_000_000L);
        check(engine.value(parameter) == 127, "bipolar sine LFO reaches positive peak");
        engine.tick(750_000_000L);
        check(engine.value(parameter) <= 1, "bipolar sine LFO reaches negative peak");
    }

    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
}
