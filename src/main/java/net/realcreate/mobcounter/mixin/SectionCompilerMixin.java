package net.realcreate.mobcounter.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.realcreate.mobcounter.Xray;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * X-ray: while building a chunk's mesh, every block that isn't in the X-ray list is treated as air, so it is
 * not drawn (and does not hide the chunks behind it). With the ores from the seed on, so are ores that may be fake.
 */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
	@WrapOperation(method = "compile", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState mobcounter$xrayHide(RenderSectionRegion region, BlockPos pos, Operation<BlockState> original) {
		BlockState state = original.call(region, pos);
		if (Xray.active() && !state.isAir() && (!Xray.shows(state) || Xray.hidesFake(region, pos, state))) return Blocks.AIR.defaultBlockState();
		return state;
	}

	/**
	 * X-ray: no ambient occlusion (the shading in corners). The ores are surrounded by stone, which would make every
	 * side of them nearly black.
	 */
	@ModifyArg(method = "compile", index = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;<init>(ZZLnet/minecraft/client/color/block/BlockColors;)V"))
	private boolean mobcounter$xrayNoShadows(boolean ambientOcclusion) {
		return ambientOcclusion && !Xray.active();
	}
}
