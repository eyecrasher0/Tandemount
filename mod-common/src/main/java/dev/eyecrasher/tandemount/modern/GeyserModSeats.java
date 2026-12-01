/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.modern;

import dev.eyecrasher.tandemount.geyser.GeyserConnections;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets;
import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets.Position;
import dev.eyecrasher.tandemount.geyser.GeyserSeatView;
import dev.eyecrasher.tandemount.geyser.GeyserSeatView.Seat;
import dev.eyecrasher.tandemount.modern.TandemRuntime.Ride;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/** Optional local Geyser projection on the supported modern mod loaders. */
final class GeyserModSeats {
    private final GeyserSeatPackets packets;
    private final GeyserConnections connections;
    private final Method isOpen, eventLoop, write;
    private final ConcurrentMap<Object, Viewer> viewers = new ConcurrentHashMap<Object, Viewer>();
    private final ConcurrentMap<Integer, Seat> helpers = new ConcurrentHashMap<Integer, Seat>();
    private final ConcurrentMap<Integer, Seat> horses = new ConcurrentHashMap<Integer, Seat>();

    static GeyserModSeats open() {
        try { return new GeyserModSeats(Class.forName("org.geysermc.geyser.api.GeyserApi")); }
        catch (ClassNotFoundException absent) { return null; }
        catch (Exception | LinkageError failure) {
            TandemRuntime.log("Geyser rear-seat projection unavailable: " + failure.getClass().getSimpleName());
            return null;
        }
    }

    private GeyserModSeats(Class<?> type) throws Exception {
        connections = new GeyserConnections(type);
        packets = new GeyserSeatPackets(Names.type("Interaction"), Names.field("EntityType.INTERACTION", null),
                Names.field("EntityType.PLAYER", null));
        Class<?> channel = Class.forName("io.netty.channel.Channel");
        isOpen = channel.getMethod("isOpen");
        eventLoop = channel.getMethod("eventLoop");
        write = channel.getMethod("writeAndFlush", Object.class);
    }

    void joined(Object connection, Object player) throws Exception {
        Object channel = Names.field("Connection.channel", connection);
        if (!connections.matches((UUID) Names.call("entity.uuid", player), channel)) return;
        viewers.put(connection, new Viewer(channel, (Executor) eventLoop.invoke(channel), id(player)));
    }

    void cleanup() {
        for (Map.Entry<Object, Viewer> entry : viewers.entrySet()) {
            try {
                if (Boolean.TRUE.equals(isOpen.invoke(entry.getValue().channel))) continue;
            } catch (ReflectiveOperationException unavailable) {
                TandemRuntime.error("Bedrock rear-seat connection", unavailable);
            }
            if (viewers.remove(entry.getKey(), entry.getValue())) entry.getValue().view.clear();
        }
    }

    void add(Ride ride) throws Exception {
        int[] ids = new int[ride.attachment.helpers.length];
        for (int i = 0; i < ids.length; i++) ids[i] = id(ride.attachment.helpers[i]);
        Seat seat = new Seat(id(ride.seat), (UUID) Names.call("entity.uuid", ride.seat), id(ride.horse),
                id(ride.rider), ids, packets);
        for (int helper : ids) helpers.put(helper, seat);
        horses.put(seat.horse, seat);
    }

    void remove(Ride ride) throws Exception {
        Seat seat = helpers.get(id(ride.seat));
        if (seat == null) return;
        afterWrites(() -> {
            for (int helper : seat.helpers) helpers.remove(helper, seat);
            horses.remove(seat.horse, seat);
        });
    }

    void afterWrites(Runnable finished) {
        List<Viewer> active = new ArrayList<Viewer>(viewers.values());
        AtomicInteger pending = new AtomicInteger(active.size() + 1);
        Runnable retired = () -> {
            if (pending.decrementAndGet() == 0) finished.run();
        };
        for (Viewer viewer : active) try { viewer.loop.execute(retired); }
        catch (RuntimeException disconnected) { retired.run(); }
        retired.run();
    }

    void move(Ride ride, Object tracker) throws Exception {
        Seat seat = helpers.get(id(ride.seat));
        if (seat == null || tracker == null || viewers.isEmpty()) return;
        Position at = new Position((Double) Names.call("entity.x", ride.rider),
                (Double) Names.call("entity.y", ride.rider), (Double) Names.call("entity.z", ride.rider));
        Object synchronizer = Names.field("ServerEntity.synchronizer", tracker);
        Object chunkMap = Names.field("TrackedEntity.chunkMap", synchronizer);
        Map<?, ?> tracked = (Map<?, ?>) Names.field("ChunkMap.entityMap", chunkMap);
        Object rider = tracked.get(seat.rider);
        Set<?> riderTracking = rider == null ? Collections.emptySet() : (Set<?>) Names.field("TrackedEntity.seenBy", rider);
        Object riderListener = Names.field("ServerPlayer.connection", ride.rider);
        for (Object listener : (Set<?>) Names.field("TrackedEntity.seenBy", synchronizer)) {
            if (listener != riderListener && !riderTracking.contains(listener)) continue;
            Object connection = Names.field("ServerCommonPacketListenerImpl.connection", listener);
            Viewer viewer = viewers.get(connection);
            if (viewer != null) viewer.view.move(seat, at);
        }
    }

    Object project(Object connection, Object packet) throws ReflectiveOperationException {
        Viewer viewer = viewers.get(connection);
        if (viewer == null) return packet;
        List<Object> result = viewer.view.project(packet);
        if (result.isEmpty()) return null;
        return result.size() == 1 ? result.get(0) : packets.bundle(result);
    }

    private static int id(Object entity) throws Exception { return (Integer) Names.call("entity.id", entity); }

    private final class Viewer {
        final Object channel;
        final Executor loop;
        final GeyserSeatView view;

        Viewer(Object channel, Executor loop, int player) {
            this.channel = channel;
            this.loop = loop;
            view = new GeyserSeatView(packets, helpers, horses, player, loop, this::send,
                    failure -> TandemRuntime.error("Bedrock rear-seat movement", failure));
        }

        private void send(List<Object> updates) throws ReflectiveOperationException {
            for (Object update : updates) write.invoke(channel, update);
        }
    }
}
