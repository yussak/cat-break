# cat break

選んだアプリを設定時間まで連続で使うと、猫の画面を表示する個人用Androidアプリです。猫の画面の「退いてもらう」を長押しすると、ホームに戻って利用を中断できます。Android 10以降に対応します。

## スマホだけでインストールする

1. Pixelで `cat break` のAPKをダウンロードし、ファイルを開いて「インストール」をタップします。APKはソースからもビルドできます。[ビルド手順](#ソースからビルドする)
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. 「cat break」を開き、対象アプリを1つ選んで「連続使用の上限」を設定します。初期値は5分です。動作を試すときは1分に設定すると確認しやすくなります。
4. 「ユーザー補助設定を開く」から「cat break」をオンにします。「制限付き設定」と表示された場合は、**設定 → アプリ → cat break → 右上の ⋮ → 制限付き設定を許可**を選び、ユーザー補助設定に戻ってオンにします。[Android公式ヘルプ](https://support.google.com/android/answer/12623953?hl=ja)
5. 「cat break」で「監視中」と表示されたら、対象アプリを開きます。設定時間に達すると猫が表示されます。

## アップデートする

新しい版のAPKをスマホにダウンロードします。今のアプリを入れたままAPKを開き、「更新」をタップします。上書き更新では設定が引き継がれ、ユーザー補助の許可も通常は維持されます。更新後は「cat break」を開き、「監視中」と表示されることを確認してください。

更新用APKは、インストール済みのAPKと同じアプリID・署名鍵を使い、`versionCode` を上げてビルドします。

## 計測の挙動

- ホームや別のアプリに切り替えたとき、または画面が消灯したときに計測をリセットします。対象アプリを開き直すと、新しく計測を始めます。
- 通知パネルを開いたことを検知すると計測を一時停止し、対象アプリに戻ったことを検知すると残り時間から再開します。たとえば上限が1分で20秒使った時点で通知パネルを開くと、戻ってから残り40秒です。
- 計測中の時間はメモリに保持します。対象アプリ、上限時間、監視のオン・オフは端末内に保存します。

## ソースからビルドする

JDK 21、Android SDK Platform 36、Android SDK Build-Tools 35.0.0 を用意し、`ANDROID_HOME` をAndroid SDKに設定します。

```sh
./gradlew :app:assembleDebug
```

生成先は `app/build/outputs/apk/debug/app-debug.apk` です。PCからインストールする場合は、PixelでUSBデバッグを有効にして接続し、`adb install -r app/build/outputs/apk/debug/app-debug.apk` を実行します。[Android Platform Tools](https://developer.android.com/tools/releases/platform-tools)

## テストする

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
```

- JUnitで、上限到達、一時停止と再開、リセット、中断操作後の再表示防止を検証します。[UsageSessionTest.kt](app/src/test/java/app/catpause/UsageSessionTest.kt)
- RobolectricでAndroid 16を模擬し、通知パネル、別アプリへの切り替え、消灯、監視オフ、猫画面のボタンのタップと長押しを検証します。端末が通知パネルの開閉イベントを実際に送るかは実機で確認します。[CatPauseServiceTest.kt](app/src/test/java/app/catpause/CatPauseServiceTest.kt)
