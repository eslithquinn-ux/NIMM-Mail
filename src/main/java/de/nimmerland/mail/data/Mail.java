package de.nimmerland.mail.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One letter in a player's mailbox. Items are stored on the mail itself until the
 * recipient claims them, so offline delivery is just "write it into their box".
 */
public final class Mail {
    public static final int MAX_ITEMS = 9;
    public static final int MAX_SUBJECT = 48;
    public static final int MAX_BODY = 600;
    /** One attachment slot holds up to this many of an item; claiming hands them out in normal stacks. */
    public static final int MAX_STACK = 999;

    /** Saves a stack of any size: vanilla's item codec refuses counts above 99, so the count is kept beside it. */
    public static net.minecraft.nbt.Tag saveStack(ItemStack s, HolderLookup.Provider regs) {
        CompoundTag t = (CompoundTag) s.copyWithCount(1).save(regs);
        t.putInt("nimm_count", s.getCount());
        return t;
    }

    public static java.util.Optional<ItemStack> loadStack(CompoundTag t, HolderLookup.Provider regs) {
        java.util.Optional<ItemStack> s = ItemStack.parse(regs, t);
        if (t.contains("nimm_count")) s.ifPresent(st -> st.setCount(Math.max(1, t.getInt("nimm_count"))));
        return s;
    }

    /** Gives a stack in normal vanilla stack sizes; whatever doesn't fit lands at the player's feet in normal stacks. */
    public static void giveSplit(net.minecraft.world.entity.player.Player p, ItemStack stack, boolean dropRest) {
        ItemStack rest = stack.copy();
        while (!rest.isEmpty()) {
            ItemStack part = rest.split(Math.max(1, rest.getMaxStackSize()));
            if (!p.getInventory().add(part) || !part.isEmpty()) {
                rest.grow(part.getCount());
                break;
            }
        }
        stack.setCount(rest.getCount());
        if (dropRest) {
            while (!rest.isEmpty()) p.drop(rest.split(Math.max(1, rest.getMaxStackSize())), false);
            stack.setCount(0);
        }
    }

    public final long id;
    /** null for system/server mail (console). */
    public final UUID sender;
    public final String senderName;
    public final String subject;
    public final String body;
    public final long sentAt;
    /** true when an operator sent it as a mass mail (shown with a special badge). */
    public final boolean broadcast;
    public final List<ItemStack> items;
    public boolean read;

    public Mail(long id, UUID sender, String senderName, String subject, String body, long sentAt,
                boolean broadcast, List<ItemStack> items, boolean read) {
        this.id = id;
        this.sender = sender;
        this.senderName = senderName;
        this.subject = subject;
        this.body = body;
        this.sentAt = sentAt;
        this.broadcast = broadcast;
        this.items = new ArrayList<>(items);
        this.read = read;
    }

    public boolean hasUnclaimedItems() {
        for (ItemStack s : items) if (!s.isEmpty()) return true;
        return false;
    }

    public void compactItems() {
        items.removeIf(ItemStack::isEmpty);
    }

    // ---------- NBT (save file) ----------

    public CompoundTag save(HolderLookup.Provider regs) {
        CompoundTag t = new CompoundTag();
        t.putLong("id", id);
        if (sender != null) t.putUUID("sender", sender);
        t.putString("senderName", senderName);
        t.putString("subject", subject);
        t.putString("body", body);
        t.putLong("sentAt", sentAt);
        t.putBoolean("broadcast", broadcast);
        t.putBoolean("read", read);
        ListTag list = new ListTag();
        for (ItemStack s : items) {
            if (!s.isEmpty()) list.add(saveStack(s, regs));
        }
        t.put("items", list);
        return t;
    }

    public static Mail load(CompoundTag t, HolderLookup.Provider regs) {
        List<ItemStack> items = new ArrayList<>();
        ListTag list = t.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            // parse() keeps going if an item's mod was removed: that stack is skipped, the mail survives.
            loadStack(list.getCompound(i), regs).ifPresent(items::add);
        }
        return new Mail(
                t.getLong("id"),
                t.hasUUID("sender") ? t.getUUID("sender") : null,
                t.getString("senderName"),
                t.getString("subject"),
                t.getString("body"),
                t.getLong("sentAt"),
                t.getBoolean("broadcast"),
                items,
                t.getBoolean("read"));
    }

    // ---------- network ----------

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeLong(id);
        buf.writeBoolean(sender != null);
        if (sender != null) UUIDUtil.STREAM_CODEC.encode(buf, sender);
        buf.writeUtf(senderName, 64);
        buf.writeUtf(subject, MAX_SUBJECT * 4);
        buf.writeUtf(body, MAX_BODY * 4);
        buf.writeLong(sentAt);
        buf.writeBoolean(broadcast);
        buf.writeBoolean(read);
        List<ItemStack> nonEmpty = items.stream().filter(s -> !s.isEmpty()).toList();
        buf.writeVarInt(nonEmpty.size());
        for (ItemStack s : nonEmpty) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s);
    }

    public static Mail read(RegistryFriendlyByteBuf buf) {
        long id = buf.readLong();
        UUID sender = buf.readBoolean() ? UUIDUtil.STREAM_CODEC.decode(buf) : null;
        String senderName = buf.readUtf(64);
        String subject = buf.readUtf(MAX_SUBJECT * 4);
        String body = buf.readUtf(MAX_BODY * 4);
        long sentAt = buf.readLong();
        boolean broadcast = buf.readBoolean();
        boolean read = buf.readBoolean();
        int n = Math.min(buf.readVarInt(), MAX_ITEMS);
        NonNullList<ItemStack> items = NonNullList.create();
        for (int i = 0; i < n; i++) items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        return new Mail(id, sender, senderName, subject, body, sentAt, broadcast, items, read);
    }
}
