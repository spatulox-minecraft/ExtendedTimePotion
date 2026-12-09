package com.spatulox;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potion;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which vanilla potions the mod extends, and which ones it does not yet.
 *
 * <p>A vanilla potion is extendable when it has effects and none of them is
 * instantaneous: water, mundane, healing and harming are not. Two potions are the
 * same "variant" when they share their base name and their effects' amplifiers,
 * so night_vision and long_night_vision are one variant, swiftness and
 * strong_swiftness are two. The mod covers a variant when it registers at least
 * one potion of that variant.
 *
 * <p>Logged when the server starts: the CI copies those lines into the update
 * pull request (tests.server.report in .github/mc-bump.yml), which is how a
 * Minecraft update adding a potion gets noticed. Reads the registries, so like
 * {@link ExtendedTimePotion} it cannot be loaded by the unit tests.
 */
public final class PotionCoverage {
    private PotionCoverage() {
    }

    private record Variant(String name, List<String> effects) {
        static Variant of(Potion potion) {
            List<String> effects = potion.getEffects().stream()
                    .map(effect -> effect.getEffect().getRegisteredName() + " " + (effect.getAmplifier() + 1))
                    .sorted()
                    .toList();
            return new Variant(potion.name(), effects);
        }
    }

    /**
     * @param notExtended vanilla variants no mod potion matches
     * @param orphans     mod potions matching no vanilla variant, e.g. after Mojang
     *                    changed an amplifier
     */
    public record Result(int vanillaPotions, int extendable, int covered, int modPotions,
                         List<String> notExtended, List<String> orphans) {
        public boolean complete() {
            return notExtended.isEmpty() && orphans.isEmpty();
        }

        // Every line starts with "Potion coverage: ", the one pattern
        // .github/mc-bump.yml copies into the pull request. One pattern rather
        // than one per kind: mc-bump says "(not reported)" for a pattern that
        // matches nothing, which a run with nothing missing would print forever.
        public String summary() {
            return "Potion coverage: %d/%d vanilla variants extended (%d vanilla potions, %d mod potions)"
                    .formatted(covered, extendable, vanillaPotions, modPotions);
        }

        public List<String> problems() {
            List<String> lines = new ArrayList<>();
            notExtended.forEach(variant -> lines.add("Potion coverage: vanilla potion not extended: " + variant));
            orphans.forEach(variant -> lines.add("Potion coverage: mod potion matching no vanilla potion: " + variant));
            return lines;
        }

        public void log(Logger logger) {
            logger.info(summary());
            problems().forEach(logger::warn);
        }
    }

    public static Result compute() {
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
        int covered = (int) vanilla.keySet().stream().filter(mod::containsKey).count();
        int modPotions = mod.values().stream().mapToInt(List::size).sum();

        return new Result(vanillaPotions, vanilla.size(), covered, modPotions, notExtended, orphans);
    }

    private static String describe(Variant variant, List<Identifier> ids) {
        return variant.name() + " " + variant.effects() + " " + ids;
    }
}
