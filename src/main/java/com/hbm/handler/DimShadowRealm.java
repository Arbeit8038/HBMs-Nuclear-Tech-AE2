package com.hbm.handler;

import com.hbm.blocks.ModBlocks;
import com.hbm.capability.HbmLivingProps;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.AdvancementManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.DimensionType;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "hbm")
public class DimShadowRealm {

    public static final int DIM_ID = 1916169;
    public static DimensionType SHADOW_REALM_TYPE;

    private static final String NBT_DATA_KEY = "hbm_shadow_realm_backup";
    private static final UUID HALF_HEART_MODIFIER_ID = UUID.fromString("9b3e4c2a-1916-1690-8888-000000000001");

    public static void registerDimension() {
        SHADOW_REALM_TYPE = DimensionType.register("shadow_realm", "_shadow_realm", DIM_ID, WorldProviderShadowRealm.class, false);
        DimensionManager.registerDimension(DIM_ID, SHADOW_REALM_TYPE);
    }

    public static void sendToShadowRealm(EntityPlayerMP player) {
        if (player.dimension == DIM_ID) return;

        NBTTagCompound persisted = getPersistedNBT(player);
        NBTTagCompound backup = new NBTTagCompound();

        backup.setTag("Inventory", saveFullInventory(player));

        backup.setInteger("ExpLevel", player.experienceLevel);
        backup.setFloat("ExpProgress", player.experience);
        backup.setInteger("ExpTotal", player.experienceTotal);

        backup.setInteger("ReturnDim", player.dimension);
        backup.setDouble("ReturnX", player.posX);
        backup.setDouble("ReturnY", player.posY);
        backup.setDouble("ReturnZ", player.posZ);
        backup.setFloat("ReturnYaw", player.rotationYaw);
        backup.setFloat("ReturnPitch", player.rotationPitch);

        persisted.setTag(NBT_DATA_KEY, backup);

        HbmLivingProps.setDigamma(player, 0.0D);
        player.inventory.clear();
        player.inventoryContainer.detectAndSendChanges();

        player.experienceLevel = 0;
        player.experience = 0.0F;
        player.experienceTotal = 0;

        player.getFoodStats().setFoodLevel(20);
        player.getFoodStats().setFoodSaturationLevel(20.0F);

        applyHalfHeart(player);

        player.changeDimension(DIM_ID, new BlankTeleporter(player.getServer().getWorld(DIM_ID), DIM_ID, 2.0D, DIM_ID));
    }

