package envificy.bloody;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;

/** Enemigos reforzados y el jefe Coloso Sangriento. */
final class Mobs implements Listener {
    private static final String EXTRA = "extra", BUFFED = "reforzado", BOSS = "jefe";

    private final BloodyPlugin plugin;
    private final Items items;
    private final NamespacedKey tag, buff;
    private final Map<UUID, BossBar> bosses = new HashMap<>();
    private World world;
    private boolean active;
    private int bossTick;

    Mobs(BloodyPlugin plugin, Items items) {
        this.plugin = plugin;
        this.items = items;
        this.tag = new NamespacedKey(plugin, "enemigo");
        this.buff = new NamespacedKey(plugin, "luna");
    }

    void setWorld(World world) {
        this.world = world;
    }

    void setActive(boolean active) {
        this.active = active;
        if (active) world.getLivingEntities().forEach(e -> {
            if (e instanceof Monster) reinforce((Monster) e);
        });
    }

    void start() {
        long every = Math.max(1, plugin.getConfig().getLong("enemigos.cada-segundos", 3)) * 20;
        Bukkit.getScheduler().runTaskTimer(plugin, this::wave, every, every);
        Bukkit.getScheduler().runTaskTimer(plugin, this::bossLoop, 10L, 10L);
    }

    private String kind(Entity e) {
        return e.getPersistentDataContainer().get(tag, PersistentDataType.STRING);
    }

