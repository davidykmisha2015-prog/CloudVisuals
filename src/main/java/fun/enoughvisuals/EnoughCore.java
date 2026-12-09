package fun.enoughvisuals;

import fun.enoughvisuals.systems.config.ConfigSystem;
import fun.enoughvisuals.systems.cosmetic.CosmeticCatalog;
import fun.enoughvisuals.systems.cosmetic.CosmeticSyncClient;
import fun.enoughvisuals.systems.cosmetic.CosmeticWorldRenderer;
import fun.enoughvisuals.systems.hud.DragAndDrop;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.*;
import fun.enoughvisuals.systems.modules.modules.utils.*;
import fun.enoughvisuals.systems.modules.modules.visual.*;
import fun.enoughvisuals.systems.network.DiscordPresenceService;
import fun.enoughvisuals.systems.events.EventFeedService;
import fun.enoughvisuals.ui.mainmenu.WindowTitleAnimator;
import fun.enoughvisuals.ui.hud.BindsHud;
import fun.enoughvisuals.ui.hud.CooldownsHud;
import fun.enoughvisuals.ui.hud.EffectsHud;
import fun.enoughvisuals.ui.hud.TargetHud;
import fun.enoughvisuals.ui.hud.WatermarkHud;
import fun.enoughvisuals.ui.hud.PlayerHud;
import fun.enoughvisuals.ui.hud.NotificationHud;
import fun.enoughvisuals.ui.hud.ArmorHud;
import fun.enoughvisuals.ui.hud.InventoryHud;
import fun.enoughvisuals.ui.hud.HotbarHud;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.sound.CombatSoundService;
import fun.enoughvisuals.utils.system.FuntimeEventSystem;
import fun.enoughvisuals.utils.system.NowPlayingService;
import fun.enoughvisuals.utils.system.TitleBarHelper;
import fun.enoughvisuals.ui.clickgui.components.IntegratedToolPage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class EnoughCore {

    private static boolean windowIconApplied;

    private EnoughCore() {
    }

    public static void initializeClient() {

        initCustomFontRendererCompat();
        applyFirstLaunchDisplayDefaults();
        // initializeClient itself is invoked from CLIENT_STARTED. Registering
        // another CLIENT_STARTED callback here is too late: that callback will
        // never see the event which is already being dispatched.
        ClientTickEvents.END_CLIENT_TICK.register(EventFeedService.getInstance()::onClientTick);
        ClientTickEvents.END_CLIENT_TICK.register(TitleBarHelper::applyOnce);
        ModuleManager manager = ModuleManager.getInstance();
        manager.register(
                new AspectRatio(),
                new Cooldowns(),
                new Crosshair(),
                new Animations(),
                new CustomHitbox(),
                new GuiSize(),
                new CustomTheme(),
                new Friends(),
                new Configs(),
                new GPS(),
                new Globals(),
                new CosmeticSync(),
                new DiscordRPC(),
                new HUD(),
                new HitParticles(),
                new KillEffect(),
                new MouseParticles(),
                new Fullbright(),
                new ItemPhysics(),
                new ItemLight(),
                new NoRender(),
                new SwingAnimation(),
                new ViewModel(),
                new ShaderHands(),
                new Blur(),
                new JumpCircle(),
                new ChinaHat(),
                new JumpCube(),
                new Svetoch(),
                new FreeLook(),
                new FriendMarker(),
                new TargetESP(),
                new WorldTweaks(),
                new Optimization(),
                new FakePlayer(),
                new ClickFriend(),
                new ChatHelper(),
                new HitSound(),
                new KillSound(),
                new AutoAccept(),
                new AutoReconnect(),
                new AutoRespawn(),
                new AutoSprint(),
                new PvPSave(),
                new SendCord(),
                new CustomSphereSkin(),
                new FastSearch(),
                new FastSwap(),
                new ItemPickupLogger(),
                new NameProtect(),
                new Macros(),
                new Prediction(),
                new StreamerMode(),
                new LockSlot(),
                new ItemScroller(),
                new FTHelper(),
                new Zoom(),
                new ItemSwap(),
                new HitColor(),
                new LowArmorNotify(),
                new Trails(),
                new SpecBind(),
                new DeathCords(),
                new AutoNear(),
                new HealingHelper(),
                new TrapTimer(),
                new HealthIndicator(),
                new HitRange(),
                new MaceIndicator(),
                new NoFluid(),
                new ShulkerPreview(),
                new TotemTracker()
        );

        manager.init();

        WorldRenderEvents.END_MAIN.register(TargetESP::renderInWorld);
        WorldRenderEvents.END_MAIN.register(KillEffect::renderInWorld);
        WorldRenderEvents.END_MAIN.register(FriendMarker::renderInWorld);
        WorldRenderEvents.END_MAIN.register(CustomHitbox::renderInWorld);
        WorldRenderEvents.END_MAIN.register(JumpEffect::renderInWorld);
        WorldRenderEvents.END_MAIN.register(JumpCircle::renderInWorld);
        WorldRenderEvents.END_MAIN.register(ChinaHat::renderInWorld);
        WorldRenderEvents.END_MAIN.register(CosmeticWorldRenderer::renderInWorld);
        CosmeticCatalog.initialize();
        WorldRenderEvents.END_MAIN.register(JumpCube::renderInWorld);
        WorldRenderEvents.END_MAIN.register(Svetoch::renderInWorld);
        WorldRenderEvents.END_MAIN.register(Trails::renderInWorld);
        WorldRenderEvents.END_MAIN.register(fun.enoughvisuals.utils.render.HitRangeCircleRenderer::renderInWorld);

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            ModuleManager.getInstance().onRender(tickCounter.getTickProgress(true));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {

            if (!windowIconApplied && client.getWindow() != null) {

                setIcon();

                windowIconApplied = true;

                client.updateWindowTitle();
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(WindowTitleAnimator::tick);

        ClientTickEvents.END_CLIENT_TICK.register(CombatSoundService::onClientTick);

        ClientTickEvents.END_CLIENT_TICK.register(client -> ModuleManager.getInstance().onTick());

        ClientTickEvents.END_CLIENT_TICK.register(client -> ConfigSystem.getInstance().onClientTick(client));

        ClientTickEvents.END_CLIENT_TICK.register(FuntimeEventSystem.getInstance()::onClientTick);

        ClientTickEvents.END_CLIENT_TICK.register(client -> NowPlayingService.getNowPlaying());

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {

            if (!overlay) {

                Animations.markChatMessage();
            }

            String line = message.getString();

            FuntimeEventSystem.getInstance().onChatLine(line);
            EventFeedService.getInstance().onChatLine(line);
        });

        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, timestamp) -> {

            Animations.markChatMessage();

            String line = message.getString();

            FuntimeEventSystem.getInstance().onChatLine(line);
            EventFeedService.getInstance().onChatLine(line);
        });

        DragAndDrop dad = DragAndDrop.getInstance();

        dad.register("watermark", "Ватермарка", null, WatermarkHud::new);

        dad.register("targethud", "Таргет Худ", null, TargetHud::new);

        dad.register("effects", "Эффекты", null, EffectsHud::new);

        dad.register("binds", "Бинды", null, BindsHud::new);

        dad.register("cooldowns", "Кулдауны", null, CooldownsHud::new);
        dad.register("player", "Плеер", null, PlayerHud::new);
        dad.register("notifications", "Уведомления", null, NotificationHud::new);
        dad.register("armor", "Броня", null, ArmorHud::new);
        dad.register("inventory", "Инвентарь", null, InventoryHud::new);
        dad.register("custom_hotbar", "Кастомный хотбар", null, HotbarHud::new);

        ConfigSystem configSystem = ConfigSystem.getInstance();

        configSystem.initialize();

        boolean loaded = configSystem.loadLastOrDefault();

        if (!loaded) {

            dad.addElement("watermark", 0f, 0f);

            configSystem.save("default");

            configSystem.setLastConfigName("default");
        } else if (dad.getActiveElements().isEmpty()) {

            dad.addElement("watermark", 0f, 0f);
        }

        if (DiscordRPC.getInstance() != null) {
            DiscordRPC.getInstance().refreshGameState();
        }
        DiscordPresenceService.getInstance().start();

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            CosmeticSyncClient.stop();
            DiscordPresenceService.getInstance().stop();
            ConfigSystem.getInstance().autosaveOnExit();
        });
    }

    private static void applyFirstLaunchDisplayDefaults() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null || client.getWindow() == null) {
            return;
        }

        Path stateDir = client.runDirectory.toPath().resolve("enoughvisuals");
        Path marker = stateDir.resolve("display-defaults-v1.done");
        if (Files.exists(marker)) {
            return;
        }

        try {
            client.options.getGuiScale().setValue(2);
            client.options.getFullscreen().setValue(true);
            if (!client.getWindow().isFullscreen()) {
                client.getWindow().toggleFullscreen();
            }
            client.onResolutionChanged();
            client.options.write();
            Files.createDirectories(stateDir);
            Files.writeString(marker, "guiScale=2\nfullscreen=true\n");
        } catch (Exception exception) {
            System.err.println("[EnoughVisuals] Failed to apply first-launch display defaults: "
                    + exception.getMessage());
        }
    }

    public static void setIcon() {

        if (MinecraftClient.getInstance().getWindow() == null) return;

        Path iconPath = net.fabricmc.loader.api.FabricLoader.getInstance()

                .getModContainer("enoughvisuals")

                .flatMap(c -> c.findPath("assets/enough/logo/icon.png"))

                .orElse(null);

        if (iconPath == null) return;

        ByteBuffer byteBuffer = null;

        GLFWImage.Buffer imageBuffer = null;

        try (InputStream in = Files.newInputStream(iconPath);

             NativeImage image = NativeImage.read(in)) {

            byteBuffer = MemoryUtil.memAlloc(image.getWidth() * image.getHeight() * 4);

            for (int y = 0; y < image.getHeight(); y++) {

                for (int x = 0; x < image.getWidth(); x++) {

                    int argb = image.getColorArgb(x, y);

                    byteBuffer.put((byte) ((argb >> 16) & 0xFF));

                    byteBuffer.put((byte) ((argb >> 8) & 0xFF));

                    byteBuffer.put((byte) (argb & 0xFF));

                    byteBuffer.put((byte) ((argb >> 24) & 0xFF));
                }
            }

            byteBuffer.flip();

            imageBuffer = GLFWImage.malloc(1);

            imageBuffer.position(0);

            imageBuffer.width(image.getWidth());

            imageBuffer.height(image.getHeight());

            imageBuffer.pixels(byteBuffer);

            long windowHandle = MinecraftClient.getInstance().getWindow().getHandle();

            GLFW.glfwSetWindowIcon(windowHandle, imageBuffer);
        } catch (Exception e) {

            e.printStackTrace();
        } finally {

            if (byteBuffer != null) MemoryUtil.memFree(byteBuffer);

            if (imageBuffer != null) imageBuffer.free();
        }
    }

    private static void initCustomFontRendererCompat() {

        try {

            CustomFontRenderer.init();

            return;
        } catch (NoSuchMethodError ignored) {

            // fallback below

        }

        try {

            Method fallback = CustomFontRenderer.class.getDeclaredMethod("init", int.class);

            fallback.setAccessible(true);

            fallback.invoke(null, 0);
        } catch (Throwable throwable) {

            throw new RuntimeException("font init error", throwable);
        }
    }
}
