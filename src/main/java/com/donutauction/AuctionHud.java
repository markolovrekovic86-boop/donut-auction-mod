package com.donutauction;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public final class AuctionHud {
	private static String cachedId = "";
	private static ItemStack cachedStack = ItemStack.EMPTY;

	private AuctionHud() {}

	private static ItemStack tileStack() {
		String id = AuctionClient.CONFIG.block;
		if (!id.equals(cachedId)) {
			cachedId = id;
			Identifier ident = Identifier.tryParse(id);
			ItemStack stack = ItemStack.EMPTY;
			if (ident != null) {
				Block b = Registries.BLOCK.get(ident);
				stack = new ItemStack(b.asItem());
			}
			cachedStack = stack.isEmpty() ? new ItemStack(Items.GOLD_BLOCK) : stack;
		}
		return cachedStack;
	}

	public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
		AuctionState.update();
		long now = System.currentTimeMillis();
		boolean showEnded = AuctionState.hasEnded() && now - AuctionState.endedAt < 10_000;
		if (!AuctionState.running && !showEnded) return;

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.options.hudHidden) return;

		int w = ctx.getScaledWindowWidth();
		int h = ctx.getScaledWindowHeight();
		int tile = Math.max(8, AuctionClient.CONFIG.tileSize);
		float s = tile / 16f;
		ItemStack stack = tileStack();

		// Block frame around the screen
		int cols = (int) Math.ceil(w / (double) tile);
		int rows = (int) Math.ceil(h / (double) tile);
		int bottomY = (int) ((h - tile) / s);
		int rightX = (int) ((w - tile) / s);
		MatrixStack m = ctx.getMatrices();
		m.push();
		m.scale(s, s, 1f);
		for (int c = 0; c < cols; c++) {
			ctx.drawItem(stack, c * 16, 0);
			ctx.drawItem(stack, c * 16, bottomY);
		}
		for (int r = 1; r < rows - 1; r++) {
			ctx.drawItem(stack, 0, r * 16);
			ctx.drawItem(stack, rightX, r * 16);
		}
		m.pop();

		// Text panel
		TextRenderer tr = mc.textRenderer;
		int cx = w / 2;
		int top = tile + 6;
		ctx.fill(cx - 140, top - 4, cx + 140, top + 58, 0x90000000);

		if (AuctionState.running) {
			long secs = (AuctionState.remainingMillis() + 999) / 1000;
			String time = String.format("%d:%02d", secs / 60, secs % 60);
			int color = secs <= 10 ? 0xFF5555 : 0xFFFFFF;

			centered(ctx, tr, Text.literal("AUCTION").formatted(Formatting.GOLD, Formatting.BOLD), cx, top, 1f, 0xFFFFFF);
			centered(ctx, tr, Text.literal(time), cx, top + 12, 3f, color);
			centered(ctx, tr, bidLine(), cx, top + 44, 1f, 0xAAAAAA);
		} else {
			centered(ctx, tr, Text.literal("SOLD!").formatted(Formatting.GREEN, Formatting.BOLD), cx, top + 4, 3f, 0x55FF55);
			Text result = AuctionState.lastBidder == null
				? Text.literal("No bids")
				: Text.literal(AuctionState.lastBidder + " won for $" + money(AuctionState.lastAmount));
			centered(ctx, tr, result, cx, top + 40, 1f, 0xFFFFFF);
		}
	}

	private static Text bidLine() {
		if (AuctionState.lastBidder == null) return Text.literal("Waiting for bids...");
		return Text.literal("Last bid: $" + money(AuctionState.lastAmount) + " by " + AuctionState.lastBidder
			+ " (" + AuctionState.bids + " bids)");
	}

	static String money(double v) {
		return String.format("%,.0f", v);
	}

	private static void centered(DrawContext ctx, TextRenderer tr, Text t, int cx, int y, float scale, int color) {
		MatrixStack m = ctx.getMatrices();
		m.push();
		m.translate(cx, y, 0);
		m.scale(scale, scale, 1f);
		ctx.drawCenteredTextWithShadow(tr, t, 0, 0, color);
		m.pop();
	}
}
