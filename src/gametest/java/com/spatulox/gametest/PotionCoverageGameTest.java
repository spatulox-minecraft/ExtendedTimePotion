package com.spatulox.gametest;

import com.spatulox.ExtendedTimePotion;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fails when Minecraft ships a potion the mod does not extend yet, or when one of
 * the mod's potions no longer matches any vanilla one.
 *
 * <p>A vanilla potion is extendable when it has effects and none of them is
 * instantaneous: water, mundane, healing and harming are not. Two potions are the
 * same "variant" when they share their base name and their effects' amplifiers,
 * so night_vision and long_night_vision are one variant, swiftness and
 * strong_swiftness are two. The mod covers a variant when it registers at least
 * one potion of that variant.
 *
 * <p>Runs last on purpose: a client gametest failure stops the ones after it, and
 * "Minecraft added a potion" must not hide a broken world reload.
 */
public class PotionCoverageGameTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("extended-time-potion-test");

	private record Variant(String name, List<String> effects) {
		static Variant of(Potion potion) {
			List<String> effects = potion.getEffects().stream()
					.map(effect -> effect.getEffect().getRegisteredName() + " " + (effect.getAmplifier() + 1))
					.sorted()
					.toList();
			return new Variant(potion.name(), effects);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		String failure = context.computeOnClient(client -> check());
		if (failure != null) {
			throw new AssertionError(failure);
		}
	}

	private static String check() {
		Map<Variant, List<Identifier>> vanilla = new LinkedHashMap<>();
		Map<Variant, List<Identifier>> mod = new LinkedHashMap<>();
		int vanillaPotions = 0;

		for (Identifier id : BuiltInRegistries.POTION.keySet()) {
			Potion potion = BuiltInRegistries.POTION.getValue(id);
			if (Identifier.DEFAULT_NAMESPACE.equals(id.getNamespace())) {
				vanillaPotions++;
				if (!potion.getEffects().isEmpty() && !potion.hasInstantEffects()) {
					vanilla.computeIfAbsent(Variant.of(potion), variant -> new ArrayList<>()).add(id);
				}
			} else if (ExtendedTimePotion.MOD_ID.equals(id.getNamespace())) {
				mod.computeIfAbsent(Variant.of(potion), variant -> new ArrayList<>()).add(id);
			}
		}

		List<String> notExtended = vanilla.entrySet().stream()
				.filter(entry -> !mod.containsKey(entry.getKey()))
				.map(entry -> describe(entry.getKey(), entry.getValue()))
				.toList();
		List<String> orphans = mod.entrySet().stream()
				.filter(entry -> !vanilla.containsKey(entry.getKey()))
				.map(entry -> describe(entry.getKey(), entry.getValue()))
				.toList();
		long covered = vanilla.keySet().stream().filter(mod::containsKey).count();
		int modPotions = mod.values().stream().mapToInt(List::size).sum();

		// One line to compare two Minecraft versions at a glance.
		LOGGER.info("Potion coverage: {}/{} extendable vanilla variants extended ({} vanilla potions, {} mod potions)",
				covered, vanilla.size(), vanillaPotions, modPotions);

		List<String> problems = new ArrayList<>();
		if (!notExtended.isEmpty()) {
			problems.add("vanilla potions the mod does not extend: " + String.join("; ", notExtended));
		}
		if (!orphans.isEmpty()) {
			problems.add("mod potions matching no vanilla potion: " + String.join("; ", orphans));
		}
		problems.forEach(LOGGER::error);
		return problems.isEmpty() ? null : String.join("\n", problems);
	}

	private static String describe(Variant variant, List<Identifier> ids) {
		return variant.name() + " " + variant.effects() + " " + ids;
	}
}
