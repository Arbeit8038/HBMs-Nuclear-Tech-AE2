package com.hbm.handler;

import com.hbm.blocks.ModBlocks;
import com.hbm.capability.HbmLivingProps;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.AdvancementManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.DimensionType;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = "hbm")
public class DimShadowRealm {

    public static final int DIM_ID = 1916169;
    public static DimensionType SHADOW_REALM_TYPE;
    public static final Biome BIOME_ABYSS = new BiomeAbyss();

    private static final String NBT_DATA_KEY = "hbm_shadow_realm_backup";
    private static final UUID HALF_HEART_MODIFIER_ID = UUID.fromString("9b3e4c2a-1916-1690-8888-000000000001");

    private static final int EXIT_CUE_INDEX = 8;
    private static final int EXIT_KILL_DELAY_TICKS = 284;

    private static class VisitSession {
        final List<Integer> remainingCues;
        int nextCueTimer;
        int exitCountdown = -1;

        VisitSession(Random rand) {
            this.remainingCues = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8));
            Collections.shuffle(this.remainingCues, rand);
            // first cue plays after 15-25 secs
            this.nextCueTimer = 300 + rand.nextInt(201);
        }
    }

    private static final Map<UUID, VisitSession> ACTIVE_VISITS = new ConcurrentHashMap<>();

    @SideOnly(Side.CLIENT)
    private static AbyssLoopSound activeLoopSound = null;

    public static void registerDimension() {
        SHADOW_REALM_TYPE = DimensionType.register("shadow_realm", "_shadow_realm", DIM_ID, WorldProviderShadowRealm.class, false);
        DimensionManager.registerDimension(DIM_ID, SHADOW_REALM_TYPE);
    }

    @SubscribeEvent
    public static void registerBiomes(RegistryEvent.Register<Biome> event) {
        event.getRegistry().register(BIOME_ABYSS);
    }

    public static void sendToShadowRealm(EntityPlayerMP player) {
        if (player.dimension == DIM_ID) return;

        NBTTagCompound fullPlayerSnapshot = new NBTTagCompound();
        player.writeToNBT(fullPlayerSnapshot);

        fullPlayerSnapshot.removeTag("ForgeData");

        NBTTagCompound backup = new NBTTagCompound();
        backup.setTag("PlayerNBT", fullPlayerSnapshot);
        backup.setInteger("ReturnDim", player.dimension);
        backup.setDouble("ReturnX", player.posX);
        backup.setDouble("ReturnY", player.posY);
        backup.setDouble("ReturnZ", player.posZ);
        backup.setFloat("ReturnYaw", player.rotationYaw);
        backup.setFloat("ReturnPitch", player.rotationPitch);

        getPersistedNBT(player).setTag(NBT_DATA_KEY, backup);

        HbmLivingProps.setDigamma(player, 0.0D);
        HbmLivingProps.setRadiation(player, 0.0D);
        HbmLivingProps.setAsbestos(player, 0);
        HbmLivingProps.setBlackLung(player, 0);
        HbmLivingProps.setContagion(player, 0);
        HbmLivingProps.setNeutron(player, 0.0D);

        player.clearActivePotions();
        player.extinguish();
        player.setAir(300);
        player.setAbsorptionAmount(0.0F);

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

    public static void escapeFromShadowRealm(EntityPlayerMP player) {
        if (player.dimension != DIM_ID) return;

        ACTIVE_VISITS.remove(player.getUniqueID());

        NBTTagCompound persisted = getPersistedNBT(player);
        if (!persisted.hasKey(NBT_DATA_KEY, Constants.NBT.TAG_COMPOUND)) {
            removeHalfHeart(player);
            player.setHealth(player.getMaxHealth());
            player.changeDimension(0, new BlankTeleporter(player.getServer().getWorld(0), 0.5D, 80.0D, 0.5D));
            return;
        }

        NBTTagCompound backup = persisted.getCompoundTag(NBT_DATA_KEY);
        persisted.removeTag(NBT_DATA_KEY);

        int returnDim = backup.getInteger("ReturnDim");
        double rx = backup.getDouble("ReturnX");
        double ry = backup.getDouble("ReturnY");
        double rz = backup.getDouble("ReturnZ");
        float yaw = backup.getFloat("ReturnYaw");
        float pitch = backup.getFloat("ReturnPitch");

        if (player.dimension != returnDim) {
            player.changeDimension(returnDim, new BlankTeleporter(player.getServer().getWorld(returnDim), rx, ry, rz));
        }

        removeHalfHeart(player);
        NBTTagCompound currentForgeData = player.getEntityData().copy();
        player.readFromNBT(backup.getCompoundTag("PlayerNBT"));
        for (String key : currentForgeData.getKeySet()) {
            player.getEntityData().setTag(key, currentForgeData.getTag(key));
        }
        removeHalfHeart(player);
        HbmLivingProps.setDigamma(player, 0.0D);

        player.inventoryContainer.detectAndSendChanges();
        player.connection.setPlayerLocation(rx, ry, rz, yaw, pitch);

        if (player.getServer() != null) {
            player.getServer().getPlayerList().sendMessage(
                    new TextComponentTranslation("death.attack.hbm.shadow_realm_exit", player.getDisplayName())
            );
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.toDim == DIM_ID && event.player instanceof EntityPlayerMP player) {
            AdvancementManager.grantAchievement(player, AdvancementManager.digammaKnow);
            if (player.getServer() != null) {
                player.getServer().getPlayerList().sendMessage(ModDamageSource.digamma.getDeathMessage(player));
            }
            ACTIVE_VISITS.put(player.getUniqueID(), new VisitSession(player.getRNG()));
        } else if (event.fromDim == DIM_ID) {
            ACTIVE_VISITS.remove(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE_VISITS.remove(event.player.getUniqueID());
    }

    private static SoundEvent getCueSound(int index) {
        return switch (index) {
            case 0 -> HBMSoundHandler.abyssCue1;
            case 1 -> HBMSoundHandler.abyssCue2;
            case 2 -> HBMSoundHandler.abyssCue3;
            case 3 -> HBMSoundHandler.abyssCue4;
            case 4 -> HBMSoundHandler.abyssCue5;
            case 5 -> HBMSoundHandler.abyssCue6;
            case 6 -> HBMSoundHandler.abyssCue7;
            case 7 -> HBMSoundHandler.abyssCue8;
            default -> HBMSoundHandler.abyssCueExit;
        };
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
        if (!(event.player instanceof EntityPlayerMP player)) return;

        if (player.dimension == DIM_ID) {
            player.getFoodStats().setFoodLevel(20);
            player.getFoodStats().setFoodSaturationLevel(20.0F);

            if (!player.isEntityAlive()) return;

            VisitSession session = ACTIVE_VISITS.computeIfAbsent(player.getUniqueID(), id -> new VisitSession(player.getRNG()));

            if (session.exitCountdown > 0) {
                session.exitCountdown--;
                if (session.exitCountdown == 0) {
                    escapeFromShadowRealm(player);
                }
                return;
            }

            if (!session.remainingCues.isEmpty()) {
                session.nextCueTimer--;
                if (session.nextCueTimer <= 0) {
                    int cueIndex = session.remainingCues.remove(0);
                    SoundEvent cueSound = getCueSound(cueIndex);

                    player.connection.sendPacket(new SPacketSoundEffect(
                            cueSound, SoundCategory.AMBIENT,
                            player.posX, player.posY, player.posZ,
                            1.0F, 1.0F
                    ));

                    if (cueIndex == EXIT_CUE_INDEX) {
                        session.exitCountdown = EXIT_KILL_DELAY_TICKS;
                    } else {
                        // next cue in 15-30 secs
                        session.nextCueTimer = 300 + player.getRNG().nextInt(301);
                    }
                }
            }
        }
    }

    // more or less stops you from dying
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onShadowRealmDeath(LivingDeathEvent event) {
        if (event.getEntity().world.isRemote) return;
        if (event.getEntityLiving() instanceof EntityPlayerMP player && player.dimension == DIM_ID) {
            event.setCanceled(true);
            escapeFromShadowRealm(player);
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        if (mc.world != null && mc.player != null && mc.world.getBiome(mc.player.getPosition()) == BIOME_ABYSS) {
            if (activeLoopSound == null || activeLoopSound.isDonePlaying() || !mc.getSoundHandler().isSoundPlaying(activeLoopSound)) {
                activeLoopSound = new AbyssLoopSound(mc.player);
                mc.getSoundHandler().playSound(activeLoopSound);
            }
        } else if (activeLoopSound != null) {
            mc.getSoundHandler().stopSound(activeLoopSound);
            activeLoopSound = null;
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Pre event) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player != null && player.dimension == DIM_ID) {
            if (event.getType() == RenderGameOverlayEvent.ElementType.EXPERIENCE
                    || event.getType() == RenderGameOverlayEvent.ElementType.FOOD) {
                event.setCanceled(true);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public static class AbyssLoopSound extends MovingSound {
        private final EntityPlayer player;

        public AbyssLoopSound(EntityPlayer player) {
            super(HBMSoundHandler.abyssLoop, SoundCategory.AMBIENT);
            this.player = player;
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.85F;
            this.pitch = 1.0F;
            this.xPosF = (float) player.posX;
            this.yPosF = (float) player.posY;
            this.zPosF = (float) player.posZ;
        }

        @Override
        public void update() {
            if (this.player == null || this.player.isDead || this.player.world.getBiome(this.player.getPosition()) != BIOME_ABYSS) {
                this.donePlaying = true;
                return;
            }
            this.xPosF = (float) this.player.posX;
            this.yPosF = (float) this.player.posY;
            this.zPosF = (float) this.player.posZ;
        }
    }

    public static class BiomeAbyss extends Biome {
        public BiomeAbyss() {
            super(new BiomeProperties("Abyss")
                    .setBaseHeight(0.0F)
                    .setHeightVariation(0.0F)
                    .setTemperature(0.5F)
                    .setRainfall(0.0F)
                    .setRainDisabled());

            this.setRegistryName("hbm", "abyss");
            this.spawnableMonsterList.clear();
            this.spawnableCreatureList.clear();
            this.spawnableWaterCreatureList.clear();
            this.spawnableCaveCreatureList.clear();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getSkyColorByTemp(float currentTemperature) {
            return 0x000000;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getGrassColorAtPos(BlockPos pos) {
            return 0x000000;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getFoliageColorAtPos(BlockPos pos) {
            return 0x000000;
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
        protected void init() {
            this.biomeProvider = new BiomeProviderSingle(BIOME_ABYSS);
        }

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
                    public void render(float partialTicks, WorldClient world, Minecraft mc) {
                        // disables clouds
                    }
                });
            }
            return super.getCloudRenderer();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public Vec3d getFogColor(float celestialAngle, float partialTicks) {
            return new Vec3d(0.0D, 0.0D, 0.0D);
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
            byte abyssId = (byte) Biome.getIdForBiome(BIOME_ABYSS);
            Arrays.fill(chunk.getBiomeArray(), abyssId);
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