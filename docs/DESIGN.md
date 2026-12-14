# Controller design

## State ownership

The model keeps a stable base value for every L6 parameter. Hardware CC,
ordinary touch, a tablet scene, crossfader or stereo-AUX operation can update
that base. Automation supplies a time-varying base while it plays. LFOs are
applied afterward as modulation. Direct touch has final priority.

Incoming values equal to a value just transmitted by the app are treated as
echoes for a short window. This prevents LFO or automation output from being
mistaken for a new base value while preserving real hardware movement.

## Safe connection

Opening MIDI never sends all stored values. The user must choose **PUSH STATE**
or recall a tablet scene. This prevents an app launch from silently replacing
a live mix.

## Traffic

The engine ticks at display cadence but sends only changed 7-bit values. Scene
morphing, automation and LFO output are therefore bounded by value changes and
the approximately 60 Hz UI timer rather than flooding duplicate CC messages.

## AUX pairing

The mixer page presents three ganged stereo sends. For pairs 1/2, 3/4 and 5/6,
the odd-numbered channel feeds AUX 1 and the even-numbered channel feeds AUX 2.
Either channel's virtual send control writes the same amount to those two
destinations and clears the two crossed routes. This preserves left/right
routing across the two physical mono buses, but it does not turn them into a
single stereo bus inside the L6.

## Mixer and touch automation

The primary page gives level, automation, pan, mute, solo and channel-mode
controls the largest practical touch targets. A second channel page contains
four EQ bands, stereo-pair AUX and EFX send controls. Each level fader has ARM,
PLAY and CLEAR controls. Once armed, touching and releasing that fader records
a loop; all six effective fader values remain visible and animate at display
cadence during playback.

The Canvas surface tracks Android pointer IDs independently. Multiple faders
and continuous controls can therefore be moved at once, and separately armed
faders record independent simultaneous automation gestures. Changing pages or
receiving a cancelled gesture releases all outstanding parameter touches.

## Motion and LFO banks

The Motion page uses named banks for Level, Pan, EQ High, EQ Mid, EQ Low,
Mid Frequency, AUX and EFX. Channel banks expose six live, multi-touchable
faders. Stereo AUX exposes three pair faders for channels 1/2, 3/4 and 5/6;
each drives its odd channel to AUX 1 and even channel to AUX 2 with one shared
Motion automation or LFO target. Dual-mono mode replaces that bank with
separate six-fader AUX 1 and AUX 2 banks. Changing modes only changes the
controller layout and never emits or rewrites send values. Each fader has a paired
TOUCH/LFO mode switch plus its own ARM, PLAY and CLEAR controls. ARM selects
that item and switches it to TOUCH, so several lanes can be armed directly
before a simultaneous gesture without using a separate selected-target panel.

LFO editing has a separate page with eight directly selectable slots,
assignment from the current Motion selection, waveform, polarity, rate and
depth. OFFSET applies depth relative to the parameter's base value. FULL RANGE
maps the waveform directly to 0–127 and bypasses depth while selected.

TOUCH and LFO are exclusive output modes per parameter. Selecting TOUCH
suppresses enabled LFOs assigned to that item. Selecting LFO stops automation
playback and assigns the currently selected LFO slot. Recorded automation
points are retained while the item is in LFO mode and can resume after
switching back. Per-item mode choices are persisted in the version-1 state
document as an optional field, preserving older saved states.

## Virtual solo

The L6 factory MIDI map has no solo parameter. The app therefore implements a
multi-select solo layer over the six mute CCs. While one or more channels are
soloed, selected channels receive mute-off and all others receive mute-on. The
base mute values remain unchanged, so clearing the final solo restores them.
The app also clears the solo layer before disconnecting MIDI, preventing a
normal app exit from leaving the L6 in the temporary solo mask.

Buttons render a distinct held state immediately on touch-down and request the
Android virtual-key haptic effect. Stateful buttons retain a colored active
state after release: red for mute and yellow for solo.
