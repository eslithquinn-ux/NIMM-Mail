package de.nimmerland.mail;

import com.mojang.authlib.GameProfile;
import de.nimmerland.mail.data.Mail;
import de.nimmerland.mail.data.MailStorage;
import de.nimmerland.mail.data.ScheduledMail;
import de.nimmerland.mail.menu.ComposeMenu;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** All server-side mail logic. Everything runs on the server thread. */
public final class MailService {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<UUID, Long> lastSend = new HashMap<>();
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private MailService() {}

    public static boolean isOperator(ServerPlayer p) {
        return p.hasPermissions(MailConfig.OP_LEVEL.get());
    }

    public static boolean hasMod(ServerPlayer p, CustomPacketPayload.Type<?> type) {
        return p.connection.hasChannel(type);
    }

    // ---------------- known players (for offline recipients) ----------------

    /** On server start: learn every player that has a playerdata file, so offline members can be mailed. */
    public static void seedKnownPlayers(MinecraftServer server) {
        MailStorage store = MailStorage.get(server);
        GameProfileCache cache = server.getProfileCache();
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (cache == null || !Files.isDirectory(dir)) return;
        int added = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.dat")) {
            for (Path f : ds) {
                String n = f.getFileName().toString();
                UUID id;
                try {
                    id = UUID.fromString(n.substring(0, n.length() - 4));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (store.knownPlayers().containsKey(id)) continue;
                Optional<GameProfile> gp = cache.get(id);
                if (gp.isPresent()) {
                    store.rememberPlayer(id, gp.get().getName());
                    added++;
                }
            }
        } catch (IOException e) {
            LOG.warn("[NIMM Mail] Could not scan playerdata for known players", e);
        }
        if (added > 0) LOG.info("[NIMM Mail] Learned {} offline players from playerdata", added);
    }

    public static List<String> sortedNames(MinecraftServer server) {
        List<String> names = new ArrayList<>(MailStorage.get(server).knownPlayers().values());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    // ---------------- UI ----------------

    public static void syncInbox(ServerPlayer p, boolean open) {
        if (!hasMod(p, Payloads.InboxSync.TYPE)) {
            if (open) noModMessage(p);
            return;
        }
        List<Mail> box = MailStorage.get(p.server).boxIfPresent(p.getUUID());
        int limit = MailConfig.SYNC_LIMIT.get();
        List<Mail> out = new ArrayList<>(Math.min(box.size(), limit));
        for (int i = box.size() - 1; i >= 0 && out.size() < limit; i--) out.add(box.get(i));
        PacketDistributor.sendToPlayer(p, new Payloads.InboxSync(out, box.size(), open, isOperator(p)));
    }

    public static void openCompose(ServerPlayer p, String recipient, String subject) {
        if (!hasMod(p, Payloads.InboxSync.TYPE)) {
            noModMessage(p);
            return;
        }
        boolean op = isOperator(p);
        List<String> names = sortedNames(p.server);
        String rcp = recipient == null ? "" : recipient;
        String subj = subject == null ? "" : subject;
        p.openMenu(new SimpleMenuProvider(
                        (id, inv, pl) -> new ComposeMenu(id, inv, op, names, rcp, subj),
                        Component.translatable("nimm_mail.compose.title")),
                buf -> ComposeMenu.writeOpenData(buf, op, names, rcp, subj));
    }

    private static void noModMessage(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("✉ NIMM Mail needs the mod on your client. Please update the Nimmerland modpack.")
                .withStyle(ChatFormatting.YELLOW));
    }

    // ---------------- sending ----------------