    private static NBTTagList saveFullInventory(EntityPlayer player) {
        NBTTagList list = new NBTTagList();
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            ItemStack stack = player.inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setInteger("Slot", slot);
                stack.copy().writeToNBT(entry);
                list.appendTag(entry);
            }
        }
        return list;
    }

    private static void restoreFullInventory(EntityPlayer player, NBTTagList list) {
        player.inventory.clear();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getInteger("Slot");
            ItemStack restored = new ItemStack(entry);
            if (slot >= 0 && slot < player.inventory.getSizeInventory()) {
                player.inventory.setInventorySlotContents(slot, restored);
            } else {
                player.inventory.addItemStackToInventory(restored);
            }
        }
        player.inventoryContainer.detectAndSendChanges();
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.toDim == DIM_ID && event.player instanceof EntityPlayerMP player) {
            AdvancementManager.grantAchievement(player, AdvancementManager.digammaKnow);
            if (player.getServer() != null) {
                player.getServer().getPlayerList().sendMessage(ModDamageSource.digamma.getDeathMessage(player));
            }
        }
    }

    private static void applyHalfHeart(EntityPlayer player) {
        IAttributeInstance maxHealth = player.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        if (maxHealth.getModifier(HALF_HEART_MODIFIER_ID) == null) {
            maxHealth.applyModifier(new AttributeModifier(HALF_HEART_MODIFIER_ID, "Shadow Realm Frailty", -0.95D, 2));
        }
        player.setHealth(1.0F);
    }

    private static void removeHalfHeart(EntityPlayer player) {
        IAttributeInstance maxHealth = player.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        AttributeModifier mod = maxHealth.getModifier(HALF_HEART_MODIFIER_ID);
        if (mod != null) {
            maxHealth.removeModifier(mod);
        }
        player.setHealth(player.getMaxHealth());
    }

    private static NBTTagCompound getPersistedNBT(EntityPlayer player) {
        NBTTagCompound entityData = player.getEntityData();
        if (!entityData.hasKey(EntityPlayer.PERSISTED_NBT_TAG, Constants.NBT.TAG_COMPOUND)) {
            entityData.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return entityData.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.world.isRemote) return;
        if (event.player.dimension == DIM_ID) {
            event.player.getFoodStats().setFoodLevel(20);
            event.player.getFoodStats().setFoodSaturationLevel(20.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onShadowRealmDeath(LivingDeathEvent event) {
        if (event.getEntity().world.isRemote) return;
        if (event.getEntityLiving() instanceof EntityPlayerMP player && player.dimension == DIM_ID) {
            player.inventory.clear();

            DamageSource original = event.getSource();
            DamageSource abyssExit = new DamageSource("hbm.shadow_realm_exit") {
                @Override
                public ITextComponent getDeathMessage(net.minecraft.entity.EntityLivingBase entityLivingBaseIn) {
                    return new TextComponentTranslation("death.attack.hbm.shadow_realm_exit", entityLivingBaseIn.getDisplayName());
                }
            }.setDamageBypassesArmor().setDamageIsAbsolute().setDamageAllowedInCreativeMode();

            if (!"hbm.shadow_realm_exit".equals(original.getDamageType())) {
                event.setCanceled(true);
                player.setHealth(0.0F);
                player.onDeath(abyssExit);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.player instanceof EntityPlayerMP player)) return;

        NBTTagCompound persisted = getPersistedNBT(player);
        if (!persisted.hasKey(NBT_DATA_KEY, Constants.NBT.TAG_COMPOUND)) return;

        NBTTagCompound backup = persisted.getCompoundTag(NBT_DATA_KEY);
        persisted.removeTag(NBT_DATA_KEY);

        removeHalfHeart(player);

        restoreFullInventory(player, backup.getTagList("Inventory", Constants.NBT.TAG_COMPOUND));

        player.experienceLevel = backup.getInteger("ExpLevel");
        player.experience = backup.getFloat("ExpProgress");
        player.experienceTotal = backup.getInteger("ExpTotal");

        int returnDim = backup.getInteger("ReturnDim");
        double rx = backup.getDouble("ReturnX");
        double ry = backup.getDouble("ReturnY");
        double rz = backup.getDouble("ReturnZ");
        float yaw = backup.getFloat("ReturnYaw");
        float pitch = backup.getFloat("ReturnPitch");

        if (player.dimension != returnDim) {
            player.changeDimension(returnDim, new BlankTeleporter(player.getServer().getWorld(returnDim), rx, ry, rz));
        }
        player.connection.setPlayerLocation(rx, ry, rz, yaw, pitch);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Pre event) {
        EntityPlayer player = net.minecraft.client.Minecraft.getMinecraft().player;
        if (player != null && player.dimension == DIM_ID) {
            if (event.getType() == RenderGameOverlayEvent.ElementType.EXPERIENCE
                    || event.getType() == RenderGameOverlayEvent.ElementType.FOOD) {
                event.setCanceled(true);
            }
        }
    }

    public static class BlankTeleporter extends Teleporter {
        private final double x, y, z;

        public BlankTeleporter(WorldServer worldIn, double x, double y, double z) {
            super(worldIn);
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public void placeInPortal(net.minecraft.entity.Entity entityIn, float rotationYaw) {
            entityIn.setLocationAndAngles(this.x, this.y, this.z, entityIn.rotationYaw, entityIn.rotationPitch);
            entityIn.motionX = 0.0D;
            entityIn.motionY = 0.0D;
            entityIn.motionZ = 0.0D;
        }

        @Override
        public boolean placeInExistingPortal(net.minecraft.entity.Entity entityIn, float rotationYaw) {
            placeInPortal(entityIn, rotationYaw);
            return true;
        }

        @Override
        public boolean makePortal(net.minecraft.entity.Entity entityIn) {
            return true;
        }
    }

    public static class WorldProviderShadowRealm extends WorldProvider {
        @Override
        public DimensionType getDimensionType() {
            return SHADOW_REALM_TYPE;
        }

        @Override
        public IChunkGenerator createChunkGenerator() {
            return new ChunkGeneratorShadowRealm(this.world);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IRenderHandler getSkyRenderer() {
            if (super.getSkyRenderer() == null) {
                this.setSkyRenderer(new com.hbm.render.misc.SkyboxShadowRealm());
            }
            return super.getSkyRenderer();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IRenderHandler getCloudRenderer() {
            if (super.getCloudRenderer() == null) {
                this.setCloudRenderer(new IRenderHandler() {
                    @Override
                    public void render(float partialTicks, net.minecraft.client.multiplayer.WorldClient world, net.minecraft.client.Minecraft mc) {
                        // disables clouds
                    }
                });
            }
            return super.getCloudRenderer();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public net.minecraft.util.math.Vec3d getFogColor(float celestialAngle, float partialTicks) {
            return new net.minecraft.util.math.Vec3d(0.0D, 0.0D, 0.0D);
        }

        @Override
        public boolean canRespawnHere() {
            return false;
        }

        @Override
        public boolean isSurfaceWorld() {
            return false;
        }

        @Override
        public float calculateCelestialAngle(long worldTime, float partialTicks) {
            return 0.5F;
        }

        @Override
        @Nullable
        @SideOnly(Side.CLIENT)
        public float[] calcSunriseSunsetColors(float celestialAngle, float partialTicks) {
            return null;
        }
    }


    public static class ChunkGeneratorShadowRealm implements IChunkGenerator {
        private final World world;

        public ChunkGeneratorShadowRealm(World world) {
            this.world = world;
        }

        @Override
        public Chunk generateChunk(int x, int z) {
            ChunkPrimer primer = new ChunkPrimer();
            IBlockState abyssState = ModBlocks.abyss.getDefaultState();
            for (int bx = 0; bx < 16; bx++) {
                for (int bz = 0; bz < 16; bz++) {
                    primer.setBlockState(bx, 0, bz, abyssState);
                }
            }
            Chunk chunk = new Chunk(this.world, primer, x, z);
            chunk.generateSkylightMap();
            return chunk;
        }

        @Override
        public void populate(int x, int z) {}

        @Override
        public boolean generateStructures(Chunk chunkIn, int x, int z) {
            return false;
        }

        @Override
        public List<Biome.SpawnListEntry> getPossibleCreatures(net.minecraft.entity.EnumCreatureType creatureType, BlockPos pos) {
            return Collections.emptyList();
        }

        @Nullable
        @Override
        public BlockPos getNearestStructurePos(World worldIn, String structureName, BlockPos position, boolean findUnexplored) {
            return null;
        }

        @Override
        public void recreateStructures(Chunk chunkIn, int x, int z) {}

        @Override
        public boolean isInsideStructure(World worldIn, String structureName, BlockPos pos) {
            return false;
        }
    }
}