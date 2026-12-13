package com.s3g.l6controller;

import android.content.Context;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Bundle;
import android.os.Handler;

import java.io.IOException;
import java.util.Locale;

/** Opens the L6 USB device's second virtual MIDI port in both directions. */
final class L6MidiConnection {
    interface Listener {
        void midiStatus(String status, boolean connected);
        void midiControlChange(int channel, int controller, int value);
        void midiProgramChange(int channel, int program);
    }

    private final MidiManager manager;
    private final Handler mainHandler;
    private final Listener listener;
    private final MidiStreamParser parser;

    private MidiDevice device;
    private MidiInputPort sendPort;
    private MidiOutputPort receivePort;
    private boolean started;
    private boolean opening;
    private String deviceDescription = "L6 NOT CONNECTED";

    private final MidiReceiver receiver = new MidiReceiver() {
        @Override
        public void onSend(byte[] data, int offset, int count, long timestamp) {
            parser.accept(data, offset, count, timestamp);
        }
    };

    private final MidiManager.DeviceCallback callback = new MidiManager.DeviceCallback() {
        @Override
        public void onDeviceAdded(MidiDeviceInfo info) {
            if (isL6(info)) connect(info);
        }

        @Override
        public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && device.getInfo().getId() == info.getId()) {
                close("L6 DISCONNECTED");
                scan();
            }
        }
    };

    L6MidiConnection(Context context, Handler mainHandler, Listener listener) {
        this.manager = (MidiManager) context.getSystemService(Context.MIDI_SERVICE);
        this.mainHandler = mainHandler;
        this.listener = listener;
        this.parser = new MidiStreamParser(new MidiStreamParser.Receiver() {
            @Override
            public void controlChange(final int channel, final int controller,
                                      final int value, long timestamp) {
                L6MidiConnection.this.mainHandler.post(() ->
                        L6MidiConnection.this.listener.midiControlChange(channel, controller, value));
            }

            @Override
            public void programChange(final int channel, final int program, long timestamp) {
                L6MidiConnection.this.mainHandler.post(() ->
                        L6MidiConnection.this.listener.midiProgramChange(channel, program));
            }
        });
    }

    void start() {
        if (started) return;
        started = true;
        if (manager == null) {
            status("ANDROID MIDI SERVICE UNAVAILABLE", false);
            return;
        }
        manager.registerDeviceCallback(callback, mainHandler);
        scan();
    }

    void stop() {
        if (!started) return;
        started = false;
        if (manager != null) manager.unregisterDeviceCallback(callback);
        close("MIDI PAUSED");
    }

    void rescan() {
        close(null);
        scan();
    }

    boolean connected() {
        return sendPort != null && receivePort != null;
    }

    String description() {
        return deviceDescription;
    }

    void sendController(int midiChannel, int controller, int value) {
        MidiInputPort port = sendPort;
        if (port == null) return;
        byte[] message = {
                (byte) (0xb0 | (midiChannel & 0x0f)),
                (byte) (controller & 0x7f),
                (byte) (value & 0x7f)
        };
        try {
            port.send(message, 0, message.length, System.nanoTime());
        } catch (IOException failure) {
            close("MIDI SEND ERROR");
            scan();
        }
    }

    void sendProgram(int midiChannel, int program) {
        MidiInputPort port = sendPort;
        if (port == null) return;
        byte[] message = {
                (byte) (0xc0 | (midiChannel & 0x0f)),
                (byte) (program & 0x7f)
        };
        try {
            port.send(message, 0, message.length, System.nanoTime());
        } catch (IOException failure) {
            close("MIDI SEND ERROR");
            scan();
        }
    }

    private void scan() {
        if (!started || manager == null || opening || connected()) return;
        for (MidiDeviceInfo info : manager.getDevices()) {
            if (isL6(info)) {
                connect(info);
                return;
            }
        }
        status("CONNECT L6 WITH USB OTG", false);
    }

    private void connect(final MidiDeviceInfo info) {
        if (!started || manager == null || opening || connected()) return;
        opening = true;
        status("OPENING L6 MIXER CONTROL", false);
        manager.openDevice(info, candidate -> {
            opening = false;
            if (!started) {
                closeDevice(candidate);
                return;
            }
            if (candidate == null) {
                status("L6 MIDI OPEN FAILED", false);
                return;
            }

            close(null);
            int inputNumber = mixerPort(info, MidiDeviceInfo.PortInfo.TYPE_INPUT);
            int outputNumber = mixerPort(info, MidiDeviceInfo.PortInfo.TYPE_OUTPUT);
            MidiInputPort input = candidate.openInputPort(inputNumber);
            MidiOutputPort output = candidate.openOutputPort(outputNumber);
            if (input == null || output == null) {
                closePort(input);
                closePort(output);
                closeDevice(candidate);
                status("L6 MIXER PORT 2 UNAVAILABLE", false);
                return;
            }
            output.connect(receiver);
            device = candidate;
            sendPort = input;
            receivePort = output;
            parser.reset();
            deviceDescription = friendlyName(info) + "  /  PORT " + (inputNumber + 1);
            status(deviceDescription, true);
        }, mainHandler);
    }

    private int mixerPort(MidiDeviceInfo info, int type) {
        int fallback = type == MidiDeviceInfo.PortInfo.TYPE_INPUT
                ? (info.getInputPortCount() > 1 ? 1 : 0)
                : (info.getOutputPortCount() > 1 ? 1 : 0);
        for (MidiDeviceInfo.PortInfo port : info.getPorts()) {
            String name = port.getName() == null ? "" : port.getName().toLowerCase(Locale.US);
            if (port.getType() == type && (name.contains("mixer") || name.contains("control"))) {
                return port.getPortNumber();
            }
        }
        return fallback;
    }

    private boolean isL6(MidiDeviceInfo info) {
        if (info == null || info.getType() != MidiDeviceInfo.TYPE_USB
                || info.getInputPortCount() < 2 || info.getOutputPortCount() < 2) return false;
        Bundle properties = info.getProperties();
        String identity = (property(properties, MidiDeviceInfo.PROPERTY_NAME) + " "
                + property(properties, MidiDeviceInfo.PROPERTY_PRODUCT) + " "
                + property(properties, MidiDeviceInfo.PROPERTY_MANUFACTURER)).toLowerCase(Locale.US);
        return identity.contains("zoom") && (identity.contains("l6") || identity.contains("livetrak"));
    }

    private String friendlyName(MidiDeviceInfo info) {
        Bundle properties = info.getProperties();
        String product = property(properties, MidiDeviceInfo.PROPERTY_PRODUCT);
        if (!product.isEmpty()) return product.toUpperCase(Locale.US);
        String name = property(properties, MidiDeviceInfo.PROPERTY_NAME);
        return name.isEmpty() ? "ZOOM L6" : name.toUpperCase(Locale.US);
    }

    private static String property(Bundle properties, String key) {
        String value = properties == null ? null : properties.getString(key);
        return value == null ? "" : value;
    }

    private void close(String nextStatus) {
        closePort(sendPort);
        closePort(receivePort);
        closeDevice(device);
        sendPort = null;
        receivePort = null;
        device = null;
        parser.reset();
        if (nextStatus != null) status(nextStatus, false);
    }

    private void status(String text, boolean connected) {
        deviceDescription = text;
        if (listener != null) listener.midiStatus(text, connected);
    }

    private static void closePort(java.io.Closeable port) {
        if (port == null) return;
        try {
            port.close();
        } catch (IOException ignored) {
        }
    }

    private static void closeDevice(MidiDevice candidate) {
        if (candidate == null) return;
        try {
            candidate.close();
        } catch (IOException ignored) {
        }
    }
}
