package envificy.bloody;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.Collection;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class BloodyPlugin extends JavaPlugin {
    private Items items;
    private Mobs mobs;
    private Sky sky;
    private BloodMoon moon;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        items = new Items(this);
        sky = new Sky(this);
        mobs = new Mobs(this, items);
        moon = new BloodMoon(this, sky, mobs);
        Vampire vampire = new Vampire(this, items);

        var pm = getServer().getPluginManager();
        pm.registerEvents(items, this);
        pm.registerEvents(sky, this);
        pm.registerEvents(mobs, this);
        pm.registerEvents(moon, this);
        pm.registerEvents(vampire, this);
        items.registerRecipe();
        registerCommand("bloody", "Bloody and Armors", List.of("lunasangrienta"), new Command());

        // Un tick después, cuando los mundos ya están listos
        getServer().getScheduler().runTask(this, () -> {
            sky.init();
            moon.start();
            mobs.start();
            vampire.start();
        });
    }

    @Override
    public void onDisable() {
        if (moon != null) moon.shutdown();
    }

    BloodMoon moon() {
        return moon;
    }

    private final class Command implements BasicCommand {
        private static final String USE = "Uso: /bloody <info|start|stop|jefe|dar <fragmento|lagrima> [jugador] [cantidad]>";

        @Override
        public void execute(CommandSourceStack source, String[] args) {
            CommandSender sender = source.getSender();
            String sub = args.length == 0 ? "info" : args[0].toLowerCase();
            if (sub.equals("info")) {
                sender.sendMessage(moon.info());
                return;
            }
            if (!sender.hasPermission("bloodyarmors.admin") && !sender.isOp()) {
                sender.sendMessage("No tienes permiso.");
                return;
            }
            switch (sub) {
                case "start" -> moon.force();
                case "stop" -> moon.cancel();
                case "jefe" -> {
                    if (!(sender instanceof Player p)) sender.sendMessage("Solo dentro del juego.");
                    else if (!moon.active() || !p.getWorld().equals(moon.world())) sender.sendMessage("Solo durante la Luna Sangrienta.");
                    else if (!mobs.spawnBossNear(p)) sender.sendMessage("No se pudo: límite de jefes o no hay espacio.");
                }
                case "dar" -> give(sender, args);
                default -> sender.sendMessage(USE);
            }
        }

        private void give(CommandSender sender, String[] args) {
            Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
            int amount = 1;
            if (args.length > 3) {
                try {
                    amount = Math.clamp(Integer.parseInt(args[3]), 1, 64);
                } catch (NumberFormatException e) {
                    sender.sendMessage(USE);
                    return;
                }
            }
            if (args.length < 2 || target == null) {
                sender.sendMessage(USE);
                return;
            }
            ItemStack item = switch (args[1].toLowerCase()) {
                case "fragmento" -> items.fragment(amount);
                case "lagrima" -> items.tear(amount);
                default -> null;
            };
            if (item == null) sender.sendMessage(USE);
            else target.getInventory().addItem(item).values().forEach(i -> target.getWorld().dropItem(target.getLocation(), i));
        }

        @Override
        public Collection<String> suggest(CommandSourceStack source, String[] args) {
            if (args.length <= 1) return List.of("info", "start", "stop", "jefe", "dar");
            if (args.length == 2 && args[0].equalsIgnoreCase("dar")) return List.of("fragmento", "lagrima");
            if (args.length == 3) return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            return List.of();
        }
    }
}