    public static void handleSend(ServerPlayer p, Payloads.SendMail req) {
        if (!(p.containerMenu instanceof ComposeMenu menu)) return;
        MinecraftServer server = p.server;
        MailStorage store = MailStorage.get(server);
        boolean op = isOperator(p);

        String subject = clean(req.subject(), Mail.MAX_SUBJECT);
        String body = cleanBody(req.body());
        if (subject.isEmpty()) subject = "(no subject)";

        // --- resolve recipients ---
        LinkedHashMap<UUID, String> targets = new LinkedHashMap<>();
        if (req.toAll()) {
            if (!op) { status(p, "Only operators can mail everyone.", false); return; }
            targets.putAll(store.knownPlayers());
        } else {
            List<String> unknown = new ArrayList<>();
            for (String raw : req.recipients()) {
                String name = raw.trim();
                if (name.isEmpty()) continue;
                UUID id = store.findByName(name);
                if (id == null) unknown.add(name);
                else targets.put(id, store.knownPlayers().get(id));
            }
            if (!unknown.isEmpty()) {
                status(p, "Unknown player(s): " + String.join(", ", unknown) + " (they must have joined the server once).", false);
                return;
            }
        }
        if (targets.isEmpty()) { status(p, "Pick at least one recipient.", false); return; }

        if (!op) {
            if (targets.size() > 1) { status(p, "Only operators can send to several players at once.", false); return; }
            if (targets.containsKey(p.getUUID())) { status(p, "You can't mail yourself.", false); return; }
            long now = System.currentTimeMillis();
            long cd = MailConfig.PLAYER_COOLDOWN_SECONDS.get() * 1000L;
            Long last = lastSend.get(p.getUUID());
            if (last != null && now - last < cd) {
                status(p, "Please wait " + ((cd - (now - last)) / 1000 + 1) + "s before sending another mail.", false);
                return;
            }
            UUID only = targets.keySet().iterator().next();
            if (store.boxIfPresent(only).size() >= MailConfig.MAILBOX_LIMIT.get()) {
                status(p, targets.get(only) + "'s mailbox is full.", false);
                return;
            }
            List<ItemStack> peek = menu.peekAttachments();
            if (!peek.isEmpty() && !MailConfig.PLAYERS_CAN_ATTACH_ITEMS.get()) {
                status(p, "Item attachments are disabled on this server.", false);
                return;
            }
            Set<String> blocked = new HashSet<>(MailConfig.BLOCKED_ITEMS.get());
            for (ItemStack s : peek) {
                String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                if (blocked.contains(id)) {
                    status(p, s.getHoverName().getString() + " can't be mailed.", false);
                    return;
                }
            }
        }

        long now = System.currentTimeMillis();
        boolean schedule = req.sendAt() > 0;
        if (schedule) {
            if (!op) {
                int max = MailConfig.PLAYER_MAX_SCHEDULED.get();
                if (max <= 0) { status(p, "Scheduling is staff-only on this server.", false); return; }
                if (req.repeat() != ScheduledMail.ONCE) { status(p, "Only staff can schedule repeating mail.", false); return; }
                long mine = store.scheduled().stream().filter(sm -> p.getUUID().equals(sm.creator)).count();
                if (mine >= max) { status(p, "You already have " + mine + " letters waiting to go out (max " + max + ").", false); return; }
            }
            if (req.sendAt() < now + 30_000) { status(p, "That time is in the past (or less than 30 seconds away).", false); return; }
            if (req.sendAt() > now + 366 * ScheduledMail.DAY_MS) { status(p, "Pick a time within the next year.", false); return; }
        }

        // --- take items from the server-side menu (never trust the client) ---
        List<ItemStack> items = menu.takeAttachments();
        boolean broadcast = op && (req.toAll() || targets.size() > 1);
        String senderName = p.getGameProfile().getName();

        if (schedule) {
            int repeat = op ? Math.max(ScheduledMail.ONCE, Math.min(ScheduledMail.WEEKLY, req.repeat())) : ScheduledMail.ONCE;
            ScheduledMail sm = new ScheduledMail(store.nextId(), p.getUUID(), senderName, subject, body, items,
                    req.toAll() ? null : new ArrayList<>(targets.keySet()), repeat, req.sendAt(), op);
            if (!op) lastSend.put(p.getUUID(), now);
            store.scheduled().add(sm);
            store.markDirty();
            LOG.info("[NIMM Mail] {} scheduled '{}' for {} (repeat {})", senderName, subject, new Date(sm.nextAt), repeat);
            p.closeContainer();
            p.sendSystemMessage(Component.literal("✉ Letter scheduled. Open your mailbox → Scheduled to view or cancel it.")
                    .withStyle(ChatFormatting.GREEN));
            return;
        }

        int delivered = 0;
        for (Map.Entry<UUID, String> t : targets.entrySet()) {
            List<ItemStack> copy = new ArrayList<>(items.size());
            for (ItemStack s : items) copy.add(s.copy()); // ops: every recipient gets their own copy
            Mail mail = new Mail(store.nextId(), p.getUUID(), senderName, subject, body, now, broadcast, copy, false);
            store.deliver(t.getKey(), mail);
            delivered++;
            notifyRecipient(server, t.getKey(), senderName, subject);
        }
        if (!op) lastSend.put(p.getUUID(), now);

        audit(server, senderName, op, req.toAll(), targets.values(), subject, items);
        LOG.info("[NIMM Mail] {} sent '{}' to {} player(s) with {} item stack(s)", senderName, subject, delivered, items.size());

        String who = req.toAll() ? "everyone (" + delivered + (delivered == 1 ? " player)" : " players)")
                : targets.size() == 1 ? targets.values().iterator().next() : delivered + " players";
        p.closeContainer();
        p.sendSystemMessage(Component.literal("✉ Mail sent to " + who + ".").withStyle(s -> s.withColor(0x86D9A0)));
    }

