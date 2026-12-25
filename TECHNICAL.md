# Technical notes

All settings, how mail is stored, performance, changelog and build.
For normal use, the [README](README.md) is enough.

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
