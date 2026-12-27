package pi6.f1xal.pipolice;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

 
                                            
  
                                                            
                                                                 
                                                                   
                                                                 
                   
 
public final class HandcuffVisual {

    private static final Map<UUID, ArmorStand[]> ACTIVE = new HashMap<>();

    private HandcuffVisual() {
    }

                                         
    public static void equip(Plugin plugin, Player target) {
        remove(target);

        ArmorStand[] stands = new ArmorStand[2];
        ItemStack bar = new ItemStack(Material.IRON_BARS);

        for (int i = 0; i < 2; i++) {
            ArmorStand stand = target.getWorld().spawn(target.getLocation(), ArmorStand.class, s -> {
                s.setVisible(false);
                s.setSmall(true);
                s.setMarker(false);
                s.setGravity(false);
                s.setCanPickupItems(false);
                s.setInvulnerable(true);
                s.setSilent(true);
            });
            stand.getEquipment().setItemInMainHand(bar);
            stand.getEquipment().setItemInOffHand(bar);
            stands[i] = stand;
        }

        ACTIVE.put(target.getUniqueId(), stands);
        startSync(plugin, target, stands);
    }

                       
    public static void remove(Player target) {
        ArmorStand[] stands = ACTIVE.remove(target.getUniqueId());
        if (stands == null) return;
        for (ArmorStand stand : stands) {
            if (stand != null && !stand.isDead()) {
                stand.remove();
            }
        }
    }

    private static void startSync(Plugin plugin, Player target, ArmorStand[] stands) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!target.isOnline() || !ACTIVE.containsKey(target.getUniqueId())) {
                    cancel();
                    return;
                }
                ArmorStand[] current = ACTIVE.get(target.getUniqueId());
                if (current == null || current.length < 2) {
                    cancel();
                    return;
                }

                Location loc = target.getLocation();
                Vector forward = loc.getDirection().normalize();
                Vector up = new Vector(0, 1, 0);
                Vector right = forward.clone().crossProduct(up).normalize();

                Location rightHand = loc.clone()
                        .add(right.clone().multiply(0.25))
                        .add(0, 1.0, 0)
                        .add(forward.clone().multiply(-0.2));
                Location leftHand = loc.clone()
                        .add(right.clone().multiply(-0.25))
                        .add(0, 1.0, 0)
                        .add(forward.clone().multiply(-0.2));

                teleport(current[0], rightHand);
                teleport(current[1], leftHand);
            }
        }.runTaskTimer(plugin, 1L, 2L);
    }

    private static void teleport(ArmorStand stand, Location loc) {
        if (stand == null || stand.isDead()) return;
        stand.teleport(loc);
    }
}