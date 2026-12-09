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

        // 1. Tukar Mutiara Arus -> Umpan
        if (plugin.getConfig().getBoolean("mutiara-to-bait.enabled", true)) {
            int mutiaraAmt = Math.max(1, plugin.getConfig().getInt("mutiara-to-bait.mutiara-amount", 2));
            int baitAmt = Math.max(1, plugin.getConfig().getInt("mutiara-to-bait.bait-amount", 10));

            ItemStack baitResult = configManager.createBaitItem(baitAmt);
            MerchantRecipe baitRecipe = new MerchantRecipe(baitResult, defaultMaxUses);
            baitRecipe.setExperienceReward(false);
            baitRecipe.addIngredient(configManager.createMutiaraItem(mutiaraAmt));
            recipes.add(baitRecipe);
        }

        // 2. Tukar Ikan Terlangka Paling Sulit -> Blast 3x3 Pickaxe (dengan durasi aktif minimal 4 hari)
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

        // 3. Daftar Trade Kustom Bebas
        List<Map<?, ?>> customTrades = plugin.getConfig().getMapList("custom-trades");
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

        // Set stempel waktu kadaluarsa minimal 4 hari sejak item diambil dari slot trade
        configManager.stampBlastPickaxeExpiration(resultItem);
        if (event.getInventory() instanceof MerchantInventory merchantInv) {
            merchantInv.setItem(2, resultItem);
        }
        setTradeCooldown(player);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            // Pastikan item di cursor atau inventory ikut terstempel waktu hancurnya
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

    private ItemStack buildIngredientFromSection(ConfigurationSection sec) {
        if (sec == null) return null;
        String type = sec.getString("type", "NONE").trim().toUpperCase();
        int amount = Math.max(1, sec.getInt("amount", 1));
        return switch (type) {
            case "NONE", "" -> null;
            case "MUTIARA_ARUS", "MUTIARA" -> configManager.createMutiaraItem(amount);
            case "ULTRA_RARE_FISH", "RARE_FISH" -> configManager.createUltraRareFishItem(sec.getString("fish-key", ""), amount);
            case "BAIT", "UMPAN" -> configManager.createBaitItem(amount);
            case "MATERIAL", "ITEM" -> buildCustomMaterialItem(
                    sec.getString("material", "DIAMOND"),
                    sec.getString("name", ""),
                    List.of(),
                    amount,
                    false
            );
            default -> null;
        };
    }

    private ItemStack buildIngredientFromMap(Object rawObj) {
        if (!(rawObj instanceof Map<?, ?> map)) return null;
        String type = String.valueOf(map.getOrDefault("type", "NONE")).trim().toUpperCase();
        int amount = 1;
        if (map.get("amount") instanceof Number num) {
            amount = Math.max(1, num.intValue());
        }
        String fishKey = String.valueOf(map.getOrDefault("fish-key", ""));
        String materialName = String.valueOf(map.getOrDefault("material", "DIAMOND"));
        String customName = String.valueOf(map.getOrDefault("name", ""));

        return switch (type) {
            case "NONE", "" -> null;
            case "MUTIARA_ARUS", "MUTIARA" -> configManager.createMutiaraItem(amount);
            case "ULTRA_RARE_FISH", "RARE_FISH" -> configManager.createUltraRareFishItem(fishKey, amount);
            case "BAIT", "UMPAN" -> configManager.createBaitItem(amount);
            case "MATERIAL", "ITEM" -> buildCustomMaterialItem(materialName, customName, List.of(), amount, false);
            default -> null;
        };
    }

    private ItemStack buildResultFromMap(Object rawObj) {
        if (!(rawObj instanceof Map<?, ?> map)) return null;
        String type = String.valueOf(map.getOrDefault("type", "MATERIAL")).trim().toUpperCase();
        int amount = 1;
        if (map.get("amount") instanceof Number num) {
            amount = Math.max(1, num.intValue());
        }
        String materialName = String.valueOf(map.getOrDefault("material", "DIAMOND"));
        String customName = String.valueOf(map.getOrDefault("name", ""));
        boolean glow = map.get("enchanted-glow") instanceof Boolean b && b;

        List<String> loreLines = new ArrayList<>();
        if (map.get("lore") instanceof List<?> list) {
            for (Object line : list) {
                if (line != null) {
                    loreLines.add(String.valueOf(line));
                }
            }
        }

        return switch (type) {
            case "BLAST_PICKAXE", "BLAST" -> configManager.createBlastPickaxe(false);
            case "BAIT", "UMPAN" -> configManager.createBaitItem(amount);
            case "MUTIARA_ARUS", "MUTIARA" -> configManager.createMutiaraItem(amount);
            case "ULTRA_RARE_FISH", "RARE_FISH" -> configManager.createUltraRareFishItem(
                    String.valueOf(map.getOrDefault("fish-key", "")), amount
            );
            case "MATERIAL", "ITEM" -> buildCustomMaterialItem(materialName, customName, loreLines, amount, glow);
            default -> null;
        };
    }

    private ItemStack buildCustomMaterialItem(String materialName, String customName, List<String> loreLines, int amount, boolean glow) {
        Material mat = configManager.parseMaterial(materialName, Material.DIAMOND);
        ItemStack stack = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (customName != null && !customName.isBlank()) {
                meta.displayName(MINI_MESSAGE.deserialize(customName));
            }
            if (!loreLines.isEmpty()) {
                List<Component> loreComponents = new ArrayList<>();
                for (String line : loreLines) {
                    loreComponents.add(MINI_MESSAGE.deserialize(line));
                }
                meta.lore(loreComponents);
            }
            if (glow) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCatchUltraRareFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        if (!(event.getCaught() instanceof org.bukkit.entity.Item itemEntity)) {
            return;
        }
        ItemStack caughtStack = itemEntity.getItemStack();
        TradeConfigManager.UltraRareFishSpec spec = configManager.matchUltraRareFish(caughtStack);
        if (spec == null || spec.playerPoints() <= 0) {
            return;
        }

        Player player = event.getPlayer();
        int totalPoints = spec.playerPoints() * Math.max(1, caughtStack.getAmount());
        if (givePlayerPoints(player, totalPoints)) {
            String plainFishName = PlainTextComponentSerializer.plainText().serialize(MINI_MESSAGE.deserialize(spec.displayNameMini()));
            String msg = plugin.getConfig().getString(
                    "messages.sold-points",
                    "<green>Kamu mendapatkan <aqua>+%points% PlayerPoints</aqua> dari <white>%fish%</white>!</green>"
            ).replace("%fish%", plainFishName).replace("%points%", String.valueOf(totalPoints));
            String prefix = plugin.getConfig().getString("messages.prefix", "");
            player.sendMessage(MINI_MESSAGE.deserialize(prefix + msg));
        } else {
            player.sendMessage(plugin.formatMessage("no-playerpoints"));
        }
    }

    private boolean givePlayerPoints(Player player, int amount) {
        Plugin ppPlugin = Bukkit.getPluginManager().getPlugin("PlayerPoints");
        if (ppPlugin != null && ppPlugin.isEnabled()) {
            try {
                Method getApi = ppPlugin.getClass().getMethod("getAPI");
                Object api = getApi.invoke(ppPlugin);
                if (api != null) {
                    Method giveMethod = api.getClass().getMethod("give", java.util.UUID.class, int.class);
                    Object result = giveMethod.invoke(api, player.getUniqueId(), amount);
                    return !(result instanceof Boolean b) || b;
                }
            } catch (Exception ignored) {
            }
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "playerpoints give " + player.getName() + " " + amount);
        return true;
    }
}
