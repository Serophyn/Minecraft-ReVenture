package net.minecraft.client.renderer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

public class DynamicLights
{
    /** Master switch. A setting can drive this later. */
    public static boolean enabled = true;

    private static final int TORCH_LIGHT = 10;
    private static final int LANTERN_LIGHT = 15;

    /** Flattened as x, y, z, level per source. Replaced as a whole, because chunk rebuild threads read it. */
    private static volatile int[] sourceData = new int[0];

    /** Ticks since the lit area was last redrawn. */
    private static int sinceUpdate;

    /** Called every client tick. */
    public static void tick(Minecraft mc)
    {
        WorldClient world = mc.theWorld;
        int[] before = sourceData;

        if (!enabled || world == null)
        {
            if (before.length > 0)
            {
                sourceData = new int[0];

                if (world != null)
                {
                    mark(mc, before, new int[0]);
                }
            }

            return;
        }

        List<Integer> list = new ArrayList<Integer>();

        for (EntityPlayer player : world.playerEntities)
        {
            if (player.isDead || player.isSpectator())
            {
                continue;
            }

            int level = Math.max(lightOf(player.getHeldItemMainhand()), lightOf(player.getHeldItemOffhand()));

            if (level > 0)
            {
                list.add(Integer.valueOf(MathHelper.floor_double(player.posX)));
                list.add(Integer.valueOf(MathHelper.floor_double(player.posY + 1.0D)));
                list.add(Integer.valueOf(MathHelper.floor_double(player.posZ)));
                list.add(Integer.valueOf(level));
            }
        }

        int[] after = new int[list.size()];

        for (int i = 0; i < after.length; ++i)
        {
            after[i] = list.get(i).intValue();
        }

        ++sinceUpdate;

        /* Redrawing chunks is the costly part, so do it less often the faster the player is moving */
        double speed = 0.0D;

        if (mc.thePlayer != null)
        {
            double dx = mc.thePlayer.posX - mc.thePlayer.prevPosX;
            double dy = mc.thePlayer.posY - mc.thePlayer.prevPosY;
            double dz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
            speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        int wait = speed > 0.6D ? 8 : (speed > 0.25D ? 4 : 2);

        if (sinceUpdate >= wait && !Arrays.equals(before, after))
        {
            sinceUpdate = 0;
            sourceData = after;
            mark(mc, before, after);
            mark(mc, after, before);
        }
    }

    /** Extra block light at a position from held torches and lanterns. */
    public static int getLight(BlockPos pos)
    {
        int[] data = sourceData;
        int best = 0;

        for (int i = 0; i < data.length; i += 4)
        {
            int distance = Math.abs(pos.getX() - data[i]) + Math.abs(pos.getY() - data[i + 1]) + Math.abs(pos.getZ() - data[i + 2]);
            int light = data[i + 3] - distance;

            if (light > best)
            {
                best = light;
            }
        }

        return best;
    }

    private static int lightOf(@Nullable ItemStack stack)
    {
        if (stack == null)
        {
            return 0;
        }

        Item item = stack.getItem();

        if (item == Item.getItemFromBlock(Blocks.LANTERN))
        {
            return LANTERN_LIGHT;
        }

        return item == Item.getItemFromBlock(Blocks.TORCH) ? TORCH_LIGHT : 0;
    }

    /** Re-renders around every source in "from" that is not also in "other" (it appeared, moved, changed or vanished). */
    private static void mark(Minecraft mc, int[] from, int[] other)
    {
        for (int i = 0; i < from.length; i += 4)
        {
            boolean same = false;

            for (int j = 0; j < other.length; j += 4)
            {
                if (from[i] == other[j] && from[i + 1] == other[j + 1] && from[i + 2] == other[j + 2] && from[i + 3] == other[j + 3])
                {
                    same = true;
                    break;
                }
            }

            if (!same)
            {
                int r = from[i + 3];
                mc.renderGlobal.markBlockRangeForRenderUpdate(from[i] - r, from[i + 1] - r, from[i + 2] - r, from[i] + r, from[i + 1] + r, from[i + 2] + r);
            }
        }
    }
}