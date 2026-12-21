package net.minecraft.client.renderer;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Applies tinting from the red/green/blue block light channels to block vertices and entities */
public class ColoredLight
{
    private static int get(IBlockAccess world, EnumSkyBlock type, BlockPos pos)
    {
        if (world instanceof ChunkCache)
        {
            return ((ChunkCache)world).getLightForExt(type, pos);
        }

        return world instanceof World ? ((World)world).getLightFor(type, pos) : 0;
    }

    /** Returns {r, g, b} multipliers for the colored light at pos, or null when there is none */
    public static float[] tint(IBlockAccess world, BlockPos p, float[] out)
    {
        if (!net.minecraft.world.ColorLightConfig.enabled)
        {
            return null;
        }

        int r = get(world, EnumSkyBlock.RED, p);
        int g = get(world, EnumSkyBlock.GREEN, p);
        int b = get(world, EnumSkyBlock.BLUE, p);
        int m = Math.max(r, Math.max(g, b));

        if (m <= 0)
        {
            return null;
        }

        // Channels fall off 1 per block and weaker ones hit zero first, which skews hue and
        // keeps saturation maxed. Add the distance back (15 - m) so color relaxes toward
        // neutral with distance instead, with a floor so strong colors do not black out the lit area.
        int d = 15 - m;

        if (out == null)
        {
            out = new float[3];
        }

        out[0] = 0.35F + 0.65F * (float)Math.min(15, r + d) / 15.0F;
        out[1] = 0.35F + 0.65F * (float)Math.min(15, g + d) / 15.0F;
        out[2] = 0.35F + 0.65F * (float)Math.min(15, b + d) / 15.0F;
        return out;
    }

    public static void applyTint(IBlockAccess world, BlockPos pos, EnumFacing face, VertexBuffer buffer)
    {
        float[] t = tint(world, face == null ? pos : pos.offset(face), null);

        if (t != null)
        {
            for (int v = 1; v <= 4; ++v)
            {
                buffer.putColorMultiplier(t[0], t[1], t[2], v);
            }
        }
    }
}
