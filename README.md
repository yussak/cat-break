# cat break

cat breakはAndroid 10以降で使える個人用アプリです。選んだアプリの利用時間が設定した上限に達すると、画面に猫が現れ、5分間の休憩が始まります。

[最新版の cat-break.apk をダウンロード](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

## トップ画面

<img src="docs/settings-e8b55215.png" width="280" alt="Android 16で表示したトップ画面。寝そべる白黒猫のアイコン、動作確認用の5秒を設定した対象アプリ、監視の状態。">

## スマホでインストールする

1. スマホで上のリンクから `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. cat breakの「アプリを追加」から対象アプリを選び、利用時間の上限を設定します。初期値は5分です。たとえばYouTubeは5分、Xは10分というように、アプリごとに設定できます。すぐに猫を表示してみたいときは「動作確認用の5秒」を選びます。
4. 「使用状況へのアクセスを設定」と「他のアプリの上に表示を設定」を開き、それぞれの一覧で「cat break」を選んで許可します。
5. cat breakで「監視中」と表示されたら、対象アプリを開きます。監視はバックグラウンドで続きます。

対象アプリの右側のチェックを外すと、そのアプリの監視が止まります。アプリと上限時間は一覧に残り、もう一度チェックすると同じ上限で監視を再開できます。

一覧から削除するには、アプリ名をタップし、上限時間の設定画面で「削除」を選びます。確認画面で「削除」を押すと、そのアプリの上限時間も消えます。

## 計測と猫の画面

<p>
  <img src="docs/overlay-tabby-572942a6.png" width="24%" alt="キジトラの休憩画面。残り時間と「退いてもらう」ボタン。">
  <img src="docs/overlay-calico-c7a40450.png" width="24%" alt="三毛猫の休憩画面。長押しでボタンの左側が濃くなったところ。">
  <img src="docs/overlay-tuxedo-30a7278d.png" width="24%" alt="白黒猫の休憩画面。長押しでボタンの半分ほどが濃くなったところ。">
  <img src="docs/overlay-tortoiseshell-50d65880.png" width="24%" alt="サビ猫の休憩画面。長押しでボタンの右端近くまで色が変わったところ。">
</p>

「退いてもらう」を押し続けると、ボタンの色が左から右へ濃くなります。5秒間押し続けると休憩が終わり、ホーム画面に戻ります。途中で指を離したり、ボタンの外に指を動かしたりすると色が元に戻り、休憩は続きます。

利用時間はアプリごとに計測します。たとえばYouTubeの上限を5分に設定し、4分使ってからホームやXに切り替えたとします。YouTubeを開き直したときの残り時間は1分です。Xも対象なら、Xの利用時間はYouTubeとは別に計測します。

| 操作 | 動作 |
| --- | --- |
| 休憩前にホームや別のアプリに移る | それまでの利用時間を保持し、対象アプリに戻ると続きから計測します。 |
| 対象アプリの上限に達する | 対象アプリの上に猫と残り時間を表示し、5分間の休憩を始めます。猫は表示のたびに4種類からランダムで選びます。 |
| 休憩の5分が経過する | 猫は自動で退きます。対象アプリが開いていれば、そのまま利用時間を最初から計測します。 |
| 「退いてもらう」で休憩を終えて対象アプリを開き直す | 利用時間を最初から計測します。 |
| 休憩中にホームや別アプリに移る | 休憩のカウントダウンは続きます。休憩開始から5分以内に対象アプリに戻ると、猫と休憩の残り時間が表示されます。 |
| 画面が消灯する、端末をロックする | 全対象アプリの利用時間をリセットします。開始済みの休憩は消灯中・ロック中も進みます。 |

cat breakは「使用状況へのアクセス」で前面のアプリを約1秒おきに確認し、「他のアプリの上に表示」で猫の画面を出します。

cat breakは対象アプリ、上限時間、監視のオン・オフを端末内に保存します。利用時間と休憩の残り時間はメモリに保持され、監視サービスが再起動するとリセットされます。

端末を再起動した後は、cat breakを開いて監視を再開します。

## スマホでアップデートする

cat breakは画面を開いたときに公開リリースを確認し、画面を開いている間も約1分ごとに確認します。新しいバージョンが見つかると、APKを自動でダウンロードして署名を確認します。

- 更新の準備ができると「更新する」が表示されます。このボタンをタップすると、ダウンロード済みのAPKで上書き更新が始まります。
- 「インストールを許可」と表示されたら、そのボタンからAndroidの設定を開き、cat breakからのインストールを許可して戻ります。
- Androidのインストール確認や Google Play プロテクトの画面が出たら、その案内に従います。
- APKから手動で更新する場合は、スマホで最新版をダウンロードし、ファイルを開いて「更新」を選びます。上書き更新で対象アプリと上限の設定を引き継げます。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

## GitHub Actionsで配布する

`main` にpushすると **Release APK** が実行されます。テストとLintに通ると、署名済みの `cat-break.apk` がGitHub Releasesに公開されます。

手動で配布するときは **Actions → Release APK → Run workflow** を開き、ブランチに `main` を選びます。

アプリIDは `app.catpause` です。

## ソースからビルドする

[レイヤー構成と監視処理の流れ](docs/architecture.md)

JDK 21、Android SDK Platform 36、Android SDK Build-Tools 35.0.0 を用意し、`ANDROID_HOME` をAndroid SDKに設定します。

```sh
./gradlew :app:assembleDebug
```

開発用APKの生成先は `app/build/outputs/apk/debug/app-debug.apk` です。PCから試す場合は、PixelでUSBデバッグを有効にして接続し、`adb install -r app/build/outputs/apk/debug/app-debug.apk` を実行します。配布版の上書き更新にはGitHub ReleasesのAPKを使います。[Android Platform Tools](https://developer.android.com/tools/releases/platform-tools)

## テストする

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
```

E2Eは **Actions → Android E2E → Run workflow** で実行できます。

ローカルのテスト用エミュレーターで実行する場合は、検証用の `e2e-target` アプリを先にインストールします。

```sh
./gradlew :e2e-target:installDebug
./gradlew :app:connectedDebugAndroidTest
```
