package com.s3g.l6controller;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelUuid;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Opens the Zoom L6 USB control port or a standard bidirectional BLE MIDI device. */
final class L6MidiConnection {
    interface Listener {
        void midiStatus(String status, boolean connected);
        void midiControlChange(int channel, int controller, int value);
        void midiProgramChange(int channel, int program);
    }

    private static final UUID BLE_MIDI_SERVICE =
            UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700");
    private static final long BLE_SCAN_TIMEOUT_MS = 15_000;

    private final Context context;
    private final MidiManager manager;
    private final BluetoothAdapter bluetoothAdapter;
    private final Handler mainHandler;
    private final Listener listener;
    private final MidiStreamParser parser;

    private MidiDevice device;
    private MidiInputPort sendPort;
    private MidiOutputPort receivePort;
    private BluetoothLeScanner bleScanner;
    private boolean started;
    private boolean opening;
    private boolean bleScanning;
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
            if (isSupported(info)) connect(info);
        }

        @Override
        public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && device.getInfo().getId() == info.getId()) {
                close("MIDI DISCONNECTED");
                scan();
            }
        }
    };

    private final ScanCallback bleCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            if (result == null || result.getDevice() == null) return;
            mainHandler.post(() -> connectBluetooth(result.getDevice()));
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            if (results == null || results.isEmpty()) return;
            ScanResult result = results.get(0);
            if (result != null && result.getDevice() != null) {
                mainHandler.post(() -> connectBluetooth(result.getDevice()));
            }
        }

        @Override
        public void onScanFailed(int errorCode) {
            mainHandler.post(() -> {
                bleScanning = false;
                if (started && !connected()) {
                    status("BLE MIDI SCAN ERROR " + errorCode, false);
                }
            });
        }
    };

    private final Runnable bleScanTimeout = new Runnable() {
        @Override
        public void run() {
            if (!bleScanning) return;
            stopBleScan();
            if (started && !connected() && !opening) {
                status("CONNECT ZOOM L6 USB OR BLE MIDI", false);
            }
        }
    };

    L6MidiConnection(Context context, Handler mainHandler, Listener listener) {
        this.context = context.getApplicationContext();
        this.manager = (MidiManager) context.getSystemService(Context.MIDI_SERVICE);
        BluetoothManager bluetoothManager =
                (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        this.bluetoothAdapter = bluetoothManager == null ? null : bluetoothManager.getAdapter();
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
            if (isSupported(info)) {
                connect(info);
                return;
            }
        }
        startBleScan();
    }

    private void connect(final MidiDeviceInfo info) {
        if (!started || manager == null || opening || connected()) return;
        opening = true;
        stopBleScan();
        status(info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH
                ? "OPENING BLE MIDI" : "OPENING ZOOM L6 MIXER CONTROL", false);
        manager.openDevice(info, candidate -> finishConnection(candidate, null), mainHandler);
    }

    private void connectBluetooth(final BluetoothDevice bluetoothDevice) {
        if (!started || manager == null || opening || connected() || bluetoothDevice == null) return;
        if (!hasBlePermissions()) {
            status("ALLOW ANDROID NEARBY DEVICES FOR BLE MIDI", false);
            return;
        }
        opening = true;
        stopBleScan();
        final String name = bluetoothName(bluetoothDevice);
        status("OPENING " + name, false);
        try {
            manager.openBluetoothDevice(bluetoothDevice,
                    candidate -> finishConnection(candidate, name), mainHandler);
        } catch (SecurityException failure) {
            opening = false;
            status("ALLOW ANDROID NEARBY DEVICES FOR BLE MIDI", false);
        }
    }

    private void finishConnection(MidiDevice candidate, String bluetoothName) {
        opening = false;
        if (!started) {
            closeDevice(candidate);
            return;
        }
        if (candidate == null) {
            status(bluetoothName == null ? "ZOOM L6 MIDI OPEN FAILED"
                    : "BLE MIDI OPEN FAILED", false);
            return;
        }

        MidiDeviceInfo info = candidate.getInfo();
        close(null);
        int inputNumber = mixerPort(info, MidiDeviceInfo.PortInfo.TYPE_INPUT);
        int outputNumber = mixerPort(info, MidiDeviceInfo.PortInfo.TYPE_OUTPUT);
        MidiInputPort input = candidate.openInputPort(inputNumber);
        MidiOutputPort output = candidate.openOutputPort(outputNumber);
        if (input == null || output == null) {
            closePort(input);
            closePort(output);
            closeDevice(candidate);
            status(info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH
                    ? "BLE MIDI IN/OUT UNAVAILABLE"
                    : "ZOOM L6 MIXER PORT 2 UNAVAILABLE", false);
            return;
        }
        output.connect(receiver);
        device = candidate;
        sendPort = input;
        receivePort = output;
        parser.reset();
        if (info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH) {
            status((bluetoothName == null ? friendlyName(info) : bluetoothName)
                    + "  /  BLE MIDI", true);
        } else {
            status(friendlyName(info) + "  /  PORT " + (inputNumber + 1), true);
        }
    }

    private void startBleScan() {
        if (!started || connected() || opening || bleScanning) return;
        if (!hasBlePermissions()) {
            status("ALLOW ANDROID NEARBY DEVICES FOR BLE MIDI", false);
            return;
        }
        if (bluetoothAdapter == null) {
            status("CONNECT ZOOM L6 WITH USB", false);
            return;
        }
        try {
            if (!bluetoothAdapter.isEnabled()) {
                status("BLUETOOTH OFF  /  CONNECT ZOOM L6 USB", false);
                return;
            }
            bleScanner = bluetoothAdapter.getBluetoothLeScanner();
            if (bleScanner == null) {
                status("BLE MIDI SCANNER UNAVAILABLE", false);
                return;
            }
            ScanFilter filter = new ScanFilter.Builder()
                    .setServiceUuid(new ParcelUuid(BLE_MIDI_SERVICE))
                    .build();
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build();
            bleScanning = true;
            status("SCANNING ZOOM USB + BLE MIDI", false);
            bleScanner.startScan(Collections.singletonList(filter), settings, bleCallback);
            mainHandler.removeCallbacks(bleScanTimeout);
            mainHandler.postDelayed(bleScanTimeout, BLE_SCAN_TIMEOUT_MS);
        } catch (SecurityException failure) {
            bleScanning = false;
            status("ALLOW ANDROID NEARBY DEVICES FOR BLE MIDI", false);
        }
    }

    private void stopBleScan() {
        mainHandler.removeCallbacks(bleScanTimeout);
        if (!bleScanning) return;
        bleScanning = false;
        if (bleScanner == null) return;
        try {
            bleScanner.stopScan(bleCallback);
        } catch (SecurityException ignored) {
        }
    }

    private boolean hasBlePermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                            == PackageManager.PERMISSION_GRANTED
                    && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                            == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private int mixerPort(MidiDeviceInfo info, int type) {
        int fallback = type == MidiDeviceInfo.PortInfo.TYPE_INPUT
                ? (info.getInputPortCount() > 1 ? 1 : 0)
                : (info.getOutputPortCount() > 1 ? 1 : 0);
        if (info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH) return 0;
        for (MidiDeviceInfo.PortInfo port : info.getPorts()) {
            String name = port.getName() == null ? "" : port.getName().toLowerCase(Locale.US);
            if (port.getType() == type && (name.contains("mixer") || name.contains("control"))) {
                return port.getPortNumber();
            }
        }
        return fallback;
    }

    private boolean isSupported(MidiDeviceInfo info) {
        return isL6(info) || info != null && info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH
                && info.getInputPortCount() > 0 && info.getOutputPortCount() > 0;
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
        return name.isEmpty() ? (info.getType() == MidiDeviceInfo.TYPE_BLUETOOTH
                ? "BLE MIDI" : "ZOOM L6") : name.toUpperCase(Locale.US);
    }

    private String bluetoothName(BluetoothDevice bluetoothDevice) {
        try {
            String name = bluetoothDevice.getName();
            return name == null || name.trim().isEmpty() ? "BLE MIDI" : name.toUpperCase(Locale.US);
        } catch (SecurityException ignored) {
            return "BLE MIDI";
        }
    }

    private static String property(Bundle properties, String key) {
        String value = properties == null ? null : properties.getString(key);
        return value == null ? "" : value;
    }

    private void close(String nextStatus) {
        stopBleScan();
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
