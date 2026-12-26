# Wi-Fi ADB 자동켜기 (jayvis-wifi-connecter)

단말이 재부팅되면 **무선 디버깅이 꺼져** 있어서, PC에서 Wi-Fi ADB로 다시 붙으려면 USB를 꽂아야 했다.
이 앱을 설치해 두면 **부팅이나 Wi-Fi 연결 때마다 무선 디버깅을 자동으로 켠다.** 그러면 PC의
`adb-wifi-connect` 스킬이 USB 없이 바로 연결한다. (전제: PC와 단말이 같은 AP에 연결되어 있음)

## 동작 원리

```
단말 부팅 ─▶ BootReceiver ─▶ Wi-Fi 네트워크 콜백 등록(PendingIntent) + 15분 주기 감시 Job
Wi-Fi 연결 ─▶ NetworkReceiver ─(3초 후)─▶ Settings.Global.adb_wifi_enabled = 1
                                         └▶ adbd 가 TLS 포트(랜덤) 오픈 + mDNS(_adb-tls-connect._tcp) 광고
PC ─▶ adb-wifi-connect 스킬 ─▶ mDNS 로 IP:port 탐색 ─▶ adb connect
```

- 일반 앱은 무선 디버깅을 켤 수 없다. 그래서 **최초 1회 USB로 `WRITE_SECURE_SETTINGS` 권한을 부여**한다.
  이 권한은 앱을 삭제하기 전까지 유지된다.
- Wi-Fi가 연결되지 않은 상태에서 켜면 시스템이 곧바로 다시 끄기 때문에, Wi-Fi 연결 콜백을 받은 뒤에 켠다.
- 처음에는 JobScheduler만 쓰려고 했지만 앱 대기 버킷(NEVER/RARE)에 따라 실행이 수 시간 밀릴 수 있었다.
  그래서 주 경로는 브로드캐스트 리시버에서 직접 처리하고, Job은 보조 감시 용도로만 쓴다.
- 옵션 "ADB 인증 자동 만료(7일) 끄기"(기본 ON): 7일 동안 연결하지 않으면 페어링 인증이 만료되는데,
  이 옵션은 그 만료를 끈다(`adb_allowed_connection_time=0`).

## 설치 (단말당 1회, USB 연결 상태)

```powershell
.\scripts\install.ps1 -Build        # 빌드 + 설치 + 권한 부여 + 앱 실행 + 무선 디버깅 ON
```

1. 처음 쓰는 AP라면 폰에 "이 네트워크에서 무선 디버깅을 허용하시겠습니까?" 창이 뜬다. **항상 허용**을 체크한다.
   신뢰 여부는 AP의 BSSID 단위로 저장되므로, 메시 AP처럼 BSSID가 여러 개면 AP마다 한 번씩 허용해야 한다.
2. 이 PC와 아직 페어링하지 않았다면 `adb_wifi_connect.ps1 -Pair`로 1회 페어링한다.

그다음부터는 단말을 껐다 켜도 `adb_wifi_connect.ps1`(스킬)만 실행하면 연결된다.

## 수동 트리거 / 테스트 (adb shell)

| 명령 | 동작 |
|---|---|
| `adb shell am broadcast -a com.jayvis.wificonnecter.ENABLE -p com.jayvis.wificonnecter` | 즉시 켜기 |
| `adb shell am broadcast -a com.jayvis.wificonnecter.SIMULATE_BOOT -p com.jayvis.wificonnecter` | 부팅과 같은 경로로 처리 (`BOOT_COMPLETED`는 셸에서 보낼 수 없음) |

이 리시버는 `android.permission.DUMP` 권한으로 보호된다. 그래서 shell이나 system만 호출할 수 있고 다른 앱은 호출하지 못한다.

## PC가 VPN에 연결된 경우 (Fortinet 등)

VPN 어댑터의 인터페이스 메트릭이 Wi-Fi보다 낮으면 멀티캐스트 라우트(224.0.0.0/4)가 VPN 쪽으로 잡힌다.
이때 `adb mdns services`는 아무것도 찾지 못한다. 스킬 스크립트(`adb_wifi_connect.ps1`)는 이 경우
`mdns_direct.ps1`로 **로컬 인터페이스마다 직접 mDNS 질의**(legacy unicast)를 보내서 찾는다.
같은 스크립트가 `scripts/mdns_direct.ps1`에도 들어 있다.

## 검증 결과 (2026-10-04, Galaxy S22 / Android 16, PC는 Fortinet VPN 연결 상태)

| 단계 | 결과 |
|---|---|
| 무선 디버깅 OFF, 앱 미실행 상태에서 부팅 시뮬레이션 | 약 3초 뒤 `adb_wifi_enabled=1`, adbd `TlsServer running on port 41395` |
| 신뢰된 AP | 확인 대화상자 없이 바로 켜짐 |
| `adb mdns services` (VPN 연결 상태) | 0건 (VPN이 멀티캐스트 라우트를 가져감) |
| 스킬 스크립트 (직접 mDNS fallback) | `192.168.x.x:38241` 발견 → `connected` → `device` |

## 크래시 수집 (선택)

`app/libs/` 에 SDK 파일이 있고 `local.properties` 에 `crashUrl`, `crashKey` 가 있을 때만 켜진다. 셋 다 저장소에 없으므로,
이 저장소를 그대로 빌드한 앱은 아무것도 보내지 않는다.

## 제약

- Android 11(API 30) 이상에서만 동작한다(무선 디버깅 기능 자체가 11부터 있음).
- 설치한 뒤 **앱을 한 번은 실행**해야 부팅 브로드캐스트를 받는다. `install.ps1`이 이 실행까지 해 준다.
- 사용자가 무선 디버깅을 직접 꺼도, 자동 켜기가 ON이면 다음 Wi-Fi 연결 때나 주기 감시(15분) 때 다시 켜진다.
  계속 꺼 두려면 앱에서 자동 켜기 스위치를 끈다.
