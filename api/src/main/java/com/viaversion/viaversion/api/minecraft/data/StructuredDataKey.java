/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.viaversion.viaversion.api.minecraft.data;

import com.google.common.base.Preconditions;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.minecraft.EitherHolder;
import com.viaversion.viaversion.api.minecraft.GameProfile;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.PaintingVariant;
import com.viaversion.viaversion.api.minecraft.RegistryKey;
import com.viaversion.viaversion.api.minecraft.ResolvableProfile;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys1_20_5;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys1_21_11;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys1_21_2;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys1_21_5;
import com.viaversion.viaversion.api.minecraft.data.version.VersionedStructuredDataKeys;
import com.viaversion.viaversion.api.minecraft.item.data.AdventureModePredicate;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ArmorTrim1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ArmorTrim26_3;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ArmorTrimMaterial1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ArmorTrimMaterial26_3;
import com.viaversion.viaversion.api.minecraft.item.data.AttackRange;
import com.viaversion.viaversion.api.minecraft.item.data.AttributeModifiers1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.AttributeModifiers1_21;
import com.viaversion.viaversion.api.minecraft.item.data.BannerPatternLayer;
import com.viaversion.viaversion.api.minecraft.item.data.Bee;
import com.viaversion.viaversion.api.minecraft.item.data.BlockEntityData;
import com.viaversion.viaversion.api.minecraft.item.data.BlockStateProperties;
import com.viaversion.viaversion.api.minecraft.item.data.BlocksAttacks;
import com.viaversion.viaversion.api.minecraft.item.data.BreakSound;
import com.viaversion.viaversion.api.minecraft.item.data.BrewingFuel;
import com.viaversion.viaversion.api.minecraft.item.data.Compostable;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.CookingFuel;
import com.viaversion.viaversion.api.minecraft.item.data.CustomModelData1_21_4;
import com.viaversion.viaversion.api.minecraft.item.data.DamageResistant1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.DamageResistant26_1;
import com.viaversion.viaversion.api.minecraft.item.data.DeathProtection;
import com.viaversion.viaversion.api.minecraft.item.data.DebugStickState;
import com.viaversion.viaversion.api.minecraft.item.data.DyedColor;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantable;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.api.minecraft.item.data.EntityData;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.FireworkExplosion;
import com.viaversion.viaversion.api.minecraft.item.data.Fireworks;
import com.viaversion.viaversion.api.minecraft.item.data.FoodProperties1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.FoodProperties1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.Instrument1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.Instrument1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.ItemModel;
import com.viaversion.viaversion.api.minecraft.item.data.JukeboxPlayable;
import com.viaversion.viaversion.api.minecraft.item.data.JukeboxPlayable.JukeboxSong;
import com.viaversion.viaversion.api.minecraft.item.data.KineticWeapon;
import com.viaversion.viaversion.api.minecraft.item.data.LockCode;
import com.viaversion.viaversion.api.minecraft.item.data.LodestoneTracker;
import com.viaversion.viaversion.api.minecraft.item.data.MobVisibility;
import com.viaversion.viaversion.api.minecraft.item.data.PiercingWeapon;
import com.viaversion.viaversion.api.minecraft.item.data.PotDecorations1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.api.minecraft.item.data.ProvidesBannerPatterns;
import com.viaversion.viaversion.api.minecraft.item.data.trim.ProvidesTrimMaterial1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.Repairable;
import com.viaversion.viaversion.api.minecraft.item.data.SignText;
import com.viaversion.viaversion.api.minecraft.item.data.SuspiciousStewEffect;
import com.viaversion.viaversion.api.minecraft.item.data.SwingAnimation;
import com.viaversion.viaversion.api.minecraft.item.data.ToolProperties;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.TropicalFishPattern;
import com.viaversion.viaversion.api.minecraft.item.data.Unbreakable;
import com.viaversion.viaversion.api.minecraft.item.data.UseCooldown;
import com.viaversion.viaversion.api.minecraft.item.data.UseEffects;
import com.viaversion.viaversion.api.minecraft.item.data.VillagerFood;
import com.viaversion.viaversion.api.minecraft.item.data.Weapon;
import com.viaversion.viaversion.api.minecraft.item.data.WritableBook;
import com.viaversion.viaversion.api.minecraft.item.data.WrittenBook;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.ArrayType;
import com.viaversion.viaversion.api.type.types.misc.SynchronizedRegistryEitherType;
import com.viaversion.viaversion.api.type.types.misc.SynchronizedRegistryValueType;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.util.Either;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.Unit;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Holds data component keys.
 *
 * @param identifier string identifier
 * @param type       data type
 * @param <T>        data type
 * @see VersionedTypes
 */
