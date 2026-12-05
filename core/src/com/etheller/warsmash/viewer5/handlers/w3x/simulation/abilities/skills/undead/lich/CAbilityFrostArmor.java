package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Frost Armor (AUfu): a friendly unit gains armor for {@code DataA} seconds and melee attackers are
 * chilled for {@code Dur} seconds.
 *
 * <p>
 * The data splits the two durations in a way that is easy to misread: {@code DataA} is 45 on every
 * level and is the lifetime of the armor buff, {@code DataB} is the armor bonus (3 / 5 / 7), and
 * {@code Dur} is 5 on every level and is how long an attacker stays chilled. That matches the
 * original spell card ("Armor 3/5/7, Armor Duration 45 seconds, Slow Duration 5 seconds") rather
 * than the 3/5/7 slow duration that a later patch introduced.
 * </p>
 *
 * <p>
 * Autocast is switchable through the {@code frostarmoron} / {@code frostarmoroff} orders, but the
 * automatic target selection is not implemented: the original also lets the ability cast itself on
 * a nearby damaged ally, which would need the autocast AI that this engine only has for a handful of
 * abilities. Casting by hand and toggling the icon both work.
 * </p>
 */
public final class CAbilityFrostArmor extends CAbilityTargetSpellBase {
	private float armorBonus;
	private float armorDuration;
	private War3ID buffId;
	private War3ID chillBuffId;
	private boolean autoCastOn;

	public CAbilityFrostArmor(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.frostarmor;
	}

	@Override
	public int getAutoCastOnOrderId() {
		return OrderIds.frostarmoron;
	}

	@Override
	public int getAutoCastOffOrderId() {
		return OrderIds.frostarmoroff;
	}

	@Override
	public boolean isAutoCastOn() {
		return this.autoCastOn;
	}

	@Override
	public boolean isToggleOn() {
		return this.autoCastOn;
	}

	@Override
	public void setAutoCastOn(final CUnit unit, final boolean autoCastOn) {
		this.autoCastOn = autoCastOn;
	}

	@Override
	public void populateData(final GameObject object, final int level) {
		this.armorBonus = object.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.armorDuration = object.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		if (this.armorDuration <= 0) {
			// Some object data only fills Dur/HeroDur; keep the buff alive in that case.
			this.armorDuration = getDuration();
		}
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(object, level, 0);
		// The creep variants store "BUfa,Bfro": the second id is the chill that lands on the attacker.
		// Reading index 1 of a single valued field would hand back the shield id again, so the list
		// length decides. Without a second id the chill carries this ability's own alias, so the
		// attacker never shows the shield icon.
		final List<String> buffIds = object.getFieldAsList(AbilityFields.BUFF + level);
		this.chillBuffId = buffIds.size() > 1 ? War3ID.fromString(buffIds.get(1)) : getAlias();
	}

	@Override
	public boolean doEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		if (unit == null) {
			return false;
		}
		replace(game, unit, new CBuffFrostArmor(game.getHandleIdAllocator().createId(), this.buffId,
				this.armorDuration, this.armorBonus, getDuration(), this.chillBuffId));
		game.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
		return false;
	}

	/** Recast refreshes the shield instead of stacking a second armor bonus on the same unit. */
	private static void replace(final CSimulation game, final CUnit unit, final CBuffTimed buff) {
		for (final CAbility existing : new ArrayList<>(unit.getAbilities())) {
			if ((existing.getClass() == buff.getClass()) && existing.getAlias().equals(buff.getAlias())) {
				unit.remove(game, existing);
			}
		}
		unit.add(game, buff);
	}

	public float getArmorBonus() {
		return this.armorBonus;
	}

	public float getArmorDuration() {
		return this.armorDuration;
	}
}
