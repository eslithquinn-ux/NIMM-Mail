package de.nimmerland.mail;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server config: world/serverconfig/nimm_mail-server.toml (or defaultconfigs/). */
public final class MailConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue OP_LEVEL;
    public static final ModConfigSpec.IntValue MAILBOX_LIMIT;
    public static final ModConfigSpec.IntValue PLAYER_COOLDOWN_SECONDS;
    public static final ModConfigSpec.BooleanValue PLAYERS_CAN_ATTACH_ITEMS;
    public static final ModConfigSpec.BooleanValue LOG_TO_FILE;
    public static final ModConfigSpec.IntValue SYNC_LIMIT;
    public static final ModConfigSpec.IntValue PLAYER_MAX_SCHEDULED;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCKED_ITEMS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("mail");
        OP_LEVEL = b.comment("Permission level needed for operator features (mass mail to all/chosen players,",
                        "items copied to every recipient, no cooldown, mailbox limit ignored). 2 = normal /op.")
                .defineInRange("operatorPermissionLevel", 2, 0, 4);
        MAILBOX_LIMIT = b.comment("Max mails a player's mailbox can hold. Normal players can't send to a full box.",
                        "Operator mail is always delivered.")
                .defineInRange("mailboxLimit", 150, 10, 5000);
        PLAYER_COOLDOWN_SECONDS = b.comment("Seconds a normal player must wait between two sent mails (spam guard).")
                .defineInRange("playerCooldownSeconds", 10, 0, 3600);
        PLAYERS_CAN_ATTACH_ITEMS = b.comment("Whether normal players may attach items. Operators always can.")
                .define("playersCanAttachItems", true);
        BLOCKED_ITEMS = b.comment("Item ids normal players may not mail, e.g. [\"minecraft:bedrock\"]. Operators are exempt.")
                .defineListAllowEmpty("blockedItems", List.of(), () -> "", o -> o instanceof String);
        LOG_TO_FILE = b.comment("Write every sent mail (sender, recipients, items) to logs/nimm-mail.log for staff.")
                .define("logToFile", true);
        PLAYER_MAX_SCHEDULED = b.comment("How many scheduled (send-later) mails a normal player may have pending at once. 0 = players can't schedule.",
                        "Players can only schedule one-off letters to one person; repeats and mass mail stay operator-only.")
                .defineInRange("playerMaxScheduled", 5, 0, 100);
        SYNC_LIMIT = b.comment("How many of the newest mails are sent to the client's inbox screen at once.")
                .defineInRange("inboxSyncLimit", 120, 20, 1000);
        b.pop();
        SPEC = b.build();
    }

    private MailConfig() {}
}
