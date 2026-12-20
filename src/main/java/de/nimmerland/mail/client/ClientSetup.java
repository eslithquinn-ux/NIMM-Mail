package de.nimmerland.mail.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.nimmerland.mail.NimmMail;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = NimmMail.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    public static final KeyMapping OPEN_MAIL = new KeyMapping("key.nimm_mail.open",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.nimm_mail");

    private ClientSetup() {}

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent e) {
        e.register(OPEN_MAIL);
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent e) {
        e.register(NimmMail.COMPOSE_MENU.get(), ComposeScreen::new);
    }

    @EventBusSubscriber(modid = NimmMail.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class GameEvents {
        private GameEvents() {}

        @SubscribeEvent
        static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN_MAIL.consumeClick()) {
                if (mc.player != null && mc.screen == null && mc.getConnection() != null) {
                    if (mc.getConnection().hasChannel(Payloads.OpenInbox.TYPE)) {
                        PacketDistributor.sendToServer(new Payloads.OpenInbox());
                    }
                }
            }
        }
    }
}
