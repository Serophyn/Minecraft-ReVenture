package net.minecraft.client.vr;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.potion.PotionHelper;
import net.minecraft.item.Item;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.client.gui.inventory.GuiDispenser;
import net.minecraft.client.gui.inventory.GuiBrewingStand;
import net.minecraft.client.gui.GuiHopper;
import net.minecraft.client.gui.GuiRepair;
import net.minecraft.client.gui.GuiEnchantment;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiFurnace;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.item.EntityMinecartContainer;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityEnchantmentTable;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityWorkbench;
import org.lwjgl.opengl.GL11;

/**
 * Using crafting tables, furnaces, anvils, enchanting tables, brewing stands and storage with your hands instead of their menus. The idea comes from ImmersiveMC.
 * It sends the same clicks the menus would, without showing them, so it needs nothing from the server.
 * Sneak while using a block to get the normal behaviour.
 */
public class QuickHands
{
    /* The crafting table texture has a square every 3 of its 16 pixels */
    private static final double SPACING = 3.0D / 16.0D;
    /* How far apart the floating slots of chests, hoppers and dispensers are */
    private static final double SLOT_GAP = 0.14D;
    private static final int FURNACE = 1, STORE = 2, BREW = 4, ANVIL = 5, ENCHANT = 6, BEACON = 7, SURVEY = 8;

    /* The three enchantments on offer: level, enchantment, its strength */
    private static int[][] offers;
    /* 0 plain, 1 level II, 2 with Regeneration */
    private static int second;
    private static final int[] PRIMARY_LEVELS = {1, 1, 2, 2, 3};

    /* Beacon powers: effect, levels needed, second effect (0 none) */
    private static final int[][] POWERS = {{1, 1, 0}, {3, 1, 0}, {11, 2, 0}, {8, 2, 0}, {5, 3, 0},
        {1, 4, 1}, {3, 4, 3}, {11, 4, 11}, {8, 4, 8}, {5, 4, 5},
        {1, 4, 10}, {3, 4, 10}, {11, 4, 10}, {8, 4, 10}, {5, 4, 10}};
    private static final String[] EFFECTS = {"Speed", "Haste", "Resistance", "Jump Boost", "Strength"};
    private static int power;
    private static ItemStack payment;

    /* The menu being waited for, or 0 */
    private static int waiting;
    private static int age, settle;
    private static Container open;
    /* Some stations take a few round trips to the server */
    private static int step;
    private static int choice;
    /* The block the laid out items belong to */
    private static Block station;
    private static long lastUse;

    /* What is laid out on top of a crafting table. Nothing leaves your inventory until you craft */
    private static final ItemStack[] grid = new ItemStack[9];
    private static BlockPos table;
    private static Object tableWorld;
    /* Which way was "up the grid" when the first thing was put down */
    private static EnumFacing away;

    /* The crafting square the right hand is over, for the highlight */
    private static BlockPos hoverTable;
    private static int hoverCell;
    private static boolean lifted = true;
    /* What each station was last seen holding */
    private static final java.util.Map<BlockPos, ItemStack[]> seen = new java.util.concurrent.ConcurrentHashMap<BlockPos, ItemStack[]>();
    private static Object seenWorld;
    private static BlockPos using;

    /* The furnace, stand or chest whose items are floating, and when to forget it */
    private static BlockPos focus;
    private static long focusUntil;
    /* What a furnace or stand last said it was doing */
    private static final java.util.Map<BlockPos, NBTTagCompound> progress = new java.util.HashMap<BlockPos, NBTTagCompound>();
    /* The slot your hand asked for, or -1, and what was floating there */
    private static int target = -1;
    private static ItemStack wanted;
    /* The floating spot your right hand is on, or -1 */
    private static int nearSlot = -1;

    /** One place above a block where an item floats. */
    private static class Spot
    {
        final int slot;
        final ItemStack stack;
        final Vec3d at;

        Spot(int slot, ItemStack stack, Vec3d at)
        {
            this.slot = slot;
            this.stack = stack;
            this.at = at;
        }
    }

    private static final int CART = net.minecraft.tileentity.StationPeek.CART;

    /* What is at a focused spot. A minecart is kept as a made-up position, and treated like a hopper */
    private static Block kind(Minecraft mc, BlockPos pos)
    {
        if (pos.getY() == CART)
        {
            return mc.theWorld.getEntityByID(pos.getX()) instanceof EntityMinecartContainer && !mc.theWorld.getEntityByID(pos.getX()).isDead ? Blocks.HOPPER : Blocks.AIR;
        }

        return mc.theWorld.getBlockState(pos).getBlock();
    }

    private static double distanceSq(Minecraft mc, BlockPos pos)
    {
        Entity cart = pos.getY() == CART ? mc.theWorld.getEntityByID(pos.getX()) : null;
        return cart != null ? mc.thePlayer.getDistanceSqToEntity(cart) : mc.thePlayer.getDistanceSq(pos);
    }

    /* Things that open and shut to show their slots */
    private static boolean isContainer(Block block)
    {
        return isStorage(block);
    }

    /* A solid block on top leaves no room above, so things move to the side you're on */
    private static boolean covered(Minecraft mc, BlockPos pos)
    {
        return pos.getY() != CART && mc.theWorld.getBlockState(pos.up()).isNormalCube();
    }

