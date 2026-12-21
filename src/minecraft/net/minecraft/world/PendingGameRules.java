package net.minecraft.world;

import java.util.LinkedHashMap;
import java.util.Map;

/** Game rules chosen on the world creation screen, applied once to the new world when it is created. */
public class PendingGameRules
{
    public static final Map<String, String> RULES = new LinkedHashMap<String, String>();
    /** Set only when the Create World button is pressed, so rules never leak into an existing world. */
    public static boolean armed;

    public static void clear()
    {
        RULES.clear();
        armed = false;
    }

    public static void applyTo(GameRules rules)
    {
        if (armed)
        {
            for (Map.Entry<String, String> entry : RULES.entrySet())
            {
                rules.setOrCreateGameRule(entry.getKey(), entry.getValue());
            }

            clear();
        }
    }
}
