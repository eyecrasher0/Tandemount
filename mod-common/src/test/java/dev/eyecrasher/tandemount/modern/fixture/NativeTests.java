package dev.eyecrasher.tandemount.modern.fixture;

import dev.eyecrasher.tandemount.modern.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Opt-in disposable-server native fixture. Never enabled in ordinary operation. */
public final class NativeTests {
    private static boolean done;
    private static final List<String> checks = new ArrayList<String>();
    private NativeTests() {}
    public static void tick(Object server, long ticks) {
        if (done || ticks < 20) return;
        done = true;
        try {
            if (Boolean.getBoolean("tandemount.selftest.restart")) {
                Object level = Names.call("server.overworld", server);
                if (Names.has("level.chunk")) Names.call("level.chunk", level, 0, 0);
                int clouds = 0;
                for (Object entity : (Iterable<?>) Names.call("level.entities", level)) if (Names.type("AreaEffectCloud").isInstance(entity) || (NativeAttachment.nativeAvailable() && (Names.type("Interaction").isInstance(entity) || Names.type("BlockDisplay").isInstance(entity) || Names.type("Llama").isInstance(entity)))) clouds++;
                check(clouds == 0, "restart-has-no-persisted-seat-artifact");
                empty("restart-has-no-stale-ride-state");
            } else run(server);
            record(true, "");
        } catch (Throwable failure) {
            failure.printStackTrace();
            record(false, failure.getClass().getSimpleName());
        } finally {
            try { if (!Boolean.getBoolean("tandemount.networktest")) Names.call("server.stop", server, false); }
            catch (Exception exception) { exception.printStackTrace(); }
        }
    }
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks.add(name);
        TandemRuntime.log("NATIVE CHECK " + name);
    }
    private static Object player(Object server, Object level, int index) throws Exception {
        Class<?> profileClass = Class.forName("com.mojang.authlib.GameProfile");
        Object profile = profileClass.getConstructor(UUID.class, String.class).newInstance(UUID.nameUUIDFromBytes(("TandemountFixture" + index).getBytes(StandardCharsets.UTF_8)), "TandemTest" + index);
        // The generated descriptor is validated against the exact server JAR.
        // Four arguments alone do not identify the constructor: 1.19–1.19.2
        // take a nullable profile key, not the old game-mode or new client info.
        String[] declaration = Names.TABLE.getProperty("constructor.player").split("#");
        Class<?>[] types = Names.arguments(declaration[2]);
        if (types.length < 3 || types.length > 4 || types[0] != Names.type("MinecraftServer")
                || types[1] != Names.type("ServerLevel") || types[2] != profileClass) {
            throw new IllegalStateException("Unsupported exact native fixture player constructor");
        }
        Object[] args = new Object[types.length];
        args[0] = server; args[1] = level; args[2] = profile;
        if (types.length == 4) {
            if (Names.TABLE.containsKey("c.ClientInformation") && types[3] == Names.type("ClientInformation")) {
                args[3] = Names.call("client.default", null);
            } else if (Names.TABLE.containsKey("c.ProfilePublicKey") && types[3] == Names.type("ProfilePublicKey")) {
                args[3] = null; // Exact vanilla parameter is @Nullable for offline fixture players.
            } else if (Names.TABLE.containsKey("c.ServerPlayerGameMode") && types[3] == Names.type("ServerPlayerGameMode")) {
                args[3] = types[3].getConstructor(Names.type("ServerLevel")).newInstance(level);
            } else throw new IllegalStateException("Unsupported exact native fixture player argument " + types[3].getName());
        }
        Constructor<?> constructor = Names.type("ServerPlayer").getConstructor(types);
        Object player = constructor.newInstance(args);
        Object connection = Names.type("Connection").getConstructor(Names.type("PacketFlow")).newInstance(Names.field("PacketFlow.SERVERBOUND", null));
        Class<?> channelClass = Class.forName("io.netty.channel.embedded.EmbeddedChannel");
        Object channel = channelClass.getConstructor().newInstance();
        Names.field("Connection.channel", connection, channel);
        if (Names.has("protocol.flowCodec")) {
            // 1.20.2 through 1.20.4 validate the channel's native play codec
            // when a game listener is attached, even on this embedded fixture.
            Method attribute = Class.forName("io.netty.util.AttributeMap").getMethod("attr", Class.forName("io.netty.util.AttributeKey"));
            Method set = Class.forName("io.netty.util.Attribute").getMethod("set", Object.class);
            Object play = Names.field("ConnectionProtocol.PLAY", null);
            for (String direction : new String[]{"SERVERBOUND", "CLIENTBOUND"}) {
                Object flow = Names.field("PacketFlow." + direction, null);
                Object key = Names.call("connection.protocolKey", null, flow);
                set.invoke(attribute.invoke(channel, key), Names.call("protocol.flowCodec", play, flow));
            }
        }
        String[] listenerDeclaration = Names.TABLE.getProperty("constructor.listener").split("#");
        Class<?>[] listenerTypes = Names.arguments(listenerDeclaration[2]);
        if (listenerTypes.length < 3 || listenerTypes.length > 4
                || listenerTypes[0] != Names.type("MinecraftServer")
                || listenerTypes[1] != Names.type("Connection") || listenerTypes[2] != Names.type("ServerPlayer")) {
            throw new IllegalStateException("Unsupported exact native fixture listener constructor");
        }
        Object[] listenerArgs = new Object[listenerTypes.length];
        listenerArgs[0] = server; listenerArgs[1] = connection; listenerArgs[2] = player;
        if (listenerTypes.length == 4) {
            if (listenerTypes[3] != Names.type("CommonListenerCookie")) {
                throw new IllegalStateException("Unsupported exact native fixture listener argument " + listenerTypes[3].getName());
            }
            Class<?>[] cookieTypes = Names.method("cookie.initial").getParameterTypes();
            if (cookieTypes.length == 1 && cookieTypes[0] == profileClass) {
                listenerArgs[3] = Names.call("cookie.initial", null, profile);
            } else if (cookieTypes.length == 2 && cookieTypes[0] == profileClass && cookieTypes[1] == boolean.class) {
                listenerArgs[3] = Names.call("cookie.initial", null, profile, false);
            } else throw new IllegalStateException("Unsupported exact native fixture cookie factory");
        }
        Names.type("ServerGamePacketListenerImpl").getConstructor(listenerTypes).newInstance(listenerArgs);
        Names.call("entity.position", player, 0.5, 80.0, 8.5);
        return player;
    }
    static Object horse(Object level, double x) throws Exception {
        Object entityType = Names.field("EntityType.HORSE", null);
        Object horse = Names.type("Horse").getConstructor(Names.type("EntityType"), Names.type("Level")).newInstance(entityType, level);
        Names.call("entity.position", horse, x, 80.0, 8.5);
        // New living entities get a random heading, a full circle since 26.4.
        if (Names.has("entity.rotation")) Names.call("entity.rotation", horse, 0F);
        // The body turns toward the head, so an idle horse must face one way.
        if (Names.has("entity.headRotation")) Names.call("entity.headRotation", horse, 0F);
        if (Names.hasField("LivingEntity.yBodyRot")) Names.field("LivingEntity.yBodyRot", horse, 0F);
        Names.call("horse.tame", horse, true);
        Names.call("horse.age", horse, 0);
        // Native saddle API changed to equipment slots in recent releases.
        if (Names.has("horse.saddle")) {
            Object source = Names.field("SoundSource.PLAYERS", null);
            if (Names.method("horse.saddle").getParameterCount() == 1) Names.call("horse.saddle", horse, source);
            else {
                Object saddle = Names.type("ItemStack").getConstructor(Names.type("ItemLike")).newInstance(Names.field("Items.SADDLE", null));
                Names.call("horse.saddle", horse, saddle, source);
            }
        } else if (Names.has("living.equip") && Names.hasField("EquipmentSlot.SADDLE")) {
            Object saddle = Names.type("ItemStack").getConstructor(Names.type("ItemLike")).newInstance(Names.field("Items.SADDLE", null));
            Names.call("living.equip", horse, Names.field("EquipmentSlot.SADDLE", null), saddle);
        } else throw new IllegalStateException("No exact native saddle fixture API");
        check(Boolean.TRUE.equals(Names.call("level.add", level, horse)), "horse-added");
        check(Boolean.TRUE.equals(Names.call("horse.tamed", horse)), "fixture-native-horse-tamed");
        check(Boolean.TRUE.equals(Names.call("horse.saddled", horse)), "fixture-native-horse-saddled");
        check(Boolean.FALSE.equals(Names.call("horse.baby", horse)), "fixture-native-horse-adult");
        return horse;
    }
    private static void empty(String checkName) {
        check(TandemRuntime.rideCount() == 0 && TandemRuntime.seatCount() == 0 && TandemRuntime.helperCount() == 0, checkName);
    }
    private static void setFixturePlayerLevel(Object player, Object level) throws Exception {
        // Exact vanilla setter moved from Entity to ServerPlayer in 1.17.
        if (Names.callIfPresent("entity.setLevel", player, level)) return;
        if (Names.callIfPresent("player.setLevel", player, level)) return;
        // Newer releases expose no mapped setter; this fixture mutates only the
        // exact mapped level field to exercise TandemRuntime's world-change guard.
        Names.field("Entity.level", player, level);
    }
    private static Object blockPosition(double x, double y, double z) throws Exception {
        return Names.type("BlockPos").getConstructor(int.class, int.class, int.class)
                .newInstance((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
    private static boolean loaded(Object level, double x, double y, double z) throws Exception {
        return Boolean.TRUE.equals(Names.call("level.loaded", level, blockPosition(x, y, z)));
    }
    private static void setFixturePositionWithoutChunkAccess(Object entity, double x, double y, double z) throws Exception {
        // Model unavailable-chunk state without calling a native teleport or
        // position setter: Forge 1.16.5 deliberately loads their target chunk.
        // Used only for an immediate lifecycle guard probe, never native ticking.
        Names.field("Entity.position", entity, Names.type("Vec3").getConstructor(double.class, double.class, double.class).newInstance(x, y, z));
        Names.field("Entity.blockPosition", entity, blockPosition(x, y, z));
        if (Names.hasField("Entity.chunkPosition")) Names.field("Entity.chunkPosition", entity,
                Names.type("ChunkPos").getConstructor(int.class, int.class).newInstance((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4));
    }
    static void teleport(Object player, Object level, double x, double y, double z) throws Exception {
        check(loaded(level, x, y, z), "fixture-native-teleport-destination-already-loaded");
        Class<?>[] types = Names.method("player.teleport").getParameterTypes();
        Object[] args = new Object[types.length];
        int coordinate = 0;
        for (int index = 0; index < types.length; index++) {
            if (types[index] == Names.type("ServerLevel")) args[index] = level;
            else if (types[index] == double.class) args[index] = new double[]{x, y, z}[coordinate++];
            else if (types[index] == float.class) args[index] = 0.0f;
            else if (types[index] == boolean.class) args[index] = false;
            else if (Set.class.isAssignableFrom(types[index])) args[index] = Collections.emptySet();
            else throw new IllegalStateException("Unsupported exact player teleport fixture argument " + types[index].getName());
        }
        Object result = Names.call("player.teleport", player, args);
        check(!Boolean.FALSE.equals(result)
                && Names.call("entity.level", player) == level
                && Math.abs(((Number) Names.call("entity.x", player)).doubleValue() - x) < 0.000001
                && Math.abs(((Number) Names.call("entity.z", player)).doubleValue() - z) < 0.000001,
                "fixture-native-player-teleport-applied");
    }
    private static Object interact(Object player, Object horse, Object hand) throws Exception {
        if (Names.method("player.interact").getParameterCount() == 3) return Names.call("player.interact", player, horse, hand, null);
        return Names.call("player.interact", player, horse, hand);
    }
    private static String dimension(Object level) throws Exception {
        return Names.call("dimension.location", Names.call("level.dimension", level)).toString();
    }
    private static List<Object> pairingPackets(Object level, Object entity, Object observer) throws Exception {
        String[] declaration = Names.TABLE.getProperty("h.tracker").split("#");
        Class<?>[] types = Names.arguments(declaration[2]);
        Object[] args = new Object[types.length];
        for (int index = 0; index < types.length; index++) {
            Class<?> type = types[index];
            if (type == Names.type("Entity")) args[index] = entity;
            else if (type == Names.type("ServerLevel")) args[index] = level;
            else if (type == int.class) args[index] = 3;
            else if (type == boolean.class) args[index] = false;
            else if (Names.TABLE.containsKey("c.UpdateInterval") && type == Names.type("UpdateInterval")) args[index] = Names.call("update.periodic", null, 3);
            else if (Consumer.class.isAssignableFrom(type)) args[index] = (Consumer<Object>) packet -> {};
            else if (type.isInterface()) args[index] = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, values) -> null);
            else throw new IllegalStateException("Unsupported exact tracker fixture argument " + type.getName());
        }
        Object tracker = Names.type("ServerEntity").getConstructor(types).newInstance(args);
        Object interval = Names.field("ServerEntity.updateInterval", tracker);
        if (TandemRuntime.isSeat(entity)) check(!(interval instanceof Number) || ((Number) interval).intValue() == 1, "seat-native-tracker-updates-every-tick");
        final List<Object> packets = new ArrayList<Object>();
        Consumer<Object> collect = packet -> packets.add(packet);
        Class<?>[] pairingTypes = Names.method("tracker.pairing").getParameterTypes();
        if (pairingTypes.length == 1 && pairingTypes[0] == Consumer.class) {
            Names.call("tracker.pairing", tracker, collect);
        } else if (pairingTypes.length == 2 && pairingTypes[0] == Names.type("ServerPlayer")) {
            Object collector = collect;
            if (pairingTypes[1] != Consumer.class) {
                if (!Names.TABLE.containsKey("c.PairingAcceptor") || pairingTypes[1] != Names.type("PairingAcceptor")) {
                    throw new IllegalStateException("Unsupported exact native pairing collector " + pairingTypes[1].getName());
                }
                collector = pairingTypes[1].getConstructor(Consumer.class).newInstance(collect);
            }
            Names.call("tracker.pairing", tracker, observer, collector);
        } else throw new IllegalStateException("Unsupported exact native pairing signature");
        return packets;
    }
    private static boolean passengerEdge(List<Object> packets, Object vehicle, Object passenger) throws Exception {
        int vehicleId = ((Number) Names.call("entity.id", vehicle)).intValue();
        int passengerId = ((Number) Names.call("entity.id", passenger)).intValue();
        boolean found = false;
        for (Object packet : packets) {
            if (!Names.type("PassengersPacket").isInstance(packet)
                    || ((Number) Names.field("PassengersPacket.vehicle", packet)).intValue() != vehicleId) continue;
            int[] passengers = (int[]) Names.field("PassengersPacket.passengers", packet);
            boolean includes = false;
            for (int id : passengers) if (id == passengerId) includes = true;
            if (!includes) return false;
            found = true;
        }
        return found;
    }
    private static void pairing(Object level, Object seat, Object rider, Object horse, Object driver, Object observer) throws Exception {
        List<Object> packets = pairingPackets(level, seat, observer);
        int seatId = ((Number) Names.call("entity.id", seat)).intValue();
        boolean spawn = false, state = false;
        for (Object packet : packets) {
            if (Names.type("AddEntityPacket").isInstance(packet)
                    && ((Number) Names.field("AddEntityPacket.id", packet)).intValue() == seatId) {
                spawn = Math.abs(((Number) Names.field("AddEntityPacket.x", packet)).doubleValue() - ((Number) Names.call("entity.x", seat)).doubleValue()) < 0.000001
                        && Math.abs(((Number) Names.field("AddEntityPacket.y", packet)).doubleValue() - ((Number) Names.call("entity.y", seat)).doubleValue()) < 0.000001
                        && Math.abs(((Number) Names.field("AddEntityPacket.z", packet)).doubleValue() - ((Number) Names.call("entity.z", seat)).doubleValue()) < 0.000001;
            } else if (Names.type("EntityDataPacket").isInstance(packet)
                    && ((Number) Names.field("EntityDataPacket.id", packet)).intValue() == seatId) {
                Object items = Names.field("EntityDataPacket.packedItems", packet);
                state = items instanceof List && !((List<?>) items).isEmpty();
            }
        }
        check(spawn, "late-observer-native-seat-spawn-matches-location");
        check(spawn && state, "late-observer-native-pairing-includes-state");
        check(passengerEdge(packets, seat, rider), "late-observer-native-seat-passenger-edge");
        check(passengerEdge(pairingPackets(level, horse, observer), horse, driver), "late-observer-native-horse-driver-edge");
        List<Object> all = new ArrayList<Object>(pairingPackets(level, horse, observer));
        Object parent = NativeAttachment.nativeAvailable() ? horse : null;
        for (Object helper : TandemRuntime.helpersFor(horse)) {
            if (parent != null) check(passengerEdge(pairingPackets(level, parent, observer), parent, helper), "late-observer-native-helper-passenger-edge");
            all.addAll(pairingPackets(level, helper, observer));
            parent = helper;
        }
        java.util.Map<Integer,Integer> received = new java.util.HashMap<Integer,Integer>();
        for (Object packet : all) if (Names.type("PassengersPacket").isInstance(packet)) {
            int vehicle = ((Number) Names.field("PassengersPacket.vehicle", packet)).intValue();
            for (int passenger : (int[]) Names.field("PassengersPacket.passengers", packet)) received.put(passenger, vehicle);
        }
        int root = ((Number) Names.call("entity.id", rider)).intValue(), depth = 0;
        while (received.containsKey(root) && depth++ < 32) root = received.get(root);
        check(depth < 32 && root == ((Number) Names.call("entity.id", rideRoot(horse))).intValue(), NativeAttachment.nativeAvailable() ? "native-observer-received-passenger-graph-shares-horse-root" : "early-observer-received-complete-follower-graph");
    }
    private static Object rideRoot(Object horse) { return NativeAttachment.nativeAvailable() ? horse : TandemRuntime.helpersFor(horse)[0]; }
    private static void nativeHelperTransfer(Object server, Object source) throws Exception {
        if (!Names.has("entity.transfer")) return;
        Object target = null;
        for (Object level : (Iterable<?>)Names.call("server.levels", server)) if (!dimension(level).equals(dimension(source))) { target = level; break; }
        check(target != null, "native-helper-transfer-has-destination-world");
        Names.call("level.chunk", source, 0, 0); Names.call("level.chunk", target, 0, 0);
        Object horse = horse(source, 4.5), driver = player(server, source, 71), rider = player(server, source, 72);
        Names.call("level.addPlayer", source, driver); Names.call("level.addPlayer", source, rider);
        check(Names.mount(driver, horse), "native-helper-transfer-driver-mount");
        interact(rider, horse, Names.field("InteractionHand.MAIN_HAND", null));
        Object[] helpers = TandemRuntime.helpersFor(horse);
        check(helpers.length > 0, "native-helper-transfer-starts-with-active-graph");
        Object zero = Names.type("Vec3").getConstructor(double.class, double.class, double.class).newInstance(0D, 0D, 0D);
        Object position = Names.type("Vec3").getConstructor(double.class, double.class, double.class).newInstance(8.5, 80D, 8.5);
        Object transition = Names.type("TeleportTransition").getConstructor(Names.type("ServerLevel"), Names.type("Vec3"), Names.type("Vec3"), float.class, float.class, Names.type("PostTeleportTransition"))
                .newInstance(target, position, zero, 0F, 0F, Names.field("TeleportTransition.DO_NOTHING", null));
        Object expected = Names.call("entity.passengerTransition", horse, transition, rider);
        Object absolute = Names.call("movement.absolute", null, Names.call("movement.entity", null, rider), Names.call("movement.transition", null, expected), Names.call("transition.relatives", expected));
        Object expectedPosition = Names.call("movement.position", absolute);
        Object replacement = Names.call("entity.transfer", horse, transition);
        check(replacement != null && Names.call("entity.level", replacement) == target, "native-helper-transfer-horse-reaches-destination");
        check(Names.call("entity.level", rider) == target && Names.call("entity.vehicle", rider) == null,
                "native-helper-transfer-rider-uses-own-native-transfer-and-detaches");
        for (String axis : new String[]{"x", "y", "z"}) check(Math.abs(((Number)Names.call("entity." + axis, rider)).doubleValue() - ((Number)Names.field("Vec3." + axis, expectedPosition)).doubleValue()) < .002,
                "native-helper-transfer-player-coordinate-matches-native-destination");
        check(TandemRuntime.seatFor(horse) == null, "native-helper-transfer-closes-source-ride");
        for (Object helper : helpers) check(!TandemRuntime.isSeat(helper) && !Boolean.TRUE.equals(Names.call("entity.alive", helper)), "native-helper-transfer-removes-every-source-helper");
        for (Object entity : (Iterable<?>)Names.call("level.entities", target)) {
            for (Object helper : helpers) check(!Names.call("entity.uuid", entity).equals(Names.call("entity.uuid", helper)), "native-helper-transfer-does-not-clone-helper");
        }
        Names.call("entity.discard", replacement);
        teleport(driver, source, 0.5, 80D, 8.5); teleport(rider, source, 0.5, 80D, 8.5);
        Names.call("entity.discard", driver); Names.call("entity.discard", rider);
    }
    private static void run(Object server) throws Exception {
        check(NativeAttachment.available(), NativeAttachment.nativeAvailable() ? "exact-game-supports-continuous-native-attachment-height" : "exact-game-supports-marker-cloud-follower");
        settingsDefaults();
        Object level = Names.call("server.overworld", server);
        // Hold an already-generated spawn chunk for this disposable fixture only.
        // Fixture players carry no chunk tickets, and a plain lookup expires.
        if (Names.has("level.force")) Names.call("level.force", level, 0, 0, true);
        if (Names.has("level.chunk")) Names.call("level.chunk", level, 0, 0);
        nativeHelperTransfer(server, level);
        Object driver = player(server, level, 1), rider = player(server, level, 2), third = player(server, level, 3);
        Object horse = horse(level, 0.5);
        Object hand = Names.field("InteractionHand.MAIN_HAND", null);
        Object pass = TandemRuntime.pass();
        check(Names.mount(driver, horse), "vanilla-driver-mount");
        Object originalUuid = Names.call("entity.uuid", horse);
        Object originalHorseHealth = Names.call("living.health", horse);
        Object originalRiderHealth = Names.call("living.health", rider);
        if (!Names.TABLE.getProperty("platform").equals("fabric")) {
            try (NativeCancellation veto = NativeCancellation.listen(rider, true, false)) {
                interact(rider, horse, hand);
                check(veto.observed(), "loader-native-interaction-veto-observed");
                empty("loader-cancelled-interaction-stays-cancelled");
            }
            try (NativeCancellation veto = NativeCancellation.listen(rider, false, true)) {
                interact(rider, horse, hand);
                check(veto.observed(), "loader-native-mount-veto-observed");
                empty("loader-cancelled-mount-stays-cancelled");
            }
        }
        Object result = interact(rider, horse, hand);
        if (TandemRuntime.rideCount() == 0) TandemRuntime.log("Native interaction diagnostics: pass=" + (result == pass) + ", horseAlive=" + Names.call("entity.alive", horse) + ", playerAlive=" + Names.call("entity.alive", rider) + ", sameLevel=" + (Names.call("entity.level", horse) == Names.call("entity.level", rider)) + ", playerUnmounted=" + (Names.call("entity.vehicle", rider) == null) + ", passengers=" + ((List<?>) Names.call("entity.passengers", horse)).size());
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatCount() == 1, "native-interaction-opens-second-seat");
        Object seat = TandemRuntime.seatFor(horse);
        check(Names.type(NativeAttachment.nativeAvailable() ? "BlockDisplay" : "AreaEffectCloud").isInstance(seat), NativeAttachment.nativeAvailable() ? "seat-uses-vanilla-block-display" : "seat-uses-vanilla-zero-radius-cloud");
        check(!Names.type("LivingEntity").isInstance(seat), "seat-skips-living-vehicle-renderer-branch");
        if (NativeAttachment.nativeAvailable()) check(Names.call("display.getBlock", seat).equals(Names.call("block.state", Names.field("Blocks.BARRIER", null))), "seat-native-barrier-state-is-invisible");
        check(Boolean.TRUE.equals(Names.call("entity.noGravity", seat)), "seat-has-no-gravity");
        check(Boolean.TRUE.equals(Names.field("Entity.noPhysics", seat)), "seat-has-no-physics");
        for (Object helper : TandemRuntime.helpersFor(horse)) {
            check(TandemRuntime.isSeat(helper), "all-native-helpers-are-owned");
            check(((Number) Names.call("bounds.size", Names.call("entity.getBounds", helper))).doubleValue() == 0, "all-native-helper-server-hitboxes-are-empty");
            if (Names.has("helper.hurt")) {
                Class<?>[] types = Names.method("helper.hurt").getParameterTypes();
                Object[] arguments = new Object[types.length];
                for (int i = 0; i < types.length; i++) arguments[i] = types[i] == float.class ? 100F : types[i] == Names.type("ServerLevel") ? level : null;
                check(Boolean.FALSE.equals(Names.method("helper.hurt").invoke(helper, arguments)), "all-native-helpers-reject-damage");
            }
            if (Names.method("entity.save").getParameterTypes()[0] == Names.type("CompoundTag")) {
                Object helperTag = Names.type("CompoundTag").getConstructor().newInstance();
                check(Boolean.FALSE.equals(Names.call("entity.save", helper, helperTag))
                        && Boolean.FALSE.equals(Names.call("entity.savePassenger", helper, helperTag)), "all-native-helpers-reject-saving");
            } else check(Boolean.FALSE.equals(Names.call("entity.shouldSave", helper)), "all-native-helpers-reject-saving");
        }
        check(Names.call("entity.rootVehicle", rider) == rideRoot(horse) && Names.call("entity.rootVehicle", driver) == horse, NativeAttachment.nativeAvailable() ? "server-native-attachment-shares-horse-root" : "early-follower-root-and-native-driver-preserved");
        if (!NativeAttachment.nativeAvailable()) {
            check(Boolean.TRUE.equals(Names.call("stand.isMarker", rideRoot(horse))), "early-follower-root-is-zero-dimension-marker");
            check(((Number)Names.call("cloud.getRadius", seat)).floatValue() == 0F && !Boolean.TRUE.equals(Names.call("cloud.isWaiting", seat))
                    && ((Number)Names.call("cloud.getDuration", seat)).intValue() == Integer.MAX_VALUE, "early-cloud-has-no-particles-and-persistent-native-lifetime");
        }
        double initialYaw = Math.toRadians(((Number)Names.call("entity.yaw", horse)).doubleValue());
        double initialDx = ((Number)Names.call("entity.x", rider)).doubleValue() - ((Number)Names.call("entity.x", horse)).doubleValue();
        double initialDz = ((Number)Names.call("entity.z", rider)).doubleValue() - ((Number)Names.call("entity.z", horse)).doubleValue();
        check(Math.abs(((Number) Names.call("entity.y", rider)).doubleValue() - ((Number) Names.call("entity.y", horse)).doubleValue() - Settings.DEFAULT_HEIGHT) < .002
                && Math.abs(initialDx - Math.sin(initialYaw) * Settings.DEFAULT_REAR) < .002
                && Math.abs(initialDz + Math.cos(initialYaw) * Settings.DEFAULT_REAR) < .002,
                "server-native-default-player-feet-match-owner-position");
        if (!Names.TABLE.getProperty("platform").equals("fabric")) {
            try (NativeCancellation veto = NativeCancellation.listen(rider, false, false)) {
                Names.call("entity.dismount", rider);
                check(veto.observed(), "loader-native-dismount-veto-observed");
                TandemRuntime.entityTick(horse);
                check(TandemRuntime.rideCount() == 1 && Names.call("entity.vehicle", rider) == seat, "loader-cancelled-dismount-retains-ride");
            }
        }
        check(Names.call("entity.vehicle", driver) == horse, "driver-control-vehicle-preserved");
        check(Names.call("entity.vehicle", rider) == seat, "second-rider-uses-native-vehicle");
        List<?> horsePassengers = (List<?>) Names.call("entity.passengers", horse);
        check(horsePassengers.size() == (NativeAttachment.nativeAvailable() ? 2 : 1) && horsePassengers.get(0) == driver
                && Names.call("entity.controller", horse) == driver, "server-native-horse-keeps-first-driver-control");
        check(originalHorseHealth.equals(Names.call("living.health", horse)) && originalRiderHealth.equals(Names.call("living.health", rider)), "mount-preserves-native-health");
        if (Names.has("seat.hurt")) {
            Object[] args = new Object[Names.method("seat.hurt").getParameterCount()];
            Class<?>[] types = Names.method("seat.hurt").getParameterTypes();
            for (int index=0; index<args.length; index++) {
                if (types[index] == float.class) args[index] = 100.0f;
                else if (types[index] == Names.type("ServerLevel")) args[index] = level;
            }
            check(Boolean.FALSE.equals(Names.method("seat.hurt").invoke(seat, args)), "seat-rejects-native-damage");
        }
        pairing(level, seat, rider, horse, driver, third);
        interact(third, horse, hand);
        check(TandemRuntime.rideCount() == 1 && Names.call("entity.vehicle", third) == null, "third-rider-rejected");
        if (Names.method("entity.save").getParameterTypes()[0] == Names.type("CompoundTag")) {
            Object tag = Names.type("CompoundTag").getConstructor().newInstance();
            check(!Boolean.TRUE.equals(Names.call("entity.save", seat, tag)), "seat-cannot-save");
            check(!Boolean.TRUE.equals(Names.call("entity.savePassenger", seat, tag)), "seat-cannot-save-as-passenger");
        } else check(!Boolean.TRUE.equals(Names.call("entity.shouldSave", seat)), "seat-cannot-save");
        double rear = TandemRuntime.SETTINGS.rear;
        double height = TandemRuntime.SETTINGS.height;
        TandemRuntime.SETTINGS.height = height + 0.0625;
        TandemRuntime.applySettings();
        check(TandemRuntime.SETTINGS.rear == rear, "height-adjustment-independent");
        double riderHeight = ((Number) Names.call("entity.y", rider)).doubleValue() - ((Number) Names.call("entity.y", horse)).doubleValue();
        check(Math.abs(riderHeight - height - 0.0625) < .002, "native-player-seat-height");
        TandemRuntime.SETTINGS.rear = rear + 0.0625;
        TandemRuntime.applySettings();
        check(TandemRuntime.SETTINGS.height == height + 0.0625, "rear-adjustment-independent");
        boolean rejected = false;
        try { Settings.bounded("NaN", 0, 3); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "nonfinite-config-rejected");
        Names.call("entity.position", horse, 5.0, 81.0, 5.0);
        TandemRuntime.entityTick(horse);
        check(Math.abs(((Number) Names.call("entity.x", seat)).doubleValue() - 5.0) < 2.01, "native-horse-movement-follows");
        check(originalUuid.equals(Names.call("entity.uuid", horse)), "horse-identity-preserved");
        // Turning follows the body, not the independent look direction.
        if (Names.hasField("LivingEntity.yBodyRot")) {
            Names.field("LivingEntity.yBodyRot", horse, 90.0f);
            Names.call("entity.rotation", horse, 90.0f);
            TandemRuntime.entityTick(horse);
            check(Math.abs(((Number) Names.call("entity.x", seat)).doubleValue() - 5.0 - TandemRuntime.SETTINGS.rear) < .002, NativeAttachment.nativeAvailable() ? "native-attachment-turns-with-horse-without-independent-follower" : "early-follower-turns-with-horse");
        }
        Names.call("entity.dismount", rider);
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 1 && Names.call("entity.rootVehicle", rider) == rideRoot(horse), "immediate-dismount-retry-reclaims-stale-graph-synchronously");
        Names.call("entity.dismount", rider);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 0 && TandemRuntime.seatCount() == 0, "rider-dismount-cleans-seat");
        // A consumed or cancelled interaction never opens a deferred ride.
        TandemRuntime.interact(horse, rider, hand, Names.field("InteractionResult.SUCCESS", null));
        check(TandemRuntime.rideCount() == 0, "consumed-interaction-not-overridden");
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 1, "clean-retry-after-dismount");
        Names.call("entity.dismount", driver);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 0 && TandemRuntime.seatCount() == 0, "driver-dismount-cleans-seat");
        check(Names.call("entity.vehicle", rider) == null, "driver-departure-detaches-rider-immediately");
        check(Names.mount(driver, horse), "driver-remount");
        interact(rider, horse, hand);
        TandemRuntime.SETTINGS.enabled = false;
        TandemRuntime.applySettings();
        check(TandemRuntime.rideCount() == 0 && TandemRuntime.seatCount() == 0, "disable-cleans-active-ride");
        TandemRuntime.SETTINGS.enabled = true;
        TandemRuntime.SETTINGS.height = height;
        TandemRuntime.SETTINGS.rear = rear;
        interact(rider, horse, hand);
        Names.call("entity.discard", horse);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 0 && TandemRuntime.seatCount() == 0, "horse-removal-cleans-seat");
        check(AdminCommands.allowed(Names.call("server.source", server)), "console-admin-permission");
        check(!AdminCommands.allowed(Names.call("entity.source", third)), "ordinary-player-admin-denied");
        Object console = Names.call("server.source", server);
        check(command(Names.call("entity.source", third), "disable") == 0 && TandemRuntime.SETTINGS.enabled, "permission-denial-preserves-settings");
        check(command(console, "height +") == 1 && TandemRuntime.SETTINGS.height == height + 0.0625 && TandemRuntime.SETTINGS.rear == rear, "admin-step-saves-independent-height");
        check(command(console, "rear Infinity") == 0 && TandemRuntime.SETTINGS.rear == rear, "admin-rejects-nonfinite-without-mutation");
        check(command(console, "rear +") == 1 && TandemRuntime.SETTINGS.height == height + 0.0625
                && TandemRuntime.SETTINGS.rear == rear + 0.0625, "admin-step-saves-independent-rear");
        java.util.Properties saved = properties(TandemRuntime.SETTINGS.file);
        check(Double.parseDouble(saved.getProperty("height")) == height + 0.0625
                && Double.parseDouble(saved.getProperty("rear")) == rear + 0.0625, "admin-settings-saved-immediately");
        TandemRuntime.SETTINGS.height = height;
        TandemRuntime.SETTINGS.rear = rear;
        check(command(console, "reload") == 1 && TandemRuntime.SETTINGS.height == height + 0.0625
                && TandemRuntime.SETTINGS.rear == rear + 0.0625, "admin-reload-restores-saved-settings");
        check(command(console, "status") == 1, "admin-status-reports-active-settings");
        byte[] validConfig = Files.readAllBytes(TandemRuntime.SETTINGS.file);
        for (String invalid : new String[]{"height=NaN\n", "height=4\n", "enabled=perhaps\n", "height\n", "excluded-dimensions=Overworld\n", "excluded-dimensions=minecraft:overworld,\n", "config-version=99\n"}) {
            byte[] bytes = invalid.getBytes(StandardCharsets.ISO_8859_1);
            Files.write(TandemRuntime.SETTINGS.file, bytes);
            check(command(console, "reload") == 0 && TandemRuntime.SETTINGS.height == height + 0.0625 && TandemRuntime.SETTINGS.rear == rear + 0.0625
                    && java.util.Arrays.equals(bytes, Files.readAllBytes(TandemRuntime.SETTINGS.file)), "invalid-reload-preserves-active-config-and-invalid-file");
        }
        Files.write(TandemRuntime.SETTINGS.file, validConfig);
        check(command(console, "reset") == 1 && TandemRuntime.SETTINGS.height == Settings.DEFAULT_HEIGHT && TandemRuntime.SETTINGS.rear == Settings.DEFAULT_REAR, "reset-restores-owner-defaults");
        Object otherDriver = player(server, level, 4), otherRider = player(server, level, 5);
        horse = horse(level, 0.5);
        Object otherHorse = horse(level, 8.5);
        check(Names.mount(driver, horse) && Names.mount(otherDriver, otherHorse), "independent-drivers-mount");
        interact(rider, horse, hand);
        interact(otherRider, otherHorse, hand);
        check(TandemRuntime.rideCount() == 2 && TandemRuntime.seatFor(horse) != TandemRuntime.seatFor(otherHorse), "multiple-rides-own-independent-seats");
        check(command(console, "exclusions " + dimension(level)) == 1 && TandemRuntime.rideCount() == 0, "dimension-exclusion-cleans-newly-excluded-rides");
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 0 && Names.call("entity.vehicle", rider) == null, "dimension-exclusion-rejects-new-ride");
        check(command(console, "exclusions clear") == 1, "dimension-exclusion-clear-saves");
        interact(rider, horse, hand); interact(otherRider, otherHorse, hand);
        check(TandemRuntime.rideCount() == 2, "dimension-exclusion-clear-allows-new-rides");
        Names.call("living.setHealth", rider, 0.0f);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatFor(otherHorse) != null, "rider-death-cleans-only-own-ride");
        Names.call("living.setHealth", rider, originalRiderHealth);
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 2, "rider-death-cleanup-allows-fresh-retry");
        Names.call("living.setHealth", driver, 0.0f);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1, "driver-death-cleans-only-own-ride");
        Names.call("living.setHealth", driver, originalRiderHealth);
        interact(rider, horse, hand);
        Object anotherLevel = null;
        for (Object candidate : (Iterable<?>) Names.call("server.levels", server)) if (candidate != level && dimension(candidate).equals("minecraft:the_nether")) { anotherLevel = candidate; break; }
        check(anotherLevel != null, "fixture-second-world-available");
        setFixturePlayerLevel(rider, anotherLevel);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1, "rider-world-change-cleans-own-ride");
        setFixturePlayerLevel(rider, level);
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 2, "fixture-native-teleport-starts-with-active-ride");
        teleport(rider, level, 8.5, 80.0, 8.5);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatFor(horse) == null
                && Names.call("entity.vehicle", rider) == null, "native-player-teleport-cleans-own-ride");
        // Prepare only the disposable fixture's chosen destination. Production
        // TandemRuntime never acquires a world or chunk to maintain a ride.
        Names.call("level.chunk", anotherLevel, 0, 0);
        check(loaded(anotherLevel, 8.5, 80.0, 8.5), "fixture-native-world-change-destination-prepared");
        Object transferDriver = player(server, level, 8), transferRider = player(server, level, 9);
        Names.call("level.addPlayer", level, transferRider);
        boolean registered = false;
        for (Object entity : (Iterable<?>) Names.call("level.entities", level)) if (entity == transferRider) { registered = true; break; }
        check(registered && Names.call("entity.level", transferRider) == level, "fixture-native-world-change-player-registered");
        Object transferHorse = horse(level, 4.5);
        check(Names.mount(transferDriver, transferHorse), "fixture-native-world-change-driver-mounted");
        interact(transferRider, transferHorse, hand);
        check(TandemRuntime.rideCount() == 2 && TandemRuntime.seatFor(transferHorse) != null, "fixture-native-world-change-starts-with-active-ride");
        teleport(transferRider, anotherLevel, 8.5, 80.0, 8.5);
        check(Names.call("entity.level", transferRider) == anotherLevel
                && dimension(Names.call("entity.level", transferRider)).equals("minecraft:the_nether"), "fixture-native-player-world-transfer-applied");
        TandemRuntime.entityTick(transferHorse);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatCount() == 1
                && TandemRuntime.seatFor(transferHorse) == null && TandemRuntime.seatFor(otherHorse) != null
                && Names.call("entity.vehicle", transferRider) == null, "native-player-world-change-cleans-own-ride");
        teleport(transferRider, level, 8.5, 80.0, 8.5);
        check(Names.call("entity.level", transferRider) == level, "fixture-native-world-transfer-returned-to-source");
        Names.call("entity.discard", transferHorse);
        Names.call("entity.discard", transferDriver);
        Names.call("entity.discard", transferRider);
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 2, "fixture-unloaded-seat-starts-with-active-ride");
        // Find a loaded edge using non-loading queries only. A seat behind a
        // horse facing +Z would cross from this edge into an absent chunk.
        double boundary = Double.NaN;
        for (int z = 0; z >= -2048; z -= 16) {
            if (loaded(level, 0.5, 80.0, z + 0.25) && !loaded(level, 0.5, 80.0, z - 0.25)) { boundary = z; break; }
        }
        check(Double.isFinite(boundary), "fixture-loaded-edge-borders-unloaded-seat-chunk");
        Names.call("entity.position", horse, 0.5, 80.0, boundary + 0.25);
        Names.call("entity.rotation", horse, 0.0f);
        if (Names.hasField("LivingEntity.yBodyRot")) Names.field("LivingEntity.yBodyRot", horse, 0.0f);
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatFor(horse) == null
                && !loaded(level, 0.5, 80.0, boundary - 0.25), "unloaded-seat-destination-cleans-without-force-loading");
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatCount() == 1
                && !loaded(level, 0.5, 80.0, boundary - 0.25), "unloaded-seat-destination-rejects-mount-without-force-loading");
        Names.call("entity.position", horse, 0.5, 80.0, 8.5);
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 2, "fixture-unloaded-horse-starts-with-active-ride");
        check(!loaded(level, 1000000.5, 80.0, 1000000.5), "fixture-unloaded-horse-destination-is-absent");
        setFixturePositionWithoutChunkAccess(horse, 1000000.5, 80.0, 1000000.5);
        check(!loaded(level, 1000000.5, 80.0, 1000000.5), "fixture-unloaded-horse-setup-does-not-load-chunk");
        TandemRuntime.entityTick(horse);
        check(TandemRuntime.rideCount() == 1 && TandemRuntime.seatFor(horse) == null
                && !loaded(level, 1000000.5, 80.0, 1000000.5), "unloaded-chunk-cleans-without-force-loading");
        // Restore the fixture's coherent native position before disposal.
        Names.call("entity.position", horse, 0.5, 80.0, 8.5);
        Names.call("player.nativeDisconnect", otherRider);
        TandemRuntime.entityTick(otherHorse);
        empty("native-rider-disconnect-cleans-seat");
        Names.call("entity.discard", otherRider);
        otherRider = player(server, level, 5);
        interact(otherRider, otherHorse, hand);
        check(TandemRuntime.rideCount() == 1, "same-identity-reconnect-uses-new-session");
        TandemRuntime.stop(server);
        empty("server-stop-cleans-all-active-seats");
        Names.call("entity.discard", horse);
        Names.call("entity.discard", otherHorse);
        Names.call("entity.discard", otherDriver);
        Names.call("entity.discard", otherRider);
        for (Object player : new Object[]{driver, rider, third}) Names.call("entity.discard", player);
        // Leave one active disposable ride to the actual native stop hook. Its
        // saved world is reopened by --restart-test to inspect persisted entities.
        driver = player(server, level, 6);
        rider = player(server, level, 7);
        horse = horse(level, 0.5);
        check(Names.mount(driver, horse), "shutdown-fixture-driver-mount");
        interact(rider, horse, hand);
        check(TandemRuntime.rideCount() == 1, "shutdown-fixture-leaves-active-ride");
    }
    private static int command(Object source, String command) throws Exception {
        return dispatch(Names.call("source.server", source), source, "tandemount " + command);
    }
    @SuppressWarnings("unchecked") static int dispatch(Object server, Object source, String command) throws Exception {
        Object commands = Names.call("server.commands", server);
        if (Names.has("commands.dispatcher"))
            return ((com.mojang.brigadier.CommandDispatcher<Object>) Names.call("commands.dispatcher", commands)).execute(command, source);
        // 26.4 executes through its native parser and reports by callback.
        int[] result = {Integer.MIN_VALUE};
        Class<?> callback = Class.forName("net.minecraft.commands.CommandResultCallback");
        Object recorder = java.lang.reflect.Proxy.newProxyInstance(callback.getClassLoader(), new Class<?>[] {callback}, (proxy, method, args) -> {
            if (method.isDefault()) return java.lang.reflect.InvocationHandler.class.getMethod("invokeDefault", Object.class, java.lang.reflect.Method.class, Object[].class).invoke(null, proxy, method, args);
            if (method.getDeclaringClass() == Object.class) return method.getName().equals("toString") ? "fixture" : method.getName().equals("hashCode") ? (Object) 0 : (Object) (proxy == args[0]);
            if (args != null && args.length == 2) result[0] = (Integer) args[1];
            return null;
        });
        Object recorded = source.getClass().getMethod("withCallback", callback).invoke(source, recorder);
        commands.getClass().getMethod("performPrefixedCommand", source.getClass(), String.class).invoke(commands, recorded, command);
        if (result[0] == Integer.MIN_VALUE) throw new IllegalStateException("Native command reported no result: " + command);
        return result[0];
    }
    private static java.util.Properties properties(java.nio.file.Path path) throws Exception {
        java.util.Properties value = new java.util.Properties();
        try (java.io.InputStream input = Files.newInputStream(path)) { value.load(input); }
        return value;
    }
    private static void settingsDefaults() throws Exception {
        java.nio.file.Path directory = Files.createTempDirectory(Paths.get("."), "tandemount-settings-check-");
        Settings fresh = new Settings(directory.resolve("new.properties"));
        fresh.load();
        check(fresh.height == .8125 && fresh.rear == .5 && Files.exists(fresh.file), "fresh-config-uses-owner-defaults");
        java.nio.file.Path missing = directory.resolve("missing.properties");
        Files.write(missing, "enabled=true\nunknown=keep\n".getBytes(StandardCharsets.UTF_8));
        Settings partial = new Settings(missing); partial.load();
        check(partial.height == .8125 && partial.rear == .5, "missing-settings-use-owner-defaults");
        Files.write(missing, "height=1.125\nrear=0.6875\nunknown=keep\n".getBytes(StandardCharsets.UTF_8));
        partial.load(); partial.save();
        java.util.Properties saved = properties(missing);
        check(partial.height == 1.125 && partial.rear == .6875 && "keep".equals(saved.getProperty("unknown"))
                && "1.125".equals(saved.getProperty("height")) && "0.6875".equals(saved.getProperty("rear")), "saved-settings-remain-preserved");
        Files.delete(missing); partial.load();
        check(partial.height == .8125 && partial.rear == .5, "removed-config-reload-restores-owner-defaults");
    }
    private static void record(boolean passed, String error) {
        StringBuilder json = new StringBuilder("{\n  \"minecraft\":\"").append(Names.TABLE.getProperty("minecraft")).append("\",\n  \"platform\":\"").append(Names.TABLE.getProperty("platform")).append("\",\n  \"native_fixture\":").append(passed).append(",\n  \"error\":\"").append(error).append("\",\n  \"connected_clients\":false,\n  \"visual\":\"not-run\",\n  \"checks\":[");
        for (int i=0; i<checks.size(); i++) { if (i>0) json.append(','); json.append('"').append(checks.get(i)).append('"'); }
        json.append("],\n  \"world_change_fixture\":\"native-player-transfer-and-separate-mapped-level-guard\",\n  \"unloaded_chunk_fixture\":\"mapped-position-guard\",\n  \"loader_cancellation\":{");
        if (Names.TABLE.getProperty("platform").equals("fabric")) {
            json.append("\"status\":\"not-applicable\",\"reason\":\"Fabric Loader-only distribution supplies no native gameplay cancellation event bus; Fabric API and third-party protection mixins are not installed or tested\"");
        } else {
            boolean interaction = checks.contains("loader-native-interaction-veto-observed") && checks.contains("loader-cancelled-interaction-stays-cancelled");
            boolean mount = checks.contains("loader-native-mount-veto-observed") && checks.contains("loader-cancelled-mount-stays-cancelled");
            boolean dismount = checks.contains("loader-native-dismount-veto-observed") && checks.contains("loader-cancelled-dismount-retains-ride");
            json.append("\"status\":\"").append(interaction && mount && dismount ? "passed" : "incomplete")
                    .append("\",\"interaction\":").append(interaction).append(",\"mount\":").append(mount).append(",\"dismount\":").append(dismount);
        }
        json.append("}\n}\n");
        try { Files.write(Paths.get(System.getProperty("tandemount.selftest.result", "tandemount-native-result.json")), json.toString().getBytes(StandardCharsets.UTF_8)); }
        catch (Exception failure) { failure.printStackTrace(); }
        TandemRuntime.log("NATIVE RESULT " + passed);
    }
}
