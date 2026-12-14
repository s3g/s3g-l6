# s3g L6 Controller

A performance-oriented Android MIDI controller for the Zoom LiveTrak L6,
designed for the SM-T700 running Android 14.

The app can connect directly to the L6 as a USB host and open the second virtual
MIDI port, **L6 Mixer Control Port**, or use a bidirectional standard BLE MIDI
adapter connected to the L6 MIDI IN/OUT jacks. It does not need a computer in
the live control path.

**[User manual](https://s3g.github.io/s3g-l6/)** ·
**[Download the latest release](https://github.com/s3g/s3g-l6/releases/latest)** ·
**[MIDI map](docs/L6_MIDI.md)**

## Features

- Six bidirectional mixer channel strips with touch takeover and
  incoming-CC feedback
- Large level, automation, pan, mute and virtual-solo controls on the first
  mixer page
- Four-band EQ, switchable stereo-pair or dual-mono AUX, and internal EFX sends
  on a second channel page
- Ganged stereo-pair sends when enabled: CH 1/3/5 feed AUX 1 while
  CH 2/4/6 feed AUX 2
- Assignable channel crossfader
- Level touch automation arm, playback and clear controls directly beside all
  six animated faders, plus per-target automation on the Motion page
- Independent Android multi-touch tracking for moving and recording multiple
  faders at the same time
- Multi-select virtual solo using the six L6 mute controls; clearing the last
  solo restores the underlying mute state
- Eight assignable LFO slots with sine, triangle, square and saw shapes
- Banked Motion controls for Level, Pan, four EQ controls, AUX and EFX.
  Stereo AUX shows three linked pairs; dual-mono mode exposes separate six-fader
  AUX 1 and AUX 2 banks
- Direct ARM, PLAY and CLEAR controls on every Motion fader for uncomplicated
  multi-channel gesture recording
- A saved TOUCH/LFO mode switch for every bank item; switching modes preserves
  recorded automation while making automation and LFO playback mutually exclusive
- A separate eight-slot LFO setup page with offset modulation or direct
  full-range 0–127 waveform output
- Eight tablet scenes with adjustable interpolation time
- Direct recall of the L6 hardware scenes A, B and C
- Switchable Blue, Light Gray and High Contrast Color display skins. The light
  skin uses grayscale surfaces; High Contrast uses a black base, white labels
  and bright cyan structure. All retain red mute/record, amber solo/warning and
  green connection states
- Explicit state push; connecting never overwrites the mixer automatically

Each stereo-pair send gangs two MIDI parameters: the left channel to AUX 1 and
the right channel to AUX 2. Moving either displayed send control updates both
and clears the crossed routes. The L6 still has two mono AUX buses; the app does
not change its internal audio topology. Disable **Stereo AUX** on Sends / EQ to
control both mono buses independently. Switching modes does not transmit or
rewrite send values.

Buttons provide an immediate high-contrast pressed state and request Android's
virtual-key haptic feedback. Active mutes are red and active solos are amber.
Select a display skin on Setup; the preference is saved locally and
changing it sends no MIDI.

## Install

Download the APK from the
[latest GitHub release](https://github.com/s3g/s3g-l6/releases/latest) and
install it on the tablet. The app is designed for landscape use on the SM-T700
running Android 14. See the
[illustrated setup guide](https://s3g.github.io/s3g-l6/midi.html) for USB host,
BLE MIDI and troubleshooting instructions.

## USB connection

1. Power the L6 from its dedicated right-side USB-C power port.
2. Put the SM-T700 in USB host mode with a Micro-USB OTG adapter.
3. Connect the adapter to the L6 top USB-C data port with a data-capable cable.
4. Start **s3g L6 Controller**. The status line should identify the L6 Mixer
   Control port.

The tablet cannot normally charge through its Micro-USB connector while it is
acting as USB host. Use a compatible powered OTG arrangement for long sessions.

## BLE MIDI connection

1. Connect a bidirectional BLE MIDI adapter to both L6 MIDI IN and MIDI OUT.
2. In Zoom L6 Editor, enable **Mixer Control via MIDI**, set **MIDI Out Mode**
   to **Out**, and match the app's MIDI channel.
3. Power the adapter if the L6 MIDI OUT does not provide power.
4. Start the app, allow Android **Nearby devices** access, open **Setup**, and
   press **RESCAN USB / BLE**. The app scans only for the standard BLE MIDI
   service and opens its input and output ports.

The tablet USB connector remains available for its normal charger while BLE
MIDI is in use. Connecting still never pushes the saved tablet state to the L6.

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

## User manual

The complete illustrated manual is published at
**[s3g.github.io/s3g-l6](https://s3g.github.io/s3g-l6/)**. Its source is kept
in [`docs/`](docs/); the clean interface diagrams are reproducibly generated by
[`scripts/generate-manual-diagrams.mjs`](scripts/generate-manual-diagrams.mjs).

## MIDI scope

The app uses the L6 factory CC map and MIDI channel 1. See
[`docs/L6_MIDI.md`](docs/L6_MIDI.md). The L6 exposes 7-bit CC resolution, so
automation, LFOs, crossfades and scene interpolation are quantized to 0–127.

This project is not affiliated with or endorsed by Zoom Corporation. LiveTrak
is a trademark of its respective owner.

[BSD 3-Clause License](LICENSE)
