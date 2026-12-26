# cat break

cat breakはAndroid 10以降で使える個人用アプリです。選んだアプリの利用時間が設定した上限に達すると、画面に猫が現れ、5分間の休憩が始まります。

[最新版の cat-break.apk をダウンロード](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

## アプリごとに上限を決める

![トップ画面からアプリの一覧を開き、カメラの利用時間の上限を設定する流れ](docs/setup.gif)

静止画で見る　[トップ画面](docs/settings-210bcb82.png) ・ [アプリを追加](docs/picker-b111279d.png) ・ [上限時間を設定](docs/limit-8ea3549b.png)

「アプリを追加」からアプリを選び、上限を分単位で設定します。初期値は5分です。あとから変更するときは、トップ画面でアプリ名をタップします。

- **アプリ別の監視**は、アプリ名の右側にあるチェックで切り替えます。チェックを外しても上限時間は残るので、もう一度チェックすれば同じ設定で再開できます。
- **全アプリの監視**をまとめて止めるには、「監視」をオフにします。
- **動作を試す**には、上限時間の設定画面で「動作確認用の3秒」を選びます。

## YouTubeの勉強動画を利用時間から外す

たとえば、YouTubeの上限が5分で、すでに4分使っているとします。除外ワードに `study with me` を登録すると、「Study With Me」の動画を2時間再生しても残りは**1分**です。除外ワードに一致しない動画に切り替えると、その1分から計測を再開します。

| 通知へのアクセスを許可する前 | 許可した後 |
| :---: | :---: |
| <img src="docs/youtube-access.png" width="300" alt="YouTubeの上限設定でタイトルによる除外をオンにし、除外ワードの下に通知へのアクセスを設定ボタンが表示された状態"> | <img src="docs/youtube-words.png" width="300" alt="通知アクセスを許可すると設定ボタンが消え、study with meと勉強配信が1行ずつ入力された状態"> |

1. トップ画面で **YouTube** をタップし、**「タイトルによる除外」** をオンにします。初期設定はオフです。
2. 除外ワードを**1行に1つ**入力します。たとえば上の画面では、タイトルに `study with me` または `勉強配信` を含む動画が対象です。大文字・小文字、全角・半角、空白の違いは無視するので、`StudyWithMe` にも一致します。
3. **「通知へのアクセスを設定」** が表示されたら、タップしてAndroidの設定でcat breakを許可します。許可済みの場合、このボタンは表示されません。
4. cat breakに戻り、**「保存」** を押します。後からワードを変更するときは、該当する行を書き換えるか削除して保存します。

**計測が止まるのは、該当する動画を再生している間だけです。** 一時停止中や、再生中の動画タイトルを確認できないときは通常どおり計測します。YouTube内のミニプレイヤーで再生しながら一覧を見ている間も除外されることがあります。すでに始まった休憩は続きます。

<details>
<summary>通知へのアクセスが必要な理由</summary>

AndroidのMediaSessionから再生中の動画タイトルと再生状態を取得するために必要です。Androidではほかのアプリの通知にもアクセスできる権限が付与されますが、cat breakは通知の内容を読み取りません。動画タイトルは除外判定にだけ使い、保存や外部送信はしません。

権限はAndroidの設定からいつでも解除できます。許可していない間は、YouTubeも通常どおり計測します。

</details>

## 通常モードと集中モード

トップ画面の「集中モード」で切り替えます。どちらのモードでも、休憩の残り時間が表示され、5分たつと猫が自動で退きます。

| 通常モード（オフ） | 集中モード（オン） |
| :---: | :---: |
| ![通常モードで残り時間と茶色の「退いてもらう」ボタンを表示](docs/normal.gif) | ![集中モードで「退いてもらう」の背景と文字がグレーになった画面](docs/focus.gif) |
| 「退いてもらう」を10秒間長押しすると、休憩が終わりホーム画面に戻ります。 | 「退いてもらう」は押せません。休憩が終わるまで待ちます。 |

### 通常モードで長押ししている間

ボタンの色が左から右へ濃くなります。途中で指を離したり、ボタンの外に指を動かしたりすると色が元に戻り、休憩は続きます。

![10秒間の長押しでボタンが左から右へ濃い茶色に変わる様子](docs/hold.gif)

## 4匹の猫と12通りの過ごし方

休憩中は、4匹の猫が演奏・ゲーム・読書をして過ごします。約18〜35秒ごとに、動きの区切りで次の猫へ0.6秒かけて切り替わります。音は出ません。

猫と行動の組み合わせは、12通りをひと通り見るまで重複しません。同じ猫や同じ行動が続くこともありません。ホーム画面に移っても交代は進み、戻ると休憩の経過時間に合った猫が現れます。端末のアニメーションをオフにすると、休憩中は最初の猫の静止画が表示されます。

| 猫 | 演奏 | ゲーム | 読書 |
| :--- | :---: | :---: | :---: |
| キジトラ | <img src="docs/overlay-tabby.gif" width="200" alt="アコースティックギターを弾くキジトラ"> | <img src="app/src/main/res/drawable-nodpi/break_game_tabby.webp" width="200" alt="ゲームをするキジトラ"> | <img src="app/src/main/res/drawable-nodpi/break_reading_tabby.webp" width="200" alt="読書をするキジトラ"> |
| 三毛猫 | <img src="docs/overlay-calico.gif" width="200" alt="フルアコを弾く三毛猫"> | <img src="app/src/main/res/drawable-nodpi/break_game_calico.webp" width="200" alt="ゲームをする三毛猫"> | <img src="app/src/main/res/drawable-nodpi/break_reading_calico.webp" width="200" alt="読書をする三毛猫"> |
| 白黒猫 | <img src="docs/overlay-tuxedo.gif" width="200" alt="ピアノを弾く白黒猫"> | <img src="app/src/main/res/drawable-nodpi/break_game_tuxedo.webp" width="200" alt="ゲームをする白黒猫"> | <img src="app/src/main/res/drawable-nodpi/break_reading_tuxedo.webp" width="200" alt="読書をする白黒猫"> |
| サビ猫 | <img src="docs/overlay-tortoiseshell.gif" width="200" alt="エレキギターを弾くサビ猫"> | <img src="app/src/main/res/drawable-nodpi/break_game_tortoiseshell.webp" width="200" alt="ゲームをするサビ猫"> | <img src="app/src/main/res/drawable-nodpi/break_reading_tortoiseshell.webp" width="200" alt="読書をするサビ猫"> |

アプリの画面は、Android 16相当のテスト環境（Robolectric）で描画しています。休憩画面のGIFでは猫の種類と残り時間を固定し、長押し中の色の変化を再現しています。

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
| 対象アプリの上限に達する | 対象アプリの上に猫と残り時間を表示し、5分間の休憩を始めます。猫は自動で交代します。 |
| 休憩の5分が経過する | 猫は自動で退きます。対象アプリが開いていれば、そのまま利用時間を最初から計測します。 |
| 「退いてもらう」で休憩を終えて対象アプリを開き直す | 利用時間を最初から計測します。 |
| 休憩中にホームや別アプリに移る | 休憩のカウントダウンは続きます。休憩開始から5分以内に対象アプリに戻ると、猫と休憩の残り時間が表示されます。 |
| 画面が消灯する、端末をロックする | 全対象アプリの利用時間をリセットします。開始済みの休憩は消灯中・ロック中も進みます。 |

cat breakは「使用状況へのアクセス」で前面のアプリを約1秒おきに確認し、「他のアプリの上に表示」で猫の画面を出します。画面が点灯している間はロック解除を待ち、解除後に自動で計測を再開します。

Androidがアプリの切り替えを遅れて記録する場合に備え、30秒ごとに直近約1分の履歴を再確認します。履歴を一時的に取得できない間は猫を非表示にし、次の取得時に未確認の期間をまとめて確認します。

cat breakは対象アプリ、上限時間、各アプリのチェック状態、YouTubeの除外設定と除外ワード、監視と集中モードのオン・オフを端末内に保存します。利用時間と休憩の残り時間はメモリに保持され、監視サービスが再起動するとリセットされます。

端末を再起動した後は、cat breakを開いて監視を再開します。

## スマホでアップデートする

cat breakは画面を開いたときに公開リリースを確認し、画面を開いている間も約1分ごとに確認します。この確認では更新情報のみを取得します。

- 新しいバージョンがある場合は「ダウンロードして更新」が表示されます。タップするとAPKをダウンロードし、署名などの検証が済むと自動でインストールを開始します。ダウンロード中に画面を離れた場合は、戻ったときにインストールに進みます。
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
