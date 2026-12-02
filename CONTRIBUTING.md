# 貢獻指南

感謝你對 AniPulse 有興趣。歡迎回報問題、提出改善建議或協助測試。

## 回報問題
1. 先搜尋現有 Issues，避免重複回報。
2. 使用 Bug Report 範本。
3. 描述 Android 版本、裝置型號、App 版本及重現步驟。
4. 移除帳號、Token、私人網址及其他個人資料後，再附上必要日誌。

## 提交程式碼
1. Fork Repository，從 main 建立功能分支。
2. 保持修改範圍明確，避免混入無關格式調整。
3. 為解析器、資料驗證及重要商業邏輯新增或更新測試。
4. 本機執行：
   - ./gradlew :app:testDebugUnitTest
   - ./gradlew :app:assembleDebug
   - 如有修改 Firestore Rules，執行 npm run test:firestore
5. 提交 Pull Request，說明動機、修改內容、測試結果及可能風險。

## 程式碼原則
- 優先使用 Kotlin 官方慣例與既有專案架構。
- 不提交金鑰、Token、簽署檔、真實使用者資料或本機設定。
- 不加入未經授權的第三方內容或程式碼。
- 避免在日誌輸出密碼、Authorization Header、完整 Magnet URI 或私人訂閱網址。
- 新增依賴前請說明用途、授權及維護狀態。

## 授權狀態
AniPulse 尚未選定正式 License。提交貢獻前請確認你有權提供該內容；在作者公布正式授權與貢獻政策前，不應將本專案視為已授予一般開源再散布權。
