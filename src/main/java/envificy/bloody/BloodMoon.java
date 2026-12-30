package envificy.bloody;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.inventory.InventoryType;

/** Calendario, avisos, ambiente y castigo por morir. */
final class BloodMoon implements Listener {
    static final TextColor BLOOD = TextColor.color(0xC1121F);
    private static final long NIGHT_START = 13000, NIGHT_END = 23000;

    private final BloodyPlugin plugin;
    private final Sky sky;
    private final Mobs mobs;
    private final BossBar bar = BossBar.bossBar(Component.text("☽ LUNA SANGRIENTA ☾", BLOOD, TextDecoration.BOLD),
            1f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
    private final File stateFile;
    private YamlConfiguration state;
    private World world;
    private boolean active;

    BloodMoon(BloodyPlugin plugin, Sky sky, Mobs mobs) {
        this.plugin = plugin;
        this.sky = sky;
        this.mobs = mobs;
        this.stateFile = new File(plugin.getDataFolder(), "estado.yml");
    }

    World world() {
        return world;
    }

    boolean active() {
        return active;
    }

    private long day() {
        return Math.floorDiv(world.getFullTime(), 24000L);
    }

    private long timeOfDay() {
        return Math.floorMod(world.getFullTime(), 24000L);
    }

    private long period() {
        return Math.max(2, plugin.getConfig().getLong("luna.cada-dias", 10));
    }

    private boolean isMoonDay(long day) {
        return (day + 1) % period() == 0;
    }

    void start() {
        String name = plugin.getConfig().getString("mundo", "");
        world = name.isBlank() ? null : Bukkit.getWorld(name);
        if (world == null) {
            world = Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == World.Environment.NORMAL)
                    .findFirst().orElse(Bukkit.getWorlds().getFirst());
        }
        state = YamlConfiguration.loadConfiguration(stateFile);
        mobs.setWorld(world);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::ambience, 20L, 10L);
    }

    void shutdown() {
        if (world == null) return;
        if (active) {
            world.setSpawnLimit(SpawnCategory.MONSTER, -1);
            mobs.cleanUp();
        }
        Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
        sky.shutdown();
    }

    private void save() {
        try {
            state.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar estado.yml: " + e.getMessage());
        }
    }

    private void tick() {
        long day = day(), time = timeOfDay();
        boolean night = time >= NIGHT_START && time < NIGHT_END;
        boolean scheduled = isMoonDay(day) || state.getLong("forzada", -1) == day;
        boolean should = night && scheduled && state.getLong("cancelada", -1) != day;

        if (should && !active) begin();
        else if (!should && active) end();

        if (time < NIGHT_START) {
            if (isMoonDay(day + 1)) warn("manana", day, "Mañana por la noche se alzará la Luna Sangrienta...");
            if (isMoonDay(day)) {
                warn("hoy", day, "La próxima noche será de Luna Sangrienta. ¡Prepárate!");
                if (time >= 11500) warn("pronto", day, "El sol se oculta... la sangre está por teñir el cielo.");
            }
        }
        if (active) {
            bar.progress(Math.clamp((NIGHT_END - time) / (float) (NIGHT_END - NIGHT_START), 0f, 1f));
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getWorld().equals(world)) p.showBossBar(bar);
                else p.hideBossBar(bar);
            }
        }
    }

    private void warn(String key, long day, String message) {
        if (state.getLong("aviso." + key, -1) == day) return;
        if (world.getPlayers().isEmpty()) return;
        state.set("aviso." + key, day);
        save();
        broadcast(Component.text("☽ " + message, BLOOD, TextDecoration.BOLD));
        title("☽", message, Sound.BLOCK_BELL_RESONATE);
    }

    private void broadcast(Component message) {
        world.getPlayers().forEach(p -> p.sendMessage(message));
    }

    private void title(String main, String sub, Sound sound) {
        Title title = Title.title(Component.text(main, BLOOD, TextDecoration.BOLD),
                Component.text(sub, NamedTextColor.RED),
                Title.Times.times(Duration.ofMillis(800), Duration.ofSeconds(4), Duration.ofSeconds(1)));
        for (Player p : world.getPlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), sound, 1f, 0.6f);
        }
    }

    private void begin() {
        active = true;
        sky.setActive(world, true);
        world.setSpawnLimit(SpawnCategory.MONSTER, 130);
        mobs.setActive(true);
        title("LUNA SANGRIENTA", "Si mueres, lo pierdes todo", Sound.ENTITY_WITHER_SPAWN);
        broadcast(Component.text("☽ La Luna Sangrienta se ha alzado. Si mueres esta noche, perderás tu inventario.", BLOOD));
    }

    private void end() {
        active = false;
        sky.setActive(world, false);
        world.setSpawnLimit(SpawnCategory.MONSTER, -1);
        mobs.setActive(false);
        mobs.cleanUp();
        Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
        title("Amanece", "Has sobrevivido a la Luna Sangrienta", Sound.BLOCK_BEACON_ACTIVATE);
    }

    void force() {
        state.set("forzada", day());
        state.set("cancelada", -1);
        save();
        long time = timeOfDay();
        if (time < NIGHT_START || time >= NIGHT_END) world.setFullTime(day() * 24000 + NIGHT_START);
        tick();
    }

    void cancel() {
        state.set("cancelada", day());
        state.set("forzada", -1);
        save();
        tick();
    }

    Component info() {
        if (active) return Component.text("☽ La Luna Sangrienta está activa ahora mismo.", BLOOD);
        long day = day();
        long next = day;
        if (timeOfDay() >= NIGHT_START) next++;
        while (!isMoonDay(next)) next++;
        long left = next - day;
        String when = left == 0 ? "esta noche" : left == 1 ? "mañana por la noche" : "en " + left + " días";
        return Component.text("☽ Próxima Luna Sangrienta: " + when + ".", BLOOD);
    }

    private void ambience() {
        if (!active) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        var dust = new Particle.DustOptions(Color.fromRGB(120, 0, 0), 1.3f);
        for (Player p : world.getPlayers()) {
            p.spawnParticle(Particle.DUST, p.getLocation().add(0, 3, 0), 25, 8, 4, 8, 0, dust);
            if (random.nextInt(30) == 0) {
                p.playSound(p.getLocation(), random.nextBoolean() ? Sound.AMBIENT_CAVE : Sound.ENTITY_WOLF_AMBIENT, 0.6f, 0.5f);
            }
        }
    }

    @EventHandler
    public void onBed(PlayerBedEnterEvent event) {
        if (!active || !event.getPlayer().getWorld().equals(world)) return;
        if (!plugin.getConfig().getBoolean("luna.no-dejar-dormir", true)) return;
        event.setCancelled(true);
        event.getPlayer().sendActionBar(Component.text("No puedes dormir bajo la Luna Sangrienta", BLOOD));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!active || !player.getWorld().equals(world) || player.getGameMode() == GameMode.CREATIVE) return;
        boolean delete = !plugin.getConfig().getString("muerte.modo", "borrar").equalsIgnoreCase("soltar");

        boolean kept = event.getKeepInventory();
        event.setKeepInventory(false);
        if (delete) {
            event.getDrops().clear();
            // Tampoco se salva lo que esté en el cursor o en la cuadrícula de crafteo
            player.setItemOnCursor(null);
            InventoryType open = player.getOpenInventory().getTopInventory().getType();
            if (open == InventoryType.CRAFTING || open == InventoryType.WORKBENCH) {
                player.getOpenInventory().getTopInventory().clear();
            }
            player.getInventory().clear();
        } else if (kept) {
            // Con keepInventory la lista de drops viene vacía: hay que llenarla
            event.getDrops().clear();
            for (var item : player.getInventory().getContents()) {
                if (item != null && !item.isEmpty()) event.getDrops().add(item.clone());
            }
            player.getInventory().clear();
        }
        player.sendMessage(Component.text("La Luna Sangrienta se ha quedado con todas tus cosas.", BLOOD));
    }
}
