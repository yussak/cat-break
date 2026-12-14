# cat break

選んだアプリを設定時間まで連続で使うと、猫の画面を表示する個人用Androidアプリです。猫の画面の「退いてもらう」を長押しすると、ホームに戻って利用を中断できます。Android 10以降に対応します。

## スマホだけでインストールする

1. Pixelで最新版の `cat-break.apk` をダウンロードし、ファイルを開いて「インストール」をタップします。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)
2. インストール元の許可を求められたら、表示された設定で「この提供元のアプリを許可」をオンにして戻ります。[Pixel公式ヘルプ](https://support.google.com/pixelphone/answer/7391672?hl=ja)
3. 「cat break」を開き、対象アプリを1つ選んで「連続使用の上限」を設定します。初期値は5分です。動作を試すときは1分に設定すると確認しやすくなります。
4. 「ユーザー補助設定を開く」から「cat break」をオンにします。「制限付き設定」と表示された場合は、**設定 → アプリ → cat break → 右上の ⋮ → 制限付き設定を許可**を選び、ユーザー補助設定に戻ってオンにします。[Android公式ヘルプ](https://support.google.com/android/answer/12623953?hl=ja)
5. 「cat break」で「監視中」と表示されたら、対象アプリを開きます。設定時間に達すると猫が表示されます。

## アップデートする

固定URLから新しい `cat-break.apk` をスマホにダウンロードします。今のアプリを入れたままAPKを開き、「更新」をタップします。上書き更新では設定が引き継がれ、ユーザー補助の許可も通常は維持されます。更新後は「cat break」を開き、「監視中」と表示されることを確認してください。[最新版APKの固定URL](https://github.com/yussak/cat-break/releases/latest/download/cat-break.apk)

ダウンロードの公開範囲はリポジトリの公開範囲に従います。Privateリポジトリの場合は、閲覧権限のあるGitHubアカウントでスマホのブラウザにログインしてからリンクを開いてください。ダウンロードには、初回のGitHub Releaseが公開されている必要があります。

## GitHub Actionsで配布する

`main` へのpushで **Release APK** が動き、テストとLintの通過後に署名済みの `cat-break.apk` をGitHub Releasesに公開します。手動で配布するときは **Actions → Release APK → Run workflow** を開き、ブランチに `main` を選びます。

アプリIDは `app.catpause` です。GitHub Releasesの初版は `versionCode` 4で、Actionsでの配布はワークフローの実行番号に4を足した値を使います。手動で新しく実行した場合も実行番号が進みます。すでに配布済みの実行を再試行した場合は、その版の公開をスキップします。

### 署名鍵を用意する

0.1.2以前のAPKに上書きするには、そのAPKを署名したキーストアを使います。Codex Cloudで配布したAPKには `/workspace/work/toolchain/android-user/debug.keystore` を使いました。元のCloud環境が使える間に、そのファイルを管理者だけがアクセスできる場所へバックアップしてください。別のPCのデフォルトのdebugキーストアには、通常は別の鍵が入っています。

配布用APKの署名証明書のSHA-256は `65dc504a8cbdc031ddec608eccf7dcfece77631fea4097bf00d42be66caf3002` です。Actionsはこの証明書と一致するAPKだけを公開します。手元のAPKの証明書は次のコマンドで確認できます。

```sh
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs cat-break-0.1.2.apk
```

### GitHub Secretsを登録する

リポジトリの **Settings → Secrets and variables → Actions → New repository secret** で、以下の4つを登録します。署名鍵とパスワードはGitHub Secretsとアクセスを制限したバックアップに保管してください。

| Secret | 内容 |
| --- | --- |
| `APK_KEYSTORE_BASE64` | キーストアファイルを改行なしでBase64化した値 |
| `APK_KEYSTORE_PASSWORD` | キーストアのパスワード |
| `APK_KEY_ALIAS` | 鍵のエイリアス |
| `APK_KEY_PASSWORD` | 鍵のパスワード |

以前のCodexビルドで使ったdebugキーストアのエイリアスは `androiddebugkey` で、キーストアと鍵のパスワードはいずれもAndroid標準の `android` です。Base64化した鍵は、キーストアがあるマシンからGitHub CLIで直接登録できます。ログインには対象リポジトリのActions secretsを書き込めるアカウントを使います。

```sh
export GH_CONFIG_DIR="$(mktemp -d)"
unset GH_TOKEN GITHUB_TOKEN
gh auth login --hostname github.com --web
repo=yussak/cat-break
keystore=/workspace/work/toolchain/android-user/debug.keystore
base64 < "$keystore" | tr -d '\r\n' | gh secret set APK_KEYSTORE_BASE64 --repo "$repo"
gh secret set APK_KEYSTORE_PASSWORD --repo "$repo"
gh secret set APK_KEY_ALIAS --repo "$repo"
gh secret set APK_KEY_PASSWORD --repo "$repo"
gh auth logout --hostname github.com
```

パスワードとエイリアスは対話入力です。別の場所にキーストアを保管している場合は `keystore` を変更します。登録後、**Actions → Release APK → Run workflow** を実行し、公開されたReleaseに `cat-break.apk` があることを確認してください。

## 計測の挙動

- ホームや別のアプリに切り替えたとき、または画面が消灯したときに計測をリセットします。対象アプリを開き直すと、新しく計測を始めます。
- 通知パネルを開いたことを検知すると計測を一時停止し、対象アプリに戻ったことを検知すると残り時間から再開します。たとえば上限が1分で20秒使った時点で通知パネルを開くと、戻ってから残り40秒です。
- 計測中の時間はメモリに保持します。対象アプリ、上限時間、監視のオン・オフは端末内に保存します。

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
- RobolectricでAndroid 16を模擬し、通知パネル、別アプリへの切り替え、消灯、監視オフ、猫画面のボタンのタップと長押しを検証します。端末が通知パネルの開閉イベントを実際に送るかは実機で確認します。[CatPauseServiceTest.kt](app/src/test/java/app/catpause/CatPauseServiceTest.kt)
