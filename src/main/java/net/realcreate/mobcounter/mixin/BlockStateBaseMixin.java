package net.realcreate.mobcounter.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.realcreate.mobcounter.Xray;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * X-ray: hidden blocks don't cast corner shadows (ambient occlusion) on the X-ray blocks next to them, so ores
 * inside stone are drawn bright instead of nearly black. Also covers Fabric's own block renderer.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Inject(method = "getShadeBrightness", at = @At("HEAD"), cancellable = true)
	private void mobcounter$xrayNoShade(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if (Xray.active() && !Xray.shows((BlockState) (Object) this)) cir.setReturnValue(1.0F);
	}
}
