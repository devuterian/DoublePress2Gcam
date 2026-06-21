<div align="center">

# 📷 GCam Power Tap

### 전원 버튼 두 번으로 OnePlus 기본 카메라 대신 GCam을 여는 LSPosed 모듈

**한국어** | [English](README.en.md) | [日本語](README.ja.md)

</div>

GCam Power Tap은 OnePlus / OxygenOS 계열에서 전원 버튼을 두 번 눌렀을 때 `com.oplus.camera` 대신 설치된 GCam을 열어주는 Xposed / LSPosed 모듈입니다.

훅은 `system`, `android`, `com.android.systemui` 쪽에만 걸립니다. GCam 앱 자체는 scope에 넣지 않는 쪽을 기본으로 잡았어요. 넣으면 오히려 카메라 실행이 꼬일 수 있습니다.

## 기능

- 전원 버튼 두 번 누르기 카메라 실행을 OnePlus 기본 카메라에서 GCam으로 바꿉니다.
- 잠금화면에서는 secure camera Activity를 우선 사용합니다.
- 잠금 해제 상태에서는 일반 camera Activity를 우선 사용합니다.
- 앱 화면에서 설치된 GCam 후보를 스캔하고 직접 선택할 수 있습니다.
- 선택값이 없거나 선택한 앱이 사라지면 자동 감지로 돌아갑니다.
- 잠금/해제 상태별 GCam 탐지 결과를 10분 동안 캐시합니다.
- 잠금화면에서 GCam 화면 표시가 막히는 경우를 줄이려고 `showWhenLocked` 판정을 보정합니다.
- 비상정지 파일이 있으면 훅이 아무것도 바꾸지 않습니다.

## 호환

- 루팅된 Android 기기
- LSPosed 또는 호환 Xposed 환경
- Android 10 이상: `minSdk = 29`
- OxygenOS 16 / Android 16 OnePlus 기기에서 작업하며 맞춘 모듈

기본 카메라 대상은 `com.oplus.camera`입니다. 다른 제조사 기본 카메라는 이 README에서 지원한다고 말하지 않겠습니다. 코드도 그쪽 기준으로 짜여 있습니다.

## GCam 선택

앱을 열면 설치된 GCam 후보를 보여줍니다.

1. `GCam Power Tap` 앱을 엽니다.
2. 목록에서 사용할 GCam을 고릅니다.
3. `Save choice`를 누릅니다.
4. 자동 감지로 되돌리고 싶으면 `Use auto-detect`를 누릅니다.

자동 감지는 먼저 알려진 GCam 패키지 목록을 확인하고, 그다음 설치된 camera intent handler 중 패키지명이나 앱 이름이 GCam 계열로 보이는 항목을 찾습니다.

## LSPosed Scope

scope에는 아래 항목만 넣는 것을 권장합니다.

- `system`
- `android`
- `com.android.systemui`

GCam 패키지는 기본적으로 넣지 마세요. 이 모듈은 GCam을 훅하는 모듈이 아니라, 시스템의 카메라 실행 Intent를 GCam 쪽으로 바꾸는 모듈입니다.

## 설치

1. 릴리스 APK를 설치합니다.
2. LSPosed에서 `GCam Power Tap` 모듈을 켭니다.
3. scope를 위 항목으로 맞춥니다.
4. 기기를 재부팅합니다.
5. 앱을 열고 사용할 GCam을 선택합니다.
6. 전원 버튼을 빠르게 두 번 눌러 확인합니다.

ADB로 설치할 때는 이렇게 하면 됩니다.

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

## 빌드

필요한 것은 Android Gradle Plugin, JDK 17, Android SDK입니다. 이 저장소는 Java 코드 기반 Android 앱입니다.

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

릴리스 APK는 여기로 나옵니다.

```text
app/build/outputs/apk/release/app-release.apk
```

단일 dex인지 확인하려면 아래 스크립트를 씁니다.

```sh
bash scripts/verify-dex.sh app/build/outputs/apk/release/app-release.apk
```

## 진단

기기 상태와 camera handler를 한 번에 보려면:

```sh
bash scripts/diagnose.sh
```

특정 기기를 지정하려면 첫 번째 인자로 ADB serial을 넣습니다.

```sh
bash scripts/diagnose.sh <ADB_SERIAL>
```

전원 버튼 두 번 누르기 로그를 잡으려면:

```sh
bash scripts/logcat-double-power.sh <ADB_SERIAL> double-power-logcat.txt
```

## 비상정지

뭔가 이상하면 아래 파일을 만들고 재부팅하세요. 그러면 훅이 원래 동작을 건드리지 않습니다.

```sh
adb shell su -c 'touch /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

다시 켜려면 파일을 지우고 재부팅하면 됩니다.

```sh
adb shell su -c 'rm /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

## 패키지

- Application ID: `org.oos16camredirect.module`
- Namespace: `org.oos16camredirect`
- 앱 이름: `GCam Power Tap`
- Xposed 진입점: `org.oos16camredirect.BootstrapHook`
- Xposed 최소 버전: `93`
- Version name: `0.2.0`
- Version code: `2`

## 주의 사항

**이 모듈은 시스템 프로세스와 SystemUI에 훅을 겁니다.** 기기, ROM, LSPosed 상태에 따라 동작이 달라질 수 있어요. 먼저 비상정지 방법을 알고 설치하세요.

전원 버튼 한 번 누르기, 길게 누르기, 긴급 SOS 같은 동작을 바꾸려는 모듈은 아닙니다. 기본 카메라 실행 Intent가 확인될 때만 GCam으로 바꿉니다.

## 라이선스

저장소 안에서 `LICENSE` 파일을 찾지 못했습니다. 라이선스는 확인 필요입니다.
