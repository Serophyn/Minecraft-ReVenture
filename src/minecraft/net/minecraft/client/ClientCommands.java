package net.minecraft.client;

public class ClientCommands
{
    /** Returns true if the message was a client command, so it must not be sent to the server. */
    public static boolean handle(String message)
    {
        return false;
    }
}
