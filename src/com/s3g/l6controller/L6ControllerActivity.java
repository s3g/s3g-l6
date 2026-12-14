package com.s3g.l6controller;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

public final class L6ControllerActivity extends Activity
        implements L6MidiConnection.Listener, L6Engine.Output {
    private static final int REQUEST_BLE_MIDI_PERMISSIONS = 701;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private L6Engine engine;
    private L6MidiConnection midi;
    private L6ControllerSurface surface;
    private L6StateStore stateStore;
    private L6StateStore.Settings settings;
    private boolean running;
    private String midiStatus = "CONNECT ZOOM L6 USB OR BLE MIDI";
    private boolean midiConnected;
    private int hardwareScene = -1;

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            engine.tick(System.nanoTime());
            if (surface != null) surface.postInvalidateOnAnimation();
            mainHandler.postDelayed(this, 16);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        enterImmersiveMode();

        engine = new L6Engine(this);
        stateStore = new L6StateStore(this);
        settings = stateStore.load(engine, System.nanoTime());
        midi = new L6MidiConnection(this, mainHandler, this);
        surface = new L6ControllerSurface(this, engine);
        setContentView(surface);
        requestBleMidiPermissions();
    }

    @Override
    protected void onStart() {
        super.onStart();
        running = true;
        midi.start();
        mainHandler.removeCallbacks(frame);
        mainHandler.post(frame);
    }

    @Override
    protected void onStop() {
        running = false;
        mainHandler.removeCallbacks(frame);
        engine.clearSolo(System.nanoTime());
        stateStore.save(engine, settings);
        midi.stop();
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersiveMode();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLE_MIDI_PERMISSIONS && midi != null) {
            midi.rescan();
        }
    }

    @Override
    public void sendParameter(int parameter, int value) {
        if (midi != null && settings != null) {
            midi.sendController(settings.midiChannel, L6Parameters.FACTORY_CC[parameter], value);
        }
    }

    @Override
    public void stateChanged() {
        if (surface != null) surface.postInvalidateOnAnimation();
    }

    @Override
    public void midiStatus(String status, boolean connected) {
        midiStatus = status;
        midiConnected = connected;
        if (surface != null) surface.postInvalidateOnAnimation();
    }

    @Override
    public void midiControlChange(int channel, int controller, int value) {
        if (settings != null && channel == settings.midiChannel) {
            engine.receiveController(controller, value, System.nanoTime());
        }
    }

    @Override
    public void midiProgramChange(int channel, int program) {
        if (settings != null && channel == settings.midiChannel && program >= 0 && program <= 2) {
            hardwareScene = program;
            if (surface != null) surface.postInvalidateOnAnimation();
        }
    }

    L6StateStore.Settings settings() {
        return settings;
    }

    String midiStatus() {
        return midiStatus;
    }

    boolean midiConnected() {
        return midiConnected;
    }

    int hardwareScene() {
        return hardwareScene;
    }

    void setMidiChannel(int channel) {
        settings.midiChannel = Math.max(0, Math.min(15, channel));
        stateStore.save(engine, settings);
        stateChanged();
    }

    void setMorphMs(long duration) {
        settings.morphMs = Math.max(0, Math.min(30_000, duration));
        stateChanged();
    }

    void sendHardwareScene(int scene) {
        if (scene < 0 || scene > 2) return;
        midi.sendProgram(settings.midiChannel, scene);
        hardwareScene = scene;
        stateChanged();
    }

    void rescanMidi() {
        requestBleMidiPermissions();
        midi.rescan();
    }

    void saveNow() {
        stateStore.save(engine, settings);
    }

    void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void requestBleMidiPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT
                }, REQUEST_BLE_MIDI_PERMISSIONS);
            }
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION},
                    REQUEST_BLE_MIDI_PERMISSIONS);
        }
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
