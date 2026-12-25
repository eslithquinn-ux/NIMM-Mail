<p align="center">
  <img src="src/main/resources/nimm_mail_icon.png" alt="NIMM Mail icon" width="128">
</p>

# NIMM Mail

Send letters and items to anyone on the server, online or offline. No mailbox block needed.

`0.4.0-alpha` · `Minecraft 1.21.1` · `NeoForge 21.1` · `Client + server`

## For players

Press **N** or type `/nimmail` to open your mailbox. You can change the key under Controls → NIMM Mail.

- **Read:** pick a letter on the left. A sparkle means unread, a parcel means there are items inside.
- **Claim:** takes the items out. If your inventory is full, the rest stays safely in the letter.
- **Write:** choose *New mail*, type a name, subject and message, and put items in the 9 slots. Each slot holds up to **999** of the same item.
- **Send later:** fill in *Send at*, for example `24.12. 18:00` or `+2h`, in your own time zone. You can have 5 letters waiting. Cancel them under *Scheduled* to get the items back.

You get a message when mail arrives, and a reminder when you log in with unread mail.

## For operators

- Switch on **All** while writing to send a letter to everyone who ever joined. Each player gets their **own copy** of the items.
- Type several names with commas between them to mail a group.
- Scheduled mail can also go to everyone, and repeat daily or weekly.

| Command | What it does |
|---|---|
| `/nimmail admin sendall "<subject>" <message>` | Letter to everyone, also from the console |
| `/nimmail admin sendallhand "<subject>" <message>` | The same, plus a copy of the item in your hand |
| `/nimmail admin scheduled` | See and cancel waiting mail |
| `/nimmail admin players` | List everyone you can mail |

## Install

1. Download the newest `.jar` from [Releases](https://github.com/eslithquinn-ux/NIMM-Mail/releases).
2. Put it in the `mods` folder of the server **and** of every player. Players without the current version can still join, but can't open the mailbox.

You can change limits, the cooldown and blocked items in `world/serverconfig/nimm_mail-server.toml`. [All settings](TECHNICAL.md#config)

[Technical notes and changelog](TECHNICAL.md) · [Licence (MIT)](LICENSE)