    private static EnumFacing toward(Minecraft mc, BlockPos pos)
    {
        double dx = mc.thePlayer.posX - pos.getX() - 0.5D, dz = mc.thePlayer.posZ - pos.getZ() - 0.5D;
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0.0D ? EnumFacing.EAST : EnumFacing.WEST) : (dz > 0.0D ? EnumFacing.SOUTH : EnumFacing.NORTH);
    }

    private static boolean isFurnace(Block block)
    {
        return block == Blocks.FURNACE || block == Blocks.LIT_FURNACE;
    }

    private static boolean isStorage(Block block)
    {
        return block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.ENDER_CHEST || block == Blocks.HOPPER || block == Blocks.DISPENSER || block == Blocks.DROPPER;
    }

    private static boolean isChest(Block block)
    {
        return block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.ENDER_CHEST;
    }

    /** The other half of a double chest, or null. */
    private static BlockPos partner(Minecraft mc, BlockPos pos)
    {
        Block block = mc.theWorld.getBlockState(pos).getBlock();

        if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST)
        {
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL)
            {
                if (mc.theWorld.getBlockState(pos.offset(side)).getBlock() == block)
                {
                    return pos.offset(side);
                }
            }
        }

        return null;
    }

    /* The chest you've opened. Its items only float while it is */
    private static BlockPos openChest;

    static boolean isChestAt(Minecraft mc, BlockPos pos)
    {
        return isChest(mc.theWorld.getBlockState(pos).getBlock());
    }

    static boolean chestOpen(Minecraft mc, BlockPos pos)
    {
        return openChest != null && (openChest.equals(pos) || openChest.equals(partner(mc, pos)));
    }

    static void openChest(Minecraft mc, BlockPos pos, boolean open)
    {
        if (open && (!VR.quickHands() || !VR.floatingItems() || isChest(kind(mc, pos)) && covered(mc, pos)))
        {
            return;
        }

        openChest = open ? pos : null;
        focus = openChest;
        focusUntil = mc.theWorld.getTotalWorldTime() + 40L;
    }

    /* The chest whose lid is being held open for you */
    private static BlockPos lidOpen;

    /** Swings the lid of the chest you're using, only on your own screen. */
    private static void lid(Minecraft mc, EntityPlayerSP player)
    {
        BlockPos want = null;

        if (focus != null && VR.quickHands() && VR.floatingItems() && !player.isSneaking() && !player.isSpectator()
                && isChest(kind(mc, focus)) && !mc.theWorld.getBlockState(focus.up()).isNormalCube())
        {
            want = focus;
            BlockPos other = partner(mc, focus);

            /* Both halves count as the same chest */
            if (lidOpen != null && lidOpen.equals(other))
            {
                want = lidOpen;
            }
        }

        if (lidOpen != null && !lidOpen.equals(want))
        {
            swing(mc, player, lidOpen, false);
        }

        if (want != null)
        {
            swing(mc, player, want, true);
        }

        lidOpen = want;
    }

    private static void swing(Minecraft mc, EntityPlayerSP player, BlockPos pos, boolean open)
    {
        BlockPos[] halves = {pos, partner(mc, pos)};
        boolean changed = open ? !pos.equals(lidOpen) : true;

        for (BlockPos half : halves)
        {
            TileEntity tile = half == null ? null : mc.theWorld.getTileEntity(half);

            if (tile instanceof net.minecraft.tileentity.TileEntityChest)
            {
                net.minecraft.tileentity.TileEntityChest chest = (net.minecraft.tileentity.TileEntityChest)tile;
                chest.numPlayersUsing = open ? Math.max(1, chest.numPlayersUsing) : 0;
            }
            else if (tile instanceof net.minecraft.tileentity.TileEntityEnderChest)
            {
                net.minecraft.tileentity.TileEntityEnderChest chest = (net.minecraft.tileentity.TileEntityEnderChest)tile;
                chest.numPlayersUsing = open ? Math.max(1, chest.numPlayersUsing) : 0;
            }
        }

        if (changed)
        {
            boolean ender = mc.theWorld.getBlockState(pos).getBlock() == Blocks.ENDER_CHEST;
            mc.theWorld.playSound(player, pos, ender ? (open ? net.minecraft.init.SoundEvents.BLOCK_ENDERCHEST_OPEN : net.minecraft.init.SoundEvents.BLOCK_ENDERCHEST_CLOSE)
                    : (open ? net.minecraft.init.SoundEvents.BLOCK_CHEST_OPEN : net.minecraft.init.SoundEvents.BLOCK_CHEST_CLOSE), net.minecraft.util.SoundCategory.BLOCKS, 0.5F, 1.0F);
        }
    }

    private static boolean isStation(Block block)
    {
        return VR.immersive(block) && (isFurnace(block) || block == Blocks.BREWING_STAND || block == Blocks.BEACON || isStorage(block));
    }

    /** The server's answer about a furnace or brewing stand. */
    public static void peeked(PacketBuffer data)
    {
        try
        {
            BlockPos pos = data.readBlockPos();
            NBTTagCompound tag = data.readNBTTagCompoundFromBuffer();

            if (tag == null)
            {
                return;
            }

            ItemStack[] items = new ItemStack[tag.hasKey("Size") ? tag.getInteger("Size") : (tag.hasKey("BrewTime") ? 5 : 3)];
            NBTTagList list = tag.getTagList("Items", 10);

            for (int i = 0; i < list.tagCount(); ++i)
            {
                NBTTagCompound item = list.getCompoundTagAt(i);
                int slot = item.getByte("Slot") & 255;

                if (slot >= 0 && slot < items.length)
                {
                    items[slot] = ItemStack.loadItemStackFromNBT(item);
                }
            }

            seen.put(pos, items);
            progress.put(pos, tag);
        }
        catch (java.io.IOException e)
        {
            System.out.println("[VR] Couldn't read a furnace update: " + e);
        }
    }

    /** Keeps hold of the last block you looked at, so its items stay up while you reach for them. */
    private static void focus(Minecraft mc, EntityPlayerSP player)
    {
        RayTraceResult hit = mc.objectMouseOver;
        long now = mc.theWorld.getTotalWorldTime();
        /* While the cursor is on a block's floating items, the block behind them doesn't steal it away */
        boolean reaching = focus != null && isStation(kind(mc, focus)) && (underCursor(mc, 0.3D) != null || beaconCard(mc) >= 0);

        if (reaching)
        {
            focusUntil = now + 40L;
        }
        else if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && isStation(mc.theWorld.getBlockState(hit.getBlockPos()).getBlock())
                && !isContainer(mc.theWorld.getBlockState(hit.getBlockPos()).getBlock()))
        {
            focus = hit.getBlockPos();
            focusUntil = now + 40L;
            openChest = null;
        }
        else if (openChest != null)
        {
            focus = openChest;
            focusUntil = now + 40L;
        }

        if (openChest != null && (distanceSq(mc, openChest) > 36.0D || !isContainer(kind(mc, openChest))))
        {
            openChest = null;
            focus = null;
        }

        if (focus == null)
        {
            return;
        }

        if (now > focusUntil || distanceSq(mc, focus) > 36.0D || !isStation(kind(mc, focus)))
        {
            focus = null;
        }
    }

    /** Where everything floats over a block, with left and right as you see them. */
    private static java.util.List<Spot> spots(Minecraft mc, BlockPos pos)
    {
        java.util.List<Spot> spots = new java.util.ArrayList<Spot>();
        Block block = kind(mc, pos);
        ItemStack[] items = seen.get(pos);
        EnumFacing toYou = toward(mc, pos);
        EnumFacing right = toYou.getOpposite().rotateY();

        if (isFurnace(block))
        {
            /* Above the block, or in front of it when something sits on top */
            boolean front = covered(mc, pos);
            double out = front ? 0.65D : 0.0D, drop = front ? 0.8D : 0.0D;
            BlockPos at = pos;
            /* What cooks on the top left, fuel under it, the result on the right */
            front(spots, items, at, right, toYou, out, 0, -0.3D, 1.6D - drop);
            front(spots, items, at, right, toYou, out, 1, -0.3D, 1.15D - drop);
            front(spots, items, at, right, toYou, out, 2, 0.3D, 1.375D - drop);
        }
        else if (block == Blocks.BREWING_STAND)
        {
            /* In front of the stand: bottles low down, the ingredient and blaze powder above */
            for (int bottle = 0; bottle < 3; ++bottle)
            {
                front(spots, items, pos, right, toYou, 0.45D, bottle, (bottle - 1) * 0.3D, 0.25D);
            }

            front(spots, items, pos, right, toYou, 0.45D, 3, 0.0D, 0.75D);
            front(spots, items, pos, right, toYou, 0.45D, 4, -0.35D, 0.65D);
        }
        else if (block == Blocks.HOPPER || block == Blocks.DISPENSER || block == Blocks.DROPPER)
        {
            if (items != null)
            {
                Entity cart = pos.getY() == CART ? mc.theWorld.getEntityByID(pos.getX()) : null;
                int columns = items.length == 5 ? 5 : (items.length == 9 ? 3 : 9);
                int rows = items.length / columns;
                boolean front = cart == null && covered(mc, pos);
                double cx = cart != null ? cart.posX : pos.getX() + 0.5D + (front ? toYou.getFrontOffsetX() * 0.65D : 0.0D);
                double cz = cart != null ? cart.posZ : pos.getZ() + 0.5D + (front ? toYou.getFrontOffsetZ() * 0.65D : 0.0D);
                double base = cart != null ? cart.posY + 1.15D : pos.getY() + (front ? 0.25D : 1.3D);

                for (int slot = 0; slot < rows * columns; ++slot)
                {
                    double side = (slot % columns - (columns - 1) / 2.0D) * SLOT_GAP;
                    spots.add(new Spot(slot, items[slot], new Vec3d(cx + right.getFrontOffsetX() * side, base + (rows - 1 - slot / columns) * SLOT_GAP, cz + right.getFrontOffsetZ() * side)));
                }
            }
        }
        else if (isChest(block) && items != null)
        {
            /* Every slot has its own place, laid out like the menu with the first row on top */
            BlockPos other = partner(mc, pos);
            double cx = pos.getX() + 0.5D, cz = pos.getZ() + 0.5D;

            if (other != null)
            {
                cx = (cx + other.getX() + 0.5D) / 2.0D;
                cz = (cz + other.getZ() + 0.5D) / 2.0D;
                /* A double chest is always faced from one of its long sides */
                toYou = other.getX() != pos.getX() ? (mc.thePlayer.posZ > cz ? EnumFacing.SOUTH : EnumFacing.NORTH) : (mc.thePlayer.posX > cx ? EnumFacing.EAST : EnumFacing.WEST);
                right = toYou.getOpposite().rotateY();
            }

            int rows = items.length / 9;

            for (int slot = 0; slot < rows * 9; ++slot)
            {
                double side = (slot % 9 - 4) * SLOT_GAP;
                spots.add(new Spot(slot, items[slot], new Vec3d(cx + right.getFrontOffsetX() * side, pos.getY() + 1.15D + (rows - 1 - slot / 9) * SLOT_GAP, cz + right.getFrontOffsetZ() * side)));
            }
        }
        else if (items != null)
        {
            int count = 0, shown = 0;

            for (ItemStack stack : items)
            {
                count += stack != null ? 1 : 0;
            }

            for (int slot = 0; slot < items.length && shown < 27; ++slot)
            {
                if (items[slot] == null)
                {
                    continue;
                }

                int row = shown / 9;
                add(spots, items, pos, right, slot, (shown % 9 - (Math.min(9, count - row * 9) - 1) / 2.0D) * 0.28D, 1.25D + row * 0.35D);
                ++shown;
            }
        }

        return spots;
    }

    private static void front(java.util.List<Spot> spots, ItemStack[] items, BlockPos pos, EnumFacing right, EnumFacing toYou, double out, int slot, double side, double up)
    {
        ItemStack stack = items != null && slot < items.length ? items[slot] : null;
        spots.add(new Spot(slot, stack, new Vec3d(pos.getX() + 0.5D + right.getFrontOffsetX() * side + toYou.getFrontOffsetX() * out, pos.getY() + up,
                pos.getZ() + 0.5D + right.getFrontOffsetZ() * side + toYou.getFrontOffsetZ() * out)));
    }

    private static void add(java.util.List<Spot> spots, ItemStack[] items, BlockPos pos, EnumFacing right, int slot, double side, double up)
    {
        ItemStack stack = items != null && slot < items.length ? items[slot] : null;
        spots.add(new Spot(slot, stack, new Vec3d(pos.getX() + 0.5D + right.getFrontOffsetX() * side, pos.getY() + up, pos.getZ() + 0.5D + right.getFrontOffsetZ() * side)));
    }

    /** The spot under your hand that would do something if you gripped now, or null. */
    private static Spot reachable(Minecraft mc, EntityPlayerSP player, Vec3d hand)
    {
        if (focus == null || !VR.floatingItems() || player.isSneaking())
        {
            return null;
        }

        Block block = kind(mc, focus);
        ItemStack held = player.getHeldItemMainhand();
        Spot best = null;
        double near = 0.2D;

        for (Spot spot : spots(mc, focus))
        {
            double away = spot.at.distanceTo(hand);

            if (away < near)
            {
                near = away;
                best = spot;
            }
        }

        if (best == null || held == null)
        {
            return best != null && best.stack != null ? best : null;
        }

        if (isFurnace(block))
        {
            return best.slot == 0 && FurnaceRecipes.instance().getSmeltingResult(held) != null || best.slot == 1 && TileEntityFurnace.isItemFuel(held) ? best : null;
        }

        return block != Blocks.BREWING_STAND || goesInBrewingStand(held) ? best : null;
    }

    /** Takes what your hand is on, or puts what you're holding there. */
    private static void handle(Minecraft mc, EntityPlayerSP player)
    {
        int slot = player.inventory.currentItem;
        ItemStack held = player.getHeldItemMainhand();
        int end = open.inventorySlots.size() - 36;
        int at = target;

        /* A double chest numbers its halves differently, so go by the item */
        if (waiting == STORE && wanted != null && (at >= end || !same(open.getSlot(at).getStack(), wanted)))
        {
            for (int i = 0; i < end; ++i)
            {
                if (same(open.getSlot(i).getStack(), wanted))
                {
                    at = i;
                    break;
                }
            }
        }

        if (at >= end)
        {
            return;
        }

        if (held == null)
        {
            if (open.getSlot(at).getHasStack())
            {
                click(mc, at, 0, ClickType.PICKUP);
                click(mc, ownSlot(slot), 0, ClickType.PICKUP);
            }

            return;
        }

        if (waiting == STORE && !fits(at, held))
        {
            at = roomFor(held);
        }

        if (at < 0 || !open.getSlot(at).isItemValid(held) || !fits(at, held))
        {
            say(player, "There's no room for that there");
        }
        else if (VR.quickAmount() > 0)
        {
            move(mc, ownSlot(slot), at);
        }
        else
        {
            click(mc, ownSlot(slot), 0, ClickType.PICKUP);
            click(mc, at, 0, ClickType.PICKUP);

            if (player.inventory.getItemStack() != null)
            {
                click(mc, ownSlot(slot), 0, ClickType.PICKUP);
            }
        }
    }

    /** True while items are laid out on this block. */
    static boolean inUse(BlockPos pos)
    {
        Minecraft mc = Minecraft.getMinecraft();
        return pos.equals(table) || bench(mc, pos) != null && !bench(mc, pos).isEmpty();
    }

    /** Tapping a crafting table with your right hand works like using that square. */
    private static void tap(Minecraft mc, EntityPlayerSP player)
    {
        hoverTable = null;
        boolean able = VR.quickHands() && mc.currentScreen == null && !player.isSneaking() && !player.isSpectator();
        RayTraceResult look = mc.objectMouseOver;

        /* The highlighted square is the one under your cursor */
        if (able && look != null && look.typeOfHit == RayTraceResult.Type.BLOCK && look.sideHit == EnumFacing.UP
                && mc.theWorld.getBlockState(look.getBlockPos()).getBlock() == Blocks.CRAFTING_TABLE && VR.immersive(Blocks.CRAFTING_TABLE))
        {
            hoverTable = look.getBlockPos();
            hoverCell = cell(hoverTable, facing(mc, hoverTable), look.hitVec);
        }

        Vec3d[] at = able ? VR.hand(player, 1.0F, 1) : null;

        if (at == null)
        {
            return;
        }

        BlockPos pos = new BlockPos(at[0].xCoord, at[0].yCoord - 0.3D, at[0].zCoord);
        double height = at[0].yCoord - pos.getY() - 1.0D;

        if (mc.theWorld.getBlockState(pos).getBlock() != Blocks.CRAFTING_TABLE || !VR.immersive(Blocks.CRAFTING_TABLE) || height < -0.1D || height > 0.35D)
        {
            lifted = true;
            return;
        }

        int under = cell(pos, facing(mc, pos), at[0]);

        if (height > 0.18D)
        {
            lifted = true;
        }
        else if (height < 0.1D && lifted)
        {
            lifted = false;

            if (square(mc, pos, under))
            {
                VR.buzz(1, 1200);
            }
        }
    }

    private static int cell(BlockPos pos, EnumFacing forward, Vec3d at)
    {
        double x = at.xCoord - pos.getX() - 0.5D;
        double z = at.zCoord - pos.getZ() - 0.5D;
        EnumFacing right = forward.rotateY();
        int column = MathHelper.clamp_int(MathHelper.floor_double((x * right.getFrontOffsetX() + z * right.getFrontOffsetZ()) / SPACING + 1.5D), 0, 2);
        int row = MathHelper.clamp_int(MathHelper.floor_double(1.5D - (x * forward.getFrontOffsetX() + z * forward.getFrontOffsetZ()) / SPACING), 0, 2);
        return row * 3 + column;
    }

    /** In your own world, asks the server thread what is inside, so smelting can be watched as it happens. */
    private static void watch(final Minecraft mc, EntityPlayerSP player)
    {
        if (seenWorld != mc.theWorld)
        {
            seen.clear();
            progress.clear();
            focus = null;
            openChest = null;
            seenWorld = mc.theWorld;
        }

        if (VR.quickHands() && focus != null && player.ticksExisted % 5 == 0)
        {
            Block block = kind(mc, focus);

            if (isFurnace(block) || block == Blocks.BREWING_STAND || isStorage(block))
            {
                PacketBuffer data = new PacketBuffer(Unpooled.buffer());
                data.writeBlockPos(focus);
                mc.getConnection().sendPacket(new CPacketCustomPayload(net.minecraft.tileentity.StationPeek.CHANNEL, data));
                return;
            }
        }

        final net.minecraft.server.integrated.IntegratedServer server = mc.getIntegratedServer();

        if (!VR.quickHands() || server == null || player.ticksExisted % 5 != 0 || focus == null || !kind(mc, focus).hasTileEntity()
                || isStorage(kind(mc, focus)))
        {
            return;
        }

        final BlockPos pos = focus;
        final int dimension = player.dimension;

        server.addScheduledTask(new Runnable()
        {
            public void run()
            {
                Object tile = server.worldServerForDimension(dimension).getTileEntity(pos);

                if (tile instanceof IInventory)
                {
                    IInventory inventory = (IInventory)tile;
                    ItemStack[] copy = new ItemStack[inventory.getSizeInventory()];

                    for (int i = 0; i < copy.length; ++i)
                    {
                        copy[i] = ItemStack.copyItemStack(inventory.getStackInSlot(i));
                    }

                    seen.put(pos, copy);
                }
            }
        });
    }

    /** Called when the use button is pressed. True if it was dealt with here. */
    public static boolean use(Minecraft mc)
    {
        if (waiting != 0)
        {
            return true;
        }

        EntityPlayerSP player = mc.thePlayer;
        RayTraceResult hit = mc.objectMouseOver;

        /* Hearts only: the click still does what it normally would */
        if (!VR.isActive() && VR.quickHands() && VR.enabled("im_pet") && hit != null && hit.entityHit instanceof net.minecraft.entity.passive.EntityAnimal && player.getHeldItemMainhand() == null)
        {
            mc.theWorld.spawnParticle(net.minecraft.util.EnumParticleTypes.HEART, hit.entityHit.posX, hit.entityHit.posY + hit.entityHit.height + 0.2D, hit.entityHit.posZ, 0.0D, 0.0D, 0.0D, new int[0]);
        }

        if (VR.quickHands() && !player.isSneaking() && !player.isSpectator())
        {
            TileEntityWorkbench bench = lookedAt(mc);

            if (bench != null)
            {
                long time = mc.theWorld.getTotalWorldTime();

                if (time < lastUse || time - lastUse >= 6L)
                {
                    send(mc, bench.getPos(), TileEntityWorkbench.RESULT);
                }

                lastUse = time;
                return true;
            }
        }

        if (VR.quickHands() && !player.isSneaking() && !player.isSpectator() && player.getHeldItemMainhand() == null && grabFloating(mc, player))
        {
            return true;
        }

        if (VR.quickHands() && !player.isSneaking() && !player.isSpectator() && clickCard(mc, player))
        {
            return true;
        }

        /* An empty hand on a storage minecart shows what it carries. Sneak for its menu */
        if (VR.quickHands() && VR.floatingItems() && VR.immersive(Blocks.HOPPER) && hit != null && hit.entityHit instanceof EntityMinecartContainer && player.getHeldItemMainhand() == null
                && !player.isSneaking() && !player.isSpectator())
        {
            long time = mc.theWorld.getTotalWorldTime();

            if (time < lastUse || time - lastUse >= 6L)
            {
                BlockPos key = new BlockPos(hit.entityHit.getEntityId(), CART, 0);
                openChest(mc, key, !chestOpen(mc, key));
            }

            lastUse = time;
            return true;
        }

        /* Use with the cursor on a floating item takes it, or puts what you hold there */
        Spot spot = VR.quickHands() && !player.isSpectator() ? pointed(mc, player) : null;

        if (spot != null)
        {
            long time = mc.theWorld.getTotalWorldTime();
            boolean again = time >= lastUse && time - lastUse < 6L;
            lastUse = time;

            if (!again)
            {
                Block at = kind(mc, focus);
                request(mc, isFurnace(at) ? FURNACE : (at == Blocks.BREWING_STAND ? BREW : STORE),
                        new RayTraceResult(new Vec3d(focus.getX() + 0.5D, focus.getY() + 1.0D, focus.getZ() + 0.5D), EnumFacing.UP, focus));
                target = spot.slot;
                wanted = ItemStack.copyItemStack(spot.stack);
                VR.buzz(1, 2000);
            }

            return true;
        }

        if (!VR.quickHands() || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || player.isSneaking() || player.isSpectator())
        {
            return false;
        }

        BlockPos pos = hit.getBlockPos();
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        ItemStack held = player.getHeldItemMainhand();
        boolean furnace = block == Blocks.FURNACE || block == Blocks.LIT_FURNACE;
        boolean brewing = block == Blocks.BREWING_STAND;
        boolean storage = block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.ENDER_CHEST || block == Blocks.HOPPER || block == Blocks.DISPENSER || block == Blocks.DROPPER;
        boolean laysOut = block == Blocks.ANVIL || block == Blocks.ENCHANTING_TABLE;

        if (!VR.immersive(block))
        {
            return false;
        }

        if (block == Blocks.CRAFTING_TABLE)
        {
            /* The sides still open the menu */
            if (hit.sideHit != EnumFacing.UP)
            {
                return false;
            }

            long time = mc.theWorld.getTotalWorldTime();

            if (time >= lastUse && time - lastUse < 6L)
            {
                lastUse = time;
                return true;
            }

            TileEntityWorkbench bench = bench(mc, pos);
            boolean used = square(mc, pos, cell(pos, facing(mc, pos), hit.hitVec)) || bench != null && !bench.isEmpty();

            if (used)
            {
                lastUse = time;
            }

            return used;
        }

        if (block == Blocks.BEACON)
        {
            return beacon(mc, player, hit, held);
        }

        if (!furnace && !brewing && !storage && !laysOut)
        {
            return false;
        }

        /* A held button repeats every few ticks: only the first press counts */
        long now = mc.theWorld.getTotalWorldTime();
        boolean repeat = now >= lastUse && now - lastUse < 6L;
        lastUse = now;

        if (repeat)
        {
            return true;
        }

        if (laysOut)
        {
            if (!pos.equals(table) || tableWorld != mc.theWorld || block != station)
            {
                clear();
            }

            return block == Blocks.ANVIL ? anvil(mc, player, hit, pos, held) : enchantingTable(mc, player, hit, pos, held);
        }

        /* An empty hand shows what's inside and hides it again. In a headset you flip the lid instead */
        if (isContainer(block) && held == null && VR.floatingItems())
        {
            if (!VR.handsOnly() || !isChest(block))
            {
                openChest(mc, pos, !chestOpen(mc, pos));
            }

            return true;
        }

        if (storage && held == null)
        {
            return false;
        }

        if (furnace && held != null && FurnaceRecipes.instance().getSmeltingResult(held) == null && !TileEntityFurnace.isItemFuel(held))
        {
            return false;
        }

        if (brewing && held != null && !goesInBrewingStand(held))
        {
            return false;
        }

        request(mc, furnace ? FURNACE : (brewing ? BREW : STORE), hit);
        return true;
    }

    /** An empty hand picks the power, a payment item buys it. Sneak for the menu. */
    private static boolean beacon(Minecraft mc, EntityPlayerSP player, RayTraceResult hit, ItemStack held)
    {
        Item item = held == null ? null : held.getItem();

        if (item == null || item != Items.IRON_INGOT && item != Items.GOLD_INGOT && item != Items.DIAMOND && item != Items.EMERALD)
        {
            return false;
        }

        long now = mc.theWorld.getTotalWorldTime();
        boolean repeat = now >= lastUse && now - lastUse < 6L;
        lastUse = now;

        if (repeat)
        {
            return true;
        }

        payment = one(held);
        request(mc, BEACON, hit);
        return true;
    }

    private static String powerName()
    {
        int[] p = POWERS[power];
        int[] ids = {1, 3, 11, 8, 5};
        String name = "";

        for (int i = 0; i < ids.length; ++i)
        {
            name = ids[i] == p[0] ? EFFECTS[i] : name;
        }

        return p[2] == 0 ? name : (p[2] == 10 ? name + " + Regeneration" : name + " II");
    }

    private static boolean pay(Minecraft mc, EntityPlayerSP player)
    {
        if (step == 0)
        {
            placeOne(mc, player, payment, 0);
            return false;
        }

        IInventory beacon = ((net.minecraft.inventory.ContainerBeacon)open).getTileEntity();

        if (beacon.getField(0) < POWERS[power][1])
        {
            say(player, powerName() + " needs a pyramid " + POWERS[power][1] + " levels high");
            quickMove(mc, 0);
        }
        else if (open.getSlot(0).getHasStack())
        {
            net.minecraft.network.PacketBuffer data = new net.minecraft.network.PacketBuffer(io.netty.buffer.Unpooled.buffer());
            data.writeInt(POWERS[power][0]);
            data.writeInt(POWERS[power][2]);
            mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketCustomPayload("MC|Beacon", data));
            say(player, "Beacon set to " + powerName());
        }

        return true;
    }

    private static boolean goesInBrewingStand(ItemStack stack)
    {
        Item item = stack.getItem();
        return item == Items.POTIONITEM || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.GLASS_BOTTLE || item == Items.BLAZE_POWDER || PotionHelper.isReagent(stack);
    }

    /** Remembers which block the items are being laid out on. */
    private static void start(Minecraft mc, EntityPlayer player, BlockPos pos)
    {
        table = pos;
        tableWorld = mc.theWorld;
        station = mc.theWorld.getBlockState(pos).getBlock();
        away = player.getHorizontalFacing();
    }

    /** Put two things on it one at a time, then use an empty hand to combine them. They stay until taken. */
    private static boolean anvil(Minecraft mc, EntityPlayerSP player, RayTraceResult hit, BlockPos pos, ItemStack held)
    {
        TileEntity tile = mc.theWorld.getTileEntity(pos);

        if (!(tile instanceof net.minecraft.tileentity.TileEntityAnvil))
        {
            return false;
        }

        ItemStack[] on = ((net.minecraft.tileentity.TileEntityAnvil)tile).items;

        /* An empty hand on a bare anvil opens it as usual */
        if (held == null && on[0] == null && on[1] == null)
        {
            return false;
        }

        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeBlockPos(pos);
        mc.getConnection().sendPacket(new CPacketCustomPayload(net.minecraft.tileentity.TileEntityAnvil.CHANNEL, data));
        player.swingArm(EnumHand.MAIN_HAND);
        return true;
    }

    /**
     * Use an item or lapis on it to lay it there, and an empty hand to take it back. The offers float above
     * while there's an item on it.
     */
    private static boolean enchantingTable(Minecraft mc, EntityPlayerSP player, RayTraceResult hit, BlockPos pos, ItemStack held)
    {
        TileEntity tile = mc.theWorld.getTileEntity(pos);

        if (!(tile instanceof TileEntityEnchantmentTable))
        {
            return false;
        }

        ItemStack[] on = ((TileEntityEnchantmentTable)tile).items;
        boolean wanted = held == null ? on[0] != null || on[1] != null
                         : TileEntityEnchantmentTable.isLapis(held) || on[0] == null && TileEntityEnchantmentTable.canPutOn(held);

        if (!wanted)
        {
            return false;
        }

        lookAt(pos);
        ask(mc, pos, 0);
        offers = null;
        player.swingArm(EnumHand.MAIN_HAND);
        return true;
    }

    /* The enchanting table whose offers are showing */
    private static BlockPos altar;

    private static void lookAt(BlockPos pos)
    {
        if (!pos.equals(altar))
        {
            altar = pos;
            offers = null;
        }
    }

    private static void ask(Minecraft mc, BlockPos pos, int action)
    {
        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeBlockPos(pos);
        data.writeByte(action);
        mc.getConnection().sendPacket(new CPacketCustomPayload(TileEntityEnchantmentTable.CHANNEL, data));
    }

    /** The server's answer: the three enchantments on offer to you. */
    public static void offered(PacketBuffer data)
    {
        if (data.readBlockPos().equals(altar))
        {
            int[][] heard = new int[3][];

            for (int i = 0; i < 3; ++i)
            {
                heard[i] = new int[] {data.readInt(), data.readInt(), data.readInt()};
            }

            offers = heard;
        }
    }

    /** Keeps the offers over the table you're looking at up to date. */
    private static void altarTick(Minecraft mc, EntityPlayerSP player)
    {
        if (!VR.quickHands())
        {
            altar = null;
            return;
        }

        RayTraceResult hit = mc.objectMouseOver;

        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && mc.theWorld.getBlockState(hit.getBlockPos()).getBlock() == Blocks.ENCHANTING_TABLE)
        {
            lookAt(hit.getBlockPos());
        }

        if (altar == null)
        {
            return;
        }

        TileEntity tile = mc.theWorld.getTileEntity(altar);

        if (!(tile instanceof TileEntityEnchantmentTable) || player.getDistanceSq(altar) > 36.0D)
        {
            altar = null;
            offers = null;
        }
        else if (((TileEntityEnchantmentTable)tile).items[0] == null)
        {
            offers = null;
        }
        else if (player.ticksExisted % 10 == 0)
        {
            ask(mc, altar, 4);
        }
    }

    private static ItemStack one(ItemStack stack)
    {
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static TileEntityWorkbench bench(Minecraft mc, BlockPos pos)
    {
        TileEntity tile = mc.theWorld.getTileEntity(pos);
        return tile instanceof TileEntityWorkbench ? (TileEntityWorkbench)tile : null;
    }

    private static EnumFacing facing(Minecraft mc, BlockPos pos)
    {
        TileEntityWorkbench bench = bench(mc, pos);
        return bench != null && !bench.isEmpty() ? bench.away : mc.thePlayer.getHorizontalFacing();
    }

    /** Asks the server to use a square of a table, or to hand over what it makes. */
    private static void send(Minecraft mc, BlockPos pos, int slot)
    {
        PacketBuffer data = new PacketBuffer(Unpooled.buffer());
        data.writeBlockPos(pos);
        data.writeByte(slot);
        data.writeByte(mc.thePlayer.getHorizontalFacing().getHorizontalIndex());
        mc.getConnection().sendPacket(new CPacketCustomPayload(TileEntityWorkbench.CHANNEL, data));
        mc.thePlayer.swingArm(EnumHand.MAIN_HAND);
    }

    /** False if there was nothing to put down or pick up. */
    private static boolean square(Minecraft mc, BlockPos pos, int cell)
    {
        TileEntityWorkbench bench = bench(mc, pos);

        if (mc.thePlayer.getHeldItemMainhand() == null && (bench == null || bench.items[cell] == null))
        {
            return false;
        }

        send(mc, pos, cell);
        return true;
    }

    private static Vec3d floating(BlockPos pos)
    {
        return new Vec3d(pos.getX() + 0.5D, pos.getY() + 1.45D, pos.getZ() + 0.5D);
    }

    /** The table whose floating result is at this point, give or take, or null. */
    private static TileEntityWorkbench resultAt(Minecraft mc, Vec3d point, double near)
    {
        if (!VR.immersive(Blocks.CRAFTING_TABLE))
        {
            return null;
        }

        for (TileEntity tile : mc.theWorld.loadedTileEntityList)
        {
            if (tile instanceof TileEntityWorkbench && floating(tile.getPos()).distanceTo(point) < near
                    && TileEntityWorkbench.result(mc.theWorld, ((TileEntityWorkbench)tile).items) != null)
            {
                return (TileEntityWorkbench)tile;
            }
        }

        return null;
    }

    /* How far along the cursor the floating item under it is, or -1 */
    private static double pointDistance = -1.0D;

    static double pointDistance()
    {
        return pointDistance;
    }

    /** Where the cursor starts and which way it goes: your right hand in VR, your eyes otherwise. */
    private static Vec3d[] cursor(Minecraft mc)
    {
        Vec3d[] aim = VR.aim(mc.thePlayer, 1.0F);
        return aim != null ? aim : new Vec3d[] {mc.thePlayer.getPositionEyes(1.0F), mc.thePlayer.getLookVec()};
    }

    /** Once a tick: buzzes and lights up whatever floating item the cursor is on. */
    private static void point(Minecraft mc, EntityPlayerSP player)
    {
        pointDistance = -1.0D;
        int near = -1;

        if (VR.quickHands() && mc.currentScreen == null && !player.isSpectator())
        {
            Vec3d[] ray = cursor(mc);
            Spot spot = pointed(mc, player);
            TileEntityWorkbench bench = lookedAt(mc);

            if (spot != null)
            {
                near = spot.slot;
                pointDistance = ray[0].distanceTo(spot.at);
            }
            else if (bench != null)
            {
                near = 100;
                pointDistance = ray[0].distanceTo(floating(bench.getPos()));
            }
        }

        if (near >= 0 && near != nearSlot)
        {
            VR.buzz(1, 500);
        }

        nearSlot = near;
    }

    /** The floating spot under the cursor that would do something if you used it, or null. */
    private static Spot pointed(Minecraft mc, EntityPlayerSP player)
    {
        if (focus == null || !VR.floatingItems() || player.isSneaking())
        {
            return null;
        }

        Block block = kind(mc, focus);
        ItemStack held = player.getHeldItemMainhand();
        Spot best = underCursor(mc, 0.16D);

        if (best == null || held == null)
        {
            return best != null && best.stack != null ? best : null;
        }

        if (isFurnace(block))
        {
            return best.slot == 0 && FurnaceRecipes.instance().getSmeltingResult(held) != null || best.slot == 1 && TileEntityFurnace.isItemFuel(held) ? best : null;
        }

        return block != Blocks.BREWING_STAND || goesInBrewingStand(held) ? best : null;
    }

    /** The spot of the focused block closest to the cursor, within a margin, with no other block in the way. */
    private static Spot underCursor(Minecraft mc, double margin)
    {
        Vec3d[] ray = cursor(mc);
        Spot best = null;

        for (Spot spot : spots(mc, focus))
        {
            double along = spot.at.subtract(ray[0]).dotProduct(ray[1]);

            if (along <= 0.0D || along > 4.5D)
            {
                continue;
            }

            double away = ray[0].add(ray[1].scale(along)).distanceTo(spot.at);

            if (away >= margin)
            {
                continue;
            }

            RayTraceResult wall = mc.theWorld.rayTraceBlocks(ray[0], spot.at, false, true, false);

            if (wall == null || wall.getBlockPos().equals(focus) || wall.getBlockPos().equals(partner(mc, focus)))
            {
                margin = away;
                best = spot;
            }
        }

        return best;
    }

    /** Without VR, the floating item you're looking at, within reach. */
    private static TileEntityWorkbench lookedAt(Minecraft mc)
    {
        Vec3d[] ray = cursor(mc);

        for (double along = 0.3D; along < 4.5D; along += 0.1D)
        {
            Vec3d point = ray[0].add(ray[1].scale(along));

            if (mc.theWorld.getBlockState(new BlockPos(point)).isOpaqueCube())
            {
                break;
            }

            TileEntityWorkbench bench = resultAt(mc, point, 0.2D);

            if (bench != null)
            {
                return bench;
            }
        }

        return null;
    }

    private static void request(Minecraft mc, int kind, RayTraceResult hit)
    {
        waiting = kind;
        using = hit.getBlockPos();
        age = settle = step = 0;
        open = null;
        target = -1;
        EntityPlayerSP player = mc.thePlayer;
        if (using.getY() == CART)
        {
            Entity cart = mc.theWorld.getEntityByID(using.getX());

            if (cart != null)
            {
                mc.playerController.interactWithEntity(player, cart, player.getHeldItemMainhand(), EnumHand.MAIN_HAND);
            }
        }
        else
        {
            mc.playerController.processRightClickBlock(player, mc.theWorld, player.getHeldItemMainhand(), hit.getBlockPos(), hit.sideHit, hit.hitVec, EnumHand.MAIN_HAND);
        }

        player.swingArm(EnumHand.MAIN_HAND);
    }

    /** Takes the menu the server opened for us before it reaches the screen. */
    public static boolean capture(Minecraft mc, GuiScreen screen)
    {
        boolean wanted = waiting == FURNACE && screen instanceof GuiFurnace || waiting == STORE && (screen instanceof GuiChest || screen instanceof GuiHopper || screen instanceof GuiDispenser) || waiting == BREW && screen instanceof GuiBrewingStand || waiting == ANVIL && screen instanceof GuiRepair || waiting == BEACON && screen instanceof net.minecraft.client.gui.inventory.GuiBeacon;

        /* With menus switched off, a by-hand block's screen is shut as soon as the server opens it */
        if (waiting == 0 && VR.quickHands() && !VR.enabled("im_menus") && screen instanceof GuiContainer
                && !(screen instanceof net.minecraft.client.gui.inventory.GuiInventory)
                && !(screen instanceof net.minecraft.client.gui.inventory.GuiContainerCreative)
                && mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.BLOCK
                && VR.immersive(mc.theWorld.getBlockState(mc.objectMouseOver.getBlockPos()).getBlock()))
        {
            mc.thePlayer.openContainer = ((GuiContainer)screen).inventorySlots;
            shut = true;
            return true;
        }

        if (!wanted || open != null)
        {
            return false;
        }

        open = ((GuiContainer)screen).inventorySlots;
        mc.thePlayer.openContainer = open;
        return true;
    }

    private static boolean shut;

    public static void tick(Minecraft mc)
    {
        /* Other players' levers move whether or not you're in a headset */
        HandGrips.others(mc);

        EntityPlayerSP player = mc.thePlayer;

        /* A tick later, when the window has its number */
        if (shut && player != null)
        {
            player.closeScreen();
        }

        shut = false;

        if (player == null || mc.theWorld == null)
        {
            waiting = 0;
            open = null;
            clear();
            seen.clear();
            hoverTable = null;
            pointDistance = -1.0D;
            return;
        }

        focus(mc, player);
        lid(mc, player);
        watch(mc, player);

        if (waiting == 0)
        {
            tap(mc, player);
        }

        point(mc, player);

        altarTick(mc, player);

        if (table != null && (tableWorld != mc.theWorld || mc.theWorld.getBlockState(table).getBlock() != station || player.getDistanceSq(table) > 64.0D))
        {
            clear();
        }

        if (waiting == 0)
        {
            return;
        }

        /* Give the contents a few ticks to arrive. Give up if the menu never opens, like a blocked chest */
        if (open != null)
        {
            if (++settle < 4)
            {
                return;
            }

            if (player.openContainer == open && player.inventory.getItemStack() == null && !act(mc, player))
            {
                ++step;
                settle = -4;
                return;
            }

            if (waiting == FURNACE || waiting == STORE || waiting == BREW)
            {
                ItemStack[] copy = new ItemStack[open.inventorySlots.size() - 36];

                for (int i = 0; i < copy.length; ++i)
                {
                    copy[i] = ItemStack.copyItemStack(open.getSlot(i).getStack());
                }

                seen.put(using, copy);
            }

            player.closeScreen();
        }
        else if (++age < 40)
        {
            return;
        }

        waiting = 0;
        open = null;
    }

    /** The container slot holding this place in your inventory. Every menu ends with your 27 slots and then the hotbar. */
    private static int ownSlot(int index)
    {
        return open.inventorySlots.size() - 36 + (index < 9 ? 27 + index : index - 9);
    }

    private static void quickMove(Minecraft mc, int slot)
    {
        if (open.getSlot(slot).getHasStack())
        {
            click(mc, slot, 0, ClickType.QUICK_MOVE);
        }
    }

    /** Moves exactly one of a laid out item into a slot of the menu. */
    private static void placeOne(Minecraft mc, EntityPlayerSP player, ItemStack wanted, int slot)
    {
        int from = wanted == null ? -1 : find(player, wanted);

        if (from >= 0)
        {
            click(mc, ownSlot(from), 0, ClickType.PICKUP);
            click(mc, slot, 1, ClickType.PICKUP);
            click(mc, ownSlot(from), 0, ClickType.PICKUP);
        }
    }

    /** Does the next part of the job. False if there is more to do once the server has answered. */
    private static boolean act(Minecraft mc, EntityPlayerSP player)
    {
        int slot = player.inventory.currentItem;
        boolean holding = player.getHeldItemMainhand() != null;

        if (target >= 0)
        {
            handle(mc, player);
        }
        else if (waiting == FURNACE)
        {
            if (holding && VR.quickAmount() > 0)
            {
                ItemStack held = player.getHeldItemMainhand();
                int target = FurnaceRecipes.instance().getSmeltingResult(held) != null ? 0 : 1;

                if (fits(target, held))
                {
                    move(mc, ownSlot(slot), target);
                }
                else
                {
                    say(player, "There's no room for that in the furnace");
                }
            }
            else if (holding)
            {
                click(mc, ownSlot(slot), 0, ClickType.QUICK_MOVE);
            }
            else if (open.getSlot(2).getHasStack())
            {
                quickMove(mc, 2);
            }
            else
            {
                say(player, "Nothing has smelted yet. Sneak and use to look inside");
            }
        }
        else if (waiting == STORE)
        {
            if (holding && VR.quickAmount() > 0)
            {
                int target = roomFor(player.getHeldItemMainhand());

                if (target >= 0)
                {
                    move(mc, ownSlot(slot), target);
                }
                else
                {
                    say(player, "It's full");
                }
            }
            else if (holding)
            {
                click(mc, ownSlot(slot), 0, ClickType.QUICK_MOVE);
            }
        }
        else if (waiting == BREW)
        {
            if (holding)
            {
                click(mc, ownSlot(slot), 0, ClickType.QUICK_MOVE);
            }
            else if (((IInventory)open.getSlot(3).inventory).getField(0) > 0)
            {
                say(player, "Still brewing");
            }
            else if (open.getSlot(0).getHasStack() || open.getSlot(1).getHasStack() || open.getSlot(2).getHasStack())
            {
                for (int bottle = 0; bottle < 3; ++bottle)
                {
                    quickMove(mc, bottle);
                }
            }
            else
            {
                say(player, "There are no bottles in the stand");
            }
        }
        else if (waiting == BEACON)
        {
            return pay(mc, player);
        }
        return true;
    }

    /* Never true for a different item, or clicking would swap the two */
    private static boolean fits(int target, ItemStack held)
    {
        ItemStack there = open.getSlot(target).getStack();
        return there == null || same(there, held) && there.stackSize < there.getMaxStackSize();
    }

    /** A part-filled slot of the same item, then an empty one, or -1. */
    private static int roomFor(ItemStack held)
    {
        int end = open.inventorySlots.size() - 36;

        for (int pass = 0; pass < 2; ++pass)
        {
            for (int i = 0; i < end; ++i)
            {
                if (open.getSlot(i).getHasStack() == (pass == 0) && fits(i, held))
                {
                    return i;
                }
            }
        }

        return -1;
    }

    /** Moves half or one of a stack, and puts the rest back. */
    private static void move(Minecraft mc, int from, int to)
    {
        boolean half = VR.quickAmount() == 1;
        click(mc, from, half ? 1 : 0, ClickType.PICKUP);
        click(mc, to, half ? 0 : 1, ClickType.PICKUP);

        if (mc.thePlayer.inventory.getItemStack() != null)
        {
            click(mc, from, 0, ClickType.PICKUP);
        }
    }

    private static void click(Minecraft mc, int slot, int button, ClickType type)
    {
        mc.playerController.windowClick(open.windowId, slot, button, type, mc.thePlayer);
    }

    private static boolean same(ItemStack a, ItemStack b)
    {
        return a != null && a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static int find(EntityPlayerSP player, ItemStack wanted)
    {
        for (int i = 0; i < player.inventory.mainInventory.length; ++i)
        {
            if (same(player.inventory.mainInventory[i], wanted))
            {
                return i;
            }
        }

        return -1;
    }

    private static int count(EntityPlayerSP player, ItemStack wanted)
    {
        int total = 0;

        for (ItemStack stack : player.inventory.mainInventory)
        {
            total += same(stack, wanted) ? stack.stackSize : 0;
        }

        return total;
    }

    /** How many of this are already on the table, not counting one square. */
    private static int laidOut(ItemStack wanted, int except)
    {
        int total = 0;

        for (int cell = 0; cell < 9; ++cell)
        {
            total += cell != except && same(grid[cell], wanted) ? 1 : 0;
        }

        return total;
    }

    private static boolean hasEverything(EntityPlayerSP player)
    {
        for (ItemStack stack : grid)
        {
            if (stack != null && count(player, stack) < laidOut(stack, -1))
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isEmpty()
    {
        for (ItemStack stack : grid)
        {
            if (stack != null)
            {
                return false;
            }
        }

        return true;
    }

    private static void clear()
    {
        java.util.Arrays.fill(grid, null);
        station = null;
        table = null;
        tableWorld = null;
    }

    private static void say(EntityPlayerSP player, String message)
    {
        popup(message);
    }

    private static String popupText;
    private static long popupUntil;
    private static Vec3d popupAt;

    /** Short floating text just in front of you, in place of chat. */
    public static void popup(String message)
    {
        popupText = message;
        popupUntil = Minecraft.getSystemTime() + 2500L;
        popupAt = null;
    }

    private static void popups(Minecraft mc, Entity view, float partialTicks)
    {
        if (popupText == null || Minecraft.getSystemTime() > popupUntil || mc.thePlayer == null)
        {
            return;
        }

        /* Stays where it appeared, so it can be read */
        if (popupAt == null)
        {
            popupAt = mc.thePlayer.getPositionEyes(partialTicks).add(mc.thePlayer.getLook(partialTicks).scale(1.5D)).addVector(0.0D, -0.3D, 0.0D);
        }

        GlStateManager.disableDepth();
        label(mc, view, popupAt.xCoord - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks),
                popupAt.yCoord - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks),
                popupAt.zCoord - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks), 0.55F, 0xC0000000, new String[] {popupText}, new int[] {0xFFFFFF});
        GlStateManager.enableDepth();
    }

    /** With block clicking switched off, true for blocks that still have a by-hand way to use them. */
    public static boolean noClick(Minecraft mc)
    {
        RayTraceResult hit = mc.objectMouseOver;

        if (VR.enabled("blockClicks") || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK
                || mc.thePlayer.isSneaking() && (mc.thePlayer.getHeldItemMainhand() != null || mc.thePlayer.getHeldItemOffhand() != null))
        {
            return false;
        }

        Block block = mc.theWorld.getBlockState(hit.getBlockPos()).getBlock();
        boolean station = VR.quickHands() && VR.immersive(block) && (isStation(block) || block == Blocks.CRAFTING_TABLE || block == Blocks.ANVIL || block == Blocks.ENCHANTING_TABLE);
        return station || VR.isActive() && VR.handTouch() && VRGestures.opens(mc, hit.getBlockPos());
    }

    /** The items lying on the table, and what they would make turning above them. */
    public static void render(Minecraft mc, float partialTicks)
    {
        Entity view = mc.getRenderViewEntity();

        if (view != null)
        {
            contents(mc, view, partialTicks);
            grid(mc, view, partialTicks);
            /* With immersives on you need to see what you're handling; otherwise it's up to the graphics setting */
            if (VR.quickHands() || mc.gameSettings.tableDisplays)
            {
                tables(mc, view, partialTicks);
                altars(mc, view, partialTicks);
            }

            anvils(mc, view, partialTicks);
            cards(mc, view, partialTicks);
            popups(mc, view, partialTicks);
            HandGrips.render(mc, view, partialTicks);
        }

        if (table == null || view == null || tableWorld != mc.theWorld)
        {
            return;
        }

        double x = table.getX() + 0.5D - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
        double y = table.getY() + 1.0D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
        double z = table.getZ() + 0.5D - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
        int light = mc.theWorld.getCombinedLight(table.up(), 0);
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        EnumFacing right = away.rotateY();

        /* Anvils and enchanting tables show their items turning above them */
        for (int i = 0; i < 2; ++i)
        {
            if (grid[i] != null)
            {
                spinning(mc, grid[i], x, y + 0.3D, z);
            }
        }

        GlStateManager.disableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        mc.entityRenderer.disableLightmap();
    }

    /** The items in the furnace, stand or chest you're using, floating over it with their counts, and how far along it is. */
    private static void contents(Minecraft mc, Entity view, float partialTicks)
    {
        BlockPos pos = focus;

        if (!VR.quickHands() || !VR.floatingItems() || pos == null || !isStation(mc.theWorld.getBlockState(pos).getBlock()))
        {
            return;
        }

        Block block = mc.theWorld.getBlockState(pos).getBlock();
        double viewX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double viewY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double viewZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        boolean grid = isContainer(block);
        int half = grid ? 6 : 9;

        java.util.List<Spot> counted = new java.util.ArrayList<Spot>();

        if (block == Blocks.BEACON)
        {
            overBeam(true);
        }

        for (Spot spot : spots(mc, pos))
        {
            double x = spot.at.xCoord - viewX, y = spot.at.yCoord - viewY, z = spot.at.zCoord - viewZ;
            boolean reached = spot.slot == nearSlot;

            if (spot.stack == null)
            {
                /* A faint square shows where something can go, brighter under your hand */
                billboard(view, x, y, z);
                net.minecraft.client.gui.Gui.drawRect(-half, -half, half, half, reached ? 0x90FFFFFF : (grid ? 0x25FFFFFF : 0x40FFFFFF));
                billboardEnd();
                continue;
            }

            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);

            float size = (grid ? 0.42F : 1.0F) * (reached ? 1.4F : 1.0F);
            GlStateManager.scale(size, size, size);

            spinning(mc, spot.stack, 0.0D, 0.0D, 0.0D);
            GlStateManager.popMatrix();
            RenderHelper.disableStandardItemLighting();

            if (spot.stack.stackSize > 1)
            {
                counted.add(spot);
            }
        }

        /* The counts go on after every item, over the top of all of them, like in a menu */
        for (Spot spot : counted)
        {
            billboard(view, spot.at.xCoord - viewX, spot.at.yCoord - viewY, spot.at.zCoord - viewZ);

            if (grid)
            {
                GlStateManager.scale(0.65F, 0.65F, 0.65F);
            }

            GlStateManager.disableDepth();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            String label = Integer.toString(spot.stack.stackSize);
            /* Ending at the item's lower right corner */
            mc.fontRendererObj.drawStringWithShadow(label, (float)(9 - mc.fontRendererObj.getStringWidth(label)), 0.0F, 16777215);
            GlStateManager.enableDepth();
            billboardEnd();
        }

        if (block == Blocks.BEACON)
        {
            overBeam(false);
        }

        NBTTagCompound tag = progress.get(pos);

        if (tag != null && (isFurnace(block) || block == Blocks.BREWING_STAND))
        {
            double x = pos.getX() + 0.5D - viewX, z = pos.getZ() + 0.5D - viewZ;

            if (isFurnace(block))
            {
            {
                /* Moved along with the items when they're in front */
                boolean front = covered(mc, pos);
                EnumFacing to = toward(mc, pos);
                furnaceProgress(mc, view, tag, pos, x + (front ? to.getFrontOffsetX() * 0.65D : 0.0D), pos.getY() - viewY - (front ? 0.8D : 0.0D), z + (front ? to.getFrontOffsetZ() * 0.65D : 0.0D));
            }
            }
            else if (tag.getInteger("BrewTime") > 0)
            {
                brewProgress(mc, view, tag.getInteger("BrewTime"), pos, x, pos.getY() - viewY - 0.9D, z);
            }
        }
    }

    /** The furnace menu's own arrow and flame, floating between the items. */
    private static void furnaceProgress(Minecraft mc, Entity view, NBTTagCompound tag, BlockPos pos, double x, double y, double z)
    {
        int cook = tag.getInteger("CookTime");
        int total = Math.max(1, tag.getInteger("CookTimeTotal"));
        billboard(view, x, y + 1.475D, z);
        mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/container/furnace.png"));
        part(-12, -8, 79, 34, 24, 17);
        GlStateManager.translate(0.0F, 0.0F, -0.5F);
        part(-12, -8, 176, 14, Math.min(24, cook * 24 / total), 17);
        billboardEnd();

        if (tag.getInteger("BurnTime") > 0)
        {
            java.util.List<Spot> spots = spots(mc, pos);
            Vec3d fuel = spots.get(1).at, input = spots.get(0).at;
            billboard(view, fuel.xCoord - view.posX + view.posX - (view.lastTickPosX + (view.posX - view.lastTickPosX) * mc.getRenderPartialTicks()), (fuel.yCoord + input.yCoord) / 2.0D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * mc.getRenderPartialTicks()) + 0.1D,
                    fuel.zCoord - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * mc.getRenderPartialTicks()));
            mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/container/furnace.png"));
            part(-7, -7, 176, 0, 14, 14);
            billboardEnd();
        }

        if (cook > 0)
        {
            seconds(mc, view, (total - cook + 19) / 20, x, y + 1.36D, z);
        }
    }

    private static void brewProgress(Minecraft mc, Entity view, int left, BlockPos pos, double x, double y, double z)
    {
        java.util.List<Spot> spots = spots(mc, pos);
        /* To the right of the ingredient, above the third bottle */
        Vec3d bottle = spots.get(2).at;
        double bx = x + (bottle.xCoord - pos.getX() - 0.5D), bz = z + (bottle.zCoord - pos.getZ() - 0.5D);
        billboard(view, bx, y + 1.6D, bz);
        mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/container/brewing_stand.png"));
        part(-4, -14, 97, 16, 9, 28);
        GlStateManager.translate(0.0F, 0.0F, -0.5F);
        part(-4, -14, 176, 0, 9, Math.max(0, Math.min(28, (400 - left) * 28 / 400)));
        billboardEnd();
        seconds(mc, view, (left + 19) / 20, bx, y + 1.44D, bz);
    }

    private static void part(int x, int y, int u, int v, int width, int height)
    {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(x, y, (float)u, (float)v, width, height, 256.0F, 256.0F);
    }

    private static void seconds(Minecraft mc, Entity view, int seconds, double x, double y, double z)
    {
        billboard(view, x, y, z);
        String label = seconds + "s";
        mc.fontRendererObj.drawString(label, -mc.fontRendererObj.getStringWidth(label) / 2, 0, 16777215);
        billboardEnd();
    }

    /** A few centred lines on a dark card, facing you. The place is relative to the camera. */
    private static void label(Minecraft mc, Entity view, double x, double y, double z, float size, int back, String[] lines, int[] colours)
    {
        billboard(view, x, y, z);
        GlStateManager.scale(size, size, size);
        int half = 0;

        for (String line : lines)
        {
            half = Math.max(half, mc.fontRendererObj.getStringWidth(line) / 2 + 3);
        }

        int top = -lines.length * 5 - 2;
        net.minecraft.client.gui.Gui.drawRect(-half, top, half, -top, back);
        GlStateManager.translate(0.0F, 0.0F, -0.5F);

        for (int i = 0; i < lines.length; ++i)
        {
            mc.fontRendererObj.drawString(lines[i], -mc.fontRendererObj.getStringWidth(lines[i]) / 2, top + 3 + i * 10, colours[i]);
        }

        billboardEnd();
    }

    /* What the things on each anvil would make, worked out again only when they change */
    private static class Trial
    {
        ItemStack first, second, result;
        String name;
        int cost;
    }

    private static final java.util.Map<TileEntity, Trial> trials = new java.util.WeakHashMap<TileEntity, Trial>();

    /** Items lying on anvils, and close up, the result and its price before you commit to it. */
    /* Something floating over an anvil or enchanting table: 0 and 1 are the items on it, 2 an anvil's result */
    private static class Floating
    {
        TileEntity tile;
        int what;
    }

    private static Floating aimedAt(Minecraft mc)
    {
        Vec3d[] ray = cursor(mc);
        Vec3d[] hand = VR.isActive() ? VR.hand(mc.thePlayer, 1.0F, 1) : null;
        Floating best = null;
        double near = 0.16D;

        for (TileEntity tile : mc.theWorld.loadedTileEntityList)
        {
            boolean anvil = tile instanceof net.minecraft.tileentity.TileEntityAnvil;

            if (!anvil && !(tile instanceof TileEntityEnchantmentTable) || mc.thePlayer.getDistanceSq(tile.getPos()) > 36.0D)
            {
                continue;
            }

            BlockPos pos = tile.getPos();
            IBlockState state = mc.theWorld.getBlockState(pos);

            if (state.getBlock() != (anvil ? Blocks.ANVIL : Blocks.ENCHANTING_TABLE) || !VR.immersive(state.getBlock()))
            {
                continue;
            }

            ItemStack[] on = anvil ? ((net.minecraft.tileentity.TileEntityAnvil)tile).items : ((TileEntityEnchantmentTable)tile).items;
            double x = pos.getX() + 0.5D, z = pos.getZ() + 0.5D;
            java.util.List<Object[]> spots = new java.util.ArrayList<Object[]>();

            if (anvil)
            {
                boolean alongX = ((EnumFacing)state.getValue(net.minecraft.block.BlockAnvil.FACING)).getAxis() == EnumFacing.Axis.X;

                for (int i = 0; i < 2; ++i)
                {
                    double across = (i - 0.5D) * 0.5D;

                    if (on[i] != null)
                    {
                        spots.add(new Object[] {i, new Vec3d(x + (alongX ? across : 0.0D), pos.getY() + 1.08D, z + (alongX ? 0.0D : across))});
                    }
                }

                if (on[0] != null)
                {
                    spots.add(new Object[] {3, renameSpot(mc, pos, state)});
                }

                if (on[0] != null && (on[1] != null || ((net.minecraft.tileentity.TileEntityAnvil)tile).name != null))
                {
                    spots.add(new Object[] {2, new Vec3d(x, pos.getY() + 1.45D, z)});
                }
            }
            else
            {
                if (on[0] != null)
                {
                    spots.add(new Object[] {0, new Vec3d(x, pos.getY() + 1.22D, z)});
                }

                int pieces = on[1] == null ? 0 : Math.min(3, on[1].stackSize);

                for (int i = 0; i < pieces; ++i)
                {
                    double around = (Minecraft.getSystemTime() % 3600L) / 3600.0D * Math.PI * 2.0D + i * Math.PI * 2.0D / pieces;
                    spots.add(new Object[] {1, new Vec3d(x + Math.cos(around) * 0.23D, pos.getY() + 1.22D, z + Math.sin(around) * 0.23D)});
                }
            }

            for (Object[] spot : spots)
            {
                Vec3d at = (Vec3d)spot[1];
                double along = at.subtract(ray[0]).dotProduct(ray[1]);
                double away = along > 0.0D && along < 4.5D ? ray[0].add(ray[1].scale(along)).distanceTo(at) : 9.0D;

                /* A headset hand can also just reach into it */
                if (hand != null)
                {
                    away = Math.min(away, hand[0].distanceTo(at));
                }

                if (away < near)
                {
                    near = away;
                    best = new Floating();
                    best.tile = tile;
                    best.what = (Integer)spot[0];
                }
            }
        }

        return best;
    }

    private static boolean grabFloating(Minecraft mc, EntityPlayerSP player)
    {
        Floating aimed = aimedAt(mc);

        if (aimed == null)
        {
            return false;
        }

        long now = mc.theWorld.getTotalWorldTime();
        boolean repeat = now >= lastUse && now - lastUse < 6L;
        lastUse = now;

        if (repeat)
        {
            return true;
        }

        BlockPos pos = aimed.tile.getPos();

        if (aimed.tile instanceof TileEntityEnchantmentTable)
        {
            ask(mc, pos, 5 + aimed.what);
            offers = null;
        }
        else if (aimed.what == 3)
        {
            net.minecraft.tileentity.TileEntityAnvil anvil = (net.minecraft.tileentity.TileEntityAnvil)aimed.tile;
            String now3 = anvil.name != null ? anvil.name : anvil.items[0].getDisplayName();
            mc.displayGuiScreen(new net.minecraft.client.gui.GuiAnvilName(pos, now3));
        }
        else
        {
            PacketBuffer data = new PacketBuffer(Unpooled.buffer());
            data.writeBlockPos(pos);
            data.writeByte(aimed.what);
            mc.getConnection().sendPacket(new CPacketCustomPayload(net.minecraft.tileentity.TileEntityAnvil.CHANNEL, data));
        }

        VR.buzz(1, 2000);
        player.swingArm(EnumHand.MAIN_HAND);
        return true;
    }

    /* Just off the anvil's side nearest you, so it never sits inside the items */
    private static Vec3d renameSpot(Minecraft mc, BlockPos pos, IBlockState state)
    {
        boolean alongX = ((EnumFacing)state.getValue(net.minecraft.block.BlockAnvil.FACING)).getAxis() == EnumFacing.Axis.X;
        double x = pos.getX() + 0.5D, z = pos.getZ() + 0.5D;
        double offX = alongX ? 0.0D : (mc.thePlayer.posX > x ? 0.45D : -0.45D);
        double offZ = alongX ? (mc.thePlayer.posZ > z ? 0.45D : -0.45D) : 0.0D;
        return new Vec3d(x + offX, pos.getY() + 1.15D, z + offZ);
    }

    /* Whatever you're pointing at or reaching into swells a little */
    private static float grow(Floating aimed, TileEntity tile, int what)
    {
        return aimed != null && aimed.tile == tile && aimed.what == what ? 1.4F : 1.0F;
    }

    private static void anvils(Minecraft mc, Entity view, float partialTicks)
    {
        Floating aimed = VR.quickHands() ? aimedAt(mc) : null;

        for (TileEntity tile : mc.theWorld.loadedTileEntityList)
        {
            if (!(tile instanceof net.minecraft.tileentity.TileEntityAnvil) || view.getDistanceSq(tile.getPos()) > 576.0D)
            {
                continue;
            }

            ItemStack[] on = ((net.minecraft.tileentity.TileEntityAnvil)tile).items;
            BlockPos pos = tile.getPos();
            IBlockState state = mc.theWorld.getBlockState(pos);

            if (on[0] == null && on[1] == null || state.getBlock() != Blocks.ANVIL)
            {
                continue;
            }

            double x = pos.getX() + 0.5D - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
            double y = pos.getY() + 1.0D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
            double z = pos.getZ() + 0.5D - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
            /* Side by side along the anvil's long top */
            boolean alongX = ((EnumFacing)state.getValue(net.minecraft.block.BlockAnvil.FACING)).getAxis() == EnumFacing.Axis.X;

            for (int i = 0; i < 2; ++i)
            {
                if (on[i] != null)
                {
                    double across = (i - 0.5D) * 0.5D;
                    rest(mc, pos, on[i], x + (alongX ? across : 0.0D), y, z + (alongX ? 0.0D : across), alongX ? EnumFacing.NORTH : EnumFacing.EAST, grow(aimed, tile, i));
                }
            }

            if (VR.quickHands() && view.getDistanceSq(pos) < 25.0D)
            {
                preview(mc, view, tile, on, x, y, z, grow(aimed, tile, 2));

                if (on[0] != null)
                {
                    Vec3d spot = renameSpot(mc, pos, state);
                    boolean lit = grow(aimed, tile, 3) > 1.0F;
                    label(mc, view, x + spot.xCoord - (pos.getX() + 0.5D), y + spot.yCoord - (pos.getY() + 1.0D), z + spot.zCoord - (pos.getZ() + 0.5D),
                          lit ? 0.75F : 0.55F, lit ? 0xD0553388 : 0x90000000, new String[] {"Rename"}, new int[] {0xFFFFFF});
                }
            }
        }
    }

    private static void item(Minecraft mc, BlockPos pos, ItemStack stack, double x, double y, double z)
    {
        int light = mc.theWorld.getCombinedLight(pos.up(), 0);
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        spinning(mc, stack, x, y, z);

        GlStateManager.disableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        mc.entityRenderer.disableLightmap();
    }

    /** An item lying on a flat top, not turning. */
    private static void rest(Minecraft mc, BlockPos pos, ItemStack stack, double x, double y, double z, EnumFacing forward, float size)
    {
        int light = mc.theWorld.getCombinedLight(pos.up(), 0);
        mc.entityRenderer.enableLightmap();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        boolean solid = mc.getRenderItem().getItemModelWithOverrides(stack, mc.theWorld, null).isGui3d();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + (solid ? -0.05D : 0.015D), z);
        GlStateManager.scale(size, size, size);

        if (!solid)
        {
            GlStateManager.rotate(180.0F - forward.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(0.7F, 0.7F, 0.7F);
            GlStateManager.translate(0.0F, -0.125F, 0.0F);
        }

        mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.GROUND);
        GlStateManager.popMatrix();
        GlStateManager.disableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        mc.entityRenderer.disableLightmap();
    }

    private static void preview(Minecraft mc, Entity view, TileEntity tile, ItemStack[] on, double x, double y, double z, float size)
    {
        String name = ((net.minecraft.tileentity.TileEntityAnvil)tile).name;

        if (on[0] == null || on[1] == null && name == null)
        {
            label(mc, view, x, y + 0.75D, z, 0.6F, 0x90000000, new String[] {"Add the second item", "Empty hand takes it back"}, new int[] {0xFFFFFF, 0xAAAAAA});
            return;
        }

        Trial trial = trials.get(tile);

        if (trial == null || trial.first != on[0] || trial.second != on[1] || !String.valueOf(name).equals(trial.name))
        {
            trials.put(tile, trial = new Trial());
            trial.first = on[0];
            trial.second = on[1];
            trial.name = String.valueOf(name);
            ContainerRepair menu = new ContainerRepair(mc.thePlayer.inventory, mc.theWorld, tile.getPos(), mc.thePlayer);
            menu.getSlot(0).putStack(on[0].copy());

            if (on[1] != null)
            {
                menu.getSlot(1).putStack(on[1].copy());
            }

            if (name != null)
            {
                menu.updateItemName(name);
            }
            else if (on[0].hasDisplayName())
            {
                menu.updateItemName(on[0].getDisplayName());
            }

            trial.result = menu.getSlot(2).getStack();
            trial.cost = menu.maximumCost;
        }

        String count = on[1] != null && on[1].stackSize > 1 ? " (" + on[1].stackSize + " added)" : "";

        if (trial.result == null)
        {
            label(mc, view, x, y + 0.75D, z, 0.6F, 0xA0400000, new String[] {trial.cost >= 40 ? "Too expensive" : (on[1] == null ? "That name changes nothing" : "Those don't combine"), "Empty hand takes one back"},
                new int[] {0xFF5555, 0xAAAAAA});
            return;
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + 0.45D, z);
        GlStateManager.scale(size, size, size);
        item(mc, tile.getPos(), trial.result, 0.0D, 0.0D, 0.0D);
        GlStateManager.popMatrix();
        boolean enough = mc.thePlayer.capabilities.isCreativeMode || mc.thePlayer.experienceLevel >= trial.cost;
        label(mc, view, x, y + 0.95D, z, 0.6F, 0x90000000, new String[] {trial.result.getDisplayName() + count,
            "Cost: " + trial.cost + (trial.cost == 1 ? " level" : " levels"), enough ? "Empty hand to forge" : "You have " + mc.thePlayer.experienceLevel,
            "Sneak to take back"}, new int[] {0xFFFFFF, enough ? 0x80FF20 : 0xFF5555, enough ? 0xAAAAAA : 0xFF5555, 0x888888});
    }

    private static int lapisOn(Minecraft mc)
    {
        TileEntity tile = mc.theWorld.getTileEntity(altar);
        ItemStack lapis = tile instanceof TileEntityEnchantmentTable ? ((TileEntityEnchantmentTable)tile).items[1] : null;
        return lapis == null ? 0 : lapis.stackSize;
    }

    /** Starts drawing flat, facing you, where one unit is a hundredth of a block. */
    private static void billboard(Entity view, double x, double y, double z)
    {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-view.rotationYaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(view.rotationPitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-0.01F, -0.01F, 0.01F);
        GlStateManager.disableLighting();
    }

    private static void billboardEnd()
    {
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Outlines the square of the crafting table texture that you're pointing at. */
    private static void grid(Minecraft mc, Entity view, float partialTicks)
    {
        BlockPos pos = hoverTable;

        if (pos == null || !VR.squareHighlight())
        {
            return;
        }

        double x = pos.getX() - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
        double y = pos.getY() + 1.005D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
        double z = pos.getZ() - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
        /*
         * Whatever drew last may have left textures or light on. Each is switched on and then off, so it really
         * is off even if the game has lost track of it.
         */
        mc.entityRenderer.disableLightmap();
        net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.disableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.disableBlend();
        GlStateManager.resetColor();

        if (hoverTable != null)
        {
            EnumFacing forward = facing(mc, pos);
            EnumFacing right = forward.rotateY();
            double across = (hoverCell % 3 - 1) * SPACING;
            double ahead = (1 - hoverCell / 3) * SPACING;
            double cx = x + 0.5D + right.getFrontOffsetX() * across + forward.getFrontOffsetX() * ahead;
            double cz = z + 0.5D + right.getFrontOffsetZ() * across + forward.getFrontOffsetZ() * ahead;
            double half = 1.25D / 16.0D;
            GL11.glLineWidth(3.0F);
            net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.getInstance();
            net.minecraft.client.renderer.VertexBuffer buffer = tessellator.getBuffer();
            /* The white is part of each corner, so no leftover tint can change it */
            buffer.begin(GL11.GL_LINE_LOOP, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
            buffer.pos(cx - half, y + 0.002D, cz - half).color(255, 255, 255, 255).endVertex();
            buffer.pos(cx + half, y + 0.002D, cz - half).color(255, 255, 255, 255).endVertex();
            buffer.pos(cx + half, y + 0.002D, cz + half).color(255, 255, 255, 255).endVertex();
            buffer.pos(cx - half, y + 0.002D, cz + half).color(255, 255, 255, 255).endVertex();
            tessellator.draw();
            GL11.glLineWidth(1.0F);
        }

        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The item turning over an enchanting table and the lapis beside the book. */
    private static void altars(Minecraft mc, Entity view, float partialTicks)
    {
        Floating aimed = VR.quickHands() ? aimedAt(mc) : null;

        for (TileEntity tile : mc.theWorld.loadedTileEntityList)
        {
            if (!(tile instanceof TileEntityEnchantmentTable) || view.getDistanceSq(tile.getPos()) > 576.0D)
            {
                continue;
            }

            ItemStack[] on = ((TileEntityEnchantmentTable)tile).items;

            if (on[0] == null && on[1] == null)
            {
                continue;
            }

            BlockPos pos = tile.getPos();
            double x = pos.getX() + 0.5D - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
            double y = pos.getY() - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
            double z = pos.getZ() + 0.5D - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
            int light = mc.theWorld.getCombinedLight(pos.up(), 0);
            mc.entityRenderer.enableLightmap();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            double hover = y + 1.22D + Math.sin((Minecraft.getSystemTime() % 4000L) / 4000.0D * Math.PI * 2.0D) * 0.02D;

            if (on[0] != null)
            {
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, hover, z);
                float big = 0.8F * grow(aimed, tile, 0);
                GlStateManager.scale(big, big, big);
                spinning(mc, on[0], 0.0D, 0.0D, 0.0D);
                GlStateManager.popMatrix();
            }

            /* Up to three pieces circling it, one for each level of enchantment they pay for */
            int pieces = on[1] == null ? 0 : Math.min(3, on[1].stackSize);

            for (int i = 0; i < pieces; ++i)
            {
                double around = (Minecraft.getSystemTime() % 3600L) / 3600.0D * Math.PI * 2.0D + i * Math.PI * 2.0D / pieces;
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + Math.cos(around) * 0.23D, hover, z + Math.sin(around) * 0.23D);
                float small = 0.35F * grow(aimed, tile, 1);
                GlStateManager.scale(small, small, small);
                spinning(mc, on[1], 0.0D, 0.0D, 0.0D);
                GlStateManager.popMatrix();
            }

            GlStateManager.disableRescaleNormal();
            RenderHelper.disableStandardItemLighting();
            mc.entityRenderer.disableLightmap();
        }
    }

    private static void tables(Minecraft mc, Entity view, float partialTicks)
    {
        for (TileEntity tile : mc.theWorld.loadedTileEntityList)
        {
            if (!(tile instanceof TileEntityWorkbench) || ((TileEntityWorkbench)tile).isEmpty() || view.getDistanceSq(tile.getPos()) > 576.0D)
            {
                continue;
            }

            TileEntityWorkbench bench = (TileEntityWorkbench)tile;
            BlockPos pos = bench.getPos();
            double x = pos.getX() + 0.5D - (view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks);
            double y = pos.getY() + 1.0D - (view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks);
            double z = pos.getZ() + 0.5D - (view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks);
            int light = mc.theWorld.getCombinedLight(pos.up(), 0);
            mc.entityRenderer.enableLightmap();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float)(light % 65536), (float)(light / 65536));
            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            EnumFacing forward = bench.away;
            EnumFacing right = forward.rotateY();

            for (int cell = 0; cell < 9; ++cell)
            {
                ItemStack stack = bench.items[cell];

                if (stack == null)
                {
                    continue;
                }

                double across = (cell % 3 - 1) * SPACING;
                double ahead = (1 - cell / 3) * SPACING;
                boolean solid = mc.getRenderItem().getItemModelWithOverrides(stack, mc.theWorld, null).isGui3d();

                /* A bigger stack sits in a small pile */
                for (int layer = 0; layer < Math.min(3, stack.stackSize); ++layer)
                {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(x + right.getFrontOffsetX() * across + forward.getFrontOffsetX() * ahead, y + (solid ? -0.03D : 0.01D) + layer * (solid ? 0.04D : 0.012D),
                            z + right.getFrontOffsetZ() * across + forward.getFrontOffsetZ() * ahead);

                    if (solid)
                    {
                        GlStateManager.scale(0.5F, 0.5F, 0.5F);
                    }
                    else
                    {
                        GlStateManager.rotate(180.0F - forward.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
                        GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
                        GlStateManager.scale(0.25F, 0.25F, 0.25F);
                        GlStateManager.translate(0.0F, -0.125F, 0.0F);
                    }

                    mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.GROUND);
                    GlStateManager.popMatrix();
                }
            }

            ItemStack made = TileEntityWorkbench.result(mc.theWorld, bench.items);

            if (made != null && VR.quickHands() && VR.immersive(Blocks.CRAFTING_TABLE))
            {
                Vec3d at = floating(pos);
                Vec3d[] hand = VR.hand(mc.thePlayer, partialTicks, 1);
                boolean aimed = bench == lookedAt(mc) || hand != null && hand[0].distanceTo(at) < 0.25D;
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, at.yCoord - pos.getY() - 1.0D + y, z);
                float size = aimed ? 1.5F : 1.0F;
                GlStateManager.scale(size, size, size);
                spinning(mc, made, 0.0D, 0.0D, 0.0D);
                GlStateManager.popMatrix();
            }

            GlStateManager.disableRescaleNormal();
            RenderHelper.disableStandardItemLighting();
            mc.entityRenderer.disableLightmap();
        }
    }

    private static int picked(Minecraft mc, java.util.List<Vec3d> cards)
    {
        Vec3d[] ray = cursor(mc);
        int best = -1;
        double near = 0.16D;

        for (int i = 0; i < cards.size(); ++i)
        {
            double along = cards.get(i).subtract(ray[0]).dotProduct(ray[1]);
            double away = ray[0].add(ray[1].scale(along)).distanceTo(cards.get(i));

            if (along > 0.0D && along < 5.0D && away < near)
            {
                near = away;
                best = i;
            }
        }

        return best;
    }

    private static Vec3d beside(Minecraft mc, BlockPos pos, double side, double up)
    {
        EnumFacing right = toward(mc, pos).getOpposite().rotateY();
        return new Vec3d(pos.getX() + 0.5D + right.getFrontOffsetX() * side, pos.getY() + up, pos.getZ() + 0.5D + right.getFrontOffsetZ() * side);
    }

    /* The beacon's immersive sits in the middle of its beam, so it's squeezed into the front of the depth
       range to draw over it. Unlike turning the depth test off, the item still draws right against itself */
    private static void overBeam(boolean over)
    {
        org.lwjgl.opengl.GL11.glDepthRange(0.0D, over ? 0.1D : 1.0D);
    }

    /* Five powers in a row, with II and Regeneration under them */
    private static java.util.List<Vec3d> beaconCards(Minecraft mc, BlockPos pos)
    {
        java.util.List<Vec3d> cards = new java.util.ArrayList<Vec3d>();

        for (int i = 0; i < 5; ++i)
        {
            cards.add(beside(mc, pos, (i - 2) * 0.32D, 1.75D));
        }

        cards.add(beside(mc, pos, -0.2D, 1.35D));
        cards.add(beside(mc, pos, 0.2D, 1.35D));
        return cards;
    }

    private static int beaconCard(Minecraft mc)
    {
        return VR.quickHands() && focus != null && kind(mc, focus) == Blocks.BEACON ? picked(mc, beaconCards(mc, focus)) : -1;
    }

    private static boolean enchanting(Minecraft mc)
    {
        return VR.immersive(Blocks.ENCHANTING_TABLE) && offers != null && altar != null && mc.theWorld.getBlockState(altar).getBlock() == Blocks.ENCHANTING_TABLE;
    }

    private static java.util.List<Vec3d> enchantCards(Minecraft mc)
    {
        java.util.List<Vec3d> cards = new java.util.ArrayList<Vec3d>();

        for (int i = 0; i < 3; ++i)
        {
            cards.add(beside(mc, altar, (i - 1) * 0.42D, 1.52D));
        }

        return cards;
    }

    private static boolean clickCard(Minecraft mc, EntityPlayerSP player)
    {
        int beacon = beaconCard(mc);
        int enchant = enchanting(mc) ? picked(mc, enchantCards(mc)) : -1;

        if (beacon < 0 && enchant < 0)
        {
            return false;
        }

        long now = mc.theWorld.getTotalWorldTime();
        boolean repeat = now >= lastUse && now - lastUse < 6L;
        lastUse = now;

        if (repeat || waiting != 0)
        {
            return true;
        }

        VR.buzz(1, 2000);
        BlockPos on = beacon >= 0 ? focus : altar;
        RayTraceResult at = new RayTraceResult(new Vec3d(on.getX() + 0.5D, on.getY() + 1.0D, on.getZ() + 0.5D), EnumFacing.UP, on);

        if (enchant >= 0 && !player.capabilities.isCreativeMode && offers[enchant][0] > 0
            && (lapisOn(mc) < enchant + 1 || player.experienceLevel < Math.max(offers[enchant][0], enchant + 1)))
        {
            say(player, lapisOn(mc) < enchant + 1 ? "Put " + (enchant + 1 - lapisOn(mc)) + " more lapis on the table" : "You need to be level " + offers[enchant][0]);
        }
        else if (enchant >= 0)
        {
            ask(mc, altar, enchant + 1);
            offers = null;
        }
        else if (beacon >= 5)
        {
            second = second == beacon - 4 ? 0 : beacon - 4;
            say(player, second == 0 ? "No second power" : (second == 1 ? "Level II" : "With Regeneration") + ", needs 4 pyramid levels");
        }
        else
        {
            power = second * 5 + beacon;
            ItemStack held = player.getHeldItemMainhand();
            Item item = held == null ? null : held.getItem();

            if (item == Items.IRON_INGOT || item == Items.GOLD_INGOT || item == Items.DIAMOND || item == Items.EMERALD)
            {
                payment = one(held);
                request(mc, BEACON, at);
            }
            else
            {
                say(player, powerName() + ": hold an ingot or gem and pick it again");
            }
        }

        return true;
    }

    private static void cards(Minecraft mc, Entity view, float partialTicks)
    {
        if (!VR.quickHands())
        {
            return;
        }

        double vx = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double vy = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double vz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        if (focus != null && kind(mc, focus) == Blocks.BEACON)
        {
            java.util.List<Vec3d> cards = beaconCards(mc, focus);
            int aimed = picked(mc, cards);
            TileEntity tile = mc.theWorld.getTileEntity(focus);
            int levels = tile instanceof net.minecraft.tileentity.TileEntityBeacon ? ((net.minecraft.tileentity.TileEntityBeacon)tile).getField(0) : 4;
            int[] ids = {1, 3, 11, 8, 5, 5, 10};
            overBeam(true);

            for (int i = 0; i < cards.size(); ++i)
            {
                Vec3d at = cards.get(i);
                boolean locked = levels < (i < 5 ? PRIMARY_LEVELS[i] : 4);
                /* The power the beacon is giving out now gets a green card */
                boolean running = tile instanceof net.minecraft.tileentity.TileEntityBeacon && (i < 5
                    ? ((net.minecraft.tileentity.TileEntityBeacon)tile).getField(1) == ids[i]
                    : i == 6 && ((net.minecraft.tileentity.TileEntityBeacon)tile).getField(2) == 10);
                billboard(view, at.xCoord - vx, at.yCoord - vy, at.zCoord - vz);

                if (i == aimed)
                {
                    GlStateManager.scale(1.4F, 1.4F, 1.4F);
                }

                net.minecraft.client.gui.Gui.drawRect(-11, -11, 11, 11, i >= 5 && second == i - 4 ? 0xD0FFFFFF : (running ? 0xD022AA33 : (locked ? 0xA0300000 : 0x80000000)));

                if (i == 5)
                {
                    mc.fontRendererObj.drawString("II", -mc.fontRendererObj.getStringWidth("II") / 2, -4, locked ? 0x777777 : 0x55FFFF);
                }
                else
                {
                    int icon = net.minecraft.potion.Potion.getPotionById(ids[i]).getStatusIconIndex();
                    GlStateManager.translate(0.0F, 0.0F, -0.5F);
                    GlStateManager.enableTexture2D();
                    GlStateManager.color(locked ? 0.3F : 1.0F, locked ? 0.3F : 1.0F, locked ? 0.3F : 1.0F, 1.0F);
                    mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation("textures/gui/container/inventory.png"));
                    part(-9, -9, icon % 8 * 18, 198 + icon / 8 * 18, 18, 18);
                    GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                }

                billboardEnd();
            }

            Vec3d title = beside(mc, focus, 0.0D, 2.1D);
            label(mc, view, title.xCoord - vx, title.yCoord - vy, title.zCoord - vz, 0.6F, 0x90000000,
                new String[] {levels > 0 ? "Pyramid level " + levels : "Needs a pyramid under it"}, new int[] {levels > 0 ? 0xFFFFFF : 0xFF5555});

            if (aimed >= 0)
            {
                int needs = aimed < 5 ? PRIMARY_LEVELS[aimed] : 4;
                String name = aimed == 5 ? "Level II" : (aimed == 6 ? "Regeneration" : EFFECTS[aimed]);
                ItemStack held = mc.thePlayer.getHeldItemMainhand();
                Item item = held == null ? null : held.getItem();
                boolean paying = item == Items.IRON_INGOT || item == Items.GOLD_INGOT || item == Items.DIAMOND || item == Items.EMERALD;
                String how = levels < needs ? "Needs pyramid level " + needs : (aimed >= 5 ? "Pick, then pick a power" : (paying ? "Use to pay with " + held.getDisplayName() : "Hold an ingot or gem"));
                Vec3d under = beside(mc, focus, 0.0D, 1.05D);
                label(mc, view, under.xCoord - vx, under.yCoord - vy, under.zCoord - vz, 0.6F, 0x90000000,
                    new String[] {name, how}, new int[] {0x55FFFF, levels < needs ? 0xFF5555 : 0xAAAAAA});
            }

            overBeam(false);
        }

        if (enchanting(mc))
        {
            java.util.List<Vec3d> cards = enchantCards(mc);
            int aimed = picked(mc, cards);
            int have = lapisOn(mc);
            Vec3d above = beside(mc, altar, 0.0D, 1.82D);
            label(mc, view, above.xCoord - vx, above.yCoord - vy, above.zCoord - vz, 0.5F, 0x90000000,
                new String[] {have == 0 ? "Add lapis to the table" : "Lapis on table: " + have}, new int[] {have == 0 ? 0xFF5555 : 0x66AAFF});

            for (int i = 0; i < 3; ++i)
            {
                Vec3d at = cards.get(i);
                net.minecraft.enchantment.Enchantment clue = offers[i][1] < 0 ? null : net.minecraft.enchantment.Enchantment.getEnchantmentByID(offers[i][1]);
                String level = offers[i][0] <= 0 ? "-" : "Level " + offers[i][0];
                String name = offers[i][0] > 0 && clue != null ? clue.getTranslatedName(offers[i][2]) + "?" : "";
                boolean creative = mc.thePlayer.capabilities.isCreativeMode;
                boolean offered = offers[i][0] > 0;
                boolean lapis = creative || lapisOn(mc) >= i + 1;
                boolean skilled = creative || mc.thePlayer.experienceLevel >= Math.max(offers[i][0], i + 1);
                String cost = offered ? (i + 1) + " Lapis" : "";
                int half = Math.max(mc.fontRendererObj.getStringWidth(level), Math.max(mc.fontRendererObj.getStringWidth(name), mc.fontRendererObj.getStringWidth(cost) + 14)) / 2 + 3;
                /* Long names are drawn smaller, so the cards don't run into each other */
                float small = i == aimed ? 0.65F : Math.min(0.45F, 20.0F / half);
                billboard(view, at.xCoord - vx, at.yCoord - vy, at.zCoord - vz);
                GlStateManager.scale(small, small, small);
                net.minecraft.client.gui.Gui.drawRect(-half, -17, half, 17, offered && (!lapis || !skilled) ? (i == aimed ? 0xD0772222 : 0x90330000) : (i == aimed ? 0xD0553388 : 0x90000000));
                GlStateManager.translate(0.0F, 0.0F, -0.5F);
                mc.fontRendererObj.drawString(level, -mc.fontRendererObj.getStringWidth(level) / 2, -14, skilled ? 0x80FF20 : 0xFF5555);
                mc.fontRendererObj.drawString(name, -mc.fontRendererObj.getStringWidth(name) / 2, -3, 0xFFFFFF);
                mc.fontRendererObj.drawString(cost, -mc.fontRendererObj.getStringWidth(cost) / 2, 8, lapis ? 0x66AAFF : 0xFF5555);
                billboardEnd();
            }
        }
    }

    private static void spinning(Minecraft mc, ItemStack stack, double x, double y, double z)
    {
        GlStateManager.pushMatrix();
        /* The dropped-item pose lifts the model up. Take that back off, so it's drawn right where you aim */
        float lift = mc.getRenderItem().getItemModelWithOverrides(stack, mc.theWorld, null).getItemCameraTransforms().ground.translation.y;
        GlStateManager.translate(x, y - lift, z);
        GlStateManager.rotate((Minecraft.getSystemTime() % 7200L) / 20.0F, 0.0F, 1.0F, 0.0F);
        mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.GROUND);
        GlStateManager.popMatrix();
    }
}
