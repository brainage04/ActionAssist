package io.github.brainage04.actionassist.mixin;

import io.github.brainage04.actionassist.client.ServerAnswers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin implements ServerAnswers {
    @Shadow
    @Final
    private BlockStatePredictionHandler blockStatePredictionHandler;

    @Unique
    private int actionassist$answeredSequence;

    @Inject(method = "handleBlockChangedAck", at = @At("TAIL"))
    private void actionassist$rememberAnswer(int sequence, CallbackInfo callback) {
        actionassist$answeredSequence = sequence;
    }

    @Override
    public boolean actionassist$isAwaitingServer() {
        return actionassist$answeredSequence < blockStatePredictionHandler.currentSequence();
    }
}
