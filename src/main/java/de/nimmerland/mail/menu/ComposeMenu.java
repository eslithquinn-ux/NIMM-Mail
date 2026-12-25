package de.nimmerland.mail.menu;

import de.nimmerland.mail.NimmMail;
import de.nimmerland.mail.data.Mail;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The "write a letter" menu: 9 attachment slots + the player's inventory. Attached items
 * live in a server-side container, so the client can never invent items; anything left in
 * the slots when the screen closes goes back to the player (like a crafting table).
 */
public class ComposeMenu extends AbstractContainerMenu {
    public static final int ATTACH_X = 11, ATTACH_Y = 148;
    public static final int INV_X = 70, INV_Y = 190;

    public final SimpleContainer attachments = new SimpleContainer(Mail.MAX_ITEMS) {
        @Override
        public int getMaxStackSize() { return Mail.MAX_STACK; }
        @Override
        public int getMaxStackSize(ItemStack stack) { return Mail.MAX_STACK; }
    };
    public final boolean operator;
    public final List<String> knownNames;
    public final String prefillRecipient;
    public final String prefillSubject;

    /** Client constructor (data comes from the server's open packet). */
    public ComposeMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readBoolean(), readNames(buf), buf.readUtf(64), buf.readUtf(256));
    }

    public ComposeMenu(int id, Inventory inv, boolean operator, List<String> knownNames,
                       String prefillRecipient, String prefillSubject) {
        super(NimmMail.COMPOSE_MENU.get(), id);
        this.operator = operator;
        this.knownNames = knownNames;
        this.prefillRecipient = prefillRecipient;
        this.prefillSubject = prefillSubject;

        for (int i = 0; i < Mail.MAX_ITEMS; i++) {
            addSlot(new Slot(attachments, i, ATTACH_X + i * 18, ATTACH_Y) {
                // a mail slot stacks the same item up to 999 (claiming hands them back in normal stacks)
                @Override
                public int getMaxStackSize() { return Mail.MAX_STACK; }
                @Override
                public int getMaxStackSize(ItemStack stack) { return Mail.MAX_STACK; }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    private static List<String> readNames(RegistryFriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 10000);
        List<String> names = new ArrayList<>(n);
        for (int i = 0; i < n; i++) names.add(buf.readUtf(64));
        return names;
    }

    public static void writeOpenData(RegistryFriendlyByteBuf buf, boolean operator, List<String> names,
                                     String recipient, String subject) {
        buf.writeBoolean(operator);
        buf.writeVarInt(names.size());
        for (String n : names) buf.writeUtf(n, 64);
        buf.writeUtf(recipient, 64);
        buf.writeUtf(subject, 256);
    }

    /** Takes the attached stacks out of the menu (server side, on send). */
    public List<ItemStack> takeAttachments() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < attachments.getContainerSize(); i++) {
            ItemStack s = attachments.removeItemNoUpdate(i);
            if (!s.isEmpty()) out.add(s);
        }
        attachments.setChanged();
        broadcastChanges();
        return out;
    }

    public List<ItemStack> peekAttachments() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < attachments.getContainerSize(); i++) {
            ItemStack s = attachments.getItem(i);
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int attachEnd = Mail.MAX_ITEMS;
        if (index < attachEnd) {
            if (!moveItemStackTo(stack, attachEnd, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(stack, 0, attachEnd, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // Give back anything still attached in normal stacks (dropped at their feet if they disconnected or are full).
        if (player.level().isClientSide) return;
        boolean gone = !player.isAlive() || (player instanceof net.minecraft.server.level.ServerPlayer sp && sp.hasDisconnected());
        for (int i = 0; i < attachments.getContainerSize(); i++) {
            ItemStack s = attachments.removeItemNoUpdate(i);
            if (s.isEmpty()) continue;
            if (gone) while (!s.isEmpty()) player.drop(s.split(Math.max(1, s.getMaxStackSize())), false);
            else Mail.giveSplit(player, s, true);
        }
    }
}
