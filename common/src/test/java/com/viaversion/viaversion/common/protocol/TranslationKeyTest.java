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
package com.viaversion.viaversion.common.protocol;

import com.google.gson.JsonObject;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.Protocol1_12_2To1_13;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TranslationKeyTest extends PlatformTestBase {

    @Test
    void preserveExistingKeys() {
        for (final String key : new String[]{"container.inventory", "spectatorMenu.previous_page", "spectatorMenu.next_page", "potion.potency.0"}) {
            Assertions.assertEquals(key, rewrite(key));
        }
    }

    @Test
    void rewriteRenamedKeysOnly() {
        Assertions.assertEquals("block.minecraft.stone", rewrite("tile.stone.stone.name"));
        Assertions.assertEquals("plugin.custom.key", rewrite("plugin.custom.key"));
    }

    private static String rewrite(final String key) {
        final Protocol1_12_2To1_13 protocol = Via.getManager().getProtocolManager().getProtocol(Protocol1_12_2To1_13.class);
        final JsonObject component = new JsonObject();
        component.addProperty("translate", key);
        protocol.getComponentRewriter().processText(new UserConnectionImpl(null), component);
        return component.get("translate").getAsString();
    }
}
