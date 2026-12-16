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
package com.viaversion.viaversion.protocols.v26_4to26_4_1.data;

import com.viaversion.viaversion.util.KeyMappings;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class GameRules26_4_1 {

    private static final KeyMappings GAME_RULES = new KeyMappings(
        "advance_time",
        "advance_weather",
        "allow_entering_nether_using_portals",
        "block_drops",
        "block_explosion_drop_decay",
        "command_blocks_work",
        "command_block_output",
        "drowning_damage",
        "elytra_movement_check",
        "ender_pearls_vanish_on_death",
        "entity_drops",
        "fall_damage",
        "fire_damage",
        "fire_spread_radius_around_player",
        "forgive_dead_players",
        "freeze_damage",
        "global_sound_events",
        "immediate_respawn",
        "keep_inventory",
        "lava_source_conversion",
        "limited_crafting",
        "locator_bar",
        "log_admin_commands",
        "max_block_modifications",
        "max_command_forks",
        "max_command_sequence_length",
        "max_entity_cramming",
        "max_minecart_speed",
        "max_snow_accumulation_height",
        "mob_drops",
        "mob_explosion_drop_decay",
        "mob_griefing",
        "natural_health_regeneration",
        "player_movement_check",
        "players_nether_portal_creative_delay",
        "players_nether_portal_default_delay",
        "players_sleeping_percentage",
        "projectiles_can_break_blocks",
        "pvp",
        "raids",
        "random_tick_speed",
        "reduced_debug_info",
        "respawn_radius",
        "send_command_feedback",
        "show_advancement_messages",
        "show_death_messages",
        "spawner_blocks_work",
        "spawn_mobs",
        "spawn_monsters",
        "spawn_patrols",
        "spawn_phantoms",
        "spawn_wandering_traders",
        "spawn_wardens",
        "spectators_generate_chunks",
        "spread_vines",
        "tnt_explodes",
        "tnt_explosion_drop_decay",
        "universal_anger",
        "water_source_conversion"
    );

    public static @Nullable String idToKey(final int id) {
        return GAME_RULES.idToKey(id);
    }

    public static int keyToId(final String gameRule) {
        return GAME_RULES.keyToId(gameRule);
    }
}
