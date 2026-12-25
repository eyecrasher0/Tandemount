package dev.eyecrasher.tandemount.modern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Server-thread ride state, shared by the modern loader adapters. */
public final class TandemRuntime {
    private static final Map<Object, Ride> RIDES = new IdentityHashMap<Object, Ride>();
    private static final Set<Object> SEATS = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    // Vanilla /reload replaces the command tree, so remember the registered one.
    private static Object registeredCommands;
    private static final Set<Object> DIMENSIONS_DIRTY = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    private static final Map<Object, Object> TRACKERS = new IdentityHashMap<Object, Object>();
    public static final Settings SETTINGS = new Settings();
    private static boolean initialized;
    private static boolean failed;
    private static boolean checkedGeyser;
    private static volatile GeyserModSeats bedrockSeats;
    private static long ticks;
    private TandemRuntime() {}
    public static void initialize() {
        if (initialized) return;
        initialized = true;
        try { SETTINGS.load(); log("Loaded for " + Names.TABLE.getProperty("platform") + " " + Names.TABLE.getProperty("minecraft")); }
        catch (Exception exception) { failed = true; log("Configuration rejected; riding disabled. " + exception.getClass().getSimpleName()); }
    }
    /** Since 26.4 the command tree is fixed once built, so join it while vanilla fills it. */
    public static void commandTree(Object dispatcher) {
        try { AdminCommands.register(dispatcher); }
        catch (Exception exception) { error("Command registration", exception); }
    }
    public static boolean isSeat(Object entity) { return SEATS.contains(entity); }

    public static void geyserJoin(Object connection, Object player) {
        if (!checkedGeyser) {
            checkedGeyser = true;
            GeyserModSeats opened = GeyserModSeats.open();
            synchronized (TandemRuntime.class) { bedrockSeats = opened; }
            if (opened != null) log("Geyser rear-seat projection enabled.");
        }
        GeyserModSeats adapter = bedrockSeats;
        if (adapter == null) return;
        try { adapter.joined(connection, player); }
        catch (Exception failure) { error("Geyser viewer registration", failure); }
    }

    public static Object geyserPacket(Object connection, Object packet) {
        GeyserModSeats adapter = bedrockSeats;
        if (adapter == null) return packet;
        try { return adapter.project(connection, packet); }
        catch (Exception failure) { error("Geyser rear-seat packet", failure); return packet; }
    }

