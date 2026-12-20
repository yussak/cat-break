# cat break のレイヤー構成

Android が生成する `MainActivity`、`UsageMonitorService`、`UpdateInstallReceiver` と XML から参照する `HoldButton` は、既存のクラス名を維持するため `app.catpause` に置きます。Activity と Service で各層の実装を組み合わせます。

| パッケージ | 担当 |
| --- | --- |
| `domain` | `MonitorStateMachine` が対象アプリの切り替えを判定し、アプリごとの `UsageSession` が利用時間と休憩終了時刻を保持します。 |
| `application` | `MonitorUseCase` がイベントを処理し、判定結果を `BreakOverlay` に伝えます。監視開始条件、設定と更新取得のインターフェースもここに置きます。 |
| `infrastructure` | Android の利用イベントの読み取り、SharedPreferences への保存、GitHub からの APK 取得とインストールを担当します。 |
| `presentation` | 猫の表示、残り時間の描画、長押し操作の受付、更新カードの表示を担当します。 |

## アーキテクチャ構成図

矢印は各レイヤーがやり取りする指示やデータの流れを示します。

```mermaid
flowchart TB
    ENTRY["【Android エントリーポイント】<br/><br/>MainActivity：設定画面<br/>UsageMonitorService：常駐監視サービス"]

    P["【Presentation Layer】<br/>プレゼンテーション層<br/>━━━━━━━━━━━━━━━━━━<br/>CatOverlayController：猫の表示・非表示<br/>UpdateCard：アップデート画面"]

    A["【Application Layer】<br/>アプリケーション層<br/>━━━━━━━━━━━━━━━━━━<br/>MonitorUseCase：監視処理の制御<br/>BreakOverlay：猫の表示指示<br/>SettingsRepository：設定の読み書きの窓口<br/>AppUpdateSource：更新情報取得の窓口"]

    D["【Domain Layer】<br/>ドメイン層<br/>━━━━━━━━━━━━━━━━━━<br/>MonitorStateMachine：状態遷移・休憩判定<br/>UsageSession：利用時間・休憩時間の管理"]

    I["【Infrastructure Layer】<br/>インフラストラクチャ層<br/>━━━━━━━━━━━━━━━━━━<br/>UsageEventReader：利用イベント取得<br/>PausePreferences：設定の保存・読込<br/>GitHubUpdates：APK取得<br/>UpdateInstaller：APKインストール"]

    OS["Android OS"]
    DB[("SharedPreferences")]
    GH["GitHub Releases"]

    ENTRY -->|画面の生成・管理| P
    ENTRY -->|監視開始・定期実行| A
    ENTRY -->|利用状況・設定の取得| I
    P -->|更新情報の取得依頼| A
    A -->|猫の表示・非表示を指示| P
    A -->|利用時間の計算・制限判定を依頼| D
    D -->|休憩の要否・残り時間を返す| A
    A -->|設定の保存・更新情報の取得を依頼| I
    I -->|利用状況の照会・APKインストール| OS
    I -->|設定の読み書き| DB
    I -->|最新版の確認・ダウンロード| GH
```

## 監視の流れ

次の図は、対象アプリが上限に達して猫が表示されるまでの処理です。イベントがない回も `tick` を呼ぶため、同じ画面を開いたままでも利用時間を判定できます。

```mermaid
sequenceDiagram
    participant S as UsageMonitorService
    participant R as UsageEventReader
    participant U as MonitorUseCase
    participant M as MonitorStateMachine
    participant C as CatOverlayController

    S->>U: configure（アプリごとの上限秒数）
    loop 約1秒ごと
        S->>R: read（端末時刻、起動後の経過時間）
        loop 取得したイベントごと
            R->>U: onEvent（イベント、発生時刻）
            U->>M: accept（イベント、発生時刻、上限）
            M-->>U: 表示を維持、または非表示
            opt 非表示の指示があった場合
                U->>C: hide（猫を取り除く）
            end
        end
        R-->>S: 観測時刻
        S->>U: tick（観測時刻、現在時刻）
        U->>M: tick（観測時刻、現在時刻、上限）
        alt 上限に到達、または休憩中のアプリが前面にある
            M-->>U: Visible（休憩の残り時間）
            U->>C: show（猫を表示、または残り時間を更新）
        else 表示を終了
            M-->>U: Hidden
            U->>C: hide（猫を取り除く）
        else 同じアプリ内の短い画面遷移
            M-->>U: Unchanged（表示を維持）
        end
    end
```

1. Service は監視開始時と設定変更時に対象アプリと上限秒数を読み込みます。設定から外れたアプリのセッションは破棄します。
2. `UsageEventReader` は OS のイベント時刻を端末起動後の経過時間に換算し、発生順に `MonitorUseCase` へ渡します。初回の履歴は前面アプリの特定だけに使います。
3. `MonitorStateMachine` は待機中・計測中・一時停止中の状態を切り替えます。休憩はアプリごとに進むため、別アプリの計測中にも継続します。
4. Service がイベントを読み終えたら `tick` を呼びます。記録の遅れを考慮して利用時間は観測時刻で判定し、休憩の5分間は現在時刻から数えます。
5. `CatOverlayController` は表示中の猫を維持して残り時間を更新します。長押しが成立したら監視側に通知してホームを開きます。

`domain` と `application` は Android API に依存しません。時刻やアプリ切り替えの境界条件は [MonitorUseCaseTest](../app/src/test/java/app/catpause/MonitorUseCaseTest.kt) で、OS イベントから画面表示までの連携は [UsageMonitorServiceTest](../app/src/test/java/app/catpause/UsageMonitorServiceTest.kt) で確認できます。
