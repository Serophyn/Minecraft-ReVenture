package net.minecraft.client.renderer;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockPartFace;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.lwjgl.util.vector.Vector3f;

/** Glass and glass panes that join up with matching neighbours. */
public class ConnectedGlass
{
    private final FaceBakery bakery = new FaceBakery();
    private final IBlockAccess world;
    private final BlockPos pos;
    private final Block block;
    private final int meta;
    private final String name;

    private ConnectedGlass(IBlockState state, IBlockAccess world, BlockPos pos, String name)
    {
        this.world = world;
        this.pos = pos;
        this.block = state.getBlock();
        this.meta = this.block.getMetaFromState(state);
        this.name = name;
    }

    /** The connected model for this block, or null if it isn't glass. The state must be the actual state. */
    public static IBakedModel model(IBlockState state, IBlockAccess world, BlockPos pos)
    {
        Block block = state.getBlock();

        if (block == Blocks.GLASS || block == Blocks.GLASS_PANE)
        {
            return new ConnectedGlass(state, world, pos, "glass").build(state, block == Blocks.GLASS_PANE);
        }
        else if (block == Blocks.STAINED_GLASS)
        {
            return new ConnectedGlass(state, world, pos, "glass_" + state.getValue(BlockStainedGlass.COLOR).getName()).build(state, false);
        }
        else if (block == Blocks.STAINED_GLASS_PANE)
        {
            return new ConnectedGlass(state, world, pos, "glass_" + state.getValue(BlockStainedGlassPane.COLOR).getName()).build(state, true);
        }

        return null;
    }

