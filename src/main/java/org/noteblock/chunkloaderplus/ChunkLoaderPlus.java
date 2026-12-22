package org.noteblock.chunkloaderplus;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * ChunkLoaderPlus - 让盔甲架和掉落物加载区块
 *
 * 盔甲架: 所在 1 个区块, 永久(重启恢复), 不参与 max-chunks 上限
 * 物品:   (2*radius+1)^2 个区块, 默认 3×3; 超过 ticket-timeout-seconds 无更新则卸载
 * 上限:   物品区块达到 max-chunks 时, 随机卸载一个物品区块给新区块腾位置
 *         玩家自己加载的区块不归本插件管, 不参与上限
 */
public class ChunkLoaderPlus extends JavaPlugin {

    private static final String SEP = ":";

    /** 物品区块: key -> 最后看到时间 */
    private final Map<String, Long> itemChunks = new ConcurrentHashMap<>();
    /** 盔甲架区块(永久): key */
    private final Set<String> armorChunks = ConcurrentHashMap.newKeySet();
    /** 盔甲架区块加入时间: key -> 时间(启动保护, 30秒内不清理) */
    private final Map<String, Long> armorChunkAddedAt = new ConcurrentHashMap<>();

    private int maxChunks = 512;
    private long timeoutMillis = 10_000L;
    private boolean itemEnabled = true;
    private boolean armorEnabled = true;
    private boolean armorPersist = true;
    private boolean armorCleanupEnabled = true;
    private long armorCleanupGraceMillis = 60_000L;
    private int itemRadius = 1;
    private long initialScanDelayTicks = 200L;
    private long scanIntervalTicks = 100L;
    private long cleanupIntervalTicks = 20L;
    private String itemEvictPolicy = "random";
    private boolean verbose = false;

