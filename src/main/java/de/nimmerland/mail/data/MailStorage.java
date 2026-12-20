package de.nimmerland.mail.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * All mailboxes plus the list of every player that ever joined (so offline members
 * can be picked as recipients). Saved with the world in data/nimm_mail.dat.
 */
public final class MailStorage extends SavedData {
    private static final String NAME = "nimm_mail";

    private long nextId = 1;
    private final Map<UUID, List<Mail>> boxes = new HashMap<>();
    /** uuid -> last known name; insertion order kept for stable lists. */
    private final Map<UUID, String> knownPlayers = new LinkedHashMap<>();
    private final List<ScheduledMail> scheduled = new ArrayList<>();

    public static MailStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MailStorage::new, MailStorage::load, null), NAME);
    }

    public long nextId() {
        setDirty();
        return nextId++;
    }

    public List<Mail> box(UUID player) {
        return boxes.computeIfAbsent(player, k -> new ArrayList<>());
    }

    public List<Mail> boxIfPresent(UUID player) {
        return boxes.getOrDefault(player, List.of());
    }

    public Mail find(UUID player, long id) {
        for (Mail m : boxIfPresent(player)) if (m.id == id) return m;
        return null;
    }

    public int unreadCount(UUID player) {
        int n = 0;
        for (Mail m : boxIfPresent(player)) if (!m.read || m.hasUnclaimedItems()) n++;
        return n;
    }

    public void deliver(UUID recipient, Mail mail) {
        box(recipient).add(mail);
        setDirty();
    }

    public void rememberPlayer(UUID id, String name) {
        if (id == null || name == null || name.isBlank()) return;
        String old = knownPlayers.get(id);
        if (!name.equals(old)) {
            knownPlayers.put(id, name);
            setDirty();
        }
    }

    public Map<UUID, String> knownPlayers() {
        return Collections.unmodifiableMap(knownPlayers);
    }

    /** Case-insensitive name lookup among known players. */
    public UUID findByName(String name) {
        for (Map.Entry<UUID, String> e : knownPlayers.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }

    public List<ScheduledMail> scheduled() {
        return scheduled;
    }

    public void markDirty() {
        setDirty();
    }

    // ---------- save/load ----------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider regs) {
        tag.putInt("format", 1);
        tag.putLong("nextId", nextId);
        ListTag players = new ListTag();
        knownPlayers.forEach((id, name) -> {
            CompoundTag p = new CompoundTag();
            p.putUUID("id", id);
            p.putString("name", name);
            players.add(p);
        });
        tag.put("players", players);
        CompoundTag boxTag = new CompoundTag();
        boxes.forEach((id, mails) -> {
            if (mails.isEmpty()) return;
            ListTag l = new ListTag();
            for (Mail m : mails) l.add(m.save(regs));
            boxTag.put(id.toString(), l);
        });
        tag.put("boxes", boxTag);
        ListTag sched = new ListTag();
        for (ScheduledMail sm : scheduled) sched.add(sm.save(regs));
        tag.put("scheduled", sched);
        return tag;
    }

    private static MailStorage load(CompoundTag tag, HolderLookup.Provider regs) {
        MailStorage s = new MailStorage();
        s.nextId = Math.max(1, tag.getLong("nextId"));
        ListTag players = tag.getList("players", Tag.TAG_COMPOUND);
        for (int i = 0; i < players.size(); i++) {
            CompoundTag p = players.getCompound(i);
            if (p.hasUUID("id")) s.knownPlayers.put(p.getUUID("id"), p.getString("name"));
        }
        CompoundTag boxTag = tag.getCompound("boxes");
        for (String key : boxTag.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ListTag l = boxTag.getList(key, Tag.TAG_COMPOUND);
            List<Mail> mails = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) {
                Mail m = Mail.load(l.getCompound(i), regs);
                mails.add(m);
                s.nextId = Math.max(s.nextId, m.id + 1);
            }
            s.boxes.put(id, mails);
        }
        ListTag sched = tag.getList("scheduled", Tag.TAG_COMPOUND);
        for (int i = 0; i < sched.size(); i++) {
            ScheduledMail sm = ScheduledMail.load(sched.getCompound(i), regs);
            s.scheduled.add(sm);
            s.nextId = Math.max(s.nextId, sm.id + 1);
        }
        return s;
    }
}
