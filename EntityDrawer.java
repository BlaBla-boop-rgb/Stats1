package dev.overview;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;

/**
 * Zeichnet ein Entity frei gedreht in die GUI.
 * Sucht die passende Vanilla-Methode zur Laufzeit, weil sich ihre Parameter in 26.x geändert haben.
 */
final class EntityDrawer {
	private static final Logger LOG = LoggerFactory.getLogger("playeroverview");

	private static Method method;
	private static boolean searched;
	private static boolean failed;

	private EntityDrawer() {
	}

	static boolean draw(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, float scale,
			Vector3f translation, Quaternionf rotation, Quaternionf camera, LivingEntity entity) {
		if (failed) {
			return false;
		}

		if (!searched) {
			searched = true;
			method = find();

			if (method == null) {
				failed = true;
				LOG.warn("[PlayerOverview] Keine passende extractEntityInInventory-Methode gefunden, nutze Fallback.");
				return false;
			}

			LOG.info("[PlayerOverview] Nutze {}", method);
		}

		try {
			Class<?>[] types = method.getParameterTypes();
			Object[] args = new Object[types.length];
			int intIndex = 0;
			int quatIndex = 0;
			int[] ints = {x1, y1, x2, y2};

			for (int i = 0; i < types.length; i++) {
				Class<?> t = types[i];

				if (t.isInstance(graphics)) {
					args[i] = graphics;
				} else if (t == int.class) {
					args[i] = intIndex < 4 ? ints[intIndex] : 0;
					intIndex++;
				} else if (t == float.class) {
					args[i] = scale;
				} else if (t == Vector3f.class || t.isInstance(translation)) {
					args[i] = translation;
				} else if (t == Quaternionf.class) {
					args[i] = quatIndex++ == 0 ? rotation : camera;
				} else if (t.isInstance(entity)) {
					args[i] = entity;
				} else {
					// z. B. ein EntityRenderState: aus dem Entity erzeugen.
					Object state = createRenderState(entity);

					if (state == null || !t.isInstance(state)) {
						throw new IllegalStateException("Unbekannter Parameter: " + t.getName());
					}

					args[i] = state;
				}
			}

			method.invoke(null, args);
			return true;
		} catch (Throwable e) {
			failed = true;
			LOG.warn("[PlayerOverview] Freies Drehen nicht möglich, nutze Fallback.", e);
			return false;
		}
	}

	/** Sucht die statische Methode extractEntityInInventory (nicht die FollowsMouse-Variante). */
	private static Method find() {
		Method best = null;

		for (Method m : InventoryScreen.class.getDeclaredMethods()) {
			if (!Modifier.isStatic(m.getModifiers()) || !m.getName().equals("extractEntityInInventory")) {
				continue;
			}

			int quats = 0;

			for (Class<?> t : m.getParameterTypes()) {
				if (t == Quaternionf.class) {
					quats++;
				}
			}

			if (quats >= 1 && (best == null || m.getParameterCount() > best.getParameterCount())) {
				best = m;
			}
		}

		if (best != null) {
			best.setAccessible(true);
		}

		return best;
	}

	/** Erzeugt per Reflection einen EntityRenderState, falls die Methode einen statt des Entities will. */
	private static Object createRenderState(LivingEntity entity) {
		try {
			Object dispatcher = Minecraft.class.getMethod("getEntityRenderDispatcher").invoke(Minecraft.getInstance());
			Method getRenderer = null;

			for (Method m : dispatcher.getClass().getMethods()) {
				if (m.getName().equals("getRenderer") && m.getParameterCount() == 1
						&& m.getParameterTypes()[0].isInstance(entity)) {
					getRenderer = m;
					break;
				}
			}

			Object renderer = getRenderer.invoke(dispatcher, entity);

			for (Method m : renderer.getClass().getMethods()) {
				if (m.getName().equals("createRenderState") && m.getParameterCount() == 2) {
					m.setAccessible(true);
					return m.invoke(renderer, entity, 1.0f);
				}
			}
		} catch (Throwable e) {
			LOG.warn("[PlayerOverview] Konnte RenderState nicht erzeugen.", e);
		}

		return null;
	}
}
