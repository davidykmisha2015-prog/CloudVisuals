package fun.enoughvisuals.systems.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.enoughvisuals.systems.modules.modules.client.DiscordRPC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.SocketTimeoutException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cross-platform Discord IPC Rich Presence client.
 * Supports Linux/macOS Unix domain sockets (native Discord, Flatpak, Snap, Vesktop, Equibop)
 * and Windows named pipes. All socket/pipe I/O stays on a single daemon worker.
 */
public final class DiscordPresenceService {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/DiscordRPC");
    private static final long STARTED_AT = System.currentTimeMillis() / 1000L;
    private static final long REPUBLISH_INTERVAL_MS = TimeUnit.MINUTES.toMillis(2);
    private static final long IO_TIMEOUT_MS = 5_000L;
    private static final DiscordPresenceService INSTANCE = new DiscordPresenceService();

    private final AtomicBoolean started = new AtomicBoolean();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "EnoughVisuals-DiscordRPC");
        thread.setDaemon(true);
        return thread;
    });

    private volatile DiscordPipe pipe;
    private volatile long connectedAppId;
    private volatile PresenceSnapshot lastSnapshot;
    private volatile long lastActivityUpdateAt;

    private DiscordPresenceService() {
    }

    public static DiscordPresenceService getInstance() {
        return INSTANCE;
    }

    public void start() {
        if (!started.compareAndSet(false, true)) return;
        LOGGER.info("Starting Discord Rich Presence");
        scheduler.scheduleWithFixedDelay(this::refreshOrReconnectSafely, 0, 4, TimeUnit.SECONDS);
    }

    public void requestRefresh() {
        if (!started.get() || scheduler.isShutdown()) return;
        try {
            scheduler.execute(this::refreshOrReconnectSafely);
        } catch (Throwable ignored) {
        }
    }

    private void refreshOrReconnectSafely() {
        if (!started.get()) return;
        try {
            DiscordRPC module = DiscordRPC.getInstance();
            PresenceSnapshot snapshot = module != null ? module.snapshot() : PresenceSnapshot.DISABLED;

            if (!snapshot.enabled()) {
                if (pipe != null) {
                    try {
                        pipe.clearActivity();
                    } catch (Throwable ignored) {
                    }
                    closePipe();
                    lastSnapshot = null;
                    lastActivityUpdateAt = 0L;
                    LOGGER.info("Discord Rich Presence disabled");
                }
                return;
            }

            if (pipe != null && connectedAppId != snapshot.appId()) {
                closePipe();
                lastSnapshot = null;
                lastActivityUpdateAt = 0L;
            }

            DiscordPipe current = pipe;
            if (current == null) {
                current = DiscordPipe.connect(snapshot.appId());
                pipe = current;
                connectedAppId = snapshot.appId();
                lastSnapshot = null;
                lastActivityUpdateAt = 0L;
                LOGGER.info("Discord Rich Presence connected through {}", current.path());
            }

            long now = System.currentTimeMillis();
            if (snapshot.equals(lastSnapshot) && now - lastActivityUpdateAt < REPUBLISH_INTERVAL_MS) {
                return;
            }

            current.publish(snapshot);
            lastSnapshot = snapshot;
            lastActivityUpdateAt = System.currentTimeMillis();
            LOGGER.debug("Discord Rich Presence activity published");
        } catch (Throwable error) {
            closePipe();
            lastSnapshot = null;
            lastActivityUpdateAt = 0L;
            LOGGER.debug("Discord RPC unavailable: {}", rootMessage(error));
        }
    }

    public void stop() {
        if (!started.compareAndSet(true, false)) return;
        closePipe();
        scheduler.shutdownNow();
    }

    private void closePipe() {
        DiscordPipe current = pipe;
        pipe = null;
        connectedAppId = 0L;
        if (current == null) return;
        try {
            current.close();
        } catch (Throwable ignored) {
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) current = current.getCause();
        return current.toString();
    }

    public record PresenceSnapshot(
            boolean enabled,
            long appId,
            String details,
            String state,
            String largeImageKey,
            String largeImageText,
            boolean showTimer,
            boolean showButtons
    ) {
        public static final PresenceSnapshot DISABLED = new PresenceSnapshot(
                false, DiscordRPC.DEFAULT_APP_ID, "", "", "", "", false, false
        );
    }

    private interface Transport extends AutoCloseable {
        String path();
        void writeAll(byte[] data) throws IOException;
        void readFully(byte[] dst) throws IOException;
        @Override
        void close() throws IOException;
    }

    private static final class WindowsWatchdog {
        private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "EnoughVisuals-DiscordIPC-Timeout");
            thread.setDaemon(true);
            return thread;
        });
    }

    private static final class WindowsPipeTransport implements Transport {
        private final String path;
        private final RandomAccessFile file;

        private WindowsPipeTransport(String path, RandomAccessFile file) {
            this.path = path;
            this.file = file;
        }

        @Override public String path() { return path; }

        @Override
        public void writeAll(byte[] data) throws IOException {
            AtomicBoolean timedOut = new AtomicBoolean();
            ScheduledFuture<?> guard = WindowsWatchdog.EXECUTOR.schedule(() -> {
                timedOut.set(true);
                try { file.close(); } catch (IOException ignored) {}
            }, IO_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            try {
                file.write(data);
            } catch (IOException error) {
                if (timedOut.get()) {
                    throw new SocketTimeoutException("Discord IPC pipe write timed out");
                }
                throw error;
            } finally {
                guard.cancel(false);
            }
        }

        @Override
        public void readFully(byte[] dst) throws IOException {
            AtomicBoolean timedOut = new AtomicBoolean();
            ScheduledFuture<?> guard = WindowsWatchdog.EXECUTOR.schedule(() -> {
                timedOut.set(true);
                try { file.close(); } catch (IOException ignored) {}
            }, IO_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            try {
                file.readFully(dst);
            } catch (IOException error) {
                if (timedOut.get()) {
                    throw new SocketTimeoutException("Discord IPC pipe read timed out");
                }
                throw error;
            } finally {
                guard.cancel(false);
            }
        }

        @Override public void close() throws IOException { file.close(); }
    }

    private static final class UnixSocketTransport implements Transport {
        private final String path;
        private final SocketChannel channel;
        private final Selector selector;

        private UnixSocketTransport(String path, SocketChannel channel, Selector selector) {
            this.path = path;
            this.channel = channel;
            this.selector = selector;
        }

        @Override public String path() { return path; }

        @Override
        public void writeAll(byte[] data) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(data);
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(IO_TIMEOUT_MS);
            while (buf.hasRemaining()) {
                int written = channel.write(buf);
                if (written < 0) throw new EOFException("Discord IPC socket closed during write");
                if (written == 0) {
                    awaitReady(SelectionKey.OP_WRITE, deadline, "Discord IPC socket write timed out");
                }
            }
        }

        @Override
        public void readFully(byte[] dst) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(dst);
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(IO_TIMEOUT_MS);
            while (buf.hasRemaining()) {
                int read = channel.read(buf);
                if (read < 0) throw new EOFException("Discord IPC socket closed during read");
                if (read == 0) {
                    awaitReady(SelectionKey.OP_READ, deadline, "Discord IPC socket read timed out");
                }
            }
        }

        private void awaitReady(int ops, long deadlineNanos, String timeoutMessage) throws IOException {
            long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
            if (remainingMs <= 0L) {
                throw new SocketTimeoutException(timeoutMessage);
            }
            SelectionKey key = channel.register(selector, ops);
            try {
                int ready = selector.select(remainingMs);
                selector.selectedKeys().clear();
                if (ready == 0) {
                    throw new SocketTimeoutException(timeoutMessage);
                }
            } finally {
                if (key.isValid()) key.interestOps(0);
            }
        }

        @Override
        public void close() throws IOException {
            IOException firstError = null;
            try {
                selector.close();
            } catch (IOException error) {
                firstError = error;
            }
            try {
                channel.close();
            } catch (IOException error) {
                if (firstError == null) firstError = error;
            }
            if (firstError != null) throw firstError;
        }
    }

    private static final class DiscordPipe implements AutoCloseable {
        private static final int OP_HANDSHAKE = 0;
        private static final int OP_FRAME = 1;
        private static final int OP_CLOSE = 2;
        private static final int OP_PING = 3;
        private static final int OP_PONG = 4;
        private static final int MAX_PAYLOAD_BYTES = 1024 * 1024;

        private final Transport transport;

        private DiscordPipe(Transport transport) {
            this.transport = transport;
        }

        static DiscordPipe connect(long applicationId) throws IOException {
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            return windows ? connectWindows(applicationId) : connectUnix(applicationId);
        }

        private static DiscordPipe connectWindows(long applicationId) throws IOException {
            IOException lastError = null;
            for (int index = 0; index < 10; index++) {
                String path = "\\\\.\\pipe\\discord-ipc-" + index;
                RandomAccessFile file = null;
                try {
                    file = new RandomAccessFile(path, "rw");
                    return handshake(new WindowsPipeTransport(path, file), applicationId);
                } catch (IOException error) {
                    lastError = error;
                    if (file != null) {
                        try { file.close(); } catch (IOException ignored) {}
                    }
                }
            }
            throw lastError == null ? new IOException("Discord IPC pipe not found") : lastError;
        }

        private static DiscordPipe connectUnix(long applicationId) throws IOException {
            IOException lastError = null;
            for (Path candidate : unixSocketCandidates()) {
                if (!Files.exists(candidate)) continue;
                SocketChannel channel = null;
                Selector selector = null;
                try {
                    channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                    channel.configureBlocking(false);
                    selector = Selector.open();
                    if (!channel.connect(UnixDomainSocketAddress.of(candidate))) {
                        SelectionKey key = channel.register(selector, SelectionKey.OP_CONNECT);
                        try {
                            int ready = selector.select(IO_TIMEOUT_MS);
                            selector.selectedKeys().clear();
                            if (ready == 0 || !channel.finishConnect()) {
                                throw new SocketTimeoutException("Discord IPC connect timed out");
                            }
                        } finally {
                            key.interestOps(0);
                        }
                    }
                    return handshake(new UnixSocketTransport(candidate.toString(), channel, selector), applicationId);
                } catch (IOException error) {
                    lastError = error;
                    if (selector != null) {
                        try { selector.close(); } catch (IOException ignored) {}
                    }
                    if (channel != null) {
                        try { channel.close(); } catch (IOException ignored) {}
                    }
                }
            }
            throw lastError == null ? new IOException("Discord IPC Unix socket not found") : lastError;
        }

        private static List<Path> unixSocketCandidates() {
            Set<String> dirs = new LinkedHashSet<>();
            addEnvDir(dirs, System.getenv("XDG_RUNTIME_DIR"));
            String xdg = System.getenv("XDG_RUNTIME_DIR");
            if (xdg != null && !xdg.isBlank()) {
                dirs.add(xdg + "/app/com.discordapp.Discord");
                dirs.add(xdg + "/app/com.discordapp.DiscordCanary");
                dirs.add(xdg + "/app/com.discordapp.DiscordPTB");
                dirs.add(xdg + "/app/dev.vencord.Vesktop");
                dirs.add(xdg + "/app/io.github.equicord.equibop");
                dirs.add(xdg + "/snap.discord");
            }
            addEnvDir(dirs, System.getenv("TMPDIR"));
            addEnvDir(dirs, System.getenv("TMP"));
            addEnvDir(dirs, System.getenv("TEMP"));
            dirs.add("/tmp");

            List<Path> paths = new ArrayList<>();
            for (String dir : dirs) {
                for (int i = 0; i < 10; i++) {
                    paths.add(Path.of(dir, "discord-ipc-" + i));
                }
            }
            return paths;
        }

        private static void addEnvDir(Set<String> dirs, String value) {
            if (value != null && !value.isBlank()) {
                dirs.add(value.endsWith("/") ? value.substring(0, value.length() - 1) : value);
            }
        }

        private static DiscordPipe handshake(Transport transport, long applicationId) throws IOException {
            DiscordPipe pipe = new DiscordPipe(transport);
            JsonObject handshake = new JsonObject();
            handshake.addProperty("v", 1);
            handshake.addProperty("client_id", Long.toUnsignedString(applicationId));
            pipe.writeFrame(OP_HANDSHAKE, handshake);
            Frame response = pipe.readApplicationFrame();
            if (response.opcode() != OP_FRAME) {
                throw new IOException("Unexpected Discord handshake opcode " + response.opcode());
            }
            String event = string(response.payload(), "evt");
            if (!"READY".equals(event)) {
                throw new IOException("Discord handshake rejected: " + response.payload());
            }
            return pipe;
        }

        void publish(PresenceSnapshot snapshot) throws IOException {
            JsonObject activity = new JsonObject();
            activity.addProperty("type", 0);
            if (!snapshot.details().isBlank()) {
                activity.addProperty("details", snapshot.details());
            }
            if (!snapshot.state().isBlank()) {
                activity.addProperty("state", snapshot.state());
            }
            if (snapshot.showTimer()) {
                JsonObject timestamps = new JsonObject();
                timestamps.addProperty("start", STARTED_AT);
                activity.add("timestamps", timestamps);
            }

            JsonObject assets = new JsonObject();
            if (!snapshot.largeImageKey().isBlank()) {
                assets.addProperty("large_image", snapshot.largeImageKey());
            }
            if (!snapshot.largeImageText().isBlank()) {
                assets.addProperty("large_text", snapshot.largeImageText());
            }
            if (!assets.isEmpty()) {
                activity.add("assets", assets);
            }

            sendActivityCommand(activity);
        }

        void clearActivity() throws IOException {
            sendActivityCommand(null);
        }

        private void sendActivityCommand(JsonObject activity) throws IOException {
            JsonObject args = new JsonObject();
            args.addProperty("pid", ProcessHandle.current().pid());
            if (activity != null) {
                args.add("activity", activity);
            }

            JsonObject command = new JsonObject();
            command.addProperty("cmd", "SET_ACTIVITY");
            command.add("args", args);
            command.addProperty("nonce", UUID.randomUUID().toString());

            writeFrame(OP_FRAME, command);
            Frame response = readApplicationFrame();
            if (response.opcode() != OP_FRAME) {
                throw new IOException("Unexpected Discord activity opcode " + response.opcode());
            }
            if ("ERROR".equals(string(response.payload(), "evt"))) {
                throw new IOException("Discord rejected activity: " + response.payload());
            }
        }

        private Frame readApplicationFrame() throws IOException {
            while (true) {
                Frame frame = readFrame();
                if (frame.opcode() == OP_PING) {
                    writeFrame(OP_PONG, frame.payload());
                    continue;
                }
                if (frame.opcode() == OP_CLOSE) {
                    throw new IOException("Discord closed IPC: " + frame.payload());
                }
                return frame;
            }
        }

        private Frame readFrame() throws IOException {
            byte[] header = new byte[8];
            transport.readFully(header);
            ByteBuffer headerBuffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int opcode = headerBuffer.getInt();
            int length = headerBuffer.getInt();
            if (length < 0 || length > MAX_PAYLOAD_BYTES) {
                throw new IOException("Invalid Discord IPC payload length " + length);
            }
            byte[] payload = new byte[length];
            transport.readFully(payload);
            JsonObject json;
            try {
                json = length == 0
                        ? new JsonObject()
                        : JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException error) {
                throw new IOException("Invalid Discord IPC JSON", error);
            }
            return new Frame(opcode, json);
        }

        private void writeFrame(int opcode, JsonObject payload) throws IOException {
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            ByteBuffer frame = ByteBuffer.allocate(8 + bytes.length).order(ByteOrder.LITTLE_ENDIAN);
            frame.putInt(opcode);
            frame.putInt(bytes.length);
            frame.put(bytes);
            transport.writeAll(frame.array());
        }

        String path() {
            return transport.path();
        }

        @Override
        public void close() throws IOException {
            try {
                JsonObject close = new JsonObject();
                close.addProperty("code", 1000);
                close.addProperty("message", "Client shutting down");
                writeFrame(OP_CLOSE, close);
            } catch (IOException ignored) {
            } finally {
                transport.close();
            }
        }

        private static JsonObject button(String label, String url) {
            JsonObject button = new JsonObject();
            button.addProperty("label", label);
            button.addProperty("url", url);
            return button;
        }

        private static String string(JsonObject object, String key) {
            return object != null && object.has(key) && !object.get(key).isJsonNull()
                    ? object.get(key).getAsString()
                    : "";
        }

        private record Frame(int opcode, JsonObject payload) {
        }
    }
}
