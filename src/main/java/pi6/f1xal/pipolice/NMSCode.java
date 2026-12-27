package pi6.f1xal.pipolice;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class NMSCode {

    private NMSCode() {}

    private static Plugin plugin;
    private static boolean ready = false;

    private static final Map<UUID, Integer> CINEMATIC_MOB_IDS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<ItemStack>> SAVED_INVENTORIES = new ConcurrentHashMap<>();
    private static final Set<UUID> INTERACT_BLOCKED = ConcurrentHashMap.newKeySet();
    private static final AtomicInteger FAKE_ENTITY_COUNTER = new AtomicInteger(2_000_000);

    private static Class<?> CRAFT_PLAYER;
    private static Class<?> CRAFT_ITEM_STACK;
    private static Class<?> SERVER_PLAYER;
    private static Class<?> ENTITY;
    private static Class<?> PACKET;
    private static Class<?> PACKET_LISTENER;
    private static Class<?> CONNECTION_MANAGER;
    private static Class<?> VEC3;
    private static Class<?> BLOCK_POS;
    private static Class<?> ITEM_STACK_NMS;
    private static Class<?> ITEMS;
    private static Class<?> ENTITY_TYPE;
    private static Class<?> POSE;
    private static Class<?> EQUIPMENT_SLOT_NMS;
    private static Class<?> DATA_VALUE;
    private static Class<?> PAIR;
    private static Class<?> FRIENDLY_BYTE_BUF;

    private static Class<?> P_ADD_ENTITY;
    private static Class<?> P_REMOVE_ENTITIES;
    private static Class<?> P_SET_ENTITY_DATA;
    private static Class<?> P_SET_EQUIPMENT;
    private static Class<?> P_SET_ENTITY_LINK;
    private static Class<?> P_SET_VELOCITY;
    private static Class<?> P_SET_CAMERA;
    private static Class<?> P_CONTAINER_SET_CONTENT;
    private static Class<?> P_LEVEL_PARTICLES;
    private static Class<?> P_SET_DEFAULT_SPAWN;
    private static Class<?> P_TELEPORT_ENTITY;
    private static Class<?> P_SERVERBOUND_INTERACT;

    private static Method GET_HANDLE_PLAYER;
    private static Method SEND_PACKET;
    private static Method AS_NMS_COPY;
    private static Method GET_ID_METHOD;
    private static Field PLAYER_CONNECTION_FIELD;
    private static Field NETWORK_MANAGER_FIELD;
    private static Field CHANNEL_FIELD;

    private static Object POSE_ACCESSOR;
    private static Object FLAGS_ACCESSOR;
    private static Object NO_GRAVITY_ACCESSOR;
    private static Object ARMOR_STAND_FLAGS_ACCESSOR;
    private static Object BABY_ACCESSOR;

    private static Constructor<?> SET_ENTITY_DATA_CTOR;

    public static void init(Plugin pl) {
        plugin = pl;
        try {
            loadClasses();
            loadMethods();
            loadAccessors();
            ready = true;
            plugin.getLogger().info("NMSCode успешно инициализирован.");
        } catch (Throwable t) {
            plugin.getLogger().severe("NMSCode не смог инициализироваться: " + describe(t));
            t.printStackTrace();
            ready = false;
        }
    }

    private static String describe(Throwable t) {
        Throwable c = t;
        int guard = 0;
        while (c != null && guard++ < 10) {
            if (c.getMessage() != null && !c.getMessage().isEmpty()) return c.getMessage();
            c = c.getCause();
        }
        return t.getClass().getSimpleName();
    }

    private static Class<?> loadPacket(String name) {
        try { return Class.forName(name); }
        catch (ClassNotFoundException e) {
            if (plugin != null) plugin.getLogger().warning("NMS пакет не найден (фича отключена): " + name);
            return null;
        }
    }

    private static void loadClasses() throws ClassNotFoundException {
        String serverClassName = Bukkit.getServer().getClass().getName();
        String craftPrefix;
        if (serverClassName.equals("org.bukkit.craftbukkit.CraftServer")) {
            craftPrefix = "org.bukkit.craftbukkit.";
        } else {
            String pkg = Bukkit.getServer().getClass().getPackage().getName();
            craftPrefix = "org.bukkit.craftbukkit." + pkg.substring(pkg.lastIndexOf('.') + 1) + ".";
        }

        CRAFT_PLAYER = Class.forName(craftPrefix + "entity.CraftPlayer");
        CRAFT_ITEM_STACK = Class.forName(craftPrefix + "inventory.CraftItemStack");

        SERVER_PLAYER = Class.forName("net.minecraft.server.level.ServerPlayer");
        ENTITY = Class.forName("net.minecraft.world.entity.Entity");
        PACKET = Class.forName("net.minecraft.network.protocol.Packet");
        PACKET_LISTENER = Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl");
        CONNECTION_MANAGER = Class.forName("net.minecraft.network.Connection");
        VEC3 = Class.forName("net.minecraft.world.phys.Vec3");
        BLOCK_POS = Class.forName("net.minecraft.core.BlockPos");
        ITEM_STACK_NMS = Class.forName("net.minecraft.world.item.ItemStack");
        ITEMS = Class.forName("net.minecraft.world.item.Items");
        ENTITY_TYPE = Class.forName("net.minecraft.world.entity.EntityType");
        POSE = Class.forName("net.minecraft.world.entity.Pose");
        EQUIPMENT_SLOT_NMS = Class.forName("net.minecraft.world.entity.EquipmentSlot");
        FRIENDLY_BYTE_BUF = Class.forName("net.minecraft.network.FriendlyByteBuf");

        try { DATA_VALUE = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue"); }
        catch (ClassNotFoundException e) { DATA_VALUE = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataItem"); }

        try { PAIR = Class.forName("com.mojang.datafixers.util.Pair"); } catch (Exception e) { PAIR = null; }

        P_ADD_ENTITY = loadPacket("net.minecraft.network.protocol.game.ClientboundAddEntityPacket");
        P_REMOVE_ENTITIES = loadPacket("net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket");
        P_SET_ENTITY_DATA = loadPacket("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket");
        P_SET_EQUIPMENT = loadPacket("net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket");
        P_SET_ENTITY_LINK = loadPacket("net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket");
        try { P_SET_VELOCITY = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket"); }
        catch (ClassNotFoundException e) { P_SET_VELOCITY = loadPacket("net.minecraft.network.protocol.game.ClientboundSetEntityVelocityPacket"); }
        P_SET_CAMERA = loadPacket("net.minecraft.network.protocol.game.ClientboundSetCameraPacket");
        P_CONTAINER_SET_CONTENT = loadPacket("net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket");
        P_LEVEL_PARTICLES = loadPacket("net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket");
        P_SET_DEFAULT_SPAWN = loadPacket("net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket");
        P_TELEPORT_ENTITY = loadPacket("net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket");
        P_SERVERBOUND_INTERACT = loadPacket("net.minecraft.network.protocol.game.ServerboundInteractPacket");
    }

    private static void loadMethods() throws Exception {
        GET_HANDLE_PLAYER = CRAFT_PLAYER.getMethod("getHandle");
        AS_NMS_COPY = CRAFT_ITEM_STACK.getMethod("asNMSCopy", ItemStack.class);
        PLAYER_CONNECTION_FIELD = SERVER_PLAYER.getField("connection");
        SEND_PACKET = PACKET_LISTENER.getMethod("send", PACKET);
        NETWORK_MANAGER_FIELD = PACKET_LISTENER.getField("connection");
        CHANNEL_FIELD = CONNECTION_MANAGER.getField("channel");
        GET_ID_METHOD = ENTITY.getMethod("getId");
    }

    private static void loadAccessors() throws Exception {
        POSE_ACCESSOR = getStaticField(ENTITY, "DATA_POSE");
        FLAGS_ACCESSOR = getStaticField(ENTITY, "DATA_SHARED_FLAGS_ID");
        NO_GRAVITY_ACCESSOR = getStaticField(ENTITY, "DATA_NO_GRAVITY");

        Class<?> armorStand = Class.forName("net.minecraft.world.entity.decoration.ArmorStand");
        ARMOR_STAND_FLAGS_ACCESSOR = getStaticField(armorStand, "DATA_CLIENT_FLAGS");
        if (ARMOR_STAND_FLAGS_ACCESSOR == null) ARMOR_STAND_FLAGS_ACCESSOR = getStaticField(armorStand, "CLIENT_FLAGS");

        Class<?> ageable = Class.forName("net.minecraft.world.entity.AgeableMob");
        BABY_ACCESSOR = getStaticField(ageable, "DATA_BABY_ID");

        if (P_SET_ENTITY_DATA != null) {
            for (Constructor<?> c : P_SET_ENTITY_DATA.getConstructors()) {
                if (c.getParameterCount() == 2 && c.getParameterTypes()[0] == int.class) {
                    SET_ENTITY_DATA_CTOR = c;
                    break;
                }
            }
        }
    }

    private static Object getStaticField(Class<?> clazz, String name) {
        try { Field f = clazz.getDeclaredField(name); f.setAccessible(true); return f.get(null); }
        catch (Throwable t) { return null; }
    }

    private static Object getNmsPlayer(Player p) throws Exception { return GET_HANDLE_PLAYER.invoke(p); }
    private static Object getConnection(Player p) throws Exception { return PLAYER_CONNECTION_FIELD.get(getNmsPlayer(p)); }
    private static Channel getChannel(Player p) throws Exception { return (Channel) CHANNEL_FIELD.get(NETWORK_MANAGER_FIELD.get(getConnection(p))); }
    private static int getEntityId(Object nmsEntity) throws Exception { return (Integer) GET_ID_METHOD.invoke(nmsEntity); }
    private static int getPlayerId(Player p) throws Exception { return getEntityId(getNmsPlayer(p)); }

    private static void sendPacket(Player p, Object packet) {
        if (!ready || packet == null || p == null || !p.isOnline()) return;
        try { SEND_PACKET.invoke(getConnection(p), packet); } catch (Throwable ignored) {}
    }

    private static void sendPacketToNearby(Location loc, double radius, Object packet) {
        if (loc == null || loc.getWorld() == null || packet == null) return;
        for (Player p : loc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= radius * radius) sendPacket(p, packet);
        }
    }

    private static Object newVec3(double x, double y, double z) throws Exception {
        return VEC3.getConstructor(double.class, double.class, double.class).newInstance(x, y, z);
    }

    private static Object nmsItemStack(Material material) throws Exception {
        if (material == null || material == Material.AIR) return ITEM_STACK_NMS.getField("EMPTY").get(null);
        Object item = null;
        try { item = ITEMS.getField(material.name()).get(null); } catch (NoSuchFieldException ignored) {}
        if (item == null) item = ITEMS.getField("AIR").get(null);
        for (Constructor<?> c : ITEM_STACK_NMS.getConstructors()) {
            if (c.getParameterCount() == 1) try { return c.newInstance(item); } catch (Throwable ignored) {}
        }
        return ITEM_STACK_NMS.getField("EMPTY").get(null);
    }

    private static Object getEntityType(String key) throws Exception {
        try { return ENTITY_TYPE.getField(key.toUpperCase(Locale.ROOT)).get(null); }
        catch (NoSuchFieldException e) {
            Class<?> builtIn = Class.forName("net.minecraft.core.registries.BuiltInRegistries");
            Object registry = builtIn.getField("ENTITY_TYPE").get(null);
            Class<?> rlClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Object rl = rlClass.getMethod("fromNamespaceAndPath", String.class, String.class).invoke(null, "minecraft", key.toLowerCase(Locale.ROOT));
            Optional<?> opt = (Optional<?>) registry.getClass().getMethod("getOptional", rlClass).invoke(registry, rl);
            return opt.orElse(null);
        }
    }

    private static int accessorId(Object accessor) throws Exception {
        for (String m : new String[]{"getId", "id"}) {
            try { return (int) accessor.getClass().getMethod(m).invoke(accessor); } catch (Throwable ignored) {}
        }
        Field f = accessor.getClass().getDeclaredField("id");
        f.setAccessible(true);
        return (int) f.get(accessor);
    }

    private static Object accessorSerializer(Object accessor) throws Exception {
        for (String m : new String[]{"getSerializer", "serializer"}) {
            try { return accessor.getClass().getMethod(m).invoke(accessor); } catch (Throwable ignored) {}
        }
        Field f = accessor.getClass().getDeclaredField("serializer");
        f.setAccessible(true);
        return f.get(accessor);
    }

    private static Object newDataValue(Object accessor, Object value) throws Exception {
        if (accessor == null) return null;
        for (Constructor<?> c : DATA_VALUE.getConstructors()) {
            if (c.getParameterCount() == 3) {
                try { return c.newInstance(accessorId(accessor), accessorSerializer(accessor), value); } catch (Throwable ignored) {}
            }
        }
        for (Constructor<?> c : DATA_VALUE.getConstructors()) {
            if (c.getParameterCount() == 2) {
                try { return c.newInstance(accessor, value); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static Object getPose(String... names) {
        for (String n : names) {
            try { return POSE.getMethod("valueOf", String.class).invoke(null, n); }
            catch (Throwable ignored) {}
        }
        return null;
    }

    private static Object createAddEntityPacket(int entityId, UUID uuid, double x, double y, double z, float yaw, float pitch, Object entityType, int data, double headYaw) throws Exception {
        if (P_ADD_ENTITY == null) return null;
        Object zeroVec = newVec3(0, 0, 0);
        for (Constructor<?> c : P_ADD_ENTITY.getConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 11) {
                Object[] args = { entityId, uuid, x, y, z, pitch, yaw, entityType, data, zeroVec, (p[10] == float.class ? (float) headYaw : headYaw) };
                try { return c.newInstance(args); } catch (Throwable ignored) {}
            }
            if (p.length == 10) {
                Object[] args = { entityId, uuid, x, y, z, pitch, yaw, entityType, data, zeroVec };
                try { return c.newInstance(args); } catch (Throwable ignored) {}
            }
            if (p.length == 8) {
                Object[] args = { entityId, uuid, x, y, z, pitch, yaw, entityType };
                try { return c.newInstance(args); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static Object createRemoveEntitiesPacket(int... ids) throws Exception {
        if (P_REMOVE_ENTITIES == null) return null;
        return P_REMOVE_ENTITIES.getConstructor(int[].class).newInstance((Object) ids);
    }

    private static Object createSetEntityDataPacket(int entityId, List<Object> dataValues) throws Exception {
        if (SET_ENTITY_DATA_CTOR == null) return null;
        dataValues.removeIf(Objects::isNull);
        if (dataValues.isEmpty()) return null;
        return SET_ENTITY_DATA_CTOR.newInstance(entityId, dataValues);
    }

    private static void sendMetaWithRetry(Location loc, double radius, int entityId, List<Object> values) {
        try {
            Object pkt = createSetEntityDataPacket(entityId, values);
            if (pkt == null) return;
            sendPacketToNearby(loc, radius, pkt);
            if (plugin != null && plugin.isEnabled()) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> sendPacketToNearby(loc, radius, pkt), 2L);
            }
        } catch (Throwable ignored) {}
    }

                                                       
    private static void sendTeleport(int entityId, Location loc, float yaw, float pitch, double radius) {
        if (P_TELEPORT_ENTITY == null) return;
        try {
            for (Constructor<?> c : P_TELEPORT_ENTITY.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length >= 6 && p[0] == int.class) {
                    Object[] args = new Object[p.length];
                    args[0] = entityId; args[1] = loc.getX(); args[2] = loc.getY(); args[3] = loc.getZ();
                    args[4] = yaw; args[5] = pitch;
                    for (int i = 6; i < p.length; i++) args[i] = (p[i] == boolean.class) ? true : 0;
                    sendPacketToNearby(loc, radius, c.newInstance(args));
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static Object createSetEquipmentPacket(int entityId, List<Object> pairs) throws Exception {
        if (P_SET_EQUIPMENT == null) return null;
        for (Constructor<?> c : P_SET_EQUIPMENT.getConstructors()) {
            if (c.getParameterCount() == 2 && c.getParameterTypes()[0] == int.class) return c.newInstance(entityId, pairs);
        }
        return null;
    }

    private static Object createPair(Object a, Object b) throws Exception {
        if (PAIR == null) return null;
        try { return PAIR.getMethod("of", Object.class, Object.class).invoke(null, a, b); }
        catch (NoSuchMethodException e) { return PAIR.getConstructor(Object.class, Object.class).newInstance(a, b); }
    }

    private static Object getNmsEquipmentSlot(String name) throws Exception {
        return EQUIPMENT_SLOT_NMS.getMethod("valueOf", String.class).invoke(null, name);
    }

    private static Object createSetSpawnPacket(Object blockPos, float angle) throws Exception {
        if (P_SET_DEFAULT_SPAWN == null) return null;
        for (Constructor<?> c : P_SET_DEFAULT_SPAWN.getConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length >= 1 && p[0].isAssignableFrom(blockPos.getClass())) {
                Object[] args = new Object[p.length];
                args[0] = blockPos;
                for (int i = 1; i < p.length; i++) {
                    if (p[i] == float.class || p[i] == Float.class) args[i] = angle;
                    else if (p[i] == double.class || p[i] == Double.class) args[i] = (double) angle;
                    else if (p[i] == int.class || p[i] == Integer.class) args[i] = 0;
                    else if (p[i] == boolean.class || p[i] == Boolean.class) args[i] = false;
                }
                try { return c.newInstance(args); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static Object createCameraPacket(int entityId) {
        if (P_SET_CAMERA == null) return null;
        try {
            for (Constructor<?> c : P_SET_CAMERA.getConstructors()) {
                if (c.getParameterCount() == 1 && c.getParameterTypes()[0] == int.class) return c.newInstance(entityId);
            }
        } catch (Throwable ignored) {}
        try {
            ByteBuf raw = Unpooled.buffer();
            Object buf = FRIENDLY_BYTE_BUF.getConstructor(ByteBuf.class).newInstance(raw);
            FRIENDLY_BYTE_BUF.getMethod("writeVarInt", int.class).invoke(buf, entityId);
            return P_SET_CAMERA.getConstructor(FRIENDLY_BYTE_BUF).newInstance(buf);
        } catch (Throwable ignored) {}
        try {
            sun.reflect.ReflectionFactory rf = sun.reflect.ReflectionFactory.getReflectionFactory();
            Constructor<?> magic = rf.newConstructorForSerialization(P_SET_CAMERA, Object.class.getDeclaredConstructor());
            Object pkt = magic.newInstance();
            Field intField = null;
            for (Field cand : P_SET_CAMERA.getDeclaredFields()) {
                if (cand.getType() == int.class) { intField = cand; break; }
            }
            if (intField == null) return null;
            intField.setAccessible(true);
            intField.set(pkt, entityId);
            return pkt;
        } catch (Throwable ignored) {}
        return null;
    }

    
    

    public static void setPumpkinOverlay(Player target, boolean enabled) {
        if (!ready) return;
        try {
            List<Object> pairs = Arrays.asList(createPair(getNmsEquipmentSlot("HEAD"), enabled ? nmsItemStack(Material.CARVED_PUMPKIN) : ITEM_STACK_NMS.getField("EMPTY").get(null)));
            sendPacket(target, createSetEquipmentPacket(getPlayerId(target), pairs));
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("setPumpkinOverlay error: " + describe(t)); }
    }

    
    
    

    public static void shake(Player target, double intensity) {
        if (!ready || target == null || !target.isOnline() || P_SET_VELOCITY == null) return;
        try {
            Random r = new Random();
            Object vec = newVec3((r.nextDouble()-0.5)*intensity, (r.nextDouble()-0.5)*intensity*0.5, (r.nextDouble()-0.5)*intensity);
            for (Constructor<?> c : P_SET_VELOCITY.getConstructors()) {
                if (c.getParameterCount() == 2 && c.getParameterTypes()[0] == int.class) {
                    sendPacket(target, c.newInstance(getPlayerId(target), vec));
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    
    
    

    private static final String HANDLER_NAME = "pipolice_interact_blocker";
    public static void setInteractBlocked(UUID player, boolean blocked) { if (blocked) INTERACT_BLOCKED.add(player); else INTERACT_BLOCKED.remove(player); }

    public static void injectInteractBlocker(Player player) {
        if (!ready || P_SERVERBOUND_INTERACT == null) return;
        try {
            Channel channel = getChannel(player);
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get(HANDLER_NAME) != null) return;
            pipeline.addBefore("packet_handler", HANDLER_NAME, new InteractBlockerHandler(player));
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("injectInteractBlocker error: " + describe(t)); }
    }

    public static void uninjectInteractBlocker(Player player) {
        if (!ready || player == null) return;
        try {
            Channel channel = getChannel(player);
            if (channel.pipeline().get(HANDLER_NAME) != null) channel.pipeline().remove(HANDLER_NAME);
        } catch (Throwable ignored) {}
    }

    private static class InteractBlockerHandler extends ChannelDuplexHandler {
        private final Player player;
        public InteractBlockerHandler(Player player) { this.player = player; }
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg != null && P_SERVERBOUND_INTERACT != null && P_SERVERBOUND_INTERACT.isInstance(msg) && INTERACT_BLOCKED.contains(player.getUniqueId())) return;
            super.channelRead(ctx, msg);
        }
    }

    
    
    

    public static void updateCompass(Player officer, Location target) {
        if (!ready || officer == null || target == null) return;
        try {
            Object bp = BLOCK_POS.getConstructor(int.class, int.class, int.class).newInstance(target.getBlockX(), target.getBlockY(), target.getBlockZ());
            Object pkt = createSetSpawnPacket(bp, 0f);
            if (pkt != null) sendPacket(officer, pkt);
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("updateCompass error: " + describe(t)); }
    }

    public static void resetCompass(Player officer) {
        if (!ready || officer == null) return;
        try {
            Location bed = officer.getBedSpawnLocation();
            Location target = (bed != null) ? bed : officer.getWorld().getSpawnLocation();
            Object bp = BLOCK_POS.getConstructor(int.class, int.class, int.class).newInstance(target.getBlockX(), target.getBlockY(), target.getBlockZ());
            Object pkt = createSetSpawnPacket(bp, 0f);
            if (pkt != null) sendPacket(officer, pkt);
        } catch (Throwable ignored) {}
    }

    
    
    

    public static boolean isConfiscated(UUID player) { return SAVED_INVENTORIES.containsKey(player); }

    public static void confiscateInventory(Player target) {
        if (!ready || P_CONTAINER_SET_CONTENT == null) return;
        try {
            if (SAVED_INVENTORIES.containsKey(target.getUniqueId())) return;
            ItemStack[] contents = target.getInventory().getContents();
            SAVED_INVENTORIES.put(target.getUniqueId(), new ArrayList<>(Arrays.asList(contents)));
            List<Object> emptyNms = new ArrayList<>();
            Object empty = ITEM_STACK_NMS.getField("EMPTY").get(null);
            for (int i = 0; i < contents.length; i++) emptyNms.add(empty);
            for (Constructor<?> c : P_CONTAINER_SET_CONTENT.getConstructors()) {
                if (c.getParameterCount() == 4 && c.getParameterTypes()[0] == int.class) {
                    sendPacket(target, c.newInstance(0, 0, emptyNms, empty));
                    return;
                }
            }
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("confiscateInventory error: " + describe(t)); }
    }

    public static void restoreInventory(Player target) {
        if (!ready || P_CONTAINER_SET_CONTENT == null) return;
        try {
            List<ItemStack> saved = SAVED_INVENTORIES.remove(target.getUniqueId());
            if (saved == null) return;
            List<Object> nmsItems = new ArrayList<>();
            Object empty = ITEM_STACK_NMS.getField("EMPTY").get(null);
            for (ItemStack item : saved) {
                if (item == null) nmsItems.add(empty);
                else { Object nms = AS_NMS_COPY.invoke(null, item); nmsItems.add(nms != null ? nms : empty); }
            }
            for (Constructor<?> c : P_CONTAINER_SET_CONTENT.getConstructors()) {
                if (c.getParameterCount() == 4 && c.getParameterTypes()[0] == int.class) {
                    sendPacket(target, c.newInstance(0, 0, nmsItems, empty));
                    return;
                }
            }
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("restoreInventory error: " + describe(t)); }
    }

    
    
    

    public static void setPinned(Player target, boolean enabled) {
        if (!ready) return;
        try {
            List<Object> values = new ArrayList<>();
            Object pose = enabled ? getPose("SWIMMING", "SLEEPING") : getPose("STANDING");
            if (pose != null) values.add(newDataValue(POSE_ACCESSOR, pose));
            Object pkt = createSetEntityDataPacket(getPlayerId(target), values);
            if (pkt != null) sendPacketToNearby(target.getLocation(), 64, pkt);
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("setPinned error: " + describe(t)); }
    }

    
    
    

    public static void sendTearGas(Player target, int intensity) {
        if (!ready || target == null || !target.isOnline() || P_LEVEL_PARTICLES == null) return;
        try {
            Location loc = target.getEyeLocation();
            Object smokeType = Class.forName("net.minecraft.core.particles.ParticleTypes").getField("SMOKE").get(null);
            for (Constructor<?> c : P_LEVEL_PARTICLES.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length >= 10 && p[0].isInstance(smokeType)) {
                    Random rnd = new Random();
                    int count = Math.max(1, intensity / 20);
                    for (int i = 0; i < count; i++) {
                        Object[] args = new Object[p.length];
                        args[0] = smokeType;
                        int coord = 1;
                        if (coord < p.length && p[coord] == boolean.class) { args[coord] = true; coord++; }
                        if (coord < p.length && p[coord] == boolean.class) { args[coord] = true; coord++; }
                        if (coord + 2 < p.length) {
                            args[coord] = loc.getX() + (rnd.nextDouble()-0.5)*0.4;
                            args[coord+1] = loc.getY() + (rnd.nextDouble()-0.5)*0.3;
                            args[coord+2] = loc.getZ() + (rnd.nextDouble()-0.5)*0.4;
                            coord += 3;
                        }
                        for (int i2 = coord; i2 < p.length; i2++) {
                            if (p[i2] == float.class) args[i2] = 0.1f;
                            else if (p[i2] == int.class) args[i2] = 8;
                            else if (p[i2] == double.class) args[i2] = 0d;
                            else if (p[i2] == boolean.class) args[i2] = true;
                        }
                        try { sendPacket(target, c.newInstance(args)); } catch (Throwable ignored) {}
                    }
                    return;
                }
            }
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("sendTearGas error: " + describe(t)); }
    }

    
    
    
    

    public static void startCinematic(Player target) {
        if (!ready || P_SET_CAMERA == null) return;
        try {
            stopCinematic(target);
            int mobId = FAKE_ENTITY_COUNTER.incrementAndGet();

            Object camPkt = createCameraPacket(mobId);
            if (camPkt == null) {
                if (plugin != null) plugin.getLogger().warning("Cinematic: не удалось собрать пакет камеры, эффект отключен.");
                return;
            }

            Location eye = target.getEyeLocation();
            Object spiderType = getEntityType("spider");
            if (spiderType == null) spiderType = getEntityType("creeper");
            if (spiderType == null) return;

            Object addPkt = createAddEntityPacket(mobId, UUID.randomUUID(), eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch(), spiderType, 0, eye.getYaw());
            if (addPkt == null) return;

            List<Object> values = new ArrayList<>();
            values.add(newDataValue(FLAGS_ACCESSOR, (byte) 0x20));
            values.add(newDataValue(NO_GRAVITY_ACCESSOR, true));

            sendPacket(target, addPkt);
            sendMetaWithRetry(eye, 64, mobId, values);
            sendPacket(target, camPkt);

            CINEMATIC_MOB_IDS.put(target.getUniqueId(), mobId);
            startCinematicSync(target, mobId);
        } catch (Throwable t) { if (plugin != null) plugin.getLogger().warning("startCinematic error: " + describe(t)); }
    }

                                                                      
    private static void startCinematicSync(Player target, int mobId) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!target.isOnline() || !CINEMATIC_MOB_IDS.containsKey(target.getUniqueId())) { cancel(); return; }
                Location eye = target.getEyeLocation();
                sendTeleport(mobId, eye, eye.getYaw(), eye.getPitch(), 64);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public static void stopCinematic(Player target) {
        if (!ready || P_SET_CAMERA == null) return;
        Integer mobId = CINEMATIC_MOB_IDS.remove(target.getUniqueId());
        try {
            if (mobId != null) sendPacket(target, createRemoveEntitiesPacket(mobId));
            Object camBack = createCameraPacket(getPlayerId(target));
            if (camBack != null) sendPacket(target, camBack);
        } catch (Throwable ignored) {}
    }
}