package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Frost Armor shield: +DataB armor, and every melee unit that hits the bearer is chilled.
 *
 * <p>
 * The chill hangs off the <em>damage taken</em> listener rather than the damage dealt listener,
 * because attack listeners belong to the attacker. A listener installed on the attacker would also
 * fire for its attacks on other units, so only the victim side can tell "this unit was just hit in
 * melee".
 * </p>
 *
 * <p>
 * Chill numbers come from the original spell card and are not in the ability data: -50% movement
 * speed and -25% attack speed. Ranged attacks do not chill. The chill is applied as an ordinary
 * spell slow so that it removes itself when it expires, and re-applying it refreshes the timer
 * instead of accumulating modifiers.
 * </p>
 */
public final class CBuffFrostArmor extends CBuffTimed {
	private static final float CHILL_MOVEMENT_REDUCTION = 0.5f;
	private static final float CHILL_ATTACK_SPEED_REDUCTION = 0.25f;

	private final float armorBonus;
	private final float chillDuration;
	private final War3ID chillBuffId;
	private final NonStackingStatBuff armor;
	private final CUnitAttackDamageTakenModificationListener chill;
	private CUnit bearer;

	public CBuffFrostArmor(final int handleId, final War3ID alias, final float duration, final float armorBonus,
			final float chillDuration, final War3ID chillBuffId) {
		super(handleId, alias, alias, duration);
		this.armorBonus = armorBonus;
		this.chillDuration = chillDuration;
		this.chillBuffId = chillBuffId;
		this.armor = new NonStackingStatBuff(NonStackingStatBuffType.DEF, alias.asStringValue(), armorBonus);
		this.chill = (game, attacker, target, isAttack, isRanged, attackType, damageType, previousDamage) -> {
			// Melee only: a ranged attacker keeps its speed, which is what the original does.
			if (isAttack && !isRanged && (attacker != null) && (attacker != this.bearer) && !attacker.isDead()) {
				final War3ID slowId = this.chillBuffId == null ? getAlias() : this.chillBuffId;
				CBuffSpellSlow.replace(game, attacker, new CBuffSpellSlow(game.getHandleIdAllocator().createId(),
						slowId, this.chillDuration, CHILL_ATTACK_SPEED_REDUCTION, CHILL_MOVEMENT_REDUCTION));
			}
			return previousDamage;
		};
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.bearer = unit;
		if (this.armorBonus != 0) {
			unit.addNonStackingStatBuff(this.armor);
		}
		unit.addDamageTakenModificationListener(this.chill);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeDamageTakenModificationListener(this.chill);
		if (this.armorBonus != 0) {
			unit.removeNonStackingStatBuff(this.armor);
		}
		this.bearer = null;
	}

	public float getArmorBonus() {
		return this.armorBonus;
	}

	public float getChillDuration() {
		return this.chillDuration;
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
}
