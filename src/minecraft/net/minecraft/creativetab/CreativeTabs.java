package net.minecraft.creativetab;

import java.util.List;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public abstract class CreativeTabs
{
    public static final CreativeTabs[] CREATIVE_TAB_ARRAY = new CreativeTabs[12];
    public static final CreativeTabs BUILDING_BLOCKS = new CreativeTabs(0, "buildingBlocks")
    {
        public Item getTabIconItem()
        {
            return Item.getItemFromBlock(Blocks.BRICK_BLOCK);
        }
    };
    public static final CreativeTabs DECORATIONS = new CreativeTabs(1, "decorations")
    {
        public Item getTabIconItem()
        {
            return Item.getItemFromBlock(Blocks.DOUBLE_PLANT);
        }
        public int getIconItemDamage()
        {
            return BlockDoublePlant.EnumPlantType.PAEONIA.getMeta();
        }
    };
    public static final CreativeTabs REDSTONE = new CreativeTabs(2, "redstone")
    {
        public Item getTabIconItem()
        {
            return Items.REDSTONE;
        }
    };
    public static final CreativeTabs TRANSPORTATION = new CreativeTabs(3, "transportation")
    {
        public Item getTabIconItem()
        {
            return Items.MINECART;
        }
    };
    public static final CreativeTabs MISC = (new CreativeTabs(4, "misc")
    {
        public Item getTabIconItem()
        {
            return Items.LAVA_BUCKET;
        }
    }).setRelevantEnchantmentTypes(new EnumEnchantmentType[] {EnumEnchantmentType.ALL});
    public static final CreativeTabs SEARCH = (new CreativeTabs(5, "search")
    {
        public Item getTabIconItem()
        {
            return Items.COMPASS;
        }
    }).setBackgroundImageName("item_search.png");
    public static final CreativeTabs FOOD = new CreativeTabs(6, "food")
    {
        public Item getTabIconItem()
        {
            return Items.APPLE;
        }
    };
    public static final CreativeTabs TOOLS = (new CreativeTabs(7, "tools")
    {
        public Item getTabIconItem()
        {
            return Items.IRON_AXE;
        }
    }).setRelevantEnchantmentTypes(new EnumEnchantmentType[] {EnumEnchantmentType.DIGGER, EnumEnchantmentType.FISHING_ROD, EnumEnchantmentType.BREAKABLE});
    public static final CreativeTabs COMBAT = (new CreativeTabs(8, "combat")
    {
        public Item getTabIconItem()
        {
            return Items.GOLDEN_SWORD;
        }
    }).setRelevantEnchantmentTypes(new EnumEnchantmentType[] {EnumEnchantmentType.ARMOR, EnumEnchantmentType.ARMOR_FEET, EnumEnchantmentType.ARMOR_HEAD, EnumEnchantmentType.ARMOR_LEGS, EnumEnchantmentType.ARMOR_CHEST, EnumEnchantmentType.BOW, EnumEnchantmentType.WEAPON});
    public static final CreativeTabs BREWING = new CreativeTabs(9, "brewing")
    {
        public Item getTabIconItem()
        {
            return Items.POTIONITEM;
        }
    };
    public static final CreativeTabs MATERIALS = new CreativeTabs(10, "materials")
    {
        public Item getTabIconItem()
        {
            return Items.STICK;
        }
    };
    public static final CreativeTabs INVENTORY = (new CreativeTabs(11, "inventory")
    {
        public Item getTabIconItem()
        {
            return Item.getItemFromBlock(Blocks.CHEST);
        }
    }).setBackgroundImageName("inventory.png").setNoScrollbar().setNoTitle();
    private final int tabIndex;
    private final String tabLabel;

    /** Texture to use. */
    private String theTexture = "items.png";
    private boolean hasScrollbar = true;

    /** Whether to draw the title in the foreground of the creative GUI */
    private boolean drawTitle = true;
    private EnumEnchantmentType[] enchantmentTypes;
    private ItemStack iconItemStack;

    public CreativeTabs(int index, String label)
    {
        this.tabIndex = index;
        this.tabLabel = label;
        CREATIVE_TAB_ARRAY[index] = this;
    }

    public int getTabIndex()
    {
        return this.tabIndex;
    }

    public String getTabLabel()
    {
        return this.tabLabel;
    }

    /**
     * Gets the translated Label.
     */
    public String getTranslatedTabLabel()
    {
        return "itemGroup." + this.getTabLabel();
    }

    public ItemStack getIconItemStack()
    {
        if (this.iconItemStack == null)
        {
            this.iconItemStack = new ItemStack(this.getTabIconItem(), 1, this.getIconItemDamage());
        }

        return this.iconItemStack;
    }

    public abstract Item getTabIconItem();

    public int getIconItemDamage()
    {
        return 0;
    }

    public String getBackgroundImageName()
    {
        return this.theTexture;
    }

    public CreativeTabs setBackgroundImageName(String texture)
    {
        this.theTexture = texture;
        return this;
    }

    public boolean drawInForegroundOfTab()
    {
        return this.drawTitle;
    }

    public CreativeTabs setNoTitle()
    {
        this.drawTitle = false;
        return this;
    }

    public boolean shouldHidePlayerInventory()
    {
        return this.hasScrollbar;
    }

    public CreativeTabs setNoScrollbar()
    {
        this.hasScrollbar = false;
        return this;
    }

    /**
     * returns index % 6
     */
    public int getTabColumn()
    {
        return this.tabIndex % 6;
    }

    /**
     * returns tabIndex < 6
     */
    public boolean isTabInFirstRow()
    {
        return this.tabIndex < 6;
    }

    /**
     * Returns the enchantment types relevant to this tab
     */
    public EnumEnchantmentType[] getRelevantEnchantmentTypes()
    {
        return this.enchantmentTypes;
    }

    /**
     * Sets the enchantment types for populating this tab with enchanting books
     */
    public CreativeTabs setRelevantEnchantmentTypes(EnumEnchantmentType... types)
    {
        this.enchantmentTypes = types;
        return this;
    }

    public boolean hasRelevantEnchantmentType(EnumEnchantmentType enchantmentType)
    {
        if (this.enchantmentTypes == null)
        {
            return false;
        }
        else
        {
            for (EnumEnchantmentType enumenchantmenttype : this.enchantmentTypes)
            {
                if (enumenchantmenttype == enchantmentType)
                {
                    return true;
                }
            }

            return false;
        }
    }

    /**
     * only shows items which have tabToDisplayOn == this
     */
    public void displayAllRelevantItems(List<ItemStack> p_78018_1_)
    {
        for (Item item : Item.REGISTRY)
        {
            if (item != null && item.getCreativeTab() == this)
            {
                item.getSubItems(item, this, p_78018_1_);
            }
        }

        /* Like with like. The sort is stable, so colours and damage values stay in their usual order */
        java.util.Collections.sort(p_78018_1_, new java.util.Comparator<ItemStack>()
        {
            public int compare(ItemStack a, ItemStack b)
            {
                return rank(a) - rank(b);
            }
        });

        if (this.getRelevantEnchantmentTypes() != null)
        {
            this.addEnchantmentBooksToList(p_78018_1_, this.getRelevantEnchantmentTypes());
        }
    }

    /* The order groups appear in. The first pattern a name fits wins; anything unlisted goes last */
    private static final String[] GROUPS = {
        /* terrain, ores, solid minerals */
        "grass|dirt|mycelium|grass_path|farmland|sand|gravel|clay|soul_sand|netherrack|end_stone|bedrock|obsidian|ice|packed_ice|snow|snow_layer",
        ".*_ore",
        "(gold|iron|diamond|lapis|emerald|redstone|coal|copper|ruby|quartz)_block",
        /* building */
        "stone|cobblestone|mossy_cobblestone|stonebrick|brick_block|.*sandstone|nether_brick|red_nether_brick|prismarine|purpur_block|purpur_pillar|end_bricks|magma|bone_block",
        "log.*|planks",
        ".*_stairs",
        ".*_slab.*",
        ".*fence|.*fence_gate|cobblestone_wall|iron_bars",
        ".*_door|trapdoor|iron_trapdoor",
        ".*glass|.*glass_pane",
        "wool|carpet|hardened_clay|stained_hardened_clay",
        /* plants */
        "sapling|leaves.*",
        "yellow_flower|red_flower|double_plant|tallgrass|deadbush|bush|.*mushroom|vine|waterlily|cactus",
        ".*seeds|wheat|reeds|berry.*",
        /* lights and furniture */
        "torch|lantern|campfire|glowstone|sea_lantern|lit_pumpkin|end_rod|.*redstone_lamp",
        "crafting_table|furnace|chest|trapped_chest|ender_chest|anvil|enchanting_table|brewing_stand|cauldron|beacon|jukebox|noteblock|bookshelf|bed",
        /* redstone and travel */
        "redstone|redstone_torch|repeater|comparator",
        "lever|.*_button|.*_pressure_plate|tripwire_hook|daylight_detector",
        "piston|sticky_piston|dispenser|dropper|hopper|tnt|slime",
        ".*rail",
        ".*minecart",
        ".*boat|saddle|carrot_on_a_stick|elytra|lead",
        /* tools, then weapons, then armour in sets */
        ".*_pickaxe",
        ".*_axe",
        ".*_shovel",
        ".*_hoe",
        "shears|flint_and_steel|fire_starter|fishing_rod|compass|clock|spyglass|.*map|name_tag",
        ".*_sword",
        "bow|slingshot|arrow|spectral_arrow|tipped_arrow|shield",
        ".*_(helmet|chestplate|leggings|boots)",
        ".*horse_armor",
        /* food, raw beside cooked */
        "apple|golden_apple|bread|.*melon|carrot|golden_carrot|.*potato|beetroot|cookie|cake|pumpkin_pie|chorus_fruit",
        ".*porkchop|.*beef|.*chicken|.*mutton|.*rabbit|.*fish",
        ".*stew|.*soup|milk_bucket",
        /* materials */
        "coal|diamond|emerald|ruby|.*_ingot|gold_nugget|quartz|flint|.*brick",
        "stick|string|feather|leather|bone|gunpowder|slime_ball|paper|book|sugar|egg|snowball",
        "bucket|water_bucket|lava_bucket",
        ".*potion|glass_bottle|experience_bottle|dragon_breath",
        "record_.*"
    };
    private static final String[] RANK_MATERIALS = {"wooden", "leather", "stone", "chainmail", "iron", "copper", "golden", "diamond"};

    private static int rank(ItemStack stack)
    {
        String name = ((net.minecraft.util.ResourceLocation)Item.REGISTRY.getNameForObject(stack.getItem())).getResourcePath();
        int group = 0;

        while (group < GROUPS.length && !name.matches(GROUPS[group]))
        {
            ++group;
        }

        int material = 0;

        while (material < RANK_MATERIALS.length && !name.startsWith(RANK_MATERIALS[material] + "_"))
        {
            ++material;
        }

        /* Within a group: by material, and for armour head to toe */
        int piece = name.endsWith("_helmet") ? 0 : (name.endsWith("_chestplate") ? 1 : (name.endsWith("_leggings") ? 2 : 3));
        return group * 100 + material * 4 + piece;
    }

    /**
     * Adds the enchantment books from the supplied EnumEnchantmentType to the given list.
     */
    public void addEnchantmentBooksToList(List<ItemStack> itemList, EnumEnchantmentType... enchantmentType)
    {
        for (Enchantment enchantment : Enchantment.REGISTRY)
        {
            if (enchantment != null && enchantment.type != null)
            {
                boolean flag = false;

                for (int i = 0; i < enchantmentType.length && !flag; ++i)
                {
                    if (enchantment.type == enchantmentType[i])
                    {
                        flag = true;
                    }
                }

                if (flag)
                {
                    itemList.add(Items.ENCHANTED_BOOK.getEnchantedItemStack(new EnchantmentData(enchantment, enchantment.getMaxLevel())));
                }
            }
        }
    }
}
