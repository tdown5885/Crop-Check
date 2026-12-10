package com.cropcheck;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.Collections;

public class CropCheckClient implements ClientModInitializer {

    private static final int HORIZONTAL_RADIUS = 16;
    private static final int VERTICAL_RADIUS = 6;
    private static final String CHECKMARK = "✔";
    private static final int CHECKMARK_COLOR = 0xFF55FF55; // Opaque bright green (ARGB)

    private static boolean enabled = true;
    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.cropcheck.toggle",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.cropcheck"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            Component.literal("Crop Checkmarks: " + (enabled ? "ON" : "OFF")),
                            true
                    );
                }
            }
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(this::renderCheckmarks);
    }

    private void renderCheckmarks(WorldRenderContext context) {
        if (!enabled) return;

        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;

        PoseStack poseStack = context.matrixStack();
        MultiBufferSource consumers = context.consumers();
        if (poseStack == null || consumers == null) return;

        Camera camera = context.camera();
        Vec3 camPos = camera.getPosition();
        Font font = client.font;
        BlockPos playerPos = client.player.blockPosition();

        BlockPos min = playerPos.offset(-HORIZONTAL_RADIUS, -VERTICAL_RADIUS, -HORIZONTAL_RADIUS);
        BlockPos max = playerPos.offset(HORIZONTAL_RADIUS, VERTICAL_RADIUS, HORIZONTAL_RADIUS);

        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = client.level.getBlockState(pos);
            if (!isFullyGrownCrop(state)) continue;

            double x = pos.getX() + 0.5 - camPos.x;
            double y = pos.getY() + 1.15 - camPos.y;
            double z = pos.getZ() + 0.5 - camPos.z;

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            poseStack.mulPose(camera.rotation());
            poseStack.scale(0.035f, -0.035f, 0.035f);

            float offsetX = -font.width(CHECKMARK) / 2.0f;
            font.drawInBatch(
                    CHECKMARK,
                    offsetX,
                    0,
                    CHECKMARK_COLOR,
                    true,
                    poseStack.last().pose(),
                    consumers,
                    Font.DisplayMode.NORMAL,
                    0,
                    LightTexture.FULL_BRIGHT
            );

            poseStack.popPose();
        }
    }

    private boolean isFullyGrownCrop(BlockState state) {
        Block block = state.getBlock();

        // Covers vanilla wheat/carrots/potatoes/beetroot AND Croptopia ground crops
        if (block instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }

        // Non-CropBlock vanilla crops
        if (block instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= 3;
        }
        if (block instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= 2;
        }
        if (block instanceof SweetBerryBushBlock) {
            return state.getValue(SweetBerryBushBlock.AGE) >= 3;
        }

        // Fallback for Croptopia tree/bush crops that use an "age" IntegerProperty
        String namespace = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
        if ("croptopia".equals(namespace)) {
            for (Property<?> property : state.getProperties()) {
                if (property instanceof IntegerProperty intProp && "age".equals(intProp.getName())) {
                    int maxAge = Collections.max(intProp.getPossibleValues());
                    return state.getValue(intProp) >= maxAge;
                }
            }
        }

        return false;
    }
}