    /** Console / command mass mail without items (e.g. announcements). */
    public static int systemMail(MinecraftServer server, Collection<UUID> targets, String from, String subject, String body,
                                 List<ItemStack> items) {
        MailStorage store = MailStorage.get(server);
        long now = System.currentTimeMillis();
        int n = 0;
        for (UUID id : targets) {
            List<ItemStack> copy = new ArrayList<>();
            for (ItemStack s : items) copy.add(s.copy());
            store.deliver(id, new Mail(store.nextId(), null, from, clean(subject, Mail.MAX_SUBJECT), cleanBody(body), now, true, copy, false));
            notifyRecipient(server, id, from, subject);
            n++;
        }
        List<String> names = new ArrayList<>();
        for (UUID id : targets) names.add(store.knownPlayers().getOrDefault(id, id.toString()));
        audit(server, from, true, false, names, subject, items);
        return n;
    }

    // ---------------- scheduled mail ----------------

    /** Called every few seconds from the server tick. Cheap when nothing is due. */
    public static void tickScheduled(MinecraftServer server) {
        MailStorage store = MailStorage.get(server);
        if (store.scheduled().isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<ScheduledMail> it = store.scheduled().iterator();
        List<ScheduledMail> due = new ArrayList<>();
        while (it.hasNext()) {
            ScheduledMail sm = it.next();
            if (sm.nextAt > now) continue;
            due.add(sm);
            if (sm.repeat == ScheduledMail.ONCE) it.remove();
            else sm.advance(now);
        }
        if (due.isEmpty()) return;
        store.markDirty();
        for (ScheduledMail sm : due) {
            try {
                deliverScheduled(server, store, sm, now);
            } catch (Exception e) {
                LOG.error("[NIMM Mail] Failed to deliver scheduled mail {}", sm.id, e);
            }
        }
    }

    private static void deliverScheduled(MinecraftServer server, MailStorage store, ScheduledMail sm, long now) {
        Collection<UUID> targets = sm.targets == null ? List.copyOf(store.knownPlayers().keySet()) : sm.targets;
        List<String> names = new ArrayList<>();
        for (UUID id : targets) {
            List<ItemStack> copy = new ArrayList<>();
            for (ItemStack s : sm.items) copy.add(s.copy());
            boolean broadcast = sm.staff && (sm.targets == null || sm.targets.size() > 1);
            store.deliver(id, new Mail(store.nextId(), sm.creator, sm.creatorName, sm.subject, sm.body, now, broadcast, copy, false));
            notifyRecipient(server, id, sm.creatorName, sm.subject);
            names.add(store.knownPlayers().getOrDefault(id, id.toString()));
        }
        audit(server, sm.creatorName + " [scheduled]", sm.staff, sm.targets == null, names, sm.subject, sm.items);
        LOG.info("[NIMM Mail] Delivered scheduled mail '{}' to {} players", sm.subject, names.size());
    }

    public static void sendScheduledList(ServerPlayer p) {
        if (!hasMod(p, Payloads.ScheduledList.TYPE)) return;
        boolean op = isOperator(p);
        MailStorage store = MailStorage.get(p.server);
        List<Payloads.ScheduledInfo> out = new ArrayList<>();
        List<ScheduledMail> sorted = new ArrayList<>(store.scheduled());
        sorted.sort(Comparator.comparingLong(sm -> sm.nextAt));
        for (ScheduledMail sm : sorted) {
            if (!op && !p.getUUID().equals(sm.creator)) continue; // players only see their own
            String to;
            if (sm.targets == null) to = "Everyone";
            else {
                List<String> n = new ArrayList<>();
                for (UUID u : sm.targets) n.add(store.knownPlayers().getOrDefault(u, "?"));
                to = String.join(", ", n);
                if (to.length() > 200) to = sm.targets.size() + " players";
            }
            out.add(new Payloads.ScheduledInfo(sm.id, sm.nextAt, sm.repeat, sm.creatorName, sm.subject, to, sm.items));
        }
        PacketDistributor.sendToPlayer(p, new Payloads.ScheduledList(out));
    }

    public static void handleScheduledAction(ServerPlayer p, Payloads.ScheduledAction a) {
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        if (a.action() == Payloads.ScheduledAction.CANCEL) {
            MailStorage store = MailStorage.get(p.server);
            ScheduledMail found = null;
            for (ScheduledMail sm : store.scheduled()) if (sm.id == a.id()) found = sm;
            if (found != null && !isOperator(p) && !p.getUUID().equals(found.creator)) found = null; // not yours
            if (found != null) {
                store.scheduled().remove(found);
                store.markDirty();
                // Give the queued items back to whoever cancels (overflow drops at their feet).
                for (ItemStack s : found.items) {
                    ItemStack give = s.copy();
                    if (!p.getInventory().add(give) || !give.isEmpty()) p.drop(give, false);
                }
                p.sendSystemMessage(Component.literal("✉ Cancelled scheduled mail \"" + found.subject + "\""
                        + (found.items.isEmpty() ? "." : ". Its items were given back to you.")).withStyle(ChatFormatting.YELLOW));
                LOG.info("[NIMM Mail] {} cancelled scheduled mail '{}'", p.getGameProfile().getName(), found.subject);
            }
        }
        sendScheduledList(p);
    }

    private static void notifyRecipient(MinecraftServer server, UUID id, String from, String subject) {
        ServerPlayer r = server.getPlayerList().getPlayer(id);
        if (r == null) return; // offline: they get told on login
        int unread = MailStorage.get(server).unreadCount(id);
        if (hasMod(r, Payloads.MailNotify.TYPE)) {
            PacketDistributor.sendToPlayer(r, new Payloads.MailNotify(from, subject, unread));
        }
        r.sendSystemMessage(mailLink(Component.literal("✉ New mail from " + from + ": ")
                .withStyle(s -> s.withColor(0xB79BFA))
                .append(Component.literal(subject + " ").withStyle(ChatFormatting.WHITE))));
    }

    public static void onLogin(ServerPlayer p) {
        MailStorage store = MailStorage.get(p.server);
        store.rememberPlayer(p.getUUID(), p.getGameProfile().getName());
        int unread = store.unreadCount(p.getUUID());
        if (unread > 0) {
            p.sendSystemMessage(mailLink(Component.literal("✉ You have " + unread + " unread mail" + (unread == 1 ? "" : "s") + ". ")
                    .withStyle(s -> s.withColor(0xB79BFA))));
        }
    }

    private static Component mailLink(Component prefix) {
        return Component.empty().append(prefix).append(Component.literal("[Open mailbox]")
                .withStyle(s -> s.withColor(0x60A5FA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/nimmail"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to open your mailbox")))));
    }

    private static void status(ServerPlayer p, String msg, boolean ok) {
        if (hasMod(p, Payloads.ComposeStatus.TYPE)) PacketDistributor.sendToPlayer(p, new Payloads.ComposeStatus(msg, ok));
        else p.sendSystemMessage(Component.literal(msg).withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    // ---------------- inbox actions ----------------

    public static void handleAction(ServerPlayer p, Payloads.MailAction a) {
        MailStorage store = MailStorage.get(p.server);
        UUID me = p.getUUID();
        switch (a.action()) {
            case Payloads.MailAction.READ -> {
                Mail m = store.find(me, a.mailId());
                if (m != null && !m.read) { m.read = true; store.markDirty(); }
                return; // client already shows it as read; no resync needed
            }
            case Payloads.MailAction.CLAIM -> {
                Mail m = store.find(me, a.mailId());
                if (m != null) claim(p, m, store);
            }
            case Payloads.MailAction.CLAIM_ALL -> {
                for (Mail m : new ArrayList<>(store.boxIfPresent(me))) {
                    if (m.hasUnclaimedItems() && !claim(p, m, store)) break;
                }
            }
            case Payloads.MailAction.DELETE -> {
                Mail m = store.find(me, a.mailId());
                if (m != null) {
                    if (m.hasUnclaimedItems()) {
                        p.sendSystemMessage(Component.literal("Claim the items first, then delete the mail.").withStyle(ChatFormatting.RED));
                    } else {
                        store.box(me).remove(m);
                        store.markDirty();
                    }
                }
            }
            case Payloads.MailAction.DELETE_READ -> {
                store.box(me).removeIf(m -> m.read && !m.hasUnclaimedItems());
                store.markDirty();
            }
            case Payloads.MailAction.REFRESH -> { }
            default -> { return; }
        }
        syncInbox(p, false);
    }

    /** Moves as many items as fit into the inventory. Returns false if the inventory got full. */
    private static boolean claim(ServerPlayer p, Mail m, MailStorage store) {
        boolean all = true;
        for (int i = 0; i < m.items.size(); i++) {
            ItemStack s = m.items.get(i);
            if (s.isEmpty()) continue;
            ItemStack give = s.copy();
            p.getInventory().add(give); // shrinks 'give' to whatever didn't fit
            if (!give.isEmpty()) all = false;
            m.items.set(i, give);
        }
        m.compactItems();
        m.read = true;
        store.markDirty();
        p.containerMenu.broadcastChanges();
        if (!all) p.sendSystemMessage(Component.literal("Your inventory is full. The rest stays in the mail.").withStyle(ChatFormatting.YELLOW));
        return all;
    }

    // ---------------- helpers ----------------

    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("[\\p{Cntrl}§]", "").trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String cleanBody(String s) {
        if (s == null) return "";
        s = s.replace("§", "").replaceAll("[\\p{Cntrl}&&[^\n]]", "").strip();
        return s.length() > Mail.MAX_BODY ? s.substring(0, Mail.MAX_BODY) : s;
    }

    private static void audit(MinecraftServer server, String sender, boolean op, boolean all, Collection<String> to,
                              String subject, List<ItemStack> items) {
        if (!MailConfig.LOG_TO_FILE.get()) return;
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(LocalDateTime.now().format(LOG_TIME)).append("] ")
                .append(sender).append(op ? " (op)" : "").append(" -> ")
                .append(all ? "ALL (" + to.size() + ")" : String.join(", ", to))
                .append(" | \"").append(subject).append('"');
        if (!items.isEmpty()) {
            sb.append(" | items: ");
            StringJoiner j = new StringJoiner(", ");
            for (ItemStack s : items) j.add(s.getCount() + "x " + BuiltInRegistries.ITEM.getKey(s.getItem()));
            sb.append(j);
            if (op && to.size() > 1) sb.append(" (each)");
        }
        sb.append(System.lineSeparator());
        try {
            Path log = server.getServerDirectory().resolve("logs").resolve("nimm-mail.log");
            Files.createDirectories(log.getParent());
            Files.writeString(log, sb.toString(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOG.warn("[NIMM Mail] Could not write logs/nimm-mail.log", e);
        }
    }
}
