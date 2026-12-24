package net.minecraft.server;

public class TickControl
{
    public static final float DEFAULT_RATE = 20.0F;

    /** Ticks per second. */
    public static volatile float rate = DEFAULT_RATE;

    /** While every player is asleep the world runs this many times faster. */
    public static volatile float sleepMultiplier = 1.0F;   // tick rate while sleeping. 1 = unchanged
    public static volatile int sleepTimeBoost = 80;        // extra clock ticks per tick while everyone is in bed

    public static volatile boolean frozen = false;
    /** What doDaylightCycle was set to before /tick freeze, so unfreezing can put it back. */
    public static volatile boolean savedDaylightCycle = true;
    public static volatile boolean stepping = false;
    private static volatile int stepsLeft = 0;
    

    public static long millisPerTick(boolean everyoneAsleep)
    {
        float effective = rate * (everyoneAsleep ? sleepMultiplier : 1.0F);
        return Math.max(1L, Math.round(1000.0F / effective));
    }

    public static void queueSteps(int steps)
    {
        stepsLeft += steps;
    }

    /** True once per queued step. */
    public static boolean consumeStep()
    {
        if (stepsLeft > 0)
        {
            --stepsLeft;
            return true;
        }

        return false;
    }

    /** The world (mobs, time, blocks) only advances when not frozen, or on a step. */
    public static boolean shouldTickWorld()
    {
        return !frozen || stepping;
    }
}