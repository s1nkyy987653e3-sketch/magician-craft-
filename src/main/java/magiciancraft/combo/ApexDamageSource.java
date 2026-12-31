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
        super(type, caster, caster);
    }
}
