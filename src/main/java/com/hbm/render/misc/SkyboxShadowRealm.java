package com.hbm.render.misc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class SkyboxShadowRealm extends IRenderHandler {

    private static final ResourceLocation[] SKYBOX_TEXTURES = new ResourceLocation[] {
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/0.png"), // Down
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/1.png"), // North
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/2.png"), // South
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/3.png"), // Up
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/4.png"), // East
            new ResourceLocation("hbm", "textures/misc/shadow_realm_skybox/5.png")  // West
    };

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        GlStateManager.disableFog();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.depthMask(false);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        for (int i = 0; i < 6; ++i) {
            GlStateManager.pushMatrix();

            switch (i) {
                case 1 -> GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                case 2 -> GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
                case 3 -> GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
                case 4 -> GlStateManager.rotate(90.0F, 0.0F, 0.0F, 1.0F);
                case 5 -> GlStateManager.rotate(-90.0F, 0.0F, 0.0F, 1.0F);
            }

            mc.getTextureManager().bindTexture(SKYBOX_TEXTURES[i]);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            buffer.pos(-100.0D, -100.0D, -100.0D).tex(0.0D, 0.0D).color(255, 255, 255, 255).endVertex();
            buffer.pos(-100.0D, -100.0D, 100.0D).tex(0.0D, 1.0D).color(255, 255, 255, 255).endVertex();
            buffer.pos(100.0D, -100.0D, 100.0D).tex(1.0D, 1.0D).color(255, 255, 255, 255).endVertex();
            buffer.pos(100.0D, -100.0D, -100.0D).tex(1.0D, 0.0D).color(255, 255, 255, 255).endVertex();
            tessellator.draw();

            GlStateManager.popMatrix();
        }

        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
    }
}