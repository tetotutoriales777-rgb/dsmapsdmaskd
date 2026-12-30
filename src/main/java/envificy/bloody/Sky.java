package envificy.bloody;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.world.WorldClock;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/**
 * Cielo rojo: un reloj propio que activa la línea de tiempo del datapack.
 * Agua roja: se manda a los clientes el chunk con el bioma de sangre y en el
 * mismo instante se restauran los biomas reales, así el mundo nunca se modifica.
 */
final class Sky implements Listener {
    private static final int FADE = 200;

    private final BloodyPlugin plugin;
    private WorldClock clock;
    private Biome blood;
    private World world;
    private boolean active;
    private int fade;
    private final Set<Long> painted = new HashSet<>();
    private final Set<Long> toPaint = new LinkedHashSet<>();
    private final ArrayDeque<Long> toRestore = new ArrayDeque<>();

    Sky(BloodyPlugin plugin) {
        this.plugin = plugin;
    }

    void init() {
        clock = RegistryAccess.registryAccess().getRegistry(RegistryKey.WORLD_CLOCK).get(Key.key("bloodyarmors", "luna"));
        blood = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME).get(Key.key("bloodyarmors", "luna"));
        if (clock == null || blood == null) {
            plugin.getLogger().severe("El datapack no se cargó: no habrá cielo ni agua roja. Reinicia el servidor por completo.");
        }
        if (clock != null) {
            World main = Bukkit.getWorlds().getFirst();
            main.setClockPaused(clock, true);
            main.setFullTime(clock, 0);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::scan, 20L, 20L);
    }

    void setActive(World world, boolean value) {
        this.world = world;
        this.active = value;
        toPaint.clear();
        if (value) {
            toRestore.clear();
            painted.clear();
            scan();
        } else {
            toRestore.addAll(painted);
            painted.clear();
        }
    }

    void shutdown() {
        if (clock != null) Bukkit.getWorlds().getFirst().setFullTime(clock, 0);
        if (world == null) return;
        toRestore.addAll(painted);
        toRestore.forEach(this::resend);
        toRestore.clear();
        painted.clear();
    }

    private void scan() {
        if (!active || blood == null || !plugin.getConfig().getBoolean("agua-roja.activada", true)) return;
        int radius = Math.min(plugin.getConfig().getInt("agua-roja.radio-chunks", 8), world.getViewDistance());
        for (int ring = 0; ring <= radius; ring++) {
            for (Player p : world.getPlayers()) {
                Chunk center = p.getLocation().getChunk();
                for (int dx = -ring; dx <= ring; dx++) {
                    for (int dz = -ring; dz <= ring; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                        long key = Chunk.getChunkKey(center.getX() + dx, center.getZ() + dz);
                        if (!painted.contains(key)) toPaint.add(key);
                    }
                }
            }
        }
    }

    private void tick() {
        // Transición suave del cielo (10 segundos al entrar y al salir)
        int target = active ? FADE : 0;
        if (clock != null && fade != target) {
            fade += Integer.signum(target - fade);
            Bukkit.getWorlds().getFirst().setFullTime(clock, fade);
        }
        if (world == null) return;
        int budget = Math.max(1, plugin.getConfig().getInt("agua-roja.chunks-por-tick", 4));
        var iterator = toPaint.iterator();
        while (budget > 0 && iterator.hasNext()) {
            long key = iterator.next();
            iterator.remove();
            if (paint(key)) {
                painted.add(key);
                budget--;
            }
        }
        while (budget > 0 && !toRestore.isEmpty()) {
            resend(toRestore.poll());
            budget--;
        }
    }

    private boolean paint(long key) {
        int cx = (int) key, cz = (int) (key >>> 32);
        if (!world.isChunkLoaded(cx, cz)) return false;
        int min = world.getMinHeight(), max = world.getMaxHeight();
        Biome[] real = new Biome[16 * (max - min) / 4];
        int i = 0;
        for (int x = 0; x < 16; x += 4) {
            for (int z = 0; z < 16; z += 4) {
                for (int y = min; y < max; y += 4) {
                    real[i++] = world.getBiome((cx << 4) + x, y, (cz << 4) + z);
                }
            }
        }
        try {
            fill(cx, cz, min, max, null);
            world.refreshChunk(cx, cz);
        } finally {
            fill(cx, cz, min, max, real);
        }
        return true;
    }

    private void fill(int cx, int cz, int min, int max, Biome[] values) {
        int i = 0;
        for (int x = 0; x < 16; x += 4) {
            for (int z = 0; z < 16; z += 4) {
                for (int y = min; y < max; y += 4) {
                    world.setBiome((cx << 4) + x, y, (cz << 4) + z, values == null ? blood : values[i++]);
                }
            }
        }
    }

    private void resend(long key) {
        int cx = (int) key, cz = (int) (key >>> 32);
        if (world.isChunkLoaded(cx, cz)) world.refreshChunk(cx, cz);
    }

    /** Si a alguien le llega un chunk normal durante la luna, se vuelve a teñir. */
    @EventHandler
    public void onChunkSent(PlayerChunkLoadEvent event) {
        if (!active || !event.getWorld().equals(world)) return;
        long key = event.getChunk().getChunkKey();
        painted.remove(key);
        toPaint.add(key);
    }
}
