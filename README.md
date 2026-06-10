# SafeKid Parental Control System

SafeKid is a complete, lightweight parental control system. It is composed of:
1. **Android Application**: Installs on the child's Android phone. Runs in the background, monitoring heartbeats, location, keystrokes, active applications, notifications, and contacts.
2. **Discord Bot + Express Server**: Acts as the command-and-control center. Parents configure a dedicated Discord server, and the bot routes real-time telemetry to specific channels and receives control commands via slash commands.

---

## Part 1 — Android App Setup & Build

### 1. Server Configuration
Before building the APK, configure the connection settings so the app knows where to send data:
1. Open the file `app/src/main/res/raw/config.json`.
2. Set the `serverUrl` to your server's IP address (including port 3000), and define a unique `childId`:
   ```json
   {
     "serverUrl": "http://<YOUR_SERVER_IP>:3000",
     "childId": "MyChildPhone"
   }
   ```
   *Note: If testing on an Android Emulator with the server running on the same host machine, you can use `http://10.0.2.2:3000`.*

### 2. Building the APK
Build the debug APK using the Gradle Wrapper from your command line:
```cmd
cd C:\Users\User\AndroidStudioProjects\SafeKid
.\gradlew.bat assembleDebug
```
The compiled APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## Part 2 — Discord Bot & Server Setup

### 1. Create the Discord Server & Channels
1. Create a new, private Discord Server.
2. Create **7 text channels** with these names (or names of your choice):
   - `#status` — For online/offline alerts.
   - `#keystrokes` — For all typed keystrokes.
   - `#app-activity` — For app open logs.
   - `#notifications` — For intercepted notifications.
   - `#location` — For GPS updates with Google Maps links.
   - `#contacts` — For contacts dump listings.
   - `#commands` — For entering slash commands and receiving confirmations.

### 2. Discord Developer Configuration
1. Go to the [Discord Developer Portal](https://discord.com/developers/applications).
2. Create a new Application called **SafeKid**.
3. Under the **Bot** tab:
   - Click **Reset Token** and copy the bot token.
   - Enable **Message Content Intent** and **Guild Members Intent** under Privileged Gateway Intents.
4. Invite the bot to your server:
   - Go to **OAuth2** -> **URL Generator**.
   - Select the `bot` and `applications.commands` scopes.
   - Under Bot Permissions, select: *Read Messages/View Channels*, *Send Messages*, *Embed Links*.
   - Copy the generated URL and open it in your browser to invite the bot to your Discord Server.

### 3. Server Configuration (`.env`)
1. Create a file named `.env` in the root folder (or copy `.env.example`).
2. Fill in the credentials and right-click each of your created channels in Discord to **Copy Channel ID** (requires Discord Developer Mode enabled):
   ```env
   DISCORD_TOKEN=your_copied_bot_token
   DISCORD_GUILD_ID=your_discord_server_id
   PORT=3000

   # Channel IDs for Routing Events
   CHANNEL_STATUS=status_channel_id
   CHANNEL_KEYSTROKES=keystrokes_channel_id
   CHANNEL_APP_ACTIVITY=app_activity_channel_id
   CHANNEL_NOTIFICATIONS=notifications_channel_id
   CHANNEL_LOCATION=location_channel_id
   CHANNEL_CONTACTS=contacts_channel_id
   CHANNEL_COMMANDS=command_responses_channel_id
   ```

### 4. Running the Companion Server
To run the server, install Node dependencies and launch the process:
```bash
npm install
npm start
```
The server will start listening for events on port `3000` and connect the Discord bot.

---

## Part 3 — Deploying & Granting Android Permissions

Install the APK on the child's device. Upon opening the app, you will see a setup dashboard detailing the status of the required background privileges. Click the corresponding button on each card to be taken directly to the settings screen:

### 1. Contacts Access
- **Why**: Required to retrieve the initial contacts list and on-demand dumps.
- **How**: Click "Grant" and allow the contacts permission popup.

### 2. Location Tracking
- **Why**: Required to periodically fetch live location in the background.
- **How**: Click "Grant". On Android 10+, you must click into the system location permission screen for SafeKid and select **"Allow all the time"** to ensure background access.

### 3. Keystroke Logging (Accessibility Service)
- **Why**: Captures text typed in other apps.
- **How**: Click "Enable". Locate **SafeKid Keystroke Monitor** under "Downloaded services" or "Accessibility Services", toggle it **ON**, and accept the dialog.

### 4. Notification Listener Service
- **Why**: Intercepts notifications from messaging apps (e.g., WhatsApp, Discord).
- **How**: Click "Enable". Toggle **SafeKid Notification Listener** to **ON** and approve.

### 5. App Usage Stats Access
- **Why**: Detects when the user opens or switches foreground apps.
- **How**: Click "Enable". Locate **SafeKid** in the list and toggle "Allow usage tracking" to **ON**.

Once all settings are enabled, click **"Start Protection Service"** to start the foreground service. A persistent notification will appear in the status bar: *"SafeKid Protection Active"*.

---

## Part 4 — Discord Slash Commands

All command interactions are performed in the `#commands` channel:

| Command | Action |
|---------|--------|
| `/status` | View all registered child devices and their online status |
| `/keystroke on/off` | Remotely toggle keystroke logging ON/OFF |
| `/notification on/off` | Remotely toggle notification monitoring ON/OFF |
| `/location` | Request live GPS location (result appears in `#location`) |
| `/contacts` | Request an instant contacts dump (result appears in `#contacts`) |
| `/keylog` | Show last 20 keystrokes of the child from database |
| `/applog` | Show last 20 apps opened by child from database |
| `/notiflog` | Show last 20 notifications received from database |
| `/help` | Display commands help list |
