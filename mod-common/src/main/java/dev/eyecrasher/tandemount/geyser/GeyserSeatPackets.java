/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.geyser;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Vanilla packets used to show one Geyser viewer the rear seat's projection. */
public final class GeyserSeatPackets {
    private static final String GAME = "net.minecraft.network.protocol.game.";
    // Geyser's player attachment to a zero-height Interaction is -0.35 blocks.
    private static final double HEIGHT = 0.35;
    private final Class<?> spawnType, dataType, teleportType, motionType, syncType, mountsType, removeType, respawnType;
    private final Class<?> bundleType;
    private final Field spawnId, spawnTypeField, dataId, teleportId, motionId, syncId, mountId, riders, removedIds;
    private final Constructor<?> spawn, metadata, vector, sync, position, relative, remove, bundle;
    private final Method positionPath, wrap, release, contents;
    private final Constructor<?> buffer, readMount, readTeleport;
    private final Object interaction, playerType, zeroMotion;
    private final List<Object> zeroDimensions;

    public static final class Position {
        public final double x, y, z;

        public Position(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public boolean same(Position other) {
            return x == other.x && y == other.y && z == other.z;
        }
    }

    public GeyserSeatPackets(Class<?> interactionClass, Object interaction, Object playerType) throws ReflectiveOperationException {
        this.interaction = interaction;
        this.playerType = playerType;
        spawnType = type(GAME + "ClientboundAddEntityPacket", GAME + "PacketPlayOutSpawnEntity");
        dataType = type(GAME + "ClientboundSetEntityDataPacket", GAME + "PacketPlayOutEntityMetadata");
        teleportType = type(GAME + "ClientboundTeleportEntityPacket", GAME + "PacketPlayOutEntityTeleport");
        motionType = type(GAME + "ClientboundMoveEntityPacket", GAME + "PacketPlayOutEntity");
        mountsType = type(GAME + "ClientboundSetPassengersPacket", GAME + "PacketPlayOutMount");
        removeType = type(GAME + "ClientboundRemoveEntitiesPacket", GAME + "PacketPlayOutEntityDestroy");
        respawnType = type(GAME + "ClientboundRespawnPacket", GAME + "PacketPlayOutRespawn");
        removedIds = instanceField(removeType, Class.forName("it.unimi.dsi.fastutil.ints.IntList"));
        remove = removeType.getConstructor(int[].class);
        bundleType = type(GAME + "ClientboundBundlePacket", GAME + "PacketPlayOutBundle");
        bundle = reader(bundleType, Iterable.class);
        contents = Arrays.stream(bundleType.getMethods())
                .filter(method -> method.getParameterCount() == 0 && Iterable.class.isAssignableFrom(method.getReturnType()))
                .findFirst().orElseThrow(() -> new NoSuchMethodException("Native bundle contents"));
        Class<?> possibleSync;
        try { possibleSync = Class.forName(GAME + "ClientboundEntityPositionSyncPacket"); }
        catch (ClassNotFoundException old) { possibleSync = null; }
        syncType = possibleSync;
        spawnId = instanceField(spawnType, int.class);
        dataId = instanceField(dataType, int.class);
        teleportId = instanceField(teleportType, int.class);
        motionId = instanceField(motionType, int.class);
        syncId = syncType == null ? null : instanceField(syncType, int.class);
        mountId = instanceField(mountsType, int.class);
        riders = instanceField(mountsType, int[].class);
        Class<?> vec = type("net.minecraft.world.phys.Vec3", "net.minecraft.world.phys.Vec3D");
        Class<?> entityType = type("net.minecraft.world.entity.EntityType", "net.minecraft.world.entity.EntityTypes");
        spawnTypeField = instanceField(spawnType, entityType);
        vector = vec.getConstructor(double.class, double.class, double.class);
        zeroMotion = vector.newInstance(0d, 0d, 0d);
        spawn = spawnType.getConstructor(int.class, UUID.class, double.class, double.class, double.class,
                float.class, float.class, entityType, int.class, vec, double.class);
        metadata = dataType.getConstructor(int.class, List.class);
        zeroDimensions = dimensions(interactionClass);
        Class<?> bytes = Class.forName("io.netty.buffer.ByteBuf");
        Class<?> serializer = type("net.minecraft.network.FriendlyByteBuf", "net.minecraft.network.PacketDataSerializer");
        buffer = serializer.getConstructor(bytes);
        wrap = Class.forName("io.netty.buffer.Unpooled").getMethod("wrappedBuffer", byte[].class);
        release = bytes.getMethod("release");
        readMount = reader(mountsType, serializer);
        readTeleport = syncType == null ? reader(teleportType, serializer) : null;
        relative = syncType == null ? type(motionType.getName() + "$Pos", motionType.getName() + "$PacketPlayOutRelEntityMove")
                .getConstructor(int.class, short.class, short.class, short.class, boolean.class) : null;
        sync = syncType == null ? null : syncConstructor(syncType);
        Class<?> value = sync == null ? null : sync.getParameterTypes()[1];
        positionPath = sync != null && sync.getParameterTypes().length == 5 ? factory(value, value, vec) : null;
        position = sync != null && positionPath == null ? value.getConstructor(vec, vec, float.class, float.class) : null;
    }

