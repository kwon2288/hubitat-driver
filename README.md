# hubitat-driver

[English README](README.en.md)

Hubitat Elevation용 커스텀 드라이버 모음입니다. 프로젝트별로 폴더 하나씩 나눠서
관리하며, 각 프로젝트 폴더는 자체 README, 드라이버 코드, (필요한 경우) 부속
스크립트까지 포함해 독립적으로 구성됩니다.

## 드라이버

| 프로젝트 | 설명 |
|---|---|
| [`awair-omni-local/`](awair-omni-local/README.md) | Awair Omni 공기질 모니터의 로컬 API를 폴링해 온도, 습도, CO2, VOC, PM2.5, 조도, 소음, 그리고 로컬에서 계산한 EPA AQI를 가져옵니다. Awair R2도 지원합니다. |
| [`homey-bridge/`](homey-bridge/README.md) | Homey Pro 기기를 로컬 REST API(`/api/manager/devices/device/...`)로 Hubitat에 연동합니다. 순수 on/off 기기는 전용 드라이버(`homey-switch-driver`), 밝기/색상 조절 기기는 전용 드라이버(`homey-dimmer-driver`), 라디오·스피커류는 표준 MusicPlayer 캡퍼빌리티 기반 전용 드라이버(`homey-onair-radio-driver`), 나머지 센서/버튼/커튼류는 범용 드라이버(`homey-generic-device-driver`)로 매핑합니다. 업데이트 방식은 폴링 / 폴링+웹훅(Homey Flow 연동) / 웹훅만 중에서 선택할 수 있습니다. |
| [`lg-thinq/`](lg-thinq/README.md) | LG 공식 ThinQ Connect API(PAT 인증) 기반 통합. 세탁기·건조기·식기세척기 등 기본 지원 기기 외에 공기청정기, 에어컨(시스템형/벽걸이 전용), 스타일러, 제습기, 미니워시, 정수기(모니터링 전용) 드라이버를 추가·수정하여 포함합니다. [jonozzz/hubitat-thinqconnect](https://github.com/jonozzz/hubitat-thinqconnect) 프레임워크 기반. |
| [`lg-webos-tv/`](lg-webos-tv/README.md) | LG webOS TV를 SSAP 웹소켓으로 제어하는 [dandanache의 "LGTV with webOS"](https://codeberg.org/dan-danache/hubitat/src/branch/main/lgtv-drivers) 패치 포크입니다. 최신 webOS 펌웨어가 `403 Pairing rejected: blacklisted certificate detected`로 페어링을 거부하는 문제를 페어링 manifest에서 `signatures`/`signed` 블록을 제거해 해결했습니다. 원본이 HPM에 이미 올라와 있어 이 폴더는 패키지로 제공하지 않고 URL Import만 지원합니다. |
| [`lotto645/`](lotto645/README.md) | 동행복권 로또 6/45 당첨번호를 매주 토요일 추첨 직후 자동으로 가져옵니다. 개편된 동행복권 당첨결과 페이지가 사용하는 조회 엔드포인트를 호출하며(구 `common.do` API는 현재 리다이렉트로 막혀 동작하지 않습니다), 등록해 둔 내 번호와 대조해 1~5등/낙첨까지 판정합니다. |
| [`navien-mate/`](navien-mate/README.md) | 나비엔 스마트 숙면매트(단계형/1.0L, EME-500 등)를 실시간 상태 반영과 함께 연동합니다. 폴더가 방식별로 나뉩니다: `bridge-mode/`(Docker 브리지)와 `onhub-mode/`(App+드라이버만, Docker 불필요) — 둘 다 실기기로 검증됨. |
| [`replica-s-pillow/`](replica-s-pillow/README.md) | 삼성 SmartThings S-PILLOW(코골이 방지 베개)를 HubiThings Replica로 연동하는 경량 드라이버입니다 — 베개 켜기/끄기와 상태, 코골이 감지(및 감지 기능 켜기/끄기), 침실 온도·습도·CO2를 가져옵니다. |
| [`samsung-soundbar-local/`](samsung-soundbar-local/README.md) | 2024년 이후 삼성 Wi-Fi 사운드바를 TCP 1516의 로컬 JSON-RPC API로 로컬(LAN 전용) 제어합니다 — 전원, 볼륨, 음소거, 입력 소스, 사운드 모드, 서브우퍼. 프로토콜은 ZtF가 Home Assistant용으로 리버스 엔지니어링한 것을 네이티브 Hubitat 드라이버로 포팅했습니다. |
| [`solity-doorlock-cloud/`](solity-doorlock-cloud/README.md) | 스마트솔리티(SOLITY) 도어락을 SmartThings 없이 솔리티 클라우드 API로 직접 제어합니다 — 원격 열기/잠그기, 배터리, 그리고 클라우드 출입 로그 폴링(도어락을 깨우지 않음)으로 수초 내 열림 감지. 누가 어떤 방식(지문/카드/비밀번호/앱/실내 수동)으로 열었는지 속성과 `lock` 이벤트에 표시하고, 대시보드용 최근 출입 내역 표를 제공합니다. API 엔드포인트와 폴링 전략은 [tpgi2013-hue/Smart-Solity-Doorlock](https://github.com/tpgi2013-hue/Smart-Solity-Doorlock)(Home Assistant 통합)에서 포팅했습니다. |
| [`tuya-bed-presence/`](tuya-bed-presence/README.md) | Tuya TS0601 압력 스트랩형 침대 재실 센서(`_TZE200_seq9cm6u`, HOBEIAN ZG-210Z `_TZE200_ihizzpzn`)용 지그비 드라이버입니다. 눌림 여부를 `presence`(선택적으로 `motion`)로 보고하고 배터리·동작 상태를 함께 가져오며, 감도·샘플링 주기·재실/비재실 보고 지연을 기기 설정에서 바꿀 수 있습니다. Tuya DP 정의는 Zigbee2MQTT(zigbee-herdsman-converters)에서 포팅했습니다. |
| [`tuya-curtain-motor/`](tuya-curtain-motor/README.md) | Tuya TS0601 커튼 모터(Z2M `TS0601_cover_8` 계열, `_TZE204_r0jdjrvi` 등)용 지그비 드라이버입니다. 범용 `ZemiSmart Zigbee Blind` 드라이버와 달리 위치 보고가 끊기면 마지막 위치로 되돌리지 않고 모터에 실제 위치를 물어보며, 응답 없는 명령은 재전송합니다. DP2/DP3 위치 보고를 자동으로 판별하고, Configure를 눌러도 사용자 설정을 유지합니다. DP 정의는 Zigbee2MQTT(zigbee-herdsman-converters)에서 가져왔습니다. |
| [`varram-mealle/`](varram-mealle/README.md) | 바램(VARRAM) 밀리(Mealle) 자동 급식기를 Hubitat에서 제어합니다 — 수동 급여, 스케줄 슬롯 ON/OFF·시간·그램 전송, 오늘 급여·섭취량, 급여 실패/식기 비움 시각 확인. Kakao ID 또는 이메일로 로그인하면 User/Device/Pet ID를 자동으로 찾습니다. 앱 트래픽을 관찰한 비공식 구현입니다. |
| [`wan-failover-monitor/`](wan-failover-monitor/README.md) | 공인 IP 폴링으로 UniFi 5G/LTE WAN 페일오버를 감지하고, Cloudflare DDNS를 자동 갱신하며, 영향받은 Docker 컨테이너(Portainer 경유)/Proxmox LXC(Proxmox VE API 경유)를 재시작합니다 |
| [`withings/`](withings/README.md) | Withings 기기(Sleep Analyzer, 체중계, 혈압계 등)를 Hubitat에 연동하는 [lnjustin/hubitat-withings](https://github.com/lnjustin/hubitat-withings) v1.7.4의 수정본입니다. Hubitat 2.5.x에서 `metaClass` 접근 차단으로 `Withings User` 앱이 실행 직후 실패하던 문제를 고쳤습니다(BSD 3-Clause). |

드라이버는 계속 추가될 예정입니다 — 설치·설정에 관한 프로젝트별 상세 내용은 각
프로젝트 자체의 `README.md`를 참고하세요.

## HPM으로 설치

이 저장소는 [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/)(HPM)
공식 저장소 목록에 등록되어 있습니다. 따로 저장소를 추가할 필요 없이 HPM → **Install** →
**Search by Keywords**에서 패키지 이름으로 검색하거나, **Browse by Tags**에서 찾아 설치합니다.
패키지별 설치 방법은 각 프로젝트 README의 설치 항목을 참고하세요.

저장소 목록 파일: `https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/repository.json`
(예전에 custom repository로 추가했다면 **Package Manager Settings**에서 지워도 됩니다.)

이미 수동으로 설치한 드라이버는 **Package Manager Settings → Match Up**으로 연결하면
이후 업데이트를 받을 수 있습니다. `lg-thinq/`, `lg-webos-tv/`, `replica-s-pillow/`은 HPM 패키지로
제공하지 않으며, `withings/`는 원본과 이름이 겹쳐 목록에서 빼고 URL 설치만 지원합니다([README](withings/README.md) 참고). `navien-mate/`의 브리지 방식도 목록에서 빼고, 필요하면 **Install → From a URL**에 `https://raw.githubusercontent.com/kwon2288/hubitat-driver/main/navien-mate/bridge-mode/packageManifest.json`를 넣어 설치합니다.

## 저장소 구조

```
hubitat-driver/
├── README.md                  (이 파일, 한국어 기본)
├── README.en.md                English version
├── LICENSE                    (Apache 2.0, 저장소 전체에 적용)
├── repository.json            HPM 저장소 목록 (패키지별 packageManifest.json을 가리킴)
└── <project-name>/
    ├── README.md               프로젝트별 문서
    ├── README.en.md            (선택) 프로젝트별 영어 문서
    ├── packageManifest.json    (선택) HPM 패키지 매니페스트
    ├── drivers/                 해당 프로젝트의 .groovy 드라이버 파일
    │   └── *.groovy
    └── scripts/                 선택적 부속 스크립트 (Hubitat 외부용)
        └── *.sh
```

새 드라이버를 추가한다는 건 이 구조를 그대로 따르는 새 최상위 `<project-name>/`
폴더를 추가한다는 뜻입니다.

## 만든 사람

kwon2288 — 다른 공개 드라이버는 `Hubitat-AwAir`도 참고하세요.

## 라이선스

기본적으로 저장소 전체에 Apache License 2.0이 적용됩니다 — [LICENSE](LICENSE)
참고. 개별 프로젝트 폴더는 자체 `LICENSE` 파일로 다른 라이선스를 지정할 수
있습니다(예: `awair-omni-local/`은 CC0, `lg-webos-tv/`는 Unlicense 사용) — 그 경우 해당 폴더 내용에는
프로젝트 단위 라이선스가 우선합니다.
