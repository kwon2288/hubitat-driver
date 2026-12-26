# LGTV with webOS — 인증서 차단 대응 패치 포크

LG webOS TV를 Hubitat에서 SSAP 웹소켓으로 제어하는
[dandanache/LGTV with webOS](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers)
드라이버의 패치 포크입니다. 최신 webOS 펌웨어가 페어링을 거부하는 문제만 고쳤고, 나머지는 원본 그대로입니다.

[English](README.en.md)

## 왜 포크했나

최신 webOS 펌웨어는 원본 드라이버의 페어링 요청에 이렇게 응답합니다.

```
403 Pairing rejected: blacklisted certificate detected
```

LG가 `com.lge.test` 서명 인증서(`test-signing-cert`)를 펌웨어 차원에서 차단했습니다. 이 인증서는
공식 LG 리모컨 앱의 것으로, 그동안 거의 모든 서드파티 webOS 구현이 그대로 복사해 쓰던 값입니다.
차단되면 **TV에 페어링 팝업 자체가 뜨지 않고**, 드라이버는 `client-key`를 영영 받지 못해 연결되지 않습니다.

## 무엇을 바꿨나

`register()`의 페어링 manifest에서 `signatures`와 `signed` 블록을 제거했습니다.

| | 원본 | 이 포크 |
|---|---|---|
| `appVersion`, `manifestVersion` | 있음 | 있음 |
| `permissions` (54개) | 있음 | 있음 |
| `signatures` (RSA-SHA256 서명) | 있음 | **제거** |
| `signed` (`appId: com.lge.test` 등) | 있음 | **제거** |

서명 없는 manifest도 페어링은 정상적으로 되고, `permissions` 배열에 나열된 권한은 **전부 그대로** 부여됩니다.

### 대가

`signed` 블록에만 들어 있던 권한은 사라집니다. 확인된 영향은 두 가지입니다.

**1. `READ_UPDATE_INFO` — 펌웨어 버전 조회**

`ssap://com.webos.service.update/getCurrentSWInformation`이 `401 insufficient permissions`로 거부됩니다.
원본은 이걸 `refresh()`에서 매번 호출하기 때문에, **새로고침할 때마다(=설정을 저장할 때마다) 로그에 401 에러가 찍혔습니다.**
이 포크는 해당 요청을 아예 보내지 않습니다. `fwVersion` 데이터값 하나만 채우던 호출이고,
같은 정보가 `config/getConfigs`에서 오는 `platformVersion`에 이미 들어 있어서 잃는 게 없습니다.

**2. `WRITE_SETTINGS` — 화질값 변경**

`setPicture()`로 백라이트·밝기·명암·색농도를 **변경**하면 `401 insufficient permissions`가 납니다.
`permissions` 배열에 `WRITE_SETTINGS`를 추가해도 소용없습니다 — 서명이 있어야 부여되는 권한입니다.
읽기는 정상이라 `pictureBacklight` 등 속성값은 그대로 올라옵니다.

**되는 것** — 그 외 전부: 전원, 볼륨, 음소거, 사운드 출력, 입력/앱 전환, 채널, 화면 On/Off,
스크린세이버, 화면 캡처, TTS, 토스트 알림, 리모컨 버튼.

> 화질 **모드**(`pictureMode`) 변경이 `WRITE_SETTINGS`에 걸리는지는 아직 확인하지 않았습니다.

## 검증 환경

LG OLED65C2SNC / webOS 11.2.0 (`deviceOSVersion` 4.1.0) — 2026-12-26

페어링, 전원 On·Off, 볼륨, 사운드 출력(`external_arc`), 입력 목록, 화질값 읽기까지 확인했습니다.

## 설치

**이 폴더는 HPM 패키지로 등록하지 않습니다.** 원본이 이미 HPM에 올라와 있어서 같은 이름으로 패키지를
만들면 충돌합니다. 수동 Import만 지원합니다.

1. **Drivers Code** → **New Driver** → 햄버거 메뉴 **Import** → 아래 URL → **Import** → **Save**

   ```
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/lg-webos-tv/drivers/lgtv-with-webos.groovy
   https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/lg-webos-tv/drivers/lgtv-remote.groovy
   ```

   두 개 다 넣으세요. `lgtv-remote.groovy`는 리모컨 버튼용 자식 드라이버로, 원본 그대로입니다.

