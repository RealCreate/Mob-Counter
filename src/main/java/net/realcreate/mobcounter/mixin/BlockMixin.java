package net.realcreate.mobcounter.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.realcreate.mobcounter.Xray;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** X-ray: blocks in the X-ray list draw every side, even the ones touching stone (which is hidden). */
@Mixin(Block.class)
public abstract class BlockMixin {
	@Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
	private static void mobcounter$xrayFaces(BlockState state, BlockState neighbor, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (Xray.active() && Xray.shows(state)) {
			// Two X-ray blocks of the same kind next to each other hide the side between them, like normal.
			// Not when one of them may be left out as a fake: that would leave a hole in the other.
			cir.setReturnValue(Xray.hidesFakes() || !(Xray.shows(neighbor) && neighbor.getBlock() == state.getBlock()));
		}
	}
}
