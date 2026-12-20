# cat break のレイヤー構成

Android が生成する `MainActivity`、`UsageMonitorService`、`UpdateInstallReceiver` と XML から参照する `HoldButton` は、既存のクラス名を維持するため `app.catpause` に置きます。Activity と Service で各層の実装を組み合わせます。

| パッケージ | 担当 |
| --- | --- |
| `domain` | `MonitorStateMachine` が対象アプリの切り替えを判定し、アプリごとの `UsageSession` が利用時間と休憩終了時刻を保持します。 |
| `application` | `MonitorUseCase` がイベントを処理し、判定結果を `BreakOverlay` に伝えます。監視開始条件、設定と更新取得のインターフェースもここに置きます。 |
| `infrastructure` | Android の利用イベントの読み取り、SharedPreferences への保存、GitHub からの APK 取得とインストールを担当します。 |
| `presentation` | 猫の表示、残り時間の描画、長押し操作の受付、更新カードの表示を担当します。 |

## 監視の流れ

1. Service は監視開始時と設定変更時に対象アプリと上限秒数を読み込みます。設定から外れたアプリのセッションは破棄します。
2. `UsageEventReader` は OS のイベント時刻を端末起動後の経過時間に換算し、発生順に `MonitorUseCase` へ渡します。初回の履歴は前面アプリの特定だけに使います。
3. `MonitorStateMachine` は待機中・計測中・一時停止中の状態を切り替えます。休憩はアプリごとに進むため、別アプリの計測中にも継続します。
4. Service がイベントを読み終えたら `tick` を呼びます。記録の遅れを考慮して利用時間は観測時刻で判定し、休憩の5分間は現在時刻から数えます。
5. `CatOverlayController` は表示中の猫を維持して残り時間を更新します。長押しが成立したら監視側に通知してホームを開きます。

`domain` と `application` は Android API に依存しません。時刻やアプリ切り替えの境界条件は [MonitorUseCaseTest](../app/src/test/java/app/catpause/MonitorUseCaseTest.kt) で、OS イベントから画面表示までの連携は [UsageMonitorServiceTest](../app/src/test/java/app/catpause/UsageMonitorServiceTest.kt) で確認できます。
