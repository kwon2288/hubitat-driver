# Tuya 지그비 커튼 모터

[English](README.en.md)

Zigbee2MQTT에서 `TS0601_cover_8`로 분류되는 Tuya TS0601 커튼/블라인드 모터(Zemismart ZM90E-DT250N/A400 등)를 Hubitat Elevation에서 쓰기 위한 전용 드라이버입니다. 범용 드라이버인 `ZemiSmart Zigbee Blind`를 이 모터 계열에 쓰다가 겪은 문제를 고치려고 만들었습니다.

범용 드라이버는 모터가 위치를 보고하지 않으면 시간 초과 뒤 마지막으로 알던 위치로 상태를 되돌립니다. 그래서 커튼은 실제로 닫혔는데 홈킷에는 "열림"으로 보이는 일이 생깁니다. 이 드라이버는 그때 모터에 실제 위치를 물어보고, 명령에 응답이 없으면 다시 보냅니다.

## 지원 기기

| 모델 | 제조사 코드 | 비고 |
|---|---|---|
| TS0601 | `_TZE204_r0jdjrvi` | Zemismart ZM90E-DT250N/A400, Lilistore 커튼 모터 (실사용 기기) |
| TS0601 | `_TZE200_r0jdjrvi` | 같은 계열 |
| TS0601 | `_TZE200_g5xqosu7`, `_TZE204_g5xqosu7` | 같은 계열 (미검증) |
| TS0601 | `_TZE200_9vpe3fl1` | Nova Digital CMR-1 롤러 블라인드 (미검증) |

## 기존 드라이버와 다른 점

| 문제 | 기존 `ZemiSmart Zigbee Blind` | 이 드라이버 |
|---|---|---|
| 위치 보고가 끊김 | 시간 초과 후 마지막 위치로 되돌림 | 모터에 실제 위치를 질의(Tuya data query)한 뒤 그 값으로 확정 |
| 명령이 모터에 안 닿음 | 그대로 끝 | 4초 안에 응답이 없으면 재전송 (기본 2회), `commandStatus`로 표시 |
| DP2 보고 | 목표값으로만 보고 버림 (옵션을 수동으로 맞춰야 함) | 자동 모드: 첫 목표값 에코만 건너뛰고 나머지는 현재 위치로 반영 |
| 한 프레임에 DP 여러 개 | 첫 번째 DP만 읽음 | 전부 처리. DP3가 같이 오면 DP2는 목표값으로 취급 |
| 명령 직후 바로 오는 목표값 보고 | 즉시 도착으로 처리 | 큰 이동인데 2초 안에 목표값이 오면 도착으로 보지 않고 나중 보고로 확정 |
| Configure 버튼 | 모든 설정을 기본값으로 초기화 | 비어 있는 설정만 채우고 사용자 설정은 유지 |
| 리모컨·버튼으로 움직임 | 반영이 불완전함 | 모터가 도착 때 한 번 보내는 위치를 최종 상태로 바로 반영하고, 20초·60초 뒤 위치를 다시 확인 (보고 없이 리모컨을 한 번 더 누른 경우 대비) |
| 모터가 아예 보고하지 않은 움직임 | 알 수 없음 | 모터가 약 3분마다 보내는 신호에 맞춰 주기적으로 위치 확인 (기본 10분) |

DP 정의는 Zigbee2MQTT(zigbee-herdsman-converters)의 `TS0601_cover_8`에서 가져왔습니다. 이 계열은 DP2와 DP3를 모두 현재 위치로 쓰고 값이 반전되어 있습니다(raw 0 = 완전히 열림).

## 파일 구성

```
tuya-curtain-motor/
├── README.md
├── README.en.md
└── drivers/
    └── tuya-curtain-motor.groovy
```

## 설치

1. 드라이버 설치 — [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/)(HPM) → **Install** → **Search by Keywords**에서 `Curtain` 검색 → **Tuya Zigbee Curtain Motor** 선택 → **Next**. 이후 업데이트도 HPM의 **Update**로 받습니다. 이미 수동으로 설치했다면 HPM → **Package Manager Settings** → **Match Up**으로 연결하세요.
   HPM을 쓰지 않으면 **Drivers Code → New Driver**를 열고, **Import**에 아래 주소를 넣거나 `drivers/tuya-curtain-motor.groovy` 내용을 붙여넣은 뒤 저장합니다.
   ```
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/tuya-curtain-motor/drivers/tuya-curtain-motor.groovy
   ```
