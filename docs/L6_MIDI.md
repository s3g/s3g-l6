# Zoom L6 MIDI contract

The L6 exposes three virtual USB MIDI ports. This app uses port 2, named
**L6 Mixer Control Port**. Android commonly reports the port by index rather
than its friendly name.

The same CC and Program Change messages can use a bidirectional BLE MIDI
adapter connected to the physical L6 MIDI IN/OUT jacks. For that transport,
**Mixer Control via MIDI** must be enabled, **MIDI Out Mode** must be **Out**,
and the L6 and app MIDI channels must match. Android Nearby-devices permission
is required for scanning and connecting. BLE connection does not push state.

## Factory CC map

| Control | Channels | CC numbers |
| --- | --- | --- |
| EQ high level | 1–6 | 1–6 |
| EQ mid frequency | 1–6 | 11–16 |
| EQ mid level | 1–6 | 21–26 |
| EQ low level | 1–6 | 33–38 |
| AUX 1 send | 1–6 | 43–48 |
| AUX 2 send | 1–6 | 53–58 |
| EFX send | 1–6 | 63–68 |
| Pan | 1–6 | 73–78 |
| Level | 1–6 | 83–88 |
| Mute | 1–3 | 93–95 |
| Mute | 4–6 | 102–104 |
| MONO ×2 | 3–4 | 109–110 |
| USB input | 5–6 | 113–114 |
| EFX type | global | 117 |
| Compressor | global | 119 |

## Stereo-pair AUX convention

The mixer page combines the factory AUX controls into three ganged pairs:

| Stereo pair | Left route | Right route |
| --- | --- | --- |
| CH 1/2 | CH 1 → AUX 1 (CC43) | CH 2 → AUX 2 (CC54) |
| CH 3/4 | CH 3 → AUX 1 (CC45) | CH 4 → AUX 2 (CC56) |
| CH 5/6 | CH 5 → AUX 1 (CC47) | CH 6 → AUX 2 (CC58) |

Moving a paired send also clears the opposite two routes for that pair. This
is an application routing convention over two mono buses, not an L6 stereo-bus
mode. Disable **Stereo AUX** on Sends / EQ to expose all twelve AUX 1 and AUX 2
parameters independently. Switching modes does not send MIDI or alter values.

Program Change 0, 1 and 2 recall hardware scenes A, B and C. The controller
uses ordinary 7-bit MIDI CC. SysEx and pitch bend are not part of the Mixer
Control port contract.

Mappings can be changed with the official Zoom L6 Editor. The initial app
assumes factory mappings and intentionally does not use the dedicated Editor
port or its proprietary state protocol.
