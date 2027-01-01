package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Test helpers for parts of Fabric's game test API that differ between Minecraft versions. */
@SuppressWarnings("UnstableApiUsage")
public final class TestWorld {
	private TestWorld() {}

	/** After a screen that paused the game: closing the world while the server still pauses sometimes hangs the game. */
	public static void beforeClosing(ClientGameTestContext context) {
		context.waitTicks(10);
	}

	/** Waits until the chunks around the player are drawn. The method this is on has another name on 26.1. */
	public static void waitForChunks(TestSingleplayerContext sp) {
		for (String getter : new String[]{"getConnection", "getClientLevel", "getClientWorld"}) {
			java.lang.reflect.Method m;
			try {
				m = TestSingleplayerContext.class.getMethod(getter);
			} catch (NoSuchMethodException e) {
				continue;
			}
			try {
				m.getReturnType().getMethod("waitForChunksRender").invoke(m.invoke(sp));
				return;
			} catch (java.lang.reflect.InvocationTargetException e) {
				if (e.getCause() instanceof RuntimeException r) throw r;
				if (e.getCause() instanceof Error r) throw r;
				throw new IllegalStateException(e.getCause());
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
		throw new IllegalStateException("No way to wait for chunks found");
	}
}
