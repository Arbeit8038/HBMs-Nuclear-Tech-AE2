package com.hbm.items.special;

import com.hbm.items.ModItems;
import net.minecraft.block.BlockJukebox;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = "hbm")
public class ItemModRecord extends ItemRecord {

	private static final Map<String, ItemModRecord> modRecords = new HashMap<String, ItemModRecord>();
	public final String recordName;

	private static final double KILL_TIME_SECONDS = 37.5;
	private static final int KILL_TICKS = (int) Math.round(KILL_TIME_SECONDS * 20.0);

	public static final DamageSource Z2XH3M_DAMAGE = new DamageSource("hbm.z2xhc3m")
			.setDamageBypassesArmor()
			.setDamageIsAbsolute()
		    .setDamageAllowedInCreativeMode();

	private static class ActiveTrack {
		final int dim;
		final BlockPos pos;
		final UUID playerUUID;
		int ticksRemaining;

		ActiveTrack(int dim, BlockPos pos, UUID playerUUID, int ticksRemaining) {
			this.dim = dim;
			this.pos = pos;
			this.playerUUID = playerUUID;
			this.ticksRemaining = ticksRemaining;
		}
	}

	private static final Map<BlockPos, ActiveTrack> ACTIVE_TRACKS = new ConcurrentHashMap<>();

	public ItemModRecord(String p_i46742_1_, SoundEvent soundIn, String name) {
		super(p_i46742_1_, soundIn);
		this.setTranslationKey(name);
		this.setRegistryName(name);
		this.setCreativeTab(CreativeTabs.MISC);
		recordName = p_i46742_1_;
		modRecords.put(p_i46742_1_, this);

		ModItems.ALL_ITEMS.add(this);
	}

	@Override
	public EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
		if (worldIn.getBlockState(pos).getBlock() == Blocks.JUKEBOX && !worldIn.getBlockState(pos).getValue(BlockJukebox.HAS_RECORD).booleanValue()) {
			if (worldIn.isRemote) {
				return EnumActionResult.SUCCESS;
			} else {
				ItemStack stack = player.getHeldItem(hand);
				((BlockJukebox)Blocks.JUKEBOX).insertRecord(worldIn, pos, worldIn.getBlockState(pos), stack);
				worldIn.playEvent(null, 1010, pos, Item.getIdFromItem(this));
				stack.shrink(1);
				player.addStat(StatList.RECORD_PLAYED);

				if (this == ModItems.record_z2xhc3m) {
					ACTIVE_TRACKS.put(pos.toImmutable(), new ActiveTrack(
							worldIn.provider.getDimension(),
							pos.toImmutable(),
							player.getUniqueID(),
							KILL_TICKS
					));
				}

				return EnumActionResult.SUCCESS;
			}
		} else {
			return EnumActionResult.PASS;
		}
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END || ACTIVE_TRACKS.isEmpty()) return;

		MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
		if (server == null) return;

		Iterator<Map.Entry<BlockPos, ActiveTrack>> it = ACTIVE_TRACKS.entrySet().iterator();
		while (it.hasNext()) {
			ActiveTrack track = it.next().getValue();
			World world = server.getWorld(track.dim);

			// Automatically cancels if the jukebox is broken or the record is ejected
			if (world == null
					|| world.getBlockState(track.pos).getBlock() != Blocks.JUKEBOX
					|| !world.getBlockState(track.pos).getValue(BlockJukebox.HAS_RECORD)) {
				it.remove();
				continue;
			}

			TileEntity te = world.getTileEntity(track.pos);
			if (!(te instanceof BlockJukebox.TileEntityJukebox)
					|| ((BlockJukebox.TileEntityJukebox) te).getRecord().getItem() != ModItems.record_z2xhc3m) {
				it.remove();
				continue;
			}

			track.ticksRemaining--;
			if (track.ticksRemaining <= 0) {
				it.remove();
				EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(track.playerUUID);
				if (player != null && player.isEntityAlive() && !player.isCreative() && !player.isSpectator()) {
					player.attackEntityFrom(Z2XH3M_DAMAGE, Float.MAX_VALUE);
				}
			}
		}
	}

	@Override
	public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
		tooltip.add(this.getRecordNameLocal());
	}

	@Override
	@SideOnly(Side.CLIENT)
	public String getRecordNameLocal() {
		return I18n.format("item.record." + this.recordName + ".desc");
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.RARE;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public String getItemStackDisplayName(ItemStack stack) {
		return (I18n.format(Items.RECORD_11.getTranslationKey() + ".name")).trim();
	}
}