package fun.enoughvisuals.systems.network;

import net.minecraft.client.MinecraftClient;

import java.util.List;
import java.util.Set;

/**
 * Offline stub replacing the legacy enoughvisuals.fun remote sync / kill-switch.
 * The client runs completely standalone with no remote blocking or forced servers.
 */
public final class RemoteConfig {
    private static final RemoteConfig INSTANCE = new RemoteConfig();

    private RemoteConfig() {
    }

    public static RemoteConfig getInstance() {
        return INSTANCE;
    }

    public void start() {
    }

    public void onClientTick(MinecraftClient client) {
    }

    public void requestImmediateSync() {
    }

    public boolean isGated() {
        return false;
    }

    public boolean isModuleBlocked(String id) {
        return false;
    }

    public boolean isEnoughUser(String username) {
        return false;
    }

    public boolean isEnoughUuid(String uuid) {
        return false;
    }

    public Set<String> getEnoughUsers() {
        return Set.of();
    }

    public List<AutoServer> getAutoServers() {
        return List.of();
    }

    public String getLauncherRole() {
        return "User";
    }

    public record AutoServer(String name, String address) {
    }
}
