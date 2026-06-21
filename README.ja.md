<div align="center">

# 📷 GCam Power Tap

### 電源ボタン2回押しで OnePlus 標準カメラの代わりに GCam を開く LSPosed モジュール

[한국어](README.md) | [English](README.en.md) | **日本語**

</div>

GCam Power Tap は、OnePlus / OxygenOS 系端末で電源ボタンを2回押したときに、`com.oplus.camera` の代わりにインストール済みの GCam を開く Xposed / LSPosed モジュールです。

フック対象は `system`、`android`、`com.android.systemui` だけです。GCam アプリ本体は通常 LSPosed の scope に入れないでください。入れると、かえってカメラ起動が不安定になる場合があります。

## 機能

- 電源ボタン2回押しのカメラ起動を OnePlus 標準カメラから GCam に変えます。
- ロック画面では secure camera Activity を優先します。
- ロック解除中は通常の camera Activity を優先します。
- アプリ画面でインストール済みの GCam 候補をスキャンし、手動で選べます。
- 保存したアプリが消えた場合や使えない場合は、自動検出に戻ります。
- ロック中/解除中それぞれの GCam 検出結果を10分間キャッシュします。
- ロック画面で GCam が表示されにくいケースを減らすため、`showWhenLocked` の判定を補正します。
- 緊急停止ファイルがある場合は、元の動作を変更しません。

## 対応環境

- root 済み Android 端末
- LSPosed または互換 Xposed 環境
- Android 10 以降: `minSdk = 29`
- OxygenOS 16 / Android 16 の OnePlus 端末に合わせて作業したモジュール

標準カメラの対象は `com.oplus.camera` です。他メーカーの標準カメラアプリをサポートしているとは書きません。コードも OnePlus の経路を前提にしています。

## GCam の選択

アプリを開くと、インストール済みの GCam 候補が表示されます。

1. `GCam Power Tap` アプリを開きます。
2. 使いたい GCam を選びます。
3. `Save choice` を押します。
4. 保存を消して自動検出に戻したい場合は `Use auto-detect` を押します。

自動検出では、まず既知の GCam パッケージ名を確認し、そのあとインストール済みの camera intent handler の中から、パッケージ名またはアプリ名が GCam 系に見えるものを探します。

## LSPosed Scope

scope は次の項目だけにすることをおすすめします。

- `system`
- `android`
- `com.android.systemui`

GCam パッケージは基本的に入れないでください。このモジュールは GCam をフックするものではなく、システム側のカメラ起動 Intent を GCam に向けるものです。

## インストール

1. リリース APK をインストールします。
2. LSPosed で `GCam Power Tap` モジュールを有効にします。
3. scope を上の項目に合わせます。
4. 端末を再起動します。
5. アプリを開き、使う GCam を選びます。
6. 電源ボタンをすばやく2回押して確認します。

ADB でインストールする場合は次の通りです。

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

## ビルド

Android Gradle Plugin、JDK 17、Android SDK が必要です。このリポジトリは Java ベースの Android アプリです。

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

リリース APK はここに出力されます。

```text
app/build/outputs/apk/release/app-release.apk
```

APK が単一 dex か確認するには、次のスクリプトを使います。

```sh
bash scripts/verify-dex.sh app/build/outputs/apk/release/app-release.apk
```

## 診断

端末状態と camera handler をまとめて見るには:

```sh
bash scripts/diagnose.sh
```

特定の端末を指定する場合は、最初の引数に ADB serial を渡します。

```sh
bash scripts/diagnose.sh <ADB_SERIAL>
```

電源ボタン2回押しのログを取るには:

```sh
bash scripts/logcat-double-power.sh <ADB_SERIAL> double-power-logcat.txt
```

## 緊急停止

動作がおかしい場合は、次のファイルを作って再起動してください。フックが元の動作を変更しなくなります。

```sh
adb shell su -c 'touch /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

再度有効にするには、ファイルを削除して再起動します。

```sh
adb shell su -c 'rm /data/local/tmp/oos16_gcam_redirect.disable'
adb reboot
```

## パッケージ

- Application ID: `org.oos16camredirect.module`
- Namespace: `org.oos16camredirect`
- アプリ名: `GCam Power Tap`
- Xposed エントリポイント: `org.oos16camredirect.BootstrapHook`
- Xposed 最小バージョン: `93`
- Version name: `0.2.0`
- Version code: `2`

## 注意事項

**このモジュールはシステムプロセスと SystemUI にフックします。** 端末、ROM、LSPosed の状態によって動作が変わることがあります。インストール前に緊急停止の方法を確認しておいてください。

電源ボタン1回押し、長押し、緊急 SOS などを変更するモジュールではありません。標準カメラ起動 Intent だと確認できた場合だけ GCam に向けます。

## ライセンス

このリポジトリ内では `LICENSE` ファイルを見つけられませんでした。ライセンスは確認が必要です。
