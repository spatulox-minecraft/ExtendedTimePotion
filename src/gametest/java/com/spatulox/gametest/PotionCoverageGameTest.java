package com.spatulox.gametest;

import com.spatulox.PotionCoverage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fails when Minecraft ships a potion the mod does not extend yet, or when one of
 * the mod's potions no longer matches any vanilla one (see {@link PotionCoverage}).
 *
 * <p>The update pull request already lists them under "Mod report", from the
 * server log. This red row is on top of it, to catch the eye; the gametest is non
 * blocking, so it never holds an update back.
 *
 * <p>Runs last on purpose: a client gametest failure stops the ones after it, and
 * "Minecraft added a potion" must not hide a broken world reload.
 */
public class PotionCoverageGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("extended-time-potion-test");

	@Override
	public void runTest(ClientGameTestContext context) {
		PotionCoverage.Result result = context.computeOnClient(client -> PotionCoverage.compute());
		result.log(LOGGER);
		if (!result.complete()) {
			throw new AssertionError(String.join("\n", result.problems()));
		}
	}
}