public record StructuredDataKey<T>(String identifier, Type<T> type) {

    private static final Map<String, NavigableMap<ProtocolVersion, StructuredDataKey<?>>> KEYS = new HashMap<>();

    public static final StructuredDataKey<CompoundTag> CUSTOM_DATA = register("custom_data", Types.COMPOUND_TAG);
    public static final StructuredDataKey<Integer> MAX_STACK_SIZE = register("max_stack_size", Types.VAR_INT);
    public static final StructuredDataKey<Integer> MAX_DAMAGE = register("max_damage", Types.VAR_INT);
    public static final StructuredDataKey<Integer> DAMAGE = register("damage", Types.VAR_INT);
    public static final StructuredDataKey<Unbreakable> UNBREAKABLE1_20_5 = register("unbreakable", Unbreakable.TYPE);
    public static final StructuredDataKey<UseEffects> USE_EFFECTS = register("use_effects", UseEffects.TYPE);
    public static final StructuredDataKey<Unit> UNBREAKABLE1_21_5 = register("unbreakable", Types.EMPTY, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Tag> CUSTOM_NAME = register("custom_name", Types.TEXT_COMPONENT_TAG);
    public static final StructuredDataKey<Float> MINIMUM_ATTACK_CHARGE = register("minimum_attack_charge", Types.FLOAT);
    public static final StructuredDataKey<Either<Integer, String>> DAMAGE_TYPE1_21_11 = register("damage_type", new SynchronizedRegistryEitherType(RegistryKey.of("damage_type")));
    public static final StructuredDataKey<Integer> DAMAGE_TYPE26_1 = register("damage_type", new SynchronizedRegistryValueType(RegistryKey.of("damage_type")), ProtocolVersion.v26_1);
    public static final StructuredDataKey<Tag> ITEM_NAME = register("item_name", Types.TEXT_COMPONENT_TAG);
    public static final StructuredDataKey<ItemModel> ITEM_MODEL = register("item_model", ItemModel.TYPE);
    public static final StructuredDataKey<Tag[]> LORE = register("lore", new ArrayType<>(Types.TEXT_COMPONENT_TAG, 256));
    public static final StructuredDataKey<Integer> RARITY = register("rarity", EnumTypes.RARITY);
    public static final StructuredDataKey<Enchantments> ENCHANTMENTS1_20_5 = register("enchantments", Enchantments.TYPE1_20_5);
    public static final StructuredDataKey<Enchantments> ENCHANTMENTS1_21_5 = register("enchantments", Enchantments.TYPE1_21_5, ProtocolVersion.v1_21_5);
    // 1.21.5+ predicates are in their own key classes
    public static final StructuredDataKey<AdventureModePredicate> CAN_PLACE_ON1_20_5 = register("can_place_on", AdventureModePredicate.TYPE1_20_5);
    public static final StructuredDataKey<AdventureModePredicate> CAN_BREAK1_20_5 = register("can_break", AdventureModePredicate.TYPE1_20_5);
    public static final StructuredDataKey<AttributeModifiers1_20_5> ATTRIBUTE_MODIFIERS1_20_5 = register("attribute_modifiers", AttributeModifiers1_20_5.TYPE);
    public static final StructuredDataKey<AttributeModifiers1_21> ATTRIBUTE_MODIFIERS1_21 = register("attribute_modifiers", AttributeModifiers1_21.TYPE1_21, ProtocolVersion.v1_21);
    public static final StructuredDataKey<AttributeModifiers1_21> ATTRIBUTE_MODIFIERS1_21_5 = register("attribute_modifiers", AttributeModifiers1_21.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<AttributeModifiers1_21> ATTRIBUTE_MODIFIERS1_21_6 = register("attribute_modifiers", AttributeModifiers1_21.TYPE1_21_6, ProtocolVersion.v1_21_6);
    public static final StructuredDataKey<Integer> CUSTOM_MODEL_DATA1_20_5 = register("custom_model_data", Types.VAR_INT);
    public static final StructuredDataKey<CustomModelData1_21_4> CUSTOM_MODEL_DATA1_21_4 = register("custom_model_data", CustomModelData1_21_4.TYPE, ProtocolVersion.v1_21_4);
    public static final StructuredDataKey<Unit> HIDE_ADDITIONAL_TOOLTIP = register("hide_additional_tooltip", Types.EMPTY);
    public static final StructuredDataKey<Unit> HIDE_TOOLTIP = register("hide_tooltip", Types.EMPTY);
    public static final StructuredDataKey<TooltipDisplay> TOOLTIP_DISPLAY1_21_5 = register("tooltip_display", TooltipDisplay.TYPE1_21_5);
    public static final StructuredDataKey<TooltipDisplay> TOOLTIP_DISPLAY26_4 = register("tooltip_display", TooltipDisplay.TYPE26_4, ProtocolVersion.v26_4);
    public static final StructuredDataKey<Integer> REPAIR_COST = register("repair_cost", Types.VAR_INT);
    public static final StructuredDataKey<Unit> CREATIVE_SLOT_LOCK = register("creative_slot_lock", Types.EMPTY);
    public static final StructuredDataKey<Boolean> ENCHANTMENT_GLINT_OVERRIDE = register("enchantment_glint_override", Types.BOOLEAN);
    public static final StructuredDataKey<Tag> INTANGIBLE_PROJECTILE = register("intangible_projectile", Types.TAG); // Doesn't actually hold data
    public static final StructuredDataKey<FoodProperties1_20_5> FOOD1_20_5 = register("food", FoodProperties1_20_5.TYPE1_20_5);
    public static final StructuredDataKey<FoodProperties1_20_5> FOOD1_21 = register("food", FoodProperties1_20_5.TYPE1_21, ProtocolVersion.v1_21);
    public static final StructuredDataKey<FoodProperties1_21_2> FOOD1_21_2 = register("food", FoodProperties1_21_2.TYPE, ProtocolVersion.v1_21_2);
    public static final StructuredDataKey<Consumable1_21_2> CONSUMABLE1_21_2 = register("consumable", Consumable1_21_2.TYPE1_21_2);
    // 1.21.5-1.21.9 only, animation id 5 was still named spear
    public static final StructuredDataKey<Consumable1_21_2> CONSUMABLE1_21_5 = register("consumable", Consumable1_21_2.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Consumable1_21_2> CONSUMABLE1_21_11 = register("consumable", Consumable1_21_2.TYPE1_21_2, ProtocolVersion.v1_21_11);
    public static final StructuredDataKey<Consumable1_21_2> CONSUMABLE26_3 = register("consumable", Consumable1_21_2.TYPE26_3, ProtocolVersion.v26_3);
    public static final StructuredDataKey<Consumable1_21_2> CONSUMABLE26_4 = register("consumable", Consumable1_21_2.TYPE26_4, ProtocolVersion.v26_4);
    public static final StructuredDataKey<UseCooldown> USE_COOLDOWN = register("use_cooldown", UseCooldown.TYPE);
    public static final StructuredDataKey<Unit> FIRE_RESISTANT = register("fire_resistant", Types.EMPTY);
    public static final StructuredDataKey<DamageResistant1_21_2> DAMAGE_RESISTANT1_21_2 = register("damage_resistant", DamageResistant1_21_2.TYPE);
    public static final StructuredDataKey<DamageResistant26_1> DAMAGE_RESISTANT26_1 = register("damage_resistant", DamageResistant26_1.TYPE, ProtocolVersion.v26_1);
    public static final StructuredDataKey<ToolProperties> TOOL1_20_5 = register("tool", ToolProperties.TYPE1_20_5);
    public static final StructuredDataKey<ToolProperties> TOOL1_21_5 = register("tool", ToolProperties.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Weapon> WEAPON = register("weapon", Weapon.TYPE);
    public static final StructuredDataKey<AttackRange> ATTACK_RANGE = register("attack_range", AttackRange.TYPE);
    public static final StructuredDataKey<Enchantable> ENCHANTABLE = register("enchantable", Enchantable.TYPE);
    public static final StructuredDataKey<Equippable> EQUIPPABLE1_21_2 = register("equippable", Equippable.TYPE1_21_2);
    public static final StructuredDataKey<Equippable> EQUIPPABLE1_21_5 = register("equippable", Equippable.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Equippable> EQUIPPABLE1_21_6 = register("equippable", Equippable.TYPE1_21_6, ProtocolVersion.v1_21_6);
    public static final StructuredDataKey<Equippable> EQUIPPABLE26_4 = register("equippable", Equippable.TYPE26_4, ProtocolVersion.v26_4);
    public static final StructuredDataKey<Repairable> REPAIRABLE = register("repairable", Repairable.TYPE);
    public static final StructuredDataKey<Unit> GLIDER = register("glider", Types.EMPTY);
    public static final StructuredDataKey<Key> TOOLTIP_STYLE = register("tooltip_style", Types.IDENTIFIER);
    public static final StructuredDataKey<DeathProtection> DEATH_PROTECTION1_21_2 = register("death_protection", DeathProtection.TYPE1_21_2);
    public static final StructuredDataKey<DeathProtection> DEATH_PROTECTION26_3 = register("death_protection", DeathProtection.TYPE26_3, ProtocolVersion.v26_3);
    public static final StructuredDataKey<BlocksAttacks> BLOCKS_ATTACKS1_21_5 = register("blocks_attacks", BlocksAttacks.TYPE1_21_5);
    public static final StructuredDataKey<BlocksAttacks> BLOCKS_ATTACKS26_1 = register("blocks_attacks", BlocksAttacks.TYPE26_1, ProtocolVersion.v26_1);
    public static final StructuredDataKey<PiercingWeapon> PIERCING_WEAPON = register("piercing_weapon", PiercingWeapon.TYPE);
    public static final StructuredDataKey<KineticWeapon> KINETIC_WEAPON = register("kinetic_weapon", KineticWeapon.TYPE);
    public static final StructuredDataKey<SwingAnimation> SWING_ANIMATION = register("swing_animation", SwingAnimation.TYPE);
    public static final StructuredDataKey<SwingAnimation> ATTACK_ANIMATION = register("attack_animation", SwingAnimation.TYPE);
    public static final StructuredDataKey<SwingAnimation> INTERACT_ANIMATION = register("interact_animation", SwingAnimation.TYPE);
    public static final StructuredDataKey<Integer> ADDITIONAL_TRADE_COST = register("additional_trade_cost", Types.VAR_INT);
    public static final StructuredDataKey<Integer> BLOCK_TRANSFORMER = register("block_transformer", new SynchronizedRegistryValueType(RegistryKey.of("block_transformer")));
    public static final StructuredDataKey<VillagerFood> VILLAGER_FOOD = register("villager_food", VillagerFood.TYPE);
    public static final StructuredDataKey<Tag> DISPENSE_BEHAVIOR = register("dispense_behavior", Types.TAG);
    public static final StructuredDataKey<Enchantments> STORED_ENCHANTMENTS1_20_5 = register("stored_enchantments", Enchantments.TYPE1_20_5);
    public static final StructuredDataKey<Enchantments> STORED_ENCHANTMENTS1_21_5 = register("stored_enchantments", Enchantments.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Integer> DYE = register("dye", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<DyedColor> DYED_COLOR1_20_5 = register("dyed_color", DyedColor.TYPE1_20_5);
    public static final StructuredDataKey<DyedColor> DYED_COLOR1_21_5 = register("dyed_color", DyedColor.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Integer> MAP_COLOR = register("map_color", Types.INT);
    public static final StructuredDataKey<Integer> MAP_ID = register("map_id", Types.VAR_INT);
    public static final StructuredDataKey<CompoundTag> MAP_DECORATIONS = register("map_decorations", Types.COMPOUND_TAG);
    public static final StructuredDataKey<Integer> MAP_POST_PROCESSING = register("map_post_processing", Types.VAR_INT);
    public static final StructuredDataKey<PotionContents> POTION_CONTENTS1_20_5 = register("potion_contents", PotionContents.TYPE1_20_5);
    public static final StructuredDataKey<PotionContents> POTION_CONTENTS1_21_2 = register("potion_contents", PotionContents.TYPE1_21_2, ProtocolVersion.v1_21_2);
    public static final StructuredDataKey<Float> POTION_DURATION_SCALE = register("potion_duration_scale", Types.FLOAT);
    public static final StructuredDataKey<SuspiciousStewEffect[]> SUSPICIOUS_STEW_EFFECTS = register("suspicious_stew_effects", SuspiciousStewEffect.ARRAY_TYPE);
    public static final StructuredDataKey<WritableBook> WRITABLE_BOOK_CONTENT = register("writable_book_content", WritableBook.TYPE);
    public static final StructuredDataKey<WrittenBook> WRITTEN_BOOK_CONTENT = register("written_book_content", WrittenBook.TYPE);
    public static final StructuredDataKey<ArmorTrim1_20_5> TRIM1_20_5 = register("trim", ArmorTrim1_20_5.TYPE1_20_5);
    public static final StructuredDataKey<ArmorTrim1_20_5> TRIM1_21_2 = register("trim", ArmorTrim1_20_5.TYPE1_21_2, ProtocolVersion.v1_21_2);
    public static final StructuredDataKey<ArmorTrim1_20_5> TRIM1_21_4 = register("trim", ArmorTrim1_20_5.TYPE1_21_4, ProtocolVersion.v1_21_4);
    public static final StructuredDataKey<ArmorTrim1_20_5> TRIM1_21_5 = register("trim", ArmorTrim1_20_5.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<ArmorTrim26_3> TRIM26_3 = register("trim", ArmorTrim26_3.TYPE, ProtocolVersion.v26_3);
    public static final StructuredDataKey<DebugStickState> DEBUG_STICK_STATE = register("debug_stick_state", DebugStickState.TYPE);
    public static final StructuredDataKey<CompoundTag> ENTITY_DATA1_20_5 = register("entity_data", Types.COMPOUND_TAG);
    public static final StructuredDataKey<EntityData> ENTITY_DATA1_21_9 = register("entity_data", EntityData.TYPE, ProtocolVersion.v1_21_9);
    public static final StructuredDataKey<CompoundTag> BUCKET_ENTITY_DATA = register("bucket_entity_data", Types.COMPOUND_TAG);
    public static final StructuredDataKey<CompoundTag> BLOCK_ENTITY_DATA1_20_5 = register("block_entity_data", Types.COMPOUND_TAG);
    public static final StructuredDataKey<BlockEntityData> BLOCK_ENTITY_DATA1_21_9 = register("block_entity_data", BlockEntityData.TYPE, ProtocolVersion.v1_21_9);
    public static final StructuredDataKey<Holder<Instrument1_20_5>> INSTRUMENT1_20_5 = register("instrument", Instrument1_20_5.TYPE);
    public static final StructuredDataKey<Holder<Instrument1_21_2>> INSTRUMENT1_21_2 = register("instrument", Instrument1_21_2.TYPE1_21_2, ProtocolVersion.v1_21_2);
    public static final StructuredDataKey<EitherHolder<Instrument1_21_2>> INSTRUMENT1_21_5 = register("instrument", Instrument1_21_2.EITHER_HOLDER_TYPE, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Holder<Instrument1_21_2>> INSTRUMENT26_1 = register("instrument", Instrument1_21_2.TYPE1_21_2, ProtocolVersion.v26_1);
    public static final StructuredDataKey<Holder<Instrument1_21_2>> INSTRUMENT26_3 = register("instrument", Instrument1_21_2.TYPE26_3, ProtocolVersion.v26_3);
    public static final StructuredDataKey<ProvidesTrimMaterial1_20_5> PROVIDES_TRIM_MATERIAL1_21_5 = register("provides_trim_material", ProvidesTrimMaterial1_20_5.TYPE);
    public static final StructuredDataKey<Holder<ArmorTrimMaterial1_20_5>> PROVIDES_TRIM_MATERIAL26_1 = register("provides_trim_material", ArmorTrimMaterial1_20_5.TYPE1_21_5, ProtocolVersion.v26_1);
    public static final StructuredDataKey<Holder<ArmorTrimMaterial26_3>> PROVIDES_TRIM_MATERIAL26_3 = register("provides_trim_material", ArmorTrimMaterial26_3.TYPE, ProtocolVersion.v26_3);
    public static final StructuredDataKey<Integer> OMINOUS_BOTTLE_AMPLIFIER = register("ominous_bottle_amplifier", Types.VAR_INT);
    public static final StructuredDataKey<JukeboxPlayable> JUKEBOX_PLAYABLE1_21 = register("jukebox_playable", JukeboxPlayable.TYPE1_21);
    public static final StructuredDataKey<JukeboxPlayable> JUKEBOX_PLAYABLE1_21_5 = register("jukebox_playable", JukeboxPlayable.TYPE1_21_5, ProtocolVersion.v1_21_5);
    public static final StructuredDataKey<Holder<JukeboxSong>> JUKEBOX_PLAYABLE26_1 = register("jukebox_playable", JukeboxSong.TYPE, ProtocolVersion.v26_1);
    public static final StructuredDataKey<Key> PROVIDES_BANNER_PATTERNS1_21_5 = register("provides_banner_patterns", Types.TAG_KEY);
    public static final StructuredDataKey<ProvidesBannerPatterns> PROVIDES_BANNER_PATTERNS26_1 = register("provides_banner_patterns", ProvidesBannerPatterns.TYPE, ProtocolVersion.v26_1);
    public static final StructuredDataKey<Tag> RECIPES = register("recipes", Types.TAG);
    public static final StructuredDataKey<LodestoneTracker> LODESTONE_TRACKER = register("lodestone_tracker", LodestoneTracker.TYPE);
    public static final StructuredDataKey<FireworkExplosion> FIREWORK_EXPLOSION = register("firework_explosion", FireworkExplosion.TYPE);
    public static final StructuredDataKey<Fireworks> FIREWORKS = register("fireworks", Fireworks.TYPE);
    public static final StructuredDataKey<GameProfile> PROFILE1_20_5 = register("profile", Types.GAME_PROFILE);
    public static final StructuredDataKey<ResolvableProfile> PROFILE1_21_9 = register("profile", Types.RESOLVABLE_PROFILE, ProtocolVersion.v1_21_9);
    public static final StructuredDataKey<Key> NOTE_BLOCK_SOUND = register("note_block_sound", Types.IDENTIFIER);
    public static final StructuredDataKey<BannerPatternLayer[]> BANNER_PATTERNS = register("banner_patterns", BannerPatternLayer.ARRAY_TYPE);
    public static final StructuredDataKey<Integer> BASE_COLOR = register("base_color", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<PotDecorations1_20_5> POT_DECORATIONS1_20_5 = register("pot_decorations", PotDecorations1_20_5.TYPE);
    // 26.3+ pot decorations are in their own key classes
    public static final StructuredDataKey<BlockStateProperties> BLOCK_STATE = register("block_state", BlockStateProperties.TYPE);
    public static final StructuredDataKey<Bee[]> BEES1_20_5 = register("bees", Bee.ARRAY_TYPE1_20_5);
    public static final StructuredDataKey<Bee[]> BEES1_21_9 = register("bees", Bee.ARRAY_TYPE1_21_9, ProtocolVersion.v1_21_9);
    public static final StructuredDataKey<Tag> LOCK1_20_5 = register("lock", Types.TAG);
    public static final StructuredDataKey<LockCode> LOCK1_21_2 = register("lock", LockCode.TYPE, ProtocolVersion.v1_21_2);
    public static final StructuredDataKey<CompoundTag> CONTAINER_LOOT = register("container_loot", Types.COMPOUND_TAG);
    public static final StructuredDataKey<BreakSound> BREAK_SOUND = register("break_sound", BreakSound.TYPE);
    public static final StructuredDataKey<Compostable> COMPOSTABLE = register("compostable", Compostable.TYPE);
    public static final StructuredDataKey<CookingFuel> COOKING_FUEL = register("cooking_fuel", CookingFuel.TYPE);
    public static final StructuredDataKey<BrewingFuel> BREWING_FUEL = register("brewing_fuel", BrewingFuel.TYPE);
    public static final StructuredDataKey<MobVisibility> MOB_VISIBILITY = register("mob_visibility", MobVisibility.TYPE);
    public static final StructuredDataKey<Integer> PROVIDES_POTTERY_PATTERN = register("provides_pottery_pattern", new SynchronizedRegistryValueType(RegistryKey.of("decorated_pot_pattern")));
    public static final StructuredDataKey<SignText> SIGN_TEXT_FRONT = register("sign_text_front", SignText.TYPE);
    public static final StructuredDataKey<SignText> SIGN_TEXT_BACK = register("sign_text_back", SignText.TYPE);
    public static final StructuredDataKey<Unit> WAXED = register("waxed", Types.EMPTY);
    public static final StructuredDataKey<Integer> CUSHION_COLOR = register("cushion/color", EnumTypes.DYE_COLOR);

    public static final StructuredDataKey<Integer> VILLAGER_VARIANT = register("villager/variant", EnumTypes.VILLAGER_TYPE);
    public static final StructuredDataKey<Integer> WOLF_VARIANT = register("wolf/variant", new SynchronizedRegistryValueType(RegistryKey.of("wolf_variant")));
    public static final StructuredDataKey<Integer> WOLF_SOUND_VARIANT = register("wolf/sound_variant", new SynchronizedRegistryValueType(RegistryKey.of("wolf_sound_variant")));
    public static final StructuredDataKey<Integer> WOLF_COLLAR = register("wolf/collar", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> FOX_VARIANT = register("fox/variant", EnumTypes.FOX_VARIANT);
    public static final StructuredDataKey<Integer> SALMON_SIZE = register("salmon/size", EnumTypes.SALMON_VARIANT);
    public static final StructuredDataKey<Integer> PARROT_VARIANT = register("parrot/variant", EnumTypes.PARROT_VARIANT);
    public static final StructuredDataKey<TropicalFishPattern> TROPICAL_FISH_PATTERN = register("tropical_fish/pattern", TropicalFishPattern.TYPE);
    public static final StructuredDataKey<Integer> TROPICAL_FISH_BASE_COLOR = register("tropical_fish/base_color", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> TROPICAL_FISH_PATTERN_COLOR = register("tropical_fish/pattern_color", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> MOOSHROOM_VARIANT = register("mooshroom/variant", EnumTypes.MUSHROOM_COW_VARIANT);
    public static final StructuredDataKey<Integer> RABBIT_VARIANT = register("rabbit/variant", EnumTypes.RABBIT_VARIANT);
    public static final StructuredDataKey<Integer> PIG_VARIANT = register("pig/variant", new SynchronizedRegistryValueType(RegistryKey.of("pig_variant")));
    public static final StructuredDataKey<Integer> COW_VARIANT = register("cow/variant", new SynchronizedRegistryValueType(RegistryKey.of("cow_variant")));
    public static final StructuredDataKey<Either<Integer, String>> CHICKEN_VARIANT1_21_5 = register("chicken/variant", new SynchronizedRegistryEitherType(RegistryKey.of("chicken_variant")));
    public static final StructuredDataKey<Integer> CHICKEN_VARIANT26_1 = register("chicken/variant", new SynchronizedRegistryValueType(RegistryKey.of("chicken_variant")), ProtocolVersion.v26_1);
    public static final StructuredDataKey<Either<Integer, String>> ZOMBIE_NAUTILUS_VARIANT1_21_11 = register("zombie_nautilus/variant", new SynchronizedRegistryEitherType(RegistryKey.of("zombie_nautilus_variant"))); // ???
    public static final StructuredDataKey<Integer> ZOMBIE_NAUTILUS_VARIANT26_1 = register("zombie_nautilus/variant", new SynchronizedRegistryValueType(RegistryKey.of("zombie_nautilus_variant")), ProtocolVersion.v26_1);
    public static final StructuredDataKey<Integer> FROG_VARIANT = register("frog/variant", new SynchronizedRegistryValueType(RegistryKey.of("frog_variant")));
    public static final StructuredDataKey<Integer> HORSE_VARIANT = register("horse/variant", EnumTypes.HORSE_VARIANT);
    public static final StructuredDataKey<Holder<PaintingVariant>> PAINTING_VARIANT = register("painting/variant", PaintingVariant.TYPE1_21_2);
    public static final StructuredDataKey<Integer> LLAMA_VARIANT = register("llama/variant", EnumTypes.LLAMA_VARIANT);
    public static final StructuredDataKey<Integer> AXOLOTL_VARIANT = register("axolotl/variant", EnumTypes.AXOLOTL_VARIANT);
    public static final StructuredDataKey<Integer> CAT_VARIANT = register("cat/variant", new SynchronizedRegistryValueType(RegistryKey.of("cat_variant")));
    public static final StructuredDataKey<Integer> CAT_COLLAR = register("cat/collar", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> SHEEP_COLOR = register("sheep/color", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> SHULKER_COLOR = register("shulker/color", EnumTypes.DYE_COLOR);
    public static final StructuredDataKey<Integer> PIG_SOUND_VARIANT = register("pig/sound_variant", new SynchronizedRegistryValueType(RegistryKey.of("pig_sound_variant")));
    public static final StructuredDataKey<Integer> COW_SOUND_VARIANT = register("cow/sound_variant", new SynchronizedRegistryValueType(RegistryKey.of("cow_sound_variant")));
    public static final StructuredDataKey<Integer> CHICKEN_SOUND_VARIANT = register("chicken/sound_variant", new SynchronizedRegistryValueType(RegistryKey.of("chicken_sound_variant")));
    public static final StructuredDataKey<Integer> CAT_SOUND_VARIANT = register("cat/sound_variant", new SynchronizedRegistryValueType(RegistryKey.of("cat_sound_variant")));

    // These are only safe to use after protocol loading
    public static final StructuredDataKeys1_20_5 V1_20_5 = VersionedTypes.V1_20_5.structuredDataKeys();
    public static final StructuredDataKeys1_20_5 V1_21 = VersionedTypes.V1_21.structuredDataKeys();
    public static final StructuredDataKeys1_21_2 V1_21_2 = VersionedTypes.V1_21_2.structuredDataKeys();
    public static final StructuredDataKeys1_21_2 V1_21_4 = VersionedTypes.V1_21_4.structuredDataKeys();
    public static final StructuredDataKeys1_21_5 V1_21_5 = VersionedTypes.V1_21_5.structuredDataKeys();
    public static final StructuredDataKeys1_21_5 V1_21_6 = VersionedTypes.V1_21_6.structuredDataKeys();
    public static final StructuredDataKeys1_21_5 V1_21_9 = VersionedTypes.V1_21_9.structuredDataKeys();
    public static final StructuredDataKeys1_21_11 V1_21_11 = VersionedTypes.V1_21_11.structuredDataKeys();

    /**
     * Returns the key of a data component in the given version. This does <b>not</b> include the item type
     * dependent keys held in {@link VersionedStructuredDataKeys}.
     *
     * @param identifier data component identifier
     * @param version    version to get the key for
     * @return key of the data component in the given version, or null if there is none
     */
    public static @Nullable StructuredDataKey<?> get(final Key identifier, final ProtocolVersion version) {
        final NavigableMap<ProtocolVersion, StructuredDataKey<?>> keys = KEYS.get(identifier.minimized());
        final Map.Entry<ProtocolVersion, StructuredDataKey<?>> entry = keys != null ? keys.floorEntry(version) : null;
        return entry != null ? entry.getValue() : null;
    }

    /**
     * Registers a key replacing the previous one of the same data component from the given version on.
     *
     * @param identifier data component identifier
     * @param type       read/write type
     * @param since      version this type was added/changed in
     * @return newly registered key
     */
    private static <T> StructuredDataKey<T> register(final String identifier, final Type<T> type, final ProtocolVersion since) {
        final StructuredDataKey<T> key = new StructuredDataKey<>(identifier, type);
        final StructuredDataKey<?> previous = KEYS.computeIfAbsent(key.identifier, $ -> new TreeMap<>()).put(since, key);
        Preconditions.checkArgument(previous == null, "Data component %s already has a key in %s", key.identifier, since);
        return key;
    }

    private static <T> StructuredDataKey<T> register(final String identifier, final Type<T> type) {
        return register(identifier, type, ProtocolVersion.v1_20_5);
    }

    @Override
    public String toString() {
        return "StructuredDataKey{" +
            "identifier='" + identifier + '\'' +
            ", type=" + type +
            '}';
    }
}
