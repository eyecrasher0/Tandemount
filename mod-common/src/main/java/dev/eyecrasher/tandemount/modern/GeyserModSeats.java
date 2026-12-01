/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.modern;

import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets.Position;
import dev.eyecrasher.tandemount.modern.TandemRuntime.Ride;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/** Optional local Geyser projection on the supported modern mod loaders. */
final class GeyserModSeats {
    private final GeyserSeatPackets packets;
    private final Object api;
    private final Method isBedrock, isOpen, eventLoop, write, contents, removedIds;
    private final Constructor<?> bundle;
    private final Class<?> bundleType, removedType, respawnType;
    private final ConcurrentMap<Object, Viewer> viewers = new ConcurrentHashMap<Object, Viewer>();
    private final ConcurrentMap<Integer, Seat> helpers = new ConcurrentHashMap<Integer, Seat>();
    private final ConcurrentMap<Integer, Seat> horses = new ConcurrentHashMap<Integer, Seat>();

    static GeyserModSeats open() {
        Class<?> type;
        try { type = Class.forName("org.geysermc.geyser.api.GeyserApi"); }
        catch (ClassNotFoundException absent) { return null; }
        try { return new GeyserModSeats(type); }
        catch (Exception | LinkageError failure) {
            TandemRuntime.log("Geyser rear-seat projection unavailable: " + failure.getClass().getSimpleName());
            return null;
        }
    }

    private GeyserModSeats(Class<?> type) throws Exception {
        api = type.getMethod("api").invoke(null);
        isBedrock = type.getMethod("isBedrockPlayer", UUID.class);
        packets = new GeyserSeatPackets(Names.type("Interaction"), Names.field("EntityType.INTERACTION", null));
        Class<?> channel = Class.forName("io.netty.channel.Channel");
        isOpen = channel.getMethod("isOpen");
        eventLoop = channel.getMethod("eventLoop");
        write = channel.getMethod("writeAndFlush", Object.class);
        String game = "net.minecraft.network.protocol.game.";
        bundleType = Class.forName(game + "ClientboundBundlePacket");
        contents = bundleType.getMethod("subPackets");
        bundle = bundleType.getConstructor(Iterable.class);
        removedType = Class.forName(game + "ClientboundRemoveEntitiesPacket");
        removedIds = removedType.getMethod("entityIds");
        respawnType = Class.forName(game + "ClientboundRespawnPacket");
    }

    void joined(Object connection, Object player) throws Exception {
        if (!Boolean.TRUE.equals(isBedrock.invoke(api, Names.call("entity.uuid", player)))) return;
        Object channel = Names.field("Connection.channel", connection);
        viewers.put(connection, new Viewer(channel, (Executor) eventLoop.invoke(channel)));
    }

    void cleanup() {
        for (Map.Entry<Object, Viewer> entry : viewers.entrySet()) {
            try {
                if (!Boolean.TRUE.equals(isOpen.invoke(entry.getValue().channel))) viewers.remove(entry.getKey(), entry.getValue());
            } catch (ReflectiveOperationException failure) { viewers.remove(entry.getKey(), entry.getValue()); }
        }
    }

    void add(Ride ride) throws Exception {
        int[] ids = new int[ride.attachment.helpers.length];
        for (int i = 0; i < ids.length; i++) ids[i] = id(ride.attachment.helpers[i]);
        Position horse = point(ride.horse);
        double yaw = Math.toRadians(((Number) Names.call("entity.yaw", ride.horse)).doubleValue());
        Settings settings = TandemRuntime.SETTINGS;
        Seat seat = new Seat(id(ride.seat), id(ride.horse), (UUID) Names.call("entity.uuid", ride.seat), ids,
                new Position(horse.x + Math.sin(yaw) * settings.rear, horse.y + settings.height,
                        horse.z - Math.cos(yaw) * settings.rear), packets.metadata(id(ride.seat)));
        for (int helper : ids) helpers.put(helper, seat);
        horses.put(seat.horse, seat);
    }

