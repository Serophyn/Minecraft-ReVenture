package net.minecraft.command;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.network.play.server.SPacketTimeUpdate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickControl;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;

public class CommandTick extends CommandBase
{

	/** Freezes or unfreezes the world, and tells clients to stop or resume their own sky clock. */
	private static void setFrozen(MinecraftServer server, boolean frozen)
	{
	    if (frozen == TickControl.frozen)
	    {
	        return;
	    }

	    boolean previous = server.worldServers[0].getGameRules().getBoolean("doDaylightCycle");

	    if (frozen)
	    {
	        TickControl.savedDaylightCycle = previous;
	    }

	    TickControl.frozen = frozen;

	    for (WorldServer world : server.worldServers)
	    {
	        world.getGameRules().setOrCreateGameRule("doDaylightCycle", Boolean.toString(frozen ? false : TickControl.savedDaylightCycle));
	        server.getPlayerList().sendPacketToAllPlayersInDimension(new SPacketTimeUpdate(world.getTotalWorldTime(), world.getWorldTime(), world.getGameRules().getBoolean("doDaylightCycle")), world.provider.getDimensionType().getId());
	    }
	}
	
    public String getCommandName()
    {
        return "tick";
    }

    public int getRequiredPermissionLevel()
    {
        return 2;
    }

    public String getCommandUsage(ICommandSender sender)
    {
        return "/tick [query | rate <ticks per second> | freeze | unfreeze | step [ticks] | sleep <multiplier> | reset]";
    }

    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException
    {
        String action = args.length == 0 ? "query" : args[0];

        if (action.equals("query"))
        {
            double ms = MathHelper.average(server.tickTimeArray) * 1.0E-6D;
            say(sender, String.format("Tick rate: %.1f/s%s. Sleep speed: x%.0f. Average tick: %.2f ms.", TickControl.rate, TickControl.frozen ? " (frozen)" : "", TickControl.sleepMultiplier, ms));
        }
        else if (action.equals("rate") && args.length == 2)
        {
            TickControl.rate = (float)parseDouble(args[1], 1.0D, 500.0D);
            say(sender, "Tick rate set to " + TickControl.rate + " per second.");
        }
        else if (action.equals("freeze"))
        {
            TickControl.frozen = true;
            say(sender, "The world is frozen. Use /tick step to advance it, /tick unfreeze to resume.");
        }
        else if (action.equals("unfreeze"))
        {
            TickControl.frozen = false;
            say(sender, "The world is running again.");
        }
        else if (action.equals("step"))
        {
            if (!TickControl.frozen)
            {
                throw new CommandException("The world isn't frozen. Use /tick freeze first.", new Object[0]);
            }

            int steps = args.length > 1 ? parseInt(args[1], 1, 10000) : 1;
            TickControl.queueSteps(steps);
            say(sender, "Stepping " + steps + " tick(s).");
        }
        else if (action.equals("sleep") && args.length == 2)
        {
            TickControl.sleepMultiplier = (float)parseDouble(args[1], 1.0D, 200.0D);
            say(sender, "While everyone sleeps the world now runs x" + TickControl.sleepMultiplier + " faster.");
        }
        else if (action.equals("reset"))
        {
            TickControl.rate = TickControl.DEFAULT_RATE;
            TickControl.frozen = false;
            say(sender, "Tick rate reset to 20 per second.");
        }
        else
        {
            throw new WrongUsageException(this.getCommandUsage(sender), new Object[0]);
        }
    }

    private static void say(ICommandSender sender, String text)
    {
        sender.addChatMessage(new TextComponentString(text));
    }

    public List<String> getTabCompletionOptions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos)
    {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, new String[] {"query", "rate", "freeze", "unfreeze", "step", "sleep", "reset"}) : java.util.Collections.<String>emptyList();
    }
}