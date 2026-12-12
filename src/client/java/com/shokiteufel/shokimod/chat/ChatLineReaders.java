package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.FeatureGate;

import net.minecraft.network.chat.Component;

/**
 * The chat readers from part 3, in one place: Sound Responses, Current Chat Display and the lists for Tab Complete. The chat path ({@code NetworkHandler})
 * calls them for every chat line, before hiding - each one sees the line, even if a filter discards it right after. Each reader has its switch; if none is
 * on, a line costs three field accesses.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1): there {@code ChatSoundResponse}, {@code CurrentChatDisplay} and the {@code *Api} classes listen to the same event.
 */
public final class ChatLineReaders {

    private ChatLineReaders() {
    }

    /**
     * A chat line of the world (not the action bar).
     *
     * @param message the line as a component (with click and hover)
     * @param plain   the same line without color codes
     */
    public static void onChatMessage(Component message, String plain) {
        // Hypixel's party information (Kick by role): ask again soon after a party message
        if (FeatureGate.partyInfoApi() && PartyRoster.mightConcern(plain)) com.shokiteufel.shokimod.handler.PartyInfoApi.partyLineSeen();
        if (FeatureGate.currentChatDisplay()) CurrentChatDisplay.onChatMessage(plain);
        if (FeatureGate.chatSoundResponses()) ChatSoundResponse.onChatMessage(plain);
        if (FeatureGate.chatRosters()) TabCompleteRosters.onChatMessage(message, plain);
        // Only the party box or Only party members: read only the party, guild and friends stay untouched (their lists would be written into the settings file)
        else {
            if (FeatureGate.partyRoster()) TabCompleteRosters.onPartyLine(plain);
            // Add Friend in the menu of the party box: the friends list has to be correct, otherwise it would be offered for everyone
            if (FeatureGate.partyFriends()) TabCompleteRosters.onFriendLine(message, plain);
        }
    }
}
