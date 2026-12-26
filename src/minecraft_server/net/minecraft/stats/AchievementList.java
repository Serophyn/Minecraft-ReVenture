package net.minecraft.stats;

import com.google.common.collect.Lists;
import java.util.List;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.JsonSerializableSet;

public class AchievementList
{
    /** Is the smallest column used to display a achievement on the GUI. */
    public static int minDisplayColumn;

    /** Is the smallest row used to display a achievement on the GUI. */
    public static int minDisplayRow;

    /** Is the biggest column used to display a achievement on the GUI. */
    public static int maxDisplayColumn;

    /** Is the biggest row used to display a achievement on the GUI. */
    public static int maxDisplayRow;
    public static final List<Achievement> ACHIEVEMENTS = Lists.<Achievement>newArrayList();
    public static final Achievement OPEN_INVENTORY = (new Achievement("achievement.openInventory", "openInventory", 0, -4, Items.BOOK, (Achievement)null)).initIndependentStat().registerStat();
    public static final Achievement MINE_WOOD = (new Achievement("achievement.mineWood", "mineWood", 0, -2, Blocks.LOG, OPEN_INVENTORY)).registerStat();
    public static final Achievement BUILD_WORK_BENCH = (new Achievement("achievement.buildWorkBench", "buildWorkBench", 0, 0, Blocks.CRAFTING_TABLE, MINE_WOOD)).registerStat();
    public static final Achievement FIRE_STARTING = (new Achievement("achievement.fireStarting", "fireStarting", 3, 0, Items.FIRE_STARTER, BUILD_WORK_BENCH)).registerStat();
    public static final Achievement CAMPFIRE = (new Achievement("achievement.campfire", "campfire", 3, -2, Blocks.CAMPFIRE, FIRE_STARTING)).registerStat();
    public static final Achievement SLEEPING_IN = (new Achievement("achievement.sleepingIn", "sleepingIn", 2, -1, new ItemStack(Items.BED,1,14), BUILD_WORK_BENCH)).registerStat();
    public static final Achievement BUILD_HOE = (new Achievement("achievement.buildHoe", "buildHoe", -5, 0, Items.WOODEN_HOE, BUILD_WORK_BENCH)).registerStat();
    public static final Achievement MAKE_BREAD = (new Achievement("achievement.makeBread", "makeBread", -7, 0, Items.BREAD, BUILD_HOE)).registerStat();
    public static final Achievement BAKE_CAKE = (new Achievement("achievement.bakeCake", "bakeCake", -7, -2, Items.CAKE, BUILD_HOE)).registerStat();
    public static final Achievement JAMMY = (new Achievement("achievement.jammy", "jammy", -5, -3, Items.JAM_BY_COLOR[14], BUILD_HOE)).registerStat();
    public static final Achievement SMOKED = (new Achievement("achievement.smoked", "smoked", -3, -2, Items.COOKED_BEEF, BUILD_HOE)).registerStat();
    public static final Achievement BUILD_PICKAXE = (new Achievement("achievement.buildPickaxe", "buildPickaxe", -3, 3, Items.WOODEN_PICKAXE, BUILD_WORK_BENCH)).registerStat();
    public static final Achievement BUILD_BETTER_PICKAXE = (new Achievement("achievement.buildBetterPickaxe", "buildBetterPickaxe", -3, 5, Items.STONE_PICKAXE, BUILD_PICKAXE)).registerStat();
    public static final Achievement OVERPOWERED = (new Achievement("achievement.overpowered", "overpowered", -1, 5, new ItemStack(Items.GOLDEN_APPLE,1,1), BUILD_BETTER_PICKAXE)).setSpecial().registerStat();
    public static final Achievement NEW_ORE = (new Achievement("achievement.newOre", "newOre", -3, 7, Blocks.COPPER_ORE, BUILD_BETTER_PICKAXE)).registerStat();
    public static final Achievement BUILD_FURNACE = (new Achievement("achievement.buildFurnace", "buildFurnace", -3, 9, Blocks.FURNACE, NEW_ORE)).registerStat();
    public static final Achievement COOK_FISH = (new Achievement("achievement.cookFish", "cookFish", -1, 9, Items.COOKED_FISH, BUILD_FURNACE)).registerStat();
    public static final Achievement EFFICIENCY = (new Achievement("achievement.efficiency", "efficiency", -5, 9, Items.LAVA_BUCKET, BUILD_FURNACE)).registerStat();
    public static final Achievement COPPER_PICK = (new Achievement("achievement.copperPick", "copperPick", -3, 11, Items.COPPER_PICKAXE, BUILD_FURNACE)).registerStat();
    public static final Achievement RUBIES = (new Achievement("achievement.rubies", "rubies", -5, 11, Items.RUBY, COPPER_PICK)).registerStat();
    public static final Achievement ACQUIRE_IRON = (new Achievement("achievement.acquireIron", "acquireIron", -3, 13, Items.IRON_INGOT, COPPER_PICK)).registerStat();
    public static final Achievement ON_A_RAIL = (new Achievement("achievement.onARail", "onARail", -5, 13, Blocks.RAIL, ACQUIRE_IRON)).setSpecial().registerStat();
    public static final Achievement FLINT_AND_STEEL = (new Achievement("achievement.flintAndSteel", "flintAndSteel", -1, 13, Items.FLINT_AND_STEEL, ACQUIRE_IRON)).registerStat();
    public static final Achievement LANTERN = (new Achievement("achievement.lantern", "lantern", -5, 14, Blocks.LANTERN, ACQUIRE_IRON)).registerStat();
    public static final Achievement SPYGLASS = (new Achievement("achievement.spyglass", "spyglass", -1, 14, net.minecraft.item.Item.getByNameOrId("spyglass"), ACQUIRE_IRON)).registerStat();
    public static final Achievement DIAMONDS = (new Achievement("achievement.diamonds", "diamonds", -3, 16, Items.DIAMOND, ACQUIRE_IRON)).registerStat();
    public static final Achievement DIAMONDS_TO_YOU = (new Achievement("achievement.diamondsToYou", "diamondsToYou", -5, 16, Items.DIAMOND, DIAMONDS)).registerStat();
    public static final Achievement ENCHANTMENTS = (new Achievement("achievement.enchantments", "enchantments", -1, 16, Blocks.ENCHANTING_TABLE, DIAMONDS)).registerStat();
    public static final Achievement OVERKILL = (new Achievement("achievement.overkill", "overkill", 1, 16, Items.DIAMOND_SWORD, ENCHANTMENTS)).setSpecial().registerStat();
    public static final Achievement BOOKCASE = (new Achievement("achievement.bookcase", "bookcase", -1, 15, Blocks.BOOKSHELF, ENCHANTMENTS)).registerStat();
    public static final Achievement PORTAL = (new Achievement("achievement.portal", "portal", -3, 18, Blocks.OBSIDIAN, DIAMONDS)).registerStat();
    public static final Achievement GHAST = (new Achievement("achievement.ghast", "ghast", -5, 18, Items.FIRE_CHARGE, PORTAL)).setSpecial().registerStat();
    public static final Achievement FORTRESS = (new Achievement("achievement.fortress", "fortress", -1, 18, Blocks.NETHER_BRICK, PORTAL)).registerStat();
    public static final Achievement BLAZE_ROD = (new Achievement("achievement.blazeRod", "blazeRod", 1, 18, Items.BLAZE_ROD, FORTRESS)).registerStat();
    public static final Achievement POTION = (new Achievement("achievement.potion", "potion", 1, 20, Items.POTIONITEM, BLAZE_ROD)).registerStat();
    public static final Achievement THE_END = (new Achievement("achievement.theEnd", "theEnd", 3, 18, Items.ENDER_EYE, BLAZE_ROD)).setSpecial().registerStat();
    public static final Achievement EXPLORE_ALL_BIOMES = (new Achievement("achievement.exploreAllBiomes", "exploreAllBiomes", 3, 20, Items.DIAMOND_BOOTS, THE_END)).setSerializableClazz(JsonSerializableSet.class).setSpecial().registerStat();
    public static final Achievement THE_END2 = (new Achievement("achievement.theEnd2", "theEnd2", 5, 18, Blocks.DRAGON_EGG, THE_END)).setSpecial().registerStat();
    public static final Achievement SPAWN_WITHER = (new Achievement("achievement.spawnWither", "spawnWither", 7, 18, new ItemStack(Items.SKULL,1,1), THE_END2)).registerStat();
    public static final Achievement KILL_WITHER = (new Achievement("achievement.killWither", "killWither", 7, 16, Items.NETHER_STAR, SPAWN_WITHER)).registerStat();
    public static final Achievement FULL_BEACON = (new Achievement("achievement.fullBeacon", "fullBeacon", 7, 14, Blocks.BEACON, KILL_WITHER)).setSpecial().registerStat();
    public static final Achievement BUILD_SWORD = (new Achievement("achievement.buildSword", "buildSword", 4, 3, Items.WOODEN_SWORD, BUILD_WORK_BENCH)).registerStat();
    public static final Achievement ANGRY_BIRDS = (new Achievement("achievement.angryBirds", "angryBirds", 4, 1, Items.SLINGSHOT, BUILD_SWORD)).registerStat();
    public static final Achievement KILL_ENEMY = (new Achievement("achievement.killEnemy", "killEnemy", 6, 3, Items.BONE, BUILD_SWORD)).registerStat();
    public static final Achievement SNIPE_SKELETON = (new Achievement("achievement.snipeSkeleton", "snipeSkeleton", 6, 1, Items.BOW, KILL_ENEMY)).setSpecial().registerStat();
    public static final Achievement CLASH = (new Achievement("achievement.clash", "clash", 8, 3, Items.IRON_SWORD, KILL_ENEMY)).registerStat();
    public static final Achievement NO_THANKS = (new Achievement("achievement.noThanks", "noThanks", 2, 4, Items.SHIELD, BUILD_SWORD)).registerStat();
    public static final Achievement KILL_COW = (new Achievement("achievement.killCow", "killCow", 4, 5, Items.LEATHER, BUILD_SWORD)).registerStat();
    public static final Achievement FLY_PIG = (new Achievement("achievement.flyPig", "flyPig", 6, 5, Items.SADDLE, KILL_COW)).setSpecial().registerStat();
    public static final Achievement BREED_COW = (new Achievement("achievement.breedCow", "breedCow", 4, 7, Items.WHEAT, KILL_COW)).registerStat();

    /* The icon is a grass block with a variant that has no model, so it draws as the missing texture */
    public static final Achievement FARLANDS = (new Achievement("achievement.farlands", "farlands", 3, -4, new ItemStack(Blocks.GRASS, 1, 1), OPEN_INVENTORY)).setSpecial().registerStat();

    /**
     * A stub functions called to make the static initializer for this class run.
     */
    public static void init()
    {
    }
}
