/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.fixture;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/** A disposable scenario for the supplied real Bedrock and Java protocol clients. */
public final class BedrockRideFixture extends JavaPlugin {
    private Horse horse;
    private Player driver, rider;
    private World world;
    private boolean folia;

    @Override public void onEnable() {
        world = Bukkit.getWorlds().get(0);
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            folia = true;
        } catch (ClassNotFoundException ordinary) {
            folia = false;
        }
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        switch (args[0]) {
            case "setup":
                Player first = Bukkit.getPlayerExact(args[1]), second = Bukkit.getPlayerExact(args[2]);
                if (first == null || second == null) throw new IllegalArgumentException("Probe players must be online");
                driver = first;
                rider = second;
                prepare();
                break;
            case "move":
                run(1, () -> move(0));
                break;
            case "dismount":
                run(1, () -> {
                    (args[1].equals("rider") ? rider : driver).leaveVehicle();
                    run(12, this::state);
                });
                break;
            default:
                run(1, this::state);
        }
        return true;
    }

    private void prepare() {
        Location start = new Location(world, 2.5, 70, 2.5, -90, 0);
        if (folia) {
            try {
                Method teleport = Player.class.getMethod("teleportAsync", Location.class);
                CompletableFuture<?> a = (CompletableFuture<?>) teleport.invoke(driver, start);
                CompletableFuture<?> b = (CompletableFuture<?>) teleport.invoke(rider, new Location(world, 4.5, 70, 2.5));
                CompletableFuture.allOf(a, b).thenRun(() -> run(1, this::setupHorse));
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        } else run(1, () -> {
            driver.teleport(start);
            rider.teleport(new Location(world, 4.5, 70, 2.5));
            setupHorse();
        });
    }

    private void setupHorse() {
        if (horse != null) horse.remove();
        for (int x = 0; x < 14; x++) for (int z = 0; z < 7; z++)
            world.getBlockAt(x, 69, z).setType(Material.STONE, false);
        horse = world.spawn(new Location(world, 3.5, 70, 2.5, -90, 0), Horse.class, h -> {
            h.setAdult();
            h.setTamed(true);
            h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            h.setAI(false);
            h.setInvulnerable(true);
            h.setPersistent(false);
        });
        run(30, () -> {
            horse.addPassenger(driver);
            Bukkit.getPluginManager().callEvent(new PlayerInteractEntityEvent(rider, horse, EquipmentSlot.HAND));
            run(8, this::state);
        });
    }

    private void move(int count) {
        if (!horse.isValid() || count >= 28) { state(); return; }
        try {
            Object entity = horse.getClass().getMethod("getHandle").invoke(horse);
            Method position = null;
            for (String name : new String[] {"setPos", "setPosition", "a_", "e"}) {
                try { position = entity.getClass().getMethod(name, double.class, double.class, double.class); break; }
                catch (NoSuchMethodException absent) { /* Exact Spigot names. */ }
            }
            if (position == null) throw new NoSuchMethodException("Native horse position");
            position.invoke(entity, 3.5 + (count + 1) * .25, 70.0, 2.5);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        run(2, () -> move(count + 1));
    }

    private void state() {
        org.bukkit.entity.Entity seat = rider.getVehicle();
        Location at = horse.getLocation();
        getLogger().info(String.format(Locale.ROOT, "PROBE horse=%d driver=%d rider=%d seat=%d horse_xyz=%.5f,%.5f,%.5f",
                horse.getEntityId(), driver.getEntityId(), rider.getEntityId(),
                seat == null ? -1 : seat.getEntityId(), at.getX(), at.getY(), at.getZ()));
    }

    private void run(long ticks, Runnable action) {
        if (!folia) {
            Bukkit.getScheduler().runTaskLater(this, action, ticks);
            return;
        }
        try {
            Class<?> type = Class.forName("io.papermc.paper.threadedregions.scheduler.RegionScheduler");
            Object scheduler = Bukkit.class.getMethod("getRegionScheduler").invoke(null);
            Method delayed = type.getMethod("runDelayed", Plugin.class, World.class, int.class, int.class,
                    Consumer.class, long.class);
            delayed.invoke(scheduler, this, world, 0, 0, (Consumer<Object>) ignored -> action.run(), ticks);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }
}
