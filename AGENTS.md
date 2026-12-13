# Repository working rules

- The primary hardware target is the Samsung Galaxy Tab S 8.4 SM-T700 running
  LineageOS 21, connected as USB host to a separately powered Zoom LiveTrak L6.
- Preserve the package ID, factory MIDI map, scene/state compatibility, and the
  dependency-free command-line build unless an intentional migration is agreed.
- Do not send a full state automatically when MIDI connects. An unexpected
  state push can change a live mix; state synchronization must be explicit.
- Never describe AUX 1/2 linking as changing the L6 into a true stereo AUX bus.
  The app can gang and balance two mono buses but cannot alter mixer topology.
- Run `./scripts/test.sh` and `./scripts/build.sh` after control-engine, MIDI,
  persistence, or UI changes. An APK build is not hardware acceptance.
- Validate bidirectional CC, touch takeover, reconnect behavior, automation,
  LFO traffic, scene interpolation, and AUX/crossfader behavior on the actual
  L6 before publishing an APK.
- Do not install an APK, change L6 mappings/scenes, or alter tablet firmware
  without explicit authorization. Keep a recoverable copy of the previous APK.
