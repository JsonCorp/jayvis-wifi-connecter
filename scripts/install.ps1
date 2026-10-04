<#
  Wi-Fi ADB 자동켜기 앱 설치 (USB 연결 상태에서 단말당 최초 1회)
  ------------------------------------------------------------------
  1) APK 설치  2) WRITE_SECURE_SETTINGS 권한 부여  3) 앱 1회 실행(부팅 브로드캐스트 수신 활성화)
  4) 지금 바로 무선 디버깅 켜기

  사용:  .\scripts\install.ps1                  (연결된 단말 1대)
         .\scripts\install.ps1 -Serial <시리얼>  (여러 대 연결 시)
         .\scripts\install.ps1 -Build           (gradle 빌드 후 설치)

  이후에는 무선 디버깅 '페어링'만 1회 해두면(adb_wifi_connect.ps1 -Pair),
  단말을 재부팅해도 USB 없이 adb-wifi-connect 스킬로 바로 연결된다.
#>
param(
    [string]$Serial,
    [switch]$Build
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$pkg = 'com.jayvis.wificonnecter'
$apk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'

if ($Build) {
    if (-not $env:JAVA_HOME) {
        $jbr = 'C:\Program Files\Android\Android Studio\jbr'
        if (Test-Path $jbr) { $env:JAVA_HOME = $jbr }
    }
    & (Join-Path $root 'gradlew.bat') -p $root assembleRelease
    if ($LASTEXITCODE -ne 0) { throw "빌드 실패" }
}
if (-not (Test-Path $apk)) { throw "APK 없음: $apk  (-Build 옵션으로 빌드하세요)" }

if (-not $Serial) {
    # 권한 부여는 USB 로 하는 게 전제 → 'IP:port' 형태가 아닌 USB 단말을 자동 선택
    $usb = @(& adb devices | Select-String '^(\S+)\s+device$' | ForEach-Object { $_.Matches[0].Groups[1].Value } |
        Where-Object { $_ -notmatch ':' -and $_ -notmatch '_adb-tls' })
    if ($usb.Count -eq 0) { throw "USB 로 연결된 단말이 없습니다." }
    if ($usb.Count -gt 1) { throw "USB 단말이 여러 대입니다. -Serial 로 지정하세요: $($usb -join ', ')" }
    $Serial = $usb[0]
}
$adbArgs = @('-s', $Serial)
Write-Host "대상 단말: $Serial"

Write-Host "[1/4] 설치: $apk"
& adb @adbArgs install -r $apk
if ($LASTEXITCODE -ne 0) { throw "설치 실패" }

Write-Host "[2/4] 권한 부여: WRITE_SECURE_SETTINGS"
& adb @adbArgs shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS
if ($LASTEXITCODE -ne 0) { throw "권한 부여 실패" }

Write-Host "[3/4] 앱 1회 실행 (설치 직후 stopped 상태에서는 BOOT_COMPLETED 를 받지 못함)"
& adb @adbArgs shell am start -n "$pkg/.MainActivity" | Out-Null

Write-Host "[4/4] 무선 디버깅 켜기"
& adb @adbArgs shell am broadcast -a "$pkg.ENABLE" -p $pkg | Select-Object -Last 1

Write-Host ""
Write-Host "완료. 처음 쓰는 AP 라면 폰에 '이 네트워크에서 무선 디버깅 허용?' 창이 뜹니다 → '항상 허용' 체크 후 허용."
Write-Host "아직 이 PC와 페어링하지 않았다면: adb_wifi_connect.ps1 -Pair"
