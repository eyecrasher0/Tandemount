/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount;

import dev.eyecrasher.tandemount.geyser.GeyserConnections;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets.Position;
import dev.eyecrasher.tandemount.geyser.GeyserSeatView;
import dev.eyecrasher.tandemount.geyser.GeyserSeatView.Seat;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;

/** Projects one Bedrock view per local Geyser connection without changing native riding. */
final class BedrockSeats {
    private final TandemountPlugin plugin;
    private final GeyserSeatPackets packets;
    private final GeyserConnections connections;
    private final Method trackedBy;
    private final ConcurrentMap<UUID, Viewer> viewers = new ConcurrentHashMap<UUID, Viewer>();
    private final ConcurrentMap<Integer, Seat> helpers = new ConcurrentHashMap<Integer, Seat>();
    private final ConcurrentMap<Integer, Seat> horses = new ConcurrentHashMap<Integer, Seat>();

    static BedrockSeats open(TandemountPlugin plugin) {
        if (!supported(plugin.nativeAccess.minecraft) || plugin.nativeAccess.attachment == null) return null;
        Plugin geyser = plugin.getServer().getPluginManager().getPlugin("Geyser-Spigot");
        if (geyser == null || !geyser.isEnabled()) return null;
        try { return new BedrockSeats(plugin, geyser); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            plugin.getLogger().warning("Geyser rear-seat projection unavailable: " + unavailable);
            return null;
        }
    }

    private static boolean supported(String minecraft) {
        String[] version = minecraft.split("\\.");
        int major = Integer.parseInt(version[0]), minor = Integer.parseInt(version[1]);
        return major > 1 || minor > 20 || minor == 20 && version.length == 3 && Integer.parseInt(version[2]) >= 5;
    }

    private BedrockSeats(TandemountPlugin plugin, Plugin geyser) throws ReflectiveOperationException {
        this.plugin = plugin;
        Class<?> api = Class.forName("org.geysermc.geyser.api.GeyserApi", true, geyser.getClass().getClassLoader());
        connections = new GeyserConnections(api);
        trackedBy = Entity.class.getMethod("getTrackedBy");
        packets = plugin.nativeAccess.attachment.geyserPackets();
    }

    Viewer viewer(Player player, Object channel, Executor loop) {
        return connections.matches(player.getUniqueId(), channel) ? new Viewer(player, loop) : null;
    }

    void connect(Viewer viewer, Object context) {
        viewer.context = context;
        viewers.put(viewer.player.getUniqueId(), viewer);
    }

    void disconnect(Viewer viewer) {
        viewers.remove(viewer.player.getUniqueId(), viewer);
        viewer.view.clear();
    }

    void clear() {
        viewers.clear();
        helpers.clear();
        horses.clear();
    }

    void add(Ride ride) throws ReflectiveOperationException {
        int[] ids = new int[ride.helpers.length];
        for (int i = 0; i < ids.length; i++) ids[i] = ride.helpers[i].getEntityId();
        Seat projection = new Seat(ride.seat.getEntityId(), ride.seat.getUniqueId(), ride.horse.getEntityId(),
                ride.rider.getEntityId(), ids, packets);
        for (int helper : projection.helpers) helpers.put(helper, projection);
        horses.put(projection.horse, projection);
    }

    void remove(int id) {
        Seat projection = helpers.get(id);
        if (projection == null) return;
        for (int helper : projection.helpers) helpers.remove(helper, projection);
        horses.remove(projection.horse, projection);
        for (Viewer viewer : viewers.values()) viewer.view.forget(id);
    }

    void move(Ride ride) throws ReflectiveOperationException {
        Seat projection = helpers.get(ride.seat.getEntityId());
        if (projection == null || viewers.isEmpty() || !plugin.scheduler.owns(ride.seat)
                || !plugin.scheduler.owns(ride.rider)) return;
        Set<Player> riderTracking = tracking(ride.rider);
        Location location = ride.rider.getLocation();
        Position at = new Position(location.getX(), location.getY(), location.getZ());
        for (Player player : tracking(ride.seat)) {
            Viewer viewer = viewers.get(player.getUniqueId());
            if (viewer != null && viewer.player == player && (player == ride.rider || riderTracking.contains(player)))
                viewer.view.move(projection, at);
        }
    }

    @SuppressWarnings("unchecked")
    private Set<Player> tracking(Entity entity) throws ReflectiveOperationException {
        return (Set<Player>) Reflect.call(trackedBy, entity);
    }

    final class Viewer {
        final Player player;
        final GeyserSeatView view;
        Object context;

        Viewer(Player player, Executor loop) {
            this.player = player;
            view = new GeyserSeatView(packets, helpers, horses, player.getEntityId(), loop, this::write,
                    failure -> plugin.debug("Could not update a Bedrock rear seat", failure));
        }

        private void write(List<Object> updates) throws ReflectiveOperationException {
            for (Object update : updates) Reflect.call(context, "write", update);
            Reflect.call(context, "flush");
        }
    }
}
