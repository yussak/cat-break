# APKの署名設定

自動配布は、インストール済みのAPKを署名した鍵を使います。Codex CloudでこれまでのAPKを署名したキーストアは `/workspace/work/toolchain/android-user/debug.keystore` にあります。アクセスを制限した場所にバックアップしてください。

GitHubの **Settings → Secrets and variables → Actions → New repository secret** で、現在のキーストアに対応する4件を登録します。

| Secret | 現在の値 |
| --- | --- |
| `APK_KEYSTORE_BASE64` | 既存の `debug.keystore` を改行なしでBase64化した内容 |
| `APK_KEYSTORE_PASSWORD` | `android` |
| `APK_KEY_ALIAS` | `androiddebugkey` |
| `APK_KEY_PASSWORD` | `android` |

Bitwardenは値やバックアップの保管に使えます。Bitwardenで新しいパスワードを生成して使う場合は、同じ署名鍵を新しいパスワードでキーストアに保存し直し、そのファイルと対応する値を登録します。

キーストアがあるマシンでGitHub CLIを使うと、Base64化した値を画面に出さずに直接登録できます。対象リポジトリのSecretsを管理できるGitHubアカウントでログインします。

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

パスワードとエイリアスは対話入力です。キーストアが別の場所にある場合は `keystore` を変更します。登録後は **Actions → Release APK → Run workflow** を実行します。

Actionsは、署名証明書のSHA-256が既存のAPKと一致することを確認してから公開します。現在の証明書の指紋は `65dc504a8cbdc031ddec608eccf7dcfece77631fea4097bf00d42be66caf3002` です。