2. 커튼 기기 페이지에서 **Type**을 `Tuya Zigbee Curtain Motor`로 바꾸고 **Save Device**를 누릅니다.
3. **Configure**를 한 번 누릅니다. 기존 설정은 유지되고, 모터에 현재 상태를 물어봅니다.
4. 열기/닫기를 해 보고 `position`과 `windowShade`가 맞게 바뀌는지 확인합니다. 열림/닫힘이 반대로 보이면 **위치 반전**을, 모터가 반대로 돌면 **모터 회전 방향 반대**를 바꿉니다.

기존 `ZemiSmart Zigbee Blind`에서 바꾸면 `invertPosition` 설정은 이름이 같아서 그대로 이어집니다. Type만 바꾸고 저장하지 않아도 모터의 첫 보고 때 드라이버가 스스로 초기화합니다(상태 점검·디버그 로그 자동 꺼짐 예약).

## 설정

| 항목 | 기본값 | 설명 |
|---|---|---|
| 위치 반전 | 켬 | 모터가 보고하는 0~100 값을 뒤집습니다. 이 계열은 켜는 게 맞습니다. |
| 모터 회전 방향 반대 | 끔 | 열기를 눌렀는데 닫히면 켭니다 (DP 5). 바꾼 경우에만 모터에 전송합니다. |
| DP2 처리 방식 | 자동 | 자동 / 항상 현재 위치 / 항상 목표값(기존 드라이버 방식) |
| 위치 보고 대기 시간 | 20초 | 이 시간 동안 보고가 없으면 모터에 실제 위치를 묻습니다 (5~120초). |
| 명령 재전송 횟수 | 2 | 응답이 없을 때 다시 보내는 횟수 (0~3) |
| 주기적 위치 확인 | 10분 | 끔 / 5분 / 10분 / 30분. 마지막 위치 보고가 이보다 오래되면 위치를 다시 읽습니다. |
| 설명 로그 / 디버그 로그 | 켬 / 끔 | 디버그 로그는 30분 뒤 자동으로 꺼집니다. |

## 명령

| 명령 | 설명 |
|---|---|
| `open` / `close` / `on` / `off` | 완전히 열기/닫기 (모터 제어 DP 1 사용) |
| `setPosition` / `setLevel` | 위치 지정 (0~100). 99 이상, 1 이하는 열기/닫기로 보냅니다. |
| `stop` / `stopPositionChange` | 정지 후 멈춘 위치를 질의 |
| `refresh` | 모터를 움직이지 않고 현재 상태를 질의 |
| `ping` | 응답 시간을 재서 `rtt`에 기록 (통신 상태 점검용) |
| `setStrokeLimit` | 상단/중간/하단 행정 한계 설정·해제 (DP 103~105, Z2M 정의 기준·미검증) |

## 속성

| 속성 | 값 |
|---|---|
| `windowShade` | open, closed, partially open, opening, closing |
| `position` / `level` | 0~100 (%) |
| `targetPosition` | 마지막 목표 위치 |
| `commandStatus` | idle, sent, retrying, noResponse |
| `healthStatus` | online, offline (3시간 동안 아무 보고가 없으면 offline) |
| `motorFault` | clear, fault |
| `rtt` | ping 응답 시간 (ms, 시간 초과는 -1) |
| `lastReport` | 마지막 위치 보고의 DP·값·시각 |

## 참고

- `commandStatus`가 `noResponse`로 자주 바뀌면 모터까지의 지그비 경로가 약한 것입니다. 근처에 전원형 지그비 라우터를 두거나 `ping`의 `rtt`를 확인해 보세요.
- 기존 드라이버가 Configure 때 보내던 모드 명령(DP 101, lift/tilt)은 이 계열에 없는 DP라 보내지 않습니다.

## 출처

[ZemiSmart Zigbee Blind](https://github.com/HubitatCommunity/zemismart-zigbee-blind) 드라이버(Amos Yuen, kkossev, iquix, ShinJjang, Apache License 2.0)의 프로토콜 처리와 [zigbee-herdsman-converters](https://github.com/Koenkk/zigbee-herdsman-converters)의 DP 정의를 참고해 새로 작성했습니다. 라이선스는 저장소 루트의 Apache License 2.0을 따릅니다.
