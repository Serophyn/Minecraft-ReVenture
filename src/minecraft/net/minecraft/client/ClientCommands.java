package net.minecraft.client;

import net.minecraft.client.discord.DiscordPresence;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

public class ClientCommands
{
    /** Returns true if the message was a client command, so it must not be sent to the server. */
    public static boolean handle(String message)
    {
        String[] parts = message.trim().split("\\s+");

        if (parts[0].equalsIgnoreCase("/discordrpc"))
        {
            discordRpc(parts);
            return true;
        }

        return false;
    }

    private static void discordRpc(String[] parts)
    {
        Minecraft mc = Minecraft.getMinecraft();

        // Discord application IDs are 17 to 20 digit numbers
        if (parts.length < 2 || !parts[1].matches("\\d{17,20}"))
        {
            reply(TextFormatting.RED + "You need to put a valid Discord application ID.");
            reply(TextFormatting.GRAY + "Usage: /discordrpc <application id>  (get it at discord.com/developers/applications)");

            if (!mc.gameSettings.discordApplicationId.isEmpty())
            {
                reply(TextFormatting.GRAY + "Current application ID: " + mc.gameSettings.discordApplicationId);
            }

            return;
        }

        mc.gameSettings.discordApplicationId = parts[1];
        mc.gameSettings.saveOptions();
        DiscordPresence.restart(parts[1]);
        reply(TextFormatting.GREEN + "Application ID saved. Connecting to Discord...");
    }

    private static void reply(String text)
    {
        Minecraft.getMinecraft().ingameGUI.getChatGUI().printChatMessage(new TextComponentString(text));
    }
}