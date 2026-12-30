package envificy.bloody;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Armadura de vampiro: mejora en yunque, robo de vida y velocidad nocturna. */
final class Vampire implements Listener {
    private final BloodyPlugin plugin;
    private final Items items;
    private final NamespacedKey vampire;

    Vampire(BloodyPlugin plugin, Items items) {
        this.plugin = plugin;
        this.items = items;
        this.vampire = new NamespacedKey(plugin, "vampiro");
    }

    private static String pieceName(ItemStack item) {
        String type = item.getType().name();
        if (type.endsWith("_HELMET")) return "Casco";
        if (type.endsWith("_CHESTPLATE")) return "Pechera";
        if (type.endsWith("_LEGGINGS")) return "Grebas";
        if (type.endsWith("_BOOTS")) return "Botas";
        return null;
    }

    private boolean isVampire(ItemStack item) {
        return item != null && !item.isEmpty() && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(vampire);
    }

    private int pieces(Player player) {
        int count = 0;
        for (ItemStack item : player.getInventory().getArmorContents()) {
            if (isVampire(item)) count++;
        }
        return count;
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack armor = event.getInventory().getItem(0);
        ItemStack tear = event.getInventory().getItem(1);
        if (!"lagrima".equals(items.id(tear))) {
            // Nada de usar los items especiales para otras cosas en el yunque
            if (items.id(tear) != null || items.id(armor) != null) event.setResult(null);
            return;
        }
        if (armor == null || armor.isEmpty() || pieceName(armor) == null || isVampire(armor) || tear.getAmount() != 1) {
            event.setResult(null);
            return;
        }
        ItemStack result = armor.clone();
        result.editMeta(meta -> {
            meta.getPersistentDataContainer().set(vampire, PersistentDataType.BOOLEAN, true);
            meta.itemName(Component.text(pieceName(armor) + " de Vampiro", BloodMoon.BLOOD, TextDecoration.BOLD));
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.text("☽ Roba vida a tus enemigos", BloodMoon.BLOOD).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("☽ Velocidad durante la noche", BloodMoon.BLOOD).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            if (meta instanceof LeatherArmorMeta leather) leather.setColor(Color.fromRGB(0x5A0000));
            if (meta instanceof ArmorMeta armorMeta && !armorMeta.hasTrim()) {
                armorMeta.setTrim(new ArmorTrim(TrimMaterial.REDSTONE, TrimPattern.SILENCE));
            }
        });
        event.setResult(result);
        event.getView().setRepairCost(1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        var damager = event.getDamager();
        Player player = null;
        if (damager instanceof Player p) player = p;
        else if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player p) player = p;
        if (player == null || player.isDead() || !(event.getEntity() instanceof LivingEntity victim)) return;
        if (victim instanceof ArmorStand || victim.equals(player)) return;
        int pieces = pieces(player);
        if (pieces == 0) return;

        double dealt = Math.min(event.getFinalDamage(), victim.getHealth());
        double heal = Math.min(dealt * pieces * plugin.getConfig().getDouble("vampiro.robo-por-pieza", 0.05),
                plugin.getConfig().getDouble("vampiro.curacion-maxima-por-golpe", 4.0));
        double max = player.getAttribute(Attribute.MAX_HEALTH).getValue();
        if (heal <= 0 || player.getHealth() >= max) return;
        player.setHealth(Math.min(max, player.getHealth() + heal));
        player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0,
                new Particle.DustOptions(Color.fromRGB(170, 0, 0), 1f));
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                World world = p.getWorld();
                if (world.getEnvironment() != World.Environment.NORMAL) continue;
                long time = Math.floorMod(world.getFullTime(), 24000L);
                int pieces = pieces(p);
                if (pieces == 0 || time < 13000 || time >= 23000) continue;
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, pieces == 4 ? 1 : 0, true, false, true));
            }
        }, 20L, 20L);
    }
}
