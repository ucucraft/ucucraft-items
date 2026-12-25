package net.ucucraft.items.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

/**
 * Serves the generated resource pack from a small built-in HTTP server and offers it to
 * players as they join, so no separate web hosting is needed.
 *
 * <p>The download URL uses the address each player typed to connect, so the same server works
 * behind a public IP, a domain or a LAN address without configuration. Set
 * {@code resource-pack.host.public-address} to override it.
 */
public final class PackHost implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("ucucraft-items:resource-pack".getBytes(StandardCharsets.UTF_8));

    private final Plugin plugin;
    private HttpServer server;
    private ExecutorService executor;
    private String boundTo = "";

    private volatile byte[] bytes;
    private volatile String sha1;

    private boolean enabled;
    private boolean sendOnJoin;
    private boolean required;
    private int port;
    private String publicAddress = "";
    private Component prompt = Component.empty();

    public PackHost(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Reads {@code resource-pack} settings and starts, restarts or stops the web server to match. */
    public void configure(ConfigurationSection section) {
        enabled = section != null && section.getBoolean("host.enabled", true);
        sendOnJoin = section == null || section.getBoolean("send-on-join", true);
        required = section != null && section.getBoolean("required", false);
        port = section == null ? 8101 : section.getInt("host.port", 8101);
        String bind = section == null ? "0.0.0.0" : section.getString("host.bind", "0.0.0.0");
        publicAddress = section == null ? "" : Objects.requireNonNullElse(section.getString("host.public-address"), "").trim();
        String promptText = section == null ? "" : Objects.requireNonNullElse(section.getString("prompt"), "");
        prompt = promptText.isBlank() ? Component.empty() : MiniMessage.miniMessage().deserialize(promptText);

        String target = enabled ? bind + ":" + port : "";
        if (target.equals(boundTo)) {
            return;
        }
        stopServer();
        if (!enabled) {
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress(bind, port), 16);
            executor = Executors.newFixedThreadPool(2, runnable -> {
                Thread thread = new Thread(runnable, "UcucraftItems-PackHost");
                thread.setDaemon(true);
                return thread;
            });
            server.setExecutor(executor);
            server.createContext("/", this::handle);
            server.start();
            boundTo = target;
            plugin.getLogger().info("Serving the resource pack on " + target);
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Could not serve the resource pack on " + target
                    + ". Players will not get custom textures automatically.", e);
            stopServer();
        }
    }

    /**
     * Makes {@code zip} the pack players download. Online players get the new pack straight away
     * when its contents changed.
     *
     * @return the number of online players the pack was re-sent to
     */
    public int publish(File zip) throws IOException {
        byte[] data = Files.readAllBytes(zip.toPath());
        String hash = sha1(data);
        boolean changed = !hash.equals(sha1);
        bytes = data;
        sha1 = hash;
        int sent = 0;
        if (changed) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (send(player)) {
                    sent++;
                }
            }
        }
        return sent;
    }

    public void stop() {
        stopServer();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (sendOnJoin) {
            send(event.getPlayer());
        }
    }

    private boolean send(Player player) {
        if (!enabled || server == null || bytes == null) {
            return false;
        }
        String host = publicAddress.isEmpty() ? connectHost(player) : publicAddress;
        if (host == null) {
            plugin.getLogger().warning("Cannot tell which address " + player.getName()
                    + " used to connect; set resource-pack.host.public-address to send the pack.");
            return false;
        }
        URI uri = URI.create("http://" + host + ":" + port + "/" + sha1 + ".zip");
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, uri, sha1))
                .required(required)
                .prompt(prompt)
                .replace(false)
                .build());
        return true;
    }

    /** The host part of the address the player typed in their client, without Forge or SRV suffixes. */
    private static String connectHost(Player player) {
        InetSocketAddress virtualHost = player.getVirtualHost();
        if (virtualHost == null) {
            return null;
        }
        String host = virtualHost.getHostString();
        int nul = host.indexOf('\0');
        if (nul >= 0) {
            host = host.substring(0, nul);
        }
        // Minecraft 26.4 adds "?_o=..." to an address it looked up itself.
        int query = host.indexOf('?');
        if (query >= 0) {
            host = host.substring(0, query);
        }
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.isEmpty() || !host.matches("[A-Za-z0-9.:\\-\\[\\]]+")) {
            return null;
        }
        return host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] data = bytes;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            if (data == null || !(method.equals("GET") || method.equals("HEAD")) || !path.endsWith(".zip")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
            if (method.equals("HEAD")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            exchange.sendResponseHeaders(200, data.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(data);
            }
        }
    }

    private void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        boundTo = "";
    }

    private static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 is required by the Java platform", e);
        }
    }
}