    private IBakedModel build(IBlockState state, boolean pane)
    {
        final List<BakedQuad> loose = new ArrayList<BakedQuad>();
        final List<List<BakedQuad>> sided = new ArrayList<List<BakedQuad>>();

        for (EnumFacing face : EnumFacing.values())
        {
            List<BakedQuad> list = new ArrayList<BakedQuad>();
            sided.add(list);

            if (!pane)
            {
                this.face(list, face, face.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 16 : 0, 0, 16);
            }
        }

        if (pane)
        {
            this.pane(state, loose);
        }

        final TextureAtlasSprite particle = this.sprite("0");
        return new IBakedModel()
        {
            public List<BakedQuad> getQuads(IBlockState s, EnumFacing side, long rand)
            {
                return side == null ? loose : sided.get(side.ordinal());
            }
            public boolean isAmbientOcclusion()
            {
                return true;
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
                return particle;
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

    private void pane(IBlockState state, List<BakedQuad> quads)
    {
        boolean n = state.getValue(BlockPane.NORTH).booleanValue();
        boolean s = state.getValue(BlockPane.SOUTH).booleanValue();
        boolean w = state.getValue(BlockPane.WEST).booleanValue();
        boolean e = state.getValue(BlockPane.EAST).booleanValue();

        /* Broad faces: {face, plane, from, to} along the face */
        if (n) { this.face(quads, EnumFacing.WEST, 7, 0, 7); this.face(quads, EnumFacing.EAST, 9, 0, 7); }
        if (s) { this.face(quads, EnumFacing.WEST, 7, 9, 16); this.face(quads, EnumFacing.EAST, 9, 9, 16); }
        if (w) { this.face(quads, EnumFacing.NORTH, 7, 0, 7); this.face(quads, EnumFacing.SOUTH, 9, 0, 7); }
        if (e) { this.face(quads, EnumFacing.NORTH, 7, 9, 16); this.face(quads, EnumFacing.SOUTH, 9, 9, 16); }
        if (!w) { this.side(quads, EnumFacing.WEST, 7, n, s); }
        if (!e) { this.side(quads, EnumFacing.EAST, 9, n, s); }
        if (!n) { this.side(quads, EnumFacing.NORTH, 7, w, e); }
        if (!s) { this.side(quads, EnumFacing.SOUTH, 9, w, e); }

        /* Top and bottom edges, hidden where the pane carries on */
        for (EnumFacing face : new EnumFacing[] {EnumFacing.DOWN, EnumFacing.UP})
        {
            /* Only the parts that the pane above or below really covers are hidden */
            BlockPos other = this.pos.offset(face);
            IBlockState next = this.same(other) ? this.world.getBlockState(other).getActualState(this.world, other) : null;
            float y = face == EnumFacing.UP ? 16.0F : 0.0F;

            if (next == null)
            {
                this.edge(quads, face, 7, y, 7, 9, y, 9, 0);
            }

            if (n && (next == null || !next.getValue(BlockPane.NORTH).booleanValue())) { this.edge(quads, face, 7, y, 0, 9, y, 7, 0); }
            if (s && (next == null || !next.getValue(BlockPane.SOUTH).booleanValue())) { this.edge(quads, face, 7, y, 9, 9, y, 16, 0); }
            if (w && (next == null || !next.getValue(BlockPane.WEST).booleanValue())) { this.edge(quads, face, 0, y, 7, 7, y, 9, 90); }
            if (e && (next == null || !next.getValue(BlockPane.EAST).booleanValue())) { this.edge(quads, face, 9, y, 7, 16, y, 9, 90); }
        }

        /* The thin ends of arms that stop at a block edge without matching glass */
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL)
        {
            boolean arm = side == EnumFacing.NORTH ? n : side == EnumFacing.SOUTH ? s : side == EnumFacing.WEST ? w : e;

            if (arm && !this.same(this.pos.offset(side)))
            {
                float p = side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 16.0F : 0.0F;

                if (side.getAxis() == EnumFacing.Axis.Z)
                {
                    this.edge(quads, side, 7, 0, p, 9, 16, p, 0);
                }
                else
                {
                    this.edge(quads, side, p, 0, 7, p, 16, 9, 0);
                }
            }
        }
    }

    /** The side of the middle post: drawn where the crossing arm doesn't cover it. */
    private void side(List<BakedQuad> quads, EnumFacing face, int plane, boolean armA, boolean armB)
    {
        if (armA || armB)
        {
            this.face(quads, face, plane, 7, 9);
        }
        else if (face.getAxis() == EnumFacing.Axis.X)
        {
            this.edge(quads, face, plane, 0, 7, plane, 16, 9, 0);
        }
        else
        {
            this.edge(quads, face, 7, 0, plane, 9, 16, plane, 0);
        }
    }

    private void edge(List<BakedQuad> quads, EnumFacing face, float x1, float y1, float z1, float x2, float y2, float z2, int rotation)
    {
        /* Take as much of the strip as the edge is long, so it isn't squashed */
        boolean upright = y1 != y2;
        float from = upright ? y1 : rotation == 90 ? x1 : z1;
        float to = upright ? y2 : rotation == 90 ? x2 : z2;
        this.quad(quads, face, new Vector3f(x1, y1, z1), new Vector3f(x2, y2, z2), new float[] {7.0F, from, 9.0F, to}, rotation, this.sprite("edge"));
    }

    /** One face at the given depth, between from and to in world terms along its horizontal axis, in four pieces. */
    private void face(List<BakedQuad> quads, EnumFacing face, int plane, int from, int to)
    {
        EnumFacing right;
        EnumFacing up = EnumFacing.UP;

        switch (face)
        {
            case NORTH: right = EnumFacing.WEST; break;
            case SOUTH: right = EnumFacing.EAST; break;
            case WEST: right = EnumFacing.SOUTH; break;
            case EAST: right = EnumFacing.NORTH; break;
            case UP: right = EnumFacing.EAST; up = EnumFacing.NORTH; break;
            default: right = EnumFacing.EAST; up = EnumFacing.SOUTH;
        }

        boolean flip = right.getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE;

        for (int i = 0; i < 4; ++i)
        {
            EnumFacing h = (i & 1) == 0 ? right.getOpposite() : right;
            EnumFacing v = (i >> 1) == 0 ? up : up.getOpposite();
            /* This quarter, in world terms along the horizontal axis */
            int half = ((i & 1) == 1) != flip ? 8 : 0;
            int lo = Math.max(from, half);
            int hi = Math.min(to, half + 8);

            if (lo >= hi)
            {
                continue;
            }

            boolean across = this.same(this.pos.offset(h));
            boolean along = this.same(this.pos.offset(v));
            String tile = across && along ? (this.same(this.pos.offset(h).offset(v)) ? "1" : "4") : across ? "3" : along ? "2" : "0";
            float u1 = flip ? 16 - hi : lo;
            float u2 = flip ? 16 - lo : hi;
            float v1 = (i >> 1) * 8;

            float[] min = new float[3];
            float[] max = new float[3];
            set(min, max, face.getAxis(), plane, plane);
            set(min, max, right.getAxis(), lo, hi);
            boolean upPositive = up.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
            set(min, max, up.getAxis(), upPositive ? 8 - v1 : v1, upPositive ? 16 - v1 : v1 + 8);
            this.quad(quads, face, new Vector3f(min[0], min[1], min[2]), new Vector3f(max[0], max[1], max[2]), new float[] {u1, v1, u2, v1 + 8}, 0, this.sprite(tile));
        }
    }

    private static void set(float[] min, float[] max, EnumFacing.Axis axis, float a, float b)
    {
        min[axis.ordinal()] = a;
        max[axis.ordinal()] = b;
    }

    private void quad(List<BakedQuad> quads, EnumFacing face, Vector3f from, Vector3f to, float[] uv, int rotation, TextureAtlasSprite sprite)
    {
        BlockPartFace part = new BlockPartFace((EnumFacing)null, -1, "", new BlockFaceUV(uv, rotation));
        quads.add(this.bakery.makeBakedQuad(from, to, part, sprite, face, ModelRotation.X0_Y0, null, false, true));
    }

    private boolean same(BlockPos other)
    {
        IBlockState state = this.world.getBlockState(other);
        return state.getBlock() == this.block && this.block.getMetaFromState(state) == this.meta;
    }

    private TextureAtlasSprite sprite(String piece)
    {
        return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("minecraft:blocks/ctm/" + this.name + "_" + piece);
    }
}
