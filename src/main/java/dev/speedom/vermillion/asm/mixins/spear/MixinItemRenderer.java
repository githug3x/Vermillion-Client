package dev.speedom.vermillion.asm.mixins.spear;

import dev.speedom.vermillion.mod.modules.impl.render.SpearFix;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemRenderer.class)
public class MixinItemRenderer {
    @Unique
    private ModelTransformationMode spearFix$renderMode;

    @ModifyVariable(
        method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;IILnet/minecraft/client/render/model/BakedModel;)V",
        at = @At("HEAD"),
        index = 8,
        argsOnly = true,
        require = 0
    )
    private BakedModel spearFix$replaceRenderModel(BakedModel model, ItemStack stack, ModelTransformationMode mode, boolean leftHanded, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        this.spearFix$renderMode = mode;
        BakedModel spearModel = this.spearFix$getSpearModel(stack, mode);
        return spearModel == null ? model : spearModel;
    }

    @ModifyVariable(
        method = "renderBakedItemModel(Lnet/minecraft/client/render/model/BakedModel;Lnet/minecraft/item/ItemStack;IILnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;)V",
        at = @At("HEAD"),
        index = 1,
        argsOnly = true,
        require = 0
    )
    private BakedModel spearFix$replaceBakedModel(BakedModel model, BakedModel arg, ItemStack stack, int light, int overlay, MatrixStack matrices, VertexConsumer vertices) {
        BakedModel spearModel = this.spearFix$getSpearModel(stack, this.spearFix$renderMode);
        return spearModel == null ? arg : spearModel;
    }

    @Unique
    private BakedModel spearFix$getSpearModel(ItemStack stack, ModelTransformationMode mode) {
        if (SpearFix.INSTANCE != null && SpearFix.INSTANCE.shouldReplaceModel(stack) && mode != null) {
            try {
                return ((FabricBakedModelManager) MinecraftClient.getInstance().getBakedModelManager()).getModel(SpearFix.INSTANCE.getModelId(stack, mode));
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
