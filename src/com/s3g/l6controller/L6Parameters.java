package com.s3g.l6controller;

import java.util.Arrays;
import java.util.Locale;

/** Factory parameter order and MIDI mapping for the Zoom LiveTrak L6. */
final class L6Parameters {
    static final int CHANNELS = 6;

    static final int EQ_HIGH = 0;
    static final int EQ_MID_FREQUENCY = 1;
    static final int EQ_MID = 2;
    static final int EQ_LOW = 3;
    static final int AUX_1 = 4;
    static final int AUX_2 = 5;
    static final int EFX_SEND = 6;
    static final int PAN = 7;
    static final int LEVEL = 8;
    static final int MUTE = 9;
    static final int CHANNEL_GROUPS = 10;

    static final int MONO_CH_3 = CHANNEL_GROUPS * CHANNELS;
    static final int MONO_CH_4 = MONO_CH_3 + 1;
    static final int USB_CH_5 = MONO_CH_3 + 2;
    static final int USB_CH_6 = MONO_CH_3 + 3;
    static final int EFX_TYPE = MONO_CH_3 + 4;
    static final int COMPRESSOR = MONO_CH_3 + 5;
    static final int COUNT = MONO_CH_3 + 6;
    static final int MOTION_STEREO_AUX_GROUP = -2;

    static final int[] MOTION_BANK_GROUPS = {
            LEVEL, PAN, EQ_HIGH, EQ_MID, EQ_LOW, EQ_MID_FREQUENCY,
            MOTION_STEREO_AUX_GROUP, EFX_SEND
    };
    static final int[] MOTION_MONO_AUX_BANK_GROUPS = {
            LEVEL, PAN, EQ_HIGH, EQ_MID, EQ_LOW, EQ_MID_FREQUENCY,
            AUX_1, AUX_2, EFX_SEND
    };

    static final int[] FACTORY_CC = new int[COUNT];
    static final int[] DEFAULT_VALUE = new int[COUNT];
    static final String[] NAME = new String[COUNT];
    static final String[] SHORT_NAME = new String[COUNT];

    private static final String[] GROUP_NAMES = {
            "EQ HIGH", "MID FREQUENCY", "EQ MID", "EQ LOW", "AUX 1",
            "AUX 2", "EFX SEND", "PAN", "LEVEL", "MUTE"
    };
    private static final String[] GROUP_SHORT_NAMES = {
            "HIGH", "FREQ", "MID", "LOW", "AUX1", "AUX2", "EFX", "PAN", "LEVEL", "MUTE"
    };
    private static final int[][] GROUP_CC = {
            {1, 2, 3, 4, 5, 6},
            {11, 12, 13, 14, 15, 16},
            {21, 22, 23, 24, 25, 26},
            {33, 34, 35, 36, 37, 38},
            {43, 44, 45, 46, 47, 48},
            {53, 54, 55, 56, 57, 58},
            {63, 64, 65, 66, 67, 68},
            {73, 74, 75, 76, 77, 78},
            {83, 84, 85, 86, 87, 88},
            {93, 94, 95, 102, 103, 104}
    };

    static {
        for (int group = 0; group < CHANNEL_GROUPS; ++group) {
            for (int channel = 0; channel < CHANNELS; ++channel) {
                int id = channel(group, channel);
                FACTORY_CC[id] = GROUP_CC[group][channel];
                NAME[id] = GROUP_NAMES[group] + " CH " + (channel + 1);
                SHORT_NAME[id] = "CH" + (channel + 1) + " " + GROUP_SHORT_NAMES[group];
                DEFAULT_VALUE[id] = defaultForGroup(group);
            }
        }
        setGlobal(MONO_CH_3, 109, 0, "MONO ×2 CH 3", "CH3 MONO");
        setGlobal(MONO_CH_4, 110, 0, "MONO ×2 CH 4", "CH4 MONO");
        setGlobal(USB_CH_5, 113, 0, "USB 1/2 CH 5", "CH5 USB");
        setGlobal(USB_CH_6, 114, 0, "USB 3/4 CH 6", "CH6 USB");
        setGlobal(EFX_TYPE, 117, 0, "EFX TYPE", "EFX TYPE");
        setGlobal(COMPRESSOR, 119, 0, "COMPRESSOR", "COMP");
    }

    private L6Parameters() {
    }

    static int channel(int group, int channel) {
        if (group < 0 || group >= CHANNEL_GROUPS || channel < 0 || channel >= CHANNELS) {
            throw new IllegalArgumentException("Invalid L6 channel parameter");
        }
        return group * CHANNELS + channel;
    }

    static int groupOf(int parameter) {
        return parameter >= 0 && parameter < CHANNEL_GROUPS * CHANNELS
                ? parameter / CHANNELS : -1;
    }

    static int channelOf(int parameter) {
        return parameter >= 0 && parameter < CHANNEL_GROUPS * CHANNELS
                ? parameter % CHANNELS : -1;
    }