2. **Devices** → **Add Device** → **Virtual** → Type `LGTV with webOS` → **Next**
   HPM은 드라이버 코드만 설치합니다. 디바이스는 직접 만들어야 합니다.
3. 디바이스 페이지에서 설정
   - `IP address` — TV의 IP
   - `Enable SSL` — **켜둡니다**. 2023년 1월 이후 펌웨어는 평문 `ws://:3000`을 받지 않습니다
   - `Simulate TV Remote` — 리모컨 버튼을 쓸 거면 켭니다 (자식 디바이스가 생성됩니다)
4. **Save Preferences** → TV 화면에 페어링 팝업이 뜨면 리모컨으로 수락
5. `Current States`에 `websocket: online`과 속성들이 채워지면 완료

### TV 쪽 설정

- **일반 → 네트워크 → 네트워크 IP 제어**를 켭니다. 꺼져 있으면 3001 포트가 닫혀 있어
  `Failed to connect to <IP>:3001`만 반복됩니다
- **일반 → 기기 → 외부 기기 → 모바일로 TV 켜기 → Wi-Fi로 켜기**를 켭니다.
  SSAP으로는 끄기만 되고, 켜기는 Wake-on-LAN 매직 패킷입니다
- OLED는 **일반 → 화면 보호 → 항상 준비 상태(Always Ready)**를 끄는 쪽을 권장합니다
- 공유기에서 TV MAC에 **DHCP 고정 할당**을 걸어두세요. IP가 바뀌면 똑같이 연결 실패로 보입니다

## 원본 업데이트와의 관계

원본을 HPM으로 설치한 상태에서 **HPM Update를 받으면 이 패치가 덮어써지고 403이 재발합니다.**
둘 중 하나로 가세요.

- **이 포크만 쓰기** — HPM → **Package Manager Settings** → **Unmatch**로 패키지 연결을 끊고,
  위 Import URL로만 관리합니다 (드라이버의 `importUrl`도 이 저장소를 가리키도록 바꿔뒀으므로
  Hubitat의 **Import** 버튼을 눌러도 패치본이 들어옵니다)
- **원본 유지** — HPM으로 업데이트할 때마다 위 URL로 다시 Import 합니다

네임스페이스는 원본과 같은 `dandanache`로 두었습니다. 바꾸면 기존 디바이스의 Type이 끊기고
자식 리모컨 디바이스 생성(`addChildDevice('dandanache', 'LGTV Remote', …)`)도 깨집니다.

## 문제 해결

| 증상 | 원인 |
|---|---|
| `403 Pairing rejected: blacklisted certificate detected` | 원본 코드가 아직 들어 있음. 위 URL로 다시 Import |
| `Failed to connect to <IP>:3001` | IP가 틀렸거나, TV의 네트워크 IP 제어가 꺼져 있거나, TV가 대기 상태. **ping은 되는데 이 오류가 나면 그 IP를 다른 기기가 쓰고 있는 것**입니다 |
| 페어링 팝업이 안 뜸 | 이전 거부 이력이 남은 경우. TV에서 **일반 → 기기 → 외부 기기 → 연결 기기 관리**로 등록 기기를 지우고 다시 시도 |
| `401 insufficient permissions` | 정상입니다. 위 "대가" 항목 참고 |

## 크레딧

- 원본 드라이버: [Dan Danache](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers)
  ([커뮤니티 스레드](https://community.hubitat.com/t/release-lgtv-with-webos/148892))
- 인증서 차단 우회 방식은 Hubitat 커뮤니티 스레드에서 같은 문제를 겪은 사용자들이 찾아낸 방법입니다

## 라이선스

[Unlicense](LICENSE.txt) — 퍼블릭 도메인. 원본과 동일합니다.
(저장소 기본값은 Apache 2.0이지만 이 폴더는 원본 라이선스를 따릅니다.)

## 변경 이력

- **2026-12-26** — 원본 v1.8.3 기준 포크. 페어링 manifest에서 `signatures`/`signed` 제거,
  `importUrl`을 이 저장소로 변경. `refresh()`에서 `getCurrentSWInformation` 호출 제거
  (`READ_UPDATE_INFO` 권한 상실로 매 새로고침마다 401 에러가 찍히던 문제)
