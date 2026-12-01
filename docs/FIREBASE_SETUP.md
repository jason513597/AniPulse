# Firebase 設定指南

AniPulse 的 Firebase 整合需要你自己的 Firebase 專案。請勿把私人憑證放入 Git。

## 1. 建立 Android App
1. 在 Firebase Console 建立或選擇專案。
2. 註冊 Android App。
3. Android package name 必須與目前 Gradle 的 applicationId 完全一致。
4. 下載 google-services.json，放入 app/ 目錄。
5. 確認 google-services.json 不會被 Git 追蹤。

目前 Repository 的 Android namespace 與 applicationId 尚有歷史命名差異；不要只為了美化名稱而直接更改 applicationId，否則會影響 Firebase Android App 註冊、Google Sign-In OAuth 與既有安裝更新路徑。

## 2. Authentication
在 Firebase Console 啟用應用程式實際使用的登入提供者，並依 Google Sign-In 官方文件完成 OAuth 設定。測試登入必須使用已授權的測試帳號。

## 3. Cloud Firestore
應用程式目前使用自訂 Firestore database ID，設定值位於 app/src/main/res/values/firebase_applet_config.xml。請確認該 database ID 已在 Firebase 專案中建立，並與 Firebase Console 中的資料庫一致。

部署規則前先檢視 firestore.rules。部署後請使用測試帳號驗證：
- 未登入使用者無法讀寫。
- 使用者只能讀寫自己的 users/{uid} 路徑。
- 不允許跨使用者讀取、修改或刪除。
- 欄位、型別及長度限制符合預期。

## 4. Firebase App Check
Debug 與正式版本使用不同 Provider。Debug Token 僅供開發測試，絕不可提交到 Git 或放入公開 Issue。正式環境必須在 Firebase Console 註冊正確的 App Check Provider，並確認實機驗證成功。

Repository 中的 reCAPTCHA site key 是用戶端設定值，不等同伺服器秘密；仍需確認網域與 Firebase 專案設定相符。

## 5. Firebase AI
Firebase AI 功能需在 Firebase 專案啟用相應服務、模型與可用地區。模型可用性、計費及額度以 Google 官方控制台為準。

## 6. 本機 Firestore Rules 測試
需要 Node.js 22+、npm 及可下載 Firebase Emulator 的網路環境：

~~~bash
npm install
npm run test:firestore
~~~

Emulator 使用 firebase.json 中設定的連接埠。若本機連接埠已被占用，請先停止其他 Emulator，再執行測試。
