package pi6.f1xal.pipolice;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ChestLockManager implements Listener {

    private final JavaPlugin plugin;
    private File configFile;
    private FileConfiguration config;

    private final Map<String, LockData> locks = new HashMap<>();
    private final List<NamespacedKey> recipeKeys = new ArrayList<>();

    private NamespacedKey lockItemKey;
    private NamespacedKey chestLockpickKey;

    private Material lockItemMaterial;
    private String lockItemName;
    private List<String> lockItemLore;

    private Material chestLockpickMaterial;
    private String chestLockpickName;
    private List<String> chestLockpickLore;
    private double chestLockpickChance;
    private boolean chestLockpickConsumeOnSuccess;
    private boolean chestLockpickConsumeOnFail;

    private boolean chestLockEnabled;

    private int maxLocksPerPlayer;
    private boolean linkAdjacentChests;
    private boolean blockHopperExtraction;
    private boolean blockHopperInsertion;

    private static final List<String> COPPER_CHEST_MATERIALS = Arrays.asList(
            "COPPER_CHEST", "EXPOSED_COPPER_CHEST", "WEATHERED_COPPER_CHEST", "OXIDIZED_COPPER_CHEST",
            "WAXED_COPPER_CHEST", "WAXED_EXPOSED_COPPER_CHEST", "WAXED_WEATHERED_COPPER_CHEST", "WAXED_OXIDIZED_COPPER_CHEST"
    );

    private static final List<BlockFace> HORIZONTAL_FACES = Arrays.asList(
            BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
    );

    private static final int DEFAULT_MAX_LOCKS_PER_PLAYER = 2;

    public ChestLockManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() {
        configFile = new File(plugin.getDataFolder(), "config_PiChest.yml");
        if (!configFile.exists()) {
            plugin.saveResource("config_PiChest.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(configFile);
        loadConfig();
        loadLocks();
        registerRecipes();
        discoverRecipesForAllOnline();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        for (NamespacedKey key : recipeKeys) {
            plugin.getServer().removeRecipe(key);
        }
        recipeKeys.clear();
        HandlerList.unregisterAll(this);
    }

    public void save() {
        saveLocks();
    }

    private void loadConfig() {
        lockItemKey = new NamespacedKey(plugin, "lock_item");
        chestLockpickKey = new NamespacedKey(plugin, "chest_lockpick");

        chestLockEnabled = config.getBoolean("chest-lock.enabled", true);

        maxLocksPerPlayer = config.getInt("chest-lock.max-locks-per-player", DEFAULT_MAX_LOCKS_PER_PLAYER);
        if (maxLocksPerPlayer < 1) {
            plugin.getLogger().warning("chest-lock.max-locks-per-player меньше 1, использую "
                    + DEFAULT_MAX_LOCKS_PER_PLAYER);
            maxLocksPerPlayer = DEFAULT_MAX_LOCKS_PER_PLAYER;
        }
        linkAdjacentChests = config.getBoolean("chest-lock.link-adjacent-chests", false);
        blockHopperExtraction = config.getBoolean("chest-lock.block-hopper-extraction", true);
        blockHopperInsertion = config.getBoolean("chest-lock.block-hopper-insertion", false);

        String lockMatName = config.getString("lock-item.material", "FIREWORK_STAR");
        lockItemMaterial = Material.matchMaterial(lockMatName);
        if (lockItemMaterial == null) {
            plugin.getLogger().warning("Материал для замка/ключа не найден: " + lockMatName);
            chestLockEnabled = false;
        } else {
            lockItemName = ChatColor.translateAlternateColorCodes('&', config.getString("lock-item.name", "&6Замок/Ключ"));
            lockItemLore = new ArrayList<>();
            for (String line : config.getStringList("lock-item.lore")) {
                lockItemLore.add(ChatColor.translateAlternateColorCodes('&', line));
            }
        }

        String chestLockpickMatName = config.getString("chest-lockpick.material", "OXIDIZED_LIGHTNING_ROD");
        chestLockpickMaterial = Material.matchMaterial(chestLockpickMatName);
        if (chestLockpickMaterial == null) {
            plugin.getLogger().warning("Материал для отмычки сундуков не найден: " + chestLockpickMatName);
        } else {
            chestLockpickName = ChatColor.translateAlternateColorCodes('&', config.getString("chest-lockpick.name", "&7Отмычка для сундуков"));
            chestLockpickLore = new ArrayList<>();
            for (String line : config.getStringList("chest-lockpick.lore")) {
                chestLockpickLore.add(ChatColor.translateAlternateColorCodes('&', line));
            }
            chestLockpickChance = config.getDouble("chest-lockpick.chance", 5.0) / 100.0;
            chestLockpickChance = Math.max(0.0, Math.min(1.0, chestLockpickChance));
            chestLockpickConsumeOnSuccess = config.getBoolean("chest-lockpick.consume-on-success", true);
            chestLockpickConsumeOnFail = config.getBoolean("chest-lockpick.consume-on-fail", true);
        }
    }

    private void registerRecipes() {
        if (chestLockEnabled && lockItemMaterial != null && config.getBoolean("recipes.lock-item.enabled", true)) {
            ShapedRecipe recipe = new ShapedRecipe(new NamespacedKey(plugin, "lock_item_recipe"), createLockItem());
            recipe.shape(" I ", "INI", " I ");
            if (loadIngredients(recipe, "recipes.lock-item.ingredients")) {
                plugin.getServer().addRecipe(recipe);
                recipeKeys.add(new NamespacedKey(plugin, "lock_item_recipe"));
                plugin.getLogger().info("Рецепт замка/ключа зарегистрирован.");
            } else {
                plugin.getLogger().warning("Рецепт замка/ключа не зарегистрирован из-за ошибок в ингредиентах.");
            }
        }

        if (chestLockpickMaterial != null && config.getBoolean("recipes.chest-lockpick.enabled", true)) {
            ShapedRecipe recipe = new ShapedRecipe(new NamespacedKey(plugin, "chest_lockpick_recipe"), createChestLockpick());
            recipe.shape("O  ", " B ", "IKI");
            if (loadIngredients(recipe, "recipes.chest-lockpick.ingredients")) {
                plugin.getServer().addRecipe(recipe);
                recipeKeys.add(new NamespacedKey(plugin, "chest_lockpick_recipe"));
                plugin.getLogger().info("Рецепт отмычки для сундуков зарегистрирован.");
            } else {
                plugin.getLogger().warning("Рецепт отмычки для сундуков не зарегистрирован из-за ошибок в ингредиентах.");
            }
        }
    }

    private boolean loadIngredients(ShapedRecipe recipe, String path) {
        if (!config.contains(path)) {
            plugin.getLogger().warning("Секция " + path + " отсутствует в config_PiChest.yml");
            return false;
        }
        if (!config.isConfigurationSection(path)) {
            plugin.getLogger().warning("Секция " + path + " не является секцией.");
            return false;
        }
        Map<Character, Material> ingredientMap = new HashMap<>();
        for (String key : config.getConfigurationSection(path).getKeys(false)) {
            if (key.length() != 1) {
                plugin.getLogger().warning("Ключ ингредиента должен быть однобуквенным: " + key);
                return false;
            }
            String matName = config.getString(path + "." + key);
            Material mat = Material.matchMaterial(matName);
            if (mat == null) {
                plugin.getLogger().warning("Материал '" + matName + "' не найден для ингредиента '" + key + "' в " + path);
                return false;
            }
            ingredientMap.put(key.charAt(0), mat);
        }
        for (Map.Entry<Character, Material> entry : ingredientMap.entrySet()) {
            recipe.setIngredient(entry.getKey(), entry.getValue());
        }
        return true;
    }

    private void discoverRecipesForAllOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            discoverRecipesForPlayer(player);
        }
    }

    private void discoverRecipesForPlayer(Player player) {
        if (!recipeKeys.isEmpty()) {
            player.discoverRecipes(recipeKeys);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        discoverRecipesForPlayer(event.getPlayer());
    }

    public ItemStack createLockItem() {
        ItemStack item = new ItemStack(lockItemMaterial);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(lockItemName);
            meta.setLore(lockItemLore);
            String uniqueId = UUID.randomUUID().toString();
            meta.getPersistentDataContainer().set(lockItemKey, PersistentDataType.STRING, uniqueId);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createChestLockpick() {
        ItemStack item = new ItemStack(chestLockpickMaterial);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(chestLockpickName);
            meta.setLore(chestLockpickLore);
            meta.getPersistentDataContainer().set(chestLockpickKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isLockItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(lockItemKey, PersistentDataType.STRING);
    }

    public boolean isChestLockpick(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(chestLockpickKey, PersistentDataType.BYTE);
    }

    public boolean isCopperChest(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        return COPPER_CHEST_MATERIALS.contains(type.name());
    }

    private void loadLocks() {
        File locksFile = new File(plugin.getDataFolder(), "chest_locks.yml");
        if (!locksFile.exists()) return;
        FileConfiguration locksConfig = YamlConfiguration.loadConfiguration(locksFile);
        if (!locksConfig.isConfigurationSection("locks")) return;
        for (String key : locksConfig.getConfigurationSection("locks").getKeys(false)) {
            String ownerStr = locksConfig.getString("locks." + key + ".owner");
            String lockKey = locksConfig.getString("locks." + key + ".lock-key");
            String chestKey = locksConfig.getString("locks." + key + ".chest-key");
            if (ownerStr != null && lockKey != null) {
                try {
                    UUID owner = UUID.fromString(ownerStr);
                    
                    locks.put(key, new LockData(owner, lockKey, chestKey == null ? key : chestKey));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Некорректный UUID владельца в замке " + key);
                }
            }
        }
    }

    private void saveLocks() {
        File locksFile = new File(plugin.getDataFolder(), "chest_locks.yml");
        YamlConfiguration locksConfig = new YamlConfiguration();
        for (Map.Entry<String, LockData> entry : locks.entrySet()) {
            String key = entry.getKey();
            LockData data = entry.getValue();
            locksConfig.set("locks." + key + ".owner", data.owner.toString());
            locksConfig.set("locks." + key + ".lock-key", data.lockKey);
            locksConfig.set("locks." + key + ".chest-key", data.chestKey);
        }
        try {
            locksConfig.save(locksFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить chest_locks.yml: " + e.getMessage());
        }
    }

    private String getBlockKey(Block block) {
        return block.getWorld().getName() + ";" + block.getX() + ";" + block.getY() + ";" + block.getZ();
    }

    public boolean isLocked(Block block) {
        return locks.containsKey(getBlockKey(block));
    }

    public LockData getLockData(Block block) {
        return locks.get(getBlockKey(block));
    }

     
                                                                                  
                                                                              
                                                                                   
                                                                                 
     
    private Block getOtherHalf(Block block) {
        if (block == null || !isCopperChest(block)) return null;

        Block partner = resolvePartnerViaInventory(block);
        if (partner != null) return partner;

        if (!linkAdjacentChests) return null;

        Block legacy = findAdjacentPartner(block);
        if (legacy == null) return null;
        if (resolvePartnerViaInventory(legacy) != null) return null;
        Block backScan = findAdjacentPartner(legacy);
        if (backScan == null || !sameBlock(backScan, block)) return null;
        return legacy;
    }

     
                                                                          
     
    private Block resolvePartnerViaInventory(Block block) {
        BlockState state = block.getState();
        if (!(state instanceof InventoryHolder)) return null;

        Inventory inventory;
        try {
            inventory = ((InventoryHolder) state).getInventory();
        } catch (Exception e) {
            return null;
        }
        if (inventory == null) return null;

        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof DoubleChest)) return null;

        DoubleChest doubleChest = (DoubleChest) holder;
        Block left = holderToBlock(doubleChest.getLeftSide());
        Block right = holderToBlock(doubleChest.getRightSide());
        if (left == null || right == null) return null;

        if (sameBlock(left, block)) return right;
        if (sameBlock(right, block)) return left;
        return null;
    }

    private Block holderToBlock(InventoryHolder holder) {
        if (holder instanceof BlockState) {
            return ((BlockState) holder).getBlock();
        }
        return null;
    }

    private boolean sameBlock(Block first, Block second) {
        if (first == null || second == null) return false;
        return first.getX() == second.getX()
                && first.getY() == second.getY()
                && first.getZ() == second.getZ()
                && first.getWorld().getName().equals(second.getWorld().getName());
    }

     
                                                                                  
                                                        
     
    private Block findAdjacentPartner(Block block) {
        Block found = null;
        for (BlockFace face : HORIZONTAL_FACES) {
            Block neighbor = block.getRelative(face);
            if (!isCopperChest(neighbor)) continue;
            if (found != null && !sameBlock(found, neighbor)) {
                return null;
            }
            found = neighbor;
        }
        return found;
    }

    private boolean isAnyHalfLocked(Block block) {
        if (isLocked(block)) return true;
        Block other = getOtherHalf(block);
        return other != null && isLocked(other);
    }

     
                                                                              
                                                                              
                                                                               
     
    private boolean isLockedChestInventory(Inventory inventory) {
        if (inventory == null) return false;

        InventoryHolder holder;
        try {
            holder = inventory.getHolder();
        } catch (Exception e) {
            return false;
        }

        if (holder instanceof DoubleChest) {
            DoubleChest doubleChest = (DoubleChest) holder;
            return isLockedHolder(doubleChest.getLeftSide()) || isLockedHolder(doubleChest.getRightSide());
        }
        return isLockedHolder(holder);
    }

    private boolean isLockedHolder(InventoryHolder holder) {
        if (!(holder instanceof BlockState)) return false;
        Block block = ((BlockState) holder).getBlock();
        return isCopperChest(block) && isAnyHalfLocked(block);
    }

     
                                                                                
                                                                   
     
    private String getChestKey(Block block, Block other) {
        String ownKey = getBlockKey(block);
        if (other == null) return ownKey;
        String otherKey = getBlockKey(other);
        return ownKey.compareTo(otherKey) <= 0 ? ownKey : otherKey;
    }

    private int countChestsForOwner(UUID owner) {
        Set<String> chests = new HashSet<>();
        for (LockData data : locks.values()) {
            if (data.owner.equals(owner)) {
                chests.add(data.chestKey);
            }
        }
        return chests.size();
    }

    public boolean addLock(Block block, Player player, ItemStack lockItem) {
        if (countChestsForOwner(player.getUniqueId()) >= maxLocksPerPlayer) {
            player.sendMessage(ChatColor.RED + "Вы достигли лимита запертых сундуков (максимум " + maxLocksPerPlayer + ").");
            return false;
        }

        ItemMeta meta = lockItem.getItemMeta();
        if (meta == null) return false;
        String lockKey = meta.getPersistentDataContainer().get(lockItemKey, PersistentDataType.STRING);
        if (lockKey == null) return false;

        Block other = getOtherHalf(block);
        String chestKey = getChestKey(block, other);

        locks.put(getBlockKey(block), new LockData(player.getUniqueId(), lockKey, chestKey));
        if (other != null) {
            locks.put(getBlockKey(other), new LockData(player.getUniqueId(), lockKey, chestKey));
        }
        saveLocks();
        return true;
    }

    public void removeLock(Block block) {
        locks.remove(getBlockKey(block));
        Block other = getOtherHalf(block);
        if (other != null) {
            locks.remove(getBlockKey(other));
        }
        saveLocks();
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Block block = event.getClickedBlock();
        if (!isCopperChest(block)) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();

        boolean locked = isAnyHalfLocked(block);

        if (locked) {
            LockData lockData = getLockData(block);
            if (lockData == null) {
                Block other = getOtherHalf(block);
                if (other != null) {
                    lockData = getLockData(other);
                }
            }

            if (player.hasPermission("pipolice.lock.break")) {
                removeLock(block);
                player.sendMessage(ChatColor.RED + "Вы сняли замок (админ-право).");
                return;
            }

            if (isLockItem(item)) {
                String itemKey = item.getItemMeta().getPersistentDataContainer().get(lockItemKey, PersistentDataType.STRING);
                if (itemKey != null && lockData != null && itemKey.equals(lockData.lockKey)) {
                    removeLock(block);
                    player.sendMessage(ChatColor.GREEN + "Вы сняли замок с сундука.");
                    return;
                } else {
                    event.setCancelled(true);
                    player.sendMessage(ChatColor.RED + "Этот ключ не подходит к замку.");
                    return;
                }
            }

            if (isChestLockpick(item)) {
                event.setCancelled(true);
                player.sendMessage(ChatColor.YELLOW + "Вы пытаетесь взломать замок...");
                if (Math.random() <= chestLockpickChance) {
                    removeLock(block);
                    player.sendMessage(ChatColor.GREEN + "Вы успешно взломали замок!");
                    if (chestLockpickConsumeOnSuccess) {
                        consumeItem(player, item);
                    }
                    openChest(player, block);
                } else {
                    player.sendMessage(ChatColor.RED + "Вы не смогли взломать замок.");
                    if (chestLockpickConsumeOnFail) {
                        consumeItem(player, item);
                        player.sendMessage(ChatColor.RED + "Отмычка сломалась.");
                    }
                }
                return;
            }

            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "Сундук заперт.");
        } else {
            if (isLockItem(item)) {
                if (!player.hasPermission("pipolice.lock")) {
                    player.sendMessage(ChatColor.RED + "У вас нет права запирать сундуки.");
                    event.setCancelled(true);
                    return;
                }
                if (addLock(block, player, item)) {
                    player.sendMessage(ChatColor.GREEN + "Вы заперли сундук.");
                }
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (isCopperChest(block) && isAnyHalfLocked(block)) {
            Player player = event.getPlayer();
            if (player.hasPermission("pipolice.lock.break")) {
                removeLock(block);
                return;
            }
            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "Вы не можете сломать запертый сундук.");
        }
    }

     
                                                                          
                                                           
      
                                                                                
                                                                                
                                                                          
     
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (!chestLockEnabled) return;

        if (blockHopperExtraction && isLockedChestInventory(event.getSource())) {
            event.setCancelled(true);
            return;
        }
        if (blockHopperInsertion && isLockedChestInventory(event.getDestination())) {
            event.setCancelled(true);
        }
    }

    private void consumeItem(Player player, ItemStack item) {
        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().setItemInMainHand(null);
        }
    }

    private void openChest(Player player, Block block) {
        BlockState state = block.getState();
        if (state instanceof Chest) {
            Chest chest = (Chest) state;
            player.openInventory(chest.getInventory());
        }
    }

    private static class LockData {
        final UUID owner;
        final String lockKey;
        final String chestKey;
        LockData(UUID owner, String lockKey, String chestKey) {
            this.owner = owner;
            this.lockKey = lockKey;
            this.chestKey = chestKey;
        }
    }

    public void giveItems(Player player) {
        if (chestLockEnabled && lockItemMaterial != null) {
            player.getInventory().addItem(createLockItem());
        }
        if (chestLockpickMaterial != null) {
            player.getInventory().addItem(createChestLockpick());
        }
    }
}