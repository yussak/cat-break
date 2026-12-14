# 猫休憩

選んだAndroidアプリを設定時間まで連続で使うと、猫の画面を表示する個人用アプリです。「ホームに戻る」を押すと利用を中断できます。アプリを開き直すと、新しく計測を始めます。

## Pixelにインストールする

1. PCに [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) を入れ、Pixelの開発者向けオプションからUSBデバッグをオンにします。
2. PixelをUSBでつなぎ、端末に表示されるUSBデバッグの確認を許可します。ダウンロードしたAPKを置いたフォルダで、以下を実行します。

   ```sh
   adb install -r cat-pause-0.1.0.apk
   ```

3. 「猫休憩」を開き、対象アプリと上限時間を設定します。初期値は5分です。
4. 「ユーザー補助設定を開く」から「猫休憩」のサービスをオンにします。有効化が制限されている場合は、[Androidの制限付き設定の案内](https://support.google.com/android/answer/12623953?hl=ja)に沿って、アプリ情報で許可します。

最初は上限を1分にすると動作をすぐに試せます。別のアプリやホームに移動したとき、または画面が消灯したときに計測をリセットします。通知パネルを表示している間は計測を一時停止します。計測中のセッションはメモリに保持し、対象アプリ・上限時間・監視の設定だけを端末内に保存します。

## ソースからビルドする

JDK 21、Android SDK Platform 36、Android SDK Build-Tools 35.0.0 を用意し、`ANDROID_HOME` をAndroid SDKに設定します。

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

生成先は `app/build/outputs/apk/debug/app-debug.apk` です。Android 10以降が対象です。別のPCで生成したAPKで上書き更新する場合は、元のAPKと同じ署名鍵が必要です。
