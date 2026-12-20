package de.nimmerland.mail.net;

import de.nimmerland.mail.NimmMail;
import de.nimmerland.mail.data.Mail;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** All packets. C2S = client to server, S2C = server to client. */
public final class Payloads {
    private Payloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(NimmMail.MODID, path));
    }

    // ---------------- C2S ----------------

    public record OpenInbox() implements CustomPacketPayload {
        public static final Type<OpenInbox> TYPE = typeOf("open_inbox");
        public static final StreamCodec<ByteBuf, OpenInbox> CODEC = StreamCodec.unit(new OpenInbox());
        @Override public Type<OpenInbox> type() { return TYPE; }
    }

    /** Ask the server to open the compose screen, optionally prefilled (reply). */
    public record OpenCompose(String recipient, String subject) implements CustomPacketPayload {
        public static final Type<OpenCompose> TYPE = typeOf("open_compose");
        public static final StreamCodec<FriendlyByteBuf, OpenCompose> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(p.recipient, 64); buf.writeUtf(p.subject, 256); },
                buf -> new OpenCompose(buf.readUtf(64), buf.readUtf(256)));
        @Override public Type<OpenCompose> type() { return TYPE; }
    }

    public record MailAction(int action, long mailId) implements CustomPacketPayload {
        public static final int READ = 0, CLAIM = 1, DELETE = 2, CLAIM_ALL = 3, DELETE_READ = 4, REFRESH = 5;
        public static final Type<MailAction> TYPE = typeOf("mail_action");
        public static final StreamCodec<FriendlyByteBuf, MailAction> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.action); buf.writeLong(p.mailId); },
                buf -> new MailAction(buf.readVarInt(), buf.readLong()));
        @Override public Type<MailAction> type() { return TYPE; }
    }

    /** Send what is in the open compose menu. Items come from the server-side menu, never from the client. */
    public record SendMail(boolean toAll, List<String> recipients, String subject, String body,
                           long sendAt, int repeat) implements CustomPacketPayload {
        public static final Type<SendMail> TYPE = typeOf("send_mail");
        public static final StreamCodec<FriendlyByteBuf, SendMail> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.toAll);
                    buf.writeVarInt(p.recipients.size());
                    for (String r : p.recipients) buf.writeUtf(r, 64);
                    buf.writeUtf(p.subject, Mail.MAX_SUBJECT * 4);
                    buf.writeUtf(p.body, Mail.MAX_BODY * 4);
                    buf.writeLong(p.sendAt);
                    buf.writeVarInt(p.repeat);
                },
                buf -> {
                    boolean all = buf.readBoolean();
                    int n = Math.min(buf.readVarInt(), 500);
                    List<String> r = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) r.add(buf.readUtf(64));
                    return new SendMail(all, r, buf.readUtf(Mail.MAX_SUBJECT * 4), buf.readUtf(Mail.MAX_BODY * 4),
                            buf.readLong(), buf.readVarInt());
                });
        @Override public Type<SendMail> type() { return TYPE; }
    }

    /** Operators: LIST opens the scheduled-mail screen, CANCEL removes one (items go back to the canceller). */
    public record ScheduledAction(int action, long id) implements CustomPacketPayload {
        public static final int LIST = 0, CANCEL = 1;
        public static final Type<ScheduledAction> TYPE = typeOf("scheduled_action");
        public static final StreamCodec<FriendlyByteBuf, ScheduledAction> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.action); buf.writeLong(p.id); },
                buf -> new ScheduledAction(buf.readVarInt(), buf.readLong()));
        @Override public Type<ScheduledAction> type() { return TYPE; }
    }

    // ---------------- S2C ----------------

    public record ScheduledInfo(long id, long nextAt, int repeat, String creator, String subject, String targets,
                                List<ItemStack> items) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeLong(id); buf.writeLong(nextAt); buf.writeVarInt(repeat);
            buf.writeUtf(creator, 64); buf.writeUtf(subject, 256); buf.writeUtf(targets, 1024);
            buf.writeVarInt(items.size());
            for (ItemStack s : items) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s);
        }
        static ScheduledInfo read(RegistryFriendlyByteBuf buf) {
            long id = buf.readLong(), at = buf.readLong();
            int rep = buf.readVarInt();
            String c = buf.readUtf(64), s = buf.readUtf(256), t = buf.readUtf(1024);
            int n = Math.min(buf.readVarInt(), Mail.MAX_ITEMS);
            List<ItemStack> items = new ArrayList<>(n);
            for (int i = 0; i < n; i++) items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
            return new ScheduledInfo(id, at, rep, c, s, t, items);
        }
    }

    public record ScheduledList(List<ScheduledInfo> entries) implements CustomPacketPayload {
        public static final Type<ScheduledList> TYPE = typeOf("scheduled_list");
        public static final StreamCodec<RegistryFriendlyByteBuf, ScheduledList> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeVarInt(p.entries.size()); for (ScheduledInfo e : p.entries) e.write(buf); },
                buf -> {
                    int n = Math.min(buf.readVarInt(), 1000);
                    List<ScheduledInfo> l = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) l.add(ScheduledInfo.read(buf));
                    return new ScheduledList(l);
                });
        @Override public Type<ScheduledList> type() { return TYPE; }
    }

    /** Full inbox contents (newest first). open=true makes the client open the inbox screen. */
    public record InboxSync(List<Mail> mails, int total, boolean open, boolean operator) implements CustomPacketPayload {
        public static final Type<InboxSync> TYPE = typeOf("inbox_sync");
        public static final StreamCodec<RegistryFriendlyByteBuf, InboxSync> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.mails.size());
                    for (Mail m : p.mails) m.write(buf);
                    buf.writeVarInt(p.total);
                    buf.writeBoolean(p.open);
                    buf.writeBoolean(p.operator);
                },
                buf -> {
                    int n = Math.min(buf.readVarInt(), 5000);
                    List<Mail> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) list.add(Mail.read(buf));
                    return new InboxSync(list, buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
                });
        @Override public Type<InboxSync> type() { return TYPE; }
    }

    /** Feedback for the compose screen (error text shown in red, or ok). */
    public record ComposeStatus(String message, boolean ok) implements CustomPacketPayload {
        public static final Type<ComposeStatus> TYPE = typeOf("compose_status");
        public static final StreamCodec<FriendlyByteBuf, ComposeStatus> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(p.message, 512); buf.writeBoolean(p.ok); },
                buf -> new ComposeStatus(buf.readUtf(512), buf.readBoolean()));
        @Override public Type<ComposeStatus> type() { return TYPE; }
    }

    /** "You've got mail" toast. */
    public record MailNotify(String from, String subject, int unread) implements CustomPacketPayload {
        public static final Type<MailNotify> TYPE = typeOf("mail_notify");
        public static final StreamCodec<FriendlyByteBuf, MailNotify> CODEC = StreamCodec.of(
                (buf, p) -> { buf.writeUtf(p.from, 64); buf.writeUtf(p.subject, 256); buf.writeVarInt(p.unread); },
                buf -> new MailNotify(buf.readUtf(64), buf.readUtf(256), buf.readVarInt()));
        @Override public Type<MailNotify> type() { return TYPE; }
    }
}
