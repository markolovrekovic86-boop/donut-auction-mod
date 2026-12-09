package com.donutauction;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class AuctionScreen extends Screen {
	private final Screen parent;

	private TextFieldWidget blockField, durationField, bidField, sizeField;
	private ButtonWidget startKeyButton, stopKeyButton, menuKeyButton, startStopButton;
	private KeyBinding rebinding;
	private String error = "";
	private int top;

	public AuctionScreen(Screen parent) {
		super(Text.literal("Donut Auction"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		AuctionConfig cfg = AuctionClient.CONFIG;
		int cx = width / 2;
		int left = cx - 110;
		int fieldX = cx - 30;
		int fieldW = 140;
		top = Math.max(24, height / 2 - 105);

		blockField = field(fieldX, top, fieldW, "Block", cfg.block, 100);
		durationField = field(fieldX, top + 22, fieldW, "Countdown (s)", String.valueOf(cfg.startSeconds), 6);
		bidField = field(fieldX, top + 44, fieldW, "Seconds per bid", String.valueOf(cfg.bidSeconds), 4);
		sizeField = field(fieldX, top + 66, fieldW, "Block size (px)", String.valueOf(cfg.tileSize), 3);

		int keyY = top + 108;
		startKeyButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> rebind(AuctionClient.START_KEY))
			.dimensions(fieldX, keyY, fieldW, 18).build());
		stopKeyButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> rebind(AuctionClient.STOP_KEY))
			.dimensions(fieldX, keyY + 22, fieldW, 18).build());
		menuKeyButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> rebind(AuctionClient.MENU_KEY))
			.dimensions(fieldX, keyY + 44, fieldW, 18).build());
		refreshKeyButtons();

		int btnY = keyY + 74;
		startStopButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
			if (!apply()) return;
			AuctionState.update();
			if (AuctionState.running) AuctionState.stop();
			else AuctionState.start(AuctionClient.CONFIG.startSeconds);
			refreshStartStop();
		}).dimensions(left, btnY, 108, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Save & Close"), b -> {
			if (apply()) close();
		}).dimensions(cx + 2, btnY, 108, 20).build());
		refreshStartStop();
	}

	private TextFieldWidget field(int x, int y, int w, String label, String value, int maxLen) {
		TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 18, Text.literal(label));
		f.setMaxLength(maxLen);
		f.setText(value);
		addDrawableChild(f);
		return f;
	}

	private void refreshStartStop() {
		AuctionState.update();
		startStopButton.setMessage(Text.literal(AuctionState.running ? "Stop Auction" : "Start Auction"));
	}

	private void refreshKeyButtons() {
		startKeyButton.setMessage(keyLabel(AuctionClient.START_KEY));
		stopKeyButton.setMessage(keyLabel(AuctionClient.STOP_KEY));
		menuKeyButton.setMessage(keyLabel(AuctionClient.MENU_KEY));
	}

	private Text keyLabel(KeyBinding kb) {
		if (kb == rebinding) return Text.literal("> press a key <");
		return kb.getBoundKeyLocalizedText();
	}

	private void rebind(KeyBinding kb) {
		rebinding = kb;
		refreshKeyButtons();
	}

	private boolean apply() {
		AuctionConfig cfg = AuctionClient.CONFIG;
		Identifier id = AuctionClient.parseBlock(blockField.getText());
		if (id == null) {
			error = "Unknown block (or it can't be shown as an item).";
			return false;
		}
		int dur = parse(durationField.getText(), 1, 86400);
		int bid = parse(bidField.getText(), 0, 600);
		int size = parse(sizeField.getText(), 8, 64);
		if (dur < 0 || bid < 0 || size < 0) {
			error = "Countdown 1-86400, per bid 0-600, size 8-64.";
			return false;
		}
		cfg.block = id.toString();
		cfg.startSeconds = dur;
		cfg.bidSeconds = bid;
		cfg.tileSize = size;
		cfg.save();
		error = "";
		return true;
	}

	private static int parse(String s, int min, int max) {
		try {
			int v = Integer.parseInt(s.trim());
			return v >= min && v <= max ? v : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (rebinding != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				rebinding.setBoundKey(InputUtil.UNKNOWN_KEY);
			} else {
				rebinding.setBoundKey(InputUtil.fromKeyCode(keyCode, scanCode));
			}
			rebinding = null;
			KeyBinding.updateKeysByCode();
			client.options.write();
			refreshKeyButtons();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void tick() {
		refreshStartStop();
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		int cx = width / 2;
		int left = cx - 110;

		ctx.drawCenteredTextWithShadow(textRenderer, title, cx, top - 16, 0xFFD700);

		ctx.drawTextWithShadow(textRenderer, "Block", left, top + 5, 0xFFFFFF);
		ctx.drawTextWithShadow(textRenderer, "Countdown (s)", left, top + 27, 0xFFFFFF);
		ctx.drawTextWithShadow(textRenderer, "Per bid (s)", left, top + 49, 0xFFFFFF);
		ctx.drawTextWithShadow(textRenderer, "Size (px)", left, top + 71, 0xFFFFFF);

		ctx.drawTextWithShadow(textRenderer, "Keybinds (click, then press a key)", left, top + 94, 0xAAAAAA);
		ctx.drawTextWithShadow(textRenderer, "Start", left, top + 113, 0xFFFFFF);
		ctx.drawTextWithShadow(textRenderer, "Stop", left, top + 135, 0xFFFFFF);
		ctx.drawTextWithShadow(textRenderer, "Open menu", left, top + 157, 0xFFFFFF);

		// preview of the chosen block
		Identifier id = AuctionClient.parseBlock(blockField.getText());
		if (id != null) {
			ctx.drawItem(new ItemStack(Registries.BLOCK.get(id).asItem()), cx + 114, top + 1);
		}

		if (!error.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, error, cx, top + 208 + 24, 0xFF5555);
		}
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
