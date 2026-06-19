# OOS16 GCam Redirect

OOS16 GCam Redirect는 OnePlus에서 전원 버튼을 두 번 눌렀을 때 기본 카메라 대신 GCam을 띄워주는 Xposed / LSPosed 모듈입니다.

## 기능

- 전원 버튼 두 번 누르면 `com.oplus.camera` 대신 GCam이 열려요.
- 잠금화면에서도 GCam의 secure camera Activity를 바로 띄워줘요.
- 전원 버튼 한 번 누르기, 길게 누르기, 긴급 SOS 같은 건 건드리지 않아요.
- GCam 렌즈 바꿀 때 잠금화면으로 튕기는 문제를 줄이려고 show-when-locked 처리도 살짝 보정해요.
- 실패하면 그냥 원래 OnePlus 카메라가 뜨게 해놨어요. 폰 벽돌나면 안되니까요.

## 호환

(아시겠지만) 루팅을 해야됩니당.
LSPosed가 깔려있어야됨요.
OxygenOS 16 / Android 16 OnePlus 기기에서 테스트했습니다!!

대상 기본값은 이렇습니다.

- 기본 카메라: `com.oplus.camera`
- 대상 GCam 패키지: `com.ss.android.ugc.aweme`
- secure Activity: `com.android.camera.SecureCameraActivity`
- normal Activity: `com.android.camera.CameraImageActivity`

GCam 패키지는 LSPosed scope에 넣지 않는 걸 추천합니다. 넣으면 오히려 GCam이 안 열릴 수 있어요.

## LSPosed scope

이것만 넣으세요.

- `system`
- `android` 보이면 `android`
- `com.android.systemui`

`com.ss.android.ugc.aweme`는 기본적으로 넣지 마세요.

## 패키지

- Application ID: `org.oos16camredirect.module`
- 앱 이름: `OOS16 GCam Redirect`

## 빌드

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

릴리즈 APK는 아래 경로에 생성됩니다.

```text
app/build/outputs/apk/release/app-release.apk
```

단일 dex인지 확인하려면 이걸 쓰면 됩니다.

```sh
bash scripts/verify-dex.sh app/build/outputs/apk/release/app-release.apk
```

## 비상정지

뭔가 이상하면 이 파일을 만들고 재부팅하세요.

```sh
adb shell su -c 'touch /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

다시 켜려면 지우면 됩니다.

```sh
adb shell su -c 'rm /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```
