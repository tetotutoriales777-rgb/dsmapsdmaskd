package envificy.bloody;

import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/** Fragmento Sanguinario y Lágrima Sangrienta. Son papel disfrazado: no tienen ninguna función vanilla. */
final class Items implements Listener {
    private final NamespacedKey type, recipe;

    Items(BloodyPlugin plugin) {
        this.type = new NamespacedKey(plugin, "item");
        this.recipe = new NamespacedKey(plugin, "lagrima_sangrienta");
    }

    private ItemStack create(String id, String name, String model, int amount, String... lore) {
        ItemStack item = new ItemStack(Material.PAPER, amount);
        item.editMeta(meta -> {
            meta.itemName(Component.text(name, BloodMoon.BLOOD, TextDecoration.BOLD));
            meta.setItemModel(NamespacedKey.minecraft(model));
            meta.lore(Arrays.stream(lore).<Component>map(line -> Component.text(line, NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false)).toList());
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(type, PersistentDataType.STRING, id);
        });
        return item;
    }

    ItemStack fragment(int amount) {
        return create("fragmento", "Fragmento Sanguinario", "magma_cream", amount,
                "Cae de los enemigos de la Luna Sangrienta");
    }

    ItemStack tear(int amount) {
        return create("lagrima", "Lágrima Sangrienta", "magma_cube_spawn_egg", amount,
                "Mejora de armadura", "Yunque: armadura + lágrima (1 nivel)");
    }

    String id(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(type, PersistentDataType.STRING);
    }

    void registerRecipe() {
        ShapedRecipe shaped = new ShapedRecipe(recipe, tear(1));
        shaped.shape("FRF", "RGR", "FRF");
        shaped.setIngredient('F', new RecipeChoice.ExactChoice(fragment(1)));
        shaped.setIngredient('R', Material.REDSTONE_BLOCK);
        shaped.setIngredient('G', Material.GHAST_TEAR);
        Bukkit.addRecipe(shaped);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.discoverRecipes(List.of(recipe));
    }

    /** Impide gastar los items especiales como si fueran papel normal. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null) return;
        if (event.getRecipe() instanceof Keyed keyed && keyed.getKey().equals(recipe)) return;
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (id(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }
}