    Object spawn(int id, UUID uuid, Position at) throws ReflectiveOperationException {
        return spawn.newInstance(id, uuid, at.x, at.y + HEIGHT, at.z, 0f, 0f, interaction, 0, zeroMotion, 0d);
    }

    Object metadata(int id) throws ReflectiveOperationException {
        return metadata.newInstance(id, zeroDimensions);
    }

    Object movement(int id, Position previous, Position at) throws ReflectiveOperationException {
        if (sync != null) return absoluteMovement(id, at);
        long dx = quantize(at.x) - quantize(previous.x);
        long dy = quantize(at.y + HEIGHT) - quantize(previous.y + HEIGHT);
        long dz = quantize(at.z) - quantize(previous.z);
        if (fitsDelta(dx) && fitsDelta(dy) && fitsDelta(dz))
            return relative.newInstance(id, (short) dx, (short) dy, (short) dz, false);
        return absoluteMovement(id, at);
    }

    private static long quantize(double coordinate) { return Math.round(coordinate * 4096); }
    private static boolean fitsDelta(long distance) { return distance >= Short.MIN_VALUE && distance <= Short.MAX_VALUE; }

    Object absoluteMovement(int id, Position at) throws ReflectiveOperationException {
        if (sync == null) return absoluteTeleport(id, at);
        Object xyz = vector.newInstance(at.x, at.y + HEIGHT, at.z);
        if (positionPath != null) return sync.newInstance(id, positionPath.invoke(null, xyz), 0f, 0f, false);
        return sync.newInstance(id, position.newInstance(xyz, zeroMotion, 0f, 0f), false);
    }

    private Object absoluteTeleport(int id, Position at) throws ReflectiveOperationException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        varInt(bytes, id);
        try {
            DataOutputStream values = new DataOutputStream(bytes);
            values.writeDouble(at.x);
            values.writeDouble(at.y + HEIGHT);
            values.writeDouble(at.z);
            values.writeByte(0);
            values.writeByte(0);
            values.writeBoolean(false);
        } catch (IOException impossible) {
            throw new IllegalStateException("Memory packet stream failed", impossible);
        }
        return read(readTeleport, bytes);
    }

    int spawnEntity(Object packet) throws IllegalAccessException {
        return packet.getClass() == spawnType ? spawnId.getInt(packet) : -1;
    }

    boolean isPlayerSpawn(Object packet) throws IllegalAccessException {
        return spawnTypeField.get(packet) == playerType;
    }

    @SuppressWarnings("unchecked")
    List<Integer> removedEntities(Object packet) throws IllegalAccessException {
        return packet.getClass() == removeType ? (List<Integer>) removedIds.get(packet) : Collections.emptyList();
    }

    boolean isRespawn(Object packet) { return packet.getClass() == respawnType; }

    Object removeEntity(int id) throws ReflectiveOperationException { return remove.newInstance(new int[]{id}); }

    Iterable<?> bundleContents(Object packet) throws ReflectiveOperationException {
        return packet.getClass() == bundleType ? (Iterable<?>) contents.invoke(packet) : null;
    }

    public Object bundle(List<Object> packets) throws ReflectiveOperationException { return bundle.newInstance(packets); }

    boolean isPositionCorrection(Object packet) {
        return packet.getClass() == teleportType || packet.getClass() == syncType;
    }

