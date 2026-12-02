# 台中公車 App（Android）

台中市公車即時到站查詢的原生 Android App。Kotlin ＋ Jetpack Compose，
**直連台中市公車官網的 GraphQL 端點，不需要任何後端或 API Key**，只要有網路就能用。

> 非官方 App；資料來自台中市政府「台中公車即時動態資訊」網站
> （<https://citybus.taichung.gov.tw/>）。僅供個人通勤查詢使用，請勿大量爬取。

[![Build APK](https://github.com/NateYeh/taichung_bus/actions/workflows/build.yml/badge.svg)](https://github.com/NateYeh/taichung_bus/actions/workflows/build.yml)

## 功能

| 分頁 | 內容 |
| --- | --- |
| 附近 | 取得 GPS 後列出方圓 800 公尺內的站牌（Haversine 排序），點進去是該站所有路線的到站板 |
| 路線 | 全部 397 條路線搜尋（編號／起訖地名），可切換去程／返程，逐站顯示到站時間與線上車輛數 |
| 收藏 | **自訂列表**（可新增／改名／刪除／排序），收藏單位是「路線 × 站牌 × 方向」，直接顯示幾分後到站 |

- 到站板每 15 秒、路線頁與收藏頁每 15～20 秒自動更新，離開頁面即停止。
- 到站狀態：`N 分`、`進站中`（0–1 分）、`08:52`＋`依班表`（僅班表時間）、`未發車`、`停駛`、`今日未營運`。
- 站牌 ↔ 路線可互相點進，返回鍵逐層退回。
- 深色模式跟隨系統（Android 12 以上用動態取色）。
- 只有一個 Activity、無廣告、無追蹤、無網路以外的權限。

## 安裝

- 到 [Releases](https://github.com/NateYeh/taichung_bus/releases) 下載最新的 `taichung-bus-x.y.apk`，
  允許「安裝未知來源」即可安裝；同一簽章可直接覆蓋更新。
- 只想要最新開發版：從 GitHub Actions 的 artifact 取得（保留 90 天）。

## 建置

需求：JDK 17+、Android SDK（platform 35、build-tools 35）、`local.properties` 指向 SDK。

```bash
git clone git@github.com:NateYeh/taichung_bus.git
cd taichung_bus
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew assembleDebug     # 開發用（debug 簽章）
./gradlew assembleRelease   # 簽章版；沒有 keystore.properties 時會退回 debug 簽章
```

輸出：`app/build/outputs/apk/release/app-release.apk`（不進版控，發佈時上傳到 Release）

### 發佈

```bash
./gradlew assembleRelease
sh scripts/release.sh          # 版本號取自 versionName，自動開 tag、建 Release、上傳 APK
```

發佈腳本需要 GitHub token（fine-grained PAT，權限只有 Contents: Read and write）：
放在 `~/.config/taichung_bus/github_pat`，或用 `GITHUB_TOKEN` 環境變數傳入。

### 簽章

`keystore.properties`（**不進版控**，請放在 repo 根目錄）：

```properties
storeFile=/絕對路徑/release.jks
storePassword=…
keyAlias=taichungbus
keyPassword=…
```

沒有這個檔案時會用 debug 金鑰簽章，可以建置與安裝，但**換簽章後無法覆蓋安裝舊版**，
正式發佈請固定使用同一把金鑰。

本專案由作者（`NateYeh`）維護與發佈，**簽章金鑰不公開**，因此非作者無法產生可覆蓋安裝的更新。
要改功能請自行 fork：記得把 `app/build.gradle.kts` 的 `applicationId` 改成自己的
（例如 `com.yourname.taichungbus`），並用自己產生的金鑰簽章，這樣才能與官方版並存在同一台手機。
也請保留原授權與出處連結（MIT）。

## 專案結構

```
app/src/main/java/com/nate/taichungbus/
├── MainActivity.kt          # 單一 Activity（Compose）
├── data/
│   ├── Models.kt            # 路線／站牌／站序／到站資料
│   ├── CityBusApi.kt        # 官方 GraphQL 客戶端（HttpURLConnection，無第三方網路套件）
│   ├── BusRepository.kt     # 記憶體快取、附近站牌、收藏到站時間
│   └── FavStore.kt          # 自訂收藏列表（SharedPreferences）
├── util/LocationHelper.kt   # 定位（LocationManager，不依賴 Google Play Services）
└── ui/                      # 三個分頁＋站牌到站板＋路線詳情
```

實作重點：

- **一次抓全部站牌**：`stations(lang: "zh")` 約 6,000 筆，快取 6 小時；附近站牌與搜尋都在本機算。
- **到站板合併查詢**：GraphQL 別名欄位可一次查多條路線，切塊（12 條／批）併發（上限 3）。
- **快取**：路線／站牌 6 小時、站牌經過路線 1 小時、到站 8 秒，避免輪詢打爆官方端點。
- **官方 `orderNo` 有跳號**（部分班次不停靠），畫面顯示連續序號，比對仍用 `orderNo`。
- 查詢失敗重試 3 次（指數退避），logcat tag：`CityBusApi`／`BusRepository`。

## 已知限制

- 官方端點非公開 API，欄位可能變動；缺欄位時會記錄警告並以預設值顯示。
- 站牌只有班表時間時（`etas` 為空、`comeTime` 有值）顯示 `08:52 依班表`，不是即時預估。
- 定位需要 `ACCESS_FINE_LOCATION`；拒絕後仍可用搜尋。

## 授權

[MIT](LICENSE)
