package net.minecraft.world;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** The limitedBlocks game rule: which things are left out of the creative menu. */
public class BlockLimit
{
    public static final String RULE = "limitedBlocks";
    private static Set<Item> hidden;

    /** The rule starts out on for these generation presets. */
    public static boolean defaultFor(int preset)
    {
        return preset == GenPreset.REVENTURE || preset == GenPreset.BETA;
    }

    public static boolean isHidden(ItemStack stack)
    {
        if (hidden == null)
        {
            hidden = buildHidden();
        }

        Item item = stack.getItem();

        if (hidden.contains(item))
        {
            return true;
        }

        // blocks where only some of the variants go
        Block block = Block.getBlockFromItem(item);
        int meta = stack.getMetadata();

        if (block == Blocks.STONE)
        {
            return meta >= 1 && meta <= 4; // granite and diorite, plain and polished
        }

        if (block == Blocks.DIRT)
        {
            return meta == 1 || meta == 2; // coarse dirt, podzol
        }

        if (block == Blocks.DOUBLE_PLANT)
        {
            return meta == 2 || meta == 3; // double tallgrass, large fern
        }

        if (block == Blocks.LOG || block == Blocks.LEAVES)
        {
            return (meta & 3) == 3; // jungle
        }

        if (block == Blocks.PLANKS || block == Blocks.SAPLING || block == Blocks.WOODEN_SLAB)
        {
            return (meta & 7) >= 3; // jungle, acacia, dark oak
        }

        return false;
    }

    private static Set<Item> buildHidden()
    {
        Set<Item> set = new HashSet<Item>();
        List<Block> blocks = Arrays.asList(new Block[] {
            Blocks.HARDENED_CLAY, Blocks.STAINED_HARDENED_CLAY, Blocks.PRISMARINE, Blocks.SEA_LANTERN, Blocks.MYCELIUM,
            Blocks.LOG2, Blocks.LEAVES2,
            Blocks.JUNGLE_STAIRS, Blocks.ACACIA_STAIRS, Blocks.DARK_OAK_STAIRS,
            Blocks.JUNGLE_FENCE, Blocks.ACACIA_FENCE, Blocks.DARK_OAK_FENCE,
            Blocks.JUNGLE_FENCE_GATE, Blocks.ACACIA_FENCE_GATE, Blocks.DARK_OAK_FENCE_GATE,
            Blocks.RED_SANDSTONE, Blocks.RED_SANDSTONE_STAIRS, Blocks.STONE_SLAB2
        });

        for (Block block : blocks)
        {
            set.add(Item.getItemFromBlock(block));
        }

        set.add(Items.JUNGLE_DOOR);
        set.add(Items.ACACIA_DOOR);
        set.add(Items.DARK_OAK_DOOR);
        set.add(Items.JUNGLE_BOAT);
        set.add(Items.ACACIA_BOAT);
        set.add(Items.DARK_OAK_BOAT);
        return set;
    }
}
