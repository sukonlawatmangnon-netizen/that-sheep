package com.example.examplemod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class ForgottenKingRenderer extends MobRenderer<ForgottenKingEntity, EndermanModel<ForgottenKingEntity>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/enderman/enderman.png");

    public ForgottenKingRenderer(EntityRendererProvider.Context context) {
        super(context, new EndermanModel<>(context.bakeLayer(ModelLayers.ENDERMAN)), 1.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(ForgottenKingEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(ForgottenKingEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(3.1F, 3.1F, 3.1F);
    }

    @Override
    public void render(ForgottenKingEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        // วาดมือชั่วคราวเป็นก้อนออบซิเดียน
        for (int i = 0; i < ForgottenKingEntity.HAND_COUNT; i++) {
            if (!entity.isHandAlive(i)) {
                continue;
            }
            Vec3 o = entity.getHandOffset(i, partialTick);
            poseStack.pushPose();
            poseStack.translate(o.x, o.y, o.z);
            poseStack.scale(ForgottenKingEntity.HAND_SIZE, ForgottenKingEntity.HAND_SIZE, ForgottenKingEntity.HAND_SIZE);
            poseStack.translate(-0.5D, -0.5D, -0.5D);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    Blocks.OBSIDIAN.defaultBlockState(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
    }
}
