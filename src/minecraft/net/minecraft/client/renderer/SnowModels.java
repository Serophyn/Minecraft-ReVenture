package net.minecraft.client.renderer;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Lists;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockPartFace;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import org.lwjgl.util.vector.Vector3f;

/** Builds snow layer models that step down to fit stairs and slabs. */
public class SnowModels
{
    private static final double[] FLAT = new double[4];
    private static final Map<String, IBakedModel> CACHE = new ConcurrentHashMap<String, IBakedModel>();

    public static void clear()
    {
        CACHE.clear();
    }

    /** Layers on the floor of the block, for snow in fences, walls and plants. */
    public static IBakedModel flat(int layers, TextureAtlasSprite sprite)
    {
        return get(FLAT, layers, sprite);
    }

    public static IBakedModel get(double[] heights, int layers, TextureAtlasSprite sprite)
    {
        String key = layers + Arrays.toString(heights);
        IBakedModel model = CACHE.get(key);

        if (model == null)
        {
            model = build(heights, layers, sprite);
            CACHE.put(key, model);
        }

        return model;
    }

    private static IBakedModel build(double[] heights, int layers, final TextureAtlasSprite sprite)
    {
        FaceBakery bakery = new FaceBakery();
        List<BakedQuad> quads = Lists.<BakedQuad>newArrayList();
        boolean flat = true;

        /* Positions are in sixteenths of a block */
        for (int i = 0; i < 4; ++i)
        {
            float x1 = (float)(i & 1) * 8.0F;
            float z1 = (float)(i >> 1) * 8.0F;
            float x2 = x1 + 8.0F;
            float z2 = z1 + 8.0F;
            float y1 = (float)heights[i] * 16.0F;
            float y2 = (float)net.minecraft.block.SnowShapes.top(heights[i], layers) * 16.0F;
            flat &= heights[i] == 0.0D;
            add(bakery, quads, sprite, EnumFacing.UP, x1, y2, z1, x2, y2, z2);

            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL)
            {
                /* The quarter next to this one, if the side faces into the block */
                int nx = (i & 1) + side.getFrontOffsetX();
                int nz = (i >> 1) + side.getFrontOffsetZ();
                float bottom = y1;

                if (nx >= 0 && nx <= 1 && nz >= 0 && nz <= 1)
                {
                    bottom = Math.max(y1, (float)net.minecraft.block.SnowShapes.top(heights[nx + nz * 2], layers) * 16.0F);
                }

                if (bottom < y2)
                {
                    float ax = side == EnumFacing.EAST ? x2 : x1;
                    float bx = side == EnumFacing.WEST ? x1 : x2;
                    float az = side == EnumFacing.SOUTH ? z2 : z1;
                    float bz = side == EnumFacing.NORTH ? z1 : z2;
                    /* One quad can't be taller than the texture, so split at the block's floor */
                    if (bottom < 0.0F && y2 > 0.0F)
                    {
                        add(bakery, quads, sprite, side, ax, bottom, az, bx, 0.0F, bz);
                        add(bakery, quads, sprite, side, ax, 0.0F, az, bx, y2, bz);
                    }
                    else
                    {
                        add(bakery, quads, sprite, side, ax, bottom, az, bx, y2, bz);
                    }
                }
            }
        }

        final List<BakedQuad> all = ImmutableList.copyOf(quads);
        /* Smooth lighting only works inside the block, so sunk snow is lit flat */
        final boolean smooth = flat;
        return new IBakedModel()
        {
            public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand)
            {
                return side == null ? all : ImmutableList.<BakedQuad>of();
            }
            public boolean isAmbientOcclusion()
            {
                return smooth;
            }
            public boolean isGui3d()
            {
                return true;
            }
            public boolean isBuiltInRenderer()
            {
                return false;
            }
            public TextureAtlasSprite getParticleTexture()
            {
                return sprite;
            }
            public ItemCameraTransforms getItemCameraTransforms()
            {
                return ItemCameraTransforms.DEFAULT;
            }
            public ItemOverrideList getOverrides()
            {
                return ItemOverrideList.NONE;
            }
        };
    }

    private static void add(FaceBakery bakery, List<BakedQuad> quads, TextureAtlasSprite sprite, EnumFacing face, float x1, float y1, float z1, float x2, float y2, float z2)
    {
        float u1;
        float u2;

        switch (face)
        {
            case NORTH:
                u1 = 16.0F - x2;
                u2 = 16.0F - x1;
                break;
            case EAST:
                u1 = 16.0F - z2;
                u2 = 16.0F - z1;
                break;
            case WEST:
                u1 = z1;
                u2 = z2;
                break;
            default:
                u1 = x1;
                u2 = x2;
        }

        float v1 = face == EnumFacing.UP ? z1 : 16.0F - y2;
        float v2 = face == EnumFacing.UP ? z2 : 16.0F - y1;

        /* Keep the texture coordinates inside the snow texture */
        if (v2 > 16.0F)
        {
            v1 -= v2 - 16.0F;
            v2 = 16.0F;
        }

        if (v1 < 0.0F)
        {
            v2 -= v1;
            v1 = 0.0F;
        }

        BlockPartFace part = new BlockPartFace((EnumFacing)null, -1, "", new BlockFaceUV(new float[] {u1, v1, u2, v2}, 0));
        quads.add(bakery.makeBakedQuad(new Vector3f(x1, y1, z1), new Vector3f(x2, y2, z2), part, sprite, face, ModelRotation.X0_Y0, null, false, true));
    }
}
