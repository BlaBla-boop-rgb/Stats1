package dev.overview;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Overlay mit dem Skin eines Spielers als 3D-Modell.
 * Kopf folgt dem Cursor, Ziehen dreht das Modell, Mausrad zoomt, R setzt zurück.
 */
public final class SkinScreen extends Screen {
	private static final float MIN_ZOOM = 0.4f;
	private static final float MAX_ZOOM = 2.5f;

	private final PlayerInfo info;
	private Player model;

	/** Drehung um die Hochachse in Grad (0 = schaut dich an). */
	private float yaw;
	/** Neigung nach vorne/hinten in Grad. */
	private float tilt;
	private float zoom = 1f;

	public SkinScreen(PlayerInfo info) {
		super(Component.literal(info.getProfile().name()));
		this.info = info;
	}

	@Override
	protected void init() {
		if (this.model == null) {
			this.model = this.createModel();
		}
	}

	/** Echter Spieler, wenn er geladen ist (mit Rüstung), sonst ein Modell nur mit Skin. */
	private Player createModel() {
		if (this.minecraft.player != null && this.minecraft.player.getUUID().equals(this.info.getProfile().id())) {
			return this.minecraft.player;
		}

		Player loaded = this.minecraft.level.getPlayerByUUID(this.info.getProfile().id());

		if (loaded != null) {
			return loaded;
		}

		return new RemotePlayer(this.minecraft.level, this.info.getProfile()) {
			// Hut, Jacke, Ärmel usw. immer anzeigen.
			public boolean isModelPartShown(PlayerModelPart part) {
				return true;
			}
		};
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(0, 0, this.width, this.height, 0x90000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		int size = (int) (this.height / 3.4f * this.zoom);
		int cx = this.width / 2;
		int cy = this.height / 2 + 6;
		int halfW = Math.max(60, size);
		int halfH = Math.max(80, (int) (size * 1.35f));

		int x1 = Math.max(0, cx - halfW);
		int x2 = Math.min(this.width, cx + halfW);
		int y1 = Math.max(18, cy - halfH);
		int y2 = Math.min(this.height - 18, cy + halfH);

		this.extractModel(graphics, x1, y1, x2, y2, size, mouseX, mouseY);

		String name = this.info.getProfile().name();
		graphics.text(this.font, name, cx - this.font.width(name) / 2, 6, 0xFFFFFFFF, true);

		String hint = "Ziehen: drehen  ·  Mausrad: zoomen  ·  R: zurücksetzen  ·  ESC: schließen";
		graphics.text(this.font, hint, cx - this.font.width(hint) / 2, this.height - 12, 0xFFA0A0B8, false);
	}

	private void extractModel(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int size, int mouseX, int mouseY) {
		Player p = this.model;

		if (p == null) {
			return;
		}

		float centerX = (x1 + x2) / 2f;
		// Ungefähre Höhe des Kopfes auf dem Bildschirm.
		float headY = (y1 + y2) / 2f - size * 0.7f;
		float reach = Math.max(40f, size * 0.8f);

		float lookX = (float) Math.atan((centerX - mouseX) / reach);
		float lookY = (float) Math.atan((headY - mouseY) / reach);

		// Alte Werte merken (der echte Spieler darf nicht verdreht bleiben).
		float oldBody = p.yBodyRot;
		float oldBodyO = p.yBodyRotO;
		float oldYRot = p.getYRot();
		float oldYRotO = p.yRotO;
		float oldXRot = p.getXRot();
		float oldXRotO = p.xRotO;
		float oldHead = p.yHeadRot;
		float oldHeadO = p.yHeadRotO;

		float body = 180f + this.yaw;
		// Kopf schaut zum Cursor, aber höchstens 75° neben den Körper.
		float headOffset = clamp(wrap(180f + lookX * 40f - body), -75f, 75f);
		float head = body + headOffset;
		float pitch = clamp(-lookY * 30f, -50f, 50f);

		p.yBodyRot = body;
		p.yBodyRotO = body;
		p.setYRot(head);
		p.yRotO = head;
		p.setXRot(pitch);
		p.xRotO = pitch;
		p.yHeadRot = head;
		p.yHeadRotO = head;

		Quaternionf tiltRotation = new Quaternionf().rotateX((float) Math.toRadians(this.tilt));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(tiltRotation);
		float entityScale = p.getScale();
		Vector3f translation = new Vector3f(0f, p.getBbHeight() / 2f + 0.0625f * entityScale, 0f);

		boolean drawn = EntityDrawer.draw(graphics, x1, y1, x2, y2, size / entityScale, translation, rotation, tiltRotation, p);

		p.yBodyRot = oldBody;
		p.yBodyRotO = oldBodyO;
		p.setYRot(oldYRot);
		p.yRotO = oldYRotO;
		p.setXRot(oldXRot);
		p.xRotO = oldXRotO;
		p.yHeadRot = oldHead;
		p.yHeadRotO = oldHeadO;

		if (!drawn) {
			// Notlösung: Vanilla-Variante (Kopf folgt Maus, aber kein freies Drehen).
			InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x1, y1, x2, y2, size, 0.0625f, mouseX, mouseY, p);
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		this.yaw = wrap(this.yaw - (float) dragX * 1.2f);
		this.tilt = clamp(this.tilt - (float) dragY * 0.8f, -60f, 60f);
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		this.zoom = clamp(this.zoom + (float) scrollY * 0.1f, MIN_ZOOM, MAX_ZOOM);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_R) {
			this.yaw = 0f;
			this.tilt = 0f;
			this.zoom = 1f;
			return true;
		}

		return super.keyPressed(event);
	}

	private static float wrap(float degrees) {
		float d = degrees % 360f;

		if (d >= 180f) {
			d -= 360f;
		}

		if (d < -180f) {
			d += 360f;
		}

		return d;
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}
}
