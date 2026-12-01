# 安全政策

## 支援狀態
AniPulse 目前處於開發階段，尚未發布穩定版。安全修補將優先針對 main 分支處理。

## 回報安全漏洞
請使用 GitHub Repository 的 Private vulnerability reporting（若已啟用），或透過 GitHub 個人檔案聯絡維護者。請勿在公開 Issue、討論區或截圖中張貼可直接利用的漏洞細節、真實帳密、Token 或私人資料。

回報內容請盡可能包含受影響版本或 Commit、影響範圍、可重現步驟及可能的緩解方式。

## 專案安全注意事項
- 不要提交 google-services.json、.env、App Check Debug Token、簽署金鑰或服務帳戶憑證。
- 遠端下載器若使用 HTTP，憑證可能遭同網路中的第三方攔截；建議 HTTPS 或可信任 VPN。
- 不要將 qBittorrent／Aria2 管理介面直接暴露至公網。
- Firebase Security Rules 必須在正式部署前測試。
- 安全問題修復前，請勿公開分享可利用的攻擊細節。
