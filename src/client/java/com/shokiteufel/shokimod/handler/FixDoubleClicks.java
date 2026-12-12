package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Set;

/**
 * Misc > Fix item double clicks: a right click on a block with a Blaze dagger or a fishing rod (with Autopet) counts twice on Hypixel.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Fix item double clicks"). The rule comes from there: on such a click the game sends two packets,
 * one for the block ({@code ServerboundUseItemOnPacket}) and one for the item; Hypixel evaluates both. If you hold one of the six
 * Blaze daggers or a rod, only the block packet is not sent - the item packet still goes through, so the item can
 * still be used. SkyHanni noted that Hypixel knows about the bug and that leaving out the packet in this case is harmless;
 * that has not been verified here.
 *
 * <p>The implementation is our own work: Java, the injection is {@code DoppelklickMixin} (sending a packet in the connection, not required: if
 * the spot does not match in some version, the mod keeps running without this omission).
 */
public final class FixDoubleClicks {

    /** The six Blaze daggers (SkyBlock IDs) */
    static final Set<String> BLAZE_DAGGERS = Set.of(
            "BURSTFIRE_DAGGER", "BURSTMAW_DAGGER", "FIREDUST_DAGGER", "HEARTFIRE_DAGGER", "HEARTMAW_DAGGER", "MAWDUST_DAGGER");

    private FixDoubleClicks() {
    }

    /** Is the item one for which the block packet should be left out? */
    static boolean affected(boolean rod, String skyBlockId) {
        return rod || (skyBlockId != null && BLAZE_DAGGERS.contains(skyBlockId));
    }

    /** Should this packet not be sent? Called from {@code DoppelklickMixin} for every block packet */
    public static boolean shouldCancel(ServerboundUseItemOnPacket packet) {
        if (!FeatureGate.fixDoubleClicks() || !GameState.Server.isSkyblock()) return false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        ItemStack stack = player.getItemInHand(packet.hand());
        if (stack.isEmpty()) return false;
        return affected(stack.is(Items.FISHING_ROD), SkyBlockItems.idOf(stack));
    }
}
