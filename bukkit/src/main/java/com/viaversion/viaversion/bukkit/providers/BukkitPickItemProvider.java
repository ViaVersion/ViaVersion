/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.bukkit.providers;

import com.viaversion.viaversion.ViaVersionPlugin;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.bukkit.platform.PaperViaInjector;
import com.viaversion.viaversion.bukkit.util.LegacyBlockToItem;
import com.viaversion.viaversion.protocols.v1_21_2to1_21_4.provider.PickItemProvider;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Skull;
import org.bukkit.block.data.type.TechnicalPiston;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.material.Directional;
import org.checkerframework.checker.nullness.qual.Nullable;

public class BukkitPickItemProvider extends PickItemProvider {
    private static final BlockToItem BLOCK_TO_ITEM = BlockToItem.build();
    private static final GetStorageContents GET_STORAGE_CONTENT = GetStorageContents.build();
    private static final SetInHand SET_IN_HAND = SetInHand.build();

    private static final boolean HAS_SPAWN_EGG_METHOD = PaperViaInjector.hasMethod(ItemFactory.class, Material.class, "getSpawnEgg", EntityType.class);
    private static final Method GET_SPAWN_EGG_ITEMSTACK_METHOD;
    private static final boolean HAS_BOAT_TYPE = PaperViaInjector.hasMethod(Boat.class, "getBoatType");
    private static final boolean HAS_WOOD_TYPE = PaperViaInjector.hasMethod(Boat.class, "getWoodType");
    private static final boolean HAS_OWNER_PROFILE = PaperViaInjector.hasMethod(Skull.class, "getOwnerProfile");
    // Entity type names (old and new) to the item vanilla picks, then its pre-1.13 name
    private static final Map<String, String[]> ENTITY_ITEMS = new HashMap<>();
    private static final Map<String, String> CLONE_ITEMS = new HashMap<>();

    private static final double BLOCK_RANGE = 4.5 + 1;
    private static final double BLOCK_RANGE_SQUARED = BLOCK_RANGE * BLOCK_RANGE;
    private static final double ENTITY_RANGE = 3 + 3;
    private final ViaVersionPlugin plugin;

