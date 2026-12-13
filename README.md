# s3g L6 Controller

A performance-oriented Android MIDI controller for the Zoom LiveTrak L6,
designed for the Samsung Galaxy Tab S 8.4 SM-T700 running LineageOS 21.

The app connects directly to the L6 as a USB host and opens the second virtual
MIDI port, **L6 Mixer Control Port**. It does not need a computer in the live
control path.

## Initial feature set

- Six bidirectional channel strips with touch takeover and incoming-CC feedback
- Level, pan, mute, four-band EQ controls, AUX 1/2 and internal EFX sends
- Linked AUX 1/2 control for treating the two mono buses as a paired workflow
- Assignable channel crossfader
- Per-target touch automation recording and loop playback
- Eight assignable LFO slots with sine, triangle, square and saw shapes
- Eight tablet scenes with adjustable interpolation time
- Direct recall of the L6 hardware scenes A, B and C
- Explicit state push; connecting never overwrites the mixer automatically

The AUX link gangs or balances two mono AUX buses. It does not modify the L6
audio topology or turn those buses into a true stereo internal bus.

## Hardware connection

1. Power the L6 from its dedicated right-side USB-C power port.
2. Put the SM-T700 in USB host mode with a Micro-USB OTG adapter.
3. Connect the adapter to the L6 top USB-C data port with a data-capable cable.
4. Start **s3g L6 Controller**. The status line should identify the L6 Mixer
   Control port.

The tablet cannot normally charge through its Micro-USB connector while it is
acting as USB host. Use a compatible powered OTG arrangement for long sessions.

## Build

Requirements: JDK 17, Android SDK Platform 34, and Build Tools 34.0.0.

```sh
./scripts/test.sh
./scripts/build.sh
```

The debug-signed APK is written to `build/s3g-l6-controller.apk`.

Installation is deliberately separate:

```sh
./scripts/install.sh
```

## MIDI scope

The initial build uses the L6 factory CC map and MIDI channel 1. See
[`docs/L6_MIDI.md`](docs/L6_MIDI.md). The L6 exposes 7-bit CC resolution, so
automation, LFOs, crossfades and scene interpolation are quantized to 0–127.

This project is not affiliated with or endorsed by Zoom Corporation. LiveTrak
is a trademark of its respective owner.

[BSD 3-Clause License](LICENSE)
