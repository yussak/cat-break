# cat break

選んだアプリを設定時間まで連続で使うと、猫の画面を表示する個人用Androidアプリです。猫の画面の「退いてもらう」を5秒押し続けると、ホームに戻って利用を中断できます。Android 10以降に対応します。

## スマホだけでインストールする

1. Pixelで最新版の `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. 「cat break」の「アプリを追加」から対象アプリを選び、連続使用の上限を設定します。アプリごとに別の時間を設定できます。初期値は5分で、動作を試すときは「30秒」を選べます。
4. 「ユーザー補助設定を開く」から「cat break」をオンにします。「制限付き設定」と表示された場合は、**設定 → アプリ → cat break → 右上の ⋮ → 制限付き設定を許可**を選び、ユーザー補助設定に戻ってオンにします。[Android公式ヘルプ](https://support.google.com/android/answer/12623953?hl=ja)
5. 「cat break」で「監視中」と表示されたら、対象アプリを開きます。設定時間に達すると猫が表示されます。

## アップデートする

cat break 0.1.6以降は、アプリを開くと公開リリースの最新版を確認します。新しい版が表示されたら、アプリ内の「更新する」をタップします。APKの取得と署名の確認が終わると、Androidの画面で「更新」を選べます。初回はAndroidの設定でcat breakからのインストールを許可します。

旧版からの更新やPrivateリポジトリの場合は、固定URLから新しい `cat-break.apk` をスマホにダウンロードして開き、「更新」をタップします。上書き更新では設定が引き継がれ、ユーザー補助の許可も通常は維持されます。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

ダウンロードの公開範囲はリポジトリの公開範囲に従います。Privateリポジトリの場合は、閲覧権限のあるGitHubアカウントでスマホのブラウザにログインしてからリンクを開いてください。ダウンロードには、初回のGitHub Releaseが公開されている必要があります。

## GitHub Actionsで配布する

`main` へのpushで **Release APK** が動き、テストとLintの通過後に署名済みの `cat-break.apk` をGitHub Releasesに公開します。手動で配布するときは **Actions → Release APK → Run workflow** を開き、ブランチに `main` を選びます。

アプリIDは `app.catpause` です。GitHub Releasesの初版は `versionCode` 4で、Actionsでの配布はワークフローの実行番号に4を足した値を使います。手動で新しく実行した場合も実行番号が進みます。すでに配布済みの実行を再試行した場合は、その版の公開をスキップします。

自動配布を初めて使う場合は、既存APKと同じ署名鍵を使って4件のSecretsを登録します。[署名設定](docs/apk-signing.md)

## 計測の挙動

- ホームや別のアプリに切り替えたとき、または画面が消灯したときに計測をリセットします。対象アプリ同士を切り替えた場合も、開いたアプリの上限で新しく計測を始めます。
- 通知パネルを開いたことを検知すると計測を一時停止し、対象アプリに戻ったことを検知すると残り時間から再開します。たとえば上限が1分で20秒使った時点で通知パネルを開くと、戻ってから残り40秒です。
- 計測中の時間はメモリに保持します。対象アプリ、上限時間、監視のオン・オフは端末内に保存します。

対象アプリと上限は、Androidのユーザー補助がオフの間も設定・保存できます。PayPayでユーザー補助の設定変更を求められた場合は、端末のユーザー補助設定からcat breakを一時的にオフにします。[PayPay公式ヘルプ](https://paypay.ne.jp/help/c0561/)

## ソースからビルドする

JDK 21、Android SDK Platform 36、Android SDK Build-Tools 35.0.0 を用意し、`ANDROID_HOME` をAndroid SDKに設定します。

```sh
./gradlew :app:assembleDebug
```

開発用APKの生成先は `app/build/outputs/apk/debug/app-debug.apk` です。PCから試す場合は、PixelでUSBデバッグを有効にして接続し、`adb install -r app/build/outputs/apk/debug/app-debug.apk` を実行します。配布版の上書き更新にはGitHub ReleasesのAPKを使います。[Android Platform Tools](https://developer.android.com/tools/releases/platform-tools)

## テストする

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
```

- JUnitで、上限到達、一時停止と再開、リセット、中断操作後の再表示防止を検証します。[UsageSessionTest.kt](app/src/test/java/app/catpause/UsageSessionTest.kt)
- RobolectricでAndroid 16を模擬し、30秒の上限、通知パネル、別アプリへの切り替え、消灯、監視オフ、猫画面での5秒間の押下と途中での中断を検証します。端末が通知パネルの開閉イベントを実際に送るかは実機で確認します。[CatPauseServiceTest.kt](app/src/test/java/app/catpause/CatPauseServiceTest.kt)
