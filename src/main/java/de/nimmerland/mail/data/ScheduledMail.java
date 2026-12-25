package de.nimmerland.mail.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A mail an operator queued for later. Recipients are resolved when it goes out, so with
 * targets == null ("everyone") members who joined in the meantime get it too.
 */
public final class ScheduledMail {
    public static final int ONCE = 0, DAILY = 1, WEEKLY = 2;
    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    public final long id;
    public final UUID creator;
    public final String creatorName;
    public final String subject;
    public final String body;
    public final List<ItemStack> items;
    /** null = everyone known to the server at delivery time. */
    public final List<UUID> targets;
    public final int repeat;
    /** true = an operator queued it (delivered as STAFF mail, copies per recipient). */
    public final boolean staff;
    public long nextAt;

    public ScheduledMail(long id, UUID creator, String creatorName, String subject, String body,
                         List<ItemStack> items, List<UUID> targets, int repeat, long nextAt, boolean staff) {
        this.id = id;
        this.creator = creator;
        this.creatorName = creatorName;
        this.subject = subject;
        this.body = body;
        this.items = new ArrayList<>(items);
        this.targets = targets == null ? null : new ArrayList<>(targets);
        this.repeat = repeat;
        this.nextAt = nextAt;
        this.staff = staff;
    }

    public long periodMs() {
        return repeat == DAILY ? DAY_MS : repeat == WEEKLY ? 7 * DAY_MS : 0;
    }

    /** Moves nextAt past 'now'. Missed runs while the server was off are skipped (sent once, not N times). */
    public void advance(long now) {
        long p = periodMs();
        if (p <= 0) return;
        while (nextAt <= now) nextAt += p;
    }

    public CompoundTag save(HolderLookup.Provider regs) {
        CompoundTag t = new CompoundTag();
        t.putLong("id", id);
        if (creator != null) t.putUUID("creator", creator);
        t.putString("creatorName", creatorName);
        t.putString("subject", subject);
        t.putString("body", body);
        t.putInt("repeat", repeat);
        t.putLong("nextAt", nextAt);
        t.putBoolean("staff", staff);
        ListTag it = new ListTag();
        for (ItemStack s : items) if (!s.isEmpty()) it.add(Mail.saveStack(s, regs));
        t.put("items", it);
        if (targets != null) {
            ListTag tl = new ListTag();
            for (UUID u : targets) {
                CompoundTag c = new CompoundTag();
                c.putUUID("id", u);
                tl.add(c);
            }
            t.put("targets", tl);
        }
        return t;
    }

    public static ScheduledMail load(CompoundTag t, HolderLookup.Provider regs) {
        List<ItemStack> items = new ArrayList<>();
        ListTag it = t.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < it.size(); i++) Mail.loadStack(it.getCompound(i), regs).ifPresent(items::add);
        List<UUID> targets = null;
        if (t.contains("targets")) {
            targets = new ArrayList<>();
            ListTag tl = t.getList("targets", Tag.TAG_COMPOUND);
            for (int i = 0; i < tl.size(); i++) targets.add(tl.getCompound(i).getUUID("id"));
        }
        return new ScheduledMail(t.getLong("id"), t.hasUUID("creator") ? t.getUUID("creator") : null,
                t.getString("creatorName"), t.getString("subject"), t.getString("body"),
                items, targets, t.getInt("repeat"), t.getLong("nextAt"), !t.contains("staff") || t.getBoolean("staff"));
    }
}
