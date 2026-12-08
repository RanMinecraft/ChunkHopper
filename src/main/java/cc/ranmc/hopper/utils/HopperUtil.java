package cc.ranmc.hopper.utils;

import cc.ranmc.hopper.Main;
import cc.ranmc.hopper.listener.MainListener;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Hopper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.inventory.Inventory;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import static cc.ranmc.hopper.Main.PREFIX;
import static cc.ranmc.hopper.utils.BasicUtil.isInventoryFull;
import static cc.ranmc.hopper.utils.BasicUtil.print;

public class HopperUtil {

    private static final Main plugin = Main.getInstance();

    public static final List<Material> REDSTONE_BLOCKS = List.of(
            Material.REDSTONE_WIRE,
            Material.REDSTONE_TORCH,
            Material.REDSTONE_WALL_TORCH,
            Material.REPEATER,
            Material.NOTE_BLOCK);

    public static String getKey(Hopper hopper) {
        return hopper.getWorld().getName() + hopper.getChunk().getX() + "x" + hopper.getChunk().getZ();
    }

    public static String getKey(Chunk chunk) {
        return chunk.getWorld().getName() + chunk.getX() + "x" + chunk.getZ();
    }

    /**
     * 计算区块漏斗数量
     */
    public static void countBlock(Block block) {
        int hopper = 0;
        int redStone = 0;
        Entity[] entities = block.getChunk().getEntities();
        for (Entity entity : entities) {
            if (entity.getType() == EntityType.HOPPER_MINECART) {
                hopper++;
            }
        }

        for (int x = 0; x < 16; x++) {
            for (int y = block.getWorld().getMinHeight(); y < block.getWorld().getMaxHeight(); y++) {
                for (int z = 0; z < 16; z++) {
                    Material material = block.getChunk().getBlock(x, y, z).getType();
                    if (material == Material.HOPPER) {
                        hopper++;
                    } else if (REDSTONE_BLOCKS.contains(material)) {
                        redStone++;
                    }
                }
            }
        }
        Main.getInstance().getHopperCountMap().put(getKey(block.getChunk()), hopper);
        Main.getInstance().getRedStoneCountMap().put(getKey(block.getChunk()), redStone);

        int hopperLimit = plugin.getConfig().getInt("limit",32);
        if (hopper > hopperLimit) print(PREFIX + "&c" + getLocationStr(block.getLocation()) +
                "该区块漏斗已经超出数量 " + hopper + " / " + hopperLimit);

        int redstoneLimit = plugin.getConfig().getInt("redstone-limit",128);
        if (redStone > redstoneLimit) print(PREFIX + "&c" + getLocationStr(block.getLocation()) +
                "该区块红石已经超出数量 " + redStone + " / " + redstoneLimit);
    }

    public static String getLocationStr(Location location) {
        return location.getWorld().getName() + "," +
                location.getX() + "," +
                location.getY() + "," +
                location.getZ();
    }

    /**
     * 储存掉落物
     */
    public static void hopper(Location location) {
        Chunk chunk = location.getChunk();
        String name = location.getWorld().getName() + chunk.getX() + "x" + chunk.getZ();
        int coolDown = plugin.getConfig().getInt("cool-down", 1);
        if (coolDown > 0) {
            if (plugin.getLockList().contains(name)) {
                return;
            }
            plugin.getLockList().add(name);
            long delay = coolDown * 20L;
            if (plugin.isFolia()) {
                Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task ->
                        plugin.getLockList().remove(name), delay);
            } else {
                Bukkit.getScheduler().runTaskLater(plugin, () ->
                        plugin.getLockList().remove(name), delay);
            }
        }
        hopperAddItem(location, name);
    }

    /**
     * 添加物品到区块漏斗
     */
    private static void hopperAddItem(Location location, String name) {
        location.getWorld().getChunkAtAsync(location).thenAccept(chunk -> {
            if (!plugin.isEnable() || !chunk.isLoaded() || plugin.getDataYml().getString(name) == null) return;
            Entity[] entities = chunk.getEntities();
            String[] xyz = Objects.requireNonNull(plugin.getDataYml().getString(name)).split("x");
            Block block = location.getWorld().getBlockAt(Integer.parseInt(xyz[0]),
                    Integer.parseInt(xyz[1]),
                    Integer.parseInt(xyz[2]));
            if (block.getType() == Material.HOPPER) {
                Hopper hopper = (Hopper) block.getState();
                String customName = hopper.getCustomName();
                if (customName == null) return;
                List<String> itemList = plugin.getChunkYml().getStringList(customName);
                for (Entity entity : entities) {
                    if (entity instanceof Item item) {
                        if (itemList.contains(item.getItemStack().getType().toString())) {
                            Inventory inventory = hopper.getInventory();
                            if (isInventoryFull(inventory)) {
                                inventory.addItem(item.getItemStack());
                                entity.remove();
                            } else {
                                entity.teleportAsync(hopper.getLocation().add(0.5, 1.1, 0.5));
                            }
                        }
                    }
                }
            } else {
                plugin.getDataYml().set(name, null);
                try {
                    plugin.getDataYml().save(plugin.getDataFile());
                } catch (IOException ignore) {}
            }
        });
    }
}
