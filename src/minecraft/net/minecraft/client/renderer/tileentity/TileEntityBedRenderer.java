package net.minecraft.client.renderer.tileentity;

import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelBed;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

public class TileEntityBedRenderer extends TileEntitySpecialRenderer<TileEntityBed>
{
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[] {
        new ResourceLocation("textures/entity/bed/white.png"),
        new ResourceLocation("textures/entity/bed/orange.png"),
        new ResourceLocation("textures/entity/bed/magenta.png"),
        new ResourceLocation("textures/entity/bed/light_blue.png"),
        new ResourceLocation("textures/entity/bed/yellow.png"),
        new ResourceLocation("textures/entity/bed/lime.png"),
        new ResourceLocation("textures/entity/bed/pink.png"),
        new ResourceLocation("textures/entity/bed/gray.png"),
        new ResourceLocation("textures/entity/bed/silver.png"),
        new ResourceLocation("textures/entity/bed/cyan.png"),
        new ResourceLocation("textures/entity/bed/purple.png"),
        new ResourceLocation("textures/entity/bed/blue.png"),
        new ResourceLocation("textures/entity/bed/brown.png"),
        new ResourceLocation("textures/entity/bed/green.png"),
        new ResourceLocation("textures/entity/bed/red.png"),
        new ResourceLocation("textures/entity/bed/black.png")
    };

    private final ModelBed model = new ModelBed();

    @Override
    public void renderTileEntityAt(TileEntityBed te, double x, double y, double z, float partialTicks, int destroyStage)
    {
        super.renderTileEntityAt(te, x, y, z, partialTicks, destroyStage);

        IBlockState state = te.hasWorldObj() ? te.getWorld().getBlockState(te.getPos()) : null;
        boolean isHead = false;
        EnumFacing facing = EnumFacing.SOUTH;

        if (state != null && state.getBlock() instanceof BlockBed)
        {
            isHead = state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD;
            facing = state.getValue(BlockBed.FACING);
        }

        if (destroyStage >= 0)
        {
            this.bindTexture(DESTROY_STAGES[destroyStage]);
            GlStateManager.matrixMode(5890);
            GlStateManager.pushMatrix();
            GlStateManager.scale(4.0F, 4.0F, 1.0F);
            GlStateManager.translate(0.0625F, 0.0625F, 0.0625F);
            GlStateManager.matrixMode(5888);
        }
        else
        {
            EnumDyeColor color = te.getColor();
            int meta = color != null ? color.getMetadata() : 14;
            this.bindTexture(TEXTURES[meta & 15]);
        }

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableCull();

        if (te.hasWorldObj())
        {
            this.renderPiece(isHead, x, y, z, facing);
        }
        else
        {
            // Item form: there is no block, so draw both halves
            this.renderPiece(true, x, y, z, facing);
            this.renderPiece(false, x, y, z - 1.0D, facing);
        }

        GlStateManager.enableCull();

        if (destroyStage >= 0)
        {
            GlStateManager.matrixMode(5890);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(5888);
        }
    }

    /** The model's boxes stand upright, so each piece is laid flat and then turned to face the right way. */
    private void renderPiece(boolean isHead, double x, double y, double z, EnumFacing facing)
    {
        float angle = 0.0F;
        float offsetX = 0.0F;
        float offsetZ = 0.0F;

        switch (facing)
        {
            case SOUTH:
                angle = 180.0F;
                offsetX = 1.0F;
                offsetZ = 1.0F;
                break;
            case WEST:
                angle = -90.0F;
                offsetZ = 1.0F;
                break;
            case EAST:
                angle = 90.0F;
                offsetX = 1.0F;
                break;
            default:
                break;
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate((float)x + offsetX, (float)y + 0.5625F, (float)z + offsetZ);
        GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(angle, 0.0F, 0.0F, 1.0F);
        this.model.preparePiece(isHead);
        this.model.render();
        GlStateManager.popMatrix();
    }
}
