package com.s3g.l6controller;

/** Small allocation-free parser for the channel messages used by the L6. */
final class MidiStreamParser {
    interface Receiver {
        void controlChange(int channel, int controller, int value, long timestamp);
        void programChange(int channel, int program, long timestamp);
    }

    private final Receiver receiver;
    private int runningStatus;
    private int firstData;
    private int dataCount;
    private boolean systemExclusive;

    MidiStreamParser(Receiver receiver) {
        this.receiver = receiver;
    }

    void reset() {
        runningStatus = 0;
        firstData = 0;
        dataCount = 0;
        systemExclusive = false;
    }

    void accept(byte[] data, int offset, int count, long timestamp) {
        int end = offset + count;
        for (int index = offset; index < end; ++index) {
            int value = data[index] & 0xff;
            if (value >= 0xf8) continue; // Real-time bytes can occur anywhere.
            if (systemExclusive) {
                if (value == 0xf7) systemExclusive = false;
                continue;
            }
            if (value == 0xf0) {
                systemExclusive = true;
                runningStatus = 0;
                dataCount = 0;
                continue;
            }
            if ((value & 0x80) != 0) {
                if (value < 0xf0) {
                    runningStatus = value;
                } else {
                    runningStatus = 0;
                }
                dataCount = 0;
                continue;
            }
            if (runningStatus == 0) continue;

            int command = runningStatus & 0xf0;
            int needed = command == 0xc0 || command == 0xd0 ? 1 : 2;
            if (needed == 1) {
                deliver(command, runningStatus & 0x0f, value, 0, timestamp);
                dataCount = 0;
            } else if (dataCount == 0) {
                firstData = value;
                dataCount = 1;
            } else {
                deliver(command, runningStatus & 0x0f, firstData, value, timestamp);
                dataCount = 0;
            }
        }
    }

    private void deliver(int command, int channel, int first, int second, long timestamp) {
        if (command == 0xb0) {
            receiver.controlChange(channel, first & 0x7f, second & 0x7f, timestamp);
        } else if (command == 0xc0) {
            receiver.programChange(channel, first & 0x7f, timestamp);
        }
    }
}