    void remove(Ride ride) throws Exception {
        Seat seat = helpers.get(id(ride.seat));
        if (seat == null) return;
        List<Viewer> active = new ArrayList<Viewer>(viewers.values());
        AtomicInteger pending = new AtomicInteger(active.size() + 1);
        Runnable retired = () -> {
            if (pending.decrementAndGet() != 0) return;
            for (int helper : seat.helpers) helpers.remove(helper, seat);
            horses.remove(seat.horse, seat);
            for (Viewer viewer : viewers.values()) viewer.positions.remove(seat.id);
        };
        for (Viewer viewer : active) try { viewer.loop.execute(retired); }
        catch (RuntimeException disconnected) { retired.run(); }
        retired.run();
    }

    void move(Ride ride) throws Exception {
        Seat seat = helpers.get(id(ride.seat));
        if (seat == null) return;
        Position before = seat.position, now = point(ride.rider);
        if (before.x == now.x && before.y == now.y && before.z == now.z) return;
        seat.position = now;
        for (Viewer viewer : viewers.values()) {
            if (!viewer.positions.containsKey(seat.id)) continue;
            viewer.loop.execute(() -> {
                Position old = viewer.positions.get(seat.id), at = seat.position;
                if (old == null || old == at || helpers.get(seat.id) != seat) return;
                try {
                    write.invoke(viewer.channel, packets.movement(seat.id, old, at));
                    viewer.positions.replace(seat.id, old, at);
                } catch (ReflectiveOperationException failure) {
                    TandemRuntime.error("Bedrock rear-seat movement", failure);
                }
            });
        }
    }

    Object project(Object connection, Object packet) throws Exception {
        Viewer viewer = viewers.get(connection);
        if (viewer == null || helpers.isEmpty()) return packet;
        if (packet.getClass() == bundleType) {
            List<Object> result = new ArrayList<Object>();
            for (Object nested : (Iterable<?>) contents.invoke(packet)) project(viewer, nested, result);
            return result.isEmpty() ? null : bundle.newInstance(result);
        }
        List<Object> result = new ArrayList<Object>(2);
        project(viewer, packet, result);
        if (result.isEmpty()) return null;
        return result.size() == 1 ? result.get(0) : bundle.newInstance(result);
    }

    private void project(Viewer viewer, Object packet, List<Object> result) throws Exception {
        if (packet.getClass() == removedType) {
            for (Object id : (Iterable<?>) removedIds.invoke(packet)) viewer.positions.remove(id);
        } else if (packet.getClass() == respawnType) viewer.positions.clear();
        int spawn = packets.spawnEntity(packet);
        Seat seat = helpers.get(spawn);
        if (seat != null) {
            if (seat.id == spawn) {
                Position at = seat.position;
                result.add(packets.spawn(spawn, seat.uuid, at));
                result.add(seat.metadata);
                viewer.positions.put(spawn, at);
            }
            return;
        }
        if (helpers.containsKey(packets.nativePoseEntity(packet))) return;
        int vehicle = packets.mountVehicle(packet);
        seat = helpers.get(vehicle);
        if (seat != null && seat.id != vehicle) return;
        Seat horse = horses.get(vehicle);
        result.add(horse == null ? packet : packets.hidePassenger(packet, vehicle, horse.helpers[0]));
    }

    private static int id(Object entity) throws Exception { return (Integer) Names.call("entity.id", entity); }

    private static Position point(Object entity) throws Exception {
        return new Position((Double) Names.call("entity.x", entity), (Double) Names.call("entity.y", entity),
                (Double) Names.call("entity.z", entity));
    }

    private static final class Viewer {
        final Object channel;
        final Executor loop;
        final ConcurrentMap<Integer, Position> positions = new ConcurrentHashMap<Integer, Position>();

        Viewer(Object channel, Executor loop) { this.channel = channel; this.loop = loop; }
    }

    private static final class Seat {
        final int id, horse;
        final UUID uuid;
        final int[] helpers;
        final Object metadata;
        volatile Position position;

        Seat(int id, int horse, UUID uuid, int[] helpers, Position position, Object metadata) {
            this.id = id;
            this.horse = horse;
            this.uuid = uuid;
            this.helpers = helpers;
            this.position = position;
            this.metadata = metadata;
        }
    }
}
