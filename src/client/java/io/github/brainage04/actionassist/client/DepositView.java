package io.github.brainage04.actionassist.client;

import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Owns the camera only while the player leaves it where our last turn put it. */
final class DepositView {
    private static final float STEP = 12.0F;
    private final LocalPlayer player;
    private final Vec3 position;
    private final BlockEntity container;
    private final float originalYaw;
    private final float originalPitch;
    private final BlockPos originalTarget;
    private float yaw;
    private float pitch;
    private int aimedTicks;

    DepositView(Minecraft minecraft, BlockEntity container) {
        this.container = container;
        player = minecraft.player;
        position = player.position();
        originalYaw = yaw = player.getYRot();
        originalPitch = pitch = player.getXRot();
        originalTarget = targetedBlock(minecraft);
    }

    boolean interrupted(Minecraft minecraft, BlockEntity selected) {
        return !ownsView(minecraft)
                || selected != container
                || minecraft.level.getBlockEntity(container.getBlockPos()) != container
                || minecraft.options.keyUse.isDown()
                || minecraft.options.keyAttack.isDown()
                || !player.containerMenu.getCarried().isEmpty();
    }

    private boolean ownsView(Minecraft minecraft) {
        return player == minecraft.player && player.isAlive() && player.position().equals(position)
                && player.getYRot() == yaw && player.getXRot() == pitch;
    }

    boolean aim(Minecraft minecraft) {
        BlockPos target = container.getBlockPos();
        Vec3 delta = Vec3.atCenterOf(target).subtract(player.getEyePosition());
        float targetYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float targetPitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        // A turn at end of tick cannot change this tick's pick. Wait for vanilla to pick again,
        // including its reach, intervening entities, collision shape and line-of-sight checks.
        if (!turn(targetYaw, targetPitch) || !target.equals(targetedBlock(minecraft))) {
            aimedTicks = 0;
            return false;
        }
        return ++aimedTicks >= 3;
    }

    boolean restore(Minecraft minecraft) {
        return turn(originalYaw, originalPitch)
                && Objects.equals(originalTarget, targetedBlock(minecraft));
    }

    void finish(Minecraft minecraft) {
        if (ownsView(minecraft)) {
            player.setYRot(originalYaw);
            player.setXRot(originalPitch);
        }
    }

    private boolean turn(float targetYaw, float targetPitch) {
        float horizontal = Mth.wrapDegrees(targetYaw - yaw);
        float vertical = targetPitch - pitch;
        if (Math.abs(horizontal) < 0.001F && Math.abs(vertical) < 0.001F) {
            return true;
        }
        yaw += Math.clamp(horizontal, -STEP, STEP);
        pitch += Math.clamp(vertical, -STEP, STEP);
        player.setYRot(yaw);
        player.setXRot(pitch);
        return false;
    }

    private static BlockPos targetedBlock(Minecraft minecraft) {
        return minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                ? hit.getBlockPos() : null;
    }
}
