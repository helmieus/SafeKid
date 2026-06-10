require('dotenv').config();
const express = require('express');
const { Client, GatewayIntentBits, EmbedBuilder, REST, Routes, SlashCommandBuilder } = require('discord.js');
const low = require('lowdb');
const FileSync = require('lowdb/adapters/FileSync');

// Database initialization
const adapter = new FileSync('db.json');
const db = low(adapter);
db.defaults({
    devices: {},
    commandQueue: {},
    keystrokes: [],
    appLogs: [],
    notifications: []
}).write();

// Express app setup
const app = express();
app.use(express.json());
const PORT = process.env.PORT || 3000;

// Discord client setup
const client = new Client({
    intents: [
        GatewayIntentBits.Guilds,
        GatewayIntentBits.GuildMessages
    ]
});

// Setup slash commands specifications
const commands = [
    new SlashCommandBuilder()
        .setName('status')
        .setDescription('Show all registered child devices and online/offline status'),
    new SlashCommandBuilder()
        .setName('keystroke')
        .setDescription('Toggle keystroke logging')
        .addSubcommand(sub => sub
            .setName('on')
            .setDescription('Enable keystroke logging')
            .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')))
        .addSubcommand(sub => sub
            .setName('off')
            .setDescription('Disable keystroke logging')
            .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)'))),
    new SlashCommandBuilder()
        .setName('notification')
        .setDescription('Toggle notification monitoring')
        .addSubcommand(sub => sub
            .setName('on')
            .setDescription('Enable notification monitoring')
            .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')))
        .addSubcommand(sub => sub
            .setName('off')
            .setDescription('Disable notification monitoring')
            .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)'))),
    new SlashCommandBuilder()
        .setName('location')
        .setDescription('Request current GPS location')
        .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')),
    new SlashCommandBuilder()
        .setName('contacts')
        .setDescription('Request contacts from child phone')
        .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')),
    new SlashCommandBuilder()
        .setName('keylog')
        .setDescription('Show last 20 keystrokes')
        .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')),
    new SlashCommandBuilder()
        .setName('applog')
        .setDescription('Show last 20 apps opened by child')
        .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')),
    new SlashCommandBuilder()
        .setName('notiflog')
        .setDescription('Show last 20 notifications received')
        .addStringOption(opt => opt.setName('childid').setDescription('Child device ID (optional if only 1 child)')),
    new SlashCommandBuilder()
        .setName('help')
        .setDescription('List all available commands')
].map(cmd => cmd.toJSON());

// Register slash commands on Discord connection
client.once('ready', async () => {
    console.log(`Discord bot logged in as ${client.user.tag}`);
    const rest = new REST({ version: '10' }).setToken(process.env.DISCORD_TOKEN);
    try {
        console.log('Registering application guild slash commands...');
        await rest.put(
            Routes.applicationGuildCommands(client.user.id, process.env.DISCORD_GUILD_ID),
            { body: commands }
        );
        console.log('Slash commands registered successfully.');
    } catch (error) {
        console.error('Failed to register commands:', error);
    }
});

// Helper: Send message to dedicated environment channels
function sendEmbedToChannel(channelEnvKey, embed) {
    const channelId = process.env[channelEnvKey];
    if (!channelId) {
        console.warn(`Channel environment key ${channelEnvKey} is not defined in .env.`);
        return;
    }
    const channel = client.channels.cache.get(channelId);
    if (!channel) {
        console.warn(`Channel ID ${channelId} (from ${channelEnvKey}) was not found in Discord cache.`);
        return;
    }
    channel.send({ embeds: [embed] }).catch(err => {
        console.error(`Failed to send message to channel ${channelId}:`, err);
    });
}

// Custom Alerts functions
function sendStatusAlert(childId, isOnline, timestamp) {
    const embed = new EmbedBuilder()
        .setTitle(isOnline ? "🟢 SafeKid Alert" : "🔴 SafeKid Alert")
        .setColor(isOnline ? 0x00C689 : 0xFF6B72)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "Status", value: isOnline ? "ONLINE" : "OFFLINE", inline: true },
            { name: "Last seen", value: new Date(timestamp).toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_STATUS", embed);
}

function sendKeystrokeAlert(childId, appName, text, timestamp) {
    const embed = new EmbedBuilder()
        .setTitle("⌨️ Keystroke Captured")
        .setColor(0x6C5DD3)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "App", value: appName, inline: true },
            { name: "Typed", value: text, inline: false },
            { name: "Time", value: new Date(timestamp).toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_KEYSTROKES", embed);
}

function sendAppOpenAlert(childId, appName, packageName, timestamp) {
    const embed = new EmbedBuilder()
        .setTitle("📱 App Opened")
        .setColor(0x00C689)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "App", value: `${appName} (${packageName})`, inline: false },
            { name: "Time", value: new Date(timestamp).toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_APP_ACTIVITY", embed);
}

function sendNotificationAlert(childId, appName, title, body, timestamp) {
    const embed = new EmbedBuilder()
        .setTitle("🔔 Notification Received")
        .setColor(0xFFB74D)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "From", value: appName, inline: true },
            { name: "Title", value: title || "*(No Title)*", inline: false },
            { name: "Message", value: body || "*(No Text)*", inline: false },
            { name: "Time", value: new Date(timestamp).toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_NOTIFICATIONS", embed);
}

function sendLocationAlert(childId, lat, lng, accuracy, timestamp) {
    const mapsUrl = `https://maps.google.com/?q=${lat},${lng}`;
    const embed = new EmbedBuilder()
        .setTitle("📍 Location Update")
        .setColor(0x4DB6AC)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "Coordinates", value: `${lat}, ${lng}`, inline: true },
            { name: "Accuracy", value: `${accuracy}m`, inline: true },
            { name: "🗺️ Google Maps Link", value: `[Open in Google Maps](${mapsUrl})`, inline: false },
            { name: "Time", value: new Date(timestamp).toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_LOCATION", embed);
}

function sendContactsAlert(childId, contacts, timestamp) {
    const totalCount = contacts.length;
    const itemsPerPage = 20;
    const embeds = [];

    for (let i = 0; i < totalCount; i += itemsPerPage) {
        const page = contacts.slice(i, i + itemsPerPage);
        let listText = "";
        page.forEach((c, index) => {
            listText += `${i + index + 1}. **${c.name}** — ${c.phone || "No number"}\n`;
        });

        const embed = new EmbedBuilder()
            .setTitle("👥 Contacts Dump")
            .setColor(0x78909C)
            .addFields(
                { name: "Child", value: childId, inline: true },
                { name: "Total", value: `${totalCount} contacts`, inline: true },
                { name: "Contacts List", value: listText || "No contacts found", inline: false }
            )
            .setTimestamp();
        embeds.push(embed);
    }

    const channelId = process.env.CHANNEL_CONTACTS;
    if (!channelId) return;
    const channel = client.channels.cache.get(channelId);
    if (!channel) return;

    embeds.forEach(embed => {
        channel.send({ embeds: [embed] }).catch(err => console.error("Error sending contact page:", err));
    });
}

function sendAckAlert(childId, commandId) {
    // Make command ID readable
    let cmdLabel = commandId.toUpperCase();
    if (cmdLabel.includes('_')) {
        const parts = cmdLabel.split('_');
        // If it ends with timestamp, drop it
        if (!isNaN(parts[parts.length - 1])) {
            parts.pop();
        }
        cmdLabel = parts.join(' ');
    }

    const embed = new EmbedBuilder()
        .setTitle("✅ Command Acknowledged")
        .setColor(0x00C689)
        .addFields(
            { name: "Child", value: childId, inline: true },
            { name: "Command Executed", value: cmdLabel, inline: true },
            { name: "Acknowledge Time", value: new Date().toLocaleString(), inline: false }
        )
        .setTimestamp();
    sendEmbedToChannel("CHANNEL_COMMANDS", embed);
}

// Express Routes for Client interaction
app.post('/data', (req, res) => {
    const payload = req.body;
    const { event, childId, timestamp } = payload;

    if (!childId) {
        return res.status(400).json({ error: "Missing childId" });
    }

    console.log(`Received event: ${event} from ${childId}`);

    // Update child record, handle online transitions
    const devicePath = `devices.${childId}`;
    const device = db.get(devicePath).value() || {
        childId,
        lastSeen: new Date().toISOString(),
        isOnline: false,
        keystrokeEnabled: true,
        notifEnabled: true
    };

    const prevOnline = device.isOnline;
    device.lastSeen = timestamp || new Date().toISOString();
    device.isOnline = true;
    db.set(devicePath, device).write();

    if (!prevOnline) {
        sendStatusAlert(childId, true, device.lastSeen);
    }

    // Process event data
    switch (event) {
        case 'heartbeat':
            // Handled above via status update
            break;

        case 'keystroke':
            const keystrokes = db.get('keystrokes').value() || [];
            keystrokes.push(payload);
            if (keystrokes.length > 100) keystrokes.shift();
            db.set('keystrokes', keystrokes).write();

            sendKeystrokeAlert(childId, payload.appName, payload.text, payload.timestamp);
            break;

        case 'app_open':
            const appLogs = db.get('appLogs').value() || [];
            appLogs.push(payload);
            if (appLogs.length > 100) appLogs.shift();
            db.set('appLogs', appLogs).write();

            sendAppOpenAlert(childId, payload.appName, payload.app, payload.timestamp);
            break;

        case 'notification':
            const notifications = db.get('notifications').value() || [];
            notifications.push(payload);
            if (notifications.length > 100) notifications.shift();
            db.set('notifications', notifications).write();

            sendNotificationAlert(childId, payload.appName, payload.title, payload.body, payload.timestamp);
            break;

        case 'location':
            sendLocationAlert(childId, payload.lat, payload.lng, payload.accuracy, payload.timestamp);
            break;

        case 'contacts':
            // Contacts update
            db.set(`devices.${childId}.contacts`, payload.contacts).write();
            sendContactsAlert(childId, payload.contacts, payload.timestamp);
            break;

        default:
            console.warn(`Unhandled event type: ${event}`);
    }

    res.sendStatus(200);
});

app.get('/commands', (req, res) => {
    const { childId } = req.query;
    if (!childId) {
        return res.status(400).json({ error: "Missing childId" });
    }

    // Return pending commands list
    const queue = db.get(`commandQueue.${childId}`).value() || [];
    res.json(queue);
});

app.post('/commands/ack', (req, res) => {
    const { childId, commandId } = req.body;
    if (!childId || !commandId) {
        return res.status(400).json({ error: "Missing childId or commandId" });
    }

    let queue = db.get(`commandQueue.${childId}`).value() || [];
    queue = queue.filter(cmd => cmd.id !== commandId);
    db.set(`commandQueue.${childId}`, queue).write();

    sendAckAlert(childId, commandId);
    res.sendStatus(200);
});

// Periodic offline checker
setInterval(() => {
    const devices = db.get('devices').value() || {};
    const now = Date.now();
    for (const childId in devices) {
        const dev = devices[childId];
        if (dev.isOnline && now - new Date(dev.lastSeen).getTime() > 120000) {
            db.set(`devices.${childId}.isOnline`, false).write();
            sendStatusAlert(childId, false, dev.lastSeen);
        }
    }
}, 30000);

// Helper: Resolve child ID for slash command interaction
function resolveChildId(interaction) {
    const passedId = interaction.options.getString('childid');
    if (passedId) {
        return passedId;
    }

    const devices = db.get('devices').value() || {};
    const keys = Object.keys(devices);
    
    if (keys.length === 0) {
        interaction.reply({ content: "❌ No child devices registered in database yet. Launch the SafeKid app on the device first.", ephemeral: true });
        return null;
    }
    if (keys.length === 1) {
        return keys[0];
    }

    interaction.reply({ content: `❌ Multiple children found. Please specify childid option. Available: ${keys.join(', ')}`, ephemeral: true });
    return null;
}

// Discord Interaction Router
client.on('interactionCreate', async interaction => {
    if (!interaction.isChatInputCommand()) return;

    const { commandName } = interaction;

    if (commandName === 'status') {
        const devices = db.get('devices').value() || {};
        const keys = Object.keys(devices);
        
        if (keys.length === 0) {
            return interaction.reply({ content: "No devices registered yet." });
        }

        const embed = new EmbedBuilder()
            .setTitle("📱 Child Devices Status")
            .setColor(0x6C5DD3)
            .setTimestamp();

        keys.forEach(k => {
            const dev = devices[k];
            const statusText = dev.isOnline ? "🟢 ONLINE" : "🔴 OFFLINE";
            embed.addFields({
                name: dev.childId,
                value: `Status: **${statusText}**\nLast Seen: ${new Date(dev.lastSeen).toLocaleString()}`,
                inline: false
            });
        });

        await interaction.reply({ embeds: [embed] });
    }

    else if (commandName === 'keystroke') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const sub = interaction.options.getSubcommand();
        const cmdName = sub === 'on' ? 'KEYSTROKE_ON' : 'KEYSTROKE_OFF';
        const cmdId = `keystroke_${sub}_${Date.now()}`;

        // Append to command queue
        const queue = db.get(`commandQueue.${childId}`).value() || [];
        queue.push({ id: cmdId, command: cmdName });
        db.set(`commandQueue.${childId}`, queue).write();

        await interaction.reply({ content: `✅ Command **${cmdName}** queued for child **${childId}**.` });
    }

    else if (commandName === 'notification') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const sub = interaction.options.getSubcommand();
        const cmdName = sub === 'on' ? 'NOTIFICATION_ON' : 'NOTIFICATION_OFF';
        const cmdId = `notification_${sub}_${Date.now()}`;

        // Append to command queue
        const queue = db.get(`commandQueue.${childId}`).value() || [];
        queue.push({ id: cmdId, command: cmdName });
        db.set(`commandQueue.${childId}`, queue).write();

        await interaction.reply({ content: `✅ Command **${cmdName}** queued for child **${childId}**.` });
    }

    else if (commandName === 'location') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const cmdId = `get_location_${Date.now()}`;
        const queue = db.get(`commandQueue.${childId}`).value() || [];
        queue.push({ id: cmdId, command: 'GET_LOCATION' });
        db.set(`commandQueue.${childId}`, queue).write();

        await interaction.reply({ content: `📍 Live Location request queued for child **${childId}**. Output will show in location channel.` });
    }

    else if (commandName === 'contacts') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const cmdId = `get_contacts_${Date.now()}`;
        const queue = db.get(`commandQueue.${childId}`).value() || [];
        queue.push({ id: cmdId, command: 'GET_CONTACTS' });
        db.set(`commandQueue.${childId}`, queue).write();

        await interaction.reply({ content: `👥 Contacts dump request queued for child **${childId}**. Output will show in contacts channel.` });
    }

    else if (commandName === 'keylog') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const keystrokes = db.get('keystrokes').value() || [];
        const logs = keystrokes.filter(log => log.childId === childId).slice(-20);

        if (logs.length === 0) {
            return interaction.reply({ content: `No keystroke history found in database for child **${childId}**.` });
        }

        const embed = new EmbedBuilder()
            .setTitle(`⌨️ Keystroke History: ${childId}`)
            .setColor(0x6C5DD3)
            .setTimestamp();

        let desc = "";
        logs.forEach((log, idx) => {
            desc += `**${idx + 1}.** [${log.appName}] \`${log.text}\` - *${new Date(log.timestamp).toLocaleTimeString()}*\n`;
        });

        embed.setDescription(desc);
        await interaction.reply({ embeds: [embed] });
    }

    else if (commandName === 'applog') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const appLogs = db.get('appLogs').value() || [];
        const logs = appLogs.filter(log => log.childId === childId).slice(-20);

        if (logs.length === 0) {
            return interaction.reply({ content: `No app usage history found in database for child **${childId}**.` });
        }

        const embed = new EmbedBuilder()
            .setTitle(`📱 App Usage History: ${childId}`)
            .setColor(0x00C689)
            .setTimestamp();

        let desc = "";
        logs.forEach((log, idx) => {
            desc += `**${idx + 1}.** **${log.appName}** (\`${log.app}\`) - *${new Date(log.timestamp).toLocaleTimeString()}*\n`;
        });

        embed.setDescription(desc);
        await interaction.reply({ embeds: [embed] });
    }

    else if (commandName === 'notiflog') {
        const childId = resolveChildId(interaction);
        if (!childId) return;

        const notifications = db.get('notifications').value() || [];
        const logs = notifications.filter(log => log.childId === childId).slice(-20);

        if (logs.length === 0) {
            return interaction.reply({ content: `No notification history found in database for child **${childId}**.` });
        }

        const embed = new EmbedBuilder()
            .setTitle(`🔔 Notification History: ${childId}`)
            .setColor(0xFFB74D)
            .setTimestamp();

        let desc = "";
        logs.forEach((log, idx) => {
            desc += `**${idx + 1}.** From **${log.appName}** - *${log.title}*: ${log.body} - *${new Date(log.timestamp).toLocaleTimeString()}*\n`;
        });

        embed.setDescription(desc);
        await interaction.reply({ embeds: [embed] });
    }

    else if (commandName === 'help') {
        const embed = new EmbedBuilder()
            .setTitle("📚 SafeKid Commands Help")
            .setColor(0x6C5DD3)
            .setDescription("Here is the list of available slash commands in `#commands`:")
            .addFields(
                { name: "`/status`", value: "Show registered child devices & online/offline status" },
                { name: "`/keystroke <on|off> [childId]`", value: "Enable/disable keystroke logging for child" },
                { name: "`/notification <on|off> [childId]`", value: "Enable/disable notification interceptor" },
                { name: "`/location [childId]`", value: "Request live location (results in location channel)" },
                { name: "`/contacts [childId]`", value: "Request contacts dump (results in contacts channel)" },
                { name: "`/keylog [childId]`", value: "Show last 20 keystrokes of child" },
                { name: "`/applog [childId]`", value: "Show last 20 apps opened by child" },
                { name: "`/notiflog [childId]`", value: "Show last 20 notifications received" }
            )
            .setTimestamp();

        await interaction.reply({ embeds: [embed] });
    }
});

// Start API Server
app.listen(PORT, () => {
    console.log(`HTTP Event receiver server running on port ${PORT}`);
});

// Start Discord Bot client
if (process.env.DISCORD_TOKEN) {
    client.login(process.env.DISCORD_TOKEN).catch(err => {
        console.error("Failed to login to Discord:", err);
    });
} else {
    console.error("DISCORD_TOKEN is missing in environment variables!");
}
