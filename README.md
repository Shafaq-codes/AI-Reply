# AI Reply Keyboard (Android Phone & Tablet + Stateless Backend)

A privacy-first AI Reply keyboard that learns your texting style locally on your device over 3 days, suggests replies on your custom keyboard, and optionally auto-replies to Instagram messages.

## Project Structure

- `backend/` — Stateless FastAPI server (`POST /api/v1/suggest`, `POST /api/v1/style-profile`). Stores zero chat logs.
- `android/` — Kotlin Android Studio project (`AiReplyKeyboardService`, `ChatNotificationListenerService`, `LocalChatStore`, `MainActivity`).

## 1. Run the Backend (On Your Laptop)

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
copy .env.example .env
# Add your GEMINI_API_KEY (or GROQ_API_KEY / OPENAI_API_KEY) in .env
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

*(Even without an API key, it runs in demo-fallback mode so you can test the keyboard UI immediately.)*

## 2. Run on Your Android Tablet

1. Open the `android/` folder in **Android Studio**.
2. Connect your Android tablet via USB (or Wi-Fi debugging) and click **Run**.
3. Open **AI Reply Keyboard** on your tablet:
   - Tap **1. Enable AI Reply Keyboard** → toggle ON.
   - Tap **2. Select AI Reply Keyboard**.
   - Tap **3. Grant Notification Listener Access** → toggle ON.
   - Tap **Open Instagram Notification Settings** and make sure Instagram notifications are **ON** (and inside Instagram: *Settings → Notifications → Messages & Calls → ON*).
   - Set **Server URL** to `http://<YOUR_LAPTOP_LOCAL_IP>:8000` (if both are on the same Wi-Fi).
4. Chat normally for 3 days (or 50+ replies) so it learns your style locally, then test suggestions and Auto-Reply!
