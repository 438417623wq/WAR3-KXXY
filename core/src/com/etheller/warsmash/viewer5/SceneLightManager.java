package com.etheller.warsmash.viewer5;

public interface SceneLightManager extends com.badlogic.gdx.utils.Disposable {
	@Override default void dispose() {}
	public void add(final SceneLightInstance lightInstance);

	public void remove(final SceneLightInstance lightInstance);

	public void update();
}
