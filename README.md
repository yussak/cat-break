# cat break

選んだアプリを設定時間まで連続で使うと、猫の画面を表示する個人用Androidアプリです。猫の画面の「退いてもらう」を5秒押し続けると猫が消え、開いていた画面に戻ります。Android 10以降に対応します。

## スマホだけでインストールする

1. Pixelで最新版の `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. 「cat break」の「アプリを追加」から対象アプリを選び、連続使用の上限を設定します。アプリごとに別の時間を設定できます。初期値は5分で、動作を試すときは「動作確認用の10秒」を選べます。
4. 「使用状況へのアクセスを設定」と「他のアプリの上に表示を設定」を開き、それぞれの一覧で「cat break」を選んで許可します。
5. 「cat break」で「監視中」と表示されたら、対象アプリを開きます。設定時間に達すると猫が表示されます。

## アップデートする

自動更新に対応した版では、cat breakを開くと公開リリースを確認します。新しい版があれば、APKを取得して署名を確認し、自動で上書き更新を試します。初回に「インストールを許可」と表示されたら、Androidの設定でcat breakからのインストールを許可します。Androidが確認画面を出したときは「更新」を選びます。

旧版でアプリ内に「更新する」が表示された場合は、それをタップして更新できます。固定URLから新しい `cat-break.apk` をスマホにダウンロードし、開いて「更新」を選ぶ方法もあります。Privateリポジトリでは固定URLを使います。上書き更新では対象アプリと上限が引き継がれます。0.1.6以前から更新したときは、cat breakを開いて「使用状況へのアクセス」と「他のアプリの上に表示」を許可します。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

ダウンロードの公開範囲はリポジトリの公開範囲に従います。Privateリポジトリの場合は、閲覧権限のあるGitHubアカウントでスマホのブラウザにログインしてからリンクを開いてください。ダウンロードには、初回のGitHub Releaseが公開されている必要があります。

## GitHub Actionsで配布する

`main` へのpushで **Release APK** が動き、テストとLintの通過後に署名済みの `cat-break.apk` をGitHub Releasesに公開します。手動で配布するときは **Actions → Release APK → Run workflow** を開き、ブランチに `main` を選びます。

アプリIDは `app.catpause` です。GitHub Releasesの初版は `versionCode` 4で、Actionsでの配布はワークフローの実行番号に4を足した値を使います。手動で新しく実行した場合も実行番号が進みます。すでに配布済みの実行を再試行した場合は、その版の公開をスキップします。

自動配布を初めて使う場合は、既存APKと同じ署名鍵を使って4件のSecretsを登録します。[署名設定](docs/apk-signing.md)

## 計測の挙動

- ホームに戻るか画面が消灯すると、計測をリセットします。別アプリが前面に約1秒以上続いた場合もリセットし、開いたアプリが対象ならその上限で計測を始めます。
- 猫を退けた後は、そのまま使っている間は猫の画面を再表示しません。ホームや別のアプリに切り替えてから戻ると計測をやり直します。
- Androidの使用状況イベントを約1秒おきに確認します。動画の切り替えなどで画面が一時的に切り替わっても、1秒未満で同じアプリに戻れば通算します。長い一時停止中は計測を止めます。上限に達してから表示できる状態になったときに猫を出します。
- 計測中の時間はメモリに保持します。対象アプリ、上限時間、監視のオン・オフは端末内に保存します。
- 監視はcat breakを開くと始まり、Androidのバックグラウンドで続きます。端末を再起動した後は、cat breakを開くと監視を再開します。
- 監視には「使用状況へのアクセス」と「他のアプリの上に表示」を使います。PayPayでの決済動作は実機での確認が必要です。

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
- RobolectricでAndroid 16を模擬し、10秒の上限、短い動画切り替え、長い一時停止と再開、別アプリへの切り替え、消灯、監視オフ、権限の取り消し、猫画面での5秒間の押下と途中での中断を検証します。[UsageMonitorServiceTest.kt](app/src/test/java/app/catpause/UsageMonitorServiceTest.kt)

E2Eは **Actions → Android E2E → Run workflow** で実行できます。Android 16エミュレーターで、10秒後の猫の表示、短い長押しと5秒以上の長押し、元のアプリの画面と状態が保たれること、ホームに移った後の計測リセットを検証します。[CatBreakTest.kt](app/src/androidTest/java/app/catpause/e2e/CatBreakTest.kt)

ローカルのテスト用エミュレーターで実行する場合は、検証用の `e2e-target` アプリを先にインストールします。

```sh
./gradlew :e2e-target:installDebug
./gradlew :app:connectedDebugAndroidTest
```