    private File armorFile;
    private YamlConfiguration armorConfig;
    private long evictedTotal = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadConfig();
        loadArmorChunks();
        // 首次扫描延迟可配置，默认 200 tick（10 秒），给世界/区块加载留时间
        Bukkit.getScheduler().runTaskTimer(this, this::scan, Math.max(0L, initialScanDelayTicks), scanIntervalTicks);
        Bukkit.getScheduler().runTaskTimer(this, this::cleanup, cleanupIntervalTicks, cleanupIntervalTicks);
        getLogger().info("ChunkLoaderPlus 已启用 (物品上限 " + maxChunks
                + " 区块, 超时 " + (timeoutMillis / 1000) + "s, 盔甲架区块 "
                + armorChunks.size() + " 个)" + " - enabled");
    }

    @Override
    public void onDisable() {
        for (String key : new ArrayList<>(itemChunks.keySet())) {
            removeTicket(key);
        }
        for (String key : new ArrayList<>(armorChunks)) {
            removeTicket(key);
        }
        // 必须先保存再清空, 否则会把记录写成空文件
        saveArmorChunks();
        itemChunks.clear();
        armorChunks.clear();
        getLogger().info("ChunkLoaderPlus 已关闭" + " - disabled");
    }

    // ------------------------------------------------------------------
    // 配置 / 数据
    // ------------------------------------------------------------------
    private void loadConfig() {
        reloadConfig();
        maxChunks = Math.max(9, getConfig().getInt("max-chunks", 512));
        timeoutMillis = Math.max(1000L, getConfig().getLong("ticket-timeout-seconds", 10) * 1000L);
        itemEnabled = getConfig().getBoolean("item.enabled", true);
        armorEnabled = getConfig().getBoolean("armor-stand.enabled", true);
        armorPersist = getConfig().getBoolean("armor-stand.persist", true);
        armorCleanupEnabled = getConfig().getBoolean("armor-stand.cleanup-enabled", true);
        armorCleanupGraceMillis = Math.max(0L, getConfig().getLong("armor-stand.cleanup-grace-seconds", 60L) * 1000L);
        itemRadius = Math.max(0, Math.min(3, getConfig().getInt("item.radius", 1)));
        initialScanDelayTicks = Math.max(0L, getConfig().getLong("initial-scan-delay-ticks", 200L));
        scanIntervalTicks = Math.max(20L, getConfig().getLong("scan-interval-ticks", 100));
        cleanupIntervalTicks = Math.max(20L, getConfig().getLong("cleanup-interval-ticks", 20));
        itemEvictPolicy = getConfig().getString("item.evict-policy", "random");
        if (itemEvictPolicy == null) {
            itemEvictPolicy = "random";
        }
        itemEvictPolicy = itemEvictPolicy.trim().toLowerCase(Locale.ROOT);
        if (!"oldest".equals(itemEvictPolicy) && !"random".equals(itemEvictPolicy)) {
            itemEvictPolicy = "random";
        }
        verbose = getConfig().getBoolean("verbose", false);
    }

    private void loadArmorChunks() {
        armorFile = new File(getDataFolder(), "armor-stands.yml");
        if (!armorPersist) {
            return;
        }
        if (!armorFile.exists()) {
            try {
                if (armorFile.getParentFile() != null) {
                    armorFile.getParentFile().mkdirs();
                }
                armorFile.createNewFile();
            } catch (IOException e) {
                getLogger().warning("无法创建 armor-stands.yml: " + e.getMessage() + " - failed to create file");
            }
        }
        armorConfig = YamlConfiguration.loadConfiguration(armorFile);
        for (String s : armorConfig.getStringList("chunks")) {
            if (s == null || s.trim().isEmpty()) continue;
            String key = s.trim();
            armorChunks.add(key);
            String[] p = key.split(SEP);
            if (p.length < 3) continue;
            World w = Bukkit.getWorld(p[0]);
            if (w == null) continue;
            try {
                w.addPluginChunkTicket(Integer.parseInt(p[1]), Integer.parseInt(p[2]), this);
                armorChunkAddedAt.put(key, System.currentTimeMillis());
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void saveArmorChunks() {
        if (!armorPersist || armorConfig == null || armorFile == null) {
            return;
        }
        armorConfig.set("chunks", new ArrayList<>(armorChunks));
        try {
            armorConfig.save(armorFile);
        } catch (IOException e) {
            getLogger().warning("无法保存 armor-stands.yml: " + e.getMessage() + " - failed to save file");
        }
    }

    // ------------------------------------------------------------------
    // 扫描
    // ------------------------------------------------------------------
    private void scan() {
        if (!itemEnabled && !armorEnabled) return;
        long now = System.currentTimeMillis();
        Set<String> seenStandChunks = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (Entity entity : chunk.getEntities()) {
                    if (entity instanceof Item) {
                        if (itemEnabled) {
                            markItem(world, chunk.getX(), chunk.getZ(), now);
                        }
                    } else if (entity instanceof ArmorStand) {
                        if (armorEnabled) {
                            String key = chunkKey(world, chunk.getX(), chunk.getZ());
                            seenStandChunks.add(key);
                            if (armorChunks.add(key)) {
                                world.addPluginChunkTicket(chunk.getX(), chunk.getZ(), this);
                                itemChunks.remove(key);
                                armorChunkAddedAt.put(key, System.currentTimeMillis());
                                saveArmorChunks();
                                if (verbose) {
                                    getLogger().info("记录盔甲架常加载区块: " + key + " - armor stand chunk force-loaded");
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!armorEnabled || !armorPersist || !armorCleanupEnabled) return;
        // 清理: 已加载但已无盔甲架的区块; 未加载的区块保留记录(无法确认)
        List<String> removed = new ArrayList<>();
        for (String key : new ArrayList<>(armorChunks)) {
            if (seenStandChunks.contains(key)) continue;
            String[] p = key.split(SEP);
            if (p.length < 3) {
                removed.add(key);
                continue;
            }
            World w = Bukkit.getWorld(p[0]);
            if (w == null) continue;
            Long addedAt = armorChunkAddedAt.get(key);
            if (addedAt != null && System.currentTimeMillis() - addedAt < armorCleanupGraceMillis) {
                continue; // 刚加入/刚启动，给配置的保护期
            }
            try {
                int cx = Integer.parseInt(p[1]);
                int cz = Integer.parseInt(p[2]);
                if (!w.isChunkLoaded(cx, cz)) {
                    continue; // 区块未加载, 无法确认, 保留
                }
                removed.add(key);
            } catch (NumberFormatException ignored) {
            }
        }
        for (String key : removed) {
            armorChunks.remove(key);
            removeTicket(key);
            if (verbose) {
                getLogger().info("盔甲架消失, 释放区块: " + key + " - armor stand gone, chunk released");
            }
        }
        if (!removed.isEmpty()) {
            saveArmorChunks();
        }
    }

    private void markItem(World world, int cx, int cz, long now) {
        for (int dx = -itemRadius; dx <= itemRadius; dx++) {
            for (int dz = -itemRadius; dz <= itemRadius; dz++) {
                addItemChunk(world, cx + dx, cz + dz, now);
            }
        }
    }

    // ------------------------------------------------------------------
    // ticket 管理
    // ------------------------------------------------------------------
    private void addItemChunk(World world, int cx, int cz, long now) {
        String key = chunkKey(world, cx, cz);
        if (armorChunks.contains(key)) {
            return; // 盔甲架区块已永久加载
        }
        Long last = itemChunks.get(key);
        if (last != null) {
            itemChunks.put(key, now);
            return;
        }
        if (itemChunks.size() >= maxChunks) {
            evictItemChunk();
            if (itemChunks.size() >= maxChunks) {
                return;
            }
        }
        world.addPluginChunkTicket(cx, cz, this);
        itemChunks.put(key, now);
    }

    private void evictItemChunk() {
        if (itemChunks.isEmpty()) return;
        String victim;
        if ("oldest".equals(itemEvictPolicy)) {
            victim = null;
            long oldest = Long.MAX_VALUE;
            for (Map.Entry<String, Long> entry : itemChunks.entrySet()) {
                if (entry.getValue() < oldest) {
                    oldest = entry.getValue();
                    victim = entry.getKey();
                }
            }
            if (victim == null) return;
        } else {
            List<String> keys = new ArrayList<>(itemChunks.keySet());
            victim = keys.get(ThreadLocalRandom.current().nextInt(keys.size()));
        }
        itemChunks.remove(victim);
        removeTicket(victim);
        evictedTotal++;
        if (verbose) {
            getLogger().info("上限已满，按策略(" + itemEvictPolicy + ")卸载: " + victim + " - chunk limit reached, unloading");
        }
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        List<String> expired = new ArrayList<>();
        for (Map.Entry<String, Long> e : itemChunks.entrySet()) {
            if (now - e.getValue() > timeoutMillis) {
                expired.add(e.getKey());
            }
        }
        for (String key : expired) {
            itemChunks.remove(key);
            removeTicket(key);
        }
    }

    private void removeTicket(String key) {
        String[] p = key.split(SEP);
        if (p.length < 3) return;
        World w = Bukkit.getWorld(p[0]);
        if (w == null) return;
        try {
            w.removePluginChunkTicket(Integer.parseInt(p[1]), Integer.parseInt(p[2]), this);
        } catch (NumberFormatException ignored) {
        }
    }

    private static String chunkKey(World world, int cx, int cz) {
        return world.getName() + SEP + cx + SEP + cz;
    }

    // ------------------------------------------------------------------
    // 命令
    // ------------------------------------------------------------------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("chunkloaderplus.admin")) {
            sender.sendMessage("§c你没有权限。");
            return true;
        }
        if (args.length == 0) {
            sendStatus(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status":
                sendStatus(sender);
                return true;
            case "reload":
                loadConfig();
                sender.sendMessage("§a配置已重载 (上限 " + maxChunks + ", 超时 "
                        + (timeoutMillis / 1000) + "s)");
                return true;
            case "limit": {
                if (args.length < 2) {
                    sender.sendMessage("§c用法: /" + label + " limit <数量>");
                    return true;
                }
                try {
                    int n = Integer.parseInt(args[1]);
                    if (n < 9) {
                        sender.sendMessage("§c上限至少为 9");
                        return true;
                    }
                    maxChunks = n;
                    getConfig().set("max-chunks", n);
                    saveConfig();
                    sender.sendMessage("§a上限已设为 " + n + " 区块");
                } catch (NumberFormatException e) {
                    sender.sendMessage("§c数量必须是整数");
                }
                return true;
            }
            case "armorstand":
            case "armor": {
                if (args.length < 2) {
                    sender.sendMessage("§c用法: /" + label + " armorstand <list|clear>");
                    return true;
                }
                if (args[1].equalsIgnoreCase("list")) {
                    sender.sendMessage("§6盔甲架常加载区块 (" + armorChunks.size() + " 个):");
                    for (String key : armorChunks) {
                        sender.sendMessage("§7 - " + key);
                    }
                } else if (args[1].equalsIgnoreCase("clear")) {
                    int n = armorChunks.size();
                    for (String key : new ArrayList<>(armorChunks)) {
                        removeTicket(key);
                    }
                    armorChunks.clear();
                    saveArmorChunks();
                    sender.sendMessage("§a已清除 " + n + " 个盔甲架区块");
                } else {
                    sender.sendMessage("§c用法: /" + label + " armorstand <list|clear>");
                }
                return true;
            }
            default:
                sender.sendMessage("§6用法: /" + label + " <status|reload|limit|armorstand>");
                return true;
        }
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage("§6===== ChunkLoaderPlus =====");
        sender.sendMessage("§7物品区块: §f" + itemChunks.size() + " §7/ §f" + maxChunks);
        sender.sendMessage("§7盔甲架区块: §f" + armorChunks.size() + " §7(不占上限)");
        sender.sendMessage("§7超时: §f" + (timeoutMillis / 1000) + "s");
        sender.sendMessage("§7累计随机卸载: §f" + evictedTotal);
    }
}
