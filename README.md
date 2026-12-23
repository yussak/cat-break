# cat break

cat breakはAndroid 10以降で使える個人用アプリです。選んだアプリの利用時間が設定した上限に達すると、画面に猫が現れ、5分間の休憩が始まります。

[最新版の cat-break.apk をダウンロード](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

## アプリごとに上限を決める

| トップ画面 | アプリを追加 | 上限時間を設定 |
| :---: | :---: | :---: |
| <img src="docs/settings-ff843b49.png" width="260" alt="対象アプリごとのチェックボックス、監視と集中モードのスイッチ"> | <img src="docs/picker-33da4ad2.png" width="260" alt="アプリの検索欄と、追加済みのアプリが分かる一覧"> | <img src="docs/limit-3393dc2b.png" width="260" alt="利用時間の上限を分単位で入力する画面"> |

「アプリを追加」からアプリを選び、上限を分単位で設定します。初期値は5分です。あとから変更するときは、トップ画面でアプリ名をタップします。

- **アプリ別の監視**は、アプリ名の右側にあるチェックで切り替えます。チェックを外しても上限時間は残るので、もう一度チェックすれば同じ設定で再開できます。
- **全アプリの監視**をまとめて止めるには、「監視」をオフにします。
- **動作を試す**には、上限時間の設定画面で「動作確認用の5秒」を選びます。

## 通常モードと集中モード

トップ画面の「集中モード」で切り替えます。どちらのモードでも、休憩の残り時間が表示され、5分たつと猫が自動で退きます。

| 通常モード（オフ） | 集中モード（オン） |
| :---: | :---: |
| <img src="docs/normal-a1b30c4e.png" width="280" alt="通常モードで残り時間と茶色の「退いてもらう」ボタンを表示"> | <img src="docs/focus-da7b32a2.png" width="280" alt="集中モードで「退いてもらう」の背景と文字がグレーになった画面"> |
| 「退いてもらう」を5秒間長押しすると、休憩が終わりホーム画面に戻ります。 | 「退いてもらう」は押せません。休憩が終わるまで待ちます。 |

### 通常モードで長押ししている間

ボタンの色が左から右へ濃くなります。途中で指を離したり、ボタンの外に指を動かしたりすると色が元に戻り、休憩は続きます。

<img src="docs/hold-cc1db0a2.png" width="260" alt="長押しの途中で、ボタンの左側が濃い茶色に変わった様子">

## 猫のバリエーション

休憩画面が表示されるたびに、4種類の猫からランダムで1匹が登場します。

| キジトラ | 三毛猫 | 白黒猫 | サビ猫 |
| :---: | :---: | :---: | :---: |
| <img src="docs/overlay-tabby-572942a6.png" width="200" alt="正面を向いて座るキジトラの休憩画面"> | <img src="docs/overlay-calico-c7a40450.png" width="200" alt="背中を向けて振り返る三毛猫の休憩画面"> | <img src="docs/overlay-tuxedo-30a7278d.png" width="200" alt="寝そべる白黒猫の休憩画面"> | <img src="docs/overlay-tortoiseshell-50d65880.png" width="200" alt="すらりと座るサビ猫の休憩画面"> |

掲載画面はすべてAndroid 16で撮影しています。

## スマホで使い始める

1. スマホで上のリンクから `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. cat breakの「アプリを追加」で対象アプリと上限時間を設定します。
4. 「使用状況へのアクセスを設定」と「他のアプリの上に表示を設定」を開き、それぞれの一覧で「cat break」を選んで許可します。
5. 「監視中」と表示されたら、対象アプリを開きます。監視はバックグラウンドで続きます。

## 利用時間と休憩のしくみ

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

cat breakは対象アプリ、上限時間、各アプリのチェック状態、監視と集中モードのオン・オフを端末内に保存します。利用時間と休憩の残り時間はメモリに保持され、監視サービスが再起動するとリセットされます。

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