    static boolean isToggle(int parameter) {
        return groupOf(parameter) == MUTE
                || parameter == MONO_CH_3 || parameter == MONO_CH_4
                || parameter == USB_CH_5 || parameter == USB_CH_6
                || parameter == COMPRESSOR;
    }

    static boolean isContinuous(int parameter) {
        return parameter >= 0 && parameter < COUNT
                && !isToggle(parameter) && parameter != EFX_TYPE;
    }

    static int motionBankForParameter(int parameter) {
        return motionBankForParameter(parameter, true);
    }

    static int motionBankForParameter(int parameter, boolean stereoAuxLinked) {
        int group = groupOf(parameter);
        if (stereoAuxLinked && (group == AUX_1 || group == AUX_2)) {
            group = MOTION_STEREO_AUX_GROUP;
        }
        int[] groups = motionBankGroups(stereoAuxLinked);
        for (int bank = 0; bank < groups.length; ++bank) {
            if (groups[bank] == group) return bank;
        }
        return -1;
    }

    static int motionBankItemCount(int bank) {
        return motionBankItemCount(bank, true);
    }

    static int motionBankItemCount(int bank, boolean stereoAuxLinked) {
        int[] groups = motionBankGroups(stereoAuxLinked);
        if (bank < 0 || bank >= groups.length) {
            throw new IllegalArgumentException("Invalid motion bank");
        }
        return groups[bank] == MOTION_STEREO_AUX_GROUP ? 3 : CHANNELS;
    }

    static int motionBankItemForParameter(int parameter) {
        return motionBankItemForParameter(parameter, true);
    }

    static int motionBankItemForParameter(int parameter, boolean stereoAuxLinked) {
        int group = groupOf(parameter);
        int channel = channelOf(parameter);
        if (stereoAuxLinked && (group == AUX_1 || group == AUX_2)) return channel / 2;
        return channel;
    }

    static int motionBankParameter(int bank, int item) {
        return motionBankParameter(bank, item, true);
    }

    static int motionBankParameter(int bank, int item, boolean stereoAuxLinked) {
        int count = motionBankItemCount(bank, stereoAuxLinked);
        if (item < 0 || item >= count) throw new IllegalArgumentException("Invalid motion item");
        int group = motionBankGroups(stereoAuxLinked)[bank];
        if (group == MOTION_STEREO_AUX_GROUP) {
            return channel(AUX_1, item * 2);
        }
        return channel(group, item);
    }

    static int[] motionBankGroups(boolean stereoAuxLinked) {
        return stereoAuxLinked ? MOTION_BANK_GROUPS : MOTION_MONO_AUX_BANK_GROUPS;
    }

    static int clamp(int value) {
        return Math.max(0, Math.min(127, value));
    }

    static int parameterForFactoryCc(int cc) {
        for (int parameter = 0; parameter < FACTORY_CC.length; ++parameter) {
            if (FACTORY_CC[parameter] == cc) return parameter;
        }
        return -1;
    }

    static boolean recognizedCc(int cc) {
        return cc >= 1 && cc <= 119 && cc != 32 && !(cc >= 96 && cc <= 101);
    }

    static String formatValue(int parameter, int value) {
        value = clamp(value);
        int group = groupOf(parameter);
        if (group == EQ_HIGH || group == EQ_MID || group == EQ_LOW) {
            double db = value >= 64
                    ? (value - 64) * 15.0 / 63.0
                    : (value - 64) * 15.0 / 64.0;
            return String.format(Locale.US, "%+.1f dB", db);
        }
        if (group == EQ_MID_FREQUENCY) {
            double hz = 100.0 * Math.pow(80.0, value / 127.0);
            return hz < 1000.0
                    ? String.format(Locale.US, "%.0f Hz", hz)
                    : String.format(Locale.US, "%.2f kHz", hz / 1000.0);
        }
        if (group == PAN) {
            if (value == 64) return "C";
            return value < 64 ? "L" + (64 - value) : "R" + (value - 64);
        }
        if (group == AUX_1 || group == AUX_2 || group == EFX_SEND) {
            return Math.round(value * 100f / 127f) + "%";
        }
        if (isToggle(parameter)) return value >= 64 ? "ON" : "OFF";
        if (parameter == EFX_TYPE) {
            if (value <= 25) return "HALL";
            if (value <= 50) return "ROOM";
            if (value <= 76) return "SPRING";
            if (value <= 101) return "DELAY";
            return "ECHO";
        }
        return String.format(Locale.US, "%03d", value);
    }

    static String describeFactoryMap() {
        return Arrays.toString(FACTORY_CC);
    }

    private static int defaultForGroup(int group) {
        switch (group) {
            case EQ_HIGH:
            case EQ_MID_FREQUENCY:
            case EQ_MID:
            case EQ_LOW:
            case PAN:
                return 64;
            case LEVEL:
                return 100;
            default:
                return 0;
        }
    }

    private static void setGlobal(int id, int cc, int defaultValue, String name, String shortName) {
        FACTORY_CC[id] = cc;
        DEFAULT_VALUE[id] = defaultValue;
        NAME[id] = name;
        SHORT_NAME[id] = shortName;
    }
}