    static void dimensionsChanged(Object entity) { if (isSeat(entity)) DIMENSIONS_DIRTY.add(entity); }
    private static Object posePacket(Object entity) throws Exception {
        Object value = Names.call("data.value", null, Names.field("Entity.DATA_POSE", null), Names.call("entity.getPose", entity));
        return Names.type("EntityDataPacket").getConstructor(int.class, List.class)
                .newInstance(((Number)Names.call("entity.id", entity)).intValue(), Collections.singletonList(value));
    }
    @SuppressWarnings("unchecked") public static void pairingTail(Object tracker, Object collector) {
        try {
            Object entity = Names.field("ServerEntity.entity", tracker);
            if (!isSeat(entity) || !Names.TABLE.containsKey("c.Interaction") || !Names.type("Interaction").isInstance(entity)) return;
            Object packet = posePacket(entity);
            if (collector instanceof java.util.function.Consumer) ((java.util.function.Consumer<Object>)collector).accept(packet);
            else Names.call("pairing.accept", collector, packet);
        } catch (Exception failure) { error("Native pairing dimensions", failure); }
    }
    public static void dirtyMetadataTail(Object tracker) {
        try {
            Object entity = Names.field("ServerEntity.entity", tracker);
            if (!DIMENSIONS_DIRTY.remove(entity)) return;
            Object packet = posePacket(entity);
            if (Names.has("tracker.broadcast")) Names.call("tracker.broadcast", tracker, packet);
            else Names.call("synchronizer.broadcast", Names.field("ServerEntity.synchronizer", tracker), packet);
        } catch (Exception failure) { error("Native tracked dimensions", failure); }
    }
    static void flushHelperMetadata(Object entity) throws Exception {
        Object tracker = TRACKERS.get(entity);
        if (tracker != null) Names.call("tracker.flushMetadata", tracker);
    }
    public static Object pass() {
        try { return Names.field("InteractionResult.PASS", null); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }
    public static void vanillaRideAttempt(Object horse, Object player) {
        // Older vanilla versions consume the occupied-horse interaction after
        // their ordinary mount attempt. This hook runs only on that native ride
        // path, after surrounding interaction/protection decisions have run.
        try { interact(horse, player, Names.field("InteractionHand.MAIN_HAND", null), pass()); }
        catch (Exception failure) { error("Native ride attempt", failure); }
    }
    public static Object interact(Object horse, Object player, Object hand, Object original) {
        initialize();
        if (failed || !SETTINGS.enabled || original != pass()) return original;
        try {
            if (hand != Names.field("InteractionHand.MAIN_HAND", null) || !Names.type("ServerPlayer").isInstance(player)) return original;
            if (horse.getClass() != Names.type("Horse") || Names.call("entity.level", horse) != Names.call("entity.level", player)) return original;
            if (!(Boolean) Names.call("horse.tamed", horse) || !(Boolean) Names.call("horse.saddled", horse) || (Boolean) Names.call("horse.baby", horse)) return declined(original, "the horse must be an adult, tamed and saddled");
            if (!(Boolean) Names.call("entity.alive", horse) || !(Boolean) Names.call("entity.alive", player) || Names.call("entity.vehicle", player) != null) return declined(original, "a rider or horse is dead, or the player already rides");
            // A stale slot may be reclaimed synchronously, never on a deferred retry.
            Ride prior = RIDES.get(horse);
            if (prior != null) {
                if (valid(prior)) return declined(original, "the horse already carries two riders");
                remove(prior);
            }
            List<?> passengers = (List<?>) Names.call("entity.passengers", horse);
            if (passengers.size() != 1 || !Names.type("ServerPlayer").isInstance(passengers.get(0))) return declined(original, "the horse needs exactly one player driver");
            for (Ride ride : RIDES.values()) if (ride.rider == player || ride.driver == player) return declined(original, "the player is in another shared ride");
            Object level = Names.call("entity.level", horse);
            if (excluded(level)) return declined(original, "this dimension is excluded");
            if (!loaded(level, Names.call("entity.blockPosition", horse))) return declined(original, "the horse is in an unloaded chunk");
            if (!NativeAttachment.available()) {
                debug("Exact seat capability unavailable");
                return original;
            }
            if (!destinationLoaded(horse, level)) return declined(original, "the seat position is in an unloaded chunk");
            NativeAttachment attachment = new NativeAttachment(horse, player, level);
            Ride ride = new Ride(horse, passengers.get(0), player, attachment, level);
            for (Object helper : attachment.helpers) SEATS.add(helper);
            RIDES.put(horse, ride); // Only this ride's registered anchor receives capacity.
            try {
                if (!destinationLoaded(ride)) { remove(ride); return declined(original, "the seat position is in an unloaded chunk"); }
                if (bedrockSeats != null) try { bedrockSeats.add(ride); }
                catch (Exception failure) { error("Geyser rear-seat registration", failure); }
                attachment.mount(level);
                if (!valid(ride)) { remove(ride); return declined(original, "the new ride failed validation"); }
                debug("Ride opened");
                return Names.field("InteractionResult.SUCCESS", null);
            } catch (Exception exception) {
                remove(ride);
                throw exception;
            }
        } catch (Exception exception) { error("Mount rejected", exception); return original; }
    }
    private static Object declined(Object original, String reason) {
        trace("Second rider declined: " + reason);
        return original;
    }
    private static double number(String method, Object entity) throws Exception { return ((Number) Names.call(method, entity)).doubleValue(); }
    private static boolean loaded(Object level, Object position) throws Exception {
        return !Names.has("level.loaded") || Boolean.TRUE.equals(Names.call("level.loaded", level, position));
    }
    private static boolean valid(Ride ride) throws Exception {
        if (!SETTINGS.enabled || excluded(ride.level)) return ended("shared riding is disabled here");
        for (Object entity : new Object[] {ride.horse, ride.driver, ride.rider, ride.seat}) {
            if (!(Boolean) Names.call("entity.alive", entity)) return ended("the horse, a rider or the seat is dead");
            if (Names.has("entity.removed") && (Boolean) Names.call("entity.removed", entity)) return ended("the horse, a rider or the seat was removed");
            if (Names.call("entity.level", entity) != ride.level) return ended("a rider or the horse changed dimension");
        }
        if (Names.has("player.disconnect") && ((Boolean) Names.call("player.disconnect", ride.driver) || (Boolean) Names.call("player.disconnect", ride.rider))) return ended("a rider disconnected");
        if (Names.call("entity.vehicle", ride.driver) != ride.horse || Names.call("entity.vehicle", ride.rider) != ride.seat) return ended("a rider dismounted");
        if (!((List<?>) Names.call("entity.passengers", ride.horse)).contains(ride.driver)) return ended("the driver dismounted");
        if (!((List<?>) Names.call("entity.passengers", ride.seat)).contains(ride.rider)) return ended("the second rider dismounted");
        if (!loaded(ride.level, Names.call("entity.blockPosition", ride.horse))) return ended("the horse is in an unloaded chunk");
        return ride.attachment.valid() || ended("the seat attachment changed");
    }
    private static boolean ended(String reason) {
        trace("Shared ride ends: " + reason);
        return false;
    }
    private static boolean destinationLoaded(Ride ride) throws Exception {
        return destinationLoaded(ride.horse, ride.level);
    }
    private static boolean destinationLoaded(Object horse, Object level) throws Exception {
        // Guard every possible native helper destination before native position
        // calls. Fixed-size carriers span at most 2.4 blocks in either horizontal
        // direction; scaled carriers span at most rear + .04. Native 1.16.5
        // setters can load chunks, so no graph primitive bypasses this check.
        double x = number("entity.x", horse), y = number("entity.y", horse), z = number("entity.z", horse);
        double yaw = Math.toRadians(number("entity.yaw", horse));
        double rearX = x + Math.sin(yaw) * SETTINGS.rear;
        double rearZ = z - Math.cos(yaw) * SETTINGS.rear;
        if (!loaded(level, blockPosition(rearX, y + SETTINGS.height, rearZ))) return false;
        if (NativeAttachment.nativeAvailable() && Names.hasField("Attributes.SCALE")) {
            double reach = SETTINGS.rear + (double)0.3F / 16;
            if (!loaded(level, blockPosition(x + Math.sin(yaw)*reach, y, z-Math.cos(yaw)*reach))) return false;
        }
        if (NativeAttachment.nativeAvailable() && !Names.hasField("Attributes.SCALE")) {
            // A paired angular chain has a bounded temporary lateral excursion.
            double spread = Math.acos(SETTINGS.rear / (8 * (double) 0.3F));
            double dx = Math.sin(yaw + spread) * (double) 0.3F;
            double dz = -Math.cos(yaw + spread) * (double) 0.3F;
            for (int pair = 0; pair < 4; pair++) {
                double fraction = pair / 4.0;
                if (!loaded(level, blockPosition(x + (rearX-x)*fraction + dx, y, z + (rearZ-z)*fraction + dz))) return false;
            }
        }
        return true;
    }
    static boolean excluded(Object level) throws Exception {
        return SETTINGS.excludedDimensions.contains(Names.call("dimension.location", Names.call("level.dimension", level)).toString());
    }
    private static Object blockPosition(double x, double y, double z) throws Exception {
        return Names.type("BlockPos").getConstructor(int.class, int.class, int.class)
                .newInstance((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
    private static boolean update(Ride ride) throws Exception {
        if (!destinationLoaded(ride)) return ended("the seat position is in an unloaded chunk");
        ride.attachment.update(false);
        if (bedrockSeats != null) try { bedrockSeats.move(ride, TRACKERS.get(ride.seat)); }
        catch (Exception failure) { error("Geyser rear-seat position", failure); }
        return true;
    }
    public static boolean allowHelperPassenger(Object horse, Object passenger) {
        Ride ride = RIDES.get(horse);
        if (ride == null || !ride.attachment.nativeGraph || ride.attachment.anchor != passenger) return false;
        try {
            List<?> occupants = (List<?>) Names.call("entity.passengers", horse);
            return occupants.size() == 1 && occupants.get(0) == ride.driver;
        } catch (Exception failure) { return false; }
    }
    public static void entityTick(Object entity) {
        Ride ride = RIDES.get(entity);
        if (ride == null) return;
        try { if (!valid(ride) || !update(ride)) remove(ride); }
        catch (Exception exception) { error("Ride cleanup", exception); remove(ride); }
    }
    public static void tracker(Object tracker, Object entity) {
        if (!isSeat(entity)) return;
        try {
            TRACKERS.put(entity, tracker);
            Names.field("ServerEntity.updateInterval", tracker, Names.fieldType("ServerEntity.updateInterval") == int.class ? 1 : Names.call("update.periodic", null, 1));
        }
        catch (Exception exception) { error("Seat tracking interval", exception); }
    }
    public static void tick(Object server) {
        initialize();
        ticks++;
        if (bedrockSeats != null && ticks % 20 == 0) bedrockSeats.cleanup();
        if (Names.has("commands.dispatcher")) try {
            Object commands = Names.call("server.commands", server);
            if (commands != registeredCommands) {
                registeredCommands = commands;
                AdminCommands.register(Names.call("commands.dispatcher", commands));
            }
        } catch (Exception exception) { error("Command registration", exception); }
        for (Ride ride : new ArrayList<Ride>(RIDES.values())) {
            try { if (!valid(ride)) remove(ride); }
            catch (Exception exception) { remove(ride); error("Ride lifecycle", exception); }
        }
        if (Boolean.getBoolean("tandemount.networktest")) fixture("ProtocolEvidence", server);
        if (Boolean.getBoolean("tandemount.selftest")) fixture("NativeTests", server);
        if (Boolean.getBoolean("tandemount.networktest")) fixture("ModernWireTests", server);
        if (Names.TABLE.containsKey("h.geyserSend") && Boolean.getBoolean("tandemount.geysertest"))
            fixture("GeyserRideFixture", server);
    }
    private static void fixture(String name, Object server) {
        try { Class.forName("dev.eyecrasher.tandemount.modern.fixture." + name).getMethod("tick", Object.class, long.class).invoke(null, server, ticks); }
        catch (Exception failure) { throw new IllegalStateException("Install the separate exact test fixture JAR for opt-in testing", failure); }
    }
    public static void stop(Object server) {
        for (Ride ride : new ArrayList<Ride>(RIDES.values())) remove(ride);
        registeredCommands = null;
        checkedGeyser = false;
        GeyserModSeats adapter = bedrockSeats;
        if (adapter != null) adapter.afterWrites(() -> {
            synchronized (TandemRuntime.class) {
                if (bedrockSeats == adapter) bedrockSeats = null;
            }
        });
    }
    public static boolean helperTransfer(Object entity, Object transition) {
        if (!isSeat(entity)) return false;
        try {
            if (Names.call("transition.level", transition) == Names.call("entity.level", entity)) return false;
            for (Ride ride : new ArrayList<Ride>(RIDES.values())) {
                if (ride.attachment.anchor != entity) continue;
                Object destination = Boolean.TRUE.equals(Names.call("transition.passenger", transition))
                        && Names.call("entity.vehicle", ride.rider) == ride.seat
                        && Names.call("entity.level", ride.rider) == ride.level
                        ? ride.attachment.passengerTransition(transition) : null;
                remove(ride);
                // This invokes the player's own exact native loader transfer,
                // including its cancellation and the original native callback.
                if (destination != null) Names.call("entity.transfer", ride.rider, destination);
                return true;
            }
        } catch (Exception failure) { error("Shared native transfer", failure); }
        for (Ride ride : new ArrayList<Ride>(RIDES.values()))
            for (Object helper : ride.attachment.helpers) if (helper == entity) { remove(ride); return true; }
        return true; // A managed helper must never become an ordinary clone.
    }
    public static boolean earlyTransfer(Object entity) {
        if (!isSeat(entity)) return false;
        for (Ride candidate : new ArrayList<Ride>(RIDES.values()))
            for (Object helper : candidate.attachment.helpers) if (helper == entity) { remove(candidate); return true; }
        return true;
    }
    public static void afterEarlyTransfer(Object result, Object entity) {
        Ride ride = RIDES.get(entity);
        if (result != null && ride != null) remove(ride);
    }
    private static void remove(Ride ride) {
        RIDES.remove(ride.horse);
        for (int index = ride.attachment.helpers.length - 1; index >= 0; index--) discardSeat(ride.attachment.helpers[index]);
        if (bedrockSeats != null) try { bedrockSeats.remove(ride); }
        catch (Exception failure) { error("Geyser rear-seat retirement", failure); }
        debug("Ride closed");
    }
    private static void discardSeat(Object seat) {
        try {
            // Older native remove() leaves its passengers attached until their
            // next tick. Detach synchronously so an immediate retry is safe.
            for (Object passenger : new ArrayList<Object>((List<?>) Names.call("entity.passengers", seat))) Names.call("entity.dismount", passenger);
            Names.call("entity.discard", seat);
        }
        catch (Exception exception) { error("Seat removal", exception); }
        finally { SEATS.remove(seat); DIMENSIONS_DIRTY.remove(seat); TRACKERS.remove(seat); }
    }
    public static int rideCount() { return RIDES.size(); }
    public static int seatCount() { return RIDES.size(); }
    public static int helperCount() { return SEATS.size(); }
    public static Object[] helpersFor(Object horse) { Ride ride = RIDES.get(horse); return ride == null ? new Object[0] : ride.attachment.helpers.clone(); }
    public static Object seatFor(Object horse) { Ride ride = RIDES.get(horse); return ride == null ? null : ride.seat; }
    public static void applySettings() {
        failed = false;
        for (Ride ride : new ArrayList<Ride>(RIDES.values())) {
            try { if (!SETTINGS.enabled || !valid(ride) || !update(ride)) remove(ride); }
            catch (Exception exception) { remove(ride); error("Settings application", exception); }
        }
    }
    public static void log(String message) { System.out.println("[Tandemount] " + message); }
    private static void debug(String message) { if (SETTINGS.debug) log(message); }
    private static void trace(String message) { if (SETTINGS.debug || Boolean.getBoolean("tandemount.selftest")) log(message); }
    static void error(String action, Exception exception) {
        // Do not log entity names, identifiers, positions, chat, credentials or authentication data.
        log(action + ": " + exception.getClass().getSimpleName());
        if (Boolean.getBoolean("tandemount.selftest")) exception.printStackTrace();
    }
    static final class Ride {
        final Object horse, driver, rider, seat, level;
        final NativeAttachment attachment;
        Ride(Object horse, Object driver, Object rider, NativeAttachment attachment, Object level) { this.horse=horse; this.driver=driver; this.rider=rider; this.attachment=attachment; this.seat=attachment.seat; this.level=level; }
    }
}
