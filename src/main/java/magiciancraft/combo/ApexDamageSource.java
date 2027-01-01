package magiciancraft.combo;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * Combo damage with the caster as both direct and indirect entity. Its registered
 * holder carries the armor-bypass and mod magic tags.
 */
public final class ApexDamageSource extends DamageSource {
    public ApexDamageSource(Holder<DamageType> type, ServerPlayer caster) {
        // Attribute the caster without making the direct entity a player;
        // Apex area damage must not enter the ordinary melee-hit pipeline.
        super(type, null, caster);
    }
}
