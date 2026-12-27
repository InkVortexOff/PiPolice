package pi6.f1xal.pipolice;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PiPolicePlugin extends JavaPlugin implements Listener, TabCompleter {

    
    
    

    private final Map<UUID, UUID> arrestedToOfficer = new HashMap<>();
    private final Map<UUID, UUID> officerToArrested = new HashMap<>();
    private final Set<UUID> stationaryArrested = new HashSet<>();

    
    
    

    private double arrestRadius;
    private double checkIntervalSeconds;
    private Map<String, String> messages;

    private boolean soundsEnabled;
    private Sound soundOnArrest;
    private Sound soundOnRelease;

    private boolean particlesEnabled;
    private Particle particleType;
    private int particleAmount;

    private boolean canBreak;
    private boolean canPlace;
    private boolean canInteract;
    private boolean canAttack;
    private boolean canDrop;
    private boolean canPickup;
    private boolean canTeleport;

    private boolean arrestedInvulnerable;
    private final Set<String> arrestedInvulnerableIgnoredCauses = new HashSet<>();

    private boolean loggingEnabled;

    private boolean handcuffsEnabled;
    private Material handcuffMaterial;
    private String handcuffName;
    private List<String> handcuffLore;

    private boolean keyEnabled;
    private Material keyMaterial;
    private String keyName;
    private List<String> keyLore;

    private boolean titlesEnabled;
    private int titleFadeIn;
    private int titleStay;
    private int titleFadeOut;
    private String arrestTitle;
    private String arrestSubtitle;
    private String releaseTitle;
    private String releaseSubtitle;

    private boolean blindnessEnabled;
    private int blindnessDurationSeconds;

    
    
    

    private boolean nmsEnabled;

    private final Map<UUID, Long> pinnedUntil = new HashMap<>();
    private final Map<UUID, Long> gasUntil = new HashMap<>();
    private final Map<UUID, Long> stunUntil = new HashMap<>();
    private final Map<UUID, Long> cinematicUntil = new HashMap<>();

    
    
    

    private NamespacedKey handcuffKey;
    private NamespacedKey keyKey;
    private NamespacedKey radarKey;
    private NamespacedKey batonKey;
    private NamespacedKey gasKey;

    
    
    

    private BukkitRunnable followTask;
    private BukkitRunnable particleTask;
    private ChestLockManager chestLockManager;

    
    
    

    @Override
    public void onEnable() {
        saveDefaultConfig();

        handcuffKey = new NamespacedKey(this, "handcuffs");
        keyKey = new NamespacedKey(this, "key");
        radarKey = new NamespacedKey(this, "radar");
        batonKey = new NamespacedKey(this, "baton");
        gasKey = new NamespacedKey(this, "gas");

        loadConfig();

        try {
            NMSCode.init(this);
        } catch (Throwable t) {
            getLogger().severe("Не удалось инициализировать NMSCode: " + t.getMessage());
            nmsEnabled = false;
        }

        loadArrests();

        getServer().getPluginManager().registerEvents(this, this);

        getCommand("arest").setExecutor(this);
        getCommand("unarest").setExecutor(this);
        getCommand("pipolice").setExecutor(this);

        getCommand("arest").setTabCompleter(this);
        getCommand("unarest").setTabCompleter(this);
        getCommand("pipolice").setTabCompleter(this);

        startTasks();

        chestLockManager = new ChestLockManager(this);
        chestLockManager.init();

        pi6.f1xal.lib.Startup.printManaged(this, "PiPolice", new String[]{});
    }

    @Override
    public void onDisable() {
        if (followTask != null) {
            followTask.cancel();
        }

        if (particleTask != null) {
            particleTask.cancel();
        }

        if (nmsEnabled) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (isArrested(player)) {
                    clearArrestEffects(player);
                }

                NMSCode.uninjectInteractBlocker(player);
                NMSCode.setInteractBlocked(player.getUniqueId(), false);
                NMSCode.resetCompass(player);
            }
        }

        if (chestLockManager != null) {
            chestLockManager.unregister();
            chestLockManager.save();
        }

        saveArrests();

        arrestedToOfficer.clear();
        officerToArrested.clear();
        stationaryArrested.clear();

        pinnedUntil.clear();
        gasUntil.clear();
        stunUntil.clear();
        cinematicUntil.clear();

        pi6.f1xal.lib.Startup.printDisable("PiPolice");
    }

    
    
    

    private void loadConfig() {
        FileConfiguration config = getConfig();

        arrestRadius = config.getDouble("arest-radius", 3.0);
        checkIntervalSeconds = config.getDouble("check-interval-seconds", 0.5);

        messages = new HashMap<>();

        if (config.getConfigurationSection("messages") != null) {
            for (String key : config.getConfigurationSection("messages").getKeys(false)) {
                messages.put(
                        key,
                        ChatColor.translateAlternateColorCodes(
                                '&',
                                config.getString("messages." + key, "")
                        )
                );
            }
        }

        soundsEnabled = config.getBoolean("sounds.enabled", true);
        soundOnArrest = getSound(config.getString("sounds.on-arrest", "BLOCK_CHAIN_PLACE"));
        soundOnRelease = getSound(config.getString("sounds.on-release", "BLOCK_CHAIN_BREAK"));

        particlesEnabled = config.getBoolean("particles.enabled", true);
        particleType = getParticle(config.getString("particles.type", "FLAME"));
        particleAmount = config.getInt("particles.amount", 10);

        canBreak = config.getBoolean("restrictions.can-break", false);
        canPlace = config.getBoolean("restrictions.can-place", false);
        canInteract = config.getBoolean("restrictions.can-interact", false);
        canAttack = config.getBoolean("restrictions.can-attack", false);
        canDrop = config.getBoolean("restrictions.can-drop", false);
        canPickup = config.getBoolean("restrictions.can-pickup", false);
        canTeleport = config.getBoolean("restrictions.can-teleport", false);

        arrestedInvulnerable = config.getBoolean("restrictions.arrested-invulnerable", true);
        arrestedInvulnerableIgnoredCauses.clear();

        for (String cause : config.getStringList("restrictions.arrested-invulnerable-ignored-causes")) {
            if (cause != null && !cause.trim().isEmpty()) {
                arrestedInvulnerableIgnoredCauses.add(cause.trim().toUpperCase(Locale.ROOT));
            }
        }

        loggingEnabled = config.getBoolean("logging.enabled", true);

        handcuffsEnabled = config.getBoolean("handcuffs.enabled", true);
        handcuffMaterial = Material.valueOf(config.getString("handcuffs.material", "IRON_INGOT"));
        handcuffName = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("handcuffs.name", "&6Наручники")
        );

        handcuffLore = new ArrayList<>();
        for (String line : config.getStringList("handcuffs.lore")) {
            handcuffLore.add(ChatColor.translateAlternateColorCodes('&', line));
        }

        keyEnabled = config.getBoolean("key.enabled", true);
        keyMaterial = Material.valueOf(config.getString("key.material", "TRIPWIRE_HOOK"));
        keyName = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("key.name", "&bКлюч от наручников")
        );

        keyLore = new ArrayList<>();
        for (String line : config.getStringList("key.lore")) {
            keyLore.add(ChatColor.translateAlternateColorCodes('&', line));
        }

        titlesEnabled = config.getBoolean("titles.enabled", true);
        titleFadeIn = config.getInt("titles.fade-in", 10);
        titleStay = config.getInt("titles.stay", 60);
        titleFadeOut = config.getInt("titles.fade-out", 10);

        arrestTitle = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("titles.arrest-title", "&4&lВы Арестованы")
        );

        arrestSubtitle = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("titles.arrest-subtitle", "")
        );

        releaseTitle = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("titles.release-title", "&a&lВы Освобождены")
        );

        releaseSubtitle = ChatColor.translateAlternateColorCodes(
                '&',
                config.getString("titles.release-subtitle", "")
        );

        blindnessEnabled = config.getBoolean("blindness.enabled", true);
        blindnessDurationSeconds = config.getInt("blindness.duration-seconds", 3);

        nmsEnabled = config.getBoolean("nms-features.enabled", true);
    }

    
    
    

    private void startTasks() {
        followTask = new BukkitRunnable() {
            @Override
            public void run() {
                followOfficer();

                if (nmsEnabled) {
                    updateNmsEffects();
                }
            }
        };

        followTask.runTaskTimer(this, 0L, 1L);

        long particleInterval = Math.max(1L, (long) (checkIntervalSeconds * 20L));

        particleTask = new BukkitRunnable() {
            @Override
            public void run() {
                spawnParticlesForArrested();
            }
        };

        particleTask.runTaskTimer(this, 0L, particleInterval);
    }

    private void updateNmsEffects() {
        long now = System.currentTimeMillis();

        for (UUID arrestedUUID : arrestedToOfficer.keySet().toArray(new UUID[0])) {
            UUID officerUUID = arrestedToOfficer.get(arrestedUUID);

            Player arrested = Bukkit.getPlayer(arrestedUUID);
            Player officer = Bukkit.getPlayer(officerUUID);

            if (arrested != null) {
                Long gas = gasUntil.get(arrestedUUID);
                if (gas != null) {
                    if (gas > now) {
                        NMSCode.sendTearGas(arrested, 90);
                    } else {
                        gasUntil.remove(arrestedUUID);
                    }
                }

                Long stun = stunUntil.get(arrestedUUID);
                if (stun != null) {
                    if (stun > now) {
                        NMSCode.shake(arrested, 0.045);
                    } else {
                        stunUntil.remove(arrestedUUID);
                    }
                }

                Long pinned = pinnedUntil.get(arrestedUUID);
                if (pinned != null && pinned <= now) {
                    pinnedUntil.remove(arrestedUUID);
                    NMSCode.setPinned(arrested, false);
                }

                Long cinematic = cinematicUntil.get(arrestedUUID);
                if (cinematic != null && cinematic <= now) {
                    cinematicUntil.remove(arrestedUUID);
                    NMSCode.stopCinematic(arrested);
                }
            }

            if (officer != null && arrested != null) {
                if (hasRadarInHand(officer)) {
                    NMSCode.updateCompass(officer, arrested.getLocation());
                } else {
                    NMSCode.resetCompass(officer);
                }
            }
        }
    }

    
    
    

    private Sound getSound(String name) {
        try {
            return Sound.valueOf(name);
        } catch (IllegalArgumentException e) {
            getLogger().warning("Неверное название звука '" + name + "', использую BLOCK_CHAIN_PLACE");
            return Sound.BLOCK_CHAIN_PLACE;
        }
    }

    private Particle getParticle(String name) {
        try {
            return Particle.valueOf(name);
        } catch (IllegalArgumentException e) {
            getLogger().warning("Неверное название частицы '" + name + "', использую FLAME");
            return Particle.FLAME;
        }
    }

    private boolean isArrested(Player player) {
        return arrestedToOfficer.containsKey(player.getUniqueId());
    }

    private String getMessage(String key) {
        return messages.getOrDefault(key, "&cСообщение не найдено: " + key);
    }

    private void playSound(Player player, Sound sound) {
        if (soundsEnabled) {
            player.getWorld().playSound(player.getLocation(), sound, 1.0f, 1.0f);
        }
    }

    private void sendTitle(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        player.sendTitle(title, subtitle, fadeIn, stay, fadeOut);
    }

    private void logToFile(String message) {
        if (!loggingEnabled) return;

        File logsDir = new File(getDataFolder(), "logs");
        if (!logsDir.exists()) {
            logsDir.mkdirs();
        }

        String dateStr = new SimpleDateFormat("yy-MM-dd").format(new Date());
        File logFile = new File(logsDir, "log-" + dateStr + ".txt");

        try {
            if (!logFile.exists()) {
                logFile.createNewFile();
            }

            FileWriter fw = new FileWriter(logFile, true);
            PrintWriter pw = new PrintWriter(fw);

            String timeStr = new SimpleDateFormat("HH-mm-ss").format(new Date());
            pw.println("[" + timeStr + "] " + message);

            pw.close();
        } catch (IOException e) {
            getLogger().warning("Не удалось записать лог: " + e.getMessage());
        }
    }

    
    
    

    private void saveArrests() {
        File arrestsFile = new File(getDataFolder(), "arrests.yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(arrestsFile);

        List<Map<String, String>> list = new ArrayList<>();

        for (Map.Entry<UUID, UUID> entry : arrestedToOfficer.entrySet()) {
            Map<String, String> pair = new HashMap<>();
            pair.put("arrested", entry.getKey().toString());
            pair.put("officer", entry.getValue().toString());
            pair.put("stationary", String.valueOf(stationaryArrested.contains(entry.getKey())));
            list.add(pair);
        }

        config.set("arrests", list);

        try {
            config.save(arrestsFile);
        } catch (IOException e) {
            getLogger().severe("Не удалось сохранить arrests.yml: " + e.getMessage());
        }
    }

    private void loadArrests() {
        File arrestsFile = new File(getDataFolder(), "arrests.yml");
        if (!arrestsFile.exists()) return;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(arrestsFile);
        List<?> list = config.getList("arrests");
        if (list == null) return;

        for (Object obj : list) {
            if (obj instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) obj;

                String arrestedStr = (String) map.get("arrested");
                String officerStr = (String) map.get("officer");

                if (arrestedStr != null && officerStr != null) {
                    try {
                        UUID arrestedUUID = UUID.fromString(arrestedStr);
                        UUID officerUUID = UUID.fromString(officerStr);

                        arrestedToOfficer.put(arrestedUUID, officerUUID);
                        officerToArrested.put(officerUUID, arrestedUUID);

                        Object stationaryObj = map.get("stationary");

                        boolean stationary = stationaryObj instanceof Boolean
                                ? (Boolean) stationaryObj
                                : Boolean.parseBoolean(String.valueOf(stationaryObj));

                        if (stationary) {
                            stationaryArrested.add(arrestedUUID);
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }

        getLogger().info("Загружено арестов: " + arrestedToOfficer.size());
    }

    private void removeArrestData(UUID officerUUID, UUID targetUUID) {
        arrestedToOfficer.remove(targetUUID);
        officerToArrested.remove(officerUUID);
        stationaryArrested.remove(targetUUID);
        saveArrests();
    }

    
    
    

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(getMessage("player-only"));
            return true;
        }

        Player player = (Player) sender;

        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "arest":
                return handleArest(player, args);
            case "unarest":
                return handleUnarest(player, args);
            case "pipolice":
                return handlePipolice(player, args);
            default:
                return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player)) return Collections.emptyList();

        Player player = (Player) sender;

        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "arest":
                if (args.length == 1 && player.hasPermission("pipolice.arest")) {
                    return filterSuggestions(onlinePlayerNames(player), args[0]);
                }
                return Collections.emptyList();

            case "unarest":
                if (args.length == 1
                        && (player.hasPermission("pipolice.unarest")
                        || player.hasPermission("pipolice.unarest.others"))) {
                    return filterSuggestions(onlinePlayerNames(player), args[0]);
                }
                return Collections.emptyList();

            case "pipolice":
                if (args.length == 1) {
                    List<String> subcommands = new ArrayList<>();

                    if (player.hasPermission("pipolice.getitems")) subcommands.add("get");
                    if (player.hasPermission("pipolice.reload")) subcommands.add("reload");

                    return filterSuggestions(subcommands, args[0]);
                }
                return Collections.emptyList();

            default:
                return Collections.emptyList();
        }
    }

    private List<String> onlinePlayerNames(Player exclude) {
        List<String> names = new ArrayList<>();

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (exclude != null && online.getUniqueId().equals(exclude.getUniqueId())) continue;
            names.add(online.getName());
        }

        return names;
    }

    private List<String> filterSuggestions(List<String> options, String prefix) {
        String lowerPrefix = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();

        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                result.add(option);
            }
        }

        Collections.sort(result);
        return result;
    }

    private boolean handleArest(Player officer, String[] args) {
        if (!officer.hasPermission("pipolice.arest")) {
            officer.sendMessage(getMessage("no-permission"));
            return true;
        }

        if (args.length != 1) {
            officer.sendMessage("Использование: /arest <ник>");
            return true;
        }

        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            officer.sendMessage(getMessage("player-not-found"));
            return true;
        }

        if (target.equals(officer)) {
            officer.sendMessage(getMessage("cannot-arrest-self"));
            return true;
        }

        if (officerToArrested.containsKey(officer.getUniqueId())) {
            officer.sendMessage(getMessage("already-arresting"));
            return true;
        }

        if (arrestedToOfficer.containsKey(target.getUniqueId())) {
            officer.sendMessage(getMessage("target-already-arrested"));
            return true;
        }

        if (target.hasPermission("pipolice.bypass")) {
            officer.sendMessage(getMessage("cannot-arrest-bypass"));
            return true;
        }

        if (!officer.hasPermission("pipolice.arest.ignore-distance")) {
            double distance = officer.getLocation().distance(target.getLocation());

            if (distance > arrestRadius) {
                officer.sendMessage(getMessage("too-far").replace("{radius}", String.valueOf(arrestRadius)));
                return true;
            }
        }

        arrestPlayer(officer, target);
        return true;
    }

    private boolean handleUnarest(Player officer, String[] args) {
        if (!officer.hasPermission("pipolice.unarest") && !officer.hasPermission("pipolice.unarest.others")) {
            officer.sendMessage(getMessage("no-permission"));
            return true;
        }

        if (args.length > 1) {
            officer.sendMessage("Использование: /unarest [ник]");
            return true;
        }

        if (args.length == 0) {
            if (!officer.hasPermission("pipolice.unarest")) {
                officer.sendMessage(getMessage("no-permission"));
                return true;
            }

            if (!officerToArrested.containsKey(officer.getUniqueId())) {
                officer.sendMessage(getMessage("not-arrested-by-you"));
                return true;
            }

            UUID targetUUID = officerToArrested.get(officer.getUniqueId());
            Player target = Bukkit.getPlayer(targetUUID);

            if (target != null) {
                releasePlayer(officer, target);
            } else {
                removeArrestData(officer.getUniqueId(), targetUUID);
                officer.sendMessage(ChatColor.GREEN + "Вы сняли арест.");
                logToFile("Освобождение: " + officer.getName() + " снял арест (офлайн-цель).");
            }

            return true;
        }

        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            officer.sendMessage(getMessage("player-not-found"));
            return true;
        }

        UUID officerUUID = officer.getUniqueId();
        UUID targetUUID = target.getUniqueId();

        if (officer.hasPermission("pipolice.unarest.others")) {
            if (arrestedToOfficer.containsKey(targetUUID)) {
                releasePlayer(officer, target);
            } else {
                officer.sendMessage(getMessage("not-arrested-by-you"));
            }

            return true;
        }

        if (!officerToArrested.containsKey(officerUUID) || !officerToArrested.get(officerUUID).equals(targetUUID)) {
            officer.sendMessage(getMessage("not-arrested-by-you"));
            return true;
        }

        releasePlayer(officer, target);
        return true;
    }

    private boolean handlePipolice(Player player, String[] args) {
        if (args.length == 0) {
            player.sendMessage("Использование: /pipolice get | /pipolice reload");
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "get": {
                if (!player.hasPermission("pipolice.getitems")) {
                    player.sendMessage(getMessage("no-permission"));
                    return true;
                }

                boolean givenAny = false;

                if (handcuffsEnabled && !hasItem(player, handcuffKey)) {
                    player.getInventory().addItem(createHandcuffs());
                    givenAny = true;
                }

                if (keyEnabled && !hasItem(player, keyKey)) {
                    player.getInventory().addItem(createKey());
                    givenAny = true;
                }

                if (nmsEnabled) {
                    if (!hasItem(player, radarKey)) {
                        player.getInventory().addItem(createRadar());
                        givenAny = true;
                    }

                    if (!hasItem(player, batonKey)) {
                        player.getInventory().addItem(createBaton());
                        givenAny = true;
                    }

                    if (!hasItem(player, gasKey)) {
                        player.getInventory().addItem(createGas());
                        givenAny = true;
                    }
                }

                if (chestLockManager != null) {
                    boolean needChestLock = !hasChestLockItem(player);
                    boolean needChestLockpick = !hasChestLockpick(player);

                    if (needChestLock) {
                        player.getInventory().addItem(chestLockManager.createLockItem());
                        givenAny = true;
                    }

                    if (needChestLockpick) {
                        player.getInventory().addItem(chestLockManager.createChestLockpick());
                        givenAny = true;
                    }
                }

                if (givenAny) {
                    player.sendMessage(ChatColor.GREEN + "Вы получили недостающие предметы.");
                } else {
                    player.sendMessage(ChatColor.RED + "У вас уже есть все предметы.");
                }

                return true;
            }

            case "reload": {
                if (!player.hasPermission("pipolice.reload")) {
                    player.sendMessage(getMessage("no-permission"));
                    return true;
                }

                reloadConfig();
                loadConfig();

                if (followTask != null) {
                    followTask.cancel();
                }

                if (particleTask != null) {
                    particleTask.cancel();
                }

                startTasks();

                if (chestLockManager != null) {
                    chestLockManager.save();
                    chestLockManager.unregister();
                }

                chestLockManager = new ChestLockManager(this);
                chestLockManager.init();

                player.sendMessage(ChatColor.GREEN + "Конфигурация PiPolice перезагружена.");
                logToFile("Конфигурация перезагружена игроком " + player.getName());

                return true;
            }

            default:
                player.sendMessage("Использование: /pipolice get | /pipolice reload");
                return true;
        }
    }

    
    
    

    private void arrestPlayer(Player officer, Player target) {
        arrestedToOfficer.put(target.getUniqueId(), officer.getUniqueId());
        officerToArrested.put(officer.getUniqueId(), target.getUniqueId());
        stationaryArrested.remove(target.getUniqueId());

        saveArrests();

        officer.sendMessage(getMessage("arrested-officer").replace("{target}", target.getName()));

        target.sendMessage(getMessage("arrested-target")
                .replace("{officer}", officer.getName())
                .replace("{radius}", String.valueOf(arrestRadius)));

        if (titlesEnabled) {
            sendTitle(target, arrestTitle, arrestSubtitle, titleFadeIn, titleStay, titleFadeOut);
        }

        if (blindnessEnabled) {
            target.addPotionEffect(new PotionEffect(
                    PotionEffectType.BLINDNESS,
                    blindnessDurationSeconds * 20,
                    0,
                    false,
                    false,
                    false
            ));
        }

        if (nmsEnabled) {
            NMSCode.injectInteractBlocker(target);
            NMSCode.setInteractBlocked(target.getUniqueId(), true);

            NMSCode.confiscateInventory(target);
        }

        
        
        HandcuffVisual.equip(this, target);

        playSound(officer, soundOnArrest);

        logToFile("Арест: " + officer.getName() + " арестовал " + target.getName());
    }

    private void releasePlayer(Player officer, Player target) {
        removeArrestData(officer.getUniqueId(), target.getUniqueId());

        officer.sendMessage(getMessage("released-officer").replace("{target}", target.getName()));
        target.sendMessage(getMessage("released-target").replace("{officer}", officer.getName()));

        if (titlesEnabled) {
            sendTitle(target, releaseTitle, releaseSubtitle, titleFadeIn, titleStay, titleFadeOut);
        }

        clearArrestEffects(target);

        if (nmsEnabled) {
            NMSCode.uninjectInteractBlocker(target);
            NMSCode.setInteractBlocked(target.getUniqueId(), false);
            NMSCode.resetCompass(officer);
        }

        HandcuffVisual.remove(target);

        playSound(officer, soundOnRelease);

        logToFile("Освобождение: " + officer.getName() + " освободил " + target.getName());
    }

    private void clearArrestEffects(Player target) {
        HandcuffVisual.remove(target);

        if (!nmsEnabled) return;

        NMSCode.setPinned(target, false);
        NMSCode.setPumpkinOverlay(target, false);

        NMSCode.restoreInventory(target);
        NMSCode.stopCinematic(target);

        pinnedUntil.remove(target.getUniqueId());
        gasUntil.remove(target.getUniqueId());
        stunUntil.remove(target.getUniqueId());
        cinematicUntil.remove(target.getUniqueId());
    }

    
    
    

    private ItemStack createHandcuffs() {
        ItemStack item = new ItemStack(handcuffMaterial);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(handcuffName);
            meta.setLore(handcuffLore);
            meta.getPersistentDataContainer().set(handcuffKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        return item;
    }

    private ItemStack createKey() {
        ItemStack item = new ItemStack(keyMaterial);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(keyName);
            meta.setLore(keyLore);
            meta.getPersistentDataContainer().set(keyKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        return item;
    }

    private ItemStack createRadar() {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&cПолицейский радар"));

            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + "ПКМ по игроку - обновить компас");
            lore.add(ChatColor.GRAY + "на арестованном преступнике.");
            meta.setLore(lore);

            meta.getPersistentDataContainer().set(radarKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        return item;
    }

    private ItemStack createBaton() {
        ItemStack item = new ItemStack(Material.STICK);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&eПолицейская дубинка"));

            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + "ПКМ по арестованному:");
            lore.add(ChatColor.GRAY + "- повалить на землю");
            lore.add(ChatColor.GRAY + "- кратковременный шок");
            meta.setLore(lore);

            meta.getPersistentDataContainer().set(batonKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        return item;
    }

    private ItemStack createGas() {
        ItemStack item = new ItemStack(Material.GUNPOWDER);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&bСлезоточивый газ"));

            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + "ПКМ по арестованному:");
            lore.add(ChatColor.GRAY + "персональное облако газа.");
            meta.setLore(lore);

            meta.getPersistentDataContainer().set(gasKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        return item;
    }

    private boolean isHandcuffs(ItemStack item) {
        return hasPdc(item, handcuffKey);
    }

    private boolean isKey(ItemStack item) {
        return hasPdc(item, keyKey);
    }

    private boolean isRadar(ItemStack item) {
        return hasPdc(item, radarKey);
    }

    private boolean isBaton(ItemStack item) {
        return hasPdc(item, batonKey);
    }

    private boolean isGas(ItemStack item) {
        return hasPdc(item, gasKey);
    }

    private boolean hasPdc(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        return meta.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private boolean hasItem(Player player, NamespacedKey key) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.hasItemMeta() && hasPdc(item, key)) {
                return true;
            }
        }

        for (ItemStack item : player.getInventory().getExtraContents()) {
            if (item != null && item.hasItemMeta() && hasPdc(item, key)) {
                return true;
            }
        }

        return false;
    }

    private boolean hasRadarInHand(Player player) {
        return isRadar(player.getInventory().getItemInMainHand())
                || isRadar(player.getInventory().getItemInOffHand());
    }

    private boolean hasChestLockItem(Player player) {
        if (chestLockManager == null) return false;

        for (ItemStack item : player.getInventory().getContents()) {
            if (chestLockManager.isLockItem(item)) return true;
        }

        for (ItemStack item : player.getInventory().getExtraContents()) {
            if (chestLockManager.isLockItem(item)) return true;
        }

        return false;
    }

    private boolean hasChestLockpick(Player player) {
        if (chestLockManager == null) return false;

        for (ItemStack item : player.getInventory().getContents()) {
            if (chestLockManager.isChestLockpick(item)) return true;
        }

        for (ItemStack item : player.getInventory().getExtraContents()) {
            if (chestLockManager.isChestLockpick(item)) return true;
        }

        return false;
    }

    
    
    

    @EventHandler(priority = EventPriority.LOW)
    public void onPoliceGearInteract(PlayerInteractEntityEvent event) {
        if (!nmsEnabled) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Player)) return;

        Player officer = event.getPlayer();
        Player target = (Player) event.getRightClicked();

        ItemStack item = officer.getInventory().getItemInMainHand();

        if (isHandcuffs(item) || isKey(item)) return;

        long now = System.currentTimeMillis();

        if (isBaton(item) && officer.hasPermission("pipolice.baton")) {
            if (!isArrested(target)) {
                officer.sendMessage(ChatColor.RED + "Дубинку можно применять только к арестованному.");
                event.setCancelled(true);
                return;
            }

            UUID targetUUID = target.getUniqueId();

            if (pinnedUntil.containsKey(targetUUID) && pinnedUntil.get(targetUUID) > now) {
                pinnedUntil.remove(targetUUID);
                NMSCode.setPinned(target, false);

                officer.sendMessage(ChatColor.GREEN + "Игрок поднят с земли.");
                target.sendMessage(ChatColor.YELLOW + "Вас подняли с земли.");
            } else {
                pinnedUntil.put(targetUUID, now + 5000L);
                stunUntil.put(targetUUID, now + 700L);
                cinematicUntil.put(targetUUID, now + 1000L);

                NMSCode.setPinned(target, true);
                NMSCode.startCinematic(target);

                officer.sendMessage(ChatColor.GREEN + "Вы повалили игрока на землю.");
                target.sendMessage(ChatColor.RED + "Вас повалили на землю!");
            }

            event.setCancelled(true);
            return;
        }

        if (isGas(item) && officer.hasPermission("pipolice.gas")) {
            if (!isArrested(target)) {
                officer.sendMessage(ChatColor.RED + "Газ можно применять только к арестованному.");
                event.setCancelled(true);
                return;
            }

            gasUntil.put(target.getUniqueId(), now + 5000L);
            NMSCode.sendTearGas(target, 160);

            officer.sendMessage(ChatColor.GREEN + "Вы применили слезоточивый газ.");
            target.sendMessage(ChatColor.RED + "Вам распылили в лицо слезоточивый газ!");

            event.setCancelled(true);
            return;
        }

        if (isRadar(item) && officer.hasPermission("pipolice.radar")) {
            if (!officerToArrested.containsKey(officer.getUniqueId())) {
                officer.sendMessage(ChatColor.RED + "У вас нет активного ареста для отслеживания.");
                event.setCancelled(true);
                return;
            }

            UUID arrestedUUID = officerToArrested.get(officer.getUniqueId());
            Player arrested = Bukkit.getPlayer(arrestedUUID);

            if (arrested != null) {
                NMSCode.updateCompass(officer, arrested.getLocation());
                officer.sendMessage(ChatColor.GREEN + "Радар обновлен: компас указывает на " + arrested.getName() + ".");
            } else {
                officer.sendMessage(ChatColor.RED + "Арестованный игрок не в сети.");
            }

            event.setCancelled(true);
        }
    }

    
    
    

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player officer = event.getPlayer();

        if (!(event.getRightClicked() instanceof Player)) return;

        Player target = (Player) event.getRightClicked();

        ItemStack item = officer.getInventory().getItemInMainHand();

        if (isBaton(item) || isGas(item) || isRadar(item)) {
            return;
        }

        if (target.hasPermission("pipolice.arest") && !isHandcuffs(item) && !isKey(item)) {
            event.setCancelled(true);
            return;
        }

        if (isHandcuffs(item)) {
            if (arrestedToOfficer.containsKey(target.getUniqueId())) {
                boolean canControl = officer.hasPermission("pipolice.unarest.others") ||
                        (officer.hasPermission("pipolice.unarest") &&
                                officerToArrested.containsKey(officer.getUniqueId()) &&
                                officerToArrested.get(officer.getUniqueId()).equals(target.getUniqueId()));

                if (!canControl) {
                    officer.sendMessage(getMessage("not-arrested-by-you"));
                    return;
                }

                if (stationaryArrested.contains(target.getUniqueId())) {
                    stationaryArrested.remove(target.getUniqueId());
                    saveArrests();

                    target.sendMessage(ChatColor.YELLOW + "Вы снова следуете за полицейским.");
                    officer.sendMessage(ChatColor.GREEN + "Игрок снова следует за вами.");
                } else {
                    stationaryArrested.add(target.getUniqueId());
                    saveArrests();

                    target.setVelocity(new Vector(0, 0, 0));

                    target.sendMessage(ChatColor.RED + "Вы остановлены и не можете двигаться.");
                    officer.sendMessage(ChatColor.GREEN + "Игрок остановлен.");
                }

                event.setCancelled(true);
            } else {
                if (target.hasPermission("pipolice.bypass")) {
                    officer.sendMessage(getMessage("cannot-arrest-bypass"));
                    event.setCancelled(true);
                    return;
                }

                if (!officer.hasPermission("pipolice.arest")) {
                    officer.sendMessage(getMessage("no-permission"));
                    return;
                }

                if (officerToArrested.containsKey(officer.getUniqueId())) {
                    officer.sendMessage(getMessage("already-arresting"));
                    return;
                }

                if (!officer.hasPermission("pipolice.arest.ignore-distance")) {
                    double distance = officer.getLocation().distance(target.getLocation());

                    if (distance > arrestRadius) {
                        officer.sendMessage(getMessage("too-far").replace("{radius}", String.valueOf(arrestRadius)));
                        return;
                    }
                }

                arrestPlayer(officer, target);
                event.setCancelled(true);
            }
        } else if (isKey(item)) {
            if (!officer.hasPermission("pipolice.unarest") && !officer.hasPermission("pipolice.unarest.others")) {
                officer.sendMessage(getMessage("no-permission"));
                return;
            }

            if (arrestedToOfficer.containsKey(target.getUniqueId())) {
                boolean canRelease = officer.hasPermission("pipolice.unarest.others") ||
                        (officer.hasPermission("pipolice.unarest") &&
                                officerToArrested.containsKey(officer.getUniqueId()) &&
                                officerToArrested.get(officer.getUniqueId()).equals(target.getUniqueId()));

                if (canRelease) {
                    releasePlayer(officer, target);
                    event.setCancelled(true);
                } else {
                    officer.sendMessage(getMessage("not-arrested-by-you"));
                }
            } else {
                officer.sendMessage(getMessage("not-arrested-by-you"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            Player damager = (Player) event.getDamager();

            if (isArrested(damager) && !canAttack) {
                event.setCancelled(true);
                damager.sendMessage(getMessage("arrested-cannot-attack"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArrestedDamage(EntityDamageEvent event) {
        if (!arrestedInvulnerable) return;
        if (!(event.getEntity() instanceof Player)) return;

        Player player = (Player) event.getEntity();

        if (!isArrested(player)) return;

        if (arrestedInvulnerableIgnoredCauses.contains(event.getCause().name())) return;

        event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();

        if (!isArrested(player)) return;

        if (!canInteract || (nmsEnabled && NMSCode.isConfiscated(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isArrested(event.getPlayer()) && !canPlace) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getMessage("arrested-cannot-place"));
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (isArrested(event.getPlayer()) && !canBreak) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getMessage("arrested-cannot-break"));
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();

        if (!isArrested(player)) return;

        boolean confiscated = nmsEnabled && NMSCode.isConfiscated(player.getUniqueId());

        if (!canDrop || confiscated) {
            event.setCancelled(true);

            if (!canDrop) {
                player.sendMessage(getMessage("arrested-cannot-drop"));
            }
        }
    }

    @EventHandler
    public void onEntityPickupItem(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player) {
            Player player = (Player) event.getEntity();

            if (!isArrested(player)) return;

            boolean confiscated = nmsEnabled && NMSCode.isConfiscated(player.getUniqueId());

            if (!canPickup || confiscated) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();

        if (isArrested(player) && !canTeleport && event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN) {
            event.setCancelled(true);
            player.sendMessage(getMessage("arrested-cannot-teleport"));
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        if (isArrested(player) && stationaryArrested.contains(player.getUniqueId())) {
            Location from = event.getFrom();
            Location to = event.getTo();

            if (to != null && (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ())) {
                event.setCancelled(true);
            }
        }
    }

    
    
    

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;

        Player player = (Player) event.getWhoClicked();

        if (isArrested(player) && nmsEnabled && NMSCode.isConfiscated(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;

        Player player = (Player) event.getWhoClicked();

        if (isArrested(player) && nmsEnabled && NMSCode.isConfiscated(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();

        if (isArrested(player) && nmsEnabled && NMSCode.isConfiscated(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();

        if (isArrested(player) && nmsEnabled && NMSCode.isConfiscated(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    
    
    

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!nmsEnabled) return;

        Player player = event.getPlayer();

        if (!isArrested(player)) return;

        UUID officerUUID = arrestedToOfficer.get(player.getUniqueId());
        Player officer = officerUUID == null ? null : Bukkit.getPlayer(officerUUID);

        if (officer != null) {
            NMSCode.injectInteractBlocker(player);
            NMSCode.setInteractBlocked(player.getUniqueId(), true);

            NMSCode.confiscateInventory(player);
            HandcuffVisual.equip(this, player);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        if (nmsEnabled) {
            if (isArrested(player)) {
                clearArrestEffects(player);
            }

            NMSCode.uninjectInteractBlocker(player);
            NMSCode.setInteractBlocked(player.getUniqueId(), false);
            NMSCode.resetCompass(player);
        }

        if (officerToArrested.containsKey(player.getUniqueId())) {
            UUID targetUUID = officerToArrested.get(player.getUniqueId());

            removeArrestData(player.getUniqueId(), targetUUID);

            Player target = Bukkit.getPlayer(targetUUID);

            if (target != null) {
                target.sendMessage(getMessage("arrested-officer-quit"));

                if (nmsEnabled) {
                    clearArrestEffects(target);
                    NMSCode.uninjectInteractBlocker(target);
                    NMSCode.setInteractBlocked(target.getUniqueId(), false);
                }
            }
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        if (!nmsEnabled) return;

        Player player = event.getPlayer();

        if (!isArrested(player)) return;

        UUID officerUUID = arrestedToOfficer.get(player.getUniqueId());
        Player officer = officerUUID == null ? null : Bukkit.getPlayer(officerUUID);

        if (officer != null) {
            HandcuffVisual.remove(player);
            HandcuffVisual.equip(this, player);
        }
    }

    
    
    

    private void followOfficer() {
        for (UUID arrestedUUID : arrestedToOfficer.keySet().toArray(new UUID[0])) {
            UUID officerUUID = arrestedToOfficer.get(arrestedUUID);

            Player arrested = Bukkit.getPlayer(arrestedUUID);
            Player officer = Bukkit.getPlayer(officerUUID);

            if (arrested == null || !arrested.isOnline() || officer == null || !officer.isOnline()) {
                continue;
            }

            if (stationaryArrested.contains(arrestedUUID)) {
                continue;
            }

            Location arrestedLoc = arrested.getLocation();
            Location officerLoc = officer.getLocation();

            if (!arrestedLoc.getWorld().equals(officerLoc.getWorld())) {
                arrested.teleport(officerLoc);
                continue;
            }

            double distance = arrestedLoc.distance(officerLoc);

            if (distance < 0.001) {
                arrested.setVelocity(new Vector(0, 0, 0));
                continue;
            }

            if (distance > arrestRadius) {
                if (distance > arrestRadius * 10) {
                    Location targetLoc = officerLoc.clone();
                    targetLoc.setPitch(arrestedLoc.getPitch());
                    targetLoc.setYaw(arrestedLoc.getYaw());

                    arrested.teleport(targetLoc, PlayerTeleportEvent.TeleportCause.PLUGIN);
                    arrested.sendMessage(getMessage("too-far-teleport").replace("{radius}", String.valueOf(arrestRadius)));
                } else {
                    Vector direction = officerLoc.toVector().subtract(arrestedLoc.toVector()).normalize();
                    double strength = Math.min(0.8, (distance - arrestRadius) * 0.5);

                    Vector velocity = direction.multiply(strength);

                    if (Double.isFinite(velocity.getX()) && Double.isFinite(velocity.getY()) && Double.isFinite(velocity.getZ())) {
                        arrested.setVelocity(velocity);
                    }
                }
            } else if (distance < arrestRadius - 0.2) {
                Vector direction = officerLoc.toVector().subtract(arrestedLoc.toVector()).normalize().multiply(-0.3);

                if (Double.isFinite(direction.getX()) && Double.isFinite(direction.getY()) && Double.isFinite(direction.getZ())) {
                    arrested.setVelocity(direction);
                }
            } else {
                if (arrested.getVelocity().length() > 0.1) {
                    arrested.setVelocity(arrested.getVelocity().multiply(0.5));
                }
            }
        }
    }

    private void spawnParticlesForArrested() {
        if (!particlesEnabled) return;

        for (UUID arrestedUUID : arrestedToOfficer.keySet()) {
            Player arrested = Bukkit.getPlayer(arrestedUUID);

            if (arrested != null && arrested.isOnline()) {
                Location loc = arrested.getLocation().add(0, 1, 0);
                arrested.getWorld().spawnParticle(particleType, loc, particleAmount, 0.5, 0.5, 0.5, 0);
            }
        }
    }
}