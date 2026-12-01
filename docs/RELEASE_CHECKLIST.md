# 發布檢查清單

在建立 GitHub Release 或提供 APK 前，逐項確認：

## 建置與測試
- [ ] GitHub Actions Android build 成功。
- [ ] Unit tests 成功。
- [ ] Firestore Rules Emulator tests 成功。
- [ ] Debug 與 Release variant 均可建置。
- [ ] 在最低支援 Android API 24 裝置或 Emulator 測試。
- [ ] 在目前 Android 穩定版本測試。

## Firebase 與安全
- [ ] Firebase Authentication 登入及登出正常。
- [ ] Firestore 使用正確的 database ID。
- [ ] Firestore Rules 已部署且通過跨帳號隔離測試。
- [ ] App Check 正式 Provider 驗證成功。
- [ ] APK 不含 Debug Token、私人金鑰或服務帳戶憑證。
- [ ] 遠端下載器 HTTPS／VPN 與 HTTP 風險提示清楚。
- [ ] 隱私權政策與資料安全揭露已準備。

## 發布資訊
- [ ] 更新 versionCode / versionName。
- [ ] 更新 CHANGELOG.md。
- [ ] 附上真實裝置截圖與已知限制。
- [ ] 確認正式 License 與第三方依賴授權。
- [ ] 使用正式 Release keystore 簽署，並安全備份金鑰。
- [ ] 確認簽署金鑰與既有發布身分一致。
