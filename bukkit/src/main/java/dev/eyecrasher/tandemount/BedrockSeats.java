/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount;

import dev.eyecrasher.tandemount.geyser.GeyserConnections;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets.Position;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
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
        viewer.positions.clear();
    }

    void clear() {
        viewers.clear();
        helpers.clear();
        horses.clear();
    }

    void add(Ride ride) throws ReflectiveOperationException {
        Location at = ride.horse.getLocation();
        Settings settings = ride.plugin.settings;
        double yaw = Math.toRadians(at.getYaw());
        double height = plugin.nativeAccess.attachment.passengerHeight(ride.seat, ride.rider);
        at.add(Math.sin(yaw) * settings.rearward, settings.vertical - height, -Math.cos(yaw) * settings.rearward);
        Reflect.call(plugin.nativeAccess.position, ride.nativeSeat, at.getX(), at.getY(), at.getZ());
        Seat projection = new Seat(ride, height, packets.metadata(ride.seat.getEntityId()));
        for (int helper : projection.helpers) helpers.put(helper, projection);
        horses.put(projection.horse, projection);
    }

    void remove(int id) {
        Seat projection = helpers.get(id);
        if (projection == null) return;
        for (int helper : projection.helpers) helpers.remove(helper, projection);
        horses.remove(projection.horse, projection);
        for (Viewer viewer : viewers.values()) viewer.positions.remove(id);
    }

    void move(Ride ride) throws ReflectiveOperationException {
        Seat projection = helpers.get(ride.seat.getEntityId());
        if (projection == null || viewers.isEmpty()) return;
        Location location = ride.rider.getLocation();
        Position at = new Position(location.getX(), location.getY(), location.getZ());
        @SuppressWarnings("unchecked")
        Set<Player> tracking = (Set<Player>) Reflect.call(trackedBy, ride.seat);
        for (Player player : tracking) {
            Viewer viewer = viewers.get(player.getUniqueId());
            if (viewer != null && viewer.player == player) viewer.send(projection, at);
        }
    }

    Object project(Viewer viewer, Object packet) throws ReflectiveOperationException {
        packets.retireTracking(packet, viewer.positions);
        int spawned = packets.spawnEntity(packet);
        Seat projection = helpers.get(spawned);
        if (projection != null) {
            if (projection.id != spawned) return null;
            Position at = packets.spawnPosition(packet, projection.riderHeight);
            Object replacement = packets.spawn(spawned, projection.uuid, at);
            viewer.positions.put(spawned, at);
            return replacement;
        }
        if (helpers.containsKey(packets.nativePoseEntity(packet))) return null;
        int vehicle = packets.mountVehicle(packet);
        projection = helpers.get(vehicle);
        if (projection != null && projection.id != vehicle) return null;
        Seat onHorse = horses.get(vehicle);
        return onHorse == null ? packet : packets.hidePassenger(packet, vehicle, onHorse.helpers[0]);
    }

    Object spawnMetadata(Object packet) throws ReflectiveOperationException {
        int id = packets.spawnEntity(packet);
        Seat projection = helpers.get(id);
        return projection != null && projection.id == id ? projection.metadata : null;
    }

    final class Viewer {
        final Player player;
        final Executor loop;
        Object context;
        final ConcurrentMap<Integer, Position> positions = new ConcurrentHashMap<Integer, Position>();

        Viewer(Player player, Executor loop) { this.player = player; this.loop = loop; }

        void send(Seat projection, Position at) {
            Position previous = positions.get(projection.id);
            if (previous == null || previous.same(at)) return;
            loop.execute(() -> {
                if (positions.get(projection.id) != previous || helpers.get(projection.id) != projection
                        || viewers.get(player.getUniqueId()) != this) return;
                try {
                    Reflect.call(context, "writeAndFlush", packets.movement(projection.id, previous, at));
                    positions.replace(projection.id, previous, at);
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    plugin.debug("Could not update a Bedrock rear seat", failure);
                }
            });
        }
    }

    private static final class Seat {
        final int id, horse;
        final UUID uuid;
        final int[] helpers;
        final Object metadata;
        final double riderHeight;

        Seat(Ride ride, double riderHeight, Object metadata) {
            id = ride.seat.getEntityId();
            uuid = ride.seat.getUniqueId();
            horse = ride.horse.getEntityId();
            helpers = new int[ride.helpers.length];
            for (int i = 0; i < helpers.length; i++) helpers[i] = ride.helpers[i].getEntityId();
            this.metadata = metadata;
            this.riderHeight = riderHeight;
        }
    }
}
