private ItemStack buildIngredientFromSection(ConfigurationSection sec) {
        if (sec == null) return null;
        String type = sec.getString("type", "NONE").trim().toUpperCase();
        int amount = Math.max(1, sec.getInt("amount", 1));
        if (type.isEmpty() || "NONE".equals(type)) {
            return null;
        }
        if ("MUTIARA_ARUS".equals(type) || "MUTIARA".equals(type)) {
            return configManager.createMutiaraItem(amount);
        }
        if ("ULTRA_RARE_FISH".equals(type) || "RARE_FISH".equals(type)) {
            return configManager.createUltraRareFishItem(sec.getString("fish-key", ""), amount);
        }
        if ("BAIT".equals(type) || "UMPAN".equals(type)) {
            return configManager.createBaitItem(amount);
        }
        if ("MATERIAL".equals(type) || "ITEM".equals(type)) {
            return buildCustomMaterialItem(
                    sec.getString("material", "DIAMOND"),
                    sec.getString("name", ""),
                    List.of(),
                    amount,
                    false
            );
        }
        return null;
    }

    private ItemStack buildIngredientFromMap(Object rawObj) {
        if (!(rawObj instanceof Map<?, ?> map)) return null;
        String type = getStringValue(map, "type", "NONE").trim().toUpperCase();
        int amount = Math.max(1, getIntValue(map, "amount", 1));
        String fishKey = getStringValue(map, "fish-key", "");
        String materialName = getStringValue(map, "material", "DIAMOND");
        String customName = getStringValue(map, "name", "");

        if (type.isEmpty() || "NONE".equals(type)) {
            return null;
        }
        if ("MUTIARA_ARUS".equals(type) || "MUTIARA".equals(type)) {
            return configManager.createMutiaraItem(amount);
        }
        if ("ULTRA_RARE_FISH".equals(type) || "RARE_FISH".equals(type)) {
            return configManager.createUltraRareFishItem(fishKey, amount);
        }
        if ("BAIT".equals(type) || "UMPAN".equals(type)) {
            return configManager.createBaitItem(amount);
        }
        if ("MATERIAL".equals(type) || "ITEM".equals(type)) {
            return buildCustomMaterialItem(materialName, customName, List.of(), amount, false);
        }
        return null;
    }

    private ItemStack buildResultFromMap(Object rawObj) {
        if (!(rawObj instanceof Map<?, ?> map)) return null;
        String type = getStringValue(map, "type", "MATERIAL").trim().toUpperCase();
        int amount = Math.max(1, getIntValue(map, "amount", 1));
        String materialName = getStringValue(map, "material", "DIAMOND");
        String customName = getStringValue(map, "name", "");
        boolean glow = getBooleanValue(map, "enchanted-glow", false);

        List<String> loreLines = new ArrayList<>();
        Object loreObj = map.get("lore");
        if (loreObj instanceof List<?> list) {
            for (Object line : list) {
                if (line != null) {
                    loreLines.add(String.valueOf(line));
                }
            }
        }

        if ("BLAST_PICKAXE".equals(type) || "BLAST".equals(type)) {
            return configManager.createBlastPickaxe(false);
        }
        if ("BAIT".equals(type) || "UMPAN".equals(type)) {
            return configManager.createBaitItem(amount);
        }
        if ("MUTIARA_ARUS".equals(type) || "MUTIARA".equals(type)) {
            return configManager.createMutiaraItem(amount);
        }
        if ("ULTRA_RARE_FISH".equals(type) || "RARE_FISH".equals(type)) {
            return configManager.createUltraRareFishItem(getStringValue(map, "fish-key", ""), amount);
        }
        if ("MATERIAL".equals(type) || "ITEM".equals(type)) {
            return buildCustomMaterialItem(materialName, customName, loreLines, amount, glow);
        }
        return null;
    }
