# Tuya Zigbee Curtain Motor

[한국어](README.md)

A dedicated Hubitat Elevation driver for the Tuya TS0601 curtain / blind motors that Zigbee2MQTT groups as `TS0601_cover_8` (Zemismart ZM90E-DT250N/A400 and others). It was written to fix the problems the generic `ZemiSmart Zigbee Blind` driver has with this motor family.

When the motor stops sending position reports, the generic driver times out and falls back to the last known position, so a curtain that actually closed can still show as "open" in HomeKit. This driver asks the motor for its real position instead, and re-sends commands the motor did not answer.

## Supported devices

| Model | Manufacturer | Notes |
|---|---|---|
| TS0601 | `_TZE204_r0jdjrvi` | Zemismart ZM90E-DT250N/A400, Lilistore cover motor (in daily use) |
| TS0601 | `_TZE200_r0jdjrvi` | Same family |
| TS0601 | `_TZE200_g5xqosu7`, `_TZE204_g5xqosu7` | Same family (untested) |
| TS0601 | `_TZE200_9vpe3fl1` | Nova Digital CMR-1 roller blind (untested) |

## What is different from the generic driver

| Problem | `ZemiSmart Zigbee Blind` | This driver |
|---|---|---|
| Position reports stop | Falls back to the last known position after a timeout | Queries the motor (Tuya data query) and settles on its answer |
| A command never reaches the motor | Nothing happens | Re-sent if not answered within 4 s (2 retries by default), shown in `commandStatus` |
| DP2 reports | Treated as the target only (manual option) | Auto mode: skips only the first target echo, uses the rest as the current position |
| Several DPs in one frame | Reads the first DP only | Processes all of them; when DP3 is present, DP2 is the target |
| Target value reported right after a command | Taken as arrival at once | On a long move, a target value within 2 s is not arrival; a later report confirms it |
| Configure button | Resets every preference to its default | Fills in missing preferences only, keeps yours |
| Moved by remote or buttons | Partly reflected | The single report the motor sends on arrival is taken as the final state; the position is re-read after 20 s and 60 s in case the remote was pressed again without a report |
| Movement the motor never reports | Unknown | Periodic position check on the motor's ~3 min check-in (every 10 min by default) |

The DP map comes from `TS0601_cover_8` in Zigbee2MQTT (zigbee-herdsman-converters). In this family both DP2 and DP3 carry the current position, and the value is inverted (raw 0 = fully open).

## Files

```
tuya-curtain-motor/
├── README.md
├── README.en.md
└── drivers/
    └── tuya-curtain-motor.groovy
```

## Installation

1. Install the driver — [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/) (HPM) → **Install** → **Search by Keywords**, search for `Curtain` → select **Tuya Zigbee Curtain Motor** → **Next**. Later updates come through HPM's **Update**. If you already installed it by hand, link it with HPM → **Package Manager Settings** → **Match Up**.
   Without HPM, open **Drivers Code → New Driver**, then **Import** the URL below or paste `drivers/tuya-curtain-motor.groovy`, and save.
   ```
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/tuya-curtain-motor/drivers/tuya-curtain-motor.groovy
   ```
2. On the curtain's device page set **Type** to `Tuya Zigbee Curtain Motor` and click **Save Device**.
3. Click **Configure** once. Existing preferences are kept and the motor is asked for its state.
4. Open and close it and check that `position` and `windowShade` follow. If open/closed look swapped, change **Invert position**; if the motor turns the wrong way, change **Reverse motor direction**.

When switching from `ZemiSmart Zigbee Blind`, the `invertPosition` preference carries over because it has the same name. Even if you only change the Type without saving preferences, the driver initialises itself on the motor's first report (health check and debug-log auto-off).

## Preferences

The preference titles in the driver are in Korean.

| Preference | Default | Description |
|---|---|---|
| Invert position (위치 반전) | on | Inverts the 0–100 value the motor reports. Correct for this family. |
| Reverse motor direction (모터 회전 방향 반대) | off | Turn on if "open" closes the curtain (DP 5). Sent only when changed. |
| DP2 handling (DP2 처리 방식) | auto | auto / always current position / always target (old driver behaviour) |
| Position report wait (위치 보고 대기 시간) | 20 s | With no report for this long, the motor is asked for its position (5–120 s). |
| Command retries (명령 재전송 횟수) | 2 | How many times an unanswered command is re-sent (0–3) |
| Periodic position check (주기적 위치 확인) | 10 min | off / 5 / 10 / 30 min. Re-reads the position when the last report is older than this. |
| Description / debug logging | on / off | Debug logging turns itself off after 30 minutes. |

## Commands

| Command | Description |
|---|---|
| `open` / `close` / `on` / `off` | Fully open / close (control DP 1) |
| `setPosition` / `setLevel` | Go to 0–100. 99 and above / 1 and below are sent as open / close. |
| `stop` / `stopPositionChange` | Stop, then query where it stopped |
| `refresh` | Query the current state without moving the motor |
| `ping` | Measures the round trip into `rtt` (link check) |
| `setStrokeLimit` | Set or reset the upper / middle / lower stroke limit (DP 103–105, per Z2M, untested) |

## Attributes

| Attribute | Values |
|---|---|
| `windowShade` | open, closed, partially open, opening, closing |
| `position` / `level` | 0–100 (%) |
| `targetPosition` | Last target position |
| `commandStatus` | idle, sent, retrying, noResponse |
| `healthStatus` | online, offline (offline after 3 hours without any report) |
| `motorFault` | clear, fault |
| `rtt` | Ping round trip (ms, -1 on timeout) |
| `lastReport` | DP, value and time of the last position report |

## Notes

- If `commandStatus` often ends at `noResponse`, the Zigbee route to the motor is weak. Add a mains-powered Zigbee router nearby, or check `rtt` with `ping`.
- The mode command the old driver sends on Configure (DP 101, lift/tilt) does not exist in this family, so this driver does not send it.

## Credits

Newly written with reference to the protocol handling of the [ZemiSmart Zigbee Blind](https://github.com/HubitatCommunity/zemismart-zigbee-blind) driver (Amos Yuen, kkossev, iquix, ShinJjang; Apache License 2.0) and the DP definitions in [zigbee-herdsman-converters](https://github.com/Koenkk/zigbee-herdsman-converters). Licensed under the repository's Apache License 2.0.
