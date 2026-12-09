package id.my.javrock.fish.trade;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Blast3x3Listener implements Listener {

    private final JavrockTradeAddon plugin;
    private final TradeConfigManager configManager;
    private final Set<UUID> activeBreakers = new HashSet<>();
    private BukkitTask expirationTask;

    public Blast3x3Listener(JavrockTradeAddon plugin, TradeConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public void startExpirationTask() {
        stopExpirationTask();
        long intervalSec = Math.max(5L, plugin.getConfig().getLong("blast-pickaxe.expire-check-interval-seconds", 30L));
        long intervalTicks = intervalSec * 20L;
        this.expirationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                purgeExpiredPickaxes(player);
            }
        }, 40L, intervalTicks);
    }

    public void restartExpirationTask() {
        startExpirationTask();
    }

    public void stopExpirationTask() {
        if (this.expirationTask != null) {
            this.expirationTask.cancel();
            this.expirationTask = null;
        }
    }

    public boolean purgeExpiredPickaxes(Player player) {
        boolean destroyed = false;

        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (configManager.isBlastPickaxeExpired(item)) {
                contents[i] = null;
                destroyed = true;
            }
        }
        if (destroyed) {
            player.getInventory().setContents(contents);
        }

        Inventory ender = player.getEnderChest();
        for (int i = 0; i < ender.getSize(); i++) {
            ItemStack item = ender.getItem(i);
            if (configManager.isBlastPickaxeExpired(item)) {
                ender.setItem(i, null);
                destroyed = true;
            }
        }

        ItemStack cursor = player.getItemOnCursor();
        if (configManager.isBlastPickaxeExpired(cursor)) {
            player.setItemOnCursor(null);
            destroyed = true;
        }

        if (destroyed) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 0.9f);
            player.sendMessage(plugin.formatMessage("blast-expired"));
        }
        return destroyed;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        purgeExpiredPickaxes(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item != null && configManager.isBlastPickaxeExpired(item)) {
            event.setCancelled(true);
            purgeExpiredPickaxes(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlastBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (activeBreakers.contains(uuid)) {
            return;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!configManager.isBlastPickaxe(tool)) {
            return;
        }

        if (configManager.isBlastPickaxeExpired(tool)) {
            event.setCancelled(true);
            purgeExpiredPickaxes(player);
            return;
        }

        Block center = event.getBlock();
        World world = center.getWorld();
        int radius = Math.max(1, plugin.getConfig().getInt("blast-pickaxe.blast-radius", 1));

        activeBreakers.add(uuid);
        try {
            int baseX = center.getX();
            int baseY = center.getY();
            int baseZ = center.getZ();

            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        Location loc = new Location(world, baseX + dx, baseY + dy, baseZ + dz);
                        Block target = world.getBlockAt(loc);
                        Material type = target.getType();
                        if (type == Material.AIR || type == Material.BEDROCK || type == Material.BARRIER
                                || type == Material.END_PORTAL_FRAME || type == Material.END_PORTAL
                                || type == Material.NETHER_PORTAL || type.getHardness() < 0) {
                            continue;
                        }
                        if (!target.isPreferredTool(tool)) {
                            continue;
                        }
                        BlockBreakEvent subEvent = new BlockBreakEvent(target, player);
                        Bukkit.getPluginManager().callEvent(subEvent);
                        if (!subEvent.isCancelled()) {
                            target.breakNaturally(tool, true);
                        }
                    }
                }
            }
        } finally {
            activeBreakers.remove(uuid);
        }
    }
}
```[cite: 45]

---

### `JavrockTradeAddon/src/main/java/id/my/javrock/fish/trade/CustomTradeManager.java`

```java
package id.my.javrock.fish.trade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class CustomTradeManager implements Listener {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private final JavrockTradeAddon plugin;
    private final TradeConfigManager configManager;
    private final NamespacedKey tradeCooldownKey;

    public CustomTradeManager(JavrockTradeAddon plugin, TradeConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.tradeCooldownKey = new NamespacedKey(plugin, "blast_trade_cooldown_until");
    }

    public void openTradeMenu(Player player) {
        String titleRaw = plugin.getConfig().getString("npc.title", "<gradient:#00F5D4:#7B2CBF>ᴘᴀɴᴅᴀɪ ᴘᴀɴᴄɪɴɢ ᴊᴀᴠʀᴏᴄᴋ</gradient>");
        Component title = MINI_MESSAGE.deserialize(titleRaw);
        Merchant merchant = Bukkit.createMerchant(title);
        merchant.setRecipes(buildAllRecipes());
        player.openMerchant(merchant, false);
    }

    public long getRemainingTradeCooldownMillis(Player player) {
        Long until = player.getPersistentDataContainer().get(tradeCooldownKey, PersistentDataType.LONG);
        if (until == null) {
            return 0L;
        }
        return Math.max(0L, until - System.currentTimeMillis());
    }

    public void setTradeCooldown(Player player) {
        long cdMillis = configManager.getTradeCooldownMillis();
        if (cdMillis > 0L) {
            player.getPersistentDataContainer().set(
                    tradeCooldownKey,
                    PersistentDataType.LONG,
                    System.currentTimeMillis() + cdMillis
            );
        }
    }

    public List<MerchantRecipe> buildAllRecipes() {
        List<MerchantRecipe> recipes = new ArrayList<>();
        int defaultMaxUses = Math.max(1, plugin.getConfig().getInt("npc.max-uses", 9999));

        if (plugin.getConfig().getBoolean("mutiara-to-bait.enabled", true)) {
            int mutiaraAmt = Math.max(1, plugin.getConfig().getInt("mutiara-to-bait.mutiara-amount", 2));
            int baitAmt = Math.max(1, plugin.getConfig().getInt("mutiara-to-bait.bait-amount", 10));

            ItemStack baitResult = configManager.createBaitItem(baitAmt);
            MerchantRecipe baitRecipe = new MerchantRecipe(baitResult, defaultMaxUses);
            baitRecipe.setExperienceReward(false);
            baitRecipe.addIngredient(configManager.createMutiaraItem(mutiaraAmt));
            recipes.add(baitRecipe);
        }

        ConfigurationSection blastSec = plugin.getConfig().getConfigurationSection("blast-pickaxe");
        if (blastSec != null) {
            ItemStack pickaxePreview = configManager.createBlastPickaxe(false);
            MerchantRecipe blastRecipe = new MerchantRecipe(pickaxePreview, defaultMaxUses);
            blastRecipe.setExperienceReward(false);

            ItemStack ing1 = buildIngredientFromSection(blastSec.getConfigurationSection("ingredient-1"));
            if (ing1 != null) {
                blastRecipe.addIngredient(ing1);
            }
            ItemStack ing2 = buildIngredientFromSection(blastSec.getConfigurationSection("ingredient-2"));
            if (ing2 != null) {
                blastRecipe.addIngredient(ing2);
            }
            if (!blastRecipe.getIngredients().isEmpty()) {
                recipes.add(blastRecipe);
            }
        }

        List> customTrades = plugin.getConfig().getMapList("custom-trades");
        for (Map<?, ?> rawMap : customTrades) {
            Object enabledObj = rawMap.get("enabled");
            if (enabledObj instanceof Boolean b && !b) {
                continue;
            }
            int maxUses = defaultMaxUses;
            if (rawMap.get("max-uses") instanceof Number num) {
                maxUses = Math.max(1, num.intValue());
            }

            ItemStack result = buildResultFromMap(rawMap.get("result"));
            if (result == null) {
                continue;
            }

            MerchantRecipe recipe = new MerchantRecipe(result, maxUses);
            recipe.setExperienceReward(false);

            ItemStack ing1 = buildIngredientFromMap(rawMap.get("ingredient-1"));
            if (ing1 != null) {
                recipe.addIngredient(ing1);
            }
            ItemStack ing2 = buildIngredientFromMap(rawMap.get("ingredient-2"));
            if (ing2 != null) {
                recipe.addIngredient(ing2);
            }

            if (!recipe.getIngredients().isEmpty()) {
                recipes.add(recipe);
            }
        }

        return recipes;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTradeResultTake(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getInventory().getType() != InventoryType.MERCHANT) {
            return;
        }
        if (event.getSlotType() != InventoryType.SlotType.RESULT) {
            return;
        }

        ItemStack resultItem = event.getCurrentItem();
        if (resultItem == null || !configManager.isBlastPickaxe(resultItem)) {
            return;
        }

        long remainingCd = getRemainingTradeCooldownMillis(player);
        if (remainingCd > 0L) {
            event.setCancelled(true);
            String msg = plugin.getConfig().getString(
                    "messages.blast-trade-cooldown",
                    "<red>Trade <gold>Blast 3x3 Pickaxe</gold> sedang cooldown! Tunggu <yellow>%remaining%</yellow> lagi.</red>"
            ).replace("%remaining%", configManager.formatDuration(remainingCd));
            String prefix = plugin.getConfig().getString("messages.prefix", "");
            player.sendMessage(MINI_MESSAGE.deserialize(prefix + msg));
            return;
        }

        configManager.stampBlastPickaxeExpiration(resultItem);
        if (event.getInventory() instanceof MerchantInventory merchantInv) {
            merchantInv.setItem(2, resultItem);
        }
        setTradeCooldown(player);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            ItemStack cursor = player.getItemOnCursor();
            if (configManager.isBlastPickaxe(cursor)) {
                configManager.stampBlastPickaxeExpiration(cursor);
            }
            for (ItemStack invItem : player.getInventory().getContents()) {
                if (configManager.isBlastPickaxe(invItem)) {
                    configManager.stampBlastPickaxeExpiration(invItem);
                }
            }
            String durationText = configManager.formatDuration(configManager.getBlastDurationMillis());
            String msg = plugin.getConfig().getString(
                    "messages.blast-obtained",
                    "<green>Kamu mendapatkan <gold>Blast 3x3 Pickaxe</gold>! Masa aktif: <yellow>%duration%</yellow> sebelum otomatis hancur.</green>"
            ).replace("%duration%", durationText);
            String prefix = plugin.getConfig().getString("messages.prefix", "");
            player.sendMessage(MINI_MESSAGE.deserialize(prefix + msg));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        });
    }

    private String getStringValue(Map<?, ?> map, String key, String def) {
        Object val = map.get(key);
        return val != null ? String.valueOf(val) : def;
    }

    private int getIntValue(Map<?, ?> map, String key, int def) {
        Object val = map.get(key);
        if (val instanceof Number num) {
            return num.intValue();
        }
        return def;
    }

    private boolean getBooleanValue(Map<?, ?> map, String key, boolean def) {
        Object val = map.get(key);
        if (val instanceof Boolean b) {
            return b;
        }
        return def;
    }

    private ItemStack buildIngredientFromSection(ConfigurationSection sec) {
        if (sec == null) return null;
        String type = sec.getString("type", "NONE").trim().toUpperCase();
        int amount = Math.max(1, sec.getInt("amount", 1));
        return switch (type) {
            case "NONE", "" -> null;
            case "MUTIARA_ARUS", "MUTIARA" -> configManager.createMutiaraItem(amount);
            case "ULTRA_RARE_FISH", "RARE_FISH" -> configManager.createUltraRareFishItem(sec.getString("fish
