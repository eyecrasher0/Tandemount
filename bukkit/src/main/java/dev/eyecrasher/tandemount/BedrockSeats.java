/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount;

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

/** Projects one Bedrock view per local Geyser connection without changing native riding. */
final class BedrockSeats {
    private final TandemountPlugin plugin;
    private final GeyserSeatPackets packets;
    private final Object geyserApi;
    private final Method isBedrock, trackedBy;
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
        geyserApi = Reflect.call(api.getMethod("api"), (Object) null);
        isBedrock = api.getMethod("isBedrockPlayer", UUID.class);
        trackedBy = Entity.class.getMethod("getTrackedBy");
        packets = plugin.nativeAccess.attachment.geyserPackets();
    }

    boolean isBedrock(UUID player) {
        try { return Boolean.TRUE.equals(Reflect.call(isBedrock, geyserApi, player)); }
        catch (ReflectiveOperationException | RuntimeException failure) {
            plugin.debug("Could not identify a Geyser viewer", failure);
            return false;
        }
    }

    void connect(UUID player, Object listener, Object context) { viewers.put(player, new Viewer(listener, context)); }

    void disconnect(UUID player, Object listener) {
        viewers.computeIfPresent(player, (id, viewer) -> viewer.listener == listener ? null : viewer);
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
        at.add(Math.sin(yaw) * settings.rearward, settings.vertical, -Math.cos(yaw) * settings.rearward);
        Seat projection = new Seat(ride, point(at), packets.metadata(ride.seat.getEntityId()));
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
        if (projection == null) return;
        Location at = ride.rider.getLocation();
        Position old = projection.position;
        if (old.x == at.getX() && old.y == at.getY() && old.z == at.getZ()) return;
        projection.position = point(at);
        if (viewers.isEmpty()) return;
        @SuppressWarnings("unchecked")
        Set<Player> tracking = (Set<Player>) Reflect.call(trackedBy, ride.seat);
        for (Player player : tracking) {
            Viewer viewer = viewers.get(player.getUniqueId());
            if (viewer != null) viewer.send(projection);
        }
    }

    Object project(UUID player, Object packet) throws ReflectiveOperationException {
        int spawned = packets.spawnEntity(packet);
        Seat projection = helpers.get(spawned);
        if (projection != null) {
            if (projection.id != spawned) return null;
            Position at = projection.position;
            Viewer viewer = viewers.get(player);
            if (viewer != null) viewer.positions.put(spawned, at);
            return packets.spawn(spawned, projection.uuid, at);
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

    private final class Viewer {
        final Object listener, context, executor;
        final ConcurrentMap<Integer, Position> positions = new ConcurrentHashMap<Integer, Position>();

        Viewer(Object listener, Object context) {
            this.listener = listener;
            this.context = context;
            try { executor = Reflect.call(context, "executor"); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }

        void send(Seat projection) throws ReflectiveOperationException {
            Reflect.call(executor, "execute", (Runnable) () -> {
                Position old = positions.get(projection.id), at = projection.position;
                if (old == null || old == at || helpers.get(projection.id) != projection) return;
                try {
                    Reflect.call(context, "writeAndFlush", packets.movement(projection.id, old, at));
                    positions.replace(projection.id, old, at);
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    plugin.debug("Could not update a Bedrock rear seat", failure);
                }
            });
        }
    }

    private static Position point(Location location) {
        return new Position(location.getX(), location.getY(), location.getZ());
    }

    private static final class Seat {
        final int id, horse;
        final UUID uuid;
        final int[] helpers;
        final Object metadata;
        volatile Position position;

        Seat(Ride ride, Position position, Object metadata) {
            id = ride.seat.getEntityId();
            uuid = ride.seat.getUniqueId();
            horse = ride.horse.getEntityId();
            helpers = new int[ride.helpers.length];
            for (int i = 0; i < helpers.length; i++) helpers[i] = ride.helpers[i].getEntityId();
            this.metadata = metadata;
            this.position = position;
        }
    }
}
