# AniPulse 開發路線圖

此文件反映目前規劃，不代表功能已完成或承諾特定發布日期。

## 已有程式模組
- [x] Kotlin / Jetpack Compose Android 專案
- [x] 動漫資料來源整合模組
- [x] RSS / Torznab 訂閱模組
- [x] Magnet URI 與 Torrent Bencode 解析器
- [x] Room 本機資料層
- [x] qBittorrent WebUI 與 Aria2 JSON-RPC 整合模組
- [x] Firebase Authentication / Firestore / Firebase AI 整合程式碼
- [x] 部分解析器與 Firestore Rules 測試

## 專案完善工作
- [x] 專案首頁、貢獻指南與安全政策
- [x] Gradle Wrapper
- [x] GitHub Actions 基礎建置與測試流程
- [x] Firestore Rules Emulator 測試流程
- [x] Dependabot 設定
- [ ] CI 在 GitHub 上實際成功執行
- [ ] 完整 Android 實機測試與操作截圖
- [ ] Firebase 正式專案設定及端到端驗證
- [ ] 統一 Android namespace、applicationId 與品牌識別（需先確認 Firebase OAuth／發行狀態）
- [ ] 決定正式 License 與貢獻授權政策
- [ ] 建立第一個可供使用者安裝的 Release
- [ ] 完成隱私權政策與資料安全揭露

只有在 CI、實機測試、Firebase 權限檢查及發布簽署設定完成後，才會將版本標記為穩定版。