    private void mark(Entity e, String kind) {
        e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, kind);
    }

    void cleanUp() {
        for (LivingEntity e : world.getLivingEntities()) {
            String kind = kind(e);
            if (kind == null) continue;
            if (kind.equals(BUFFED)) unbuff(e);
            else {
                e.getWorld().spawnParticle(Particle.LARGE_SMOKE, e.getLocation().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
                e.remove();
            }
        }
        bosses.values().forEach(bar -> Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar)));
        bosses.clear();
    }

    private void unbuff(LivingEntity e) {
        for (Attribute attribute : new Attribute[] {Attribute.MAX_HEALTH, Attribute.ATTACK_DAMAGE, Attribute.MOVEMENT_SPEED}) {
            AttributeInstance instance = e.getAttribute(attribute);
            if (instance != null) instance.removeModifier(buff);
        }
        AttributeInstance health = e.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) e.setHealth(Math.min(e.getHealth(), health.getValue()));
        e.getPersistentDataContainer().remove(tag);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (active) return;
        for (Entity e : event.getEntities()) {
            if (e instanceof LivingEntity living && BUFFED.equals(kind(e))) unbuff(living);
        }
    }

    private void boost(LivingEntity e, Attribute attribute, double extra) {
        AttributeInstance instance = e.getAttribute(attribute);
        if (instance == null || instance.getModifier(buff) != null) return;
        instance.addModifier(new AttributeModifier(buff, extra, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private void set(LivingEntity e, Attribute attribute, double value) {
        AttributeInstance instance = e.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    private void reinforce(Monster monster) {
        if (kind(monster) != null) return;
        if (monster instanceof Wither || monster instanceof Warden || monster instanceof ElderGuardian) return;
        mark(monster, BUFFED);
        boost(monster, Attribute.MAX_HEALTH, 0.5);
        boost(monster, Attribute.ATTACK_DAMAGE, 0.35);
        boost(monster, Attribute.MOVEMENT_SPEED, 0.1);
        AttributeInstance health = monster.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) monster.setHealth(health.getValue());
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent event) {
        if (!active || !event.getLocation().getWorld().equals(world)) return;
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        if (event.getEntity() instanceof Monster monster) reinforce(monster);
    }

    private boolean hunted(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    private Location findSpot(Player player, int height) {
        var random = ThreadLocalRandom.current();
        int maxLight = plugin.getConfig().getInt("enemigos.luz-maxima", 7);
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble(Math.PI * 2), distance = random.nextDouble(18, 36);
            int x = player.getLocation().getBlockX() + (int) (Math.cos(angle) * distance);
            int z = player.getLocation().getBlockZ() + (int) (Math.sin(angle) * distance);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int base = player.getLocation().getBlockY();
            for (int y = Math.min(base + 12, world.getMaxHeight() - height - 1); y > Math.max(base - 12, world.getMinHeight()); y--) {
                Block floor = world.getBlockAt(x, y - 1, z);
                if (!floor.getType().isSolid() || !floor.getType().isOccluding()) continue;
                boolean free = true;
                for (int h = 0; h < height && free; h++) {
                    Block b = world.getBlockAt(x, y + h, z);
                    free = b.isPassable() && !b.isLiquid();
                }
                if (free && world.getBlockAt(x, y, z).getLightFromBlocks() <= maxLight) {
                    return new Location(world, x + 0.5, y, z + 0.5);
                }
            }
        }
        return null;
    }

    private void wave() {
        if (!active || world.getDifficulty() == Difficulty.PEACEFUL) return;
        var random = ThreadLocalRandom.current();
        List<Player> players = new ArrayList<>(world.getPlayers().stream().filter(this::hunted).toList());
        int perPlayer = plugin.getConfig().getInt("enemigos.por-jugador", 3);
        int cap = plugin.getConfig().getInt("enemigos.maximo-cerca", 35);
        for (Player p : players) {
            long near = p.getNearbyEntities(48, 32, 48).stream().filter(e -> e instanceof Monster).count();
            for (int i = 0; i < perPlayer && near + i < cap; i++) {
                Location spot = findSpot(p, 2);
                if (spot != null) spawnEnemy(spot, p);
            }
        }
        if (!players.isEmpty() && random.nextDouble() < plugin.getConfig().getDouble("jefe.probabilidad", 0.01)) {
            spawnBossNear(players.get(random.nextInt(players.size())));
        }
    }

    private void prepare(Mob mob, String kind, String name, Player target) {
        mark(mob, kind);
        mob.customName(Component.text(name, BloodMoon.BLOOD));
        mob.setPersistent(false);
        mob.setCanPickupItems(false);
        mob.setTarget(target);
    }

    private ItemStack leather(Material material, int rgb) {
        ItemStack item = new ItemStack(material);
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(Color.fromRGB(rgb)));
        return item;
    }

    private void equip(Mob mob, EquipmentSlot slot, ItemStack item) {
        var equipment = mob.getEquipment();
        equipment.setItem(slot, item);
        equipment.setDropChance(slot, 0f);
    }

    private void health(LivingEntity e, double value) {
        set(e, Attribute.MAX_HEALTH, value);
        e.setHealth(e.getAttribute(Attribute.MAX_HEALTH).getValue());
    }

    private void spawnEnemy(Location spot, Player target) {
        int roll = ThreadLocalRandom.current().nextInt(100);
        if (roll < 40) {
            world.spawn(spot, Zombie.class, z -> {
                prepare(z, EXTRA, "Zombi Sangriento", target);
                z.setAdult();
                health(z, 30);
                set(z, Attribute.ATTACK_DAMAGE, 5);
                set(z, Attribute.MOVEMENT_SPEED, 0.28);
                equip(z, EquipmentSlot.CHEST, leather(Material.LEATHER_CHESTPLATE, 0x6B0000));
            });
        } else if (roll < 65) {
            world.spawn(spot, Skeleton.class, s -> {
                prepare(s, EXTRA, "Arquero Carmesí", target);
                health(s, 30);
                equip(s, EquipmentSlot.HEAD, leather(Material.LEATHER_HELMET, 0x8B0000));
                equip(s, EquipmentSlot.HAND, new ItemStack(Material.BOW));
            });
        } else if (roll < 85) {
            world.spawn(spot, Spider.class, s -> {
                prepare(s, EXTRA, "Araña de Sangre", target);
                health(s, 26);
                set(s, Attribute.ATTACK_DAMAGE, 5);
                set(s, Attribute.MOVEMENT_SPEED, 0.36);
            });
        } else {
            world.spawn(spot, Zombie.class, z -> {
                prepare(z, EXTRA, "Bruto Sangriento", target);
                z.setAdult();
                health(z, 60);
                set(z, Attribute.ATTACK_DAMAGE, 8);
                set(z, Attribute.SCALE, 1.25);
                set(z, Attribute.KNOCKBACK_RESISTANCE, 0.6);
                equip(z, EquipmentSlot.HEAD, leather(Material.LEATHER_HELMET, 0x3A0000));
                equip(z, EquipmentSlot.CHEST, new ItemStack(Material.IRON_CHESTPLATE));
                equip(z, EquipmentSlot.HAND, new ItemStack(Material.IRON_AXE));
            });
        }
    }

    boolean spawnBossNear(Player player) {
        bosses.keySet().removeIf(id -> {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) return false;
            BossBar bar = bosses.get(id);
            Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
            return true;
        });
        if (bosses.size() >= Math.min(2, plugin.getConfig().getInt("jefe.maximo", 2))) return false;
        Location spot = findSpot(player, 5);
        if (spot == null) return false;
        Zombie boss = world.spawn(spot, Zombie.class, z -> {
            prepare(z, BOSS, "Coloso Sangriento", player);
            z.setCustomNameVisible(true);
            z.setAdult();
            z.setRemoveWhenFarAway(false);
            health(z, Math.clamp(plugin.getConfig().getDouble("jefe.vida", 400), 20, 1024));
            set(z, Attribute.ATTACK_DAMAGE, plugin.getConfig().getDouble("jefe.dano", 12));
            set(z, Attribute.SCALE, 2.5);
            set(z, Attribute.MOVEMENT_SPEED, 0.27);
            set(z, Attribute.KNOCKBACK_RESISTANCE, 1.0);
            set(z, Attribute.FOLLOW_RANGE, 64);
            set(z, Attribute.STEP_HEIGHT, 1.5);
            set(z, Attribute.SPAWN_REINFORCEMENTS, 0);
            equip(z, EquipmentSlot.HEAD, leather(Material.LEATHER_HELMET, 0x2B0000));
            equip(z, EquipmentSlot.CHEST, leather(Material.LEATHER_CHESTPLATE, 0x5A0000));
            equip(z, EquipmentSlot.LEGS, leather(Material.LEATHER_LEGGINGS, 0x3A0000));
            equip(z, EquipmentSlot.FEET, leather(Material.LEATHER_BOOTS, 0x2B0000));
        });
        if (!boss.isValid()) return false;
        bosses.put(boss.getUniqueId(), BossBar.bossBar(
                Component.text("Coloso Sangriento", BloodMoon.BLOOD, TextDecoration.BOLD),
                1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
        for (Player p : world.getPlayers()) {
            if (p.getLocation().distanceSquared(spot) > 64 * 64) continue;
            p.playSound(spot, Sound.ENTITY_RAVAGER_ROAR, 3f, 0.5f);
            p.sendMessage(Component.text("Un Coloso Sangriento ha despertado...", BloodMoon.BLOOD, TextDecoration.ITALIC));
        }
        return true;
    }

    private void bossLoop() {
        bossTick++;
        var iterator = bosses.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BossBar bar = entry.getValue();
            if (!(Bukkit.getEntity(entry.getKey()) instanceof Zombie boss) || !boss.isValid() || boss.isDead()) {
                Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
                iterator.remove();
                continue;
            }
            double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
            bar.progress((float) Math.clamp(boss.getHealth() / max, 0, 1));
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getWorld().equals(boss.getWorld()) && p.getLocation().distanceSquared(boss.getLocation()) < 48 * 48) p.showBossBar(bar);
                else p.hideBossBar(bar);
            }
            // Golpe contra el suelo cada 8 segundos
            if (bossTick % 16 == 0) slam(boss);
        }
    }

    private void slam(Zombie boss) {
        Location at = boss.getLocation();
        List<Player> near = boss.getWorld().getPlayers().stream()
                .filter(p -> hunted(p) && p.getLocation().distanceSquared(at) < 36).toList();
        if (near.isEmpty()) return;
        boss.getWorld().spawnParticle(Particle.DUST, at.clone().add(0, 0.3, 0), 150, 3, 0.2, 3, 0,
                new Particle.DustOptions(Color.fromRGB(140, 0, 0), 2f));
        boss.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.6f);
        for (Player p : near) {
            p.damage(7, boss);
            var push = p.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (push.lengthSquared() > 0.01) p.setVelocity(push.normalize().multiply(0.9).setY(0.6));
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        String kind = kind(dead);
        if (kind == null) return;
        var random = ThreadLocalRandom.current();
        if (BOSS.equals(kind)) {
            event.getDrops().clear();
            event.getDrops().add(items.fragment(random.nextInt(3, 7)));
            event.setDroppedExp(100);
            BossBar bar = bosses.remove(dead.getUniqueId());
            if (bar != null) Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
            dead.getWorld().playSound(dead.getLocation(), Sound.ENTITY_WITHER_DEATH, 1f, 0.8f);
        } else if (active && dead.getKiller() != null
                && random.nextDouble() < plugin.getConfig().getDouble("drops.fragmento", 0.08)) {
            event.getDrops().add(items.fragment(1));
        }
    }
}
