/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.geyser;

import dev.eyecrasher.tandemount.geyser.GeyserSeatPackets.Position;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class GeyserSeatView {
    private static final long STATIONARY_REFRESH_NANOS = TimeUnit.SECONDS.toNanos(1);

    public static final class Seat {
        public final int id, horse, rider;
        public final int[] helpers;
        final UUID uuid;
        final Object metadata;

        public Seat(int id, UUID uuid, int horse, int rider, int[] helpers, GeyserSeatPackets packets)
                throws ReflectiveOperationException {
            this.id = id;
            this.uuid = uuid;
            this.horse = horse;
            this.rider = rider;
            this.helpers = helpers;
            this.metadata = packets.metadata(id);
        }
    }

    public interface Sink {
        void write(List<Object> packets) throws ReflectiveOperationException;
    }

    private static final class Pairing {
        final Seat seat;
        volatile Position position;
        volatile long lastUpdate;

        Pairing(Seat seat) { this.seat = seat; }
    }

    private final GeyserSeatPackets packets;
    private final Map<Integer, Seat> helpers, horses;
    private final ConcurrentMap<Integer, Pairing> paired = new ConcurrentHashMap<>();
    private final int player;
    private final Pairing self = new Pairing(null);
    private final Executor loop;
    private final Sink sink;
    private final Consumer<Exception> error;

    public GeyserSeatView(GeyserSeatPackets packets, Map<Integer, Seat> helpers, Map<Integer, Seat> horses,
                          int player, Executor loop, Sink sink, Consumer<Exception> error) {
        this.packets = packets;
        this.helpers = helpers;
        this.horses = horses;
        this.player = player;
        this.loop = loop;
        this.sink = sink;
        this.error = error;
    }

    public void clear() { paired.clear(); }

    public void close() throws ReflectiveOperationException {
        List<Object> result = new ArrayList<>();
        try {
            retireAll(result);
            if (!result.isEmpty()) sink.write(result);
        } finally { clear(); }
    }

    public void move(Seat seat, Position at) {
        Pairing actor = paired.get(seat.id), rider = playerPairing(seat.rider);
        if (actor == null || actor.seat != seat || rider == null) return;
        Position before = actor.position;
        boolean stationary = before != null && before.same(at);
        if (stationary && (player == seat.rider || !refreshDue(actor))) return;
        loop.execute(() -> {
            if (paired.get(seat.id) != actor || playerPairing(seat.rider) != rider
                    || actor.position != before || helpers.get(seat.id) != seat
                    || stationary && !refreshDue(actor)) return;
            try {
                if (before == null) {
                    sink.write(Arrays.asList(packets.spawn(seat.id, seat.uuid, at), seat.metadata,
                            packets.passengers(seat.id, seat.rider)));
                } else {
                    Object update = stationary ? packets.absoluteMovement(seat.id, at)
                            : packets.movement(seat.id, before, at);
                    sink.write(Collections.singletonList(update));
                }
                actor.lastUpdate = System.nanoTime();
                if (!stationary) actor.position = at;
            } catch (ReflectiveOperationException | RuntimeException failure) { error.accept(failure); }
        });
    }

    private static boolean refreshDue(Pairing actor) {
        return System.nanoTime() - actor.lastUpdate >= STATIONARY_REFRESH_NANOS;
    }

    private Pairing playerPairing(int id) { return player == id ? self : paired.get(id); }

    public List<Object> project(Object packet) throws ReflectiveOperationException {
        List<Object> result = new ArrayList<>();
        Iterable<?> contents = packets.bundleContents(packet);
        if (contents == null) {
            project(packet, result);
            return result;
        }
        for (Object nested : contents) project(nested, result);
        return result.isEmpty() ? result : Collections.singletonList(packets.bundle(result));
    }

    private void project(Object packet, List<Object> result) throws ReflectiveOperationException {
        if (packets.isRespawn(packet)) {
            retireAll(result);
            clear();
        }
        List<Integer> removed = packets.removedEntities(packet);
        if (!removed.isEmpty()) {
            for (int id : removed) retire(paired.remove(id), false, result);
            for (Pairing actor : paired.values())
                if (actor.seat != null && removed.contains(actor.seat.rider)) retire(actor, true, result);
        }
        int spawned = packets.spawnEntity(packet);
        if (spawned >= 0) {
            Seat seat = helpers.get(spawned);
            if (seat != null) {
                if (seat.id == spawned) paired.put(spawned, new Pairing(seat));
                return;
            }
            if (packets.isPlayerSpawn(packet)) paired.put(spawned, new Pairing(null));
        }
        int pose = packets.nativePoseEntity(packet);
        Seat helper = helpers.get(pose);
        if (packets.isPositionCorrection(packet)) {
            Seat seat = helper == null ? horses.get(pose) : helper;
            if (seat != null && (pose == seat.id || pose == seat.horse)) {
                Pairing actor = paired.get(seat.id);
                if (actor != null && actor.seat == seat && playerPairing(seat.rider) != null) {
                    Position at = actor.position;
                    if (at != null) result.add(packets.absoluteMovement(seat.id, at));
                }
            }
        }
        if (helper != null) return;
        int vehicle = packets.mountVehicle(packet);
        Seat seat = helpers.get(vehicle);
        if (seat != null) {
            if (vehicle == seat.id && !packets.hasPassenger(packet, seat.rider))
                retire(paired.remove(vehicle), true, result);
            return;
        }
        Seat horse = horses.get(vehicle);
        result.add(horse == null ? packet : packets.hidePassenger(packet, vehicle, horse.helpers[0]));
    }

    private void retireAll(List<Object> result) throws ReflectiveOperationException {
        for (Pairing actor : paired.values()) retire(actor, true, result);
    }

    private void retire(Pairing actor, boolean removeActor, List<Object> result) throws ReflectiveOperationException {
        if (actor == null || actor.position == null) return;
        result.add(packets.passengers(actor.seat.id));
        if (removeActor) result.add(packets.removeEntity(actor.seat.id));
        actor.position = null;
    }
}
