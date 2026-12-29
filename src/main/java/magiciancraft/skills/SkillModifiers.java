package magiciancraft.skills;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/** Applies only the effects which are implemented by this foundation. */
public final class SkillModifiers {
    private static final double SPEED_AMOUNT = 0.02D;
    private static final double DAMAGE_AMOUNT = 1.0D;
    private static final double MANA_MAX_AMOUNT = 190.0D;
    private static final double MANA_REGEN_AMOUNT = 3.0D;

    private SkillModifiers() {
    }

    /** Re-applies a deterministic set of modifiers, removing old instances first. */
    public static void applyAll(Player player, SkillData data) {
        if (player.level().isClientSide) {
            return;
        }
        // Clone/respawn creates a fresh attribute map, but login and dimension
        // changes can retain old instances. Remove every mod-owned modifier,
        // including aliases which are no longer present in SkillNode.all().
        clearModModifiers(player, SkillAttributes.MANA_MAX.get());
        clearModModifiers(player, SkillAttributes.MANA_REGEN.get());
        clearModModifiers(player, Attributes.MOVEMENT_SPEED);
        clearModModifiers(player, Attributes.ATTACK_DAMAGE);
        boolean manaPassivesActive = areManaPassivesActive(data);
        for (SkillNode node : SkillNode.all()) {
            // Use the same alias-aware check as combat and mining lookups.
            boolean enabled = data != null && data.isUnlocked(node.getId());
            switch (node.getEffect()) {
                case MANA_MAX -> applyAttribute(player, SkillAttributes.MANA_MAX.get(), node,
                        MANA_MAX_AMOUNT, enabled);
                case MANA_REGEN -> applyAttribute(player, SkillAttributes.MANA_REGEN.get(), node,
                        MANA_REGEN_AMOUNT, enabled);
                case MOVEMENT_SPEED -> applyAttribute(player, Attributes.MOVEMENT_SPEED, node,
                        SPEED_AMOUNT, enabled && manaPassivesActive);
                case ATTACK_DAMAGE, FIST_AND_ATTACK_DAMAGE -> applyAttribute(player, Attributes.ATTACK_DAMAGE, node,
                        DAMAGE_AMOUNT, enabled);
                case FIST_DAMAGE, LEVITATION, SLAM, INCINERATION -> {
                    // Combat abilities are handled by the server combat event listener.
                }
                case JUMP_BOOST, CHARACTER_PERK, MINING_SPEED, MINING_TITAN_SLAM,
                        MINING_TELEKINESIS, MINING_RAPID_FISTS, MINING_TELEKINETIC_ARSENAL,
                        MINING_MEGALITH, CHAR_DASH, CHAR_SOFT_LANDING, CHAR_DOUBLE_JUMP,
                        CHAR_FLIGHT, BARE_HAND_MINING, MANA_SHIELD, NONE -> {
                    // Active abilities are handled by their server-side managers.
                    // Soft Landing is passive and is handled by CharacterAbilityManager.
                }
            }
        }
    }

    /** Movement and mining passives are unlocked skills, but work only in Mana Mode. */
    static boolean areManaPassivesActive(SkillData data) {
        return data != null && data.isManaActive();
    }

    private static void clearModModifiers(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        for (AttributeModifier modifier : List.copyOf(instance.getModifiers())) {
            if (modifier.getName() != null && modifier.getName().startsWith("magiciancraft.")) {
                instance.removeModifier(modifier);
            }
        }
    }

    private static void applyAttribute(Player player, Attribute attribute, SkillNode node,
                                       double amount, boolean enabled) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        UUID id = modifierId(node);
        AttributeModifier existing = instance.getModifier(id);
        if (existing != null) {
            instance.removeModifier(existing);
        }
        if (enabled) {
            instance.addTransientModifier(new AttributeModifier(
                    id, "magiciancraft." + node.getId(), amount, AttributeModifier.Operation.ADDITION));
        }
    }

    private static UUID modifierId(SkillNode node) {
        return UUID.nameUUIDFromBytes(("magiciancraft:" + node.getId()).getBytes(StandardCharsets.UTF_8));
    }
}
