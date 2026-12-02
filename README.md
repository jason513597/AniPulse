# AniPulse

> 探索動漫世界，讓技術與創意持續進化。 ✦

AniPulse 是一款以 Kotlin 與 Jetpack Compose 開發的 Android 動漫探索及個人資源管理應用程式。專案包含動漫資料查詢、RSS／Torznab 訂閱、Magnet URI 與 Torrent 中繼資料解析、個人收藏、AI 助手，以及 qBittorrent／Aria2 遠端下載器整合模組。

**目前狀態：開發中（In Development）**  
**最低系統：** Android 7.0（API 24）

> 功能說明代表原始碼中有相應模組，不代表所有第三方服務均已完成設定或通過實機驗證。本專案尚未發布穩定版。

## 功能概覽

| 模組 | 說明 |
|---|---|
| 動漫探索 | Bangumi 與 Internet Archive 資料來源整合 |
| 資源解析 | Magnet URI、BTIH、Torrent Bencode 中繼資料解析 |
| 訂閱管理 | RSS、Torznab 來源與關鍵字規則 |
| 遠端下載器 | qBittorrent WebUI、Aria2 JSON-RPC |
| 個人收藏 | Room 本機資料庫、收藏及解析紀錄 |
| AI 助手 | Firebase AI / Gemini 整合（需自行配置 Firebase） |
| 雲端同步 | Firebase Authentication、Cloud Firestore（需自行配置 Firebase） |
| 背景工作 | WorkManager 與追番監控相關模組 |

AniPulse 目前整合的是外部下載器管理，不代表已內建完整 BitTorrent 傳輸引擎。

## 技術堆疊

Kotlin · Jetpack Compose · Material 3 · AndroidX · ViewModel · Navigation Compose · Kotlin Coroutines · WorkManager · Room · DataStore · Retrofit · OkHttp · Moshi · Firebase Authentication · Cloud Firestore · Firebase AI · Gradle Kotlin DSL · KSP

## 系統需求

- Android Studio（支援專案目前 Android Gradle Plugin 的版本）
- JDK 17 或更新版本
- Android SDK Platform 36（目前設定 compileSdk 36，extension level 1）
- Gradle Wrapper（已附於 Repository）

## 取得原始碼

~~~bash
git clone https://github.com/jason513597/AniPulse.git
cd AniPulse
~~~

## 建置與測試

Linux / macOS：

~~~bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
~~~

Windows PowerShell：

~~~powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
~~~

Debug APK 輸出於 app/build/outputs/apk/debug/app-debug.apk。

執行 Firestore Security Rules 測試需要 Node.js 22+ 與 npm：

~~~bash
npm install
npm run test:firestore
~~~

第一次執行可能需要下載 Firebase Emulator。

## Firebase 設定

Firebase 登入、雲端同步與 AI 不是免設定的雲端服務。請建立自己的 Firebase 專案，並依照 [Firebase 設定指南](docs/FIREBASE_SETUP.md) 配置：

1. Android App 與 google-services.json。
2. Authentication 登入提供者。
3. 專案使用的 Cloud Firestore database。
4. Firestore Security Rules。
5. Firebase AI 模型、地區與 App Check 設定。

不要將服務帳戶私鑰、Debug App Check Token、簽署金鑰、密碼或其他機密資料提交至 Git。用戶端 Firebase 設定中的部分識別資訊不是伺服器端秘密；真正的存取控制必須由 Security Rules、App Check 與服務端權限完成。

## 安全與網路注意事項

- 遠端下載器網址由使用者自行設定。若使用 HTTP，帳號密碼及 Token 可能以未加密方式傳輸；優先使用 HTTPS，或只在可信任的區域網路／VPN 中連線。
- 不要把 qBittorrent、Aria2 管理介面直接暴露到公網。
- 部署 Firestore Rules 前請執行 Emulator 測試。
- Android Auto Backup 目前關閉，以避免備份帶走本機敏感設定。
- 發現安全漏洞請參閱 [SECURITY.md](SECURITY.md)，不要在公開 Issue 張貼憑證或可利用細節。

## 著作權與合法使用

AniPulse 是通用的 Android 資訊探索、資料解析及個人資源管理技術專案。使用者必須遵守所在地法律、第三方服務條款及內容權利人的授權條件。僅使用自己有權存取、下載或分享的內容。搜尋結果、索引、Tracker 或可取得的 Magnet URI 不代表內容已獲得授權。

**技術上可取得，不代表法律上已獲授權。**

## 授權聲明（License）

AniPulse 尚未選定正式軟體授權，Repository 尚未提供 LICENSE 文件。公開可檢視原始碼不代表授予複製、修改、散布或商業使用權利。請勿假設本專案採用 MIT、Apache-2.0、GPL 或其他開源授權。

## 開發進度與貢獻

- 開發路線圖：[ROADMAP.md](ROADMAP.md)
- 更新紀錄：[CHANGELOG.md](CHANGELOG.md)
- 貢獻指南：[CONTRIBUTING.md](CONTRIBUTING.md)
- 發布檢查：[docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md)

## 開發者與支持專案

**未來の小行星** · Independent Android Developer

- GitHub：[jason513597](https://github.com/jason513597)
- BobaMe：[支持 AniPulse 開發](https://jason513597.bobaboba.me)
- vocus：待加入

贊助屬自願支持，將用於開發、測試、維護及相關成本。

---

**AniPulse — 探索動漫世界，讓技術與創意持續進化。** ✨
