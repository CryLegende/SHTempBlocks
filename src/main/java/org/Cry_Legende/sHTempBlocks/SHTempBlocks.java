package org.Cry_Legende.sHTempBlocks;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.block.Block;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Display;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.World;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class SHTempBlocks extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    /** Listes de config.yml remplies par le staff : les exemples du jar n'y sont jamais ajoutés. */
    private static final String[] CONFIG_CONTENT = {"Regions", "Blacklist"};

    // Réglages de config.yml : remplacés tous ensemble par /shtempblocks reload
    private volatile int delay;
    private volatile String hologramFormat;
    private volatile double hologramHeight;
    private volatile Color hologramBackground;
    private volatile boolean hologramShadow;
    private volatile boolean hologramSeeThrough;
    private volatile List<String> regions;
    private volatile Set<Material> blacklist;
    /** Nombre d'entrées de Blacklist, affiché au rechargement. */
    private volatile int blacklistEntries;
    private volatile YamlConfiguration messages;
    private List<TempBlockTask> activeTasks = new ArrayList<>();
    private File tempBlocksFile;
    private FileConfiguration tempBlocksConfig;

    @Override
    public void onEnable() {
        // config.yml et messages.yml, complétés par les options nouvelles du jar
        YamlConfiguration config;
        try {
            config = FichierConfig.charger(this, "config.yml", CONFIG_CONTENT);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe("config.yml illisible, réglages du jar utilisés : " + e.getMessage());
            config = jarFile("config.yml");
        }
        applyConfig(config);
        try {
            messages = FichierConfig.charger(this, "messages.yml");
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().severe("messages.yml illisible, textes du jar utilisés : " + e.getMessage());
            messages = jarFile("messages.yml");
        }

        // Initialisation du fichier YAML pour persister les blocs temporaires
        tempBlocksFile = new File(getDataFolder(), "temp_blocks.yml");
        tempBlocksConfig = YamlConfiguration.loadConfiguration(tempBlocksFile);
        cleanUpTempBlocks();

        // Enregistrement des listeners
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("shtempblocks") != null) {
            getCommand("shtempblocks").setExecutor(this);
            getCommand("shtempblocks").setTabCompleter(this);
        }
    }

    /** Lit les réglages de config.yml. Les blocs déjà posés gardent le délai qu'ils avaient à la pose. */
    private void applyConfig(FileConfiguration config) {
        delay = config.getInt("Delay"); // Durée avant suppression (en secondes)
        hologramFormat = config.getString("hologramFormat");
        hologramHeight = config.getDouble("hologramHeight");
        hologramBackground = parseColor(config.getString("hologramBackground"));
        hologramShadow = config.getBoolean("hologramShadow");
        hologramSeeThrough = config.getBoolean("hologramSeeThrough");
        regions = List.copyOf(config.getStringList("Regions")); // Format "monde:region"
        List<String> names = config.getStringList("Blacklist");
        Set<Material> blocked = EnumSet.noneOf(Material.class);
        for (String name : names) {
            Material material = NomsJeu.materiau(name, getLogger(), "config.yml, Blacklist");
            if (material != null) {
                blocked.add(material);
            }
        }
        blacklist = Collections.unmodifiableSet(blocked);
        blacklistEntries = names.size();
    }

    /** Couleur #AARRGGBB (ou #RRGGBB, opaque) ; illisible, le fond reste transparent avec un avertissement. */
    private Color parseColor(String text) {
        if (text != null) {
            String hex = text.strip();
            if (hex.startsWith("#")) {
                hex = hex.substring(1);
            }
            try {
                if (hex.length() == 8) {
                    return Color.fromARGB((int) Long.parseLong(hex, 16));
                }
                if (hex.length() == 6) {
                    return Color.fromRGB(Integer.parseInt(hex, 16));
                }
            } catch (NumberFormatException ignored) {
                // avertissement ci-dessous
            }
        }
        getLogger().warning("config.yml, hologramBackground : couleur « " + text
            + " » illisible (attendu #AARRGGBB), fond transparent.");
        return Color.fromARGB(0x00000000);
    }

    /** Contenu d'un fichier du jar, pour démarrer quand celui du serveur est illisible. */
    private YamlConfiguration jarFile(String name) {
        YamlConfiguration jar = new YamlConfiguration();
        try (InputStreamReader in = new InputStreamReader(getResource(name), StandardCharsets.UTF_8)) {
            jar.load(in);
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            getLogger().warning(name + " du jar illisible : " + e.getMessage());
        }
        return jar;
    }

    private void send(CommandSender to, String key, String... replacements) {
        String text = messages.getString(key);
        if (text == null) {
            text = "";
        }
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }
        to.sendMessage(ChatColor.translateAlternateColorCodes('&', text));
    }

    // /shtempblocks : sous-commandes, chacune avec sa permission (shtempblocks.admin les donne toutes)
    private static final List<String> SUBCOMMANDS = List.of("reload");

    private static boolean canUse(CommandSender sender, String subCommand) {
        return sender.hasPermission("shtempblocks.admin." + subCommand);
    }

    private List<String> allowed(CommandSender sender) {
        return SUBCOMMANDS.stream().filter(sub -> canUse(sender, sub)).toList();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<String> allowed = allowed(sender);
        if (allowed.isEmpty()) {
            send(sender, "no-permission");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reload(sender);
            return true;
        }
        send(sender, "usage", "subcommands", String.join("|", allowed));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return allowed(sender).stream().filter(sub -> sub.startsWith(typed)).toList();
    }

    /**
     * Relit config.yml et messages.yml, complétés par les options nouvelles du jar. Les deux fichiers sont lus avant
     * tout remplacement : s'ils ne sont pas lisibles, l'ancienne configuration reste en place. temp_blocks.yml
     * (blocs en cours) n'est pas touché.
     */
    private void reload(CommandSender sender) {
        YamlConfiguration newConfig;
        YamlConfiguration newMessages;
        String file = "config.yml";
        try {
            newConfig = FichierConfig.charger(this, file, CONFIG_CONTENT);
            file = "messages.yml";
            newMessages = FichierConfig.charger(this, file);
        } catch (IOException | InvalidConfigurationException e) {
            // L'erreur du lecteur YAML, sans le nom du fichier ajouté par FichierConfig
            Throwable source = e.getCause() instanceof InvalidConfigurationException ? e.getCause() : e;
            String error = String.valueOf(source.getMessage()).replaceAll("\\s+", " ").trim();
            getLogger().warning(file + " illisible, configuration inchangée : " + error);
            send(sender, "reload-error", "file", file, "error", error);
            return;
        }
        applyConfig(newConfig);
        messages = newMessages;
        send(sender, "reloaded", "regions", String.valueOf(regions.size()),
            "blocked", String.valueOf(blacklistEntries), "delay", String.valueOf(delay));
    }

    @Override
    public void onDisable() {
        for (TempBlockTask task : activeTasks) {
            task.block.setType(Material.AIR);
            if (task.hologram != null && !task.hologram.isDead()) {
                task.hologram.remove();
            }
            task.cancel();
        }
        activeTasks.clear();
    }

    // Annule le drop des items lorsque le bloc est cassé par le plugin
    @EventHandler
    public void onBlockDrop(BlockDropItemEvent event) {
        Block eventBlock = event.getBlock();
        for (TempBlockTask task : activeTasks) {
            if (task.block.getLocation().equals(eventBlock.getLocation())) {
                event.setCancelled(true);
                break;
            }
        }
    }

    // Intercepte le placement de bloc dans les zones autorisées
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        Location loc = block.getLocation();
        Player player = event.getPlayer();

        // On n'intervient que si le bloc est posé dans une zone autorisée
        if (!isInAllowedRegion(loc)) {
            return;
        }

        // Récupérer le type du bloc placé
        Material placedBlockType = event.getBlockPlaced().getType();

        // Annuler l'événement pour empêcher la consommation du bloc
        event.setCancelled(true);

        // Si le bloc est blacklisté, ne rien faire
        if (blacklist.contains(placedBlockType)) {
            return;
        }

        // Utiliser un léger délai pour placer le bloc après l'annulation
        new BukkitRunnable() {
            @Override
            public void run() {
                block.getWorld().getBlockAt(block.getLocation()).setType(placedBlockType);
            }
        }.runTaskLater(this, 1L); // Délai de 1 tick (50 ms)


        // Créer un hologramme (optionnel) pour afficher le timer au-dessus du bloc
        Location holoLoc = loc.clone().add(0.5, hologramHeight, 0.5);
        TextDisplay hologram = block.getWorld().spawn(holoLoc, TextDisplay.class);
        hologram.setBillboard(Display.Billboard.CENTER);
        hologram.setShadowed(hologramShadow);
        hologram.setSeeThrough(hologramSeeThrough);
        hologram.setBackgroundColor(hologramBackground);
        updateHologram(hologram, delay);

        // Sauvegarde des données du bloc dans le fichier YAML
        String key = loc.getWorld().getName() + "_" + loc.getBlockX() + "_" + loc.getBlockY() + "_" + loc.getBlockZ();
        tempBlocksConfig.set(key + ".world", loc.getWorld().getName());
        tempBlocksConfig.set(key + ".x", loc.getBlockX());
        tempBlocksConfig.set(key + ".y", loc.getBlockY());
        tempBlocksConfig.set(key + ".z", loc.getBlockZ());
        tempBlocksConfig.set(key + ".hologram", hologram.getUniqueId().toString());
        saveTempBlocksConfig();

        // Démarrage de la tâche qui supprimera le bloc après le délai
        TempBlockTask task = new TempBlockTask(block, hologram, delay);
        task.runTaskTimer(this, 0L, 20L); // Mise à jour chaque seconde
        activeTasks.add(task);
    }

    // Vérifie si une location se trouve dans une région autorisée (format "monde:region")
    private boolean isInAllowedRegion(Location loc) {
        for (String regionSpec : regions) {
            String[] parts = regionSpec.split(":");
            if (parts.length != 2) continue;
            String worldName = parts[0];
            String regionId = parts[1];
            if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) continue;

            World weWorld = BukkitAdapter.adapt(loc.getWorld());
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionManager regionManager = container.get(weWorld);
            if (regionManager == null) continue;

            BlockVector3 blockVector = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            ApplicableRegionSet regionSet = regionManager.getApplicableRegions(blockVector);
            for (ProtectedRegion region : regionSet) {
                if (region.getId().equalsIgnoreCase(regionId)) {
                    return true;
                }
            }
        }
        return false;
    }

    // Met à jour le texte de l'hologramme affichant le temps restant
    private void updateHologram(TextDisplay hologram, int timeLeft) {
        String text = hologramFormat.replace("%time%", String.valueOf(timeLeft));
        String coloredText = ChatColor.translateAlternateColorCodes('&', text);
        hologram.setText(coloredText);
    }

    // Nettoie les blocs et hologrammes persistants lors du démarrage
    private void cleanUpTempBlocks() {
        for (String key : tempBlocksConfig.getKeys(false)) {
            String worldName = tempBlocksConfig.getString(key + ".world");
            int x = tempBlocksConfig.getInt(key + ".x");
            int y = tempBlocksConfig.getInt(key + ".y");
            int z = tempBlocksConfig.getInt(key + ".z");
            String hologramUUID = tempBlocksConfig.getString(key + ".hologram");

            org.bukkit.World world = getServer().getWorld(worldName);
            if (world != null) {
                Block block = world.getBlockAt(x, y, z);
                block.setType(Material.AIR);
                if (hologramUUID != null) {
                    UUID uuid = UUID.fromString(hologramUUID);
                    world.getEntities().stream()
                        .filter(e -> e.getUniqueId().equals(uuid))
                        .findFirst()
                        .ifPresent(Entity::remove);
                }
            }
        }
        tempBlocksConfig = new YamlConfiguration();
        saveTempBlocksConfig();
    }

    // Sauvegarde le fichier YAML contenant les blocs temporaires
    private void saveTempBlocksConfig() {
        try {
            tempBlocksConfig.save(tempBlocksFile);
        } catch (IOException e) {
            getLogger().warning("Erreur lors de la sauvegarde de temp_blocks.yml");
        }
    }

    // Tâche interne qui gère le compte à rebours et la suppression du bloc
    private class TempBlockTask extends BukkitRunnable {
        private Block block;
        private TextDisplay hologram;
        private int timeLeft;

        public TempBlockTask(Block block, TextDisplay hologram, int initialTime) {
            this.block = block;
            this.hologram = hologram;
            this.timeLeft = initialTime;
        }

        @Override
        public void run() {
            timeLeft--;
            if (timeLeft <= 0) {
                // Supprime le bloc avec animation de casse sans faire drop
                block.setType(Material.AIR);
                if (hologram != null && !hologram.isDead()) {
                    hologram.remove();
                }
                String key = block.getWorld().getName() + "_" + block.getX() + "_" + block.getY() + "_" + block.getZ();
                tempBlocksConfig.set(key, null);
                saveTempBlocksConfig();
                activeTasks.remove(this);
                cancel();
            } else {
                updateHologram(hologram, timeLeft);
            }
        }
    }
}
