# NIMM Mail

In-game mail for **Nimmerland SMP** (NeoForge 1.21.1). Send letters and items to any member,
online or offline, straight from a custom UI. No mailbox block, no walking anywhere.

Install on **server and client** (it ships in the Nimmerland modpack). Players with an outdated
pack can still join; `/nimmail` just tells them to update.

## For players

| How | What |
|---|---|
| Press **N** (rebindable: Controls → NIMM Mail) or type `/nimmail` | Open your mailbox |
| `/nimmail send [player]` | Write a letter (optionally to that player) |
| `/nimmail scheduled` | Your letters waiting to go out |

- **Mailbox:** letters on the left, the open letter on the right. A sparkle marks unread letters, a parcel
  icon means items are waiting, and STAFF / SERVER letters wear a matching tag. Buttons: Claim, Reply, Delete
  for the open letter; New mail, Claim all, Clear read, Scheduled and Done along the bottom.
- Long letters wrap and scroll (mouse wheel). Long names and subjects end in "…" instead of
  spilling out of the window.
- **Writing:** type a name (suggestions include offline members, Tab to accept), subject and message,
  then drop items into the 9 attachment slots. Each slot stacks the same item up to **999**; claiming hands them
  out in normal stacks (overflow stays in the mail). Items leave your inventory with the letter.
  Pressing Back returns anything still in the slots.
- Claiming puts items in your inventory in normal stacks (a 999 slot becomes 15 × 64 + 39). If your
  inventory is full, the rest stays in the letter, nothing is lost.
- A letter with unclaimed items can't be deleted.
- **Send later:** fill in *Send at* (e.g. `24.12. 18:00` or `+2h`, your own time zone) to schedule a
  letter to one person, like a birthday gift. Items wait safely inside the letter until it goes out.
  Up to 5 pending per player (`playerMaxScheduled`); see or cancel them under **Scheduled** in your
  mailbox or with `/nimmail scheduled`. Cancelling gives the items back.
- You get a pop-up + chat message when mail arrives, and a reminder on login if you have unread mail.

## For operators (permission level 2 by default)

- **All: ON** button in the compose screen sends to every member who ever joined, online or offline.
  Each player gets their **own copy** of the attached items (great for maintenance rewards).
- Or type several names separated by commas to mail a chosen group (each gets a copy).
- **Scheduled mass mail:** like players, but also to everyone or a group, with optional repeat (daily / weekly).
  Accepted formats (your own time zone): `18:00`, `24.12. 18:00`, `24.12.2026 18:00`,
  `2026-12-24 18:00`, `+30m`, `+2h`, `+1d`. "Everyone" is resolved when it goes out, so members
  who joined in the meantime get it too. If the server was off at the time, it is sent once on startup
  (missed repeats are not spammed).
- The **Scheduled** button shows ops every pending mail (players only see their own);
  Cancel gives the queued items back to whoever cancels.
- Ops can mail themselves and skip the cooldown and mailbox limit.

### Admin commands

| Command | What |
|---|---|
| `/nimmail admin sendall "<subject>" <message>` | Text mail to everyone (works from the console, sender "Nimmerland") |
| `/nimmail admin sendallhand "<subject>" <message>` | Same, plus a copy of the item stack in your hand for everyone |
| `/nimmail admin scheduled` | Open the scheduled mail list |
| `/nimmail admin players` | List every member the mod knows (possible recipients) |

## Config

`world/serverconfig/nimm_mail-server.toml` (copy to `defaultconfigs/` to preset it):

| Key | Default | Meaning |
|---|---|---|
| `operatorPermissionLevel` | 2 | Level needed for mass/scheduled mail |
| `mailboxLimit` | 150 | Max letters per box; players can't send to a full box (op mail always arrives) |
| `playerCooldownSeconds` | 10 | Spam guard between two player mails |
| `playersCanAttachItems` | true | Turn off to make player mail text-only |
| `blockedItems` | [] | Item ids players may not mail, e.g. `["minecraft:bedrock"]` |
| `logToFile` | true | Every mail (sender, recipients, items) goes to `logs/nimm-mail.log` |
| `playerMaxScheduled` | 5 | Pending send-later letters per player (0 = staff-only) |
| `inboxSyncLimit` | 120 | Newest letters shown in the UI at once |

## Data & safety

- Everything is stored in `world/data/nimm_mail.dat` (mailboxes, known players, scheduled mail).
- Known players come from everyone who logs in plus the existing `playerdata/` files on first start,
  so members who haven't been online since the mod was added can still be mailed.
- Attached items live in a server-side container while you write, so the client can never create items.
  Closing the screen returns them in normal stacks (disconnecting drops them at your feet). If an item's
  mod is removed later, only that stack is dropped from the letter.
- Stacks above 99 are saved with their count stored beside the item (vanilla's item format stops at 99),
  so a 999 slot survives restarts.
- All packet handling is wrapped so a bad packet is logged instead of crashing the server.

## Performance

- The server only does work when someone sends, opens or claims mail. Scheduled mail is checked once
  every 5 seconds (100 ticks) with a quick time comparison per pending letter.
- No mixins, no per-tick packets. The inbox syncs only the newest `inboxSyncLimit` letters.
- The client wraps a letter once when you open it and reuses that, so the UI doesn't re-measure text every frame.

## Changelog

- **0.4.0-alpha** – Symmetric, centred layout (same 8px margin on every side, button rows fill the width
  exactly, centred inventory, aligned compose fields). Attachment slots stack up to 999 of the same item;
  claiming, cancelling and closing give normal stacks back.
- **0.3.1-alpha** – Text always fits: NIMM Mail wraps letters itself, clips the letter area, and shortens
  long names, subjects, pop-ups and buttons with "…".
- **0.3.0-alpha** – Players can schedule one-off letters to one person (max 5 pending).
- **0.2.0-alpha** – Celestial Nimmerland UI with Wish colours and custom pixel sprites.
- **0.1.0-alpha** – First release: UI mailbox, offline delivery, operator mass and scheduled mail.

## Build

```
gradle build   # -> build/libs/nimm-mail-<version>.jar
```

MIT licensed.
