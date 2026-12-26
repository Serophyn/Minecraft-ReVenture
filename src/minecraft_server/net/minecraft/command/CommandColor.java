package net.minecraft.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

/**
 * /color changes the color of your own name in chat, above your head and in the player list.
 * It works by putting you on a hidden scoreboard team for that color, which the game
 * already saves with the world and sends to everyone.
 */
public class CommandColor extends CommandBase
{
    private static final String TEAM_PREFIX = "color_";

    public String getCommandName()
    {
        return "color";
    }

    public int getRequiredPermissionLevel()
    {
        return 0;
    }

    /** Everyone may use this, with or without cheats. */
    public boolean checkPermission(MinecraftServer server, ICommandSender sender)
    {
        return true;
    }

    public String getCommandUsage(ICommandSender sender)
    {
        return "/color <color|list|reset>";
    }

    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException
    {
        if (args.length != 1)
        {
            throw new WrongUsageException(this.getCommandUsage(sender), new Object[0]);
        }

        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        String choice = args[0].toLowerCase(Locale.ROOT);

        if (choice.equals("list"))
        {
            StringBuilder list = new StringBuilder("Colors:");

            for (TextFormatting color : TextFormatting.values())
            {
                if (color.isColor())
                {
                    list.append(' ').append(color.toString()).append(color.getFriendlyName()).append(TextFormatting.RESET.toString());
                }
            }

            sender.addChatMessage(new TextComponentString(list.toString()));
            return;
        }

        Scoreboard scoreboard = server.worldServerForDimension(0).getScoreboard();
        String name = player.getName();
        ScorePlayerTeam current = scoreboard.getPlayersTeam(name);
        boolean onColorTeam = current != null && current.getRegisteredName().startsWith(TEAM_PREFIX);

        // don't pull anyone off a team that was set up with /scoreboard
        if (current != null && !onColorTeam)
        {
            throw new CommandException("You're already on the team '" + current.getRegisteredName() + "', which sets your color.", new Object[0]);
        }

        if (choice.equals("reset"))
        {
            if (onColorTeam)
            {
                scoreboard.removePlayerFromTeams(name);
            }

            sender.addChatMessage(new TextComponentString("Your name color was reset."));
            return;
        }

        TextFormatting color = find(choice);

        if (color == null)
        {
            throw new CommandException("Unknown color. Try /color list", new Object[0]);
        }

        String teamName = TEAM_PREFIX + color.getColorIndex();
        ScorePlayerTeam team = scoreboard.getTeam(teamName);

        if (team == null)
        {
            team = scoreboard.createTeam(teamName);
        }

        team.setNamePrefix(color.toString());
        team.setNameSuffix(TextFormatting.RESET.toString());
        team.setChatFormat(color);
        // sharing a color shouldn't act like being allies
        team.setAllowFriendlyFire(true);
        team.setSeeFriendlyInvisiblesEnabled(false);
        scoreboard.addPlayerToTeam(name, teamName);
        sender.addChatMessage(new TextComponentString("Your name is now " + color.toString() + color.getFriendlyName() + TextFormatting.RESET.toString() + "."));
    }

    /** Accepts a name such as "dark_red", or a color code such as "4" with or without the section sign. */
    @Nullable
    private static TextFormatting find(String choice)
    {
        for (TextFormatting color : TextFormatting.values())
        {
            if (color.isColor())
            {
                String code = color.toString().substring(1);

                if (choice.equals(color.getFriendlyName()) || choice.equals(code) || choice.equals("\u00a7" + code))
                {
                    return color;
                }
            }
        }

        return null;
    }

    public List<String> getTabCompletionOptions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos)
    {
        if (args.length != 1)
        {
            return Collections.<String>emptyList();
        }

        List<String> options = new ArrayList<String>();

        for (TextFormatting color : TextFormatting.values())
        {
            if (color.isColor())
            {
                options.add(color.getFriendlyName());
            }
        }

        options.add("list");
        options.add("reset");
        return getListOfStringsMatchingLastWord(args, options);
    }
}