    int nativePoseEntity(Object packet) throws IllegalAccessException {
        Class<?> type = packet.getClass();
        if (type == dataType) return dataId.getInt(packet);
        if (type == teleportType) return teleportId.getInt(packet);
        if (type == syncType) return syncId.getInt(packet);
        if (motionType.isInstance(packet)) return motionId.getInt(packet);
        return -1;
    }

    int mountVehicle(Object packet) throws IllegalAccessException {
        return packet.getClass() == mountsType ? mountId.getInt(packet) : -1;
    }

    boolean hasPassenger(Object packet, int passenger) throws IllegalAccessException {
        for (int id : (int[]) riders.get(packet)) if (id == passenger) return true;
        return false;
    }

    Object hidePassenger(Object packet, int vehicle, int hidden) throws ReflectiveOperationException {
        int[] original = (int[]) riders.get(packet);
        int[] visible = Arrays.stream(original).filter(id -> id != hidden).toArray();
        if (visible.length == original.length) return packet;
        return passengers(vehicle, visible);
    }

    Object passengers(int vehicle, int... visible) throws ReflectiveOperationException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        varInt(bytes, vehicle);
        varInt(bytes, visible.length);
        for (int id : visible) varInt(bytes, id);
        return read(readMount, bytes);
    }

    private Object read(Constructor<?> reader, ByteArrayOutputStream bytes) throws ReflectiveOperationException {
        Object raw = wrap.invoke(null, (Object) bytes.toByteArray());
        try { return reader.newInstance(buffer.newInstance(raw)); }
        finally { release.invoke(raw); }
    }

    private static void varInt(ByteArrayOutputStream out, int value) {
        do {
            int part = value & 127;
            value >>>= 7;
            out.write(value == 0 ? part : part | 128);
        } while (value != 0);
    }

    private static List<Object> dimensions(Class<?> interactionClass) throws ReflectiveOperationException {
        Class<?> dataValue = type("net.minecraft.network.syncher.SynchedEntityData$DataValue",
                "net.minecraft.network.syncher.DataWatcher$c");
        Class<?> accessor = type("net.minecraft.network.syncher.EntityDataAccessor",
                "net.minecraft.network.syncher.DataWatcherObject");
        Method create = factory(dataValue, dataValue, accessor, Object.class);
        List<Object> values = new ArrayList<Object>(2);
        for (Field field : interactionClass.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != accessor
                    || !(field.getGenericType() instanceof ParameterizedType)) continue;
            ParameterizedType parameter = (ParameterizedType) field.getGenericType();
            if (parameter.getActualTypeArguments()[0] != Float.class) continue;
            field.setAccessible(true);
            values.add(create.invoke(null, field.get(null), 0f));
        }
        if (values.size() != 2) throw new NoSuchFieldException("Expected Interaction width and height");
        return values;
    }

    private static Constructor<?> reader(Class<?> type, Class<?> serializer) throws ReflectiveOperationException {
        Constructor<?> reader = type.getDeclaredConstructor(serializer);
        reader.setAccessible(true);
        return reader;
    }

    private static Constructor<?> syncConstructor(Class<?> type) throws NoSuchMethodException {
        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] args = constructor.getParameterTypes();
            if (args.length == 3 && args[0] == int.class && args[2] == boolean.class
                    || args.length == 5 && args[0] == int.class && args[2] == float.class
                            && args[3] == float.class && args[4] == boolean.class) return constructor;
        }
        throw new NoSuchMethodException("Native absolute movement layout");
    }

    private static Method factory(Class<?> owner, Class<?> result, Class<?>... args) throws NoSuchMethodException {
        for (Method method : owner.getDeclaredMethods())
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == result
                    && Arrays.equals(method.getParameterTypes(), args)) {
                method.setAccessible(true);
                return method;
            }
        throw new NoSuchMethodException(owner.getName() + Arrays.toString(args));
    }

    private static Field instanceField(Class<?> owner, Class<?> kind) throws NoSuchFieldException {
        // These exact packet families declare the entity identifier before
        // any other instance int, including the obfuscated Spigot classes.
        for (Field field : owner.getDeclaredFields())
            if (field.getType() == kind && !Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                return field;
            }
        throw new NoSuchFieldException(owner.getName() + " " + kind.getName());
    }

    private static Class<?> type(String name, String alternate) throws ClassNotFoundException {
        try { return Class.forName(name); }
        catch (ClassNotFoundException absent) { return Class.forName(alternate); }
    }
}
