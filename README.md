# cat break

cat breakはAndroid 10以降で使える個人用アプリです。選んだアプリの利用時間が設定した上限に達すると、画面に猫が現れ、5分間の休憩が始まります。

[最新版の cat-break.apk をダウンロード](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

## トップ画面

<img src="docs/cat-break-settings.png" width="280" alt="Android 16で表示したトップ画面。寝そべる白黒猫のアイコン、対象アプリの一覧、監視の状態。">

## スマホだけでインストールする

1. スマホで上のリンクから `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. cat breakの「アプリを追加」から対象アプリを選び、利用時間の上限を設定します。初期値は5分です。たとえばYouTubeは5分、Xは10分というように、アプリごとに設定できます。すぐに猫を表示してみたいときは「動作確認用の10秒」を選びます。
4. 「使用状況へのアクセスを設定」と「他のアプリの上に表示を設定」を開き、それぞれの一覧で「cat break」を選んで許可します。
5. cat breakで「監視中」と表示されたら、対象アプリを開きます。監視はバックグラウンドで続きます。

## 計測と猫の画面

<p>
  <img src="docs/cat-break-overlay-tabby.png" width="24%" alt="キジトラの休憩画面。残り時間と「退いてもらう」ボタン、5秒長押しの案内。">
  <img src="docs/cat-break-overlay-calico.png" width="24%" alt="振り向く三毛猫の休憩画面">
  <img src="docs/cat-break-overlay.png" width="24%" alt="寝そべる白黒猫の休憩画面">
  <img src="docs/cat-break-overlay-tortoiseshell.png" width="24%" alt="座ったサビ猫の休憩画面">
</p>

利用時間はアプリごとに計測します。たとえばYouTubeの上限を5分に設定し、4分使ってからホームやXに切り替えたとします。YouTubeを開き直したときの残り時間は1分です。Xも対象なら、Xの利用時間はYouTubeとは別に計測します。

| 操作 | 動作 |
| --- | --- |
| 休憩前にホームや別のアプリに移る | それまでの利用時間を保持し、対象アプリに戻ると続きから計測します。 |
| 対象アプリの上限に達する | 対象アプリの上に猫と残り時間を表示し、5分間の休憩を始めます。猫は表示のたびに4種類からランダムで選びます。 |
| 休憩の5分が経過する | 猫は自動で退きます。対象アプリが開いていれば、そのまま利用時間を最初から計測します。 |
| 急ぎで「退いてもらう」を5秒間長押しする | 休憩を途中で終え、端末のホーム画面に戻ります。対象アプリを開き直すと最初から計測します。 |
| 休憩中にホームや別アプリに移る | 休憩のカウントダウンは続きます。休憩開始から5分以内に対象アプリに戻ると、猫と休憩の残り時間が表示されます。 |
| 画面が消灯する、端末をロックする | 全対象アプリの利用時間をリセットします。開始済みの休憩は消灯中・ロック中も進みます。 |

cat breakは「使用状況へのアクセス」で前面のアプリを約1秒おきに確認し、「他のアプリの上に表示」で猫の画面を出します。動画の切り替えなどで一時的に画面が変わっても、1秒未満で同じ対象アプリに戻ると、その間も利用時間に含める場合があります。

PayPayで決済するときの動作は実機での確認が必要です。

cat breakは対象アプリ、上限時間、監視のオン・オフを端末内に保存します。利用時間と休憩の残り時間はメモリに保持され、監視サービスが再起動するとリセットされます。

端末を再起動した後は、cat breakを開いて監視を再開します。

## スマホでアップデートする

cat breakは画面を開いたときに公開リリースを確認し、画面を開いている間も約1分ごとに確認します。新しいバージョンが見つかると、APKを自動でダウンロードして署名を確認します。

- 更新の準備ができると「更新する」が表示されます。このボタンをタップすると、ダウンロード済みのAPKで上書き更新が始まります。
- 「インストールを許可」と表示されたら、そのボタンからAndroidの設定を開き、cat breakからのインストールを許可して戻ります。
- Androidのインストール確認や Google Play プロテクトの画面が出たら、その案内に従います。
- APKから手動で更新する場合は、スマホで最新版をダウンロードし、ファイルを開いて「更新」を選びます。上書き更新で対象アプリと上限の設定を引き継げます。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

0.1.6以前から更新した場合は、cat breakを開いて「使用状況へのアクセス」と「他のアプリの上に表示」を許可します。

Privateリポジトリで運用する場合は、スマホのブラウザでGitHubにログインし、固定URLから更新します。ログインにはリポジトリの閲覧権限があるアカウントを使います。

## GitHub Actionsで配布する

`main` にpushすると **Release APK** が実行されます。テストとLintに通ると、署名済みの `cat-break.apk` がGitHub Releasesに公開されます。

手動で配布するときは **Actions → Release APK → Run workflow** を開き、ブランチに `main` を選びます。

アプリIDは `app.catpause` です。配布時の `versionCode` はワークフローの実行番号に4を足した値です。手動でワークフローを新たに実行した場合も実行番号は進みます。すでにAPKを配布した回のワークフローを再実行した場合は公開をスキップします。

署名鍵の準備が必要な場合は[署名設定](docs/apk-signing.md)を参照してください。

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

- JUnitで、上限到達、一時停止と再開、長押しを完了して対象アプリを離れた後のリセットを検証します。[UsageSessionTest.kt](app/src/test/java/app/catpause/UsageSessionTest.kt)
- RobolectricでAndroid 16を模擬し、ホームや別アプリでの一時停止、消灯時の利用時間のリセット、5分後の自動解除、アプリ切り替え中や消灯中の休憩の継続、5秒間の長押しによる途中解除を検証します。[UsageMonitorServiceTest.kt](app/src/test/java/app/catpause/UsageMonitorServiceTest.kt)

E2Eは **Actions → Android E2E → Run workflow** で実行できます。Android 16エミュレーターで、10秒後の猫の表示、休憩のカウントダウン、ホームに戻った後の利用時間の計測再開、5秒間の長押しによる途中解除を検証します。[CatBreakTest.kt](app/src/androidTest/java/app/catpause/e2e/CatBreakTest.kt)

ローカルのテスト用エミュレーターで実行する場合は、検証用の `e2e-target` アプリを先にインストールします。

```sh
./gradlew :e2e-target:installDebug
./gradlew :app:connectedDebugAndroidTest
```
