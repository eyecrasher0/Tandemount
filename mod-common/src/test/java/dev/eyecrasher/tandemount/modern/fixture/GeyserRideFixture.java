/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.modern.fixture;

import dev.eyecrasher.tandemount.modern.Names;
import dev.eyecrasher.tandemount.modern.TandemRuntime;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

/** Server-thread scenario driven by the opt-in local Bedrock packet probe. */
public final class GeyserRideFixture {
    private static final Path COMMAND = Paths.get("tandemount-geyser-scenario.txt");
    private static Object horse, driver, rider;
    private static long setupAt, reportAt, moveAt;
    private static int moved;

    private GeyserRideFixture() {}

    public static void tick(Object server, long tick) throws Exception {
        if (Files.exists(COMMAND)) {
            String[] args = new String(Files.readAllBytes(COMMAND), StandardCharsets.UTF_8).trim().split("\\s+");
            Files.delete(COMMAND);
            if (args[0].equals("setup") && args.length == 3) {
                Object players = Names.call("server.players", server);
                driver = players.getClass().getMethod("getPlayerByName", String.class).invoke(players, args[1]);
                rider = players.getClass().getMethod("getPlayerByName", String.class).invoke(players, args[2]);
                if (driver == null || rider == null) throw new IllegalStateException("Both fixture riders must be connected");
                if (horse != null) Names.call("entity.discard", horse);
                Object level = Names.call("entity.level", driver);
                NativeTests.teleport(driver, level, 2.5, 70, 2.5);
                NativeTests.teleport(rider, level, 4.5, 70, 2.5);
                horse = NativeTests.horse(level, 3.5);
                Names.call("entity.position", horse, 3.5, 70.0, 2.5);
                Names.call("entity.rotation", horse, -90f);
                Names.call("mob.noAi", horse, true);
                setupAt = tick + 30;
                moveAt = reportAt = 0;
            } else if (args[0].equals("move") && args.length == 1) {
                moved = 0;
                moveAt = tick + 1;
            } else if (args[0].equals("dismount") && args.length == 2) {
                Object target;
                if (args[1].equals("rider")) target = rider;
                else if (args[1].equals("driver")) target = driver;
                else throw new IllegalArgumentException("Expected driver or rider");
                Names.call("entity.dismount", target);
                reportAt = tick + 12;
            } else if (args[0].equals("state") && args.length == 1) reportAt = tick;
            else throw new IllegalArgumentException("Unknown Geyser fixture command");
        }
        if (setupAt == tick) {
            if (!Names.mount(driver, horse)) throw new IllegalStateException("Fixture driver could not mount");
            reportAt = tick + 8;
        }
        if (moveAt == tick && moved < 28) {
            Names.call("entity.position", horse, 3.5 + ++moved * .25, 70.0, 2.5);
            moveAt = tick + 2;
            if (moved == 28) reportAt = tick + 3;
        }
        if (reportAt == tick) {
            Object seat = TandemRuntime.seatFor(horse);
            System.out.printf(Locale.ROOT, "PROBE horse=%d driver=%d rider=%d seat=%d horse_xyz=%.5f,%.5f,%.5f rider_name=%s rider_xyz=%.5f,%.5f,%.5f%n",
                    (Integer) Names.call("entity.id", horse), (Integer) Names.call("entity.id", driver),
                    (Integer) Names.call("entity.id", rider), seat == null ? -1 : (Integer) Names.call("entity.id", seat),
                    (Double) Names.call("entity.x", horse), (Double) Names.call("entity.y", horse),
                    (Double) Names.call("entity.z", horse), rider.getClass().getMethod("getScoreboardName").invoke(rider),
                    (Double) Names.call("entity.x", rider), (Double) Names.call("entity.y", rider),
                    (Double) Names.call("entity.z", rider));
        }
    }
}