    static {
        if (PaperViaInjector.hasMethod(ItemFactory.class, ItemStack.class, "getSpawnEgg", EntityType.class)) {
            try {
                GET_SPAWN_EGG_ITEMSTACK_METHOD = ItemFactory.class.getDeclaredMethod("getSpawnEgg", EntityType.class);
            } catch (final ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        } else {
            GET_SPAWN_EGG_ITEMSTACK_METHOD = null;
        }

        ENTITY_ITEMS.put("PAINTING", new String[]{"PAINTING"});
        ENTITY_ITEMS.put("ARMOR_STAND", new String[]{"ARMOR_STAND"});
        ENTITY_ITEMS.put("ENDER_CRYSTAL", new String[]{"END_CRYSTAL"});
        ENTITY_ITEMS.put("END_CRYSTAL", new String[]{"END_CRYSTAL"});
        ENTITY_ITEMS.put("LEASH_HITCH", new String[]{"LEAD", "LEASH"});
        ENTITY_ITEMS.put("LEASH_KNOT", new String[]{"LEAD"});
        ENTITY_ITEMS.put("MINECART", new String[]{"MINECART"});
        ENTITY_ITEMS.put("MINECART_MOB_SPAWNER", new String[]{"MINECART"});
        ENTITY_ITEMS.put("SPAWNER_MINECART", new String[]{"MINECART"});
        ENTITY_ITEMS.put("MINECART_CHEST", new String[]{"CHEST_MINECART", "STORAGE_MINECART"});
        ENTITY_ITEMS.put("CHEST_MINECART", new String[]{"CHEST_MINECART"});
        ENTITY_ITEMS.put("MINECART_FURNACE", new String[]{"FURNACE_MINECART", "POWERED_MINECART"});
        ENTITY_ITEMS.put("FURNACE_MINECART", new String[]{"FURNACE_MINECART"});
        ENTITY_ITEMS.put("MINECART_TNT", new String[]{"TNT_MINECART", "EXPLOSIVE_MINECART"});
        ENTITY_ITEMS.put("TNT_MINECART", new String[]{"TNT_MINECART"});
        ENTITY_ITEMS.put("MINECART_HOPPER", new String[]{"HOPPER_MINECART"});
        ENTITY_ITEMS.put("HOPPER_MINECART", new String[]{"HOPPER_MINECART"});
        ENTITY_ITEMS.put("MINECART_COMMAND", new String[]{"COMMAND_BLOCK_MINECART", "COMMAND_MINECART"});
        ENTITY_ITEMS.put("COMMAND_BLOCK_MINECART", new String[]{"COMMAND_BLOCK_MINECART"});

        CLONE_ITEMS.put("WHEAT", "WHEAT_SEEDS");
        CLONE_ITEMS.put("CARROTS", "CARROT");
        CLONE_ITEMS.put("POTATOES", "POTATO");
        CLONE_ITEMS.put("BEETROOTS", "BEETROOT_SEEDS");
        CLONE_ITEMS.put("COCOA", "COCOA_BEANS");
        CLONE_ITEMS.put("PUMPKIN_STEM", "PUMPKIN_SEEDS");
        CLONE_ITEMS.put("ATTACHED_PUMPKIN_STEM", "PUMPKIN_SEEDS");
        CLONE_ITEMS.put("MELON_STEM", "MELON_SEEDS");
        CLONE_ITEMS.put("ATTACHED_MELON_STEM", "MELON_SEEDS");
        CLONE_ITEMS.put("REDSTONE_WIRE", "REDSTONE");
        CLONE_ITEMS.put("TRIPWIRE", "STRING");
        CLONE_ITEMS.put("WATER_CAULDRON", "CAULDRON");
        CLONE_ITEMS.put("LAVA_CAULDRON", "CAULDRON");
        CLONE_ITEMS.put("POWDER_SNOW_CAULDRON", "CAULDRON");
        CLONE_ITEMS.put("POWDER_SNOW", "POWDER_SNOW_BUCKET");
        CLONE_ITEMS.put("SWEET_BERRY_BUSH", "SWEET_BERRIES");
        CLONE_ITEMS.put("CAVE_VINES", "GLOW_BERRIES");
        CLONE_ITEMS.put("CAVE_VINES_PLANT", "GLOW_BERRIES");
        CLONE_ITEMS.put("KELP_PLANT", "KELP");
        CLONE_ITEMS.put("WEEPING_VINES_PLANT", "WEEPING_VINES");
        CLONE_ITEMS.put("TWISTING_VINES_PLANT", "TWISTING_VINES");
        CLONE_ITEMS.put("BAMBOO_SAPLING", "BAMBOO");
        CLONE_ITEMS.put("TALL_SEAGRASS", "SEAGRASS");
        CLONE_ITEMS.put("BIG_DRIPLEAF_STEM", "BIG_DRIPLEAF");
    }

    public BukkitPickItemProvider(final ViaVersionPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void pickItemFromBlock(final UserConnection connection, final BlockPosition blockPosition, final boolean includeData) {
        final UUID uuid = connection.getProtocolInfo().getUuid();
        final Player player = plugin.getServer().getPlayer(uuid);
        if (player == null) {
            return;
        }

        plugin.runSyncFor(() -> {
            final Location playerLocation = player.getLocation();
            if (blockPosition.distanceFromCenterSquared(playerLocation.getX(), playerLocation.getY(), playerLocation.getZ()) > BLOCK_RANGE_SQUARED) {
                return;
            }

            final Block block = player.getWorld().getBlockAt(blockPosition.x(), blockPosition.y(), blockPosition.z());
            if (block.getType() == Material.AIR) {
                return;
            }

            final ItemStack item = BLOCK_TO_ITEM.apply(block, includeData && player.getGameMode() == GameMode.CREATIVE);
            if (item != null && item.getType() != Material.AIR) {
                pickItem(player, item);
            }
        }, player);
    }

    @Override
    public void pickItemFromEntity(final UserConnection connection, final int entityId, final boolean includeData) {
        final UUID uuid = connection.getProtocolInfo().getUuid();
        final Player player = plugin.getServer().getPlayer(uuid);
        if (player == null) {
            return;
        }

        plugin.runSyncFor(() -> {
            final Entity entity = player.getWorld().getNearbyEntities(player.getLocation(), ENTITY_RANGE, ENTITY_RANGE, ENTITY_RANGE).stream()
                .filter(e -> e.getEntityId() == entityId)
                .findAny()
                .orElse(null);
            if (entity == null) {
                return;
            }

            if (entity instanceof final ItemFrame itemFrame) {
                // The framed item, or the frame itself when empty
                final ItemStack item = itemFrame.getItem();
                pickItem(player, item.getType() != Material.AIR ? item : new ItemStack(Material.valueOf(entity.getType().name())));
                return;
            }

            final Material entityItem = entityItem(entity);
            if (entityItem != null) {
                pickItem(player, new ItemStack(entityItem));
                return;
            }

            if (!HAS_SPAWN_EGG_METHOD && GET_SPAWN_EGG_ITEMSTACK_METHOD == null) {
                return;
            }

            if (GET_SPAWN_EGG_ITEMSTACK_METHOD == null) {
                final Material spawnEggType = Bukkit.getItemFactory().getSpawnEgg(entity.getType());
                if (spawnEggType != null) {
                    pickItem(player, new ItemStack(spawnEggType, 1));
                }
                return;
            }

            try {
                final ItemStack spawnEggItem = (ItemStack) GET_SPAWN_EGG_ITEMSTACK_METHOD.invoke(Bukkit.getItemFactory(), entity.getType());
                if (spawnEggItem != null) {
                    pickItem(player, spawnEggItem);
                }
            } catch (final ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }, player);
    }

    private static @Nullable Material entityItem(final Entity entity) {
        final String type = entity.getType().name();
        if (!(entity instanceof final Boat boat)) {
            final String[] items = ENTITY_ITEMS.get(type);
            return items != null ? material(items) : null;
        }

        // 1.21.2+ has an entity type per boat
        final Material typeItem = type.equals("BOAT") ? null : material(type);
        if (typeItem != null) {
            return typeItem;
        }

        final String wood;
        if (HAS_BOAT_TYPE) {
            wood = boat.getBoatType().name();
        } else if (HAS_WOOD_TYPE) {
            final String species = boat.getWoodType().name();
            wood = species.equals("GENERIC") ? "OAK" : species.equals("REDWOOD") ? "SPRUCE" : species;
        } else {
            wood = "OAK";
        }

        final boolean chest = type.equals("CHEST_BOAT");
        if (wood.equals("BAMBOO")) {
            return material(chest ? "BAMBOO_CHEST_RAFT" : "BAMBOO_RAFT");
        }
        return material(wood + (chest ? "_CHEST_BOAT" : "_BOAT"), wood.equals("OAK") ? "BOAT" : "BOAT_" + wood);
    }

    private static @Nullable Material material(final String... names) {
        for (final String name : names) {
            final Material material = Material.getMaterial(name);
            if (material != null) {
                return material;
            }
        }
        return null;
    }

    private void pickItem(final Player player, final ItemStack item) {
        // Find matching item
        final PlayerInventory inventory = player.getInventory();
        // Prior to getStorageContents, getContents worked the same (it ignored armor)
        final ItemStack[] contents = GET_STORAGE_CONTENT.apply(inventory);
        int sourceSlot = -1;
        for (int i = 0; i < contents.length; i++) {
            final ItemStack content = contents[i];
            if (content == null || !content.isSimilar(item)) {
                continue;
            }

            sourceSlot = i;
            break;
        }

        if (sourceSlot != -1) {
            moveToHotbar(inventory, sourceSlot, contents);
        } else if (player.getGameMode() == GameMode.CREATIVE) {
            spawnItem(item, inventory, contents);
        }
    }

    private void spawnItem(final ItemStack item, final PlayerInventory inventory, final ItemStack[] contents) {
        final int targetSlot = findEmptyHotbarSlot(inventory, inventory.getHeldItemSlot());
        inventory.setHeldItemSlot(targetSlot);
        final ItemStack heldItem = inventory.getItem(targetSlot);
        int emptySlot = targetSlot;
        if (heldItem != null && heldItem.getType() != Material.AIR) {
            // Swap to the first free slot in the inventory, else add it to the current hotbar slot
            for (int i = 0; i < contents.length; i++) {
                if (contents[i] == null || contents[i].getType() == Material.AIR) {
                    emptySlot = i;
                    break;
                }
            }
        }

        inventory.setItem(emptySlot, heldItem);
        SET_IN_HAND.apply(inventory, item);
    }

    private void moveToHotbar(final PlayerInventory inventory, final int sourceSlot, final ItemStack[] contents) {
        if (sourceSlot < 9) {
            inventory.setHeldItemSlot(sourceSlot);
            return;
        }

        final int heldSlot = inventory.getHeldItemSlot();
        final int targetSlot = findEmptyHotbarSlot(inventory, heldSlot);
        inventory.setHeldItemSlot(targetSlot);
        final ItemStack heldItem = inventory.getItem(targetSlot);
        SET_IN_HAND.apply(inventory, contents[sourceSlot]);
        inventory.setItem(sourceSlot, heldItem);
    }

    private int findEmptyHotbarSlot(final PlayerInventory inventory, final int heldSlot) {
        for (int i = 0; i < 9; i++) {
            final ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() == Material.AIR) {
                return i;
            }
        }
        return heldSlot;
    }

    @FunctionalInterface
    private interface BlockToItem {
        ItemStack apply(final Block block, final boolean includeData);

        static BlockToItem build() {
            if (PaperViaInjector.hasMethod("org.bukkit.block.data.BlockData", "getPlacementMaterial")) {
                return (block, includeData) -> {
                    final String cloneItem = cloneItem(block);
                    final Material type = cloneItem != null ? Material.getMaterial(cloneItem) : block.getBlockData().getPlacementMaterial();
                    if (type == null) {
                        return null;
                    }

                    final ItemStack item = new ItemStack(type, 1);
                    addBannerPatterns(block, item);
                    if (includeData) {
                        addBlockState(block, item);
                    }
                    return item;
                };
            }

            final ProtocolVersion version = Via.getAPI().getServerVersion().lowestSupportedProtocolVersion();
            if (version.equalTo(ProtocolVersion.v1_8)) {
                final LegacyBlockToItem legacy = LegacyBlockToItem.getInstance();
                return legacy != null ? (block, includeData) -> legacy.blockToItem(block) : (b, i) -> null;
            } else if (PaperViaInjector.hasMethod(Material.class, "isItem")) {
                return (block, includeData) -> {
                    Material type = block.getType();
                    if (version.newerThanOrEqualTo(ProtocolVersion.v1_13)) {
                        final String cloneItem = cloneItem(block);
                        if (cloneItem != null) {
                            type = Material.getMaterial(cloneItem);
                        } else if (!type.isItem()) {
                            // Wall signs, torches, banners, heads and coral fans pick their standing item
                            type = Material.getMaterial(type.name().replace("WALL_", ""));
                        }
                    } else {
                        final String name = type.name();
                        if (name.equals("SIGN_POST") || name.equals("WALL_SIGN")) {
                            type = Material.getMaterial("SIGN");
                        } else if (name.startsWith("HUGE_MUSHROOM_")) {
                            type = Material.getMaterial(name.equals("HUGE_MUSHROOM_1") ? "BROWN_MUSHROOM" : "RED_MUSHROOM");
                        } else if (name.equals("STANDING_BANNER") || name.equals("WALL_BANNER")) {
                            final ItemStack item = new ItemStack(Material.getMaterial("BANNER"), 1, ((Banner) block.getState()).getBaseColor().getDyeData());
                            addBannerPatterns(block, item);
                            return item;
                        }
                    }
                    if (type == null || !type.isItem()) {
                        return null;
                    }
                    if (version.olderThan(ProtocolVersion.v1_13)) {
                        return new ItemStack(type, 1, legacyDamage(block, type));
                    }

                    final ItemStack item = new ItemStack(type);
                    addBannerPatterns(block, item);
                    if (includeData) {
                        addBlockState(block, item);
                    }
                    return item;
                };
            } else {
                return (block, includeData) -> null;
            }
        }

        // The block data also holds facing, growth or power, the picked item only the variant
        private static short legacyDamage(final Block block, final Material type) {
            final byte data = block.getData();
            switch (block.getType().name()) {
                case "DIRT", "LONG_GRASS", "MONSTER_EGGS", "STAINED_GLASS", "STAINED_GLASS_PANE" -> {
                    return data;
                }
                case "LEAVES", "LEAVES_2" -> {
                    return (short) (data & 3);
                }
                case "DOUBLE_PLANT" -> {
                    if ((data & 8) == 0) {
                        return data;
                    }
                    // Only the lower half holds the variant
                    final Block lower = block.getRelative(BlockFace.DOWN);
                    return lower.getType() == block.getType() ? lower.getData() : 0;
                }
            }
            if (type.getNewData(data) instanceof Directional) {
                return 0;
            }
            // Every other variant is the damage the block drops with
            for (final ItemStack drop : block.getDrops()) {
                if (drop.getType() == type) {
                    return drop.getDurability();
                }
            }
            return 0;
        }

        // Vanilla's getCloneItemStack overrides, and items placing more than one block (Block#asItem)
        private static @Nullable String cloneItem(final Block block) {
            final String name = block.getType().name();
            if (name.startsWith("POTTED_")) {
                final String plant = name.substring("POTTED_".length());
                return plant.endsWith("AZALEA_BUSH") ? plant.substring(0, plant.length() - "_BUSH".length()) : plant;
            } else if (name.endsWith("CANDLE_CAKE")) {
                return "CAKE";
            } else if (name.equals("PISTON_HEAD")) {
                return ((TechnicalPiston) block.getBlockData()).getType() == TechnicalPiston.Type.STICKY ? "STICKY_PISTON" : "PISTON";
            }
            return CLONE_ITEMS.get(name);
        }

        private static void addBlockState(final Block block, final ItemStack item) {
            final BlockState state = block.getState();
            if (item.getItemMeta() instanceof final BlockStateMeta blockStateMeta) {
                blockStateMeta.setBlockState(state);
                item.setItemMeta(blockStateMeta);
            } else if (HAS_OWNER_PROFILE && state instanceof final Skull skull && item.getItemMeta() instanceof final SkullMeta skullMeta) {
                skullMeta.setOwnerProfile(skull.getOwnerProfile());
                item.setItemMeta(skullMeta);
            }
        }

        private static void addBannerPatterns(final Block block, final ItemStack item) {
            if (item.getItemMeta() instanceof final BannerMeta bannerMeta && block.getState() instanceof final Banner banner && banner.numberOfPatterns() != 0) {
                bannerMeta.setPatterns(banner.getPatterns());
                item.setItemMeta(bannerMeta);
            }
        }
    }

    @FunctionalInterface
    private interface GetStorageContents {
        ItemStack[] apply(final PlayerInventory inv);

        static GetStorageContents build() {
            if (PaperViaInjector.hasMethod(Inventory.class, "getStorageContents")) {
                return Inventory::getStorageContents;
            } else {
                return Inventory::getContents;
            }
        }

    }

    @FunctionalInterface
    private interface SetInHand {
        void apply(final PlayerInventory inv, final ItemStack stack);

        @SuppressWarnings("deprecation")
        static SetInHand build() {
            if (PaperViaInjector.hasMethod(PlayerInventory.class, "setItemInMainHand")) {
                return PlayerInventory::setItemInMainHand;
            } else {
                return PlayerInventory::setItemInHand;
            }
        }
    }
}
