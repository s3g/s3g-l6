# Controller design

## State ownership

The model keeps a stable base value for every L6 parameter. Hardware CC,
ordinary touch, a tablet scene, crossfader or linked-AUX operation can update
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

Link mode uses one amount control for AUX 1 and AUX 2. Balance mode derives two
complementary send values. Both are controller conveniences over two mono L6
buses; they do not preserve a stereo channel's internal left/right signal.
